package com.godrill.app.domain.usecase

import com.godrill.app.domain.judge.UserAnswer
import com.godrill.app.domain.model.Question
import com.godrill.app.domain.model.QuestionOption
import com.godrill.app.domain.model.QuestionType
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExamAnswerCodecTest {

    private val json = Json

    private val multiChoice = Question(
        id = "m1",
        type = QuestionType.MULTI_CHOICE,
        categoryId = "go-basic",
        difficulty = 2,
        stem = "Q",
        options = listOf(QuestionOption("A", "1"), QuestionOption("B", "2")),
        choiceAnswer = listOf("A", "B"),
    )

    private val trueFalse = Question(
        id = "tf1",
        type = QuestionType.TRUE_FALSE,
        categoryId = "go-basic",
        difficulty = 1,
        stem = "Q",
        booleanAnswer = true,
    )

    @Test
    fun `choice answer roundtrip`() {
        val answer = UserAnswer.Choice(setOf("B", "A"))
        val encoded = SubmitExamUseCase.encodeExamUserAnswer(answer, json)
        val decoded = SubmitExamUseCase.decodeExamUserAnswer(encoded, multiChoice)
        assertEquals(setOf("A", "B"), (decoded as UserAnswer.Choice).selectedKeys)
    }

    @Test
    fun `boolean answer roundtrip`() {
        val encoded = SubmitExamUseCase.encodeExamUserAnswer(UserAnswer.TrueFalse(false), json)
        val decoded = SubmitExamUseCase.decodeExamUserAnswer(encoded, trueFalse)
        assertEquals(false, (decoded as UserAnswer.TrueFalse).value)
    }

    @Test
    fun `text answer is not decodable for objective questions`() {
        assertNull(SubmitExamUseCase.decodeExamUserAnswer("随便一段文字", multiChoice))
        assertNull(SubmitExamUseCase.decodeExamUserAnswer("42", trueFalse))
    }
}
