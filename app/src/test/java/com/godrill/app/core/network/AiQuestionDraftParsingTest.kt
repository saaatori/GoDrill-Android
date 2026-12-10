package com.godrill.app.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiQuestionDraftParsingTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun `parses object with questions array`() {
        val raw = """
            {"questions": [
              {"stem": "题干1", "options": [{"key":"A","text":"1"},{"key":"B","text":"2"}], "answer": ["A"], "explanation": "解析", "tags": ["高频"]},
              {"stem": "题干2", "referenceAnswer": "参考", "keyPoints": ["要点1"]}
            ]}
        """.trimIndent()
        val drafts = OpenAiCompatClient.parseQuestionDrafts(raw, json)
        assertEquals(2, drafts.size)
        assertEquals("题干1", drafts[0].stem)
        assertEquals(listOf("A"), drafts[0].answer!!.jsonArrayKeys())
        assertEquals(listOf("要点1"), drafts[1].keyPoints)
    }

    @Test
    fun `parses bare array and markdown-wrapped output`() {
        val bare = """[{"stem": "题干"}]"""
        assertEquals(1, OpenAiCompatClient.parseQuestionDrafts(bare, json).size)

        val wrapped = "```json\n[{\"stem\": \"题干\"}]\n```"
        assertEquals(1, OpenAiCompatClient.parseQuestionDrafts(wrapped, json).size)
    }

    @Test
    fun `returns empty list on invalid content`() {
        assertTrue(OpenAiCompatClient.parseQuestionDrafts("这不是 JSON", json).isEmpty())
        assertTrue(OpenAiCompatClient.parseQuestionDrafts("{\"foo\": 1}", json).isEmpty())
    }

    private fun kotlinx.serialization.json.JsonElement.jsonArrayKeys(): List<String> =
        (this as kotlinx.serialization.json.JsonArray).map { it.jsonPrimitive.content }

}
