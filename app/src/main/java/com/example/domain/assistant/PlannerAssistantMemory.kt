package com.example.domain.assistant

import com.example.data.local.entity.AssistantMessageEntity
import com.example.data.repository.PlannerRepository

class PlannerAssistantMemory(
    private val repository: PlannerRepository
) : AssistantMemory {

    private val memoryManager = MemoryManager(repository)
    private val contextManager = ContextManager(repository, memoryManager)

    override suspend fun recordUserMessageIfPending(userMessage: String) {
        memoryManager.recordUserMessageIfPending(userMessage, sessionId = 1L)
    }

    override suspend fun retrieve(userMessage: String, userName: String?): MemoryContext {
        return contextManager.buildContext(userMessage, userName, sessionId = 1L)
    }

    override suspend fun save(
        userMessage: String,
        answer: String,
        actionTag: String?
    ): AssistantMessageEntity {
        return memoryManager.saveAssistantTurn(
            sessionId = 1L,
            userMessage = userMessage,
            answer = answer,
            actionTag = actionTag
        )
    }
}
