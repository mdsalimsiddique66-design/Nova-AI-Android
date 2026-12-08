package com.example.ui.screens.tools

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.ui.components.GradientActionButton
import com.example.ui.components.NovaPromptTextField
import com.example.ui.components.ShisAuroraBackground
import com.example.ui.components.StreamingOutputSection
import com.example.ui.components.ToolChipSelector
import com.example.ui.components.ToolTopBar
import com.example.ui.theme.LocalShisColors
import com.example.ui.viewmodel.AiToolsViewModel
import com.example.util.MediaAndExportUtils
import kotlinx.coroutines.launch

@Composable
fun WritingToolsScreen(
    toolsViewModel: AiToolsViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val palette = LocalShisColors.current

    val state by toolsViewModel.writingState.collectAsStateWithLifecycle()

    var mode by remember { mutableStateOf("Story") }
    var tone by remember { mutableStateOf("Natural") }
    var length by remember { mutableStateOf("Medium") }
    var targetLanguage by remember { mutableStateOf("English") }
    var draftInput by remember { mutableStateOf("") }

    val modes = remember { listOf("Story", "Essay", "Email", "Grammar", "Summarize", "Translate") }
    val tones = remember { listOf("Natural", "Professional", "Friendly", "Academic", "Creative", "Persuasive") }
    val lengths = remember { listOf("Short", "Medium", "Detailed") }

    val placeholder = when (mode) {
        "Story" -> "Give characters, setting, or plot idea in any language…"
        "Essay" -> "Enter essay topic, thesis, or key points to argue…"
        "Email" -> "Describe who you are emailing and the purpose…"
        "Grammar" -> "Paste text to fix grammar, spelling, and clarity…"
        "Summarize" -> "Paste an article, notes, or paragraph to summarize…"
        else -> "Paste text to translate into your target language…"
    }

    val isBusy = state is TextStreamState.Loading || state is TextStreamState.Streaming

    ShisAuroraBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.navigationBarsPadding()) },
            topBar = {
                ToolTopBar(
                    title = "AI Writing Tools",
                    subtitle = "Stories, essays, emails, grammar & translate",
                    icon = Icons.Rounded.EditNote,
                    accentStart = Color(0xFF8B5CF6),
                    accentEnd = Color(0xFFA855F7),
                    onBack = onBack,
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
                    Column(
                        modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ToolChipSelector(
                            options = modes,
                            selected = mode,
                            onSelect = { mode = it },
                            testTagPrefix = "write_mode",
                        )

                        if (mode in listOf("Story", "Essay", "Email")) {
                            Text(
                                text = "Tone",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            ToolChipSelector(
                                options = tones,
                                selected = tone,
                                onSelect = { tone = it },
                                testTagPrefix = "write_tone",
                            )
                        }

                        if (mode in listOf("Story", "Essay", "Email", "Summarize")) {
                            Text(
                                text = "Length",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            ToolChipSelector(
                                options = lengths,
                                selected = length,
                                onSelect = { length = it },
                                testTagPrefix = "write_length",
                            )
                        }

                        if (mode == "Translate") {
                            OutlinedTextField(
                                value = targetLanguage,
                                onValueChange = { targetLanguage = it },
                                label = { Text("Target language") },
                                placeholder = { Text("e.g. Bengali, English, Spanish, Arabic, Japanese…") },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = palette.cardGlassBackground,
                                    unfocusedContainerColor = palette.cardGlassBackground,
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("write_target_lang_input"),
                            )
                            ToolChipSelector(
                                options = listOf("English", "Bengali", "Hindi", "Arabic", "Spanish", "French", "Japanese", "Chinese"),
                                selected = targetLanguage,
                                onSelect = { targetLanguage = it },
                                testTagPrefix = "write_lang_preset",
                            )
                        }

                        NovaPromptTextField(
                            value = draftInput,
                            onValueChange = { draftInput = it },
                            label = "$mode input",
                            placeholder = placeholder,
                            minLines = 4,
                            maxLines = 10,
                            modifier = Modifier.testTag("write_prompt_input"),
                        )

                        GradientActionButton(
                            text = when (mode) {
                                "Grammar" -> "Check & Fix Grammar"
                                "Summarize" -> "Summarize Text"
                                "Translate" -> "Translate to ${targetLanguage.ifBlank { "Target" }}"
                                else -> "Write $mode"
                            },
                            icon = Icons.Rounded.EditNote,
                            enabled = draftInput.isNotBlank() && (mode != "Translate" || targetLanguage.isNotBlank()),
                            isLoading = isBusy,
                            onClick = {
                                toolsViewModel.runWritingTask(mode, tone, length, targetLanguage.trim(), draftInput)
                            },
                            onStop = { toolsViewModel.stopActiveTextTasks() },
                            modifier = Modifier.testTag("write_run_button"),
                        )
                    }
                }

                item {
                    Box(modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)) {
                        StreamingOutputSection(
                            state = state,
                            headerLabel = "$mode Result",
                            onCopy = {
                                copyTextToClipboard(context, it, "Nova Writing")
                                scope.launch { snackbar.showSnackbar("Copied to clipboard") }
                            },
                            onShare = { MediaAndExportUtils.shareText(context, it, "Nova AI $mode") },
                            onRetry = {
                                toolsViewModel.runWritingTask(mode, tone, length, targetLanguage.trim(), draftInput)
                            },
                        )
                    }
                }
            }
        }
    }
}
