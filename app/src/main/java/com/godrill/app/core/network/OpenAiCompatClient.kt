package com.godrill.app.core.network

import com.godrill.app.core.datastore.AiConfig
import com.godrill.app.core.datastore.AiConfigDataSource
import com.godrill.app.domain.model.AiGradingPayload
import com.godrill.app.domain.model.Question
import com.godrill.app.domain.model.QuestionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class ChatMessage(val role: String, val content: String)

@Serializable
private data class ResponseFormat(val type: String = "json_object")

@Serializable
private data class ChatCompletionRequest(
    val model: String,
    val temperature: Double = 0.2,
    val response_format: ResponseFormat? = null,
    val max_tokens: Int? = null,
    val messages: List<ChatMessage>,
)

@Serializable
private data class ChatChoiceMessage(val content: String? = null)

@Serializable
private data class ChatChoice(val message: ChatChoiceMessage? = null)

@Serializable
private data class ChatCompletionResponse(val choices: List<ChatChoice> = emptyList())

sealed interface AiResult<out T> {
    data class Success<T>(val data: T, val latencyMs: Long = 0L) : AiResult<T>
    data class Error(val message: String, val rawResponse: String? = null) : AiResult<Nothing>
}

/**
 * OpenAI 兼容协议客户端（§10）。
 */
@Singleton
class OpenAiCompatClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val aiConfigDataSource: AiConfigDataSource,
    private val json: Json,
) {
    suspend fun testConnection(config: AiConfig): AiResult<Long> = withContext(Dispatchers.IO) {
        if (!config.isConfigured) {
            return@withContext AiResult.Error("请先在 我的 → AI 配置 中填写接口信息")
        }
        val reqBody = ChatCompletionRequest(
            model = config.model,
            temperature = 0.0,
            max_tokens = 5,
            messages = listOf(ChatMessage("user", "ping")),
        )
        val start = System.currentTimeMillis()
        when (val res = executeRequest(config, reqBody, requireContent = false)) {
            is AiResult.Success -> AiResult.Success(System.currentTimeMillis() - start)
            is AiResult.Error -> res
        }
    }

    suspend fun gradeAnswer(question: Question, userAnswer: String): AiResult<AiGradingPayload> =
        withContext(Dispatchers.IO) {
            val config = aiConfigDataSource.getConfig()
            if (!config.isConfigured) {
                return@withContext AiResult.Error("请先在 我的 → AI 配置 中填写接口信息")
            }

            val useResponseFormat = !aiConfigDataSource.isResponseFormatUnsupported(config.baseUrl)
            val messages = listOf(
                ChatMessage("system", SYSTEM_PROMPT),
                ChatMessage("user", buildUserPrompt(question, userAnswer)),
            )

            val firstReq = ChatCompletionRequest(
                model = config.model,
                temperature = 0.2,
                response_format = if (useResponseFormat) ResponseFormat("json_object") else null,
                messages = messages,
            )

            val start = System.currentTimeMillis()
            var response = executeRequest(config, firstReq, requireContent = true)

            // 400 且涉及 response_format 时自动降级重试并记住该 Base URL（§10.1）
            if (response is AiResult.Error && useResponseFormat &&
                response.rawResponse?.contains("response_format", ignoreCase = true) == true
            ) {
                aiConfigDataSource.markResponseFormatUnsupported(config.baseUrl)
                response = executeRequest(config, firstReq.copy(response_format = null))
            }

            when (response) {
                is AiResult.Error -> response
                is AiResult.Success -> {
                    val content = response.data
                    val parsed = parseGradingPayload(content, json)
                    if (parsed != null) {
                        AiResult.Success(parsed, System.currentTimeMillis() - start)
                    } else {
                        AiResult.Error(
                            message = "AI 返回的格式无法解析，可重试或更换模型",
                            rawResponse = content,
                        )
                    }
                }
            }
        }

    private fun executeRequest(
        config: AiConfig,
        payload: ChatCompletionRequest,
        requireContent: Boolean = true,
    ): AiResult<String> {
        val url = "${config.baseUrl.trim().trimEnd('/')}/chat/completions"

        // Request.Builder().url() 对畸形 URL 会抛 IllegalArgumentException，必须包裹防御
        val request = try {
            val bodyStr = json.encodeToString(payload)
            Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${config.apiKey}")
                .header("Content-Type", "application/json")
                .post(bodyStr.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
        } catch (_: IllegalArgumentException) {
            return AiResult.Error("接口地址格式不正确，请检查 Base URL（需以 http:// 或 https:// 开头）")
        }

        return try {
            okHttpClient.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return AiResult.Error(mapHttpError(resp.code), raw)
                }
                val parsed = runCatching { json.decodeFromString<ChatCompletionResponse>(raw) }.getOrNull()
                val choices = parsed?.choices
                if (choices.isNullOrEmpty()) {
                    // HTTP 成功但结构不是 OpenAI 兼容格式
                    AiResult.Error(
                        "接口返回了无法识别的内容，请确认 Base URL 是 OpenAI 兼容端点（通常以 /v1 结尾）",
                        raw,
                    )
                } else if (requireContent) {
                    val content = choices.firstOrNull()?.message?.content
                    if (content.isNullOrBlank()) {
                        AiResult.Error(
                            "AI 返回内容为空（若使用推理模型请改用标准对话模型，如 deepseek-chat）",
                            raw,
                        )
                    } else {
                        AiResult.Success(content)
                    }
                } else {
                    // 测试连接：HTTP 成功且能解析出 choices 即视为连通（推理模型在
                    // max_tokens 很小时 content 为空属于正常现象）
                    AiResult.Success("")
                }
            }
        } catch (_: IOException) {
            AiResult.Error("网络超时或不可用，请检查网络")
        } catch (e: Exception) {
            AiResult.Error("请求失败：${e.message ?: "未知错误"}")
        }
    }

    companion object {
        fun mapHttpError(code: Int): String = when (code) {
            401, 403 -> "API Key 无效或没有权限"
            402 -> "账户余额不足"
            404 -> "接口地址或模型名错误，请检查 Base URL 和模型名"
            429 -> "请求过于频繁或额度用尽，请稍后再试"
            in 500..599 -> "AI 服务暂时不可用（HTTP $code）"
            else -> "请求失败（HTTP $code）"
        }

        fun parseGradingPayload(rawContent: String, json: Json): AiGradingPayload? {
            val direct = runCatching { json.decodeFromString<AiGradingPayload>(rawContent) }.getOrNull()
            if (direct != null) {
                return direct.copy(score = direct.score.coerceIn(0, 100))
            }
            val start = rawContent.indexOf('{')
            val end = rawContent.lastIndexOf('}')
            if (start < 0 || end <= start) return null
            val extracted = rawContent.substring(start, end + 1)
            val fallback = runCatching { json.decodeFromString<AiGradingPayload>(extracted) }.getOrNull()
            return fallback?.copy(score = fallback.score.coerceIn(0, 100))
        }

        private fun buildUserPrompt(question: Question, userAnswer: String): String {
            val typeLabel = if (question.type == QuestionType.SCENARIO) "场景设计题" else "问答题"
            val points = question.keyPoints.orEmpty().joinToString("\n") { "- $it" }
            return """
                【题型】$typeLabel
                【题目】
                ${question.stem}
                【参考答案】
                ${question.referenceAnswer.orEmpty()}
                【评分要点】
                $points
                【候选人回答】
                $userAnswer
            """.trimIndent()
        }

        private val SYSTEM_PROMPT = """
            你是一名资深的 Go 后端技术面试官，负责评估候选人对面试题的回答。
            评分原则：
            1. 以"参考答案"和"评分要点"为主要依据，候选人用不同表述说出同样的意思也算命中。
            2. 候选人说出的正确内容即使超出参考答案，也不扣分；技术上错误的表述需要指出。
            3. 分数 0-100：要点覆盖度占 70%，表述准确性占 20%，条理与深度占 10%。
            4. 只输出一个 JSON 对象，不要输出任何其他内容。JSON 格式如下：
            {
              "score": 整数 0-100,
              "hitPoints": ["命中的要点"],
              "missedPoints": ["遗漏的要点"],
              "mistakes": ["错误或不准确的表述，以及正确说法"],
              "suggestions": "改进建议，一段话",
              "modelAnswer": "一段简洁的、适合面试时口述的参考表述"
            }
        """.trimIndent()
    }
}
