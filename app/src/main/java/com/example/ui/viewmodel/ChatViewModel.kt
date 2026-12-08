package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ChatConstants
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.detectLanguageCode
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AiChatService
import com.example.data.repository.ChatStore
import com.example.util.AdaptivePerformanceRuntime
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "ChatViewModel"
private const val STOP_TIMEOUT_MS = 5_000L

sealed interface StreamState<out T> {
    data object Loading : StreamState<Nothing>
    data class Success<T>(val data: T) : StreamState<T>
    data class Error(val message: String) : StreamState<Nothing>
}

sealed interface GenerationState {
    data object Idle : GenerationState
    data class Thinking(val usingFallback: Boolean = false) : GenerationState
    data class Streaming(val partialText: String, val usingFallback: Boolean = false) : GenerationState
    data class Error(
        val message: String,
        val failedPrompt: String,
        val chatId: String?,
        val userMessagePersisted: Boolean,
        val historySnapshot: List<ChatMessage>,
        val nextSequence: Long,
        val languageCode: String,
    ) : GenerationState
}

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val chatStore: ChatStore,
    private val aiService: AiChatService,
    private val preferencesRepository: UserPreferencesRepository,
    private val currentUserId: String,
    val isGuestMode: Boolean,
    private val isOnlineCheck: () -> Boolean = { true },
) : ViewModel() {

    private val _activeChatId = MutableStateFlow<String?>(null)
    val activeChatId: StateFlow<String?> = _activeChatId.asStateFlow()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _generationState = MutableStateFlow<GenerationState>(GenerationState.Idle)
    val generationState: StateFlow<GenerationState> = _generationState.asStateFlow()

    private val _pendingLocalUserMessage = MutableStateFlow<String?>(null)
    val pendingLocalUserMessage: StateFlow<String?> = _pendingLocalUserMessage.asStateFlow()

    private val _isBusyClearing = MutableStateFlow(false)
    val isBusyClearing: StateFlow<Boolean> = _isBusyClearing.asStateFlow()

    private val _editingMessageId = MutableStateFlow<String?>(null)
    val editingMessageId: StateFlow<String?> = _editingMessageId.asStateFlow()

    private val _isSavingMessageEdit = MutableStateFlow(false)
    val isSavingMessageEdit: StateFlow<Boolean> = _isSavingMessageEdit.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var activeGenerationJob: Job? = null

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UserPreferences(guestModeEnabled = isGuestMode),
        )

    private val _sessionsPageLimit = MutableStateFlow(
        AdaptivePerformanceRuntime.currentConfig().chatPageSize,
    )
    private val _messagesPageLimit = MutableStateFlow(
        AdaptivePerformanceRuntime.currentConfig().messagePageSize,
    )

    val chatSessionsState: StateFlow<StreamState<List<ChatSession>>> =
        _sessionsPageLimit
            .flatMapLatest { limit ->
                chatStore.observeChatSessions(currentUserId, limit)
                    .map<List<ChatSession>, StreamState<List<ChatSession>>> { StreamState.Success(it) }
                    .catch { error ->
                        val firestoreError = unwrapFirestoreError(error)
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        Log.w(TAG, "Error observing chat sessions", root)
                        emit(StreamState.Error(root.localizedMessage ?: "Unable to load chat history."))
                    }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = StreamState.Loading,
            )

    val canLoadMoreSessions: StateFlow<Boolean> =
        combine(chatSessionsState, _sessionsPageLimit) { state, limit ->
            val count = (state as? StreamState.Success)?.data?.size ?: 0
            count >= limit && limit < MAX_SESSION_PAGE_LIMIT
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = false,
        )

    val messagesState: StateFlow<StreamState<List<ChatMessage>>> =
        combine(_activeChatId, _messagesPageLimit) { chatId, limit -> chatId to limit }
            .flatMapLatest { (chatId, limit) ->
                if (chatId.isNullOrBlank()) {
                    flowOf<StreamState<List<ChatMessage>>>(StreamState.Success(emptyList()))
                } else {
                    chatStore.observeMessages(currentUserId, chatId, limit)
                        .map<List<ChatMessage>, StreamState<List<ChatMessage>>> { StreamState.Success(it) }
                        .catch { error ->
                            val firestoreError = unwrapFirestoreError(error)
                            if (firestoreError == null && error is CancellationException) throw error
                            val root = firestoreError ?: error
                            Log.w(TAG, "Error observing messages for chat $chatId", root)
                            emit(StreamState.Error(root.localizedMessage ?: "Unable to load messages."))
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = StreamState.Success(emptyList()),
            )

    val hasOlderMessages: StateFlow<Boolean> =
        combine(messagesState, _messagesPageLimit) { state, limit ->
            val count = (state as? StreamState.Success)?.data?.size ?: 0
            count >= limit && limit < MAX_MESSAGE_PAGE_LIMIT
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = false,
        )

    fun loadMoreSessions() {
        val step = AdaptivePerformanceRuntime.currentConfig().chatPageSize
        _sessionsPageLimit.value = (_sessionsPageLimit.value + step).coerceAtMost(MAX_SESSION_PAGE_LIMIT)
    }

    fun loadOlderMessages() {
        val step = AdaptivePerformanceRuntime.currentConfig().messagePageSize
        _messagesPageLimit.value = (_messagesPageLimit.value + step).coerceAtMost(MAX_MESSAGE_PAGE_LIMIT)
    }

    fun onInputChanged(value: String) {
        if (value.length <= ChatConstants.MAX_MESSAGE_LENGTH) {
            _inputText.value = value
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        if (query.isNotBlank() && _sessionsPageLimit.value < SEARCH_EXPANSION_LIMIT) {
            _sessionsPageLimit.value = SEARCH_EXPANSION_LIMIT
        }
    }

    fun startNewChat() {
        cancelActiveGeneration()
        _activeChatId.value = null
        _messagesPageLimit.value = AdaptivePerformanceRuntime.currentConfig().messagePageSize
        _editingMessageId.value = null
        _pendingLocalUserMessage.value = null
        _generationState.value = GenerationState.Idle
    }

    fun selectChat(chatId: String) {
        if (_activeChatId.value == chatId) return
        cancelActiveGeneration()
        _activeChatId.value = chatId
        _messagesPageLimit.value = AdaptivePerformanceRuntime.currentConfig().messagePageSize
        _editingMessageId.value = null
        _pendingLocalUserMessage.value = null
        _generationState.value = GenerationState.Idle
    }

    fun dismissError() {
        if (_generationState.value is GenerationState.Error) {
            _generationState.value = GenerationState.Idle
            _pendingLocalUserMessage.value = null
        }
    }

    private fun isBusyGenerating(): Boolean =
        _generationState.value is GenerationState.Thinking ||
            _generationState.value is GenerationState.Streaming

    fun sendMessage(rawPrompt: String = _inputText.value) {
        val trimmed = rawPrompt.trim()
        if (trimmed.isEmpty()) return
        if (isBusyGenerating() || _isSavingMessageEdit.value) {
            return
        }

        _editingMessageId.value = null
        _inputText.value = ""
        val currentMessages = (messagesState.value as? StreamState.Success)?.data.orEmpty()
        val existingChatId = _activeChatId.value
        val detectedLang = detectLanguageCode(trimmed)

        launchGeneration(
            prompt = trimmed,
            existingChatId = existingChatId,
            historyBeforePrompt = currentMessages,
            userAlreadyPersisted = false,
            explicitNextSequence = null,
            languageCode = detectedLang,
        )
    }

    fun retryLastMessage() {
        val errorState = _generationState.value as? GenerationState.Error ?: return
        launchGeneration(
            prompt = errorState.failedPrompt,
            existingChatId = errorState.chatId ?: _activeChatId.value,
            historyBeforePrompt = errorState.historySnapshot,
            userAlreadyPersisted = errorState.userMessagePersisted,
            explicitNextSequence = errorState.nextSequence,
            languageCode = errorState.languageCode,
        )
    }

    fun stopGeneration() {
        val currentState = _generationState.value
        val chatId = _activeChatId.value
        val partialText = (currentState as? GenerationState.Streaming)?.partialText?.trim().orEmpty()
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _generationState.value = GenerationState.Idle
        _pendingLocalUserMessage.value = null

        if (partialText.isNotEmpty() && !chatId.isNullOrBlank()) {
            val currentMessages = (messagesState.value as? StreamState.Success)?.data.orEmpty()
            val nextSeq = (currentMessages.maxOfOrNull { it.sequence } ?: 0L) + 1L
            val lang = detectLanguageCode(partialText)
            viewModelScope.launch {
                chatStore.appendMessage(
                    userId = currentUserId,
                    chatId = chatId,
                    role = "model",
                    text = partialText,
                    sequence = nextSeq,
                    languageCode = lang,
                )
            }
        }
    }

    fun cancelActiveGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
    }

    fun startEditingMessage(message: ChatMessage) {
        if (!message.belongsToUser() || message.id.isBlank()) return
        if (isBusyGenerating() || _isSavingMessageEdit.value) return
        _editingMessageId.value = message.id
    }

    fun cancelEditingMessage() {
        if (_isSavingMessageEdit.value) return
        _editingMessageId.value = null
    }

    fun saveAndResendEditedMessage(message: ChatMessage, newRawText: String) {
        if (!message.belongsToUser() || message.id.isBlank()) return
        if (isBusyGenerating() || _isSavingMessageEdit.value) return
        val chatId = _activeChatId.value
        if (chatId.isNullOrBlank()) return

        // Trim only leading/trailing outer whitespace while preserving internal formatting and line breaks.
        val trimmed = newRawText.trim().take(ChatConstants.MAX_MESSAGE_LENGTH)
        if (trimmed.isEmpty()) {
            _events.tryEmit("Message cannot be empty.")
            return
        }
        if (trimmed == message.text.trim()) {
            _editingMessageId.value = null
            _events.tryEmit("No changes made.")
            return
        }

        val currentMessages = (messagesState.value as? StreamState.Success)?.data.orEmpty()
        val historyBeforeEdited = currentMessages.filter { it.sequence < message.sequence }
        val detectedLang = detectLanguageCode(trimmed)
        val shouldUpdateTitle = message.sequence == 0L || historyBeforeEdited.isEmpty()

        viewModelScope.launch {
            _isSavingMessageEdit.value = true
            val result = chatStore.editUserMessageAndTruncateAfter(
                userId = currentUserId,
                chatId = chatId,
                messageId = message.id,
                messageSequence = message.sequence,
                newText = trimmed,
                languageCode = detectedLang,
                updateTitleIfFirst = shouldUpdateTitle,
            )
            _isSavingMessageEdit.value = false

            if (result.isFailure) {
                val error = result.exceptionOrNull()
                Log.e(TAG, "Failed to save edited message", error)
                _events.tryEmit(friendlyErrorMessage(error))
                return@launch
            }

            _editingMessageId.value = null
            _pendingLocalUserMessage.value = null
            launchGeneration(
                prompt = trimmed,
                existingChatId = chatId,
                historyBeforePrompt = historyBeforeEdited,
                userAlreadyPersisted = true,
                explicitNextSequence = message.sequence + 1L,
                languageCode = detectedLang,
            )
        }
    }

    fun regenerateAiMessage(aiMessage: ChatMessage) {
        if (!aiMessage.belongsToModel()) return
        if (isBusyGenerating() || _isSavingMessageEdit.value) return
        val chatId = _activeChatId.value
        if (chatId.isNullOrBlank()) return

        val currentMessages = (messagesState.value as? StreamState.Success)?.data.orEmpty()
        val precedingUser = currentMessages.lastOrNull {
            it.sequence < aiMessage.sequence && it.belongsToUser()
        }
        if (precedingUser == null) {
            _events.tryEmit("No user message found to regenerate.")
            return
        }
        val historyBeforePrompt = currentMessages.filter { it.sequence < precedingUser.sequence }
        val detectedLang = detectLanguageCode(precedingUser.text)
        _editingMessageId.value = null

        viewModelScope.launch {
            _isSavingMessageEdit.value = true
            val deleteResult = chatStore.deleteMessagesFromSequence(
                userId = currentUserId,
                chatId = chatId,
                fromSequence = aiMessage.sequence,
            )
            _isSavingMessageEdit.value = false

            if (deleteResult.isFailure) {
                val error = deleteResult.exceptionOrNull()
                Log.e(TAG, "Failed to remove previous AI response before regenerating", error)
                _events.tryEmit(friendlyErrorMessage(error))
                return@launch
            }

            _pendingLocalUserMessage.value = null
            launchGeneration(
                prompt = precedingUser.text,
                existingChatId = chatId,
                historyBeforePrompt = historyBeforePrompt,
                userAlreadyPersisted = true,
                explicitNextSequence = aiMessage.sequence,
                languageCode = detectedLang,
            )
        }
    }

    fun deleteMessage(message: ChatMessage) {
        if (message.id.isBlank()) return
        if (isBusyGenerating() || _isSavingMessageEdit.value) return
        val chatId = _activeChatId.value
        if (chatId.isNullOrBlank()) return

        if (_editingMessageId.value == message.id) {
            _editingMessageId.value = null
        }

        viewModelScope.launch {
            val result = chatStore.deleteMessage(
                userId = currentUserId,
                chatId = chatId,
                messageId = message.id,
            )
            if (result.isSuccess) {
                _events.tryEmit("Message deleted")
            } else {
                val error = result.exceptionOrNull()
                Log.e(TAG, "Failed to delete message", error)
                _events.tryEmit(friendlyErrorMessage(error))
            }
        }
    }

    private fun launchGeneration(
        prompt: String,
        existingChatId: String?,
        historyBeforePrompt: List<ChatMessage>,
        userAlreadyPersisted: Boolean,
        explicitNextSequence: Long?,
        languageCode: String,
    ) {
        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            var targetChatId = existingChatId
            var persistedUser = userAlreadyPersisted
            var modelSequence = explicitNextSequence
                ?: ((historyBeforePrompt.maxOfOrNull { it.sequence } ?: -1L) + 2L)

            if (!isOnlineCheck()) {
                _pendingLocalUserMessage.value = null
                _generationState.value = GenerationState.Error(
                    message = "You appear to be offline. Check your internet connection and tap Retry.",
                    failedPrompt = prompt,
                    chatId = targetChatId,
                    userMessagePersisted = persistedUser,
                    historySnapshot = historyBeforePrompt,
                    nextSequence = modelSequence,
                    languageCode = languageCode,
                )
                return@launch
            }

            _generationState.value = GenerationState.Thinking(usingFallback = false)

            if (!persistedUser) {
                _pendingLocalUserMessage.value = prompt
                if (targetChatId.isNullOrBlank()) {
                    val createResult = chatStore.createChatWithUserMessage(
                        userId = currentUserId,
                        promptText = prompt,
                        languageCode = languageCode,
                    )
                    val newId = createResult.getOrElse { error ->
                        Log.e(TAG, "Failed to create chat session", error)
                        _generationState.value = GenerationState.Error(
                            message = friendlyErrorMessage(error),
                            failedPrompt = prompt,
                            chatId = null,
                            userMessagePersisted = false,
                            historySnapshot = historyBeforePrompt,
                            nextSequence = 1L,
                            languageCode = languageCode,
                        )
                        return@launch
                    }
                    targetChatId = newId
                    _activeChatId.value = newId
                    persistedUser = true
                    modelSequence = 1L
                    _pendingLocalUserMessage.value = null
                } else {
                    val userSeq = (historyBeforePrompt.maxOfOrNull { it.sequence } ?: -1L) + 1L
                    modelSequence = userSeq + 1L
                    val appendResult = chatStore.appendMessage(
                        userId = currentUserId,
                        chatId = targetChatId,
                        role = "user",
                        text = prompt,
                        sequence = userSeq,
                        languageCode = languageCode,
                    )
                    if (appendResult.isFailure) {
                        val error = appendResult.exceptionOrNull()
                        Log.e(TAG, "Failed to persist user message", error)
                        _generationState.value = GenerationState.Error(
                            message = friendlyErrorMessage(error),
                            failedPrompt = prompt,
                            chatId = targetChatId,
                            userMessagePersisted = false,
                            historySnapshot = historyBeforePrompt,
                            nextSequence = modelSequence,
                            languageCode = languageCode,
                        )
                        return@launch
                    }
                    persistedUser = true
                    _pendingLocalUserMessage.value = null
                }
            }

            try {
                var usingFallback = false
                val replyText = aiService.streamReply(
                    history = historyBeforePrompt,
                    userPrompt = prompt,
                    onUsingFallback = {
                        usingFallback = true
                        _generationState.value = GenerationState.Thinking(usingFallback = true)
                    },
                    onChunkAccumulated = { accumulated ->
                        _generationState.value = GenerationState.Streaming(
                            partialText = accumulated,
                            usingFallback = usingFallback,
                        )
                    },
                )

                if (replyText.isBlank()) {
                    _generationState.value = GenerationState.Error(
                        message = "Nova AI returned an empty response. Please try again.",
                        failedPrompt = prompt,
                        chatId = targetChatId,
                        userMessagePersisted = persistedUser,
                        historySnapshot = historyBeforePrompt,
                        nextSequence = modelSequence,
                        languageCode = languageCode,
                    )
                    return@launch
                }

                val safeChatId = requireNotNull(targetChatId)
                val saveReplyResult = chatStore.appendMessage(
                    userId = currentUserId,
                    chatId = safeChatId,
                    role = "model",
                    text = replyText,
                    sequence = modelSequence,
                    languageCode = detectLanguageCode(replyText),
                )
                if (saveReplyResult.isFailure) {
                    val error = saveReplyResult.exceptionOrNull()
                    Log.e(TAG, "Failed to persist Gemini reply", error)
                    _events.tryEmit(
                        error?.localizedMessage ?: "Reply generated, but failed to save to history.",
                    )
                }
                _generationState.value = GenerationState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini streaming timed out after fallback attempt", e)
                _generationState.value = GenerationState.Error(
                    message = "Response timed out after trying both models. Please check your connection and retry.",
                    failedPrompt = prompt,
                    chatId = targetChatId,
                    userMessagePersisted = persistedUser,
                    historySnapshot = historyBeforePrompt,
                    nextSequence = modelSequence,
                    languageCode = languageCode,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini generation failed", e)
                _generationState.value = GenerationState.Error(
                    message = friendlyErrorMessage(e),
                    failedPrompt = prompt,
                    chatId = targetChatId,
                    userMessagePersisted = persistedUser,
                    historySnapshot = historyBeforePrompt,
                    nextSequence = modelSequence,
                    languageCode = languageCode,
                )
            }
        }
    }

    fun renameChat(chatId: String, newTitle: String) {
        viewModelScope.launch {
            val result = chatStore.renameChat(currentUserId, chatId, newTitle)
            if (result.isFailure) {
                _events.tryEmit(
                    result.exceptionOrNull()?.localizedMessage ?: "Failed to rename chat.",
                )
            }
        }
    }

    fun togglePinChat(session: ChatSession) {
        val nextPinned = !session.pinned
        viewModelScope.launch {
            val result = chatStore.setChatPinned(currentUserId, session.id, nextPinned)
            if (result.isSuccess) {
                _events.tryEmit(if (nextPinned) "Chat pinned" else "Chat unpinned")
            } else {
                _events.tryEmit(
                    result.exceptionOrNull()?.localizedMessage ?: "Failed to update pin status.",
                )
            }
        }
    }

    fun deleteChat(chatId: String, successToast: String = "Chat cleared") {
        viewModelScope.launch {
            if (_activeChatId.value == chatId) {
                cancelActiveGeneration()
                _activeChatId.value = null
                _editingMessageId.value = null
                _generationState.value = GenerationState.Idle
                _pendingLocalUserMessage.value = null
            }
            val result = chatStore.deleteChat(currentUserId, chatId)
            if (result.isSuccess) {
                _events.tryEmit(successToast)
            } else {
                _events.tryEmit(
                    result.exceptionOrNull()?.localizedMessage ?: "Failed to delete chat.",
                )
            }
        }
    }

    fun clearCurrentChat() {
        val currentId = _activeChatId.value
        if (currentId.isNullOrBlank()) {
            startNewChat()
            return
        }
        deleteChat(currentId, successToast = "Chat cleared")
    }

    fun clearAllHistory(successToast: String = "All chat history cleared") {
        if (_isBusyClearing.value) return
        viewModelScope.launch {
            _isBusyClearing.value = true
            cancelActiveGeneration()
            _activeChatId.value = null
            _editingMessageId.value = null
            _generationState.value = GenerationState.Idle
            _pendingLocalUserMessage.value = null

            val result = chatStore.clearAllChats(currentUserId)
            _isBusyClearing.value = false
            if (result.isSuccess) {
                _events.tryEmit(successToast)
            } else {
                _events.tryEmit(
                    result.exceptionOrNull()?.localizedMessage ?: "Failed to clear chat history.",
                )
            }
        }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDarkMode(enabled)
        }
    }

    fun setAutoSpeakVoice(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAutoSpeakVoice(enabled)
        }
    }

    fun setTtsSpeed(speed: Float) {
        viewModelScope.launch {
            preferencesRepository.setTtsSpeed(speed)
        }
    }

    fun setTtsPitch(pitch: Float) {
        viewModelScope.launch {
            preferencesRepository.setTtsPitch(pitch)
        }
    }

    fun setPreferredVoiceName(voiceName: String) {
        viewModelScope.launch {
            preferencesRepository.setPreferredVoiceName(voiceName)
        }
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setWakeWordEnabled(enabled)
        }
    }

    fun setBargeInEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setBargeInEnabled(enabled)
        }
    }

    fun setPerformanceMode(modeKey: String) {
        viewModelScope.launch {
            preferencesRepository.setPerformanceMode(modeKey)
        }
    }

    fun exitGuestModeToWelcome() {
        cancelActiveGeneration()
        viewModelScope.launch {
            preferencesRepository.setGuestMode(false)
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private fun friendlyErrorMessage(error: Throwable?): String {
        val raw = error?.localizedMessage?.trim().orEmpty()
        return raw.ifEmpty { "Something went wrong while contacting Nova AI. Please retry." }
    }

    override fun onCleared() {
        super.onCleared()
        activeGenerationJob?.cancel()
    }

    private companion object {
        const val MAX_SESSION_PAGE_LIMIT = 200
        const val MAX_MESSAGE_PAGE_LIMIT = 500
        const val SEARCH_EXPANSION_LIMIT = 100
    }
}
