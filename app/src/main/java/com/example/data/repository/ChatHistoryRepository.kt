package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.ChatConstants
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.buildChatTitle
import com.example.data.model.buildPreviewText
import com.example.data.model.detectLanguageCode
import com.example.data.model.sanitizeLanguageCode
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Cloud Firestore repository for Nova AI per-user chat history.
 * Always connects to the named database defined in R.string.firestore_database_id.
 */
class ChatHistoryRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) : ChatStore {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id),
        ),
    )

    private fun requireAuthorizedUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId && uid.isNotBlank()) {
            "Signed-in user mismatch; refusing cross-user Firestore operation."
        }
        return uid
    }

    private fun chatsCollection(userId: String) =
        db.collection("users").document(userId).collection("chats")

    private fun messagesCollection(userId: String, chatId: String) =
        chatsCollection(userId).document(chatId).collection("messages")

    override fun observeChatSessions(userId: String, limit: Int): Flow<List<ChatSession>> = flow {
        val uid = requireAuthorizedUserId(userId)
        val path = "users/$uid/chats"
        val safeLimit = limit.coerceIn(1, 200).toLong()
        emitAll(
            chatsCollection(uid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(safeLimit)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedWith(
                        compareByDescending<ChatSession> { it.pinned }
                            .thenByDescending { it.updatedAt?.toDate()?.time ?: 0L },
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    override fun observeMessages(userId: String, chatId: String, limit: Int): Flow<List<ChatMessage>> = flow {
        val uid = requireAuthorizedUserId(userId)
        require(chatId.isNotBlank()) { "Chat ID must not be blank." }
        val path = "users/$uid/chats/$chatId/messages"
        val safeLimit = limit.coerceIn(1, 500).toLong()
        emitAll(
            messagesCollection(uid, chatId)
                .orderBy("sequence", Query.Direction.DESCENDING)
                .limit(safeLimit)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).asReversed()
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    /**
     * Atomically creates a new ChatSession document and its first user message inside a WriteBatch.
     */
    override suspend fun createChatWithUserMessage(
        userId: String,
        promptText: String,
        languageCode: String,
    ): Result<String> {
        val safePath = "users/$userId/chats"
        return try {
            val uid = requireAuthorizedUserId(userId)
            val trimmed = promptText.trim().take(ChatConstants.MAX_MESSAGE_LENGTH)
            require(trimmed.isNotEmpty()) { "Message text cannot be empty." }
            val safeLang = sanitizeLanguageCode(languageCode)
            val title = buildChatTitle(trimmed).take(ChatConstants.MAX_TITLE_LENGTH)
            val preview = buildPreviewText(trimmed).take(ChatConstants.MAX_PREVIEW_LENGTH)

            val chatRef = chatsCollection(uid).document()
            val messageRef = chatRef.collection("messages").document()

            val chatPayload = mapOf(
                "userId" to uid,
                "title" to title,
                "lastMessagePreview" to preview,
                "language" to safeLang,
                "messageCount" to 1L,
                "pinned" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            val messagePayload = mapOf(
                "userId" to uid,
                "chatId" to chatRef.id,
                "role" to "user",
                "text" to trimmed,
                "sequence" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
            )

            db.batch().apply {
                set(chatRef, chatPayload)
                set(messageRef, messagePayload)
            }.commit().await()

            Result.success(chatRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, safePath)
            Result.failure(e)
        }
    }

    /**
     * Appends an immutable user or model message and atomically updates the parent session preview.
     */
    override suspend fun appendMessage(
        userId: String,
        chatId: String,
        role: String,
        text: String,
        sequence: Long,
        languageCode: String,
    ): Result<Unit> {
        val path = "users/$userId/chats/$chatId/messages"
        return try {
            val uid = requireAuthorizedUserId(userId)
            require(chatId.isNotBlank()) { "Chat ID must not be blank." }
            require(role == "user" || role == "model") { "Invalid message role: $role" }
            val trimmed = text.trim().take(ChatConstants.MAX_MESSAGE_LENGTH)
            require(trimmed.isNotEmpty()) { "Message text cannot be empty." }
            val safeSequence = sequence.coerceIn(0L, ChatConstants.MAX_SEQUENCE)
            val safeLang = sanitizeLanguageCode(languageCode)
            val preview = buildPreviewText(trimmed).take(ChatConstants.MAX_PREVIEW_LENGTH)

            val chatRef = chatsCollection(uid).document(chatId)
            val messageRef = chatRef.collection("messages").document()

            val messagePayload = mapOf(
                "userId" to uid,
                "chatId" to chatId,
                "role" to role,
                "text" to trimmed,
                "sequence" to safeSequence,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            val chatUpdatePayload = mapOf(
                "lastMessagePreview" to preview,
                "messageCount" to FieldValue.increment(1L),
                "language" to safeLang,
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            db.batch().apply {
                set(messageRef, messagePayload)
                update(chatRef, chatUpdatePayload)
            }.commit().await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically updates the text of an owned user message in place, deletes any subsequent
     * messages (sequence > messageSequence) so regeneration produces zero duplicates,
     * and refreshes the parent ChatSession summary fields.
     */
    override suspend fun editUserMessageAndTruncateAfter(
        userId: String,
        chatId: String,
        messageId: String,
        messageSequence: Long,
        newText: String,
        languageCode: String,
        updateTitleIfFirst: Boolean,
    ): Result<Unit> {
        val path = "users/$userId/chats/$chatId/messages/$messageId"
        return try {
            val uid = requireAuthorizedUserId(userId)
            require(chatId.isNotBlank()) { "Chat ID must not be blank." }
            require(messageId.isNotBlank()) { "Message ID must not be blank." }
            val trimmed = newText.trim().take(ChatConstants.MAX_MESSAGE_LENGTH)
            require(trimmed.isNotEmpty()) { "Message text cannot be empty." }
            val safeLang = sanitizeLanguageCode(languageCode)
            val preview = buildPreviewText(trimmed).take(ChatConstants.MAX_PREVIEW_LENGTH)

            val allSnap = messagesCollection(uid, chatId)
                .orderBy("sequence", Query.Direction.ASCENDING)
                .get()
                .await()

            val toDelete = allSnap.documents.filter { doc ->
                val seq = (doc.get("sequence") as? Number)?.toLong() ?: -1L
                seq > messageSequence
            }.map { it.reference }

            val remainingCount = (allSnap.size() - toDelete.size).toLong().coerceIn(1L, 10_000L)

            val chatRef = chatsCollection(uid).document(chatId)
            val messageRef = messagesCollection(uid, chatId).document(messageId)
            val chatUpdate = mutableMapOf<String, Any>(
                "lastMessagePreview" to preview,
                "messageCount" to remainingCount,
                "language" to safeLang,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (updateTitleIfFirst && messageSequence == 0L) {
                chatUpdate["title"] = buildChatTitle(trimmed).take(ChatConstants.MAX_TITLE_LENGTH)
            }

            // Delete excess trailing messages in safe batches if very long chat, keeping final edit atomic
            val chunkSize = ChatConstants.BATCH_DELETE_CHUNK_SIZE
            if (toDelete.size <= chunkSize) {
                db.batch().apply {
                    update(messageRef, mapOf("text" to trimmed))
                    toDelete.forEach { ref -> delete(ref) }
                    update(chatRef, chatUpdate)
                }.commit().await()
            } else {
                toDelete.chunked(chunkSize).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { ref -> batch.delete(ref) }
                    batch.commit().await()
                }
                db.batch().apply {
                    update(messageRef, mapOf("text" to trimmed))
                    update(chatRef, chatUpdate)
                }.commit().await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteMessage(
        userId: String,
        chatId: String,
        messageId: String,
    ): Result<Unit> {
        val path = "users/$userId/chats/$chatId/messages/$messageId"
        return try {
            val uid = requireAuthorizedUserId(userId)
            require(chatId.isNotBlank()) { "Chat ID must not be blank." }
            require(messageId.isNotBlank()) { "Message ID must not be blank." }

            val allSnap = messagesCollection(uid, chatId)
                .orderBy("sequence", Query.Direction.ASCENDING)
                .get()
                .await()

            val remaining = allSnap.documents.filter { it.id != messageId }
            val latestText = remaining.lastOrNull()?.getString("text").orEmpty()
            val preview = if (latestText.isNotBlank()) {
                buildPreviewText(latestText).take(ChatConstants.MAX_PREVIEW_LENGTH)
            } else {
                ""
            }
            val safeLang = if (latestText.isNotBlank()) {
                sanitizeLanguageCode(detectLanguageCode(latestText))
            } else {
                ChatConstants.DEFAULT_LANGUAGE_CODE
            }

            val chatRef = chatsCollection(uid).document(chatId)
            val msgRef = messagesCollection(uid, chatId).document(messageId)
            db.batch().apply {
                delete(msgRef)
                update(
                    chatRef,
                    mapOf(
                        "lastMessagePreview" to preview,
                        "messageCount" to remaining.size.toLong().coerceIn(0L, 10_000L),
                        "language" to safeLang,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }.commit().await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteMessagesFromSequence(
        userId: String,
        chatId: String,
        fromSequence: Long,
    ): Result<Unit> {
        val path = "users/$userId/chats/$chatId/messages"
        return try {
            val uid = requireAuthorizedUserId(userId)
            require(chatId.isNotBlank()) { "Chat ID must not be blank." }

            val allSnap = messagesCollection(uid, chatId)
                .orderBy("sequence", Query.Direction.ASCENDING)
                .get()
                .await()

            val (toDeleteDocs, remainingDocs) = allSnap.documents.partition { doc ->
                val seq = (doc.get("sequence") as? Number)?.toLong() ?: -1L
                seq >= fromSequence
            }
            if (toDeleteDocs.isEmpty()) return Result.success(Unit)

            val latestText = remainingDocs.lastOrNull()?.getString("text").orEmpty()
            val preview = if (latestText.isNotBlank()) {
                buildPreviewText(latestText).take(ChatConstants.MAX_PREVIEW_LENGTH)
            } else {
                ""
            }
            val safeLang = if (latestText.isNotBlank()) {
                sanitizeLanguageCode(detectLanguageCode(latestText))
            } else {
                ChatConstants.DEFAULT_LANGUAGE_CODE
            }

            val chatRef = chatsCollection(uid).document(chatId)
            val chatUpdate = mapOf(
                "lastMessagePreview" to preview,
                "messageCount" to remainingDocs.size.toLong().coerceIn(0L, 10_000L),
                "language" to safeLang,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            val refs = toDeleteDocs.map { it.reference }
            val chunkSize = ChatConstants.BATCH_DELETE_CHUNK_SIZE
            if (refs.size <= chunkSize) {
                db.batch().apply {
                    refs.forEach { delete(it) }
                    update(chatRef, chatUpdate)
                }.commit().await()
            } else {
                refs.chunked(chunkSize).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it) }
                    batch.commit().await()
                }
                chatRef.update(chatUpdate).await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun renameChat(
        userId: String,
        chatId: String,
        newTitle: String,
    ): Result<Unit> {
        val path = "users/$userId/chats/$chatId"
        return try {
            val uid = requireAuthorizedUserId(userId)
            require(chatId.isNotBlank()) { "Chat ID must not be blank." }
            val sanitized = newTitle.replace('\n', ' ').trim().take(ChatConstants.MAX_TITLE_LENGTH)
            require(sanitized.isNotEmpty()) { "Title cannot be blank." }

            chatsCollection(uid).document(chatId)
                .update(
                    mapOf(
                        "title" to sanitized,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun setChatPinned(
        userId: String,
        chatId: String,
        pinned: Boolean,
    ): Result<Unit> {
        val path = "users/$userId/chats/$chatId"
        return try {
            val uid = requireAuthorizedUserId(userId)
            require(chatId.isNotBlank()) { "Chat ID must not be blank." }
            chatsCollection(uid).document(chatId)
                .update(
                    mapOf(
                        "pinned" to pinned,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteChat(userId: String, chatId: String): Result<Unit> {
        val path = "users/$userId/chats/$chatId"
        return try {
            val uid = requireAuthorizedUserId(userId)
            require(chatId.isNotBlank()) { "Chat ID must not be blank." }

            val msgSnapshot = messagesCollection(uid, chatId).get().await()
            val msgRefs = msgSnapshot.documents.map { it.reference }
            msgRefs.chunked(ChatConstants.BATCH_DELETE_CHUNK_SIZE).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                batch.commit().await()
            }

            chatsCollection(uid).document(chatId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun clearAllChats(userId: String): Result<Unit> {
        val path = "users/$userId/chats"
        return try {
            val uid = requireAuthorizedUserId(userId)
            val chatSnapshot = chatsCollection(uid).get().await()
            for (chatDoc in chatSnapshot.documents) {
                val msgSnapshot = chatDoc.reference.collection("messages").get().await()
                val allRefs = msgSnapshot.documents.map { it.reference } + chatDoc.reference
                allRefs.chunked(ChatConstants.BATCH_DELETE_CHUNK_SIZE).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { ref -> batch.delete(ref) }
                    batch.commit().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
