package com.bl4ckswordsman.nightjar.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.bl4ckswordsman.nightjar.R
import com.bl4ckswordsman.nightjar.ui.feedback.HapticEvent
import com.bl4ckswordsman.nightjar.ui.feedback.rememberNightjarHaptics
import com.bl4ckswordsman.nightjar.ui.feedback.sliderHapticFor
import com.bl4ckswordsman.nightjar.ui.theme.NightjarTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Material 3 Expressive Slide-to-Confirm Emergency Unlock Track.
 *
 * Features:
 * - Horizontal drag tracking with spring-physics snap-back if released early.
 * - Escalating haptic feedback at 25%, 50%, and 85%+ milestones.
 * - Dynamic color interpolation from surface variant to error container.
 * - Smooth container shape morphing.
 */
@Composable
fun EmergencyUnlockSlider(
    onConfirmUnlock: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberNightjarHaptics()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val dragOffset = remember { Animatable(0f) }
    var lastHapticMilestone by remember { mutableIntStateOf(0) }
    val currentOnConfirmUnlock by rememberUpdatedState(onConfirmUnlock)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
    ) {
        val maxPx = with(density) { (maxWidth - 56.dp).toPx() }.coerceAtLeast(1f)
        val fraction = (dragOffset.value / maxPx).coerceIn(0f, 1f)

        val containerColor by animateColorAsState(
            targetValue = androidx.compose.ui.graphics.lerp(
                MaterialTheme.colorScheme.surfaceVariant,
                MaterialTheme.colorScheme.errorContainer,
                fraction
            ),
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
            label = "slider_container_color"
        )

        val contentColor by animateColorAsState(
            targetValue = androidx.compose.ui.graphics.lerp(
                MaterialTheme.colorScheme.onSurfaceVariant,
                MaterialTheme.colorScheme.onErrorContainer,
                fraction
            ),
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
            label = "slider_content_color"
        )

        val thumbColor by animateColorAsState(
            targetValue = if (fraction > 0.5f) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.primary,
            label = "slider_thumb_color"
        )

        fun checkHapticMilestone(currentFraction: Float) {
            val (event, nextMilestone) = sliderHapticFor(currentFraction, lastHapticMilestone)
            lastHapticMilestone = nextMilestone
            if (event != null) {
                haptics.perform(event)
            }
        }

        Surface(
            shape = RoundedCornerShape(28.dp),
            color = containerColor,
            contentColor = contentColor,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(maxPx, isRtl) {
                        var currentDrag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = {
                                lastHapticMilestone = 0
                                currentDrag = dragOffset.value
                            },
                            onDragEnd = {
                                scope.launch {
                                    if (currentDrag >= maxPx * 0.85f) {
                                        haptics.perform(HapticEvent.SliderConfirmed)
                                        dragOffset.animateTo(
                                            targetValue = maxPx,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessHigh
                                            )
                                        )
                                        currentOnConfirmUnlock()
                                    } else {
                                        if (currentDrag > 0f) {
                                            haptics.perform(HapticEvent.SliderSnapBack)
                                        }
                                        dragOffset.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMedium
                                            )
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                if (currentDrag > 0f) {
                                    haptics.perform(HapticEvent.SliderSnapBack)
                                }
                                scope.launch {
                                    dragOffset.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    )
                                }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val directionalDelta = if (isRtl) -dragAmount else dragAmount
                                currentDrag = (currentDrag + directionalDelta).coerceIn(0f, maxPx)
                                val target = currentDrag
                                scope.launch {
                                    dragOffset.snapTo(target)
                                }
                                checkHapticMilestone(target / maxPx)
                            }
                        )
                    }
            ) {
                // Background progress fill trailing the thumb
                if (fraction > 0f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .fillMaxHeight()
                            .width(with(density) { (dragOffset.value + 56.dp.toPx()).toDp() })
                            .clip(RoundedCornerShape(28.dp))
                            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f))
                    )
                }

                // Label Text
                val showArrow = fraction <= 0.1f
                val labelText = if (!showArrow) {
                    stringResource(R.string.slider_release_to_cancel)
                } else {
                    stringResource(R.string.slider_slide_to_stop)
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 60.dp)
                ) {
                    Text(
                        text = labelText,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = contentColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (showArrow) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                // Drag Thumb Handle
                Surface(
                    shape = CircleShape,
                    color = thumbColor,
                    contentColor = if (fraction > 0.5f) MaterialTheme.colorScheme.onError
                    else MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(4.dp)
                        .offset { IntOffset(dragOffset.value.roundToInt(), 0) }
                        .size(48.dp)
                        .testTag(EMERGENCY_SLIDER_THUMB_TAG)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = if (fraction > 0.5f) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

internal const val EMERGENCY_SLIDER_THUMB_TAG = "emergency_slider_thumb"

@Preview
@Composable
private fun EmergencyUnlockSliderPreview() {
    NightjarTheme {
        EmergencyUnlockSlider(onConfirmUnlock = {}, onCancel = {})
    }
}
