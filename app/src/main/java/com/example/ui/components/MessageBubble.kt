package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.TtsPlaybackState
import com.example.audio.TtsStatus
import com.example.data.model.ChatConstants
import com.example.data.model.languageBadgeLabel
import com.example.ui.theme.LocalShisColors
import com.example.ui.theme.fontFamilyForText
import com.google.firebase.Timestamp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Locale

private fun formatMessageTime(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return ""
    return SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)
}

@Composable
fun UserMessageBubble(
    text: String,
    timestamp: Timestamp?,
    copyLabel: String = "Copy",
    copiedLabel: String = "Copied!",
    isEditing: Boolean = false,
    isSavingEdit: Boolean = false,
    actionsEnabled: Boolean = true,
    onCopy: ((String) -> Unit)? = null,
    onStartEdit: (() -> Unit)? = null,
    onSaveEdit: ((String) -> Unit)? = null,
    onCancelEdit: (() -> Unit)? = null,
    onShare: ((String) -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val shisColors = LocalShisColors.current
    val bubbleShape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = 20.dp,
        bottomEnd = 6.dp,
    )
    val timeLabel = remember(timestamp) { formatMessageTime(timestamp) }
    var justCopied by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(2000)
            justCopied = false
        }
    }

    val showAnyActions = onCopy != null || onStartEdit != null || onShare != null || onDelete != null

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("user_message_bubble"),
        horizontalAlignment = Alignment.End,
    ) {
        if (isEditing && onSaveEdit != null && onCancelEdit != null) {
            UserInlineEditCard(
                initialText = text,
                isSaving = isSavingEdit,
                onSave = onSaveEdit,
                onCancel = onCancelEdit,
            )
        } else {
            Box(
                modifier = Modifier
                    .widthIn(max = 316.dp)
                    .clip(bubbleShape)
                    .background(shisColors.userBubbleBrush)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                SelectionContainer {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = fontFamilyForText(text),
                            lineHeight = MaterialTheme.typography.bodyLarge.lineHeight,
                            textDirection = TextDirection.Content,
                        ),
                        color = Color.White,
                    )
                }
            }

            if (showAnyActions || timeLabel.isNotEmpty()) {
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(end = 2.dp),
                ) {
                    if (timeLabel.isNotEmpty()) {
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = shisColors.subtleText,
                            modifier = Modifier.padding(end = 4.dp),
                        )
                    }

                    if (onStartEdit != null) {
                        Row(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .alpha(if (actionsEnabled) 1f else 0.45f)
                                .clickable(enabled = actionsEnabled, onClick = onStartEdit)
                                .testTag("edit_user_message_button")
                                .padding(horizontal = 7.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.cd_edit_message),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = stringResource(R.string.action_edit),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (onCopy != null) {
                        Row(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onCopy(text)
                                    justCopied = true
                                }
                                .testTag("copy_user_message_button")
                                .padding(horizontal = 7.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (justCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.cd_copy_message),
                                tint = if (justCopied) shisColors.liveStatusDot else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (justCopied) copiedLabel else copyLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = fontFamilyForText(if (justCopied) copiedLabel else copyLabel),
                                ),
                                color = if (justCopied) shisColors.liveStatusDot else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (showAnyActions) {
                        Box {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { menuExpanded = true }
                                    .testTag("user_message_menu_button"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.cd_message_actions),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp),
                                )
                            }

                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                                shape = RoundedCornerShape(16.dp),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                if (onStartEdit != null) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_edit)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        enabled = actionsEnabled,
                                        onClick = {
                                            menuExpanded = false
                                            onStartEdit()
                                        },
                                        modifier = Modifier.testTag("menu_edit_user_message"),
                                    )
                                }
                                if (onCopy != null) {
                                    DropdownMenuItem(
                                        text = { Text(copyLabel) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onCopy(text)
                                            justCopied = true
                                        },
                                        modifier = Modifier.testTag("menu_copy_user_message"),
                                    )
                                }
                                if (onShare != null) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_share)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Share,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onShare(text)
                                        },
                                        modifier = Modifier.testTag("menu_share_user_message"),
                                    )
                                }
                                if (onDelete != null) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.padding(vertical = 2.dp),
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_delete)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.Delete,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        colors = MenuDefaults.itemColors(
                                            textColor = MaterialTheme.colorScheme.error,
                                            leadingIconColor = MaterialTheme.colorScheme.error,
                                        ),
                                        enabled = actionsEnabled,
                                        onClick = {
                                            menuExpanded = false
                                            onDelete()
                                        },
                                        modifier = Modifier.testTag("menu_delete_user_message"),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UserInlineEditCard(
    initialText: String,
    isSaving: Boolean,
    onSave: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val shisColors = LocalShisColors.current
    var draft by remember(initialText) { mutableStateOf(initialText) }
    val focusRequester = remember { FocusRequester() }
    val canSave = !isSaving && draft.trim().isNotEmpty()

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = shisColors.cardGlassBackground,
        border = BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth(0.95f)
            .widthIn(max = 460.dp)
            .testTag("user_inline_edit_card"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = stringResource(R.string.edit_message_label),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (draft.length > 500) {
                    Text(
                        text = "${draft.length}/${ChatConstants.MAX_MESSAGE_LENGTH}",
                        style = MaterialTheme.typography.labelSmall,
                        color = shisColors.subtleText,
                    )
                }
            }

            OutlinedTextField(
                value = draft,
                onValueChange = { updated ->
                    if (updated.length <= ChatConstants.MAX_MESSAGE_LENGTH) {
                        draft = updated
                    }
                },
                placeholder = {
                    Text(
                        text = stringResource(R.string.edit_message_hint),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = fontFamilyForText(draft),
                    textDirection = TextDirection.Content,
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                ),
                minLines = 2,
                maxLines = 8,
                enabled = !isSaving,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.secondary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.4f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .testTag("edit_message_input"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onCancel,
                    enabled = !isSaving,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .testTag("cancel_edit_message_button"),
                ) {
                    Text(text = stringResource(R.string.action_cancel))
                }
                Spacer(modifier = Modifier.width(6.dp))
                Button(
                    onClick = { onSave(draft) },
                    enabled = canSave,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .testTag("save_edit_message_button"),
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = stringResource(R.string.action_save_resend),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
fun AiMessageBubble(
    text: String,
    timestamp: Timestamp?,
    copyLabel: String,
    copiedLabel: String,
    isStreaming: Boolean = false,
    actionsEnabled: Boolean = true,
    onCopy: (String) -> Unit,
    onShare: ((String) -> Unit)? = null,
    onRegenerate: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    messageId: String = "",
    ttsState: TtsPlaybackState? = null,
    onToggleSpeak: (() -> Unit)? = null,
    onStopSpeak: (() -> Unit)? = null,
    onInstallVoice: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val shisColors = LocalShisColors.current
    val isThisTtsActive = !isStreaming &&
        messageId.isNotEmpty() &&
        ttsState != null &&
        ttsState.activeItemId == messageId &&
        (ttsState.isActive || ttsState.status == TtsStatus.ERROR)
    val isThisSpeaking = isThisTtsActive && ttsState?.status == TtsStatus.PLAYING
    val isThisPaused = isThisTtsActive && ttsState?.status == TtsStatus.PAUSED
    val bubbleShape = RoundedCornerShape(
        topStart = 6.dp,
        topEnd = 20.dp,
        bottomEnd = 20.dp,
        bottomStart = 20.dp,
    )
    val timeLabel = remember(timestamp) { formatMessageTime(timestamp) }
    var justCopied by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(2000)
            justCopied = false
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag(if (isStreaming) "ai_streaming_bubble" else "ai_message_bubble"),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ShisLogoAvatar(
            size = 30.dp,
            pulsing = isStreaming || isThisSpeaking,
            modifier = Modifier.padding(top = 2.dp),
        )

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .widthIn(max = 560.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(start = 2.dp, bottom = 4.dp),
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                )
                if (timeLabel.isNotEmpty() && !isStreaming) {
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = shisColors.subtleText,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(bubbleShape)
                    .background(shisColors.aiBubbleBackground)
                    .border(
                        width = if (isThisSpeaking) 1.5.dp else 1.dp,
                        color = if (isThisSpeaking) MaterialTheme.colorScheme.secondary else shisColors.aiBubbleBorder,
                        shape = bubbleShape,
                    )
                    .padding(horizontal = 15.dp, vertical = 12.dp),
            ) {
                SelectionContainer {
                    MarkdownText(
                        content = text,
                        textColor = MaterialTheme.colorScheme.onSurface,
                        showStreamingCursor = isStreaming,
                        onCopyCode = onCopy,
                        highlightedSentence = if (isThisSpeaking || isThisPaused) ttsState?.currentChunkText else null,
                        highlightedWord = if (isThisSpeaking) ttsState?.activeWord else null,
                    )
                }
            }

            // Inline Play / Pause / Resume / Stop mini-player when this message is speaking or paused
            AnimatedVisibility(visible = isThisTtsActive && ttsState != null) {
                ttsState?.let { active ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = shisColors.cardGlassBackground,
                        border = BorderStroke(
                            1.dp,
                            if (active.status == TtsStatus.ERROR) {
                                MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                            } else {
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .testTag("tts_inline_player"),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                IconButton(
                                    onClick = { onToggleSpeak?.invoke() },
                                    modifier = Modifier
                                        .size(38.dp)
                                        .testTag("tts_inline_play_pause"),
                                ) {
                                    Icon(
                                        imageVector = if (active.status == TtsStatus.PLAYING) {
                                            Icons.Rounded.Pause
                                        } else {
                                            Icons.Rounded.PlayArrow
                                        },
                                        contentDescription = stringResource(
                                            if (active.status == TtsStatus.PLAYING) {
                                                R.string.cd_pause_speech
                                            } else {
                                                R.string.cd_resume_speech
                                            },
                                        ),
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    val statusText = when (active.status) {
                                        TtsStatus.PREPARING -> stringResource(R.string.tts_preparing)
                                        TtsStatus.PLAYING -> "${stringResource(R.string.tts_speaking)} · ${active.chunkIndex + 1}/${active.totalChunks.coerceAtLeast(1)}"
                                        TtsStatus.PAUSED -> "${stringResource(R.string.tts_paused)} · ${active.chunkIndex + 1}/${active.totalChunks.coerceAtLeast(1)}"
                                        TtsStatus.ERROR -> active.errorMessage ?: "TTS error"
                                        TtsStatus.IDLE -> ""
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (active.status == TtsStatus.ERROR) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (active.detectedLanguageCode.isNotBlank() && active.status != TtsStatus.ERROR) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f))
                                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                                            ) {
                                                Text(
                                                    text = languageBadgeLabel(active.detectedLanguageCode),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.secondary,
                                                )
                                            }
                                        }
                                    }
                                    if (active.totalChunks > 0 && active.status != TtsStatus.ERROR) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        LinearProgressIndicator(
                                            progress = { active.progress },
                                            color = MaterialTheme.colorScheme.secondary,
                                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(3.dp)
                                                .clip(RoundedCornerShape(2.dp)),
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onStopSpeak?.invoke() },
                                    modifier = Modifier
                                        .size(38.dp)
                                        .testTag("stop_ai_response_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Stop,
                                        contentDescription = stringResource(R.string.cd_stop_speech),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                            active.missingLanguageWarning?.let { warning ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = warning,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (onInstallVoice != null) {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f))
                                                .clickable(onClick = onInstallVoice)
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.Download,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(13.dp),
                                            )
                                            Text(
                                                text = stringResource(R.string.tts_install_voice),
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.secondary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!isStreaming) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (onToggleSpeak != null) {
                        val speakIcon = when {
                            isThisSpeaking -> Icons.Rounded.Pause
                            isThisPaused -> Icons.Rounded.PlayArrow
                            else -> Icons.AutoMirrored.Rounded.VolumeUp
                        }
                        val speakLabel = when {
                            isThisSpeaking -> stringResource(R.string.action_pause)
                            isThisPaused -> stringResource(R.string.action_resume)
                            else -> stringResource(R.string.action_listen)
                        }
                        Row(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isThisSpeaking || isThisPaused) {
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                                    } else {
                                        Color.Transparent
                                    },
                                )
                                .clickable(onClick = onToggleSpeak)
                                .testTag("speak_ai_response_button")
                                .padding(horizontal = 7.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = speakIcon,
                                contentDescription = stringResource(R.string.cd_speak_response),
                                tint = if (isThisSpeaking || isThisPaused) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = speakLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isThisSpeaking || isThisPaused) FontWeight.Bold else FontWeight.Normal,
                                ),
                                color = if (isThisSpeaking || isThisPaused) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onCopy(text)
                                justCopied = true
                            }
                            .testTag("copy_ai_response_button")
                            .padding(horizontal = 7.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (justCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.cd_copy_response),
                            tint = if (justCopied) shisColors.liveStatusDot else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = if (justCopied) copiedLabel else copyLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = fontFamilyForText(if (justCopied) copiedLabel else copyLabel),
                            ),
                            color = if (justCopied) shisColors.liveStatusDot else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (onShare != null) {
                        Row(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onShare(text) }
                                .testTag("share_ai_response_button")
                                .padding(horizontal = 7.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.cd_share_response),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = stringResource(R.string.action_share),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Box {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { menuExpanded = true }
                                .testTag("ai_message_menu_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.cd_message_actions),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp),
                            )
                        }

                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            shape = RoundedCornerShape(16.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            DropdownMenuItem(
                                text = { Text(copyLabel) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onCopy(text)
                                    justCopied = true
                                },
                                modifier = Modifier.testTag("menu_copy_ai_message"),
                            )
                            if (onRegenerate != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_regenerate)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    enabled = actionsEnabled,
                                    onClick = {
                                        menuExpanded = false
                                        onRegenerate()
                                    },
                                    modifier = Modifier.testTag("menu_regenerate_ai_message"),
                                )
                            }
                            if (onShare != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_share)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Share,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onShare(text)
                                    },
                                    modifier = Modifier.testTag("menu_share_ai_message"),
                                )
                            }
                            if (onDelete != null) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.padding(vertical = 2.dp),
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_delete)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    colors = MenuDefaults.itemColors(
                                        textColor = MaterialTheme.colorScheme.error,
                                        leadingIconColor = MaterialTheme.colorScheme.error,
                                    ),
                                    enabled = actionsEnabled,
                                    onClick = {
                                        menuExpanded = false
                                        onDelete()
                                    },
                                    modifier = Modifier.testTag("menu_delete_ai_message"),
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
fun ErrorRetryCard(
    message: String,
    retryLabel: String,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = true,
        enter = fadeIn() + slideInVertically { it / 3 },
    ) {
        val cardShape = RoundedCornerShape(18.dp)
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(MaterialTheme.colorScheme.errorContainer)
                .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f), cardShape)
                .padding(14.dp)
                .testTag("error_retry_card"),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .size(20.dp)
                            .padding(top = 1.dp),
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = fontFamilyForText(message),
                        ),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_dismiss_error),
                        tint = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 44.dp)
                    .testTag("retry_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.cd_retry),
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = retryLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = fontFamilyForText(retryLabel),
                    ),
                )
            }
        }
    }
}
