package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface GuestChatDao {

    @Query("SELECT * FROM guest_chats ORDER BY isPinned DESC, updatedAtMillis DESC LIMIT :limit")
    fun observeChats(limit: Int): Flow<List<GuestChatEntity>>

    @Query("SELECT * FROM guest_messages WHERE chatId = :chatId ORDER BY sequence ASC")
    fun observeMessages(chatId: String): Flow<List<GuestMessageEntity>>

    @Query(
        """
        SELECT * FROM (
            SELECT * FROM guest_messages
            WHERE chatId = :chatId
            ORDER BY sequence DESC
            LIMIT :limit
        ) ORDER BY sequence ASC
        """,
    )
    fun observeRecentMessages(chatId: String, limit: Int): Flow<List<GuestMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChat(chat: GuestChatEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: GuestMessageEntity)

    @Query(
        """
        UPDATE guest_chats
        SET lastMessagePreview = :preview,
            messageCount = messageCount + 1,
            language = :language,
            updatedAtMillis = :updatedAtMillis
        WHERE id = :chatId
        """,
    )
    suspend fun updateChatAfterMessage(
        chatId: String,
        preview: String,
        language: String,
        updatedAtMillis: Long,
    )

    @Transaction
    suspend fun createChatWithFirstMessage(
        chat: GuestChatEntity,
        firstMessage: GuestMessageEntity,
    ) {
        insertChat(chat)
        insertMessage(firstMessage)
    }

    @Transaction
    suspend fun appendMessageAndTouchChat(
        message: GuestMessageEntity,
        preview: String,
        language: String,
        updatedAtMillis: Long,
    ) {
        insertMessage(message)
        updateChatAfterMessage(
            chatId = message.chatId,
            preview = preview,
            language = language,
            updatedAtMillis = updatedAtMillis,
        )
    }

    @Query("UPDATE guest_messages SET text = :newText WHERE id = :messageId AND chatId = :chatId AND role = 'user'")
    suspend fun updateUserMessageText(chatId: String, messageId: String, newText: String): Int

    @Query("DELETE FROM guest_messages WHERE id = :messageId AND chatId = :chatId")
    suspend fun deleteMessageById(chatId: String, messageId: String): Int

    @Query("DELETE FROM guest_messages WHERE chatId = :chatId AND sequence > :afterSequence")
    suspend fun deleteMessagesAfterSequence(chatId: String, afterSequence: Long)

    @Query("DELETE FROM guest_messages WHERE chatId = :chatId AND sequence >= :fromSequence")
    suspend fun deleteMessagesFromSequence(chatId: String, fromSequence: Long)

    @Query("SELECT COUNT(*) FROM guest_messages WHERE chatId = :chatId")
    suspend fun countMessages(chatId: String): Long

    @Query("SELECT * FROM guest_messages WHERE chatId = :chatId ORDER BY sequence DESC LIMIT 1")
    suspend fun getLatestMessage(chatId: String): GuestMessageEntity?

    @Query(
        """
        UPDATE guest_chats
        SET lastMessagePreview = :preview,
            messageCount = :messageCount,
            language = :language,
            updatedAtMillis = :updatedAtMillis
        WHERE id = :chatId
        """,
    )
    suspend fun syncChatSummary(
        chatId: String,
        preview: String,
        messageCount: Long,
        language: String,
        updatedAtMillis: Long,
    )

    @Query(
        """
        UPDATE guest_chats
        SET title = :title,
            lastMessagePreview = :preview,
            messageCount = :messageCount,
            language = :language,
            updatedAtMillis = :updatedAtMillis
        WHERE id = :chatId
        """,
    )
    suspend fun syncChatSummaryWithTitle(
        chatId: String,
        title: String,
        preview: String,
        messageCount: Long,
        language: String,
        updatedAtMillis: Long,
    )

    @Transaction
    suspend fun editUserMessageAndTruncate(
        chatId: String,
        messageId: String,
        messageSequence: Long,
        newText: String,
        newTitleOrNull: String?,
        preview: String,
        language: String,
        updatedAtMillis: Long,
    ): Boolean {
        val updatedRows = updateUserMessageText(chatId, messageId, newText)
        if (updatedRows == 0) return false
        deleteMessagesAfterSequence(chatId, messageSequence)
        val remaining = countMessages(chatId)
        if (newTitleOrNull != null) {
            syncChatSummaryWithTitle(chatId, newTitleOrNull, preview, remaining, language, updatedAtMillis)
        } else {
            syncChatSummary(chatId, preview, remaining, language, updatedAtMillis)
        }
        return true
    }

    @Query("UPDATE guest_chats SET title = :title, updatedAtMillis = :updatedAtMillis WHERE id = :chatId")
    suspend fun renameChat(chatId: String, title: String, updatedAtMillis: Long)

    @Query("UPDATE guest_chats SET isPinned = :pinned, updatedAtMillis = :updatedAtMillis WHERE id = :chatId")
    suspend fun setChatPinned(chatId: String, pinned: Boolean, updatedAtMillis: Long)

    @Query("DELETE FROM guest_chats WHERE id = :chatId")
    suspend fun deleteChatById(chatId: String)

    @Query("DELETE FROM guest_chats")
    suspend fun deleteAllChats()
}
