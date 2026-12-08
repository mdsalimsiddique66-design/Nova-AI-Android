package com.example.data.repository

import com.example.data.local.GuestChatDao
import com.example.data.local.GuestChatEntity
import com.example.data.local.GuestMessageEntity
import com.example.data.model.ChatConstants
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.buildChatTitle
import com.example.data.model.buildPreviewText
import com.example.data.model.detectLanguageCode
import com.example.data.model.sanitizeLanguageCode
import com.google.firebase.Timestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Date
import java.util.UUID

/**
 * Strictly device-local Room repository used when the user selects Guest Mode.
 * Never performs any Firestore or Firebase Auth network requests.
 */
class LocalGuestChatRepository(
    private val dao: GuestChatDao,
) : ChatStore {

    override fun observeChatSessions(userId: String, limit: Int): Flow<List<ChatSession>> =
        dao.observeChats(limit.coerceIn(1, 200)).map { entities ->
            entities.map { entity ->
                ChatSession(
                    id = entity.id,
                    userId = GUEST_USER_ID,
                    title = entity.title,
                    lastMessagePreview = entity.lastMessagePreview,
                    language = entity.language,
                    messageCount = entity.messageCount,
                    pinned = entity.isPinned,
                    createdAt = Timestamp(Date(entity.createdAtMillis)),
                    updatedAt = Timestamp(Date(entity.updatedAtMillis)),
                )
            }
        }

    override fun observeMessages(userId: String, chatId: String, limit: Int): Flow<List<ChatMessage>> =
        dao.observeRecentMessages(chatId, limit.coerceIn(1, 500)).map { entities ->
            entities.map { entity ->
                ChatMessage(
                    id = entity.id,
                    userId = GUEST_USER_ID,
                    chatId = entity.chatId,
                    role = entity.role,
                    text = entity.text,
                    sequence = entity.sequence,
                    createdAt = Timestamp(Date(entity.createdAtMillis)),
                )
            }
        }

    override suspend fun createChatWithUserMessage(
        userId: String,
        promptText: String,
        languageCode: String,
    ): Result<String> = try {
        val trimmed = promptText.trim().take(ChatConstants.MAX_MESSAGE_LENGTH)
        require(trimmed.isNotEmpty()) { "Message text cannot be empty." }
        val now = System.currentTimeMillis()
        val chatId = newLocalId()
        val msgId = newLocalId()
        val safeLang = sanitizeLanguageCode(languageCode)

        val chatEntity = GuestChatEntity(
            id = chatId,
            title = buildChatTitle(trimmed).take(ChatConstants.MAX_TITLE_LENGTH),
            lastMessagePreview = buildPreviewText(trimmed).take(ChatConstants.MAX_PREVIEW_LENGTH),
            language = safeLang,
            messageCount = 1L,
            createdAtMillis = now,
            updatedAtMillis = now,
        )
        val firstMessage = GuestMessageEntity(
            id = msgId,
            chatId = chatId,
            role = "user",
            text = trimmed,
            sequence = 0L,
            createdAtMillis = now,
        )
        dao.createChatWithFirstMessage(chatEntity, firstMessage)
        Result.success(chatId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun appendMessage(
        userId: String,
        chatId: String,
        role: String,
        text: String,
        sequence: Long,
        languageCode: String,
    ): Result<Unit> = try {
        require(chatId.isNotBlank()) { "Chat ID must not be blank." }
        require(role == "user" || role == "model") { "Invalid message role: $role" }
        val trimmed = text.trim().take(ChatConstants.MAX_MESSAGE_LENGTH)
        require(trimmed.isNotEmpty()) { "Message text cannot be empty." }
        val now = System.currentTimeMillis()
        val safeLang = sanitizeLanguageCode(languageCode)
        val preview = buildPreviewText(trimmed).take(ChatConstants.MAX_PREVIEW_LENGTH)

        val entity = GuestMessageEntity(
            id = newLocalId(),
            chatId = chatId,
            role = role,
            text = trimmed,
            sequence = sequence.coerceIn(0L, ChatConstants.MAX_SEQUENCE),
            createdAtMillis = now,
        )
        dao.appendMessageAndTouchChat(
            message = entity,
            preview = preview,
            language = safeLang,
            updatedAtMillis = now,
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun editUserMessageAndTruncateAfter(
        userId: String,
        chatId: String,
        messageId: String,
        messageSequence: Long,
        newText: String,
        languageCode: String,
        updateTitleIfFirst: Boolean,
    ): Result<Unit> = try {
        require(chatId.isNotBlank()) { "Chat ID must not be blank." }
        require(messageId.isNotBlank()) { "Message ID must not be blank." }
        val trimmed = newText.trim().take(ChatConstants.MAX_MESSAGE_LENGTH)
        require(trimmed.isNotEmpty()) { "Message text cannot be empty." }
        val safeLang = sanitizeLanguageCode(languageCode)
        val preview = buildPreviewText(trimmed).take(ChatConstants.MAX_PREVIEW_LENGTH)
        val newTitle = if (updateTitleIfFirst && messageSequence == 0L) {
            buildChatTitle(trimmed).take(ChatConstants.MAX_TITLE_LENGTH)
        } else {
            null
        }
        val updated = dao.editUserMessageAndTruncate(
            chatId = chatId,
            messageId = messageId,
            messageSequence = messageSequence,
            newText = trimmed,
            newTitleOrNull = newTitle,
            preview = preview,
            language = safeLang,
            updatedAtMillis = System.currentTimeMillis(),
        )
        check(updated) { "Original message could not be found." }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun deleteMessage(
        userId: String,
        chatId: String,
        messageId: String,
    ): Result<Unit> = try {
        require(chatId.isNotBlank()) { "Chat ID must not be blank." }
        require(messageId.isNotBlank()) { "Message ID must not be blank." }
        dao.deleteMessageById(chatId, messageId)
        refreshLocalChatSummary(chatId)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun deleteMessagesFromSequence(
        userId: String,
        chatId: String,
        fromSequence: Long,
    ): Result<Unit> = try {
        require(chatId.isNotBlank()) { "Chat ID must not be blank." }
        dao.deleteMessagesFromSequence(chatId, fromSequence)
        refreshLocalChatSummary(chatId)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private suspend fun refreshLocalChatSummary(chatId: String) {
        val count = dao.countMessages(chatId)
        val latest = dao.getLatestMessage(chatId)
        val preview = latest?.let { buildPreviewText(it.text).take(ChatConstants.MAX_PREVIEW_LENGTH) } ?: ""
        val lang = latest?.let { sanitizeLanguageCode(detectLanguageCode(it.text)) }
            ?: ChatConstants.DEFAULT_LANGUAGE_CODE
        dao.syncChatSummary(
            chatId = chatId,
            preview = preview,
            messageCount = count,
            language = lang,
            updatedAtMillis = System.currentTimeMillis(),
        )
    }

    override suspend fun renameChat(
        userId: String,
        chatId: String,
        newTitle: String,
    ): Result<Unit> = try {
        require(chatId.isNotBlank()) { "Chat ID must not be blank." }
        val sanitized = newTitle.replace('\n', ' ').trim().take(ChatConstants.MAX_TITLE_LENGTH)
        require(sanitized.isNotEmpty()) { "Title cannot be blank." }
        dao.renameChat(chatId, sanitized, System.currentTimeMillis())
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun setChatPinned(
        userId: String,
        chatId: String,
        pinned: Boolean,
    ): Result<Unit> = try {
        require(chatId.isNotBlank()) { "Chat ID must not be blank." }
        dao.setChatPinned(chatId, pinned, System.currentTimeMillis())
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun deleteChat(userId: String, chatId: String): Result<Unit> = try {
        require(chatId.isNotBlank()) { "Chat ID must not be blank." }
        dao.deleteChatById(chatId)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun clearAllChats(userId: String): Result<Unit> = try {
        dao.deleteAllChats()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun newLocalId(): String = UUID.randomUUID().toString().replace("-", "")

    companion object {
        const val GUEST_USER_ID = "guest_local"
    }
}
