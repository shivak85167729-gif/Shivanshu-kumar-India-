package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiNetworkUnavailableException
import com.example.data.ai.GeminiApiException
import com.example.data.ai.GeminiRestHelper
import com.example.data.ai.MissingGeminiApiKeyException
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.example.data.model.AppIdentity
import com.example.data.model.EducationBoard
import com.example.data.model.StudentProfile
import com.example.data.model.StudyLanguage
import com.example.data.preferences.StudentPreferencesRepository
import com.example.data.repository.ChatRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val TAG = "ChatViewModel"
private const val AI_TIMEOUT_MS = 60_000L

sealed interface StreamingUiState {
    data object Idle : StreamingUiState
    data class Connecting(val sessionId: String) : StreamingUiState
    data class Streaming(val sessionId: String, val partialText: String) : StreamingUiState
    data class Error(val sessionId: String?, val message: String) : StreamingUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val chatRepository: ChatRepository,
    private val preferencesRepository: StudentPreferencesRepository
) : ViewModel() {

    val sessions: StateFlow<List<ChatSessionEntity>> = chatRepository.observeSessions()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val studentProfile: StateFlow<StudentProfile> = preferencesRepository.studentProfile
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = StudentProfile()
        )

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    val messages: StateFlow<List<ChatMessageEntity>> = _activeSessionId
        .flatMapLatest { sessionId ->
            if (sessionId == null) flowOf(emptyList())
            else chatRepository.observeMessages(sessionId)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    private val _composerText = MutableStateFlow("")
    val composerText: StateFlow<String> = _composerText.asStateFlow()

    private val _streamingState = MutableStateFlow<StreamingUiState>(StreamingUiState.Idle)
    val streamingState: StateFlow<StreamingUiState> = _streamingState.asStateFlow()

    private var activeGenerationJob: Job? = null
    private var stoppedByUser = false

    fun onComposerTextChange(value: String) {
        _composerText.value = value
    }

    fun updateStudentProfile(profile: StudentProfile) {
        viewModelScope.launch {
            preferencesRepository.updateProfile(profile)
            val currentSessionId = _activeSessionId.value
            if (currentSessionId != null) {
                chatRepository.updateSessionProfile(currentSessionId, profile)
            }
        }
    }

    fun startNewChat() {
        cancelActiveStream(userRequested = false)
        _activeSessionId.value = null
        _streamingState.value = StreamingUiState.Idle
    }

    fun selectSession(sessionId: String) {
        if (_activeSessionId.value == sessionId) return
        cancelActiveStream(userRequested = false)
        _activeSessionId.value = sessionId
        _streamingState.value = StreamingUiState.Idle

        viewModelScope.launch {
            val session = chatRepository.getSession(sessionId)
            if (session != null) {
                preferencesRepository.updateProfile(
                    StudentProfile(
                        classLevel = session.classLevel.coerceIn(1, 12),
                        board = EducationBoard.fromCode(session.boardCode),
                        language = StudyLanguage.fromCode(session.languageCode)
                    )
                )
            }
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            if (_activeSessionId.value == sessionId) {
                cancelActiveStream(userRequested = false)
                _activeSessionId.value = null
                _streamingState.value = StreamingUiState.Idle
            }
            chatRepository.deleteSession(sessionId)
        }
    }

    fun dismissError() {
        if (_streamingState.value is StreamingUiState.Error) {
            _streamingState.value = StreamingUiState.Idle
        }
    }

    fun stopGenerating() {
        cancelActiveStream(userRequested = true)
        _streamingState.value = StreamingUiState.Idle
    }

    fun sendMessage(overridePrompt: String? = null) {
        val rawPrompt = (overridePrompt ?: _composerText.value).trim()
        if (rawPrompt.isEmpty()) return
        if (_streamingState.value is StreamingUiState.Connecting ||
            _streamingState.value is StreamingUiState.Streaming
        ) {
            return
        }

        if (overridePrompt == null) {
            _composerText.value = ""
        }

        val profile = studentProfile.value
        stoppedByUser = false

        activeGenerationJob = viewModelScope.launch {
            var targetSessionId = _activeSessionId.value
            try {
                if (targetSessionId == null) {
                    val newSession = chatRepository.createSession(rawPrompt, profile)
                    targetSessionId = newSession.id
                    _activeSessionId.value = targetSessionId
                }

                val historyBeforePrompt = chatRepository.getMessages(targetSessionId)
                chatRepository.saveUserMessage(targetSessionId, rawPrompt)

                streamAssistantResponse(
                    sessionId = targetSessionId,
                    profile = profile,
                    historyBeforePrompt = historyBeforePrompt,
                    prompt = rawPrompt
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initiate chat message", e)
                _streamingState.value = StreamingUiState.Error(
                    sessionId = targetSessionId,
                    message = formatFriendlyError(e)
                )
            } finally {
                if (_streamingState.value is StreamingUiState.Connecting ||
                    _streamingState.value is StreamingUiState.Streaming
                ) {
                    _streamingState.value = StreamingUiState.Idle
                }
            }
        }
    }

    fun regenerateLastResponse() {
        val sessionId = _activeSessionId.value ?: return
        if (_streamingState.value is StreamingUiState.Connecting ||
            _streamingState.value is StreamingUiState.Streaming
        ) {
            return
        }

        val profile = studentProfile.value
        stoppedByUser = false

        activeGenerationJob = viewModelScope.launch {
            try {
                // Always fetch the authoritative messages directly from Room so retry never sees stale Flow state
                val currentMessages = chatRepository.getMessages(sessionId)
                val lastUserIndex = currentMessages.indexOfLast { it.role == "user" }
                if (lastUserIndex == -1) {
                    _streamingState.value = StreamingUiState.Idle
                    return@launch
                }

                val lastUserMessage = currentMessages[lastUserIndex]
                val historyBeforePrompt = currentMessages.subList(0, lastUserIndex)
                val trailingMessages = currentMessages.subList(lastUserIndex + 1, currentMessages.size)
                trailingMessages.forEach { chatRepository.deleteMessage(it.id) }

                streamAssistantResponse(
                    sessionId = sessionId,
                    profile = profile,
                    historyBeforePrompt = historyBeforePrompt,
                    prompt = lastUserMessage.content
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to regenerate response", e)
                _streamingState.value = StreamingUiState.Error(
                    sessionId = sessionId,
                    message = formatFriendlyError(e)
                )
            } finally {
                if (_streamingState.value is StreamingUiState.Connecting ||
                    _streamingState.value is StreamingUiState.Streaming
                ) {
                    _streamingState.value = StreamingUiState.Idle
                }
            }
        }
    }

    private suspend fun streamAssistantResponse(
        sessionId: String,
        profile: StudentProfile,
        historyBeforePrompt: List<ChatMessageEntity>,
        prompt: String
    ) {
        val creatorAnswer = AppIdentity.matchCreatorQuestion(prompt)
        if (creatorAnswer != null) {
            streamFixedIdentityReply(sessionId = sessionId, reply = creatorAnswer)
            return
        }

        _streamingState.value = StreamingUiState.Connecting(sessionId)
        val accumulated = StringBuilder()

        try {
            withTimeout(AI_TIMEOUT_MS) {
                chatRepository.streamReply(
                    profile = profile,
                    historyBeforePrompt = historyBeforePrompt,
                    prompt = prompt
                ).collect { chunkText ->
                    if (chunkText.isNotEmpty()) {
                        accumulated.append(chunkText)
                        _streamingState.value = StreamingUiState.Streaming(
                            sessionId = sessionId,
                            partialText = accumulated.toString()
                        )
                    }
                }
            }

            val finalResponse = accumulated.toString().trim()
            if (finalResponse.isNotEmpty()) {
                chatRepository.saveModelMessage(sessionId, finalResponse)
                _streamingState.value = StreamingUiState.Idle
            } else {
                _streamingState.value = StreamingUiState.Error(
                    sessionId = sessionId,
                    message = "IAIO returned an empty response. Please tap Retry. / उत्तर प्राप्त नहीं हो सका, कृपया पुनः प्रयास करें।"
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI streaming timed out", e)
            if (accumulated.isNotBlank()) {
                withContext(NonCancellable) {
                    chatRepository.saveModelMessage(sessionId, accumulated.toString().trim())
                }
            }
            _streamingState.value = StreamingUiState.Error(
                sessionId = sessionId,
                message = "Request timed out. Please check your internet connection and tap Retry. / समय समाप्त हो गया, कृपया इंटरनेट जांचें और पुनः प्रयास करें।"
            )
        } catch (e: CancellationException) {
            if (stoppedByUser && accumulated.isNotBlank()) {
                withContext(NonCancellable) {
                    chatRepository.saveModelMessage(sessionId, accumulated.toString().trim())
                }
            }
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini AI streaming failed", e)
            if (accumulated.isNotBlank()) {
                withContext(NonCancellable) {
                    chatRepository.saveModelMessage(sessionId, accumulated.toString().trim())
                }
            }
            _streamingState.value = StreamingUiState.Error(
                sessionId = sessionId,
                message = formatFriendlyError(e)
            )
        }
    }

    private suspend fun streamFixedIdentityReply(
        sessionId: String,
        reply: String
    ) {
        _streamingState.value = StreamingUiState.Connecting(sessionId)
        val words = reply.split(" ")
        val accumulated = StringBuilder()
        try {
            for ((index, word) in words.withIndex()) {
                if (index > 0) accumulated.append(" ")
                accumulated.append(word)
                _streamingState.value = StreamingUiState.Streaming(
                    sessionId = sessionId,
                    partialText = accumulated.toString()
                )
                delay(24L)
            }
            chatRepository.saveModelMessage(sessionId, reply)
            _streamingState.value = StreamingUiState.Idle
        } catch (e: CancellationException) {
            if (stoppedByUser && accumulated.isNotBlank()) {
                withContext(NonCancellable) {
                    chatRepository.saveModelMessage(sessionId, accumulated.toString().trim())
                }
            }
            throw e
        }
    }

    private fun formatFriendlyError(e: Exception): String {
        if (e is AiNetworkUnavailableException || e is MissingGeminiApiKeyException) {
            return e.message ?: "Unable to connect to Gemini AI right now."
        }
        val raw = e.localizedMessage ?: e.message.orEmpty()
        if (e is GeminiApiException) {
            return when {
                GeminiRestHelper.isAuthOrKeyError(e.httpCode, raw) ->
                    "Invalid or unauthorized Gemini API key. Please check GEMINI_API_KEY in the AI Studio Secrets panel. ($raw)"

                e.httpCode == 429 ->
                    "Gemini AI rate limit reached. Please wait a few seconds and tap Retry."

                else ->
                    "Gemini API error (HTTP ${e.httpCode}): $raw"
            }
        }
        return when {
            raw.contains("429", ignoreCase = true) ||
                raw.contains("quota", ignoreCase = true) ->
                "AI service is temporarily busy (rate limit reached). Please wait a few seconds and tap Retry."

            raw.contains("Unable to resolve host", ignoreCase = true) ||
                raw.contains("timeout", ignoreCase = true) ||
                raw.contains("network", ignoreCase = true) ->
                "Network error connecting to Gemini AI. Please check your internet connection and tap Retry."

            raw.isNotBlank() ->
                "Unable to get AI response: $raw"

            else ->
                "Unable to connect to IAIO right now. Please tap Retry."
        }
    }

    private fun cancelActiveStream(userRequested: Boolean) {
        stoppedByUser = userRequested
        activeGenerationJob?.cancel()
        activeGenerationJob = null
    }

    class Factory(
        private val chatRepository: ChatRepository,
        private val preferencesRepository: StudentPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ChatViewModel(chatRepository, preferencesRepository) as T
        }
    }
}
