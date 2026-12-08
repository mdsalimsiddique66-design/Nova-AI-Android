package com.example.ui.screens.tools

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.audio.BargeInVadMonitor
import com.example.audio.NovaTtsController
import com.example.data.model.languageBadgeLabel
import com.example.data.preferences.UserPreferences
import com.example.service.NovaWakeWordService
import com.example.service.WakeWordEventBus
import com.example.ui.components.NovaLiveOrb
import com.example.ui.components.ShisAuroraBackground
import com.example.ui.theme.LocalShisColors
import com.example.ui.theme.fontFamilyForText
import com.example.ui.viewmodel.LiveAssistantViewModel
import com.example.ui.viewmodel.LivePhase
import com.example.ui.viewmodel.LiveTurn
import com.example.util.MediaAndExportUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun LiveAssistantScreen(
    ttsController: NovaTtsController,
    preferences: UserPreferences,
    initialCommand: String? = null,
    onConsumeInitialCommand: () -> Unit = {},
    onSpeedChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onSelectVoice: (String) -> Unit,
    onToggleBargeIn: (Boolean) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onSendToChat: (String) -> Unit,
    onBack: () -> Unit,
    liveViewModel: LiveAssistantViewModel = viewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val uiState by liveViewModel.uiState.collectAsStateWithLifecycle()
    val ttsState by ttsController.state.collectAsStateWithLifecycle()
    val availableVoices by ttsController.availableVoices.collectAsStateWithLifecycle()
    val wakeWordStatus by WakeWordEventBus.status.collectAsStateWithLifecycle()

    var showTranscript by remember { mutableStateOf(false) }
    var showKeyboardInput by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var typedDraft by remember { mutableStateOf("") }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }

    val isRecognizerAvailable = remember(context) {
        SpeechRecognizer.isRecognitionAvailable(context)
    }

    val recognizerHolder = remember { arrayOfNulls<SpeechRecognizer>(1) }
    val vadMonitor = remember(context) { BargeInVadMonitor(context, scope) }

    val stopRecognizer: () -> Unit = remember {
        {
            try {
                recognizerHolder[0]?.cancel()
            } catch (_: Exception) {}
        }
    }

    val startRecognizer: () -> Unit = remember(context, isRecognizerAvailable) {
        {
            if (!isRecognizerAvailable) {
                liveViewModel.onRecognizerError("Speech recognition service isn't installed on this device. Tap the keyboard icon below to type.")
            } else {
                val rec = recognizerHolder[0] ?: SpeechRecognizer.createSpeechRecognizer(context).also { created ->
                    created.setRecognitionListener(
                        object : RecognitionListener {
                            override fun onReadyForSpeech(params: Bundle?) {
                                liveViewModel.onListeningStarted()
                            }
                            override fun onBeginningOfSpeech() {}
                            override fun onRmsChanged(rmsdB: Float) {
                                // SpeechRecognizer typically reports -2 dB .. +10 dB
                                val norm = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                                liveViewModel.onAmplitudeChanged(norm)
                            }
                            override fun onBufferReceived(buffer: ByteArray?) {}
                            override fun onEndOfSpeech() {
                                liveViewModel.onAmplitudeChanged(0f)
                            }
                            override fun onError(error: Int) {
                                when (error) {
                                    SpeechRecognizer.ERROR_NO_MATCH,
                                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                                    SpeechRecognizer.ERROR_CLIENT, -> liveViewModel.onSpeechSilenceOrIdle()
                                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                                        hasMicPermission = false
                                        liveViewModel.onRecognizerError("Microphone permission is needed for voice input.")
                                    }
                                    SpeechRecognizer.ERROR_NETWORK,
                                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT, -> {
                                        liveViewModel.onRecognizerError("Voice recognizer needs an active network or offline speech pack.")
                                    }
                                    else -> liveViewModel.onSpeechSilenceOrIdle()
                                }
                            }
                            override fun onResults(results: Bundle?) {
                                val text = results
                                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                    ?.firstOrNull()
                                    ?.trim()
                                    .orEmpty()
                                if (text.isNotEmpty()) {
                                    liveViewModel.submitUserInput(text, ttsController)
                                } else {
                                    liveViewModel.onSpeechSilenceOrIdle()
                                }
                            }
                            override fun onPartialResults(partialResults: Bundle?) {
                                val partial = partialResults
                                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                    ?.firstOrNull()
                                    .orEmpty()
                                liveViewModel.onPartialSpeech(partial)
                            }
                            override fun onEvent(eventType: Int, params: Bundle?) {}
                        },
                    )
                    recognizerHolder[0] = created
                }

                try {
                    rec.cancel()
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
                    }
                    rec.startListening(intent)
                    liveViewModel.onListeningStarted()
                } catch (e: Exception) {
                    liveViewModel.onRecognizerError("Could not start microphone (${e.localizedMessage ?: "error"}). Tap the orb or use keyboard input.")
                }
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            liveViewModel.requestStartListening()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Microphone permission denied. You can still type using the keyboard button.")
            }
        }
    }

    val handleExit: () -> Unit = {
        vadMonitor.stop()
        stopRecognizer()
        liveViewModel.endSession(ttsController)
        onBack()
    }

    BackHandler(onBack = handleExit)

    // Pre-warm TTS voices & pause background wake-word service while Live owns the microphone
    DisposableEffect(Unit) {
        ttsController.ensureInitialized()
        NovaWakeWordService.pause(context)
        onDispose {
            vadMonitor.stop()
            try {
                recognizerHolder[0]?.cancel()
                recognizerHolder[0]?.destroy()
            } catch (_: Exception) {}
            recognizerHolder[0] = null
            liveViewModel.endSession(ttsController)
            if (preferences.wakeWordEnabled) {
                NovaWakeWordService.resume(context)
            }
        }
    }

    // Handle initial command passed from "Hey Nova <command>" or auto-listen on open
    LaunchedEffect(initialCommand) {
        val cmd = initialCommand?.trim().orEmpty()
        if (cmd.isNotEmpty()) {
            onConsumeInitialCommand()
            liveViewModel.submitUserInput(cmd, ttsController)
        } else if (hasMicPermission && isRecognizerAvailable && uiState.transcript.isEmpty() && uiState.phase == LivePhase.IDLE) {
            liveViewModel.requestStartListening()
        }
    }

    // Open SpeechRecognizer whenever ViewModel signals next listening window
    LaunchedEffect(uiState.listenRequestId) {
        if (uiState.listenRequestId > 0L && !uiState.isMuted) {
            vadMonitor.stop()
            if (hasMicPermission) {
                startRecognizer()
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    // Stop SpeechRecognizer when muted, thinking, or speaking
    LaunchedEffect(uiState.isMuted, uiState.phase) {
        if (uiState.isMuted || uiState.phase == LivePhase.THINKING || uiState.phase == LivePhase.SPEAKING) {
            stopRecognizer()
        }
    }

    // Lightweight on-device Barge-In VAD strictly while Nova is actively speaking aloud
    val shouldMonitorBargeIn = uiState.phase == LivePhase.SPEAKING &&
        preferences.bargeInEnabled &&
        !uiState.isMuted &&
        uiState.isSpeakerOn &&
        hasMicPermission

    LaunchedEffect(shouldMonitorBargeIn) {
        if (shouldMonitorBargeIn) {
            vadMonitor.start(
                onAmplitude = { amp ->
                    scope.launch(Dispatchers.Main.immediate) {
                        liveViewModel.onAmplitudeChanged(amp)
                    }
                },
                onBargeInDetected = {
                    scope.launch(Dispatchers.Main.immediate) {
                        liveViewModel.interruptNow(ttsController, resumeListening = true)
                    }
                },
            )
        } else {
            vadMonitor.stop()
        }
    }

    val statusText = when (uiState.phase) {
        LivePhase.IDLE -> stringResource(R.string.live_status_idle)
        LivePhase.LISTENING -> stringResource(R.string.live_status_listening)
        LivePhase.THINKING -> stringResource(R.string.live_status_thinking)
        LivePhase.SPEAKING -> if (preferences.bargeInEnabled && !uiState.isMuted) {
            stringResource(R.string.live_status_speaking)
        } else {
            "Speaking · Tap orb to interrupt"
        }
        LivePhase.MUTED -> stringResource(R.string.live_status_muted)
        LivePhase.INTERRUPTED -> stringResource(R.string.live_status_interrupted)
        LivePhase.RECONNECTING -> stringResource(R.string.live_status_reconnecting)
        LivePhase.ERROR -> uiState.errorMessage ?: "Connection interrupted"
    }

    val shisColors = LocalShisColors.current

    ShisAuroraBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = handleExit,
                        modifier = Modifier.testTag("live_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.live_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f),
                            ) {
                                Text(
                                    text = languageBadgeLabel(uiState.detectedLanguageCode),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                        Text(
                            text = if (uiState.isUsingFallback) {
                                stringResource(R.string.fallback_label)
                            } else {
                                stringResource(R.string.live_subtitle)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = { showTranscript = !showTranscript },
                        modifier = Modifier.testTag("live_transcript_toggle"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forum,
                            contentDescription = stringResource(R.string.cd_toggle_transcript),
                            tint = if (showTranscript) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = {
                            ttsController.ensureInitialized()
                            showSettingsSheet = true
                        },
                        modifier = Modifier.testTag("live_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = stringResource(R.string.cd_live_settings),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AnimatedVisibility(visible = showKeyboardInput) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 600.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = typedDraft,
                                onValueChange = { typedDraft = it },
                                placeholder = { Text("Type in any language…") },
                                singleLine = true,
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("live_keyboard_input"),
                            )
                            IconButton(
                                onClick = {
                                    val msg = typedDraft.trim()
                                    if (msg.isNotEmpty()) {
                                        typedDraft = ""
                                        liveViewModel.submitUserInput(msg, ttsController)
                                    }
                                },
                                enabled = typedDraft.isNotBlank(),
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .testTag("live_keyboard_send"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = stringResource(R.string.cd_send_message),
                                    tint = Color.White,
                                )
                            }
                        }
                    }

                    // Primary circular call-style control dock
                    Row(
                        modifier = Modifier.widthIn(max = 420.dp),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalIconButton(
                            onClick = { liveViewModel.toggleSpeaker(ttsController) },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = if (uiState.isSpeakerOn) shisColors.composerBackground else MaterialTheme.colorScheme.errorContainer,
                            ),
                            modifier = Modifier
                                .size(54.dp)
                                .testTag("live_speaker_toggle"),
                        ) {
                            Icon(
                                imageVector = if (uiState.isSpeakerOn) {
                                    Icons.AutoMirrored.Rounded.VolumeUp
                                } else {
                                    Icons.AutoMirrored.Rounded.VolumeOff
                                },
                                contentDescription = stringResource(R.string.cd_toggle_speaker),
                                tint = if (uiState.isSpeakerOn) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }

                        FilledTonalIconButton(
                            onClick = {
                                if (!hasMicPermission && uiState.isMuted) {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                } else {
                                    liveViewModel.toggleMute(ttsController)
                                }
                            },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = if (uiState.isMuted) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f),
                            ),
                            modifier = Modifier
                                .size(58.dp)
                                .testTag("live_mute_toggle"),
                        ) {
                            Icon(
                                imageVector = if (uiState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = stringResource(R.string.cd_toggle_mute),
                                tint = if (uiState.isMuted) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(26.dp),
                            )
                        }

                        FilledTonalIconButton(
                            onClick = { showKeyboardInput = !showKeyboardInput },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = if (showKeyboardInput) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else shisColors.composerBackground,
                            ),
                            modifier = Modifier
                                .size(54.dp)
                                .testTag("live_keyboard_toggle"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Keyboard,
                                contentDescription = stringResource(R.string.cd_toggle_keyboard),
                                tint = if (showKeyboardInput) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        IconButton(
                            onClick = handleExit,
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error)
                                .testTag("live_end_call_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = stringResource(R.string.live_end_call),
                                tint = Color.White,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Status pill
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = shisColors.cardGlassBackground,
                    border = BorderStroke(
                        1.dp,
                        when (uiState.phase) {
                            LivePhase.LISTENING, LivePhase.INTERRUPTED -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                            LivePhase.SPEAKING -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                            LivePhase.ERROR -> MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                            else -> MaterialTheme.colorScheme.outlineVariant
                        },
                    ),
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = if (uiState.phase == LivePhase.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }

                // Missing TTS language pack banner (if any)
                ttsState.missingLanguageWarning?.let { warning ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                        modifier = Modifier.widthIn(max = 520.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = warning,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { NovaTtsController.openInstallTtsData(context) }) {
                                Text(stringResource(R.string.tts_install_voice))
                            }
                        }
                    }
                }

                if (showTranscript) {
                    Spacer(modifier = Modifier.height(10.dp))
                    LiveTranscriptPanel(
                        turns = uiState.transcript,
                        onCopy = { text ->
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Nova Live", text))
                            scope.launch { snackbarHostState.showSnackbar("Copied") }
                        },
                        onShare = { text -> MediaAndExportUtils.shareText(context, text, "Nova Live") },
                        onReplay = { turn -> ttsController.toggleSpeakMessage("live_${turn.id}", turn.text) },
                        onSaveAllToChat = {
                            val export = liveViewModel.buildTranscriptExport()
                            if (export.isNotBlank()) {
                                val summaryPrompt = "Summarize and continue from this Nova Live voice conversation:\n\n$export"
                                vadMonitor.stop()
                                stopRecognizer()
                                liveViewModel.endSession(ttsController)
                                onSendToChat(summaryPrompt)
                            }
                        },
                        onClear = { liveViewModel.clearSession(ttsController) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .widthIn(max = 640.dp),
                    )
                } else {
                    Spacer(modifier = Modifier.weight(0.9f))

                    NovaLiveOrb(
                        phase = uiState.phase,
                        amplitude = uiState.micAmplitude,
                        contentDesc = statusText,
                        size = 224.dp,
                        onClick = {
                            when (uiState.phase) {
                                LivePhase.SPEAKING, LivePhase.THINKING, LivePhase.RECONNECTING -> {
                                    liveViewModel.interruptNow(ttsController, resumeListening = true)
                                }
                                LivePhase.LISTENING -> {
                                    stopRecognizer()
                                    liveViewModel.onSpeechSilenceOrIdle()
                                }
                                LivePhase.MUTED, LivePhase.IDLE, LivePhase.ERROR, LivePhase.INTERRUPTED -> {
                                    if (!hasMicPermission) {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    } else {
                                        liveViewModel.requestStartListening()
                                    }
                                }
                            }
                        },
                    )

                    Spacer(modifier = Modifier.height(22.dp))

                    // Live real-time captions with active spoken word highlight
                    val captionText = when {
                        uiState.partialUserText.isNotBlank() -> uiState.partialUserText
                        uiState.phase == LivePhase.SPEAKING && ttsState.currentChunkText.isNotBlank() -> ttsState.currentChunkText
                        uiState.liveCaptionText.isNotBlank() -> uiState.liveCaptionText
                        !hasMicPermission -> "Tap the orb to allow microphone access, or tap the keyboard button below to type."
                        else -> "Speak naturally in English, বাংলা, Hindi, Arabic, or any language."
                    }
                    val activeWord = if (uiState.phase == LivePhase.SPEAKING) ttsState.activeWord else ""
                    val wordBg = MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f)
                    val wordFg = MaterialTheme.colorScheme.secondary

                    val annotatedCaption = remember(captionText, activeWord, wordBg, wordFg) {
                        buildAnnotatedString {
                            append(captionText)
                            if (activeWord.length >= 2) {
                                val idx = captionText.indexOf(activeWord, ignoreCase = true)
                                if (idx >= 0) {
                                    addStyle(
                                        SpanStyle(
                                            background = wordBg,
                                            color = wordFg,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        idx,
                                        idx + activeWord.length,
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = annotatedCaption,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = fontFamilyForText(captionText),
                            lineHeight = 26.sp,
                        ),
                        color = if (uiState.partialUserText.isNotBlank()) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onBackground.copy(alpha = 0.92f)
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .widthIn(max = 520.dp)
                            .padding(horizontal = 12.dp)
                            .testTag("live_caption_text"),
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    if (uiState.phase == LivePhase.SPEAKING || uiState.phase == LivePhase.THINKING) {
                        OutlinedButton(
                            onClick = { liveViewModel.interruptNow(ttsController, resumeListening = true) },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)),
                            modifier = Modifier.testTag("live_interrupt_button"),
                        ) {
                            Text("Interrupt & Speak")
                        }
                    } else if (uiState.phase == LivePhase.ERROR && uiState.canRetry) {
                        Button(
                            onClick = { liveViewModel.retryLastTurn(ttsController) },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier.testTag("live_retry_button"),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_retry))
                        }
                    } else if (!hasMicPermission) {
                        Button(
                            onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            modifier = Modifier.testTag("live_grant_mic_button"),
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Allow Microphone")
                        }
                    }

                    Spacer(modifier = Modifier.weight(1.1f))
                }
            }
        }
    }

    if (showSettingsSheet) {
        LiveSettingsSheet(
            preferences = preferences,
            availableVoices = availableVoices,
            wakeWordStatus = wakeWordStatus,
            onDismiss = { showSettingsSheet = false },
            onSpeedChange = onSpeedChange,
            onPitchChange = onPitchChange,
            onSelectVoice = onSelectVoice,
            onToggleBargeIn = onToggleBargeIn,
            onToggleWakeWord = onToggleWakeWord,
            onInstallVoices = { NovaTtsController.openInstallTtsData(context) },
        )
    }
}

@Composable
private fun LiveTranscriptPanel(
    turns: List<LiveTurn>,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onReplay: (LiveTurn) -> Unit,
    onSaveAllToChat: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val shisColors = LocalShisColors.current

    LaunchedEffect(turns.size) {
        if (turns.isNotEmpty()) {
            listState.animateScrollToItem(turns.lastIndex)
        }
    }

    Column(modifier = modifier) {
        if (turns.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onSaveAllToChat,
                    modifier = Modifier.testTag("live_save_to_chat_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.live_save_to_chat))
                }
                TextButton(onClick = onClear) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.action_clear))
                }
            }
        }

        if (turns.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Your live conversation transcript will appear here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(turns, key = { it.id }) { turn ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (turn.isUser) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                        } else {
                            shisColors.cardGlassBackground
                        },
                        border = BorderStroke(
                            1.dp,
                            if (turn.isUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                            else shisColors.aiBubbleBorder.copy(alpha = 0.6f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = if (turn.isUser) "You" else "Nova Live",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (turn.isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                                )
                                if (turn.interrupted) {
                                    Text(
                                        text = "Interrupted",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier
                                            .border(
                                                0.5.dp,
                                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f),
                                                RoundedCornerShape(6.dp),
                                            )
                                            .padding(horizontal = 6.dp, vertical = 1.dp),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = turn.text,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = fontFamilyForText(turn.text),
                                ),
                            )
                            if (!turn.isUser) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    IconButton(onClick = { onReplay(turn) }, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Replay", modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(onClick = { onCopy(turn.text) }, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(onClick = { onShare(turn.text) }, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Share", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
