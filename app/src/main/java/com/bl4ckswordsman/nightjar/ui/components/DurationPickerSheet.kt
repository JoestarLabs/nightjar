@file:OptIn(ExperimentalMaterial3Api::class)

package com.bl4ckswordsman.nightjar.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bl4ckswordsman.nightjar.R
import com.bl4ckswordsman.nightjar.ui.feedback.HapticEvent
import com.bl4ckswordsman.nightjar.ui.feedback.NightjarHaptics
import com.bl4ckswordsman.nightjar.ui.feedback.rememberNightjarHaptics
import java.util.Locale

/**
 * Playful, Material 3 Expressive Modal Bottom Sheet that allows parents to easily
 * and accurately input custom hours, minutes, and seconds for the lock timer.
 */
@Composable
fun DurationPickerSheet(
    initialSeconds: Long,
    onDismissRequest: () -> Unit,
    onConfirm: (Long) -> Unit,
    maxSeconds: Long = 7200L // 2 hours
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

    val maxHours = (maxSeconds / 3600L).toInt().coerceAtLeast(0)
    var hours by rememberSaveable { mutableIntStateOf((initialSeconds / 3600).toInt().coerceIn(0, maxHours)) }
    var minutes by rememberSaveable {
        mutableIntStateOf(
            ((initialSeconds % 3600) / 60).toInt().coerceIn(0, 59)
        )
    }
    var seconds by rememberSaveable { mutableIntStateOf((initialSeconds % 60).toInt().coerceIn(0, 59)) }

    val haptics = rememberNightjarHaptics()

    fun clampToMax(): Boolean {
        val total = hours * 3600L + minutes * 60L + seconds
        if (total > maxSeconds) {
            hours = (maxSeconds / 3600).toInt()
            minutes = ((maxSeconds % 3600) / 60).toInt()
            seconds = (maxSeconds % 60).toInt()
            return true
        }
        return false
    }

    fun addSeconds(amount: Long) {
        val currentTotal = hours * 3600L + minutes * 60L + seconds
        if (currentTotal >= maxSeconds && amount > 0L) {
            haptics.perform(HapticEvent.LimitReached)
            return
        }
        haptics.perform(HapticEvent.QuickAdd)
        val newTotal = (currentTotal + amount).coerceIn(0L, maxSeconds)
        hours = (newTotal / 3600).toInt()
        minutes = ((newTotal % 3600) / 60).toInt()
        seconds = (newTotal % 60).toInt()
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp, top = 8.dp)
        ) {
            Text(
                text = stringResource(R.string.duration_picker_title),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 20.dp)
            )

            // Hour : Minute : Second selectors in a card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp)
                ) {
                    UnitColumn(
                        value = hours,
                        label = stringResource(R.string.duration_picker_hours),
                        onValueChange = {
                            hours = it
                            clampToMax()
                        },
                        onStepClampCheck = { clampToMax() },
                        haptics = haptics,
                        max = maxHours
                    )

                    Text(
                        text = ":",
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontWeight = FontWeight.Light
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 24.dp)
                    )

                    UnitColumn(
                        value = minutes,
                        label = stringResource(R.string.duration_picker_minutes),
                        onValueChange = {
                            minutes = it
                            clampToMax()
                        },
                        onStepClampCheck = { clampToMax() },
                        haptics = haptics,
                        max = 59
                    )

                    Text(
                        text = ":",
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontWeight = FontWeight.Light
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 24.dp)
                    )

                    UnitColumn(
                        value = seconds,
                        label = stringResource(R.string.duration_picker_seconds),
                        onValueChange = {
                            seconds = it
                            clampToMax()
                        },
                        onStepClampCheck = { clampToMax() },
                        haptics = haptics,
                        max = 59
                    )
                }
            }

            // Playful Quick add shortcuts
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 28.dp)
            ) {
                PlayfulShortcutButton(
                    text = stringResource(R.string.duration_picker_add_1m),
                    onClick = { addSeconds(60L) }
                )
                PlayfulShortcutButton(
                    text = stringResource(R.string.duration_picker_add_5m),
                    onClick = { addSeconds(300L) }
                )
                PlayfulShortcutButton(
                    text = stringResource(R.string.duration_picker_add_15m),
                    onClick = { addSeconds(900L) }
                )
                PlayfulShortcutButton(
                    text = stringResource(R.string.duration_picker_add_30m),
                    onClick = { addSeconds(1800L) }
                )
                PlayfulShortcutButton(
                    text = stringResource(R.string.duration_picker_clear),
                    onClick = {
                        haptics.perform(HapticEvent.QuickAdd)
                        hours = 0
                        minutes = 0
                        seconds = 0
                    }
                )
            }

            val totalSeconds = hours * 3600L + minutes * 60L + seconds

            // Confirm & Cancel Buttons
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(
                    onClick = onDismissRequest,
                    shapes = ButtonDefaults.shapes(
                        shape = CircleShape,
                        pressedShape = RoundedCornerShape(percent = 18)
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(android.R.string.cancel),
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Button(
                    onClick = {
                        haptics.perform(HapticEvent.ValueConfirmed)
                        onConfirm(totalSeconds.coerceIn(0L, maxSeconds))
                    },
                    enabled = totalSeconds > 0L,
                    shapes = ButtonDefaults.shapes(
                        shape = CircleShape,
                        pressedShape = RoundedCornerShape(percent = 18)
                    ),
                    modifier = Modifier.weight(1.5f)
                ) {
                    Text(
                        text = stringResource(R.string.duration_picker_set),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun UnitColumn(
    value: Int,
    label: String,
    onValueChange: (Int) -> Unit,
    onStepClampCheck: () -> Boolean,
    haptics: NightjarHaptics,
    max: Int
) {
    var textValue by remember { mutableStateOf(String.format(Locale.US, "%02d", value)) }
    var isFocused by remember { mutableStateOf(false) }

    // Sync textValue with value when value changes externally (e.g. arrow keys, shortcuts)
    LaunchedEffect(value) {
        val parsed = textValue.toIntOrNull() ?: 0
        if (parsed != value) {
            textValue = String.format(Locale.US, "%02d", value)
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(76.dp)
    ) {
        IconButton(
            onClick = {
                if (value >= max) {
                    haptics.perform(HapticEvent.LimitReached)
                } else {
                    onValueChange(value + 1)
                    val clamped = onStepClampCheck()
                    haptics.perform(if (clamped) HapticEvent.LimitReached else HapticEvent.StepperTick)
                }
            },
            shapes = IconButtonDefaults.shapes(
                shape = CircleShape,
                pressedShape = RoundedCornerShape(percent = 18)
            ),
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = stringResource(R.string.duration_picker_increment_cd, label),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
        }

        BasicTextField(
            value = textValue,
            onValueChange = { newValue ->
                val filtered = newValue.filter { it in '0'..'9' }.take(2)
                textValue = filtered
                val parsed = filtered.toIntOrNull()
                if (parsed != null) {
                    onValueChange(parsed.coerceIn(0, max))
                } else {
                    onValueChange(0)
                }
            },
            textStyle = MaterialTheme.typography.displaySmall.copy(
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            maxLines = 1,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            decorationBox = { innerTextField ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    innerTextField()
                }
            },
            modifier = Modifier
                .size(width = 76.dp, height = 56.dp)
                .onFocusChanged { focusState ->
                    isFocused = focusState.isFocused
                    if (!focusState.isFocused) {
                        textValue = String.format(Locale.US, "%02d", value)
                    }
                }
                .border(
                    width = 1.dp,
                    color = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(16.dp)
                )
                .background(
                    color = if (isFocused) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(16.dp)
                )
        )

        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp)
        )

        IconButton(
            onClick = {
                if (value <= 0) {
                    haptics.perform(HapticEvent.LimitReached)
                } else {
                    haptics.perform(HapticEvent.StepperTick)
                    onValueChange(value - 1)
                }
            },
            shapes = IconButtonDefaults.shapes(
                shape = CircleShape,
                pressedShape = RoundedCornerShape(percent = 18)
            ),
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(R.string.duration_picker_decrement_cd, label),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun PlayfulShortcutButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.85f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "btn_scale"
    )

    val cornerPercent by animateIntAsState(
        targetValue = if (isPressed) 18 else 50,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "btn_shortcut_corners"
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(percent = cornerPercent),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
