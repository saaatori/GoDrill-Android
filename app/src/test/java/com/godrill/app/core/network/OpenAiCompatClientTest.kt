package com.godrill.app.core.network

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OpenAiCompatClientTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun `parses plain json and clamps score`() {
        val raw = """{"score": 120, "hitPoints": ["a"], "missedPoints": [], "mistakes": [], "suggestions": "ok", "modelAnswer": "ans"}"""
        val parsed = OpenAiCompatClient.parseGradingPayload(raw, json)
        assertNotNull(parsed)
        assertEquals(100, parsed!!.score)
        assertEquals(listOf("a"), parsed.hitPoints)
    }

    @Test
    fun `extracts json wrapped in markdown code fence`() {
        val raw = "```json\n{\"score\": 75, \"hitPoints\": [\"p1\"]}\n```"
        val parsed = OpenAiCompatClient.parseGradingPayload(raw, json)
        assertNotNull(parsed)
        assertEquals(75, parsed!!.score)
        assertEquals(emptyList<String>(), parsed.missedPoints)
    }

    @Test
    fun `returns null on invalid json`() {
        assertNull(OpenAiCompatClient.parseGradingPayload("not a json", json))
    }

    @Test
    fun `maps http error codes accurately`() {
        assertEquals("API Key 无效或没有权限", OpenAiCompatClient.mapHttpError(401))
        assertEquals("账户余额不足", OpenAiCompatClient.mapHttpError(402))
        assertEquals("接口地址或模型名错误，请检查 Base URL 和模型名", OpenAiCompatClient.mapHttpError(404))
        assertEquals("请求过于频繁或额度用尽，请稍后再试", OpenAiCompatClient.mapHttpError(429))
        assertEquals("AI 服务暂时不可用（HTTP 503）", OpenAiCompatClient.mapHttpError(503))
    }
}
