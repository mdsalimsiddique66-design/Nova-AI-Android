package com.example.ui.screens.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.data.model.ImageAspectOption
import com.example.data.model.TextStreamState
import com.example.ui.components.AnimatedPulseLoadingBox
import com.example.ui.components.GradientActionButton
import com.example.ui.components.HonestServiceBanner
import com.example.ui.components.NovaPromptTextField
import com.example.ui.components.ShisAuroraBackground
import com.example.ui.components.StreamingOutputSection
import com.example.ui.components.ToolChipSelector
import com.example.ui.components.ToolErrorCard
import com.example.ui.components.ToolTopBar
import com.example.ui.theme.LocalShisColors
import com.example.ui.viewmodel.AiToolsViewModel
import com.example.ui.viewmodel.ImageGenState
import com.example.util.MediaAndExportUtils
import kotlinx.coroutines.launch

@Composable
fun VideoGeneratorScreen(
    toolsViewModel: AiToolsViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHost = remember { SnackbarHostState() }
    val themeColors = LocalShisColors.current

    val storyboardState by toolsViewModel.videoStoryboardState.collectAsStateWithLifecycle()
    val keyframeState by toolsViewModel.videoKeyframeState.collectAsStateWithLifecycle()

    var concept by remember { mutableStateOf("") }
    var style by remember { mutableStateOf("Cinematic") }
    var duration by remember { mutableStateOf("15s") }
    var aspect by remember { mutableStateOf("16:9") }
    var startFrame by remember { mutableStateOf<Bitmap?>(null) }

    val framePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                MediaAndExportUtils.loadDownsampledBitmap(context, uri, 1024)
                    .onSuccess { startFrame = it }
                    .onFailure { snackbarHost.showSnackbar(it.localizedMessage ?: "Could not load frame.") }
            }
        }
    }

    val isStoryboardBusy = storyboardState is TextStreamState.Loading || storyboardState is TextStreamState.Streaming
    val aspectEnum = when (aspect) {
        "9:16" -> ImageAspectOption.PORTRAIT
        "1:1" -> ImageAspectOption.SQUARE
        else -> ImageAspectOption.LANDSCAPE
    }

    ShisAuroraBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHost, modifier = Modifier.navigationBarsPadding()) },
            topBar = {
                ToolTopBar(
                    title = "AI Video Studio",
                    subtitle = "Storyboards, Veo prompts & keyframes",
                    icon = Icons.Rounded.Videocam,
                    accentStart = Color(0xFF7C3AED),
                    accentEnd = Color(0xFFEC4899),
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        HonestServiceBanner(
                            title = "Server-side video rendering note",
                            body = "Direct MP4 video rendering (such as Veo) is not available in the client-side Android Firebase AI Logic SDK and requires a backend service. Here you can generate real Gemini scene-by-scene storyboards, shot lists, ready-to-render Veo prompts, and optional keyframe stills.",
                        )

                        NovaPromptTextField(
                            value = concept,
                            onValueChange = { concept = it },
                            label = "Video concept",
                            placeholder = "Describe the scene, subject motion, mood, or story in any language…",
                            modifier = Modifier.testTag("video_concept_input"),
                        )

                        OutlinedButton(
                            onClick = {
                                framePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("video_pick_frame_button"),
                        ) {
                            Icon(Icons.Rounded.AddPhotoAlternate, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (startFrame != null) "Change Starting Frame" else "Attach Starting Frame (Optional)")
                        }

                        startFrame?.let { bmp ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(128.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f), RoundedCornerShape(16.dp)),
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Video starting frame",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                IconButton(
                                    onClick = { startFrame = null },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.68f)),
                                ) {
                                    Icon(Icons.Rounded.Close, "Remove frame", tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                        }

                        Text("Visual Style", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ToolChipSelector(
                            options = listOf("Cinematic", "Anime", "Documentary", "3D Product", "Sci-Fi", "Minimal"),
                            selected = style,
                            onSelect = { style = it },
                            testTagPrefix = "video_style",
                        )

                        Text("Duration & Aspect", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                ToolChipSelector(
                                    options = listOf("8s", "15s", "30s", "60s"),
                                    selected = duration,
                                    onSelect = { duration = it },
                                    testTagPrefix = "video_dur",
                                )
                            }
                        }
                        ToolChipSelector(
                            options = listOf("16:9", "9:16", "1:1"),
                            selected = aspect,
                            onSelect = { aspect = it },
                            testTagPrefix = "video_aspect",
                        )

                        GradientActionButton(
                            text = "Generate Storyboard & Prompts",
                            icon = Icons.Rounded.AutoAwesome,
                            enabled = concept.isNotBlank(),
                            isLoading = isStoryboardBusy,
                            onClick = {
                                toolsViewModel.generateVideoStoryboard(concept, style, duration, aspect, startFrame)
                            },
                            onStop = { toolsViewModel.stopActiveTextTasks() },
                            modifier = Modifier.testTag("video_generate_storyboard_button"),
                        )

                        OutlinedButton(
                            onClick = { toolsViewModel.generateVideoKeyframe(concept, style, aspectEnum) },
                            enabled = concept.isNotBlank() && keyframeState !is ImageGenState.Loading,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("video_generate_keyframe_button"),
                        ) {
                            Icon(Icons.Rounded.Image, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Generate Keyframe Still (Blaze)")
                        }
                    }
                }

                item {
                    Box(modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)) {
                        when (val kf = keyframeState) {
                            is ImageGenState.Idle -> Unit
                            is ImageGenState.Loading -> AnimatedPulseLoadingBox(
                                title = "Rendering keyframe still…",
                                subtitle = "Usually takes 30–60s",
                            )
                            is ImageGenState.Error -> ToolErrorCard(
                                message = kf.message,
                                onRetry = { toolsViewModel.generateVideoKeyframe(concept, style, aspectEnum) },
                            )
                            is ImageGenState.Success -> {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = themeColors.cardGlassBackground,
                                    border = BorderStroke(1.dp, themeColors.aiBubbleBorder),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            text = "Keyframe Preview Still",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.secondary,
                                        )
                                        Image(
                                            bitmap = kf.bitmap.asImageBitmap(),
                                            contentDescription = "Generated video keyframe",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp)),
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        val r = MediaAndExportUtils.saveBitmapToGallery(context, kf.bitmap, "NovaKeyframe")
                                                        snackbarHost.showSnackbar(r.getOrElse { it.localizedMessage ?: "Save failed." })
                                                    }
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                                            ) {
                                                Icon(Icons.Rounded.Download, null, Modifier.size(17.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Save")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        MediaAndExportUtils.shareBitmap(context, kf.bitmap, "Nova AI Keyframe")
                                                    }
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                                            ) {
                                                Icon(Icons.Rounded.Share, null, Modifier.size(17.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Share")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Box(modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)) {
                        StreamingOutputSection(
                            state = storyboardState,
                            headerLabel = "Storyboard & Shot List",
                            onCopy = { txt -> copyTextToClipboard(context, txt) },
                            onShare = { txt -> MediaAndExportUtils.shareText(context, txt, "Nova AI Storyboard") },
                            onRetry = {
                                toolsViewModel.generateVideoStoryboard(concept, style, duration, aspect, startFrame)
                            },
                        )
                    }
                }
            }
        }
    }
}

internal fun copyTextToClipboard(context: Context, text: String, label: String = "Nova AI") {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
}
