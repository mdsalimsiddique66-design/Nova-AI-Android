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
import androidx.compose.material.icons.rounded.Code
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.TextStreamState
import com.example.ui.components.GradientActionButton
import com.example.ui.components.ShisAuroraBackground
import com.example.ui.components.StreamingOutputSection
import com.example.ui.components.ToolChipSelector
import com.example.ui.components.ToolTopBar
import com.example.ui.theme.LocalShisColors
import com.example.ui.viewmodel.AiToolsViewModel
import com.example.util.MediaAndExportUtils
import kotlinx.coroutines.launch

@Composable
fun CodingAssistantScreen(
    toolsViewModel: AiToolsViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val palette = LocalShisColors.current

    val state by toolsViewModel.codingState.collectAsStateWithLifecycle()

    var language by remember { mutableStateOf("Kotlin") }
    var mode by remember { mutableStateOf("Generate") }
    var codeInput by remember { mutableStateOf("") }

    val languages = remember { listOf("Kotlin", "Python", "HTML", "CSS", "JavaScript", "TypeScript", "SQL", "Java", "C++") }
    val modes = remember { listOf("Generate", "Explain", "Debug", "Format") }

    val promptHint = when (mode) {
        "Explain" -> "Paste $language code you want broken down step by step…"
        "Debug" -> "Paste buggy $language code and/or the stack trace error…"
        "Format" -> "Paste messy $language code to refactor & format cleanly…"
        else -> "Describe what $language function, UI, or script to build…"
    }

    val isBusy = state is TextStreamState.Loading || state is TextStreamState.Streaming

    ShisAuroraBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.navigationBarsPadding()) },
            topBar = {
                ToolTopBar(
                    title = "AI Coding Assistant",
                    subtitle = "Generate, explain, debug & format code",
                    icon = Icons.Rounded.Code,
                    accentStart = Color(0xFF10B981),
                    accentEnd = Color(0xFF2563EB),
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
                        Text(
                            text = "Language",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        ToolChipSelector(
                            options = languages,
                            selected = language,
                            onSelect = { language = it },
                            testTagPrefix = "code_lang",
                        )

                        Text(
                            text = "Action",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        ToolChipSelector(
                            options = modes,
                            selected = mode,
                            onSelect = { mode = it },
                            testTagPrefix = "code_mode",
                        )

                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { codeInput = it },
                            label = { Text("$mode · $language") },
                            placeholder = { Text(promptHint, color = palette.subtleText) },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = if (mode == "Generate") MaterialTheme.typography.bodyMedium.fontFamily else FontFamily.Monospace,
                                lineHeight = 21.sp,
                            ),
                            minLines = 5,
                            maxLines = 12,
                            shape = RoundedCornerShape(18.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = palette.cardGlassBackground,
                                unfocusedContainerColor = palette.cardGlassBackground,
                                focusedBorderColor = MaterialTheme.colorScheme.secondary,
                                unfocusedBorderColor = palette.aiBubbleBorder.copy(alpha = 0.65f),
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("coding_prompt_input"),
                        )

                        GradientActionButton(
                            text = "$mode $language Code",
                            icon = Icons.Rounded.Code,
                            enabled = codeInput.isNotBlank(),
                            isLoading = isBusy,
                            onClick = { toolsViewModel.runCodingTask(language, mode, codeInput) },
                            onStop = { toolsViewModel.stopActiveTextTasks() },
                            modifier = Modifier.testTag("coding_run_button"),
                        )
                    }
                }

                item {
                    Box(modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)) {
                        StreamingOutputSection(
                            state = state,
                            headerLabel = "$language · $mode Output",
                            onCopy = {
                                copyTextToClipboard(context, it, "Nova Code")
                                scope.launch { snackbar.showSnackbar("Copied to clipboard") }
                            },
                            onShare = { MediaAndExportUtils.shareText(context, it, "Nova AI $language Code") },
                            onRetry = { toolsViewModel.runCodingTask(language, mode, codeInput) },
                        )
                    }
                }
            }
        }
    }
}
