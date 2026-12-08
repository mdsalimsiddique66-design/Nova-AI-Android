package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.audio.NovaTtsController
import com.example.audio.TtsPlaybackState
import com.example.audio.TtsStatus
import com.example.data.model.ChatConstants
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.DefaultStarterPrompts
import com.example.data.model.StarterPrompt
import com.example.data.model.languageBadgeLabel
import com.example.firebase.onGoogleSignInClicked
import com.example.firebase.signOutUser
import com.example.ui.components.AiMessageBubble
import com.example.ui.components.ChatHistoryDrawerContent
import com.example.ui.components.ErrorRetryCard
import com.example.ui.components.ShisAuroraBackground
import com.example.ui.components.ShisHeroLogoOrb
import com.example.ui.components.ShisLogoAvatar
import com.example.ui.components.TypingIndicatorBubble
import com.example.ui.components.UserMessageBubble
import com.example.ui.theme.LocalShisColors
import com.example.ui.theme.fontFamilyForText
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.GenerationState
import com.example.ui.viewmodel.StreamState
import com.example.util.MediaAndExportUtils
import kotlinx.coroutines.launch

private const val COMPOSER_TTS_ID = "composer_selection"

@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    userDisplayName: String,
    userEmail: String,
    onSignedOut: () -> Unit,
    embeddedInShell: Boolean = false,
    ttsController: NovaTtsController? = null,
    onOpenLiveAssistant: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val sessionsState by viewModel.chatSessionsState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val activeChatId by viewModel.activeChatId.collectAsStateWithLifecycle()
    val inputText by viewModel.inputText.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val generationState by viewModel.generationState.collectAsStateWithLifecycle()
    val pendingLocalUserMessage by viewModel.pendingLocalUserMessage.collectAsStateWithLifecycle()
    val isBusyClearing by viewModel.isBusyClearing.collectAsStateWithLifecycle()
    val editingMessageId by viewModel.editingMessageId.collectAsStateWithLifecycle()
    val isSavingMessageEdit by viewModel.isSavingMessageEdit.collectAsStateWithLifecycle()
    val hasOlderMessages by viewModel.hasOlderMessages.collectAsStateWithLifecycle()
    val ttsState: TtsPlaybackState = if (ttsController != null) {
        ttsController.state.collectAsStateWithLifecycle().value
    } else {
        TtsPlaybackState()
    }

    val isGuestMode = viewModel.isGuestMode
    val copiedLabel = stringResource(R.string.action_copied)
    val clipboardErrorLabel = stringResource(R.string.error_clipboard_copy)
    val selectTipLabel = stringResource(R.string.tts_select_tip)

    LaunchedEffect(activeChatId) {
        if (ttsState.activeItemId != "nova_live") {
            ttsController?.stop()
        }
    }

    var showClearCurrentChatDialog by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var sessionToDelete by remember { mutableStateOf<ChatSession?>(null) }
    var sessionToRename by remember { mutableStateOf<ChatSession?>(null) }
    var messageToDelete by remember { mutableStateOf<ChatMessage?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var isSigningInWithGoogle by remember { mutableStateOf(false) }

    BackHandler(enabled = editingMessageId != null && !isSavingMessageEdit) {
        viewModel.cancelEditingMessage()
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { eventMessage ->
            snackbarHostState.showSnackbar(eventMessage)
        }
    }

    val copyToClipboard: (String) -> Unit = remember(context, copiedLabel, clipboardErrorLabel) {
        { text ->
            val copiedOk = try {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                if (clipboard != null) {
                    // Preserve exact formatting, indentation, and line breaks verbatim.
                    clipboard.setPrimaryClip(ClipData.newPlainText("Nova AI", text))
                    true
                } else {
                    false
                }
            } catch (_: Exception) {
                false
            }
            scope.launch {
                snackbarHostState.showSnackbar(if (copiedOk) copiedLabel else clipboardErrorLabel)
            }
        }
    }

    val shareTextResponse: (String) -> Unit = remember(context) {
        { text -> MediaAndExportUtils.shareText(context, text, "Nova AI") }
    }

    val activeSessionTitle = remember(sessionsState, activeChatId) {
        val list = (sessionsState as? StreamState.Success)?.data.orEmpty()
        list.firstOrNull { it.id == activeChatId }?.title
    }

    val hasActiveChatContent = remember(messagesState, pendingLocalUserMessage, generationState, activeChatId) {
        val persisted = (messagesState as? StreamState.Success)?.data.orEmpty()
        !activeChatId.isNullOrBlank() ||
            persisted.isNotEmpty() ||
            !pendingLocalUserMessage.isNullOrBlank() ||
            generationState !is GenerationState.Idle
    }

    val handleSpeakSelectionOrDraft: (String?) -> Unit = remember(context, ttsController, selectTipLabel) {
        { selectedOrDraft ->
            val ctrl = ttsController
            if (ctrl != null) {
                val cur = ctrl.state.value
                if (cur.activeItemId == COMPOSER_TTS_ID && cur.isActive) {
                    if (cur.status == TtsStatus.PAUSED) ctrl.resume() else ctrl.pause()
                } else {
                    val trimmed = selectedOrDraft?.trim().orEmpty()
                    if (trimmed.isNotEmpty()) {
                        ctrl.speakText(COMPOSER_TTS_ID, trimmed)
                    } else {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clipText = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }
                            ?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                        if (clipText.isNotEmpty()) {
                            ctrl.speakText(COMPOSER_TTS_ID, clipText)
                            scope.launch { snackbarHostState.showSnackbar("Reading copied text") }
                        } else {
                            scope.launch { snackbarHostState.showSnackbar(selectTipLabel) }
                        }
                    }
                }
            }
        }
    }

    val handleInstallVoice: () -> Unit = remember(context) {
        {
            if (!NovaTtsController.openInstallTtsData(context)) {
                scope.launch {
                    snackbarHostState.showSnackbar("Open Android Settings → Accessibility → Text-to-speech output to install voices.")
                }
            }
        }
    }

    val handleSignOut: () -> Unit = {
        ttsController?.stop()
        signOutUser(
            credentialManager = credentialManager,
            scope = scope,
            onBeforeSignOut = { viewModel.cancelActiveGeneration() },
            onSignOutComplete = onSignedOut,
        )
    }

    val handleGoogleSignInFromGuest: () -> Unit = {
        if (!isSigningInWithGoogle) {
            isSigningInWithGoogle = true
            onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    isSigningInWithGoogle = false
                },
                onAuthError = { msg ->
                    isSigningInWithGoogle = false
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                },
                scope = scope,
                onAuthCancelled = {
                    isSigningInWithGoogle = false
                },
            )
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpandedScreen = maxWidth >= 840.dp
        val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

        BackHandler(enabled = !isExpandedScreen && drawerState.isOpen) {
            scope.launch { drawerState.close() }
        }

        val drawerContent: @Composable () -> Unit = {
            ChatHistoryDrawerContent(
                sessionsState = sessionsState,
                activeChatId = activeChatId,
                searchQuery = searchQuery,
                isGuestMode = isGuestMode,
                isSigningInWithGoogle = isSigningInWithGoogle,
                darkModeEnabled = preferences.darkModeEnabled,
                userDisplayName = userDisplayName,
                userEmail = userEmail,
                isBusyClearing = isBusyClearing,
                onSearchQueryChange = viewModel::onSearchQueryChanged,
                onNewChat = {
                    viewModel.startNewChat()
                    if (!isExpandedScreen) scope.launch { drawerState.close() }
                },
                onSelectChat = { chatId ->
                    viewModel.selectChat(chatId)
                    if (!isExpandedScreen) scope.launch { drawerState.close() }
                },
                onTogglePin = viewModel::togglePinChat,
                onRequestRenameChat = { session ->
                    sessionToRename = session
                    renameDraft = session.title
                },
                onRequestDeleteChat = { session ->
                    sessionToDelete = session
                },
                onRequestClearHistory = {
                    showClearHistoryDialog = true
                },
                onToggleDarkMode = viewModel::setDarkMode,
                onGoogleSignInFromGuest = {
                    handleGoogleSignInFromGuest()
                },
                onSignOut = {
                    if (!isExpandedScreen) scope.launch { drawerState.close() }
                    handleSignOut()
                },
            )
        }

        if (isExpandedScreen) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .width(308.dp)
                        .fillMaxHeight(),
                ) {
                    drawerContent()
                }
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    ChatMainPane(
                        showMenuButton = false,
                        embeddedInShell = embeddedInShell,
                        isGuestMode = isGuestMode,
                        hasActiveChatContent = hasActiveChatContent,
                        activeSessionTitle = activeSessionTitle,
                        messagesState = messagesState,
                        pendingLocalUserMessage = pendingLocalUserMessage,
                        generationState = generationState,
                        editingMessageId = editingMessageId,
                        isSavingMessageEdit = isSavingMessageEdit,
                        hasOlderMessages = hasOlderMessages,
                        inputText = inputText,
                        darkModeEnabled = preferences.darkModeEnabled,
                        ttsState = ttsState,
                        snackbarHostState = snackbarHostState,
                        onOpenDrawer = {},
                        onOpenLiveAssistant = {
                            ttsController?.stop()
                            onOpenLiveAssistant()
                        },
                        onNewChat = viewModel::startNewChat,
                        onLoadOlderMessages = viewModel::loadOlderMessages,
                        onRequestClearCurrentChat = { showClearCurrentChatDialog = true },
                        onToggleDarkMode = { viewModel.setDarkMode(!preferences.darkModeEnabled) },
                        onInputChanged = viewModel::onInputChanged,
                        onSend = { prompt ->
                            keyboardController?.hide()
                            viewModel.sendMessage(prompt)
                        },
                        onStop = viewModel::stopGeneration,
                        onRetry = viewModel::retryLastMessage,
                        onDismissError = viewModel::dismissError,
                        onCopy = copyToClipboard,
                        onShare = shareTextResponse,
                        onStartEditMessage = { message ->
                            ttsController?.stop()
                            viewModel.startEditingMessage(message)
                        },
                        onSaveEditMessage = { message, newText ->
                            keyboardController?.hide()
                            ttsController?.stop()
                            viewModel.saveAndResendEditedMessage(message, newText)
                        },
                        onCancelEditMessage = {
                            keyboardController?.hide()
                            viewModel.cancelEditingMessage()
                        },
                        onRegenerateMessage = { aiMessage ->
                            keyboardController?.hide()
                            ttsController?.stop()
                            viewModel.regenerateAiMessage(aiMessage)
                        },
                        onRequestDeleteMessage = { message ->
                            messageToDelete = message
                        },
                        onToggleSpeakMessage = { id, text -> ttsController?.toggleSpeakMessage(id, text) },
                        onSpeakSelection = handleSpeakSelectionOrDraft,
                        onStopSpeak = { ttsController?.stop() },
                        onInstallVoice = handleInstallVoice,
                    )
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = LocalShisColors.current.drawerBackground,
                        modifier = Modifier.widthIn(min = 280.dp, max = 324.dp),
                    ) {
                        drawerContent()
                    }
                },
            ) {
                ChatMainPane(
                    showMenuButton = true,
                    embeddedInShell = embeddedInShell,
                    isGuestMode = isGuestMode,
                    hasActiveChatContent = hasActiveChatContent,
                    activeSessionTitle = activeSessionTitle,
                    messagesState = messagesState,
                    pendingLocalUserMessage = pendingLocalUserMessage,
                    generationState = generationState,
                    editingMessageId = editingMessageId,
                    isSavingMessageEdit = isSavingMessageEdit,
                    hasOlderMessages = hasOlderMessages,
                    inputText = inputText,
                    darkModeEnabled = preferences.darkModeEnabled,
                    ttsState = ttsState,
                    snackbarHostState = snackbarHostState,
                    onOpenDrawer = {
                        keyboardController?.hide()
                        scope.launch { drawerState.open() }
                    },
                    onOpenLiveAssistant = {
                        ttsController?.stop()
                        onOpenLiveAssistant()
                    },
                    onNewChat = viewModel::startNewChat,
                    onLoadOlderMessages = viewModel::loadOlderMessages,
                    onRequestClearCurrentChat = { showClearCurrentChatDialog = true },
                    onToggleDarkMode = { viewModel.setDarkMode(!preferences.darkModeEnabled) },
                    onInputChanged = viewModel::onInputChanged,
                    onSend = { prompt ->
                        keyboardController?.hide()
                        viewModel.sendMessage(prompt)
                    },
                    onStop = viewModel::stopGeneration,
                    onRetry = viewModel::retryLastMessage,
                    onDismissError = viewModel::dismissError,
                    onCopy = copyToClipboard,
                    onShare = shareTextResponse,
                    onStartEditMessage = { message ->
                        ttsController?.stop()
                        viewModel.startEditingMessage(message)
                    },
                    onSaveEditMessage = { message, newText ->
                        keyboardController?.hide()
                        ttsController?.stop()
                        viewModel.saveAndResendEditedMessage(message, newText)
                    },
                    onCancelEditMessage = {
                        keyboardController?.hide()
                        viewModel.cancelEditingMessage()
                    },
                    onRegenerateMessage = { aiMessage ->
                        keyboardController?.hide()
                        ttsController?.stop()
                        viewModel.regenerateAiMessage(aiMessage)
                    },
                    onRequestDeleteMessage = { message ->
                        messageToDelete = message
                    },
                    onToggleSpeakMessage = { id, text -> ttsController?.toggleSpeakMessage(id, text) },
                    onSpeakSelection = handleSpeakSelectionOrDraft,
                    onStopSpeak = { ttsController?.stop() },
                    onInstallVoice = handleInstallVoice,
                )
            }
        }
    }

    // Clear Current Chat Confirmation Dialog
    if (showClearCurrentChatDialog) {
        AlertDialog(
            onDismissRequest = { showClearCurrentChatDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.clear_chat_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.clear_chat_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearCurrentChatDialog = false
                        ttsController?.stop()
                        viewModel.clearCurrentChat()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("confirm_clear_current_chat_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_clear),
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCurrentChatDialog = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    // Clear All History Confirmation Dialog
    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.clear_history_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Text(
                    text = stringResource(
                        if (isGuestMode) R.string.clear_history_guest_body else R.string.clear_history_cloud_body,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearHistoryDialog = false
                        ttsController?.stop()
                        viewModel.clearAllHistory()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("confirm_clear_history_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    // Delete Single Chat Confirmation Dialog
    sessionToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { sessionToDelete = null },
            title = {
                Text(
                    text = stringResource(R.string.delete_chat_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Text(
                    text = "${stringResource(R.string.delete_chat_dialog_body)}\n\n\"${target.title}\"",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = fontFamilyForText(target.title),
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = target.id
                        sessionToDelete = null
                        viewModel.deleteChat(id, successToast = "Chat deleted")
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("confirm_delete_chat_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { sessionToDelete = null }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    // Rename Chat Dialog
    sessionToRename?.let { target ->
        AlertDialog(
            onDismissRequest = { sessionToRename = null },
            title = {
                Text(
                    text = stringResource(R.string.rename_chat_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { if (it.length <= ChatConstants.MAX_TITLE_LENGTH) renameDraft = it },
                    placeholder = {
                        Text(text = stringResource(R.string.rename_hint))
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_chat_input"),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cleaned = renameDraft.trim()
                        val id = target.id
                        sessionToRename = null
                        if (cleaned.isNotEmpty()) {
                            viewModel.renameChat(id, cleaned)
                        }
                    },
                    enabled = renameDraft.trim().isNotEmpty(),
                    modifier = Modifier.testTag("confirm_rename_chat_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_save),
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { sessionToRename = null }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    // Delete Single Message Confirmation Dialog
    messageToDelete?.let { target ->
        val snippet = remember(target.text) {
            val collapsed = target.text.trim().replace("\n", " ")
            if (collapsed.length <= 140) collapsed else collapsed.take(137).trimEnd() + "…"
        }
        AlertDialog(
            onDismissRequest = { messageToDelete = null },
            title = {
                Text(
                    text = stringResource(R.string.delete_message_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.delete_message_dialog_body),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (snippet.isNotEmpty()) {
                        Text(
                            text = "\"$snippet\"",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = fontFamilyForText(snippet),
                                textDirection = TextDirection.Content,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val toDelete = target
                        messageToDelete = null
                        val targetMsgId = toDelete.id.ifEmpty { "seq_${toDelete.sequence}" }
                        if (ttsState.activeItemId == targetMsgId && ttsState.isActive) {
                            ttsController?.stop()
                        }
                        viewModel.deleteMessage(toDelete)
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("confirm_delete_message_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { messageToDelete = null }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun ChatMainPane(
    showMenuButton: Boolean,
    embeddedInShell: Boolean,
    isGuestMode: Boolean,
    hasActiveChatContent: Boolean,
    activeSessionTitle: String?,
    messagesState: StreamState<List<ChatMessage>>,
    pendingLocalUserMessage: String?,
    generationState: GenerationState,
    editingMessageId: String?,
    isSavingMessageEdit: Boolean,
    hasOlderMessages: Boolean,
    inputText: String,
    darkModeEnabled: Boolean,
    ttsState: TtsPlaybackState,
    snackbarHostState: SnackbarHostState,
    onOpenDrawer: () -> Unit,
    onOpenLiveAssistant: () -> Unit,
    onNewChat: () -> Unit,
    onLoadOlderMessages: () -> Unit,
    onRequestClearCurrentChat: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onInputChanged: (String) -> Unit,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    onDismissError: () -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onStartEditMessage: (ChatMessage) -> Unit,
    onSaveEditMessage: (ChatMessage, String) -> Unit,
    onCancelEditMessage: () -> Unit,
    onRegenerateMessage: (ChatMessage) -> Unit,
    onRequestDeleteMessage: (ChatMessage) -> Unit,
    onToggleSpeakMessage: (String, String) -> Unit,
    onSpeakSelection: (String?) -> Unit,
    onStopSpeak: () -> Unit,
    onInstallVoice: () -> Unit,
) {
    val shisColors = LocalShisColors.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val copyLabel = stringResource(R.string.action_copy)
    val copiedLabel = stringResource(R.string.action_copied)
    val retryLabel = stringResource(R.string.action_retry)
    val newChatLabel = stringResource(R.string.new_chat)
    val thinkingLabel = stringResource(R.string.thinking_label)
    val fallbackLabel = stringResource(R.string.fallback_label)
    val statusLabel = stringResource(
        if (isGuestMode) R.string.status_guest_ready else R.string.status_cloud_ready,
    )

    val persistedMessages = (messagesState as? StreamState.Success)?.data.orEmpty()
    val showPendingUser = !pendingLocalUserMessage.isNullOrBlank() &&
        persistedMessages.lastOrNull()?.let { it.belongsToUser() && it.text == pendingLocalUserMessage } != true

    val isEmptyConversation = messagesState is StreamState.Success &&
        persistedMessages.isEmpty() &&
        !showPendingUser &&
        generationState is GenerationState.Idle

    val totalItemsCount = persistedMessages.size +
        (if (showPendingUser) 1 else 0) +
        (if (generationState !is GenerationState.Idle) 1 else 0)

    val showScrollToBottom by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            layoutInfo.totalItemsCount > 2 && lastVisible < layoutInfo.totalItemsCount - 2
        }
    }

    val streamingLength = (generationState as? GenerationState.Streaming)?.partialText?.length ?: 0
    LaunchedEffect(totalItemsCount, streamingLength) {
        if (totalItemsCount > 0 && !showScrollToBottom) {
            listState.animateScrollToItem(index = (totalItemsCount - 1).coerceAtLeast(0))
        }
    }

    ShisAuroraBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .then(if (embeddedInShell) Modifier else Modifier.navigationBarsPadding())
                        .imePadding(),
                )
            },
            topBar = {
                ChatTopBar(
                    showMenuButton = showMenuButton,
                    showClearChatButton = hasActiveChatContent,
                    title = activeSessionTitle ?: stringResource(R.string.app_name),
                    subtitle = statusLabel,
                    darkModeEnabled = darkModeEnabled,
                    onOpenDrawer = onOpenDrawer,
                    onOpenLiveAssistant = onOpenLiveAssistant,
                    onClearChat = onRequestClearCurrentChat,
                    onToggleDarkMode = onToggleDarkMode,
                    onNewChat = onNewChat,
                )
            },
            bottomBar = {
                ChatComposerBar(
                    inputText = inputText,
                    placeholder = stringResource(R.string.input_placeholder),
                    isGenerating = generationState is GenerationState.Thinking ||
                        generationState is GenerationState.Streaming,
                    ttsState = ttsState,
                    applyNavBarPadding = !embeddedInShell,
                    onInputChanged = onInputChanged,
                    onSend = { onSend(inputText) },
                    onStop = onStop,
                    onSpeakSelection = onSpeakSelection,
                    onStopSpeak = onStopSpeak,
                    onInstallVoice = onInstallVoice,
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter,
            ) {
                when {
                    messagesState is StreamState.Loading && !showPendingUser -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("chat_loading_state"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            ShisLogoAvatar(size = 52.dp, pulsing = true)
                            Spacer(modifier = Modifier.height(14.dp))
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.loading_conversation),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    messagesState is StreamState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            ErrorRetryCard(
                                message = messagesState.message,
                                retryLabel = newChatLabel,
                                onRetry = onNewChat,
                                onDismiss = onNewChat,
                                modifier = Modifier.widthIn(max = 460.dp),
                            )
                        }
                    }

                    isEmptyConversation -> {
                        WelcomeEmptyState(
                            onPromptClick = { onSend(it.prompt) },
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 680.dp),
                        )
                    }

                    else -> {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(
                                start = 14.dp,
                                end = 14.dp,
                                top = 12.dp,
                                bottom = 20.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 760.dp)
                                .testTag("chat_messages_list"),
                        ) {
                            val actionsEnabled = generationState !is GenerationState.Thinking &&
                                generationState !is GenerationState.Streaming &&
                                !isSavingMessageEdit

                            if (hasOlderMessages) {
                                item(key = "load_earlier_messages_header") {
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = shisColors.cardGlassBackground,
                                            border = BorderStroke(1.dp, shisColors.aiBubbleBorder.copy(alpha = 0.55f)),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 40.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .clickable(onClick = onLoadOlderMessages)
                                                .testTag("chat_load_earlier_messages_button"),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.load_earlier_messages),
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            items(
                                items = persistedMessages,
                                key = { it.id.ifEmpty { "seq_${it.sequence}_${it.role}" } },
                            ) { message ->
                                if (message.belongsToUser()) {
                                    val isBeingEdited = message.id.isNotBlank() && editingMessageId == message.id
                                    UserMessageBubble(
                                        text = message.text,
                                        timestamp = message.createdAt,
                                        copyLabel = copyLabel,
                                        copiedLabel = copiedLabel,
                                        isEditing = isBeingEdited,
                                        isSavingEdit = isBeingEdited && isSavingMessageEdit,
                                        actionsEnabled = actionsEnabled,
                                        onCopy = onCopy,
                                        onStartEdit = if (message.id.isNotBlank()) {
                                            { onStartEditMessage(message) }
                                        } else {
                                            null
                                        },
                                        onSaveEdit = { updatedText ->
                                            onSaveEditMessage(message, updatedText)
                                        },
                                        onCancelEdit = onCancelEditMessage,
                                        onShare = onShare,
                                        onDelete = if (message.id.isNotBlank()) {
                                            { onRequestDeleteMessage(message) }
                                        } else {
                                            null
                                        },
                                    )
                                } else {
                                    val msgId = message.id.ifEmpty { "seq_${message.sequence}" }
                                    AiMessageBubble(
                                        text = message.text,
                                        timestamp = message.createdAt,
                                        copyLabel = copyLabel,
                                        copiedLabel = copiedLabel,
                                        isStreaming = false,
                                        actionsEnabled = actionsEnabled,
                                        onCopy = onCopy,
                                        onShare = onShare,
                                        onRegenerate = { onRegenerateMessage(message) },
                                        onDelete = if (message.id.isNotBlank()) {
                                            { onRequestDeleteMessage(message) }
                                        } else {
                                            null
                                        },
                                        messageId = msgId,
                                        ttsState = ttsState,
                                        onToggleSpeak = { onToggleSpeakMessage(msgId, message.text) },
                                        onStopSpeak = onStopSpeak,
                                        onInstallVoice = onInstallVoice,
                                    )
                                }
                            }

                            if (showPendingUser && pendingLocalUserMessage != null) {
                                item(key = "pending_local_user_msg") {
                                    UserMessageBubble(
                                        text = pendingLocalUserMessage,
                                        timestamp = null,
                                        copyLabel = copyLabel,
                                        copiedLabel = copiedLabel,
                                        actionsEnabled = false,
                                        onCopy = onCopy,
                                        onShare = onShare,
                                    )
                                }
                            }

                            when (generationState) {
                                GenerationState.Idle -> Unit

                                is GenerationState.Thinking -> {
                                    item(key = "typing_indicator_item") {
                                        TypingIndicatorBubble(
                                            statusLabel = if (generationState.usingFallback) {
                                                fallbackLabel
                                            } else {
                                                thinkingLabel
                                            },
                                        )
                                    }
                                }

                                is GenerationState.Streaming -> {
                                    item(key = "streaming_ai_item") {
                                        AiMessageBubble(
                                            text = generationState.partialText,
                                            timestamp = null,
                                            copyLabel = copyLabel,
                                            copiedLabel = copiedLabel,
                                            isStreaming = true,
                                            onCopy = onCopy,
                                        )
                                    }
                                }

                                is GenerationState.Error -> {
                                    item(key = "error_retry_item") {
                                        ErrorRetryCard(
                                            message = generationState.message,
                                            retryLabel = retryLabel,
                                            onRetry = onRetry,
                                            onDismiss = onDismissError,
                                        )
                                    }
                                }
                            }
                        }

                        // Floating scroll-to-bottom button
                        AnimatedVisibility(
                            visible = showScrollToBottom,
                            enter = fadeIn() + scaleIn(),
                            exit = fadeOut() + scaleOut(),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp),
                        ) {
                            SmallFloatingActionButton(
                                onClick = {
                                    scope.launch {
                                        if (totalItemsCount > 0) {
                                            listState.animateScrollToItem(totalItemsCount - 1)
                                        }
                                    }
                                },
                                shape = CircleShape,
                                containerColor = shisColors.composerBackground,
                                contentColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .border(1.dp, shisColors.aiBubbleBorder, CircleShape)
                                    .testTag("scroll_to_bottom_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = stringResource(R.string.cd_scroll_bottom),
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatTopBar(
    showMenuButton: Boolean,
    showClearChatButton: Boolean,
    title: String,
    subtitle: String,
    darkModeEnabled: Boolean,
    onOpenDrawer: () -> Unit,
    onOpenLiveAssistant: () -> Unit,
    onClearChat: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onNewChat: () -> Unit,
) {
    val shisColors = LocalShisColors.current
    Surface(
        color = MaterialTheme.colorScheme.background.copy(alpha = if (shisColors.isDark) 0.84f else 0.92f),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showMenuButton) {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier.testTag("open_drawer_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = stringResource(R.string.cd_open_drawer),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(8.dp))
            }

            ShisLogoAvatar(size = 32.dp)
            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                val appBrandName = stringResource(R.string.app_name)
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = if (title == appBrandName) {
                            MaterialTheme.typography.titleMedium.fontFamily
                        } else {
                            fontFamilyForText(title)
                        },
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.5.dp)
                            .clip(CircleShape)
                            .background(shisColors.liveStatusDot),
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (showClearChatButton) {
                IconButton(
                    onClick = onClearChat,
                    modifier = Modifier.testTag("clear_chat_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteSweep,
                        contentDescription = stringResource(R.string.cd_clear_chat),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }

            IconButton(
                onClick = onToggleDarkMode,
                modifier = Modifier.testTag("topbar_theme_toggle"),
            ) {
                Icon(
                    imageVector = if (darkModeEnabled) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                    contentDescription = stringResource(R.string.cd_toggle_theme),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }

            // Hands-free Nova Live AI shortcut
            IconButton(
                onClick = onOpenLiveAssistant,
                modifier = Modifier
                    .padding(end = 2.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f))
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f),
                        shape = CircleShape,
                    )
                    .testTag("chat_open_live_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = stringResource(R.string.cd_open_live),
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp),
                )
            }

            IconButton(
                onClick = onNewChat,
                modifier = Modifier
                    .padding(end = 2.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                    .testTag("new_chat_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddComment,
                    contentDescription = stringResource(R.string.cd_new_chat),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

@Composable
private fun WelcomeEmptyState(
    onPromptClick: (StarterPrompt) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shisColors = LocalShisColors.current

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.height(18.dp))

        ShisHeroLogoOrb(orbSize = 104.dp)

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = stringResource(R.string.welcome_title),
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = stringResource(R.string.app_tagline),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.secondary,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.welcome_subtitle),
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 430.dp),
        )

        Spacer(modifier = Modifier.height(26.dp))

        // Responsive 2-column multilingual suggestion grid (no language selector)
        val rows = remember { DefaultStarterPrompts.chunked(2) }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            rows.forEachIndexed { rowIdx, pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEachIndexed { colIdx, item ->
                        val flatIndex = rowIdx * 2 + colIdx
                        StarterPromptCard(
                            prompt = item,
                            onClick = { onPromptClick(item) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("starter_prompt_$flatIndex"),
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = stringResource(R.string.security_footer),
            style = MaterialTheme.typography.labelSmall,
            color = shisColors.subtleText,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun StarterPromptCard(
    prompt: StarterPrompt,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shisColors = LocalShisColors.current
    val shape = RoundedCornerShape(18.dp)

    Surface(
        shape = shape,
        color = shisColors.cardGlassBackground,
        border = BorderStroke(1.dp, shisColors.aiBubbleBorder.copy(alpha = 0.65f)),
        modifier = modifier
            .defaultMinSize(minHeight = 114.dp)
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (prompt.highlightSecondary) {
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                        },
                    )
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
                Text(
                    text = prompt.categoryTag,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = fontFamilyForText(prompt.categoryTag),
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = if (prompt.highlightSecondary) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = prompt.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = fontFamilyForText(prompt.title),
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = prompt.subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = fontFamilyForText(prompt.subtitle),
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ChatComposerBar(
    inputText: String,
    placeholder: String,
    isGenerating: Boolean,
    ttsState: TtsPlaybackState,
    applyNavBarPadding: Boolean = true,
    onInputChanged: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onSpeakSelection: (String?) -> Unit,
    onStopSpeak: () -> Unit,
    onInstallVoice: () -> Unit,
) {
    val shisColors = LocalShisColors.current
    var isFocused by remember { mutableStateOf(false) }
    var textFieldValue by remember { mutableStateOf(TextFieldValue(inputText)) }
    LaunchedEffect(inputText) {
        if (textFieldValue.text != inputText) {
            textFieldValue = TextFieldValue(
                text = inputText,
                selection = TextRange(inputText.length),
            )
        }
    }

    val hasSelection = !textFieldValue.selection.collapsed
    val isComposerTtsActive = ttsState.activeItemId == COMPOSER_TTS_ID &&
        (ttsState.isActive || ttsState.status == TtsStatus.ERROR)
    val isComposerSpeaking = isComposerTtsActive && ttsState.status == TtsStatus.PLAYING
    val isComposerPaused = isComposerTtsActive && ttsState.status == TtsStatus.PAUSED
    val canSend = inputText.isNotBlank() && !isGenerating
    val pillShape = RoundedCornerShape(26.dp)
    val borderColor = if (isFocused) {
        MaterialTheme.colorScheme.primary
    } else {
        shisColors.composerBorder
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (applyNavBarPadding) Modifier.navigationBarsPadding() else Modifier)
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AnimatedVisibility(visible = isComposerTtsActive) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = shisColors.composerBackground,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("composer_tts_mini_bar"),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            IconButton(
                                onClick = { onSpeakSelection(null) },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)),
                            ) {
                                Icon(
                                    imageVector = if (isComposerSpeaking) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(
                                        if (isComposerSpeaking) R.string.cd_pause_speech else R.string.cd_resume_speech,
                                    ),
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                val badge = languageBadgeLabel(ttsState.detectedLanguageCode)
                                val label = when (ttsState.status) {
                                    TtsStatus.PREPARING -> stringResource(R.string.tts_preparing)
                                    TtsStatus.PLAYING -> "${stringResource(R.string.tts_speaking)} · $badge"
                                    TtsStatus.PAUSED -> "${stringResource(R.string.tts_paused)} · $badge"
                                    TtsStatus.ERROR -> ttsState.errorMessage ?: "TTS error"
                                    TtsStatus.IDLE -> ""
                                }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (ttsState.status == TtsStatus.ERROR) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val snippet = ttsState.missingLanguageWarning
                                    ?: ttsState.currentChunkText
                                if (snippet.isNotBlank() && ttsState.status != TtsStatus.ERROR) {
                                    Text(
                                        text = snippet,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = fontFamilyForText(snippet),
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (ttsState.missingLanguageWarning != null) {
                                TextButton(
                                    onClick = onInstallVoice,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.tts_install_voice),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    )
                                }
                            }
                            IconButton(
                                onClick = onStopSpeak,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = stringResource(R.string.cd_stop_speech),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        if (ttsState.isActive && ttsState.totalChunks > 0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { ttsState.progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = MaterialTheme.colorScheme.secondary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(pillShape)
                    .background(shisColors.composerBackground)
                    .border(if (isFocused) 1.5.dp else 1.dp, borderColor, pillShape)
                    .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 40.dp)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (textFieldValue.text.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color = shisColors.subtleText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = textFieldValue,
                        onValueChange = { updated ->
                            textFieldValue = updated
                            if (updated.text != inputText) {
                                onInputChanged(updated.text)
                            }
                        },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontFamily = fontFamilyForText(textFieldValue.text),
                            textDirection = TextDirection.Content,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                        ),
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { isFocused = it.isFocused }
                            .testTag("message_input"),
                    )
                }

                // Speaker button to read selected text, input draft, or copied clipboard text (48dp touch target)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isComposerSpeaking -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f)
                                hasSelection -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                else -> Color.Transparent
                            },
                        )
                        .clickable {
                            val selectedText = if (hasSelection) {
                                val min = minOf(textFieldValue.selection.start, textFieldValue.selection.end)
                                val max = maxOf(textFieldValue.selection.start, textFieldValue.selection.end)
                                textFieldValue.text.substring(min, max)
                            } else {
                                textFieldValue.text
                            }
                            onSpeakSelection(selectedText)
                        }
                        .testTag("composer_speak_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = when {
                            isComposerSpeaking -> Icons.Rounded.Pause
                            isComposerPaused -> Icons.Rounded.PlayArrow
                            else -> Icons.AutoMirrored.Rounded.VolumeUp
                        },
                        contentDescription = stringResource(R.string.cd_speak_selected),
                        tint = when {
                            isComposerTtsActive -> MaterialTheme.colorScheme.secondary
                            hasSelection || textFieldValue.text.isNotBlank() -> MaterialTheme.colorScheme.primary
                            else -> shisColors.subtleText
                        },
                        modifier = Modifier.size(20.dp),
                    )
                }

                // Send / Stop circular gradient button (48dp touch target)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .then(
                            when {
                                isGenerating -> Modifier.background(MaterialTheme.colorScheme.error)
                                canSend -> Modifier.background(shisColors.accentBrush)
                                else -> Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            },
                        )
                        .clickable(enabled = isGenerating || canSend) {
                            if (isGenerating) onStop() else onSend()
                        }
                        .testTag(if (isGenerating) "stop_button" else "send_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isGenerating) {
                            Icons.Rounded.Stop
                        } else {
                            Icons.AutoMirrored.Rounded.Send
                        },
                        contentDescription = stringResource(
                            if (isGenerating) R.string.cd_stop_generation else R.string.cd_send_message,
                        ),
                        tint = if (isGenerating || canSend) {
                            Color.White
                        } else {
                            shisColors.subtleText
                        },
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }
    }
}
