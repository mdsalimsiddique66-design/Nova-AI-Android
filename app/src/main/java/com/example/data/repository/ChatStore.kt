package com.example.data.repository

import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import kotlinx.coroutines.flow.Flow

/**
 * Unified chat persistence contract backed by Room for Guest Mode (local-only)
 * and Cloud Firestore for authenticated Google users (cloud-synced).
 */
interface ChatStore {
    fun observeChatSessions(
        userId: String,
        limit: Int = 100,
    ): Flow<List<ChatSession>>

    fun observeMessages(
        userId: String,
        chatId: String,
        limit: Int = 200,
    ): Flow<List<ChatMessage>>

    suspend fun createChatWithUserMessage(
        userId: String,
        promptText: String,
        languageCode: String,
    ): Result<String>

    suspend fun appendMessage(
        userId: String,
        chatId: String,
        role: String,
        text: String,
        sequence: Long,
        languageCode: String,
    ): Result<Unit>

    suspend fun editUserMessageAndTruncateAfter(
        userId: String,
        chatId: String,
        messageId: String,
        messageSequence: Long,
        newText: String,
        languageCode: String,
        updateTitleIfFirst: Boolean,
    ): Result<Unit>

    suspend fun deleteMessage(
        userId: String,
        chatId: String,
        messageId: String,
    ): Result<Unit>

    suspend fun deleteMessagesFromSequence(
        userId: String,
        chatId: String,
        fromSequence: Long,
    ): Result<Unit>

    suspend fun renameChat(
        userId: String,
        chatId: String,
        newTitle: String,
    ): Result<Unit>

    suspend fun setChatPinned(
        userId: String,
        chatId: String,
        pinned: Boolean,
    ): Result<Unit>

    suspend fun deleteChat(
        userId: String,
        chatId: String,
    ): Result<Unit>

    suspend fun clearAllChats(userId: String): Result<Unit>
}
