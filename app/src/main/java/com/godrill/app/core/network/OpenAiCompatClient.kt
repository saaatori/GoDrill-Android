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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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

/** AI 出题返回的草稿结构（id / categoryId / 难度由本地补全） */
@Serializable
data class AiDraftOption(val key: String, val text: String)

@Serializable
data class AiQuestionDraft(
    val stem: String = "",
    val options: List<AiDraftOption>? = null,
    val answerMode: String? = null,
    val answer: JsonElement? = null,
    val referenceAnswer: String? = null,
    val keyPoints: List<String>? = null,
    val explanation: String? = null,
    val tags: List<String> = emptyList(),
)

data class AiQuestionSpec(
    val categoryName: String,
    val type: QuestionType,
    val difficulty: Int,
    val count: Int,
    val topicHint: String = "",
)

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
            val messages = listOf(
                ChatMessage("system", GRADING_SYSTEM_PROMPT),
                ChatMessage("user", buildGradingUserPrompt(question, userAnswer)),
            )
            val start = System.currentTimeMillis()
            when (val res = requestJsonCompletion(config, messages)) {
                is AiResult.Error -> res
                is AiResult.Success -> {
                    val parsed = parseGradingPayload(res.data, json)
                    if (parsed != null) {
                        AiResult.Success(parsed, System.currentTimeMillis() - start)
                    } else {
                        AiResult.Error(
                            message = "AI 返回的格式无法解析，可重试或更换模型",
                            rawResponse = res.data,
                        )
                    }
                }
            }
        }

    /**
     * AI 解析追问：多轮对话。history 为既有消息 (role, content) 列表。
     */
    suspend fun chat(question: Question, history: List<Pair<String, String>>): AiResult<String> =
        withContext(Dispatchers.IO) {
            val config = aiConfigDataSource.getConfig()
            if (!config.isConfigured) {
                return@withContext AiResult.Error("请先在 我的 → AI 配置 中填写接口信息")
            }
            val context = buildString {
                append("【题目】\n${question.stem}\n")
                question.referenceAnswer?.let { append("【参考答案】\n$it\n") }
                question.keyPoints?.takeIf { it.isNotEmpty() }?.let {
                    append("【评分要点】\n" + it.joinToString("\n") { p -> "- $p" } + "\n")
                }
                question.explanation?.let { append("【解析】\n$it\n") }
            }
            val messages = buildList {
                add(ChatMessage("system", CHAT_SYSTEM_PROMPT))
                add(ChatMessage("user", context))
                add(ChatMessage("assistant", "已了解这道题的完整内容，请围绕它提问。"))
                history.forEach { (role, content) -> add(ChatMessage(role, content)) }
            }
            when (val res = executeRequest(config, ChatCompletionRequest(model = config.model, temperature = 0.3, messages = messages), requireContent = true)) {
                is AiResult.Error -> res
                is AiResult.Success -> {
                    if (res.data.isBlank()) AiResult.Error("AI 返回内容为空，请重试")
                    else AiResult.Success(res.data)
                }
            }
        }

    /**
     * AI 出题：按规格生成题目草稿（宽松解析，调用方负责 QuestionValidator 校验）。
     */
    suspend fun generateQuestions(spec: AiQuestionSpec): AiResult<List<AiQuestionDraft>> =
        withContext(Dispatchers.IO) {
            val config = aiConfigDataSource.getConfig()
            if (!config.isConfigured) {
                return@withContext AiResult.Error("请先在 我的 → AI 配置 中填写接口信息")
            }
            val messages = listOf(
                ChatMessage("system", QUESTION_GEN_SYSTEM_PROMPT),
                ChatMessage("user", buildQuestionGenUserPrompt(spec)),
            )
            when (val res = requestJsonCompletion(config, messages)) {
                is AiResult.Error -> res
                is AiResult.Success -> {
                    val drafts = parseQuestionDrafts(res.data, json)
                    if (drafts.isEmpty()) {
                        AiResult.Error("AI 生成的题目格式无法解析，可重试或更换模型", res.data)
                    } else {
                        AiResult.Success(drafts)
                    }
                }
            }
        }

    /**
     * AI 生成解析：为缺少解析的题目补写 Markdown 解析。
     */
    suspend fun generateExplanation(question: Question): AiResult<String> = withContext(Dispatchers.IO) {
        val config = aiConfigDataSource.getConfig()
        if (!config.isConfigured) {
            return@withContext AiResult.Error("请先在 我的 → AI 配置 中填写接口信息")
        }
        val context = buildString {
            append("【题目】\n${question.stem}\n")
            when {
                question.choiceAnswer != null -> append("【正确答案】${question.choiceAnswer!!.joinToString(", ")}\n")
                question.booleanAnswer != null -> append("【正确答案】${if (question.booleanAnswer!!) "正确" else "错误"}\n")
                question.referenceAnswer != null -> append("【参考答案】\n${question.referenceAnswer}\n")
            }
            question.keyPoints?.takeIf { it.isNotEmpty() }?.let {
                append("【要点】\n" + it.joinToString("\n") { p -> "- $p" } + "\n")
            }
        }
        val messages = listOf(
            ChatMessage("system", EXPLANATION_SYSTEM_PROMPT),
            ChatMessage("user", context),
        )
        when (val res = executeRequest(config, ChatCompletionRequest(model = config.model, temperature = 0.2, messages = messages), requireContent = true)) {
            is AiResult.Error -> res
            is AiResult.Success -> {
                if (res.data.isBlank()) AiResult.Error("AI 返回内容为空，请重试")
                else AiResult.Success(res.data.trim())
            }
        }
    }

    /** 带 response_format 的 JSON 请求：不支持该参数的服务商自动降级重试并记忆 */
    private suspend fun requestJsonCompletion(
        config: AiConfig,
        messages: List<ChatMessage>,
    ): AiResult<String> {
        val useResponseFormat = !aiConfigDataSource.isResponseFormatUnsupported(config.baseUrl)
        val req = ChatCompletionRequest(
            model = config.model,
            temperature = 0.2,
            response_format = if (useResponseFormat) ResponseFormat("json_object") else null,
            messages = messages,
        )
        var response = executeRequest(config, req, requireContent = true)
        if (response is AiResult.Error && useResponseFormat &&
            response.rawResponse?.contains("response_format", ignoreCase = true) == true
        ) {
            aiConfigDataSource.markResponseFormatUnsupported(config.baseUrl)
            response = executeRequest(config, req.copy(response_format = null), requireContent = true)
        }
        return response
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

        /** 宽松解析 AI 出题响应：支持 {"questions":[...]} 或裸数组，含 ```json 包裹 */
        fun parseQuestionDrafts(rawContent: String, json: Json): List<AiQuestionDraft> {
            val cleaned = rawContent.trim()
            val objectParse = runCatching {
                json.parseToJsonElement(cleaned).jsonObject["questions"]?.jsonArray
            }.getOrNull()
            if (objectParse != null) {
                val drafts = objectParse.mapNotNull { el ->
                    runCatching { json.decodeFromJsonElement(AiQuestionDraft.serializer(), el) }.getOrNull()
                }
                if (drafts.isNotEmpty()) return drafts
            }
            val start = cleaned.indexOf('[')
            val end = cleaned.lastIndexOf(']')
            if (start < 0 || end <= start) return emptyList()
            val extracted = cleaned.substring(start, end + 1)
            return runCatching { json.decodeFromString<List<AiQuestionDraft>>(extracted) }.getOrDefault(emptyList())
        }

        private fun buildGradingUserPrompt(question: Question, userAnswer: String): String {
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

        private fun buildQuestionGenUserPrompt(spec: AiQuestionSpec): String {
            val typeLabel = when (spec.type) {
                QuestionType.SINGLE_CHOICE -> "单选题（SINGLE_CHOICE，4 个选项，恰好 1 个正确答案）"
                QuestionType.MULTI_CHOICE -> "多选题（MULTI_CHOICE，4-5 个选项，2-3 个正确答案）"
                QuestionType.TRUE_FALSE -> "判断题（TRUE_FALSE，answer 为 true/false 布尔值，不要 options）"
                QuestionType.CODE_READING -> "代码阅读题（CODE_READING，题干含 ```go 代码块，4 个选项，必须给 answerMode=SINGLE 或 MULTI）"
                QuestionType.SHORT_ANSWER -> "问答题（SHORT_ANSWER，必须给 referenceAnswer 与 keyPoints，不要 options/answer）"
                QuestionType.SCENARIO -> "场景设计题（SCENARIO，必须给 referenceAnswer 与 keyPoints，不要 options/answer）"
            }
            val hint = if (spec.topicHint.isBlank()) "无特定主题，覆盖该分类常见高频考点" else "主题侧重：${spec.topicHint}"
            return """
                请生成 ${spec.count} 道 Go 后端面试题。
                【知识领域】${spec.categoryName}
                【题型】$typeLabel
                【难度】${if (spec.difficulty == 1) "简单" else if (spec.difficulty == 2) "中等" else "困难"}
                【要求】$hint
                输出 JSON：{"questions": [...]}，每个元素只包含 stem / options / answerMode / answer / referenceAnswer / keyPoints / explanation / tags 字段（按题型取舍）。技术内容必须准确（Go 1.22+ 语义）。
            """.trimIndent()
        }

        private val GRADING_SYSTEM_PROMPT = """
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

        private val CHAT_SYSTEM_PROMPT = """
            你是一名资深的 Go 后端技术面试官助手。用户会围绕一道面试题进行追问。
            回答要求：
            1. 紧扣该题涉及的知识点，简洁准确，一般不超过 300 字。
            2. 需要时给出简短的 Go 代码示例（用 ```go 围栏）。
            3. 如果问题超出该题知识范围，可以先简要回答再提示聚焦。使用 Markdown。
        """.trimIndent()

        private val QUESTION_GEN_SYSTEM_PROMPT = """
            你是一名资深的 Go 后端面试官，负责编写高质量面试题。
            只输出一个 JSON 对象 {"questions": [...]}，不要输出任何其他内容。
            题干与解析使用中文；代码使用 ```go 围栏。
            选择题 answer 为 key 数组（如 ["A"]）；判断题 answer 为布尔值且不要 options 字段；
            问答/场景题必须包含 referenceAnswer（Markdown）与 keyPoints（3-5 条）。
            客观题必须包含 explanation（2-5 句，讲清原理）。干扰项要合理。
        """.trimIndent()

        private val EXPLANATION_SYSTEM_PROMPT = """
            你是一名资深的 Go 后端技术面试官。请为给定的面试题编写一段简明解析（Markdown）：
            1. 先给出正确答案及其理由（讲原理，不止于对错）。
            2. 指出常见误区或干扰项为什么错。
            3. 全文不超过 300 字，不要复述题目。
        """.trimIndent()
    }
}
