package com.godrill.app.domain.judge

import com.godrill.app.domain.model.AnswerMode
import com.godrill.app.domain.model.ChoiceResult
import com.godrill.app.domain.model.Question
import com.godrill.app.domain.model.QuestionType
import javax.inject.Inject
import javax.inject.Singleton

sealed interface UserAnswer {
    data class Choice(val selectedKeys: Set<String>) : UserAnswer
    data class TrueFalse(val value: Boolean) : UserAnswer
    data class Text(val content: String) : UserAnswer
}

data class JudgeResult(
    val isCorrect: Boolean,
    val choiceResult: ChoiceResult? = null,
    val quality: Int,
)

/**
 * 客观题判分纯函数（§9.3）。
 */
@Singleton
class AnswerJudge @Inject constructor() {

    fun judge(question: Question, userAnswer: UserAnswer): JudgeResult {
        return when (question.type) {
            QuestionType.SINGLE_CHOICE -> {
                val selected = (userAnswer as? UserAnswer.Choice)?.selectedKeys.orEmpty()
                val expected = question.choiceAnswer.orEmpty().toSet()
                val correct = selected.size == 1 && selected == expected
                JudgeResult(
                    isCorrect = correct,
                    choiceResult = if (correct) ChoiceResult.CORRECT else ChoiceResult.WRONG,
                    quality = if (correct) QUALITY_CORRECT else QUALITY_WRONG,
                )
            }

            QuestionType.TRUE_FALSE -> {
                val selected = (userAnswer as? UserAnswer.TrueFalse)?.value
                val correct = selected != null && selected == question.booleanAnswer
                JudgeResult(
                    isCorrect = correct,
                    choiceResult = null,
                    quality = if (correct) QUALITY_CORRECT else QUALITY_WRONG,
                )
            }

            QuestionType.MULTI_CHOICE -> judgeMulti(question, userAnswer)

            QuestionType.CODE_READING -> {
                when (question.answerMode) {
                    AnswerMode.MULTI -> judgeMulti(question, userAnswer)
                    AnswerMode.SINGLE, null -> {
                        val selected = (userAnswer as? UserAnswer.Choice)?.selectedKeys.orEmpty()
                        val expected = question.choiceAnswer.orEmpty().toSet()
                        val correct = selected.size == 1 && selected == expected
                        JudgeResult(
                            isCorrect = correct,
                            choiceResult = if (correct) ChoiceResult.CORRECT else ChoiceResult.WRONG,
                            quality = if (correct) QUALITY_CORRECT else QUALITY_WRONG,
                        )
                    }
                }
            }

            QuestionType.SHORT_ANSWER, QuestionType.SCENARIO -> {
                error("主观题不通过 AnswerJudge 自动判分")
            }
        }
    }

    private fun judgeMulti(question: Question, userAnswer: UserAnswer): JudgeResult {
        val selected = (userAnswer as? UserAnswer.Choice)?.selectedKeys.orEmpty()
        val expected = question.choiceAnswer.orEmpty().toSet()
        val choiceResult = when {
            selected == expected && expected.isNotEmpty() -> ChoiceResult.CORRECT
            selected.isNotEmpty() && expected.containsAll(selected) -> ChoiceResult.MISSED
            else -> ChoiceResult.WRONG
        }
        val correct = choiceResult == ChoiceResult.CORRECT
        return JudgeResult(
            isCorrect = correct,
            choiceResult = choiceResult,
            quality = if (correct) QUALITY_CORRECT else QUALITY_WRONG,
        )
    }

    companion object {
        const val QUALITY_CORRECT = 4
        const val QUALITY_WRONG = 1
    }
}
