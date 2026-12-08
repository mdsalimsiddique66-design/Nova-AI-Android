package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.viewmodel.LivePhase
import com.example.util.LocalPerformanceConfig
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Voice-reactive futuristic Nova Live orb rendered on a single Compose [Canvas].
 * Uses lightweight radial gradients and smoothly interpolated amplitude rings for 60fps
 * performance on entry/mid-range Android 14 devices.
 */
@Composable
fun NovaLiveOrb(
    phase: LivePhase,
    amplitude: Float,
    contentDesc: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 216.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val primaryTarget = when (phase) {
        LivePhase.LISTENING -> scheme.secondary
        LivePhase.SPEAKING -> scheme.primary
        LivePhase.THINKING, LivePhase.RECONNECTING -> scheme.tertiary
        LivePhase.INTERRUPTED -> scheme.secondary
        LivePhase.MUTED -> scheme.outline
        LivePhase.ERROR -> scheme.error
        LivePhase.IDLE -> scheme.primary
    }
    val secondaryTarget = when (phase) {
        LivePhase.LISTENING -> scheme.primary
        LivePhase.SPEAKING -> scheme.secondary
        LivePhase.THINKING, LivePhase.RECONNECTING -> scheme.primary
        LivePhase.INTERRUPTED -> scheme.tertiary
        LivePhase.MUTED -> scheme.surfaceVariant
        LivePhase.ERROR -> scheme.errorContainer
        LivePhase.IDLE -> scheme.secondary
    }

    val perf = LocalPerformanceConfig.current
    val coreColor by animateColorAsState(primaryTarget, tween(if (perf.enableLiveOrbWaveRings) 360 else 180), label = "orbCore")
    val rimColor by animateColorAsState(secondaryTarget, tween(if (perf.enableLiveOrbWaveRings) 360 else 180), label = "orbRim")
    val smoothAmp by animateFloatAsState(
        targetValue = amplitude.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = if (perf.enableLiveOrbWaveRings) 90 else 140),
        label = "orbAmp",
    )

    val breathe: Float
    val sweepAngle: Float
    if (perf.enableLiveOrbWaveRings) {
        val infinite = rememberInfiniteTransition(label = "novaLiveOrb")
        val animBreathe by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = when (phase) {
                        LivePhase.SPEAKING -> 1100
                        LivePhase.LISTENING -> 1400
                        LivePhase.THINKING, LivePhase.RECONNECTING -> 950
                        else -> 2400
                    },
                    easing = FastOutSlowInEasing,
                ),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "breathe",
        )
        val animSweep by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (phase == LivePhase.THINKING || phase == LivePhase.RECONNECTING) 2200 else 7200,
                    easing = LinearEasing,
                ),
                repeatMode = RepeatMode.Restart,
            ),
            label = "sweep",
        )
        breathe = animBreathe
        sweepAngle = animSweep
    } else {
        breathe = 0.45f
        sweepAngle = 45f
    }

    val centerIcon = when (phase) {
        LivePhase.LISTENING -> Icons.Rounded.GraphicEq
        LivePhase.SPEAKING -> Icons.AutoMirrored.Rounded.VolumeUp
        LivePhase.THINKING -> Icons.Rounded.AutoAwesome
        LivePhase.RECONNECTING -> Icons.Rounded.Sync
        LivePhase.INTERRUPTED -> Icons.Rounded.Mic
        LivePhase.MUTED -> Icons.Rounded.MicOff
        LivePhase.ERROR -> Icons.Rounded.ErrorOutline
        LivePhase.IDLE -> Icons.Rounded.Mic
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .semantics { contentDescription = contentDesc }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .testTag("nova_live_orb_button"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = minOf(this.size.width, this.size.height)
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val isActiveMotion = phase == LivePhase.LISTENING || phase == LivePhase.SPEAKING || phase == LivePhase.INTERRUPTED
            val energy = if (isActiveMotion) {
                (0.22f + smoothAmp * 0.78f + breathe * 0.18f).coerceAtMost(1.15f)
            } else {
                0.15f + breathe * 0.16f
            }

            // Soft outer aura
            val auraRadius = minDim * (0.42f + energy * 0.08f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        coreColor.copy(alpha = if (phase == LivePhase.MUTED) 0.14f else 0.34f),
                        rimColor.copy(alpha = if (phase == LivePhase.MUTED) 0.05f else 0.12f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = auraRadius,
                ),
                radius = auraRadius,
                center = center,
            )

            // 2 expanding reactive wave rings when listening or speaking (skipped in Low mode)
            if (perf.enableLiveOrbWaveRings &&
                (phase == LivePhase.LISTENING || phase == LivePhase.SPEAKING || phase == LivePhase.INTERRUPTED)
            ) {
                val ring1 = minDim * (0.31f + breathe * 0.09f + smoothAmp * 0.07f)
                val ring2 = minDim * (0.35f + ((breathe + 0.5f) % 1f) * 0.10f + smoothAmp * 0.05f)
                drawCircle(
                    color = coreColor.copy(alpha = (0.42f - breathe * 0.28f).coerceAtLeast(0.06f)),
                    radius = ring1,
                    center = center,
                    style = Stroke(width = 2.5f + smoothAmp * 3f),
                )
                drawCircle(
                    color = rimColor.copy(alpha = (0.30f - ((breathe + 0.5f) % 1f) * 0.22f).coerceAtLeast(0.04f)),
                    radius = ring2,
                    center = center,
                    style = Stroke(width = 1.8f),
                )
            }

            // Rotating iridescent orbital arc
            val coreRadius = minDim * (0.27f + energy * 0.035f)
            rotate(degrees = sweepAngle, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            rimColor.copy(alpha = 0.75f),
                            coreColor.copy(alpha = 0.95f),
                            Color.Transparent,
                        ),
                        center = center,
                    ),
                    radius = coreRadius + 7.dp.toPx(),
                    center = center,
                    style = Stroke(width = if (phase == LivePhase.THINKING || phase == LivePhase.RECONNECTING) 4.dp.toPx() else 2.2.dp.toPx()),
                )
            }

            // Luminous inner sphere
            val rad = sweepAngle * (PI / 180.0)
            val specularOffset = Offset(
                x = center.x + (cos(rad) * coreRadius * 0.26f).toFloat(),
                y = center.y + (sin(rad) * coreRadius * 0.26f).toFloat(),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (phase == LivePhase.MUTED) 0.22f else 0.55f),
                        coreColor.copy(alpha = if (phase == LivePhase.MUTED) 0.45f else 0.95f),
                        rimColor.copy(alpha = if (phase == LivePhase.MUTED) 0.35f else 0.88f),
                    ),
                    center = specularOffset,
                    radius = coreRadius * 1.15f,
                ),
                radius = coreRadius,
                center = center,
            )

            // Crisp specular edge highlight
            drawCircle(
                color = Color.White.copy(alpha = if (phase == LivePhase.MUTED) 0.14f else 0.32f),
                radius = coreRadius,
                center = center,
                style = Stroke(width = 1.2.dp.toPx()),
            )
        }

        Icon(
            imageVector = centerIcon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(38.dp),
        )
    }
}
