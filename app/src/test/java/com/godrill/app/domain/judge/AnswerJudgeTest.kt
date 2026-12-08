package com.godrill.app.domain.judge

import com.godrill.app.domain.model.AnswerMode
import com.godrill.app.domain.model.ChoiceResult
import com.godrill.app.domain.model.Question
import com.godrill.app.domain.model.QuestionOption
import com.godrill.app.domain.model.QuestionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerJudgeTest {

    private val judge = AnswerJudge()

    private val sampleOptions = listOf(
        QuestionOption("A", "Opt A"),
        QuestionOption("B", "Opt B"),
        QuestionOption("C", "Opt C"),
    )

    @Test
    fun `single choice correct and wrong`() {
        val q = Question(
            id = "s1",
            type = QuestionType.SINGLE_CHOICE,
            categoryId = "go-basic",
            difficulty = 1,
            stem = "stem",
            options = sampleOptions,
            choiceAnswer = listOf("B"),
        )
        val right = judge.judge(q, UserAnswer.Choice(setOf("B")))
        assertTrue(right.isCorrect)
        assertEquals(4, right.quality)

        val wrong = judge.judge(q, UserAnswer.Choice(setOf("A")))
        assertFalse(wrong.isCorrect)
        assertEquals(1, wrong.quality)
    }

    @Test
    fun `multi choice distinguishes CORRECT, MISSED, and WRONG`() {
        val q = Question(
            id = "m1",
            type = QuestionType.MULTI_CHOICE,
            categoryId = "go-basic",
            difficulty = 2,
            stem = "stem",
            options = sampleOptions,
            choiceAnswer = listOf("A", "B"),
        )
        val correct = judge.judge(q, UserAnswer.Choice(setOf("A", "B")))
        assertTrue(correct.isCorrect)
        assertEquals(ChoiceResult.CORRECT, correct.choiceResult)

        val missed = judge.judge(q, UserAnswer.Choice(setOf("A")))
        assertFalse(missed.isCorrect)
        assertEquals(ChoiceResult.MISSED, missed.choiceResult)
        assertEquals(1, missed.quality)

        val wrong = judge.judge(q, UserAnswer.Choice(setOf("A", "C")))
        assertFalse(wrong.isCorrect)
        assertEquals(ChoiceResult.WRONG, wrong.choiceResult)
    }

    @Test
    fun `true false judges boolean answer`() {
        val q = Question(
            id = "tf1",
            type = QuestionType.TRUE_FALSE,
            categoryId = "go-basic",
            difficulty = 1,
            stem = "stem",
            booleanAnswer = true,
        )
        assertTrue(judge.judge(q, UserAnswer.TrueFalse(true)).isCorrect)
        assertFalse(judge.judge(q, UserAnswer.TrueFalse(false)).isCorrect)
    }

    @Test
    fun `code reading respects explicit answerMode SINGLE and MULTI`() {
        val singleCode = Question(
            id = "c1",
            type = QuestionType.CODE_READING,
            categoryId = "go-basic",
            difficulty = 2,
            stem = "code",
            options = sampleOptions,
            answerMode = AnswerMode.SINGLE,
            choiceAnswer = listOf("B"),
        )
        assertTrue(judge.judge(singleCode, UserAnswer.Choice(setOf("B"))).isCorrect)
        assertFalse(judge.judge(singleCode, UserAnswer.Choice(setOf("A", "B"))).isCorrect)

        val multiCode = Question(
            id = "c2",
            type = QuestionType.CODE_READING,
            categoryId = "go-basic",
            difficulty = 2,
            stem = "code",
            options = sampleOptions,
            answerMode = AnswerMode.MULTI,
            choiceAnswer = listOf("A", "C"),
        )
        assertEquals(ChoiceResult.MISSED, judge.judge(multiCode, UserAnswer.Choice(setOf("A"))).choiceResult)
        assertEquals(ChoiceResult.CORRECT, judge.judge(multiCode, UserAnswer.Choice(setOf("A", "C"))).choiceResult)
    }
}
