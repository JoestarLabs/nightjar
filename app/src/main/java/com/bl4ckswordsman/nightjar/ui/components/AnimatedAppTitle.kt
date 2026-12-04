@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.bl4ckswordsman.nightjar.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import com.bl4ckswordsman.nightjar.R
import com.bl4ckswordsman.nightjar.ui.feedback.HapticEvent
import com.bl4ckswordsman.nightjar.ui.feedback.rememberNightjarHaptics
import com.bl4ckswordsman.nightjar.ui.feedback.titleStretchHapticFor
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Expressive Material 3 Title component that performs a stretchy width & weight
 * variable font animation on entry. Pressing, holding, or dragging the title dynamically
 * stretches its width and weight with native haptic feedback.
 */
@Composable
fun AnimatedAppTitle(
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberNightjarHaptics()

    // ── Title stretch/weight animatables ───────────────────────────────────────
    val titleWidth = remember { Animatable(25f) }
    val titleWeight = remember { Animatable(100f) }

    suspend fun animateTitle() {
        coroutineScope {
            launch { titleWidth.snapTo(25f) }
            launch { titleWeight.snapTo(100f) }
        }
        coroutineScope {
            launch {
                titleWidth.animateTo(
                    targetValue = 120f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessLow,
                    )
                )
            }
            launch {
                titleWeight.animateTo(
                    targetValue = 800f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessLow,
                    )
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        animateTitle()
    }

    val animatedTitleFontFamily = remember(titleWidth.value, titleWeight.value) {
        FontFamily(
            Font(
                resId = R.font.google_sans_flex,
                variationSettings = FontVariation.Settings(
                    FontVariation.width(titleWidth.value.coerceIn(25f, 150f)),
                    FontVariation.weight(titleWeight.value.coerceIn(1f, 1000f).toInt())
                )
            )
        )
    }

    var dragWidth by remember { mutableFloatStateOf(120f) }
    var hitStretchLimit by remember { mutableStateOf(false) }
    val draggableState = rememberDraggableState { delta ->
        val newVal = (dragWidth + delta * 0.5f).coerceIn(25f, 150f)
        val result = titleStretchHapticFor(
            prevWidth = dragWidth,
            nextWidth = newVal,
            hitLimit = hitStretchLimit,
        )
        hitStretchLimit = result.hitLimit
        if (result.event != null) {
            haptics.perform(result.event)
        }
        dragWidth = newVal
        scope.launch {
            titleWidth.snapTo(newVal)
        }
    }

    Text(
        text = stringResource(R.string.app_name),
        style = MaterialTheme.typography.headlineMedium.copy(
            fontFamily = animatedTitleFontFamily
        ),
        modifier = modifier
            .draggable(
                orientation = Orientation.Horizontal,
                state = draggableState,
                onDragStarted = {
                    dragWidth = titleWidth.value
                    hitStretchLimit = false
                },
                onDragStopped = {
                    haptics.perform(HapticEvent.TitleRelease)
                    scope.launch {
                        titleWidth.animateTo(
                            targetValue = 120f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioHighBouncy,
                                stiffness = 600f,
                            )
                        )
                    }
                }
            )
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val pointerId = down.id
                        var didPressSquish = false

                        val pressJob = scope.launch {
                            delay(60) // delay animation start to differentiate from swift swipe gestures
                            didPressSquish = true
                            haptics.perform(HapticEvent.TitlePress)
                            launch {
                                titleWidth.animateTo(
                                    targetValue = 70f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                            launch {
                                titleWeight.animateTo(
                                    targetValue = 1000f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                            delay(340) // 400ms total sustained hold
                            haptics.perform(HapticEvent.TitleHold)
                        }

                        var isDrag = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Final)
                            val change = event.changes.firstOrNull { it.id == pointerId }
                            if (change == null || !change.pressed) {
                                break
                            }
                            if (change.isConsumed) {
                                isDrag = true
                                break
                            }
                        }

                        pressJob.cancel()

                        if (isDrag) {
                            scope.launch {
                                titleWeight.animateTo(
                                    targetValue = 800f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioHighBouncy,
                                        stiffness = 600f,
                                    )
                                )
                            }
                        } else {
                            if (didPressSquish) {
                                haptics.perform(HapticEvent.TitleRelease)
                            }
                            scope.launch {
                                titleWidth.animateTo(
                                    targetValue = 120f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioHighBouncy,
                                        stiffness = 800f,
                                    )
                                )
                            }
                            scope.launch {
                                titleWeight.animateTo(
                                    targetValue = 800f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioHighBouncy,
                                        stiffness = 800f,
                                    )
                                )
                            }
                        }
                    }
                }
            }
    )
}
