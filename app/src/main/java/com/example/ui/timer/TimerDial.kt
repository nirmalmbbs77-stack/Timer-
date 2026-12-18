package com.example.ui.timer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import java.text.DateFormat
import java.util.Date
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun TimerDial(
    state: TimerUiState,
    onOpenKeypad: () -> Unit,
    onAdjustMinutes: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val colorScheme = MaterialTheme.colorScheme

    val animatedProgress by animateFloatAsState(
        targetValue = when (state.status) {
            TimerStatus.IDLE -> if (state.configuredDurationMillis > 0L) 1f else 0f
            TimerStatus.FINISHED -> 0f
            else -> state.progress
        },
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "timerProgress"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "alarmPulse")
    val pulseFraction by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseFraction"
    )

    val activeArcColor by animateColorAsState(
        targetValue = when (state.status) {
            TimerStatus.IDLE -> colorScheme.primary.copy(alpha = 0.72f)
            TimerStatus.RUNNING -> colorScheme.primary
            TimerStatus.PAUSED -> colorScheme.secondary
            TimerStatus.FINISHED -> colorScheme.tertiary
        },
        animationSpec = tween(240),
        label = "arcColor"
    )

    val trackColor = colorScheme.surfaceVariant.copy(alpha = 0.55f)
    val tickInactiveColor = colorScheme.outlineVariant.copy(alpha = 0.5f)
    val tickActiveColor = activeArcColor.copy(alpha = 0.85f)
    val glowBaseColor = if (state.status == TimerStatus.FINISHED) {
        colorScheme.tertiary.copy(alpha = 0.22f * pulseFraction)
    } else if (state.status == TimerStatus.RUNNING) {
        colorScheme.primary.copy(alpha = 0.14f)
    } else {
        colorScheme.primary.copy(alpha = 0.06f)
    }

    val formattedTime = remember(state.status, state.remainingMillis, state.configuredDurationMillis) {
        when (state.status) {
            TimerStatus.IDLE -> formatExactDuration(state.configuredDurationMillis)
            TimerStatus.FINISHED -> formatExactDuration(0L)
            else -> formatDurationDisplay(state.remainingMillis)
        }
    }

    val endsAtText = remember(state.estimatedEndTimeMillis) {
        state.estimatedEndTimeMillis?.let { endMillis ->
            DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(endMillis))
        }
    }

    Box(
        modifier = modifier.aspectRatio(1f),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minSide = size.minDimension
            val center = Offset(size.width / 2f, size.height / 2f)
            val strokeWidth = (minSide * 0.048f).coerceIn(10.dp.toPx(), 18.dp.toPx())
            val outerRingRadius = (minSide / 2f) - strokeWidth * 1.4f
            val tickOuterRadius = outerRingRadius + strokeWidth * 0.95f

            // Ambient radial glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowBaseColor, Color.Transparent),
                    center = center,
                    radius = minSide * 0.5f
                ),
                center = center,
                radius = minSide * 0.5f
            )

            // Precision 60-tick perimeter scale
            val totalTicks = 60
            for (i in 0 until totalTicks) {
                val fraction = i.toFloat() / totalTicks.toFloat()
                val angleRad = (-90.0 + fraction * 360.0) * (PI / 180.0)
                val isMajor = i % 5 == 0
                val tickLength = if (isMajor) 7.dp.toPx() else 3.5.dp.toPx()
                val startR = tickOuterRadius - tickLength
                val endR = tickOuterRadius

                val start = Offset(
                    x = center.x + (startR * cos(angleRad)).toFloat(),
                    y = center.y + (startR * sin(angleRad)).toFloat()
                )
                val end = Offset(
                    x = center.x + (endR * cos(angleRad)).toFloat(),
                    y = center.y + (endR * sin(angleRad)).toFloat()
                )

                val isLit = if (state.status == TimerStatus.FINISHED) {
                    pulseFraction > 0.55f
                } else {
                    fraction <= animatedProgress && animatedProgress > 0f
                }

                drawLine(
                    color = if (isLit) tickActiveColor else tickInactiveColor,
                    start = start,
                    end = end,
                    strokeWidth = if (isMajor) 2.2.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Track circle
            val arcTopLeft = Offset(center.x - outerRingRadius, center.y - outerRingRadius)
            val arcSize = Size(outerRingRadius * 2f, outerRingRadius * 2f)

            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            if (state.status == TimerStatus.FINISHED) {
                drawArc(
                    color = colorScheme.tertiary.copy(alpha = pulseFraction),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            } else if (animatedProgress > 0f) {
                val sweep = 360f * animatedProgress
                drawArc(
                    color = activeArcColor,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )

                // Subtle glowing tip dot on the leading edge while running/paused
                if (state.status == TimerStatus.RUNNING || state.status == TimerStatus.PAUSED) {
                    val tipAngleRad = (-90f + sweep) * (PI / 180.0)
                    val tipCenter = Offset(
                        x = center.x + (outerRingRadius * cos(tipAngleRad)).toFloat(),
                        y = center.y + (outerRingRadius * sin(tipAngleRad)).toFloat()
                    )
                    drawCircle(
                        color = colorScheme.surface,
                        radius = strokeWidth * 0.34f,
                        center = tipCenter
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            StatusPill(status = state.status)

            Spacer(modifier = Modifier.height(10.dp))

            val editDescription = stringResource(R.string.cd_edit_time)
            val interactionSource = remember { MutableInteractionSource() }
            val displayStyle = if (formattedTime.length > 5) {
                MaterialTheme.typography.displayMedium.copy(fontSize = 42.sp)
            } else {
                MaterialTheme.typography.displayLarge.copy(fontSize = 54.sp)
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .then(
                        if (state.status == TimerStatus.IDLE) {
                            Modifier
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = ripple(),
                                    role = Role.Button,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenKeypad()
                                    }
                                )
                                .semantics { contentDescription = editDescription }
                                .testTag("timer_display_button")
                        } else {
                            Modifier.testTag("timer_display_text")
                        }
                    )
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = formattedTime,
                    style = displayStyle,
                    color = if (state.status == TimerStatus.FINISHED) {
                        colorScheme.tertiary
                    } else {
                        colorScheme.onSurface
                    },
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (state.status == TimerStatus.IDLE) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onAdjustMinutes(-1)
                        },
                        enabled = state.configuredDurationMillis >= 60_000L,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier.testTag("decrease_minute_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = stringResource(R.string.cd_decrease_minute),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenKeypad()
                        },
                        shape = CircleShape,
                        color = colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.testTag("dial_edit_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Edit",
                                style = MaterialTheme.typography.labelLarge,
                                color = colorScheme.onSecondaryContainer
                            )
                        }
                    }

                    FilledTonalIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onAdjustMinutes(1)
                        },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier.testTag("increase_minute_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_increase_minute),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            } else {
                AnimatedVisibility(
                    visible = endsAtText != null && state.status == TimerStatus.RUNNING,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.ends_at_format, endsAtText ?: ""),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPill(status: TimerStatus) {
    val colorScheme = MaterialTheme.colorScheme
    val (label, containerColor, contentColor, icon) = when (status) {
        TimerStatus.IDLE -> Quadruple(
            stringResource(R.string.status_ready),
            colorScheme.surfaceVariant.copy(alpha = 0.7f),
            colorScheme.onSurfaceVariant,
            Icons.Rounded.Schedule
        )
        TimerStatus.RUNNING -> Quadruple(
            stringResource(R.string.status_running),
            colorScheme.primaryContainer,
            colorScheme.onPrimaryContainer,
            Icons.Rounded.PlayArrow
        )
        TimerStatus.PAUSED -> Quadruple(
            stringResource(R.string.status_paused),
            colorScheme.secondaryContainer,
            colorScheme.onSecondaryContainer,
            Icons.Rounded.Pause
        )
        TimerStatus.FINISHED -> Quadruple(
            stringResource(R.string.status_finished),
            colorScheme.tertiaryContainer,
            colorScheme.onTertiaryContainer,
            Icons.Rounded.NotificationsActive
        )
    }

    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = CircleShape
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)
