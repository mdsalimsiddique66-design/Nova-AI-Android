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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.School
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.FlashcardItem
import com.example.data.model.QuizQuestion
import com.example.data.model.TextStreamState
import com.example.ui.components.GradientActionButton
import com.example.ui.components.NovaPromptTextField
import com.example.ui.components.ShisAuroraBackground
import com.example.ui.components.StreamingOutputSection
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
fun StudyToolsScreen(
    toolsViewModel: AiToolsViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val textState by toolsViewModel.studyTextState.collectAsStateWithLifecycle()
    val quizState by toolsViewModel.quizState.collectAsStateWithLifecycle()
    val flashcardsState by toolsViewModel.flashcardsState.collectAsStateWithLifecycle()

    var mode by remember { mutableStateOf("Homework") }
    var prompt by remember { mutableStateOf("") }
    var problemPhoto by remember { mutableStateOf<Bitmap?>(null) }
    var itemCount by remember { mutableStateOf("5") }
    var difficulty by remember { mutableStateOf("Medium") }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                MediaAndExportUtils.loadDownsampledBitmap(context, uri, 1280)
                    .onSuccess { problemPhoto = it }
                    .onFailure { snackbar.showSnackbar(it.localizedMessage ?: "Could not load photo.") }
            }
        }
    }

    val isBusy = when (mode) {
        "Quiz" -> quizState is StructuredState.Loading
        "Flashcards" -> flashcardsState is StructuredState.Loading
        else -> textState is TextStreamState.Loading || textState is TextStreamState.Streaming
    }

    ShisAuroraBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.navigationBarsPadding()) },
            topBar = {
                ToolTopBar(
                    title = "AI Study Tools",
                    subtitle = "Homework, math, quizzes & flashcards",
                    icon = Icons.Rounded.School,
                    accentStart = Color(0xFF6366F1),
                    accentEnd = Color(0xFF0EA5E9),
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
                            options = listOf("Homework", "Math", "Quiz", "Flashcards", "Explain"),
                            selected = mode,
                            onSelect = { mode = it },
                            testTagPrefix = "study_mode",
                        )

                        NovaPromptTextField(
                            value = prompt,
                            onValueChange = { prompt = it },
                            label = when (mode) {
                                "Math" -> "Math equation or word problem"
                                "Quiz" -> "Quiz topic"
                                "Flashcards" -> "Flashcard subject or notes"
                                "Explain" -> "Concept to explain simply"
                                else -> "Homework question"
                            },
                            placeholder = "Type in any language — Nova AI replies step by step…",
                            minLines = if (mode in listOf("Quiz", "Flashcards")) 2 else 3,
                            modifier = Modifier.testTag("study_prompt_input"),
                        )

                        if (mode in listOf("Homework", "Math")) {
                            OutlinedButton(
                                onClick = {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("study_photo_button"),
                            ) {
                                Icon(Icons.Rounded.AddPhotoAlternate, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (problemPhoto != null) "Change Problem Photo" else "Attach Problem Photo (Optional)")
                            }
                            problemPhoto?.let { bmp ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(140.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f), RoundedCornerShape(16.dp)),
                                ) {
                                    Image(bmp.asImageBitmap(), "Problem photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                    IconButton(
                                        onClick = { problemPhoto = null },
                                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(34.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.68f)),
                                    ) {
                                        Icon(Icons.Rounded.Close, "Remove photo", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }

                        if (mode == "Quiz") {
                            ToolChipSelector(
                                options = listOf("Easy", "Medium", "Hard"),
                                selected = difficulty,
                                onSelect = { difficulty = it },
                                testTagPrefix = "quiz_diff",
                            )
                            ToolChipSelector(
                                options = listOf("3", "5", "8", "10"),
                                selected = itemCount,
                                onSelect = { itemCount = it },
                                testTagPrefix = "quiz_count",
                            )
                        } else if (mode == "Flashcards") {
                            ToolChipSelector(
                                options = listOf("4", "6", "8", "12"),
                                selected = if (itemCount in listOf("4", "6", "8", "12")) itemCount else "6",
                                onSelect = { itemCount = it },
                                testTagPrefix = "card_count",
                            )
                        }

                        GradientActionButton(
                            text = when (mode) {
                                "Quiz" -> "Generate Interactive Quiz"
                                "Flashcards" -> "Generate Flip Flashcards"
                                "Math" -> "Solve Step by Step"
                                "Explain" -> "Explain Simply"
                                else -> "Get Study Help"
                            },
                            icon = Icons.Rounded.School,
                            enabled = prompt.isNotBlank() || (mode in listOf("Homework", "Math") && problemPhoto != null),
                            isLoading = isBusy,
                            onClick = {
                                val countNum = itemCount.toIntOrNull() ?: 5
                                when (mode) {
                                    "Quiz" -> toolsViewModel.generateQuiz(prompt, countNum.coerceIn(3, 10), difficulty)
                                    "Flashcards" -> toolsViewModel.generateFlashcards(prompt, countNum.coerceIn(4, 12))
                                    else -> toolsViewModel.runStudyText(mode, prompt, problemPhoto)
                                }
                            },
                            onStop = { toolsViewModel.stopActiveTextTasks() },
                            modifier = Modifier.testTag("study_run_button"),
                        )
                    }
                }

                item {
                    Box(modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)) {
                        when (mode) {
                            "Quiz" -> when (val q = quizState) {
                                is StructuredState.Idle -> Unit
                                is StructuredState.Loading -> TypingIndicatorBubble(
                                    statusLabel = if (q.usingFallback) "Switching to fast model…" else "Building interactive quiz…",
                                )
                                is StructuredState.Error -> ToolErrorCard(
                                    message = q.message,
                                    onRetry = { toolsViewModel.generateQuiz(prompt, itemCount.toIntOrNull() ?: 5, difficulty) },
                                )
                                is StructuredState.Success -> InteractiveQuizSection(questions = q.data)
                            }
                            "Flashcards" -> when (val fc = flashcardsState) {
                                is StructuredState.Idle -> Unit
                                is StructuredState.Loading -> TypingIndicatorBubble(
                                    statusLabel = if (fc.usingFallback) "Switching to fast model…" else "Creating study flashcards…",
                                )
                                is StructuredState.Error -> ToolErrorCard(
                                    message = fc.message,
                                    onRetry = { toolsViewModel.generateFlashcards(prompt, itemCount.toIntOrNull() ?: 6) },
                                )
                                is StructuredState.Success -> InteractiveFlashcardsSection(cards = fc.data)
                            }
                            else -> StreamingOutputSection(
                                state = textState,
                                headerLabel = "$mode Solution",
                                onCopy = {
                                    copyTextToClipboard(context, it, "Nova Study")
                                    scope.launch { snackbar.showSnackbar("Copied to clipboard") }
                                },
                                onShare = { MediaAndExportUtils.shareText(context, it, "Nova AI $mode") },
                                onRetry = { toolsViewModel.runStudyText(mode, prompt, problemPhoto) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InteractiveQuizSection(questions: List<QuizQuestion>) {
    val palette = LocalShisColors.current
    val selections = remember(questions) { mutableStateMapOf<Int, Int>() }
    val correctCount = questions.indices.count { i -> selections[i] == questions[i].correctIndex }
    val letters = listOf("A", "B", "C", "D")

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (selections.size == questions.size && questions.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF10B981).copy(alpha = 0.18f),
                border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFF10B981))
                    Text(
                        text = "Score: $correctCount / ${questions.size} (${(correctCount * 100) / questions.size}%)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(onClick = { selections.clear() }, shape = RoundedCornerShape(10.dp)) {
                        Text("Retake")
                    }
                }
            }
        }

        questions.forEachIndexed { qIdx, q ->
            val picked = selections[qIdx]
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.cardGlassBackground,
                border = BorderStroke(1.dp, palette.aiBubbleBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Q${qIdx + 1}. ${q.question}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, lineHeight = 22.sp),
                    )
                    q.options.forEachIndexed { oIdx, opt ->
                        val isCorrect = oIdx == q.correctIndex
                        val isSelected = picked == oIdx
                        val bgColor = when {
                            picked == null -> palette.aiBubbleBackground
                            isCorrect -> Color(0xFF10B981).copy(alpha = 0.22f)
                            isSelected -> MaterialTheme.colorScheme.errorContainer
                            else -> palette.aiBubbleBackground.copy(alpha = 0.5f)
                        }
                        val borderColor = when {
                            picked == null -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            isCorrect -> Color(0xFF10B981)
                            isSelected -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = bgColor,
                            border = BorderStroke(1.dp, borderColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = picked == null) { selections[qIdx] = oIdx },
                        ) {
                            Text(
                                text = "${letters.getOrElse(oIdx) { "${oIdx + 1}" }}.  $opt",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                    }
                    if (picked != null && q.explanation.isNotBlank()) {
                        Text(
                            text = "Explanation: ${q.explanation}",
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InteractiveFlashcardsSection(cards: List<FlashcardItem>) {
    if (cards.isEmpty()) return
    val palette = LocalShisColors.current
    var index by remember(cards) { mutableIntStateOf(0) }
    var flipped by remember(cards) { mutableStateOf(false) }
    var showHint by remember(cards) { mutableStateOf(false) }

    LaunchedEffect(index) {
        flipped = false
        showHint = false
    }

    val card = cards[index.coerceIn(0, cards.lastIndex)]

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "Card ${index + 1} of ${cards.size} · Tap card to flip",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = if (flipped) Color(0xFF2563EB).copy(alpha = 0.20f) else palette.cardGlassBackground,
            border = BorderStroke(
                1.5.dp,
                if (flipped) MaterialTheme.colorScheme.secondary else palette.aiBubbleBorder,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(24.dp))
                .clickable { flipped = !flipped }
                .testTag("flashcard_surface"),
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(22.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Flip, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (flipped) "ANSWER" else "QUESTION",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
                Text(
                    text = if (flipped) card.back else card.front,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = if (flipped) FontWeight.Normal else FontWeight.Bold,
                        lineHeight = 26.sp,
                    ),
                    textAlign = TextAlign.Center,
                )
                if (!flipped && showHint && card.hint.isNotBlank()) {
                    Text(
                        text = "Hint: ${card.hint}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                        textAlign = TextAlign.Center,
                    )
                } else {
                    Spacer(Modifier.height(16.dp))
                }
            }
        }

        if (!flipped && card.hint.isNotBlank()) {
            OutlinedButton(onClick = { showHint = !showHint }, shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Rounded.Lightbulb, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (showHint) "Hide Hint" else "Show Hint")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { if (index > 0) index-- },
                enabled = index > 0,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Previous")
            }
            Button(
                onClick = { if (index < cards.lastIndex) index++ else index = 0 },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
            ) {
                Text(if (index < cards.lastIndex) "Next" else "Restart")
                Spacer(Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(18.dp))
            }
        }
    }
}
