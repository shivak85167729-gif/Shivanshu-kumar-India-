package com.example.data.ai

internal object GeminiRestHelper {
    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
    private const val PLACEHOLDER_KEY = "MY_GEMINI_API_KEY"

    fun isValidApiKey(rawKey: String?): Boolean {
        val trimmed = rawKey?.trim().orEmpty()
        return trimmed.isNotEmpty() &&
            !trimmed.equals(PLACEHOLDER_KEY, ignoreCase = true) &&
            !trimmed.startsWith("YOUR_", ignoreCase = true)
    }

    fun buildStreamUrl(modelName: String): String =
        "$BASE_URL/$modelName:streamGenerateContent?alt=sse"

    fun buildGenerateUrl(modelName: String): String =
        "$BASE_URL/$modelName:generateContent"

    fun isAuthOrKeyError(httpCode: Int, details: String): Boolean {
        if (httpCode == 401 || httpCode == 403) return true
        return details.contains("API_KEY_INVALID", ignoreCase = true) ||
            details.contains("API key not valid", ignoreCase = true) ||
            details.contains("PERMISSION_DENIED", ignoreCase = true) ||
            details.contains("UNAUTHENTICATED", ignoreCase = true)
    }
}

internal class SseEventAccumulator {
    private val dataBuffer = StringBuilder()

    /**
     * Feeds a single SSE line (or null on EOF). Returns a complete event payload string
     * when a blank delimiter line or EOF flushes buffered `data:` lines, or null otherwise.
     */
    fun onLine(line: String?): String? {
        if (line == null) {
            return flushBuffer()
        }
        val normalized = line.removeSuffix("\r")
        if (normalized.isEmpty()) {
            return flushBuffer()
        }
        if (normalized.startsWith("data:")) {
            val payload = normalized.removePrefix("data:").trimStart()
            if (payload == "[DONE]") {
                return null
            }
            if (dataBuffer.isNotEmpty()) {
                dataBuffer.append('\n')
            }
            dataBuffer.append(payload)
        }
        return null
    }

    private fun flushBuffer(): String? {
        if (dataBuffer.isEmpty()) return null
        val event = dataBuffer.toString()
        dataBuffer.setLength(0)
        return event
    }
}
