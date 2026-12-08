package com.example.ui.screens.tools

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.PresentationDeck
import com.example.ui.components.GradientActionButton
import com.example.ui.components.NovaPromptTextField
import com.example.ui.components.ShisAuroraBackground
import com.example.ui.components.ToolChipSelector
import com.example.ui.components.ToolErrorCard
import com.example.ui.components.ToolTopBar
import com.example.ui.components.TypingIndicatorBubble
import com.example.ui.theme.LocalShisColors
import com.example.ui.viewmodel.AiToolsViewModel
import com.example.ui.viewmodel.StructuredState
import com.example.util.MediaAndExportUtils
import kotlinx.coroutines.launch

@Composable
fun PresentationScreen(
    toolsViewModel: AiToolsViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val state by toolsViewModel.presentationState.collectAsStateWithLifecycle()

    var topic by remember { mutableStateOf("") }
    var slideCount by remember { mutableStateOf("6") }
    var audience by remember { mutableStateOf("General") }
    var style by remember { mutableStateOf("Modern Tech") }
    var exportingPdf by remember { mutableStateOf(false) }

    ShisAuroraBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.navigationBarsPadding()) },
            topBar = {
                ToolTopBar(
                    title = "Presentation Maker",
                    subtitle = "Outlines, visual slides & PDF export",
                    icon = Icons.Rounded.Slideshow,
                    accentStart = Color(0xFFF59E0B),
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
                        NovaPromptTextField(
                            value = topic,
                            onValueChange = { topic = it },
                            label = "Presentation topic",
                            placeholder = "e.g. Renewable Energy in 2030, Startup Pitch, AI in Education…",
                            minLines = 2,
                            modifier = Modifier.testTag("slides_topic_input"),
                        )

                        Text("Slides", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ToolChipSelector(
                            options = listOf("4", "6", "8", "10"),
                            selected = slideCount,
                            onSelect = { slideCount = it },
                            testTagPrefix = "slides_count",
                        )

                        Text("Audience", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ToolChipSelector(
                            options = listOf("General", "Students", "Executives", "Investors", "Developers"),
                            selected = audience,
                            onSelect = { audience = it },
                            testTagPrefix = "slides_audience",
                        )

                        Text("Style", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ToolChipSelector(
                            options = listOf("Modern Tech", "Minimal", "Storytelling", "Academic", "Bold Pitch"),
                            selected = style,
                            onSelect = { style = it },
                            testTagPrefix = "slides_style",
                        )

                        GradientActionButton(
                            text = "Generate Slide Deck",
                            icon = Icons.Rounded.Slideshow,
                            enabled = topic.isNotBlank(),
                            isLoading = state is StructuredState.Loading,
                            onClick = {
                                toolsViewModel.generatePresentation(topic, slideCount.toIntOrNull() ?: 6, audience, style)
                            },
                            onStop = { toolsViewModel.stopActiveTextTasks() },
                            modifier = Modifier.testTag("slides_generate_button"),
                        )
                    }
                }

                item {
                    Box(modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)) {
                        when (val current = state) {
                            is StructuredState.Idle -> Unit
                            is StructuredState.Loading -> TypingIndicatorBubble(
                                statusLabel = if (current.usingFallback) "Switching to fast model…" else "Designing slide deck & speaker notes…",
                            )
                            is StructuredState.Error -> ToolErrorCard(
                                message = current.message,
                                onRetry = {
                                    toolsViewModel.generatePresentation(topic, slideCount.toIntOrNull() ?: 6, audience, style)
                                },
                            )
                            is StructuredState.Success -> SlideDeckViewer(
                                deck = current.data,
                                exportingPdf = exportingPdf,
                                onExportPdf = {
                                    if (exportingPdf) return@SlideDeckViewer
                                    scope.launch {
                                        exportingPdf = true
                                        MediaAndExportUtils.exportPresentationToPdf(context, current.data)
                                            .onSuccess { pdfFile ->
                                                snackbar.showSnackbar("PDF saved to Downloads/Nova AI")
                                                MediaAndExportUtils.shareCacheFile(
                                                    context,
                                                    pdfFile,
                                                    "application/pdf",
                                                    "Share presentation PDF",
                                                )
                                            }
                                            .onFailure { err ->
                                                snackbar.showSnackbar(err.localizedMessage ?: "PDF export failed.")
                                            }
                                        exportingPdf = false
                                    }
                                },
                                onShareMarkdown = {
                                    val md = MediaAndExportUtils.formatPresentationAsMarkdown(current.data)
                                    MediaAndExportUtils.shareText(context, md, current.data.title)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SlideDeckViewer(
    deck: PresentationDeck,
    exportingPdf: Boolean,
    onExportPdf: () -> Unit,
    onShareMarkdown: () -> Unit,
) {
    val palette = LocalShisColors.current
    var currentSlideIdx by remember(deck) { mutableIntStateOf(0) }
    var showOutline by remember { mutableStateOf(false) }
    var showNotes by remember { mutableStateOf(true) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Deck header + toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(deck.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                if (deck.subtitle.isNotBlank()) {
                    Text(deck.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                }
            }
            OutlinedButton(
                onClick = { showOutline = !showOutline },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("slides_outline_toggle"),
            ) {
                Icon(if (showOutline) Icons.Rounded.Slideshow else Icons.AutoMirrored.Rounded.ViewList, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (showOutline) "Slides" else "Outline")
            }
        }

        if (showOutline) {
            deck.slides.forEachIndexed { idx, slide ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.cardGlassBackground,
                    border = BorderStroke(1.dp, palette.aiBubbleBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            currentSlideIdx = idx
                            showOutline = false
                        },
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Slide ${slide.slideNumber} · ${slide.title}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        slide.bullets.forEach { b ->
                            Text("•  $b", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        } else if (deck.slides.isNotEmpty()) {
            val slide = deck.slides[currentSlideIdx.coerceIn(0, deck.slides.lastIndex)]

            // 16:9 dark theme preview slide
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF04091D), Color(0xFF0B1438), Color(0xFF17103B)),
                        ),
                    )
                    .border(1.2.dp, Color(0xFF38BDF8).copy(alpha = 0.45f), RoundedCornerShape(18.dp)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .background(Brush.horizontalGradient(listOf(Color(0xFF2563EB), Color(0xFFA855F7)))),
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "SLIDE ${slide.slideNumber} / ${deck.slides.size}",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                        color = Color(0xFF38BDF8),
                    )
                    Text(
                        text = slide.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFFF3F6FF),
                    )
                    slide.bullets.forEach { bullet ->
                        Text(
                            text = "•  $bullet",
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
                            color = Color(0xFFDCE4FF),
                        )
                    }
                    if (slide.visualSuggestion.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Visual: ${slide.visualSuggestion}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8),
                        )
                    }
                }
            }

            // Numbered pills
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                deck.slides.forEachIndexed { idx, s ->
                    val active = idx == currentSlideIdx
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) MaterialTheme.colorScheme.primary else palette.cardGlassBackground,
                        border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.secondary else palette.aiBubbleBorder),
                        modifier = Modifier
                            .defaultMinSize(minWidth = 38.dp, minHeight = 36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { currentSlideIdx = idx },
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                            Text(
                                text = "${s.slideNumber}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Prev / Next
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { if (currentSlideIdx > 0) currentSlideIdx-- },
                    enabled = currentSlideIdx > 0,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 46.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Prev")
                }
                OutlinedButton(
                    onClick = { if (currentSlideIdx < deck.slides.lastIndex) currentSlideIdx++ },
                    enabled = currentSlideIdx < deck.slides.lastIndex,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 46.dp),
                ) {
                    Text("Next")
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(16.dp))
                }
            }

            if (slide.speakerNotes.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.cardGlassBackground,
                    border = BorderStroke(1.dp, palette.aiBubbleBorder),
                    modifier = Modifier.fillMaxWidth().clickable { showNotes = !showNotes },
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (showNotes) "Speaker Notes (tap to collapse)" else "Speaker Notes (tap to expand)",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        if (showNotes) {
                            Text(slide.speakerNotes, style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp))
                        }
                    }
                }
            }
        }

        // Export actions
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onExportPdf,
                enabled = !exportingPdf,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("slides_export_pdf_button"),
            ) {
                Icon(Icons.Rounded.PictureAsPdf, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (exportingPdf) "Exporting…" else "Export PDF")
            }
            OutlinedButton(
                onClick = onShareMarkdown,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("slides_share_md_button"),
            ) {
                Icon(Icons.Rounded.Share, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share MD")
            }
        }
    }
}
