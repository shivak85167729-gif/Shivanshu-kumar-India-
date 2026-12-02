package com.example.data.repository

import com.example.data.ai.IaioAiRepository
import com.example.data.local.ChatDao
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.example.data.model.StudentProfile
import com.google.firebase.ai.type.GenerateContentResponse
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class ChatRepository(
    private val chatDao: ChatDao,
    private val aiRepository: IaioAiRepository
) {
    fun observeSessions(): Flow<List<ChatSessionEntity>> = chatDao.observeAllSessions()

    fun observeMessages(sessionId: String): Flow<List<ChatMessageEntity>> =
        chatDao.observeMessagesForSession(sessionId)

    suspend fun getSession(sessionId: String): ChatSessionEntity? =
        chatDao.getSessionById(sessionId)

    suspend fun getMessages(sessionId: String): List<ChatMessageEntity> =
        chatDao.getMessagesForSession(sessionId)

    suspend fun createSession(
        firstPrompt: String,
        profile: StudentProfile
    ): ChatSessionEntity {
        val now = System.currentTimeMillis()
        val cleanTitle = buildReadableTitle(firstPrompt)
        val session = ChatSessionEntity(
            id = UUID.randomUUID().toString(),
            title = cleanTitle,
            classLevel = profile.classLevel,
            boardCode = profile.board.code,
            languageCode = profile.language.code,
            createdAt = now,
            updatedAt = now
        )
        chatDao.upsertSession(session)
        return session
    }

    suspend fun saveUserMessage(sessionId: String, content: String): ChatMessageEntity {
        val now = System.currentTimeMillis()
        val message = ChatMessageEntity(
            id = UUID.randomUUID().toString(),
            sessionId = sessionId,
            role = "user",
            content = content,
            timestamp = now,
            isError = false
        )
        chatDao.upsertMessage(message)
        chatDao.touchSession(sessionId, now)
        return message
    }

    suspend fun saveModelMessage(
        sessionId: String,
        content: String,
        isError: Boolean = false
    ): ChatMessageEntity {
        val now = System.currentTimeMillis()
        val message = ChatMessageEntity(
            id = UUID.randomUUID().toString(),
            sessionId = sessionId,
            role = "model",
            content = content,
            timestamp = now,
            isError = isError
        )
        chatDao.upsertMessage(message)
        chatDao.touchSession(sessionId, now)
        return message
    }

    suspend fun updateSessionProfile(sessionId: String, profile: StudentProfile) {
        val existing = chatDao.getSessionById(sessionId) ?: return
        chatDao.upsertSession(
            existing.copy(
                classLevel = profile.classLevel,
                boardCode = profile.board.code,
                languageCode = profile.language.code
            )
        )
    }

    suspend fun deleteSession(sessionId: String) {
        chatDao.deleteSessionById(sessionId)
    }

    suspend fun deleteMessage(messageId: String) {
        chatDao.deleteMessageById(messageId)
    }

    fun streamReply(
        profile: StudentProfile,
        historyBeforePrompt: List<ChatMessageEntity>,
        prompt: String
    ): Flow<GenerateContentResponse> {
        return aiRepository.streamChatReply(
            profile = profile,
            historyMessages = historyBeforePrompt,
            userPrompt = prompt
        )
    }

    private fun buildReadableTitle(prompt: String): String {
        val normalized = prompt.trim().replace(Regex("\\s+"), " ")
        return if (normalized.length <= 48) {
            normalized
        } else {
            normalized.take(45).trimEnd() + "..."
        }
    }
}
