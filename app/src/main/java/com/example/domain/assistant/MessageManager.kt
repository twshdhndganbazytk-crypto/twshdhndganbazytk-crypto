package com.example.domain.assistant

import com.example.data.local.entity.AssistantMessageEntity
import com.example.data.repository.ConversationHistoryRepository
import com.example.data.repository.ConversationPageResult
import kotlinx.coroutines.flow.Flow

/**
 * Independent MessageManager responsible for:
 * - Validating and saving user messages without duplication across retries
 * - Saving assistant responses and error turns
 * - Timestamp-ordered history retrieval & PageNumber/PageSize pagination
 * - Delivery & pending confirmation status transitions
 */
class MessageManager(
    private val historyRepository: ConversationHistoryRepository,
    private val conversationMemory: ConversationMemory
) {
    fun observeMessagesWindow(conversationId: Long, limit: Int): Flow<List<AssistantMessageEntity>> =
        historyRepository.observeMessagesWindow(conversationId, limit)

    fun observeMessageCount(conversationId: Long): Flow<Int> =
        historyRepository.observeMessageCount(conversationId)

    suspend fun saveUserMessageOnce(
        conversationId: Long,
        text: String,
        clientMessageId: String? = null
    ): AssistantMessageEntity? {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return null

        if (!clientMessageId.isNullOrBlank()) {
            val existingByClientId = historyRepository.findMessageByClientId(conversationId, clientMessageId)
            if (existingByClientId != null) {
                historyRepository.updateMessageDeliveryStatus(existingByClientId.id, "PENDING")
                return existingByClientId.copy(deliveryStatus = "PENDING")
            }
        }

        val latest = historyRepository.getRecentMessages(conversationId, 1).lastOrNull()
        if (latest != null && latest.isFromUser && latest.text == trimmed && latest.deliveryStatus != "SENT") {
            return latest
        }
        if (latest != null && latest.isFromUser && latest.text == trimmed && clientMessageId == null) {
            return latest
        }

        val entity = AssistantMessageEntity(
            sessionId = conversationId,
            text = trimmed,
            isFromUser = true,
            deliveryStatus = "PENDING",
            clientMessageId = clientMessageId,
            timestamp = System.currentTimeMillis()
        )
        val id = historyRepository.saveMessage(entity)
        conversationMemory.ingestMessage(conversationId, trimmed, isFromUser = true)
        return entity.copy(id = id)
    }

    suspend fun markUserMessageDelivered(messageId: Long) {
        historyRepository.updateMessageDeliveryStatus(messageId, "SENT")
    }

    suspend fun markUserMessageFailed(messageId: Long) {
        historyRepository.updateMessageDeliveryStatus(messageId, "FAILED")
    }

    suspend fun saveAssistantResponse(
        conversationId: Long,
        answer: String,
        actionTag: String? = null,
        isError: Boolean = false,
        pendingActionType: String? = null,
        pendingActionPayload: String? = null,
        pendingActionStatus: String? = null
    ): AssistantMessageEntity {
        val entity = AssistantMessageEntity(
            sessionId = conversationId,
            text = answer.trim(),
            isFromUser = false,
            actionTag = actionTag,
            isError = isError,
            pendingActionType = pendingActionType,
            pendingActionPayload = pendingActionPayload,
            pendingActionStatus = pendingActionStatus,
            deliveryStatus = if (isError) "FAILED" else "SENT",
            timestamp = System.currentTimeMillis()
        )
        val id = historyRepository.saveMessage(entity)
        if (!isError) {
            conversationMemory.ingestMessage(conversationId, entity.text, isFromUser = false)
        }
        return entity.copy(id = id)
    }

    suspend fun getRecentMessages(conversationId: Long, limit: Int = 10): List<AssistantMessageEntity> =
        historyRepository.getRecentMessages(conversationId, limit)

    suspend fun getMessagesPage(
        conversationId: Long,
        pageNumber: Int,
        pageSize: Int
    ): ConversationPageResult =
        historyRepository.getMessagesPage(conversationId, pageNumber, pageSize)

    suspend fun getPendingConfirmation(conversationId: Long): AssistantMessageEntity? =
        historyRepository.getPendingConfirmation(conversationId)

    suspend fun updateConfirmationStatus(messageId: Long, newStatus: String) {
        val msg = historyRepository.getMessageById(messageId) ?: return
        historyRepository.updateMessage(msg.copy(pendingActionStatus = newStatus))
    }

    suspend fun getMessageById(messageId: Long): AssistantMessageEntity? =
        historyRepository.getMessageById(messageId)
}
