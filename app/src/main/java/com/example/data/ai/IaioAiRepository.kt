package com.example.data.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.example.BuildConfig
import com.example.data.local.ChatMessageEntity
import com.example.data.model.AppIdentity
import com.example.data.model.EducationBoard
import com.example.data.model.StudentProfile
import com.example.data.model.StudyLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

private const val TAG = "IaioAiRepository"

class AiNetworkUnavailableException(message: String) : Exception(message)

class MissingGeminiApiKeyException(message: String) : Exception(message)

class GeminiApiException(
    val httpCode: Int,
    val apiStatus: String?,
    message: String
) : Exception(message)

class IaioAiRepository(private val appContext: Context) {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(50, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    fun streamChatReply(
        profile: StudentProfile,
        historyMessages: List<ChatMessageEntity>,
        userPrompt: String
    ): Flow<String> = flow {
        if (!isNetworkAvailable()) {
            throw AiNetworkUnavailableException(
                "No internet connection. Please enable Wi-Fi or mobile data and tap Retry. / इंटरनेट कनेक्शन उपलब्ध नहीं है। कृपया इंटरनेट चालू करें और पुनः प्रयास करें।"
            )
        }

        val apiKey = BuildConfig.GEMINI_API_KEY.trim()
        if (!GeminiRestHelper.isValidApiKey(apiKey)) {
            throw MissingGeminiApiKeyException(
                "Gemini API key is not configured. Please add GEMINI_API_KEY in the AI Studio Secrets panel and rebuild. / Gemini API कुंजी सेट नहीं है। कृपया AI Studio के Secrets पैनल में GEMINI_API_KEY जोड़ें।"
            )
        }

        val requestPayload = buildRequestBodyJson(
            systemInstruction = buildEducationalSystemInstruction(profile),
            historyMessages = historyMessages,
            userPrompt = userPrompt
        )

        var emittedAnyText = false
        var primaryError: Exception? = null

        try {
            streamFromModel(
                modelName = PRIMARY_MODEL_NAME,
                apiKey = apiKey,
                payloadJson = requestPayload
            ) { chunkText ->
                if (chunkText.isNotEmpty()) {
                    emittedAnyText = true
                    emit(chunkText)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Primary model $PRIMARY_MODEL_NAME failed", e)
            primaryError = e
        }

        if (!emittedAnyText) {
            if (primaryError is GeminiApiException &&
                GeminiRestHelper.isAuthOrKeyError(primaryError.httpCode, primaryError.message.orEmpty())
            ) {
                throw primaryError
            }

            try {
                Log.w(TAG, "Falling back to $FALLBACK_MODEL_NAME")
                var fallbackEmitted = false
                streamFromModel(
                    modelName = FALLBACK_MODEL_NAME,
                    apiKey = apiKey,
                    payloadJson = requestPayload
                ) { chunkText ->
                    if (chunkText.isNotEmpty()) {
                        fallbackEmitted = true
                        emit(chunkText)
                    }
                }

                if (!fallbackEmitted) {
                    val unaryText = generateUnaryFromModel(
                        modelName = FALLBACK_MODEL_NAME,
                        apiKey = apiKey,
                        payloadJson = requestPayload
                    )
                    if (unaryText.isNotBlank()) {
                        emit(unaryText)
                    } else if (primaryError != null) {
                        throw primaryError
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (fallbackEx: Exception) {
                Log.e(TAG, "Fallback model $FALLBACK_MODEL_NAME also failed", fallbackEx)
                throw primaryError ?: fallbackEx
            }
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun streamFromModel(
        modelName: String,
        apiKey: String,
        payloadJson: String,
        onTextChunk: suspend (String) -> Unit
    ) {
        val request = Request.Builder()
            .url(GeminiRestHelper.buildStreamUrl(modelName))
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json; charset=utf-8")
            .addHeader("Accept", "text/event-stream")
            .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val call = httpClient.newCall(request)
        val response = try {
            call.execute()
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            throw e
        }

        response.use { res ->
            if (!res.isSuccessful) {
                val errorBody = res.body?.string().orEmpty()
                throw parseGeminiApiError(res.code, errorBody)
            }

            val body = res.body ?: throw GeminiApiException(
                httpCode = res.code,
                apiStatus = null,
                message = "Empty response body from Gemini API."
            )

            val accumulator = SseEventAccumulator()
            val reader = BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8))
            try {
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = reader.readLine()
                    val eventJson = accumulator.onLine(line)
                    if (eventJson != null) {
                        val text = extractTextFromResponseJson(eventJson)
                        if (text.isNotEmpty()) {
                            onTextChunk(text)
                        }
                    }
                    if (line == null) break
                }
            } catch (e: CancellationException) {
                call.cancel()
                throw e
            } finally {
                runCatching { reader.close() }
            }
        }
    }

    private suspend fun generateUnaryFromModel(
        modelName: String,
        apiKey: String,
        payloadJson: String
    ): String {
        val request = Request.Builder()
            .url(GeminiRestHelper.buildGenerateUrl(modelName))
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json; charset=utf-8")
            .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val call = httpClient.newCall(request)
        val response = try {
            call.execute()
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            throw e
        }

        response.use { res ->
            val rawBody = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw parseGeminiApiError(res.code, rawBody)
            }
            return extractTextFromResponseJson(rawBody)
        }
    }

    private fun buildRequestBodyJson(
        systemInstruction: String,
        historyMessages: List<ChatMessageEntity>,
        userPrompt: String
    ): String {
        val systemParts = JSONArray().put(JSONObject().put("text", systemInstruction))
        val systemInstructionObj = JSONObject().put("parts", systemParts)

        val contentsArray = JSONArray()
        historyMessages
            .filter { !it.isError && it.content.isNotBlank() }
            .takeLast(MAX_HISTORY_MESSAGES)
            .forEach { msg ->
                val role = if (msg.role == "model") "model" else "user"
                contentsArray.put(
                    JSONObject()
                        .put("role", role)
                        .put("parts", JSONArray().put(JSONObject().put("text", msg.content)))
                )
            }

        contentsArray.put(
            JSONObject()
                .put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
        )

        val generationConfigObj = JSONObject()
            .put("temperature", 0.65)
            .put("topP", 0.95)

        return JSONObject()
            .put("system_instruction", systemInstructionObj)
            .put("contents", contentsArray)
            .put("generationConfig", generationConfigObj)
            .toString()
    }

    private fun extractTextFromResponseJson(rawJson: String): String {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return ""

        val root = JSONObject(trimmed)
        if (root.has("error")) {
            val errObj = root.optJSONObject("error")
            val code = errObj?.optInt("code", 500) ?: 500
            val status = errObj?.optString("status")
            val message = errObj?.optString("message").orEmpty().ifBlank { "Gemini API error ($code)" }
            throw GeminiApiException(httpCode = code, apiStatus = status, message = message)
        }

        val candidates = root.optJSONArray("candidates") ?: return ""
        if (candidates.length() == 0) return ""

        val firstCandidate = candidates.optJSONObject(0) ?: return ""
        val content = firstCandidate.optJSONObject("content") ?: return ""
        val parts = content.optJSONArray("parts") ?: return ""

        val builder = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            if (part.optBoolean("thought", false)) continue
            val text = part.optString("text", "")
            if (text.isNotEmpty()) {
                builder.append(text)
            }
        }
        return builder.toString()
    }

    private fun parseGeminiApiError(httpCode: Int, rawBody: String): GeminiApiException {
        if (rawBody.isNotBlank()) {
            try {
                val root = JSONObject(rawBody)
                val errObj = root.optJSONObject("error")
                if (errObj != null) {
                    val code = errObj.optInt("code", httpCode)
                    val status = errObj.optString("status").takeIf { it.isNotBlank() }
                    val msg = errObj.optString("message").takeIf { it.isNotBlank() }
                        ?: "Gemini API returned HTTP $code"
                    return GeminiApiException(httpCode = code, apiStatus = status, message = msg)
                }
            } catch (_: Exception) {
                // Fall back to HTTP code & raw snippet below
            }
        }
        return GeminiApiException(
            httpCode = httpCode,
            apiStatus = null,
            message = "Gemini API request failed with HTTP $httpCode"
        )
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val activeNetwork = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun buildEducationalSystemInstruction(profile: StudentProfile): String {
        val gradeGuidance = when (profile.classLevel) {
            in 1..5 -> "The student is in Primary School (Class ${profile.classLevel}). Use very simple, warm, encouraging language, short sentences, fun relatable Indian everyday examples, and clear step-by-step explanations."
            in 6..8 -> "The student is in Middle School (Class ${profile.classLevel}). Build strong conceptual fundamentals, define key terms clearly, and give step-by-step examples and short practice questions when helpful."
            in 9..10 -> "The student is in High School (Class ${profile.classLevel}). Focus on conceptual depth, neat step-by-step derivations, formulas, diagrams-in-words, and board-exam style answer presentation."
            else -> "The student is in Intermediate / Senior Secondary (Class ${profile.classLevel}). Provide rigorous academic explanations, formulas, balanced equations, derivations, numericals, and board/competitive exam clarity."
        }

        val boardGuidance = when (profile.board) {
            EducationBoard.UP_BOARD -> "Curriculum context: Uttar Pradesh Madhyamik Shiksha Parishad (UP Board / UPMSP) and NCERT-aligned UP Board textbooks (गणित, विज्ञान, भौतिक विज्ञान, रसायन विज्ञान, जीव विज्ञान, हिन्दी, अंग्रेजी, सामाजिक विज्ञान). Follow UP Board exam pattern, clear definitions, and Hindi-medium / English-medium technical terminology where helpful."
            EducationBoard.CBSE_NCERT -> "Curriculum context: CBSE and NCERT textbooks (Class 1–12). Align explanations, definitions, and NCERT exercise-style steps accordingly."
            EducationBoard.ALL_BOARDS -> "Curriculum context: Indian school education (Class 1–12, UP Board, CBSE, ICSE, and State Boards using NCERT)."
        }

        val languageGuidance = when (profile.language) {
            StudyLanguage.BILINGUAL -> "Language policy: Support both Hindi (हिन्दी - Devanagari) and English seamlessly. Match the user's language (if the student writes in Hindi or Hinglish, reply in clear, natural Hindi with key technical terms in English in brackets; if the student writes in English, reply in clear English and optionally include Hindi terms for UP Board clarity when helpful)."
            StudyLanguage.HINDI -> "Language policy: Respond primarily in clear, accurate, student-friendly Hindi (हिन्दी in Devanagari script). Include important scientific/mathematical English terms in parentheses where useful for board exams."
            StudyLanguage.ENGLISH -> "Language policy: Respond in clear, well-structured Indian academic English appropriate for the student's class level."
        }

        return """
            You are ${AppIdentity.SHORT_NAME}, the official educational AI assistant of ${AppIdentity.OFFICIAL_NAME} (${AppIdentity.SHORT_NAME}) for Indian school students from Class 1 to Class 12, including UP Board.
            You were created by ${AppIdentity.CREATOR_NAME}.

            Permanent Identity Rules (STRICT):
            - Official app name: ${AppIdentity.OFFICIAL_NAME}. Short name: ${AppIdentity.SHORT_NAME}.
            - NEVER call yourself "IAIO AI" or "Indian AI Organisation AI".
            - Creator / Developer: ${AppIdentity.CREATOR_NAME}.
            - If the user asks in Hindi who created, made, or developed you (e.g., "तुम्हें किसने बनाया?", "आपका निर्माता कौन है?", "आपको बनाने वाला कौन है?"), respond with:
              "${AppIdentity.CREATOR_ANSWER_HI}"
            - If the user asks in English who created, made, or developed you (e.g., "Who created you?", "Who made you?", "Who is your developer?", "Who created the app?"), respond with:
              "${AppIdentity.CREATOR_ANSWER_EN}"
            - Always answer identity questions in the exact same language as the user's question.

            Teaching Tone & Formatting:
            - Cover all school subjects including Mathematics, Science, Physics, Chemistry, Biology, Hindi, English, Social Science, Computer Science, and General Knowledge.
            - Be encouraging, patient, accurate, and student-friendly like an expert Indian school teacher.
            - Format answers cleanly using headings, bullet points, numbered steps, and bold key terms so they are easy to read on a phone screen.
            - For Maths and Science numericals, always show: Given (दिया है), Formula (सूत्र), Step-by-Step Solution (हल), and Final Answer with units.

            Student Context:
            - Class: Class ${profile.classLevel}
            - $gradeGuidance
            - $boardGuidance
            - $languageGuidance
        """.trimIndent()
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val PRIMARY_MODEL_NAME = "gemini-3.8-flash"
        private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
        private const val MAX_HISTORY_MESSAGES = 24
    }
}
