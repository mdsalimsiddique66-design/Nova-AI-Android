package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LocalShisColors
import com.example.ui.theme.fontFamilyForText
import com.example.util.LocalPerformanceConfig

/**
 * Ambient navy-blue and purple aurora background drawn via GPU-light radial brushes.
 * Automatically simplifies to a crisp zero-overdraw solid surface on low-RAM devices.
 */
@Composable
fun ShisAuroraBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val bgColor = MaterialTheme.colorScheme.background
    val shisColors = LocalShisColors.current
    val perf = LocalPerformanceConfig.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .then(
                if (perf.enableAuroraGlow) {
                    Modifier.drawBehind {
                        val topRadius = size.maxDimension * 0.58f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(shisColors.auroraTopGlow, Color.Transparent),
                                center = Offset(size.width * 0.14f, size.height * 0.08f),
                                radius = topRadius,
                            ),
                            radius = topRadius,
                            center = Offset(size.width * 0.14f, size.height * 0.08f),
                        )
                        val bottomRadius = size.maxDimension * 0.55f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(shisColors.auroraBottomGlow, Color.Transparent),
                                center = Offset(size.width * 0.88f, size.height * 0.85f),
                                radius = bottomRadius,
                            ),
                            radius = bottomRadius,
                            center = Offset(size.width * 0.88f, size.height * 0.85f),
                        )
                    }
                } else {
                    Modifier
                },
            ),
        content = content,
    )
}

/**
 * Compact circular Nova AI glowing N emblem for top bars, drawer headers, and AI message avatars.
 */
@Composable
fun ShisLogoAvatar(
    size: Dp = 36.dp,
    pulsing: Boolean = false,
    useHeroOrb: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val shisColors = LocalShisColors.current
    val perf = LocalPerformanceConfig.current
    val pulseScale = if (pulsing && perf.enableAvatarPulse) {
        val transition = rememberInfiniteTransition(label = "shis_avatar_pulse")
        val value by transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.07f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pulse_scale",
        )
        value
    } else {
        1f
    }

    val drawableId = if (useHeroOrb) {
        R.drawable.img_nova_hero_orb_1796690699480
    } else {
        R.drawable.img_nova_icon_fg_1796690700621
    }

    Box(
        modifier = modifier
            .size(size)
            .scale(pulseScale)
            .clip(CircleShape)
            .border(
                width = if (size >= 64.dp) 2.dp else 1.2.dp,
                brush = shisColors.accentBrush,
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(id = drawableId),
            contentDescription = stringResource(R.string.cd_shis_logo),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape),
        )
    }
}

/**
 * Large floating luminous Nova AI glowing N hero orb used in Splash, Welcome, and empty chat states.
 */
@Composable
fun ShisHeroLogoOrb(
    orbSize: Dp = 112.dp,
    modifier: Modifier = Modifier,
) {
    val shisColors = LocalShisColors.current
    val perf = LocalPerformanceConfig.current
    val glowAlpha: Float
    val floatOffset: Float
    if (perf.enableInfiniteOrbAnimations) {
        val transition = rememberInfiniteTransition(label = "hero_orb_glow")
        val animGlow by transition.animateFloat(
            initialValue = 0.28f,
            targetValue = 0.56f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "glow_alpha",
        )
        val animFloat by transition.animateFloat(
            initialValue = -3f,
            targetValue = 3f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "float_offset",
        )
        glowAlpha = animGlow
        floatOffset = animFloat
    } else {
        glowAlpha = 0.34f
        floatOffset = 0f
    }

    Box(
        modifier = modifier
            .size(orbSize + 36.dp)
            .offset(y = floatOffset.dp)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            shisColors.accentGradientStart.copy(alpha = glowAlpha),
                            shisColors.accentGradientEnd.copy(alpha = glowAlpha * 0.55f),
                            Color.Transparent,
                        ),
                    ),
                    radius = size.minDimension * 0.56f,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        ShisLogoAvatar(
            size = orbSize,
            useHeroOrb = true,
        )
    }
}

/**
 * Smooth animated 3-dot typing indicator displayed while Gemini thinks before streaming.
 */
@Composable
fun TypingIndicatorBubble(
    statusLabel: String,
    modifier: Modifier = Modifier,
) {
    val shisColors = LocalShisColors.current
    val perf = LocalPerformanceConfig.current
    val dotAlphas = if (perf.enableInfiniteOrbAnimations) {
        val transition = rememberInfiniteTransition(label = "typing_dots")
        val dot1 by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(540, delayMillis = 0, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "dot1",
        )
        val dot2 by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(540, delayMillis = 160, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "dot2",
        )
        val dot3 by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(540, delayMillis = 320, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "dot3",
        )
        listOf(dot1, dot2, dot3)
    } else {
        listOf(0.9f, 0.65f, 0.45f)
    }

    val bubbleShape = RoundedCornerShape(
        topStart = 6.dp,
        topEnd = 20.dp,
        bottomEnd = 20.dp,
        bottomStart = 20.dp,
    )

    Row(
        modifier = modifier.testTag("typing_indicator"),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ShisLogoAvatar(size = 30.dp, pulsing = true)

        Row(
            modifier = Modifier
                .clip(bubbleShape)
                .background(shisColors.aiBubbleBackground)
                .border(1.dp, shisColors.aiBubbleBorder, bubbleShape)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            dotAlphas.forEachIndexed { idx, alpha ->
                val yShift = if (perf.enableInfiniteOrbAnimations) -(alpha - 0.35f) * 4.5f else 0f
                val dotColor = when (idx) {
                    0 -> MaterialTheme.colorScheme.secondary
                    1 -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.tertiary
                }
                Box(
                    modifier = Modifier
                        .size(7.5.dp)
                        .offset(y = yShift.dp)
                        .clip(CircleShape)
                        .background(dotColor.copy(alpha = alpha)),
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = fontFamilyForText(statusLabel),
                    fontWeight = FontWeight.Medium,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Brief animated Nova AI launch splash screen featuring the glowing N emblem,
 * wordmark, and tagline.
 */
@Composable
fun NovaSplashOverlay(
    modifier: Modifier = Modifier,
) {
    val shisColors = LocalShisColors.current
    ShisAuroraBackground(modifier = modifier.testTag("nova_splash_screen")) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            ShisHeroLogoOrb(orbSize = 132.dp)
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                    brush = if (shisColors.isDark) {
                        Brush.linearGradient(
                            listOf(
                                Color.White,
                                MaterialTheme.colorScheme.secondary,
                                MaterialTheme.colorScheme.tertiary,
                            ),
                        )
                    } else {
                        shisColors.accentBrush
                    },
                ),
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.app_tagline),
                style = MaterialTheme.typography.titleSmall.copy(
                    letterSpacing = 0.4.sp,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(28.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}
