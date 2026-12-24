package com.stridecircuit.paceplot.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Press-and-hold safety action button (used for "Hold to Finish" mid-run and "Hold for SOS"
 * in SafeGuard) with a smooth animated progress fill and haptic feedback so wet fingers or
 * accidental taps never trigger destructive actions.
 */
@Composable
fun HoldActionButton(
    label: String,
    holdingLabel: String = "Keep Holding...",
    icon: ImageVector,
    containerColor: Color,
    fillColor: Color = Color.White.copy(alpha = 0.28f),
    contentColor: Color = Color.White,
    holdDurationMs: Int = 950,
    onHoldComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .pointerInput(holdDurationMs) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val animJob = scope.launch {
                        progress.snapTo(0f)
                        progress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = holdDurationMs, easing = LinearEasing)
                        )
                        if (progress.value >= 0.99f) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onHoldComplete()
                            progress.snapTo(0f)
                        }
                    }
                    waitForUpOrCancellation()
                    if (animJob.isActive) {
                        animJob.cancel()
                    }
                    scope.launch {
                        progress.animateTo(0f, animationSpec = tween(durationMillis = 160))
                    }
                }
            }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Animated Hold Progress Fill
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxSize(fraction = progress.value.coerceIn(0f, 1f))
                    .background(fillColor)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Icon(icon, contentDescription = null, tint = contentColor)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (progress.value > 0.08f) holdingLabel else label,
                    style = MaterialTheme.typography.labelLarge,
                    color = contentColor,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}
