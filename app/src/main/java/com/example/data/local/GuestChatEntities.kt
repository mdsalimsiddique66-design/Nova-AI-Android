package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "guest_chats",
    indices = [Index(value = ["updatedAtMillis"])],
)
data class GuestChatEntity(
    @PrimaryKey val id: String,
    val title: String,
    val lastMessagePreview: String,
    val language: String,
    val messageCount: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    @ColumnInfo(defaultValue = "0") val isPinned: Boolean = false,
)

@Entity(
    tableName = "guest_messages",
    foreignKeys = [
        ForeignKey(
            entity = GuestChatEntity::class,
            parentColumns = ["id"],
            childColumns = ["chatId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["chatId", "sequence"])],
)
data class GuestMessageEntity(
    @PrimaryKey val id: String,
    val chatId: String,
    val role: String,
    val text: String,
    val sequence: Long,
    val createdAtMillis: Long,
)
