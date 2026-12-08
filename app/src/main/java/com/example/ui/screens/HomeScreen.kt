package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AiToolDescriptor
import com.example.data.model.AiToolId
import com.example.data.model.ChatSession
import com.example.data.model.NovaAiTools
import com.example.data.model.languageBadgeLabel
import com.example.ui.components.ShisAuroraBackground
import com.example.ui.components.ShisLogoAvatar
import com.example.ui.theme.LocalShisColors
import com.example.ui.theme.fontFamilyForText

@Composable
fun HomeScreen(
    isGuestMode: Boolean,
    userDisplayName: String,
    recentSessions: List<ChatSession>,
    onQuickAsk: (String) -> Unit,
    onOpenTool: (AiToolId) -> Unit,
    onSeeAllTools: () -> Unit,
    onSeeAllHistory: () -> Unit,
    onOpenSession: (String) -> Unit,
    isWakeWordListening: Boolean = false,
    onOpenLiveAssistant: () -> Unit = { onOpenTool(AiToolId.LIVE_ASSISTANT) },
    modifier: Modifier = Modifier,
) {
    val shisColors = LocalShisColors.current
    var quickPrompt by remember { mutableStateOf("") }
    val featuredTools = remember { NovaAiTools.filter { it.featured } }
    val pinnedOrRecent = remember(recentSessions) { recentSessions.take(4) }
    val greeting = if (isGuestMode || userDisplayName.isBlank()) {
        "Welcome to Nova AI"
    } else {
        "Hi, ${userDisplayName.substringBefore(' ')}"
    }

    ShisAuroraBackground(modifier = modifier) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top Brand Row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ShisLogoAvatar(size = 44.dp, useHeroOrb = true)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = greeting,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                brush = if (shisColors.isDark) {
                                    Brush.linearGradient(
                                        listOf(
                                            Color.White,
                                            MaterialTheme.colorScheme.secondary,
                                        ),
                                    )
                                } else {
                                    shisColors.accentBrush
                                },
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.app_tagline),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = shisColors.cardGlassBackground,
                        border = BorderStroke(1.dp, shisColors.aiBubbleBorder.copy(alpha = 0.6f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(shisColors.liveStatusDot),
                            )
                            Text(
                                text = if (isGuestMode) "Guest" else "Synced",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            // Quick Ask Bar (launches directly into Chat with prompt)
            item {
                val barShape = RoundedCornerShape(22.dp)
                Surface(
                    shape = barShape,
                    color = shisColors.composerBackground,
                    border = BorderStroke(1.2.dp, shisColors.composerBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 40.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (quickPrompt.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.input_placeholder),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = shisColors.subtleText,
                                    )
                                }
                                BasicTextField(
                                    value = quickPrompt,
                                    onValueChange = { quickPrompt = it },
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontFamily = fontFamilyForText(quickPrompt),
                                        textDirection = TextDirection.Content,
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.secondary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                    keyboardActions = KeyboardActions(
                                        onSend = {
                                            val q = quickPrompt.trim()
                                            if (q.isNotEmpty()) {
                                                quickPrompt = ""
                                                onQuickAsk(q)
                                            }
                                        },
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("home_quick_ask_input"),
                                )
                            }
                            val canSend = quickPrompt.isNotBlank()
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (canSend) {
                                            shisColors.accentBrush
                                        } else {
                                            Brush.linearGradient(
                                                listOf(
                                                    MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    MaterialTheme.colorScheme.surfaceContainerHigh,
                                                ),
                                            )
                                        },
                                    )
                                    .clickable {
                                        val q = quickPrompt.trim()
                                        if (q.isNotEmpty()) {
                                            quickPrompt = ""
                                            onQuickAsk(q)
                                        } else {
                                            onOpenTool(AiToolId.CHAT)
                                        }
                                    }
                                    .testTag("home_quick_ask_send"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = stringResource(R.string.cd_send_message),
                                    tint = if (canSend) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }

                        // Quick multilingual suggestion pills
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val chips = listOf(
                                "Explain quantum computing",
                                "বাংলায় একটি গল্প লিখো",
                                "Debug Kotlin coroutine",
                                "Summarize latest AI news",
                            )
                            items(chips) { suggestion ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.75f),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onQuickAsk(suggestion) },
                                ) {
                                    Text(
                                        text = suggestion,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = fontFamilyForText(suggestion),
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Prominent Nova Live Hands-Free AI Launch Card
            item {
                val liveShape = RoundedCornerShape(22.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp)
                        .clip(liveShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.30f),
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.24f),
                                    MaterialTheme.colorScheme.tertiary.copy(alpha = 0.22f),
                                ),
                            ),
                        )
                        .border(1.2.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f), liveShape)
                        .clickable(onClick = onOpenLiveAssistant)
                        .testTag("home_open_live_button")
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(shisColors.accentBrush),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = stringResource(R.string.cd_open_live),
                                tint = Color.White,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.live_title),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isWakeWordListening) {
                                        shisColors.liveStatusDot.copy(alpha = 0.20f)
                                    } else {
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.20f)
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        if (isWakeWordListening) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(shisColors.liveStatusDot),
                                            )
                                        }
                                        Text(
                                            text = if (isWakeWordListening) "Hey Nova ON" else "LIVE VOICE",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = if (isWakeWordListening) {
                                                shisColors.liveStatusDot
                                            } else {
                                                MaterialTheme.colorScheme.secondary
                                            },
                                        )
                                    }
                                }
                            }
                            Text(
                                text = if (isWakeWordListening) {
                                    "Listening for \"Hey Nova\" · Or tap to talk with instant interrupt"
                                } else {
                                    "Hands-free multilingual AI conversation · Speak anytime to interrupt"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondary,
                        ) {
                            Text(
                                text = "Talk",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFF04091D),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }

            // Featured AI Studios Carousel
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Featured AI Tools",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = onSeeAllTools,
                            modifier = Modifier.testTag("home_see_all_tools"),
                        ) {
                            Text("All ${NovaAiTools.size} tools")
                            Spacer(modifier = Modifier.width(2.dp))
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(featuredTools, key = { it.id.name }) { tool ->
                            FeaturedToolSpotlightCard(
                                tool = tool,
                                onClick = { onOpenTool(tool.id) },
                            )
                        }
                    }
                }
            }

            // Compact Quick Launch Grid (Remaining 6 tools)
            item {
                val quickGrid = remember {
                    NovaAiTools.filterNot { it.featured }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "More Workspaces",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    quickGrid.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            pair.forEach { tool ->
                                CompactToolCard(
                                    tool = tool,
                                    onClick = { onOpenTool(tool.id) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Pinned & Recent Conversations Preview
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Jump Back In",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f),
                        )
                        if (recentSessions.isNotEmpty()) {
                            TextButton(
                                onClick = onSeeAllHistory,
                                modifier = Modifier.testTag("home_see_all_history"),
                            ) {
                                Text("History")
                            }
                        }
                    }

                    if (pinnedOrRecent.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = shisColors.cardGlassBackground,
                            border = BorderStroke(1.dp, shisColors.aiBubbleBorder.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenTool(AiToolId.CHAT) },
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ChatBubbleOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(24.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Start your first conversation",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(
                                            if (isGuestMode) {
                                                R.string.no_history_guest_subtitle
                                            } else {
                                                R.string.no_history_cloud_subtitle
                                            },
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            pinnedOrRecent.forEach { session ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = shisColors.cardGlassBackground,
                                    border = BorderStroke(
                                        1.dp,
                                        if (session.pinned) {
                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                                        } else {
                                            shisColors.aiBubbleBorder.copy(alpha = 0.45f)
                                        },
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { onOpenSession(session.id) },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        if (session.pinned) {
                                            Icon(
                                                imageVector = Icons.Rounded.PushPin,
                                                contentDescription = "Pinned",
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = session.title,
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontFamily = fontFamilyForText(session.title),
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (session.lastMessagePreview.isNotBlank()) {
                                                Text(
                                                    text = session.lastMessagePreview,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = fontFamilyForText(session.lastMessagePreview),
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                                                .padding(horizontal = 7.dp, vertical = 3.dp),
                                        ) {
                                            Text(
                                                text = languageBadgeLabel(session.language),
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = MaterialTheme.colorScheme.secondary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Security footer pill
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = shisColors.liveStatusDot,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(R.string.security_footer),
                        style = MaterialTheme.typography.labelSmall,
                        color = shisColors.subtleText,
                    )
                }
            }
        }
    }
}

@Composable
private fun FeaturedToolSpotlightCard(
    tool: AiToolDescriptor,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .width(196.dp)
            .height(142.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        tool.accentStart.copy(alpha = 0.28f),
                        tool.accentEnd.copy(alpha = 0.22f),
                    ),
                ),
            )
            .border(1.dp, tool.accentStart.copy(alpha = 0.55f), shape)
            .clickable(onClick = onClick)
            .testTag("home_featured_${tool.id.name.lowercase()}")
            .padding(14.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(tool.accentStart, tool.accentEnd))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = tool.icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.28f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = tool.badge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = Color.White,
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = tool.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = tool.description,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, lineHeight = 15.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun CompactToolCard(
    tool: AiToolDescriptor,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shisColors = LocalShisColors.current
    val shape = RoundedCornerShape(16.dp)
    Surface(
        shape = shape,
        color = shisColors.cardGlassBackground,
        border = BorderStroke(1.dp, shisColors.aiBubbleBorder.copy(alpha = 0.5f)),
        modifier = modifier
            .defaultMinSize(minHeight = 68.dp)
            .clip(shape)
            .clickable(onClick = onClick)
            .testTag("home_tool_${tool.id.name.lowercase()}"),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Brush.linearGradient(listOf(tool.accentStart, tool.accentEnd))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = tool.icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tool.shortTitle,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = tool.badge,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}
