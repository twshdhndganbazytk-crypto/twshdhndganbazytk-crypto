package com.example.data.repository

import com.example.data.local.AppDatabase
import com.example.data.local.entity.AssistantMessageEntity
import com.example.data.local.entity.ConversationMemoryEntity
import com.example.data.local.entity.ConversationSessionEntity
import kotlinx.coroutines.flow.Flow

data class ConversationPageResult(
    val conversationId: Long,
    val pageNumber: Int,
    val pageSize: Int,
    val messages: List<AssistantMessageEntity>,
    val totalCount: Int,
    val hasMore: Boolean
)

/**
 * Independent repository contract for multi-conversation persistence,
 * timestamp-sorted message retrieval, PageNumber/PageSize pagination,
 * title updates, deletion, and isolated per-conversation memory storage.
 */
interface ConversationHistoryRepository {
    fun observeConversations(): Flow<List<ConversationSessionEntity>>
    fun observeMessagesWindow(conversationId: Long, limit: Int): Flow<List<AssistantMessageEntity>>
    fun observeMessageCount(conversationId: Long): Flow<Int>

    suspend fun ensureDefaultConversation(): Long
    suspend fun createConversation(title: String = "گفتگوی جدید"): Long
    suspend fun getConversation(conversationId: Long): ConversationSessionEntity?
    suspend fun getAllConversations(): List<ConversationSessionEntity>
    suspend fun renameConversation(conversationId: Long, newTitle: String): Boolean
    suspend fun touchConversation(conversationId: Long, possibleTitle: String? = null)
    suspend fun deleteConversation(conversationId: Long)

    suspend fun saveMessage(message: AssistantMessageEntity): Long
    suspend fun updateMessage(message: AssistantMessageEntity)
    suspend fun updateMessageDeliveryStatus(messageId: Long, status: String)
    suspend fun findMessageByClientId(conversationId: Long, clientMessageId: String): AssistantMessageEntity?
    suspend fun getMessageById(messageId: Long): AssistantMessageEntity?
    suspend fun getPendingConfirmation(conversationId: Long): AssistantMessageEntity?

    suspend fun getRecentMessages(conversationId: Long, limit: Int): List<AssistantMessageEntity>
    suspend fun getAllMessages(conversationId: Long): List<AssistantMessageEntity>
    suspend fun getMessagesPage(conversationId: Long, pageNumber: Int, pageSize: Int): ConversationPageResult
    suspend fun getMessageCount(conversationId: Long): Int
    suspend fun clearConversationMessages(conversationId: Long)

    suspend fun getConversationMemory(conversationId: Long): ConversationMemoryEntity?
    suspend fun upsertConversationMemory(memory: ConversationMemoryEntity)
    suspend fun deleteConversationMemory(conversationId: Long)
}

class RoomConversationHistoryRepository(
    db: AppDatabase
) : ConversationHistoryRepository {
    private val sessionDao = db.conversationSessionDao()
    private val messageDao = db.assistantMessageDao()
    private val conversationMemoryDao = db.conversationMemoryDao()

    override fun observeConversations(): Flow<List<ConversationSessionEntity>> =
        sessionDao.observeAll()

    override fun observeMessagesWindow(conversationId: Long, limit: Int): Flow<List<AssistantMessageEntity>> =
        messageDao.observeWindowForSession(conversationId, limit)

    override fun observeMessageCount(conversationId: Long): Flow<Int> =
        messageDao.observeCountForSession(conversationId)

    override suspend fun ensureDefaultConversation(): Long {
        val existing = sessionDao.getAllOnce()
        if (existing.isNotEmpty()) return existing.first().id
        return sessionDao.insert(ConversationSessionEntity(id = 1L, title = "گفتگوی اصلی"))
    }

    override suspend fun createConversation(title: String): Long {
        val cleanTitle = title.trim().take(48).ifBlank { "گفتگوی جدید" }
        val now = System.currentTimeMillis()
        return sessionDao.insert(
            ConversationSessionEntity(
                title = cleanTitle,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    override suspend fun getConversation(conversationId: Long): ConversationSessionEntity? =
        sessionDao.getByIdOnce(conversationId)

    override suspend fun getAllConversations(): List<ConversationSessionEntity> =
        sessionDao.getAllOnce()

    override suspend fun renameConversation(conversationId: Long, newTitle: String): Boolean {
        val clean = newTitle.trim().take(48)
        if (clean.isBlank()) return false
        val existing = sessionDao.getByIdOnce(conversationId) ?: return false
        sessionDao.updateTitle(
            conversationId = existing.id,
            newTitle = clean,
            updatedAt = System.currentTimeMillis()
        )
        return true
    }

    override suspend fun touchConversation(conversationId: Long, possibleTitle: String?) {
        val existing = sessionDao.getByIdOnce(conversationId) ?: run {
            sessionDao.insert(
                ConversationSessionEntity(
                    id = conversationId,
                    title = possibleTitle?.trim()?.take(48)?.ifBlank { "گفتگوی جدید" } ?: "گفتگوی جدید"
                )
            )
            return
        }
        val updatedTitle = if (
            (existing.title == "گفتگوی جدید" || existing.title == "گفتگوی اصلی") &&
            !possibleTitle.isNullOrBlank()
        ) {
            possibleTitle.trim().take(48)
        } else {
            existing.title
        }
        sessionDao.update(
            existing.copy(
                title = updatedTitle,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    override suspend fun deleteConversation(conversationId: Long) {
        messageDao.clearSession(conversationId)
        conversationMemoryDao.deleteByConversationId(conversationId)
        sessionDao.deleteById(conversationId)
    }

    override suspend fun saveMessage(message: AssistantMessageEntity): Long {
        if (sessionDao.getByIdOnce(message.sessionId) == null) {
            sessionDao.insert(
                ConversationSessionEntity(
                    id = message.sessionId,
                    title = if (message.sessionId == 1L) "گفتگوی اصلی" else "گفتگوی جدید"
                )
            )
        }
        if (message.isFromUser) {
            touchConversation(message.sessionId, message.text)
        } else {
            touchConversation(message.sessionId, null)
        }
        return messageDao.insert(message)
    }

    override suspend fun updateMessage(message: AssistantMessageEntity) {
        messageDao.update(message)
    }

    override suspend fun updateMessageDeliveryStatus(messageId: Long, status: String) {
        messageDao.updateDeliveryStatus(messageId, status)
    }

    override suspend fun findMessageByClientId(
        conversationId: Long,
        clientMessageId: String
    ): AssistantMessageEntity? = messageDao.getByClientMessageId(conversationId, clientMessageId)

    override suspend fun getMessageById(messageId: Long): AssistantMessageEntity? =
        messageDao.getByIdOnce(messageId)

    override suspend fun getPendingConfirmation(conversationId: Long): AssistantMessageEntity? =
        messageDao.getPendingConfirmationForSession(conversationId)

    override suspend fun getRecentMessages(
        conversationId: Long,
        limit: Int
    ): List<AssistantMessageEntity> =
        messageDao.getRecentForSessionOnce(conversationId, limit.coerceAtLeast(1))
            .sortedWith(compareBy<AssistantMessageEntity> { it.timestamp }.thenBy { it.id })

    override suspend fun getAllMessages(conversationId: Long): List<AssistantMessageEntity> =
        messageDao.getAllForSessionOnce(conversationId)

    override suspend fun getMessagesPage(
        conversationId: Long,
        pageNumber: Int,
        pageSize: Int
    ): ConversationPageResult {
        val safePage = pageNumber.coerceAtLeast(0)
        val safeSize = pageSize.coerceIn(1, 100)
        val total = messageDao.getCountForSessionOnce(conversationId)
        val pageMessages = messageDao.getMessagesPage(conversationId, safePage, safeSize)
            .sortedWith(compareBy<AssistantMessageEntity> { it.timestamp }.thenBy { it.id })
        val loadedUpTo = (safePage + 1) * safeSize
        return ConversationPageResult(
            conversationId = conversationId,
            pageNumber = safePage,
            pageSize = safeSize,
            messages = pageMessages,
            totalCount = total,
            hasMore = loadedUpTo < total
        )
    }

    override suspend fun getMessageCount(conversationId: Long): Int =
        messageDao.getCountForSessionOnce(conversationId)

    override suspend fun clearConversationMessages(conversationId: Long) {
        messageDao.clearSession(conversationId)
        conversationMemoryDao.deleteByConversationId(conversationId)
    }

    override suspend fun getConversationMemory(conversationId: Long): ConversationMemoryEntity? =
        conversationMemoryDao.getByConversationIdOnce(conversationId)

    override suspend fun upsertConversationMemory(memory: ConversationMemoryEntity) {
        conversationMemoryDao.upsert(memory.copy(updatedAt = System.currentTimeMillis()))
    }

    override suspend fun deleteConversationMemory(conversationId: Long) {
        conversationMemoryDao.deleteByConversationId(conversationId)
    }
}
