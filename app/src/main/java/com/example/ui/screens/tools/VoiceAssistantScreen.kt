package com.example.ui.screens.tools

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.TextStreamState
import com.example.data.model.VoiceTurn
import com.example.ui.components.ShisAuroraBackground
import com.example.ui.components.ToolErrorCard
import com.example.ui.components.ToolTopBar
import com.example.ui.components.TypingIndicatorBubble
import com.example.ui.theme.LocalShisColors
import com.example.ui.theme.fontFamilyForText
import com.example.ui.viewmodel.AiToolsViewModel
import com.example.util.MediaAndExportUtils
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun VoiceAssistantScreen(
    toolsViewModel: AiToolsViewModel,
    autoSpeakEnabled: Boolean,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val palette = LocalShisColors.current
    val listState = rememberLazyListState()

    val turns by toolsViewModel.voiceTurns.collectAsStateWithLifecycle()
    val voiceState by toolsViewModel.voiceState.collectAsStateWithLifecycle()

    var isListening by remember { mutableStateOf(false) }
    var isSpeaking by remember { mutableStateOf(false) }
    var partialTranscript by remember { mutableStateOf("") }
    var fallbackText by remember { mutableStateOf("") }
    var ttsReady by remember { mutableStateOf(false) }
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    var speechRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }

    val recognitionAvailable = remember { SpeechRecognizer.isRecognitionAvailable(context) }

    fun speakOut(text: String, langCode: String) {
        val engine = ttsEngine ?: return
        if (!ttsReady) return
        val locale = if (langCode.isNotBlank()) Locale.forLanguageTag(langCode) else Locale.getDefault()
        val res = engine.setLanguage(locale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.language = Locale.getDefault()
        }
        val clean = text.replace(Regex("[*_`#>-]"), " ").replace(Regex("\\s+"), " ").trim()
        engine.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "nova_voice_${System.currentTimeMillis()}")
    }

    fun submitSpoken(input: String) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return
        partialTranscript = ""
        fallbackText = ""
        toolsViewModel.sendVoicePrompt(trimmed) { reply, lang ->
            if (autoSpeakEnabled) speakOut(reply, lang)
        }
    }

    DisposableEffect(context) {
        val engine = TextToSpeech(context) { status ->
            ttsReady = (status == TextToSpeech.SUCCESS)
        }
        engine.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { isSpeaking = true }
                override fun onDone(utteranceId: String?) { isSpeaking = false }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { isSpeaking = false }
            },
        )
        ttsEngine = engine

        val recognizer = if (recognitionAvailable) {
            SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(
                    object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) { isListening = true }
                        override fun onBeginningOfSpeech() {}
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}
                        override fun onEndOfSpeech() { isListening = false }
                        override fun onError(error: Int) {
                            isListening = false
                            partialTranscript = ""
                            if (error != SpeechRecognizer.ERROR_CLIENT && error != SpeechRecognizer.ERROR_NO_MATCH) {
                                scope.launch {
                                    snackbar.showSnackbar("Speech recognition unavailable (code $error). You can type below.")
                                }
                            }
                        }
                        override fun onResults(results: Bundle?) {
                            isListening = false
                            val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                            if (!spoken.isNullOrBlank()) submitSpoken(spoken)
                        }
                        override fun onPartialResults(partialResults: Bundle?) {
                            val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                            if (!partial.isNullOrBlank()) partialTranscript = partial
                        }
                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    },
                )
            }
        } else null
        speechRecognizer = recognizer

        onDispose {
            recognizer?.cancel()
            recognizer?.destroy()
            engine.stop()
            engine.shutdown()
            ttsEngine = null
            speechRecognizer = null
        }
    }

    fun startListeningInternal() {
        val recognizer = speechRecognizer
        if (!recognitionAvailable || recognizer == null) {
            scope.launch { snackbar.showSnackbar("On-device speech recognition is unavailable. Type below instead.") }
            return
        }
        ttsEngine?.stop()
        isSpeaking = false
        partialTranscript = ""
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
        }
        try {
            recognizer.startListening(intent)
            isListening = true
        } catch (e: Exception) {
            isListening = false
            scope.launch { snackbar.showSnackbar("Could not open microphone: ${e.localizedMessage ?: "error"}") }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startListeningInternal()
        } else {
            scope.launch {
                snackbar.showSnackbar("Microphone permission denied. You can still chat using the text box below.")
            }
        }
    }

    LaunchedEffect(turns.size, voiceState) {
        if (turns.isNotEmpty()) {
            listState.animateScrollToItem(turns.lastIndex)
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "mic_pulse")
    val orbScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening || isSpeaking) 1.18f else 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isListening) 550 else 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "orb_scale",
    )

    ShisAuroraBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.navigationBarsPadding()) },
            topBar = {
                ToolTopBar(
                    title = "AI Voice Assistant",
                    subtitle = "Hands-free multilingual speech & TTS",
                    icon = Icons.Rounded.Mic,
                    accentStart = Color(0xFF06B6D4),
                    accentEnd = Color(0xFF3B82F6),
                    onBack = {
                        ttsEngine?.stop()
                        speechRecognizer?.cancel()
                        onBack()
                    },
                    trailing = {
                        IconButton(
                            onClick = {
                                if (autoSpeakEnabled) ttsEngine?.stop()
                                onToggleAutoSpeak(!autoSpeakEnabled)
                            },
                            modifier = Modifier.size(48.dp).testTag("voice_autospeak_toggle"),
                        ) {
                            Icon(
                                imageVector = if (autoSpeakEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                                contentDescription = if (autoSpeakEnabled) "Disable auto-speak" else "Enable auto-speak",
                                tint = if (autoSpeakEnabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (turns.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    ttsEngine?.stop()
                                    toolsViewModel.clearVoiceConversation()
                                },
                                modifier = Modifier.size(48.dp).testTag("voice_clear_button"),
                            ) {
                                Icon(Icons.Rounded.DeleteSweep, "Clear voice chat", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                )
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .navigationBarsPadding()
                    .imePadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth().widthIn(max = 680.dp),
                    contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (turns.isEmpty() && voiceState is TextStreamState.Idle) {
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Tap the mic and speak in any language",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = "Nova AI detects your language automatically and reads answers aloud with matching TTS locale.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }

                    items(turns, key = { it.id }) { turn ->
                        VoiceTurnCard(
                            turn = turn,
                            onReplay = { speakOut(turn.text, turn.languageCode) },
                            onCopy = { copyTextToClipboard(context, turn.text, "Nova Voice") },
                            onShare = { MediaAndExportUtils.shareText(context, turn.text, "Nova AI Voice") },
                        )
                    }

                    when (val st = voiceState) {
                        is TextStreamState.Loading -> item {
                            TypingIndicatorBubble(
                                statusLabel = if (st.usingFallback) "Switching to fast Gemini model…" else st.status,
                            )
                        }
                        is TextStreamState.Streaming -> item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = palette.aiBubbleBackground,
                                border = BorderStroke(1.dp, palette.aiBubbleBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "${st.text} ▌",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = fontFamilyForText(st.text),
                                        lineHeight = 22.sp,
                                    ),
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                        }
                        is TextStreamState.Error -> item {
                            ToolErrorCard(message = st.message)
                        }
                        else -> Unit
                    }
                }

                if (partialTranscript.isNotBlank()) {
                    Text(
                        text = "“$partialTranscript”",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                    )
                }

                // Glowing Mic Orb
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    Box(
                        modifier = Modifier.size(96.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(82.dp)
                                .scale(orbScale)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(
                                            (if (isListening) Color(0xFF06B6D4) else Color(0xFF6366F1)).copy(alpha = 0.42f),
                                            Color.Transparent,
                                        ),
                                    ),
                                ),
                        )
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isListening) {
                                        Brush.linearGradient(listOf(Color(0xFFEC4899), Color(0xFFEF4444)))
                                    } else {
                                        Brush.linearGradient(listOf(Color(0xFF06B6D4), Color(0xFF2563EB), Color(0xFF8B5CF6)))
                                    },
                                )
                                .clickable {
                                    when {
                                        isListening -> {
                                            speechRecognizer?.stopListening()
                                            isListening = false
                                        }
                                        isSpeaking -> {
                                            ttsEngine?.stop()
                                            isSpeaking = false
                                        }
                                        else -> {
                                            val granted = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO,
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (granted) startListeningInternal()
                                            else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                }
                                .testTag("voice_mic_orb_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isListening || isSpeaking) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = if (isListening) "Stop listening" else "Tap to speak",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                    }
                    Text(
                        text = when {
                            isListening -> "Listening… tap to finish"
                            isSpeaking -> "Speaking… tap to mute"
                            else -> "Tap to speak"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Fallback text prompt
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = fallbackText,
                        onValueChange = { fallbackText = it },
                        placeholder = { Text("Or type a message to hear spoken reply…", color = palette.subtleText) },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = palette.cardGlassBackground,
                            unfocusedContainerColor = palette.cardGlassBackground,
                        ),
                        modifier = Modifier.weight(1f).testTag("voice_fallback_input"),
                    )
                    IconButton(
                        onClick = { submitSpoken(fallbackText) },
                        enabled = fallbackText.isNotBlank() && voiceState !is TextStreamState.Loading,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(palette.accentBrush)
                            .testTag("voice_fallback_send_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, "Send voice prompt", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceTurnCard(
    turn: VoiceTurn,
    onReplay: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
) {
    val palette = LocalShisColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (turn.isUser) Alignment.End else Alignment.Start,
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (turn.isUser) Color(0xFF2563EB).copy(alpha = 0.25f) else palette.aiBubbleBackground,
            border = BorderStroke(
                1.dp,
                if (turn.isUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else palette.aiBubbleBorder,
            ),
            modifier = Modifier.widthIn(max = 520.dp),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = if (turn.isUser) "You · ${turn.languageCode.uppercase()}" else "Nova AI · ${turn.languageCode.uppercase()}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (turn.isUser) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = turn.text,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = fontFamilyForText(turn.text),
                        lineHeight = 22.sp,
                    ),
                )
                if (!turn.isUser) {
                    Row(
                        modifier = Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        IconButton(onClick = onReplay, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, "Play reply", modifier = Modifier.size(17.dp))
                        }
                        IconButton(onClick = onCopy, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.ContentCopy, "Copy reply", modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = onShare, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Share, "Share reply", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}
