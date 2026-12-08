package com.example.ui.screens.tools

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.util.PickedDocumentInfo
import kotlinx.coroutines.launch

@Composable
fun PdfAssistantScreen(
    toolsViewModel: AiToolsViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val palette = LocalShisColors.current

    val state by toolsViewModel.pdfState.collectAsStateWithLifecycle()
    var pickedPdf by remember { mutableStateOf<PickedDocumentInfo?>(null) }
    var question by remember { mutableStateOf("") }
    var selectedChip by remember { mutableStateOf("") }

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                MediaAndExportUtils.readBoundedFile(
                    context = context,
                    uri = uri,
                    fallbackMimeType = "application/pdf",
                    countPdfPages = true,
                ).onSuccess { doc ->
                    pickedPdf = doc
                }.onFailure { err ->
                    snackbar.showSnackbar(err.localizedMessage ?: "Unable to read PDF file.")
                }
            }
        }
    }

    val quickActions = remember {
        listOf(
            "Summarize" to "Provide a clear, executive summary of this PDF with main sections.",
            "Key Points" to "Extract the 8–12 most important facts, figures, and conclusions as bullet points.",
            "Study Notes" to "Turn this PDF into concise study notes with bold key terms and definitions.",
            "Action Items" to "List any deadlines, recommendations, requirements, or action items found in this PDF.",
        )
    }

    val isBusy = state is TextStreamState.Loading || state is TextStreamState.Streaming

    ShisAuroraBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.navigationBarsPadding()) },
            topBar = {
                ToolTopBar(
                    title = "AI PDF Assistant",
                    subtitle = "Summarize, extract key points & Q&A",
                    icon = Icons.Rounded.PictureAsPdf,
                    accentStart = Color(0xFFF43F5E),
                    accentEnd = Color(0xFF7C3AED),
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
                        val doc = pickedPdf
                        if (doc == null) {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = palette.cardGlassBackground,
                                border = BorderStroke(1.2.dp, Color(0xFFF43F5E).copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(156.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .clickable { pdfPicker.launch(arrayOf("application/pdf")) }
                                    .testTag("pdf_upload_card"),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(20.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(CircleShape)
                                            .background(Brush.linearGradient(listOf(Color(0xFFF43F5E), Color(0xFF7C3AED)))),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.UploadFile, null, tint = Color.White, modifier = Modifier.size(25.dp))
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = "Tap to upload a PDF document",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    )
                                    Text(
                                        text = "Up to 18 MB · Zero storage permissions required",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = palette.cardGlassBackground,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { pdfPicker.launch(arrayOf("application/pdf")) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Brush.linearGradient(listOf(Color(0xFFF43F5E), Color(0xFF7C3AED)))),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.PictureAsPdf, null, tint = Color.White, modifier = Modifier.size(22.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = doc.displayName,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val pagesText = doc.pageCount?.let { "$it pages · " } ?: ""
                                        Text(
                                            text = "$pagesText${MediaAndExportUtils.formatFileSize(doc.sizeBytes)} · Tap to change",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(
                                        onClick = { pickedPdf = null },
                                        modifier = Modifier.size(40.dp).testTag("pdf_clear_button"),
                                    ) {
                                        Icon(Icons.Rounded.Close, "Remove PDF")
                                    }
                                }
                            }
                        }

                        ToolChipSelector(
                            options = quickActions.map { it.first },
                            selected = selectedChip,
                            onSelect = { label ->
                                selectedChip = label
                                val prompt = quickActions.firstOrNull { it.first == label }?.second.orEmpty()
                                question = prompt
                                pickedPdf?.let { toolsViewModel.analyzePdf(it.bytes, it.displayName, prompt) }
                            },
                            testTagPrefix = "pdf_quick",
                        )

                        NovaPromptTextField(
                            value = question,
                            onValueChange = { question = it },
                            label = "Ask about this PDF",
                            placeholder = "Ask any question about the document in any language…",
                            minLines = 2,
                            modifier = Modifier.testTag("pdf_question_input"),
                        )

                        GradientActionButton(
                            text = "Analyze PDF",
                            icon = Icons.Rounded.PictureAsPdf,
                            enabled = pickedPdf != null,
                            isLoading = isBusy,
                            onClick = {
                                pickedPdf?.let { toolsViewModel.analyzePdf(it.bytes, it.displayName, question) }
                            },
                            onStop = { toolsViewModel.stopActiveTextTasks() },
                            modifier = Modifier.testTag("pdf_analyze_button"),
                        )
                    }
                }

                item {
                    Box(modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)) {
                        StreamingOutputSection(
                            state = state,
                            headerLabel = "Document Answer",
                            onCopy = {
                                copyTextToClipboard(context, it, "Nova PDF")
                                scope.launch { snackbar.showSnackbar("Copied to clipboard") }
                            },
                            onShare = { MediaAndExportUtils.shareText(context, it, "Nova AI PDF Summary") },
                            onRetry = {
                                pickedPdf?.let { toolsViewModel.analyzePdf(it.bytes, it.displayName, question) }
                            },
                        )
                    }
                }
            }
        }
    }
}
