package com.godrill.app.domain.validator

import com.godrill.app.domain.model.AnswerMode
import com.godrill.app.domain.model.Question
import com.godrill.app.domain.model.QuestionOption
import com.godrill.app.domain.model.QuestionType
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionValidatorTest {

    private val validator = QuestionValidator()
    private val cats = setOf("go-basic", "redis")
    private val opts = listOf(QuestionOption("A", "1"), QuestionOption("B", "2"))

    @Test
    fun `valid questions pass all rules`() {
        val single = Question(
            id = "q1", type = QuestionType.SINGLE_CHOICE, categoryId = "go-basic",
            difficulty = 1, stem = "Q?", options = opts, choiceAnswer = listOf("A"),
        )
        val tf = Question(
            id = "q2", type = QuestionType.TRUE_FALSE, categoryId = "go-basic",
            difficulty = 1, stem = "TF?", booleanAnswer = false,
        )
        val codeMulti = Question(
            id = "q3", type = QuestionType.CODE_READING, categoryId = "go-basic",
            difficulty = 2, stem = "Code?", options = opts, answerMode = AnswerMode.MULTI, choiceAnswer = listOf("A"),
        )
        val shortAns = Question(
            id = "q4", type = QuestionType.SHORT_ANSWER, categoryId = "redis",
            difficulty = 2, stem = "Explain?", referenceAnswer = "Ref", keyPoints = listOf("P1"),
        )

        assertTrue(validator.validateQuestion(single, cats).isEmpty())
        assertTrue(validator.validateQuestion(tf, cats).isEmpty())
        assertTrue(validator.validateQuestion(codeMulti, cats).isEmpty())
        assertTrue(validator.validateQuestion(shortAns, cats).isEmpty())
    }

    @Test
    fun `detects S1 S2 S3 S4 S5 S6 S7 S8 S9 S10 violations`() {
        // S1 & S2 & S3
        val badChoice = Question(
            id = "b1", type = QuestionType.MULTI_CHOICE, categoryId = "go-basic",
            difficulty = 1, stem = "Q",
            options = listOf(QuestionOption("A", "1"), QuestionOption("A", "")),
            choiceAnswer = listOf("Z", "Z"),
        )
        val e1 = validator.validateQuestion(badChoice, cats).map { it.rule }.toSet()
        assertTrue("S1" in e1 && "S2" in e1 && "S3" in e1)

        // S4: CODE_READING without answerMode
        val badCode = Question(
            id = "b2", type = QuestionType.CODE_READING, categoryId = "go-basic",
            difficulty = 2, stem = "Q", options = opts, choiceAnswer = listOf("A"),
        )
        assertTrue(validator.validateQuestion(badCode, cats).any { it.rule == "S4" })

        // S5: SINGLE_CHOICE with 2 answers
        val badSingle = Question(
            id = "b3", type = QuestionType.SINGLE_CHOICE, categoryId = "go-basic",
            difficulty = 1, stem = "Q", options = opts, choiceAnswer = listOf("A", "B"),
        )
        assertTrue(validator.validateQuestion(badSingle, cats).any { it.rule == "S5" })

        // S6: TRUE_FALSE with options
        val badTf = Question(
            id = "b4", type = QuestionType.TRUE_FALSE, categoryId = "go-basic",
            difficulty = 1, stem = "Q", booleanAnswer = true, options = opts,
        )
        assertTrue(validator.validateQuestion(badTf, cats).any { it.rule == "S6" })

        // S7 & S8: SHORT_ANSWER missing keyPoints and carrying options
        val badShort = Question(
            id = "b5", type = QuestionType.SHORT_ANSWER, categoryId = "redis",
            difficulty = 2, stem = "Q", referenceAnswer = "", keyPoints = emptyList(), options = opts,
        )
        val eShort = validator.validateQuestion(badShort, cats).map { it.rule }.toSet()
        assertTrue("S7" in eShort && "S8" in eShort)

        // S9: unknown category
        val badCat = Question(
            id = "b6", type = QuestionType.TRUE_FALSE, categoryId = "missing",
            difficulty = 1, stem = "Q", booleanAnswer = true,
        )
        assertTrue(validator.validateQuestion(badCat, cats).any { it.rule == "S9" })

        // S10: duplicate IDs in batch
        val dupBatch = validator.validateBatch(
            categoryIdsInFile = listOf("c1", "c1"),
            existingCategoryIdsInDb = cats,
            questions = listOf(
                Question("dup", QuestionType.TRUE_FALSE, "go-basic", 1, "Q", booleanAnswer = true),
                Question("dup", QuestionType.TRUE_FALSE, "go-basic", 1, "Q2", booleanAnswer = false),
            ),
        )
        assertTrue(dupBatch.count { it.rule == "S10" } >= 2)
    }
}
