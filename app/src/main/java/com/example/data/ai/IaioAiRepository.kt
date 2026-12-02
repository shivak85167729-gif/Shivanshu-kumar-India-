package com.example.data.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.example.data.local.ChatMessageEntity
import com.example.data.model.AppIdentity
import com.example.data.model.EducationBoard
import com.example.data.model.StudentProfile
import com.example.data.model.StudyLanguage
import com.example.firebase.ensureFirebaseAppInitialized
import com.google.firebase.Firebase
import com.google.firebase.ai.FirebaseAI
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

private const val TAG = "IaioAiRepository"

class AiNetworkUnavailableException(message: String) : Exception(message)

class IaioAiRepository(private val appContext: Context) {

    private fun getFirebaseAi(): FirebaseAI {
        val firebaseApp = ensureFirebaseAppInitialized(appContext)
            ?: throw IllegalStateException(
                "FirebaseApp could not be initialized for ${appContext.packageName}. Please check google-services.json configuration."
            )
        return Firebase.ai(app = firebaseApp)
    }

    private val defaultConfig by lazy {
        generationConfig {
            temperature = 0.65f
            topP = 0.95f
        }
    }

    fun streamChatReply(
        profile: StudentProfile,
        historyMessages: List<ChatMessageEntity>,
        userPrompt: String
    ): Flow<GenerateContentResponse> = flow {
        if (!isNetworkAvailable()) {
            throw AiNetworkUnavailableException(
                "No internet connection. Please enable Wi-Fi or mobile data and tap Retry. / इंटरनेट कनेक्शन उपलब्ध नहीं है। कृपया इंटरनेट चालू करें और पुनः प्रयास करें।"
            )
        }

        val firebaseAi = getFirebaseAi()

        val systemPrompt = buildEducationalSystemInstruction(profile)
        val history: List<Content> = historyMessages
            .filter { !it.isError && it.content.isNotBlank() }
            .takeLast(MAX_HISTORY_MESSAGES)
            .map { msg ->
                val role = if (msg.role == "model") "model" else "user"
                content(role = role) { text(msg.content) }
            }

        var emittedAnyText = false
        var primaryError: Exception? = null

        try {
            val primaryModel = firebaseAi.generativeModel(
                modelName = PRIMARY_MODEL_NAME,
                generationConfig = defaultConfig,
                systemInstruction = content { text(systemPrompt) }
            )
            val chat = primaryModel.startChat(history = history)
            chat.sendMessageStream(userPrompt).collect { chunk ->
                if (!chunk.text.isNullOrEmpty()) {
                    emittedAnyText = true
                }
                emit(chunk)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Primary model $PRIMARY_MODEL_NAME failed", e)
            primaryError = e
        }

        // Safe fallback if primary model failed before emitting text (and not an App Check 403 error)
        if (!emittedAnyText) {
            val isAppCheckFailure = primaryError?.message?.contains("403", ignoreCase = true) == true ||
                primaryError?.message?.contains("App Check", ignoreCase = true) == true

            if (isAppCheckFailure && primaryError != null) {
                throw primaryError
            }

            try {
                Log.w(TAG, "Falling back to $FALLBACK_MODEL_NAME")
                val fallbackModel = firebaseAi.generativeModel(
                    modelName = FALLBACK_MODEL_NAME,
                    generationConfig = defaultConfig,
                    systemInstruction = content { text(systemPrompt) }
                )
                val fallbackChat = fallbackModel.startChat(history = history)
                var fallbackEmitted = false
                fallbackChat.sendMessageStream(userPrompt).collect { chunk ->
                    if (!chunk.text.isNullOrEmpty()) {
                        fallbackEmitted = true
                    }
                    emit(chunk)
                }
                if (!fallbackEmitted) {
                    val unaryResponse = fallbackChat.sendMessage(userPrompt)
                    if (!unaryResponse.text.isNullOrBlank()) {
                        emit(unaryResponse)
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
        private const val PRIMARY_MODEL_NAME = "gemini-3.8-flash"
        private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
        private const val MAX_HISTORY_MESSAGES = 24
    }
}
