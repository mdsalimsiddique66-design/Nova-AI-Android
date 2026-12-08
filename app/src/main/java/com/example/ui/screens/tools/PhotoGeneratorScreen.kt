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
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import com.example.ui.components.AnimatedPulseLoadingBox
import com.example.ui.components.GradientActionButton
import com.example.ui.components.HonestServiceBanner
import com.example.ui.components.NovaPromptTextField
import com.example.ui.components.ShisAuroraBackground
import com.example.ui.components.ToolChipSelector
import com.example.ui.components.ToolErrorCard
import com.example.ui.components.ToolTopBar
import com.example.ui.theme.LocalShisColors
import com.example.ui.viewmodel.AiToolsViewModel
import com.example.ui.viewmodel.ImageGenState
import com.example.util.MediaAndExportUtils
import kotlinx.coroutines.launch

@Composable
fun PhotoGeneratorScreen(
    toolsViewModel: AiToolsViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHost = remember { SnackbarHostState() }
    val themeColors = LocalShisColors.current

    val state by toolsViewModel.photoState.collectAsStateWithLifecycle()
    val enhancing by toolsViewModel.isEnhancingPrompt.collectAsStateWithLifecycle()

    var promptText by remember { mutableStateOf("") }
    var chosenAspect by remember { mutableStateOf(ImageAspectOption.SQUARE) }
    var refPhoto by remember { mutableStateOf<Bitmap?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                MediaAndExportUtils.loadDownsampledBitmap(context, uri, 1024)
                    .onSuccess { refPhoto = it }
                    .onFailure {
                        snackbarHost.showSnackbar(it.localizedMessage ?: "Could not load photo.")
                    }
            }
        }
    }

    ShisAuroraBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHost, modifier = Modifier.navigationBarsPadding()) },
            topBar = {
                ToolTopBar(
                    title = "AI Photo Generator",
                    subtitle = "Gemini Nano Banana 2.1 · 1K",
                    icon = Icons.Rounded.Image,
                    accentStart = Color(0xFF0EA5E9),
                    accentEnd = Color(0xFF6366F1),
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
                        NovaPromptTextField(
                            value = promptText,
                            onValueChange = { promptText = it },
                            label = if (refPhoto != null) "Edit instruction" else "Describe your image",
                            placeholder = "Write a scene, art style, lighting, and color mood in any language…",
                            modifier = Modifier.testTag("photo_prompt_input"),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    toolsViewModel.enhancePhotoPrompt(promptText) { promptText = it }
                                },
                                enabled = promptText.isNotBlank() && !enhancing && state !is ImageGenState.Loading,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("photo_enhance_button"),
                            ) {
                                if (enhancing) {
                                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.AutoFixHigh, null, Modifier.size(17.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Enhance")
                            }

                            OutlinedButton(
                                onClick = {
                                    imagePicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                enabled = state !is ImageGenState.Loading,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("photo_pick_ref_button"),
                            ) {
                                Icon(Icons.Rounded.AddPhotoAlternate, null, Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (refPhoto != null) "Change Photo" else "Edit Photo")
                            }
                        }

                        ToolChipSelector(
                            options = listOf(
                                "Glowing sapphire origami crane",
                                "Rainy neon alley in glass reflection",
                                "Sunlit coastal library window",
                                "Isometric solar garden city",
                            ),
                            selected = "",
                            onSelect = { seed ->
                                promptText = "$seed, detailed digital illustration, soft volumetric light, rich depth"
                            },
                            testTagPrefix = "photo_idea",
                        )

                        refPhoto?.let { bmp ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(124.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f),
                                        RoundedCornerShape(16.dp),
                                    ),
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Reference photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                IconButton(
                                    onClick = { refPhoto = null },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.68f)),
                                ) {
                                    Icon(Icons.Rounded.Close, "Remove reference", tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                        }

                        Text(
                            text = "Aspect Ratio",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        ToolChipSelector(
                            options = ImageAspectOption.entries.map { "${it.label} ${it.ratioHint}" },
                            selected = "${chosenAspect.label} ${chosenAspect.ratioHint}",
                            onSelect = { picked ->
                                chosenAspect = ImageAspectOption.entries.first {
                                    "${it.label} ${it.ratioHint}" == picked
                                }
                            },
                            testTagPrefix = "photo_ratio",
                        )

                        GradientActionButton(
                            text = if (refPhoto != null) "Edit Image" else "Generate Image",
                            icon = Icons.Rounded.AutoAwesome,
                            enabled = promptText.isNotBlank(),
                            isLoading = state is ImageGenState.Loading,
                            onClick = { toolsViewModel.generatePhoto(promptText, chosenAspect, refPhoto) },
                            onStop = { toolsViewModel.cancelPhotoGeneration() },
                            modifier = Modifier.testTag("photo_generate_button"),
                        )
                    }
                }

                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp),
                    ) {
                        when (val current = state) {
                            is ImageGenState.Idle -> {
                                HonestServiceBanner(
                                    title = "Firebase AI Logic Image Generation",
                                    body = "Uses gemini-nano-banana-2.1 (requires Firebase Blaze plan). Typical synthesis takes 30–60 seconds.",
                                )
                            }
                            is ImageGenState.Loading -> {
                                AnimatedPulseLoadingBox(
                                    title = "Creating image…",
                                    subtitle = "Usually takes 30–60s",
                                )
                            }
                            is ImageGenState.Error -> {
                                ToolErrorCard(
                                    message = current.message,
                                    onRetry = {
                                        toolsViewModel.generatePhoto(promptText, chosenAspect, refPhoto)
                                    },
                                )
                            }
                            is ImageGenState.Success -> {
                                Surface(
                                    shape = RoundedCornerShape(22.dp),
                                    color = themeColors.cardGlassBackground,
                                    border = BorderStroke(1.dp, themeColors.aiBubbleBorder),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Image(
                                            bitmap = current.bitmap.asImageBitmap(),
                                            contentDescription = "Generated artwork",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(16.dp)),
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        val res = MediaAndExportUtils.saveBitmapToGallery(
                                                            context,
                                                            current.bitmap,
                                                        )
                                                        snackbarHost.showSnackbar(
                                                            res.getOrElse { it.localizedMessage ?: "Save failed." },
                                                        )
                                                    }
                                                },
                                                shape = RoundedCornerShape(14.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .testTag("photo_save_button"),
                                            ) {
                                                Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Save")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        MediaAndExportUtils.shareBitmap(
                                                            context,
                                                            current.bitmap,
                                                            caption = "Created with Nova AI",
                                                        ).onFailure {
                                                            snackbarHost.showSnackbar(it.localizedMessage ?: "Share failed.")
                                                        }
                                                    }
                                                },
                                                shape = RoundedCornerShape(14.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .testTag("photo_share_button"),
                                            ) {
                                                Icon(Icons.Rounded.Share, null, Modifier.size(18.dp))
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
            }
        }
    }
}
