package com.example.ui.screens.tools

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ImageSearch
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
fun ImageUnderstandingScreen(
    toolsViewModel: AiToolsViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    val uiScope = rememberCoroutineScope()
    val snackState = remember { SnackbarHostState() }
    val palette = LocalShisColors.current

    val visionOutput by toolsViewModel.visionState.collectAsStateWithLifecycle()
    var loadedPhoto by remember { mutableStateOf<Bitmap?>(null) }
    var userQuery by remember { mutableStateOf("") }
    var activePreset by remember { mutableStateOf("") }

    val visualPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { chosenUri ->
        if (chosenUri != null) {
            uiScope.launch {
                MediaAndExportUtils.loadDownsampledBitmap(ctx, chosenUri, maxEdgePx = 1280)
                    .onSuccess { loadedPhoto = it }
                    .onFailure { err ->
                        snackState.showSnackbar(err.localizedMessage ?: "Photo could not be decoded.")
                    }
            }
        }
    }

    val presetTasks = remember {
        listOf(
            "Overview" to "Summarize the scene, subjects, setting, and mood visible in this photo.",
            "Read Text" to "Transcribe every line of legible text from the image faithfully.",
            "Chart Guide" to "Walk through any diagram, table, or chart in plain, ordered steps.",
            "Objects" to "List the distinct items, brands, or plants you can clearly recognize.",
            "Translate" to "Read all visible signs or notes and translate them naturally into English.",
        )
    }

    val launchPicker = {
        visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    val running = visionOutput is TextStreamState.Loading || visionOutput is TextStreamState.Streaming

    ShisAuroraBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackState, modifier = Modifier.navigationBarsPadding()) },
            topBar = {
                ToolTopBar(
                    title = "Image Understanding",
                    subtitle = "Visual Q&A, text reading & breakdowns",
                    icon = Icons.Rounded.ImageSearch,
                    accentStart = Color(0xFF3B82F6),
                    accentEnd = Color(0xFF06B6D4),
                    onBack = onBack,
                )
            },
        ) { inner ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner)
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
                        val currentBmp = loadedPhoto
                        if (currentBmp == null) {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = palette.cardGlassBackground,
                                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(168.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .clickable(onClick = launchPicker)
                                    .testTag("vision_upload_card"),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(20.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(CircleShape)
                                            .background(palette.accentBrush),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.AddPhotoAlternate, null, tint = Color.White, modifier = Modifier.size(26.dp))
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = "Choose a photo to inspect",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    )
                                    Text(
                                        text = "Private Photo Picker · Auto-scaled for smooth RAM usage",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .border(1.dp, palette.aiBubbleBorder, RoundedCornerShape(20.dp))
                                    .clickable(onClick = launchPicker),
                            ) {
                                Image(
                                    bitmap = currentBmp.asImageBitmap(),
                                    contentDescription = "Uploaded photo preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                IconButton(
                                    onClick = { loadedPhoto = null },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.7f))
                                        .testTag("vision_clear_image_button"),
                                ) {
                                    Icon(Icons.Rounded.Close, "Clear photo", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        ToolChipSelector(
                            options = presetTasks.map { it.first },
                            selected = activePreset,
                            onSelect = { label ->
                                activePreset = label
                                val mapped = presetTasks.firstOrNull { it.first == label }?.second.orEmpty()
                                userQuery = mapped
                                loadedPhoto?.let { toolsViewModel.analyzeImage(it, mapped) }
                            },
                            testTagPrefix = "vision_preset",
                        )

                        NovaPromptTextField(
                            value = userQuery,
                            onValueChange = { userQuery = it },
                            label = "Your question",
                            placeholder = "Ask anything about this photo in any language…",
                            minLines = 2,
                            modifier = Modifier.testTag("vision_question_input"),
                        )

                        GradientActionButton(
                            text = "Analyze Image",
                            icon = Icons.Rounded.ImageSearch,
                            enabled = loadedPhoto != null,
                            isLoading = running,
                            onClick = { loadedPhoto?.let { toolsViewModel.analyzeImage(it, userQuery) } },
                            onStop = { toolsViewModel.stopActiveTextTasks() },
                            modifier = Modifier.testTag("vision_analyze_button"),
                        )
                    }
                }

                item {
                    Box(modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)) {
                        StreamingOutputSection(
                            state = visionOutput,
                            headerLabel = "Visual Analysis",
                            onCopy = { copyTextToClipboard(ctx, it, "Nova AI Vision") },
                            onShare = { MediaAndExportUtils.shareText(ctx, it, "Nova AI Vision") },
                            onRetry = { loadedPhoto?.let { toolsViewModel.analyzeImage(it, userQuery) } },
                        )
                    }
                }
            }
        }
    }
}
