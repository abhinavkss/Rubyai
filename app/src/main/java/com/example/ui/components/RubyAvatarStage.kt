package com.example.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.RubyEmotion
import com.example.ui.theme.LocalRubyAccents
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonRuby
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.RubyVoid
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Centerpiece animated holographic 3D female AI avatar surrounded by rotating
 * Jarvis-style orbital rings and a live circular voice waveform halo.
 */
@Composable
fun RubyAvatarStage(
    emotion: RubyEmotion,
    isListening: Boolean,
    isSpeaking: Boolean,
    audioLevel: Float,
    modifier: Modifier = Modifier,
    avatarDiameter: Dp = 216.dp,
    statusSubtitle: String? = null,
    showEmotionBadge: Boolean = true,
    onAvatarTap: (() -> Unit)? = null
) {
    val accents = LocalRubyAccents.current
    val effectiveEmotion = when {
        isListening -> RubyEmotion.LISTENING
        isSpeaking -> RubyEmotion.SPEAKING
        else -> emotion
    }

    val auraPrimary = when (effectiveEmotion) {
        RubyEmotion.HAPPY -> NeonRuby
        RubyEmotion.THINKING -> NeonViolet
        RubyEmotion.LISTENING -> NeonCyan
        RubyEmotion.SPEAKING -> accents.primaryGlow
        RubyEmotion.SURPRISED -> NeonCyan
        RubyEmotion.IDLE -> accents.primaryGlow
    }

    val auraSecondary = when (effectiveEmotion) {
        RubyEmotion.HAPPY -> Color(0xFFFF7AA2)
        RubyEmotion.THINKING -> Color(0xFF7C3AED)
        RubyEmotion.LISTENING -> NeonViolet
        RubyEmotion.SPEAKING -> NeonCyan
        RubyEmotion.SURPRISED -> NeonRuby
        RubyEmotion.IDLE -> accents.secondaryGlow
    }

    val infinite = rememberInfiniteTransition(label = "ruby_avatar_motion")
    val outerAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (effectiveEmotion == RubyEmotion.THINKING) 5500 else 16000,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "outer_ring_rotation"
    )
    val innerAngle by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isListening || isSpeaking) 4200 else 11000,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "inner_ring_rotation"
    )
    val breath by infinite.animateFloat(
        initialValue = 0.985f,
        targetValue = 1.025f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when {
                    isSpeaking -> 420
                    isListening -> 700
                    effectiveEmotion == RubyEmotion.THINKING -> 1200
                    else -> 2600
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath_scale"
    )
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "voice_wave_phase"
    )

    val reactiveLevel by animateFloatAsState(
        targetValue = when {
            isListening -> audioLevel.coerceIn(0.18f, 1f)
            isSpeaking -> 0.55f + 0.35f * sin(wavePhase * 2f).toFloat().coerceAtLeast(0f)
            effectiveEmotion == RubyEmotion.THINKING -> 0.25f
            else -> 0.08f
        },
        animationSpec = spring(stiffness = 380f, dampingRatio = 0.72f),
        label = "reactive_level"
    )

    val stageSize = avatarDiameter + 78.dp

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(stageSize)
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                auraPrimary.copy(alpha = 0.34f + reactiveLevel * 0.16f),
                                auraSecondary.copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = size.minDimension * 0.52f
                        )
                    )
                }
                .then(
                    if (onAvatarTap != null) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onAvatarTap
                        )
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            // Rotating Jarvis orbital arcs + circular audio-reactive waveform ticks
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerPt = Offset(size.width / 2f, size.height / 2f)
                val baseRadius = size.minDimension * 0.40f

                // Outer segmented telemetry ring
                rotate(degrees = outerAngle, pivot = centerPt) {
                    val arcSize = Size((baseRadius + 24f) * 2f, (baseRadius + 24f) * 2f)
                    val topLeft = Offset(centerPt.x - arcSize.width / 2f, centerPt.y - arcSize.height / 2f)
                    drawArc(
                        color = auraSecondary.copy(alpha = 0.65f),
                        startAngle = 0f,
                        sweepAngle = 72f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 3.2f, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = auraPrimary.copy(alpha = 0.85f),
                        startAngle = 110f,
                        sweepAngle = 92f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 4.2f, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = NeonCyan.copy(alpha = 0.55f),
                        startAngle = 240f,
                        sweepAngle = 55f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 2.6f, cap = StrokeCap.Round)
                    )
                }

                // Inner counter-rotating precision ring
                rotate(degrees = innerAngle, pivot = centerPt) {
                    val innerR = baseRadius + 9f
                    val arcSize = Size(innerR * 2f, innerR * 2f)
                    val topLeft = Offset(centerPt.x - innerR, centerPt.y - innerR)
                    drawArc(
                        color = auraPrimary.copy(alpha = 0.72f),
                        startAngle = 20f,
                        sweepAngle = 110f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 2.4f, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = NeonCyan.copy(alpha = 0.62f),
                        startAngle = 200f,
                        sweepAngle = 110f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 2.4f, cap = StrokeCap.Round)
                    )
                }

                // Audio-reactive circular equalizer spikes
                val spikeCount = 44
                val spikeStartR = baseRadius + 2f
                for (i in 0 until spikeCount) {
                    val theta = (i.toFloat() / spikeCount) * (2f * PI).toFloat()
                    val harmonic = 0.5f + 0.5f * sin(theta * 5f + wavePhase * (if (isSpeaking) 2.2f else 1.2f)).toFloat()
                    val spikeLength = (5f + 34f * reactiveLevel * harmonic)
                    val cosT = cos(theta)
                    val sinT = sin(theta)
                    val start = Offset(centerPt.x + cosT * spikeStartR, centerPt.y + sinT * spikeStartR)
                    val end = Offset(
                        centerPt.x + cosT * (spikeStartR + spikeLength),
                        centerPt.y + sinT * (spikeStartR + spikeLength)
                    )
                    val barColor = if (i % 3 == 0) NeonCyan else auraPrimary
                    drawLine(
                        color = barColor.copy(alpha = (0.35f + reactiveLevel * 0.60f).coerceIn(0f, 1f)),
                        start = start,
                        end = end,
                        strokeWidth = if (isListening || isSpeaking) 4.0f else 2.4f,
                        cap = StrokeCap.Round
                    )
                }
            }

            // Center glowing circular portrait with expression crossfade
            val portraitDrawable = when (effectiveEmotion) {
                RubyEmotion.HAPPY -> R.drawable.img_ruby_happy
                RubyEmotion.THINKING -> R.drawable.img_ruby_thinking
                RubyEmotion.SURPRISED -> R.drawable.img_ruby_surprised
                RubyEmotion.SPEAKING -> if (emotion == RubyEmotion.HAPPY) R.drawable.img_ruby_happy else R.drawable.img_ruby_idle
                RubyEmotion.LISTENING, RubyEmotion.IDLE -> R.drawable.img_ruby_idle
            }

            val inspectionMode = LocalInspectionMode.current
            Box(
                modifier = Modifier
                    .size(avatarDiameter)
                    .graphicsLayer {
                        val extraScale = if (isSpeaking || isListening) reactiveLevel * 0.03f else 0f
                        scaleX = breath + extraScale
                        scaleY = breath + extraScale
                    }
                    .clip(CircleShape)
                    .background(RubyVoid)
                    .border(
                        width = 2.dp,
                        brush = Brush.sweepGradient(
                            colors = listOf(auraPrimary, auraSecondary, NeonCyan, auraPrimary)
                        ),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Crossfade(
                    targetState = portraitDrawable,
                    animationSpec = tween(durationMillis = 360),
                    label = "ruby_expression_crossfade"
                ) { resId ->
                    val previewPainter = if (inspectionMode) painterResource(resId) else null
                    AsyncImage(
                        model = resId,
                        contentDescription = stringResource(R.string.ruby_avatar_description),
                        placeholder = previewPainter,
                        error = previewPainter,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }

                // Subtle bottom radial vignette to blend avatar seamlessly into obsidian HUD
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Transparent,
                                    RubyVoid.copy(alpha = 0.42f)
                                )
                            )
                        )
                )

                // Voice luminance ring pulse over lower rim when speaking/listening
                if (isSpeaking || isListening) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.Transparent,
                                        (if (isListening) NeonCyan else auraPrimary).copy(alpha = 0.24f * reactiveLevel)
                                    )
                                )
                            )
                    )
                }
            }
        }

        if (showEmotionBadge) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f))
                    .border(
                        width = 1.dp,
                        color = auraPrimary.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(50)
                    )
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            when (effectiveEmotion) {
                                RubyEmotion.IDLE -> NeonEmerald
                                RubyEmotion.LISTENING -> NeonCyan
                                RubyEmotion.SPEAKING -> auraPrimary
                                RubyEmotion.THINKING -> NeonViolet
                                RubyEmotion.HAPPY -> NeonRuby
                                RubyEmotion.SURPRISED -> NeonCyan
                            }
                        )
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = (statusSubtitle ?: effectiveEmotion.label).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
