package com.example

import com.example.data.ai.GeminiRestHelper
import com.example.data.ai.SseEventAccumulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiRestHelperTest {

    @Test
    fun isValidApiKey_rejectsBlankAndPlaceholders() {
        assertFalse(GeminiRestHelper.isValidApiKey(null))
        assertFalse(GeminiRestHelper.isValidApiKey(""))
        assertFalse(GeminiRestHelper.isValidApiKey("   "))
        assertFalse(GeminiRestHelper.isValidApiKey("MY_GEMINI_API_KEY"))
        assertFalse(GeminiRestHelper.isValidApiKey("YOUR_API_KEY"))
        assertTrue(GeminiRestHelper.isValidApiKey("AIzaTestKeyExample12345"))
    }

    @Test
    fun buildUrls_useExpectedGeminiEndpoints() {
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:streamGenerateContent?alt=sse",
            GeminiRestHelper.buildStreamUrl("gemini-3.8-flash")
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent",
            GeminiRestHelper.buildGenerateUrl("gemini-3.5-flash-lite")
        )
    }

    @Test
    fun isAuthOrKeyError_detectsAuthStatusAndHttpCodes() {
        assertTrue(GeminiRestHelper.isAuthOrKeyError(401, ""))
        assertTrue(GeminiRestHelper.isAuthOrKeyError(403, ""))
        assertTrue(GeminiRestHelper.isAuthOrKeyError(400, "API key not valid. Please pass a valid API key."))
        assertTrue(GeminiRestHelper.isAuthOrKeyError(400, "API_KEY_INVALID"))
        assertFalse(GeminiRestHelper.isAuthOrKeyError(429, "RESOURCE_EXHAUSTED"))
        assertFalse(GeminiRestHelper.isAuthOrKeyError(500, "Internal error"))
    }

    @Test
    fun sseAccumulator_handlesSingleAndMultilineEvents() {
        val acc = SseEventAccumulator()
        assertNull(acc.onLine("data: {\"text\":\"Hello\"}"))
        assertEquals("{\"text\":\"Hello\"}", acc.onLine(""))

        assertNull(acc.onLine("data: {\"part\":1,"))
        assertNull(acc.onLine("data: \"part2\":2}"))
        assertEquals("{\"part\":1,\n\"part2\":2}", acc.onLine(""))

        assertNull(acc.onLine("data: [DONE]"))
        assertNull(acc.onLine(null))
    }
}
