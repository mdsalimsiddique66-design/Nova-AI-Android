package com.example.ui.screens.tools

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Verified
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ResearchResult
import com.example.ui.components.GradientActionButton
import com.example.ui.components.MarkdownText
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
fun ResearchScreen(
    toolsViewModel: AiToolsViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val state by toolsViewModel.researchState.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var depth by remember { mutableStateOf("Balanced") }

    ShisAuroraBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.navigationBarsPadding()) },
            topBar = {
                ToolTopBar(
                    title = "AI Web Research",
                    subtitle = "Google Search grounded briefs & sources",
                    icon = Icons.Rounded.TravelExplore,
                    accentStart = Color(0xFF0284C7),
                    accentEnd = Color(0xFF14B8A6),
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
                            value = query,
                            onValueChange = { query = it },
                            label = "Research topic or question",
                            placeholder = "Ask about current events, science, products, or history in any language…",
                            minLines = 2,
                            modifier = Modifier.testTag("research_query_input"),
                        )

                        Text(
                            text = "Report Depth",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        ToolChipSelector(
                            options = listOf("Quick", "Balanced", "Deep"),
                            selected = depth,
                            onSelect = { depth = it },
                            testTagPrefix = "research_depth",
                        )

                        GradientActionButton(
                            text = "Search & Summarize",
                            icon = Icons.Rounded.TravelExplore,
                            enabled = query.isNotBlank(),
                            isLoading = state is StructuredState.Loading,
                            onClick = { toolsViewModel.runResearch(query, depth) },
                            onStop = { toolsViewModel.stopActiveTextTasks() },
                            modifier = Modifier.testTag("research_run_button"),
                        )
                    }
                }

                item {
                    Box(modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)) {
                        when (val current = state) {
                            is StructuredState.Idle -> Unit
                            is StructuredState.Loading -> TypingIndicatorBubble(
                                statusLabel = if (current.usingFallback) {
                                    "Switching to fast research model…"
                                } else {
                                    "Searching the web & checking sources…"
                                },
                            )
                            is StructuredState.Error -> ToolErrorCard(
                                message = current.message,
                                onRetry = { toolsViewModel.runResearch(query, depth) },
                            )
                            is StructuredState.Success -> ResearchResultView(
                                result = current.data,
                                onCopy = { txt ->
                                    copyTextToClipboard(context, txt, "Nova Research")
                                    scope.launch { snackbar.showSnackbar("Research copied") }
                                },
                                onShare = { txt -> MediaAndExportUtils.shareText(context, txt, "Nova AI Research") },
                                onOpenUrl = { url ->
                                    if (!MediaAndExportUtils.openSafeWebUrl(context, url)) {
                                        scope.launch { snackbar.showSnackbar("Could not open link safely.") }
                                    }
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
private fun ResearchResultView(
    result: ResearchResult,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val palette = LocalShisColors.current
    val shareableText = remember(result) {
        buildString {
            appendLine(result.answer)
            if (result.sources.isNotEmpty()) {
                appendLine()
                appendLine("Sources:")
                result.sources.forEachIndexed { idx, s -> appendLine("${idx + 1}. ${s.title} - ${s.uri}") }
            }
        }.trim()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Grounding status badge
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (result.isGrounded) Color(0xFF10B981).copy(alpha = 0.16f) else palette.cardGlassBackground,
            border = BorderStroke(
                1.dp,
                if (result.isGrounded) Color(0xFF10B981).copy(alpha = 0.55f) else palette.aiBubbleBorder,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (result.isGrounded) Icons.Rounded.Verified else Icons.Rounded.Public,
                    contentDescription = null,
                    tint = if (result.isGrounded) Color(0xFF10B981) else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = if (result.isGrounded) {
                        "Grounded with Google Search · ${result.sources.size} source(s)"
                    } else {
                        "Model knowledge summary (no live web links returned)"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }

        if (result.searchQueries.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                result.searchQueries.forEach { q ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.cardGlassBackground,
                        border = BorderStroke(0.8.dp, palette.aiBubbleBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(14.dp))
                            Text(q, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        // Report body
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = palette.aiBubbleBackground,
            border = BorderStroke(1.dp, palette.aiBubbleBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Research Brief",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { onCopy(shareableText) }, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Rounded.ContentCopy, "Copy brief", modifier = Modifier.size(17.dp))
                    }
                    IconButton(onClick = { onShare(shareableText) }, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Rounded.Share, "Share brief", modifier = Modifier.size(17.dp))
                    }
                }
                Spacer(Modifier.height(6.dp))
                SelectionContainer {
                    MarkdownText(
                        content = result.answer,
                        textColor = MaterialTheme.colorScheme.onSurface,
                        onCopyCode = onCopy,
                    )
                }
            }
        }

        // Clickable source cards
        if (result.sources.isNotEmpty()) {
            Text(
                text = "Sources (${result.sources.size})",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
            result.sources.forEachIndexed { idx, source ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.cardGlassBackground,
                    border = BorderStroke(1.dp, palette.aiBubbleBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onOpenUrl(source.uri) }
                        .testTag("research_source_$idx"),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "${idx + 1}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = source.title.ifBlank { source.uri },
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = source.uri,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Open source",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}
