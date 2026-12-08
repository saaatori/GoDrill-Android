package com.godrill.app.domain.validator

import com.godrill.app.domain.model.AnswerMode
import com.godrill.app.domain.model.Question
import com.godrill.app.domain.model.QuestionType
import javax.inject.Inject
import javax.inject.Singleton

data class ValidationError(
    val questionId: String,
    val rule: String,
    val message: String,
)

/**
 * 题目语义校验器（§8.1 S1–S10），供导入器、题目编辑器、判分共用。
 */
@Singleton
class QuestionValidator @Inject constructor() {

    fun validateQuestion(
        question: Question,
        knownCategoryIds: Set<String>,
    ): List<ValidationError> {
        val errors = mutableListOf<ValidationError>()
        val qid = question.id.ifBlank { "<empty-id>" }

        if (question.id.isBlank()) {
            errors += ValidationError(qid, "S0", "题目 ID 不能为空")
        }
        if (question.stem.isBlank()) {
            errors += ValidationError(qid, "S0", "题干不能为空")
        }
        if (question.difficulty !in 1..3) {
            errors += ValidationError(qid, "S0", "难度必须为 1、2 或 3")
        }

        // S9: categoryId 必须存在
        if (question.categoryId.isBlank() || question.categoryId !in knownCategoryIds) {
            errors += ValidationError(qid, "S9", "分类 ID '${question.categoryId}' 不存在")
        }

        when (question.type) {
            QuestionType.SINGLE_CHOICE -> {
                validateChoiceOptionsAndAnswer(qid, question, errors)
                // S5: answer 恰好 1 项
                val ans = question.choiceAnswer.orEmpty()
                if (ans.size != 1) {
                    errors += ValidationError(qid, "S5", "单选题答案必须恰好 1 项")
                }
                // S8: 不得携带无关字段
                if (question.answerMode != null || question.booleanAnswer != null ||
                    !question.referenceAnswer.isNullOrBlank() || !question.keyPoints.isNullOrEmpty()
                ) {
                    errors += ValidationError(qid, "S8", "单选题不得携带 answerMode / booleanAnswer / 主观题字段")
                }
            }

            QuestionType.MULTI_CHOICE -> {
                validateChoiceOptionsAndAnswer(qid, question, errors)
                // S8: 不得携带无关字段
                if (question.answerMode != null || question.booleanAnswer != null ||
                    !question.referenceAnswer.isNullOrBlank() || !question.keyPoints.isNullOrEmpty()
                ) {
                    errors += ValidationError(qid, "S8", "多选题不得携带 answerMode / booleanAnswer / 主观题字段")
                }
            }

            QuestionType.CODE_READING -> {
                validateChoiceOptionsAndAnswer(qid, question, errors)
                // S4: 必须显式指定 answerMode
                val ans = question.choiceAnswer.orEmpty()
                when (question.answerMode) {
                    null -> errors += ValidationError(qid, "S4", "代码阅读题必须显式指定 answerMode（SINGLE 或 MULTI）")
                    AnswerMode.SINGLE -> if (ans.size != 1) {
                        errors += ValidationError(qid, "S4", "answerMode=SINGLE 时答案必须恰好 1 项")
                    }
                    AnswerMode.MULTI -> if (ans.isEmpty()) {
                        errors += ValidationError(qid, "S4", "answerMode=MULTI 时答案至少 1 项")
                    }
                }
                if (question.booleanAnswer != null ||
                    !question.referenceAnswer.isNullOrBlank() || !question.keyPoints.isNullOrEmpty()
                ) {
                    errors += ValidationError(qid, "S8", "代码阅读题不得携带 booleanAnswer / 主观题字段")
                }
            }

            QuestionType.TRUE_FALSE -> {
                // S6: answer 为布尔值，且不携带 options / answerMode
                if (question.booleanAnswer == null) {
                    errors += ValidationError(qid, "S6", "判断题必须提供布尔值答案")
                }
                if (!question.options.isNullOrEmpty() || question.answerMode != null) {
                    errors += ValidationError(qid, "S6", "判断题不得携带 options 或 answerMode")
                }
                // S8
                if (!question.choiceAnswer.isNullOrEmpty() ||
                    !question.referenceAnswer.isNullOrBlank() || !question.keyPoints.isNullOrEmpty()
                ) {
                    errors += ValidationError(qid, "S8", "判断题不得携带选择题答案或主观题字段")
                }
            }

            QuestionType.SHORT_ANSWER, QuestionType.SCENARIO -> {
                // S7: referenceAnswer 非空；keyPoints 至少 1 项且每项非空
                if (question.referenceAnswer.isNullOrBlank()) {
                    errors += ValidationError(qid, "S7", "主观题参考答案不能为空")
                }
                val kp = question.keyPoints
                if (kp.isNullOrEmpty() || kp.any { it.isBlank() }) {
                    errors += ValidationError(qid, "S7", "主观题评分要点至少 1 项且每项不能为空")
                }
                // S8: 不得携带选择题/判断题字段
                if (!question.options.isNullOrEmpty() || question.answerMode != null ||
                    !question.choiceAnswer.isNullOrEmpty() || question.booleanAnswer != null
                ) {
                    errors += ValidationError(qid, "S8", "主观题不得携带 options / answerMode / 客观题答案")
                }
            }
        }

        return errors
    }

    /**
     * 校验整个题包文件（含 S10 唯一性约束）。
     */
    fun validateBatch(
        categoryIdsInFile: List<String>,
        existingCategoryIdsInDb: Set<String>,
        questions: List<Question>,
    ): List<ValidationError> {
        val errors = mutableListOf<ValidationError>()

        // S10: 分类 ID 唯一性
        val seenCategoryIds = mutableSetOf<String>()
        for (cid in categoryIdsInFile) {
            if (!seenCategoryIds.add(cid)) {
                errors += ValidationError(cid, "S10", "文件内分类 ID '$cid' 重复")
            }
        }

        // S10: 题目 ID 唯一性
        val seenQuestionIds = mutableSetOf<String>()
        for (q in questions) {
            if (!seenQuestionIds.add(q.id)) {
                errors += ValidationError(q.id, "S10", "文件内题目 ID '${q.id}' 重复")
            }
        }

        val allCategoryIds = existingCategoryIdsInDb + seenCategoryIds
        for (q in questions) {
            errors += validateQuestion(q, allCategoryIds)
        }
        return errors
    }

    private fun validateChoiceOptionsAndAnswer(
        qid: String,
        question: Question,
        errors: MutableList<ValidationError>,
    ) {
        val options = question.options.orEmpty()
        // S1: options 至少 2 项，key 不得重复，text 不为空
        if (options.size < 2) {
            errors += ValidationError(qid, "S1", "选择题选项至少需要 2 项")
        }
        val optionKeys = mutableSetOf<String>()
        for (opt in options) {
            if (opt.key.isBlank() || !optionKeys.add(opt.key)) {
                errors += ValidationError(qid, "S1", "选项 key '${opt.key}' 不能为空且不得重复")
            }
            if (opt.text.isBlank()) {
                errors += ValidationError(qid, "S1", "选项 '${opt.key}' 内容不能为空")
            }
        }

        // S3: answer 不得为空且不得有重复项
        val ans = question.choiceAnswer.orEmpty()
        if (ans.isEmpty()) {
            errors += ValidationError(qid, "S3", "选择题答案不能为空")
        } else if (ans.size != ans.toSet().size) {
            errors += ValidationError(qid, "S3", "选择题答案不得有重复项")
        }

        // S2: answer 中的每个 key 都必须在 options 中存在
        for (key in ans) {
            if (key !in optionKeys) {
                errors += ValidationError(qid, "S2", "答案 key '$key' 在 options 中不存在")
            }
        }
    }
}
