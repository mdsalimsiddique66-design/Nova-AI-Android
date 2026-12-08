package com.example.ui.screens.tools

import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.TextStreamState
import com.example.data.model.detectLanguageCode
import com.example.ui.components.GradientActionButton
import com.example.ui.components.HonestServiceBanner
import com.example.ui.components.NovaPromptTextField
import com.example.ui.components.ShisAuroraBackground
import com.example.ui.components.StreamingOutputSection
import com.example.ui.components.ToolChipSelector
import com.example.ui.components.ToolTopBar
import com.example.ui.theme.LocalShisColors
import com.example.ui.viewmodel.AiToolsViewModel
import com.example.util.MediaAndExportUtils
import com.example.util.PickedDocumentInfo
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@Composable
fun AudioStudioScreen(
    toolsViewModel: AiToolsViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val palette = LocalShisColors.current

    var activeSection by remember { mutableStateOf("Text-to-Speech") }

    // TTS state
    var ttsText by remember { mutableStateOf("") }
    var speechRate by remember { mutableFloatStateOf(1.0f) }
    var pitch by remember { mutableFloatStateOf(1.0f) }
    var ttsReady by remember { mutableStateOf(false) }
    var isSpeaking by remember { mutableStateOf(false) }
    var isExportingWav by remember { mutableStateOf(false) }
    var pendingExportFile by remember { mutableStateOf<File?>(null) }
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }

    // Transcribe state
    val transcriptionState by toolsViewModel.transcriptionState.collectAsStateWithLifecycle()
    var pickedAudio by remember { mutableStateOf<PickedDocumentInfo?>(null) }
    var transcribeMode by remember { mutableStateOf("Verbatim") }

    // Music / Lyrics state
    val lyricsState by toolsViewModel.lyricsState.collectAsStateWithLifecycle()
    var songTheme by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("Pop") }
    var mood by remember { mutableStateOf("Uplifting") }

    DisposableEffect(context) {
        val engine = TextToSpeech(context) { status ->
            ttsReady = (status == TextToSpeech.SUCCESS)
        }
        engine.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    if (utteranceId?.startsWith("play_") == true) isSpeaking = true
                }
                override fun onDone(utteranceId: String?) {
                    if (utteranceId?.startsWith("play_") == true) {
                        isSpeaking = false
                    } else if (utteranceId?.startsWith("wav_") == true) {
                        isExportingWav = false
                        val exported = pendingExportFile
                        pendingExportFile = null
                        if (exported != null && exported.exists()) {
                            scope.launch {
                                MediaAndExportUtils.shareCacheFile(context, exported, "audio/wav", "Share synthesized speech")
                            }
                        }
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    isSpeaking = false
                    if (utteranceId?.startsWith("wav_") == true) {
                        isExportingWav = false
                        pendingExportFile = null
                        scope.launch { snackbar.showSnackbar("WAV export failed on this device engine.") }
                    }
                }
            },
        )
        ttsEngine = engine
        onDispose {
            engine.stop()
            engine.shutdown()
            ttsEngine = null
        }
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                MediaAndExportUtils.readBoundedFile(context, uri, fallbackMimeType = "audio/mpeg")
                    .onSuccess { pickedAudio = it }
                    .onFailure { snackbar.showSnackbar(it.localizedMessage ?: "Could not load audio file.") }
            }
        }
    }

    fun prepareTtsLocale(text: String, engine: TextToSpeech) {
        val detected = detectLanguageCode(text)
        val res = engine.setLanguage(Locale.forLanguageTag(detected))
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.language = Locale.getDefault()
        }
        engine.setSpeechRate(speechRate)
        engine.setPitch(pitch)
    }

    ShisAuroraBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.navigationBarsPadding()) },
            topBar = {
                ToolTopBar(
                    title = "AI Music & Audio",
                    subtitle = "Speech synthesis, transcription & lyrics",
                    icon = Icons.Rounded.GraphicEq,
                    accentStart = Color(0xFFD946EF),
                    accentEnd = Color(0xFF6366F1),
                    onBack = {
                        ttsEngine?.stop()
                        onBack()
                    },
                )
            },
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .navigationBarsPadding()
                    .imePadding(),
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)) {
                        ToolChipSelector(
                            options = listOf("Text-to-Speech", "Transcribe", "Music Studio"),
                            selected = activeSection,
                            onSelect = { activeSection = it },
                            testTagPrefix = "audio_tab",
                        )
                    }
                }

                when (activeSection) {
                    "Text-to-Speech" -> item {
                        Column(
                            modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            NovaPromptTextField(
                                value = ttsText,
                                onValueChange = { ttsText = it },
                                label = "Text to speak (auto language)",
                                placeholder = "Enter narration, study notes, or script in any supported language…",
                                minLines = 4,
                                modifier = Modifier.testTag("tts_text_input"),
                            )
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = palette.cardGlassBackground,
                                border = BorderStroke(1.dp, palette.aiBubbleBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Speed: ${String.format("%.2fx", speechRate)}", style = MaterialTheme.typography.labelLarge)
                                    Slider(value = speechRate, onValueChange = { speechRate = it }, valueRange = 0.5f..1.8f)
                                    Text("Pitch: ${String.format("%.2f", pitch)}", style = MaterialTheme.typography.labelLarge)
                                    Slider(value = pitch, onValueChange = { pitch = it }, valueRange = 0.6f..1.5f)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = {
                                        val eng = ttsEngine ?: return@Button
                                        if (isSpeaking) {
                                            eng.stop()
                                            isSpeaking = false
                                        } else if (ttsReady && ttsText.isNotBlank()) {
                                            prepareTtsLocale(ttsText, eng)
                                            eng.speak(ttsText.trim(), TextToSpeech.QUEUE_FLUSH, null, "play_${System.currentTimeMillis()}")
                                        }
                                    },
                                    enabled = ttsReady && (ttsText.isNotBlank() || isSpeaking),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("tts_play_button"),
                                ) {
                                    Icon(if (isSpeaking) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null, Modifier.size(19.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isSpeaking) "Stop" else "Play Speech")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val eng = ttsEngine ?: return@OutlinedButton
                                        if (!ttsReady || ttsText.isBlank()) return@OutlinedButton
                                        prepareTtsLocale(ttsText, eng)
                                        val dir = File(context.cacheDir, "shared").apply { if (!exists()) mkdirs() }
                                        val outFile = File(dir, "nova_speech_${System.currentTimeMillis()}.wav")
                                        pendingExportFile = outFile
                                        isExportingWav = true
                                        val code = eng.synthesizeToFile(ttsText.trim(), Bundle(), outFile, "wav_${System.currentTimeMillis()}")
                                        if (code != TextToSpeech.SUCCESS) {
                                            isExportingWav = false
                                            pendingExportFile = null
                                            scope.launch { snackbar.showSnackbar("Could not start WAV synthesis.") }
                                        }
                                    },
                                    enabled = ttsReady && ttsText.isNotBlank() && !isExportingWav,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("tts_export_wav_button"),
                                ) {
                                    Icon(Icons.Rounded.Share, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isExportingWav) "Exporting…" else "Export WAV")
                                }
                            }
                            HonestServiceBanner(
                                title = "On-device Android TTS Engine",
                                body = "Uses your device's installed Text-to-Speech voice matching the detected script and exports real WAV files via FileProvider.",
                            )
                        }
                    }

                    "Transcribe" -> item {
                        Column(
                            modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedButton(
                                onClick = { audioPicker.launch(arrayOf("audio/*")) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp).testTag("audio_pick_file_button"),
                            ) {
                                Icon(Icons.Rounded.AudioFile, null, Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (pickedAudio == null) "Select Audio File (MP3, WAV, M4A · max 18 MB)" else "Change Audio File")
                            }
                            pickedAudio?.let { info ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = palette.cardGlassBackground,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = MaterialTheme.colorScheme.secondary)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(info.displayName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                            Text(
                                                "${MediaAndExportUtils.formatFileSize(info.sizeBytes)} · ${info.mimeType}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                            ToolChipSelector(
                                options = listOf("Verbatim", "Summary", "Action Items"),
                                selected = transcribeMode,
                                onSelect = { transcribeMode = it },
                                testTagPrefix = "audio_transcribe_mode",
                            )
                            GradientActionButton(
                                text = "Transcribe with Gemini",
                                icon = Icons.Rounded.GraphicEq,
                                enabled = pickedAudio != null,
                                isLoading = transcriptionState is TextStreamState.Loading || transcriptionState is TextStreamState.Streaming,
                                onClick = {
                                    pickedAudio?.let { toolsViewModel.transcribeAudio(it.bytes, it.mimeType, transcribeMode) }
                                },
                                onStop = { toolsViewModel.stopActiveTextTasks() },
                                modifier = Modifier.testTag("audio_transcribe_button"),
                            )
                            StreamingOutputSection(
                                state = transcriptionState,
                                headerLabel = "Audio Transcription",
                                onCopy = { copyTextToClipboard(context, it, "Nova Transcription") },
                                onShare = { MediaAndExportUtils.shareText(context, it, "Nova Audio Transcription") },
                                onRetry = {
                                    pickedAudio?.let { toolsViewModel.transcribeAudio(it.bytes, it.mimeType, transcribeMode) }
                                },
                            )
                        }
                    }

                    else -> item {
                        Column(
                            modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            HonestServiceBanner(
                                title = "Sound & music audio synthesis note",
                                body = "Direct AI music or sound-effect audio synthesis (such as Lyria) is not exposed in the client-side Android Firebase AI Logic SDK and requires a server backend. Below you can compose real Gemini lyrics, chord progressions, BPM, and production cues.",
                            )
                            NovaPromptTextField(
                                value = songTheme,
                                onValueChange = { songTheme = it },
                                label = "Song theme or story",
                                placeholder = "What should the song be about? Any language supported…",
                                modifier = Modifier.testTag("music_theme_input"),
                            )
                            ToolChipSelector(
                                options = listOf("Pop", "Lo-Fi", "Acoustic", "Hip-Hop", "Rock", "Ambient", "Classical"),
                                selected = genre,
                                onSelect = { genre = it },
                                testTagPrefix = "music_genre",
                            )
                            ToolChipSelector(
                                options = listOf("Uplifting", "Melancholic", "Energetic", "Calm", "Romantic", "Epic"),
                                selected = mood,
                                onSelect = { mood = it },
                                testTagPrefix = "music_mood",
                            )
                            GradientActionButton(
                                text = "Compose Lyrics & Chords",
                                icon = Icons.Rounded.MusicNote,
                                enabled = songTheme.isNotBlank(),
                                isLoading = lyricsState is TextStreamState.Loading || lyricsState is TextStreamState.Streaming,
                                onClick = { toolsViewModel.composeLyrics(songTheme, genre, mood) },
                                onStop = { toolsViewModel.stopActiveTextTasks() },
                                modifier = Modifier.testTag("music_compose_button"),
                            )
                            StreamingOutputSection(
                                state = lyricsState,
                                headerLabel = "Song Sheet & Chords",
                                onCopy = { copyTextToClipboard(context, it, "Nova Song") },
                                onShare = { MediaAndExportUtils.shareText(context, it, "Nova AI Song Sheet") },
                                onRetry = { toolsViewModel.composeLyrics(songTheme, genre, mood) },
                            )
                        }
                    }
                }
            }
        }
    }
}
