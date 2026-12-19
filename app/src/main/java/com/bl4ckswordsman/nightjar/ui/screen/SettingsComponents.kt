package com.bl4ckswordsman.nightjar.ui.screen

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bl4ckswordsman.nightjar.R
import com.bl4ckswordsman.nightjar.ui.feedback.HapticEvent
import com.bl4ckswordsman.nightjar.ui.feedback.rememberNightjarHaptics

/**
 * Container layout applying rounded corners and spacing to a column of card items.
 */
@Composable
internal fun RoundedCardContainer(
    modifier: Modifier = Modifier,
    spacing: Dp = 2.dp,
    cornerRadius: Dp = 20.dp,
    containerColor: Color = Color.Transparent,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(containerColor),
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content
    )
}

/**
 * Header label for sections in the settings list.
 */
@Composable
internal fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

/**
 * Unified Material 3 [ListItem] wrapper for all settings rows, ensuring consistent surface colors
 * and uniform vertical centering of leading and trailing content regardless of line count.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SettingsListItem(
    title: String,
    leadingIcon: ImageVector,
    modifier: Modifier = Modifier,
    leadingIconTint: Color = MaterialTheme.colorScheme.primary,
    supportingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    ListItem(
        supportingContent = supportingContent,
        leadingContent = {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = leadingIconTint,
            )
        },
        trailingContent = trailingContent,
        colors = ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceBright
        ),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(title)
    }
}

/**
 * Standard clickable (or informational) settings row built on [SettingsListItem].
 */
@Composable
internal fun SettingsActionRow(
    title: String,
    description: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    trailingIcon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
) {
    SettingsListItem(
        title = title,
        leadingIcon = icon,
        supportingContent = { Text(description) },
        trailingContent = trailingIcon?.let {
            {
                Icon(
                    imageVector = it,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        modifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier,
    )
}

/**
 * Full-row toggleable setting item with synchronized switch thumb press feedback and Switch semantics.
 */
@Composable
internal fun SettingsToggleRow(
    title: String,
    description: String,
    icon: ImageVector,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val haptics = rememberNightjarHaptics()
    SettingsListItem(
        title = title,
        leadingIcon = icon,
        supportingContent = { Text(description) },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = null,
                interactionSource = interactionSource,
                enabled = enabled,
            )
        },
        modifier = modifier.toggleable(
            value = checked,
            interactionSource = interactionSource,
            indication = ripple(),
            enabled = enabled,
            role = Role.Switch,
            onValueChange = { newValue ->
                haptics.perform(if (newValue) HapticEvent.ToggleOn else HapticEvent.ToggleOff)
                onCheckedChange(newValue)
            }
        )
    )
}

/**
 * Setting row displaying permission status (active/inactive) and optional click action.
 */
@Composable
internal fun SettingsPermissionRow(
    title: String,
    description: String,
    statusText: String,
    icon: ImageVector,
    granted: Boolean,
    clickableWhenGranted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val statusColor = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    SettingsListItem(
        title = title,
        leadingIcon = icon,
        leadingIconTint = statusColor,
        supportingContent = {
            Column {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = statusColor,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        trailingContent = {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                contentDescription = null,
                tint = statusColor,
            )
        },
        modifier = modifier.clickable(enabled = clickableWhenGranted || !granted, onClick = onClick)
    )
}

/**
 * Expressive pill button paired with a [DropdownMenu] for settings selection rows.
 */
@Composable
internal fun SettingsDropdownPill(
    label: String,
    expanded: Boolean,
    enabled: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    menuContent: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val cornerPercent by animateIntAsState(
        targetValue = if (isPressed) 18 else 50,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "dropdown_pill_corners"
    )

    Box {
        Surface(
            onClick = { if (enabled) onExpandedChange(true) },
            enabled = enabled,
            interactionSource = interactionSource,
            shape = RoundedCornerShape(percent = cornerPercent),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) }
        ) {
            menuContent()
        }
    }
}

/**
 * Dialog for editing the four quick-select preset durations (in minutes, 1..120).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CustomPresetsDialog(
    currentPresets: List<Long>,
    onSave: (List<Long>) -> Unit,
    onDismiss: () -> Unit,
) {
    var preset1 by rememberSaveable { mutableStateOf(if (currentPresets.isNotEmpty()) (currentPresets[0] / 60).toString() else "5") }
    var preset2 by rememberSaveable { mutableStateOf(if (currentPresets.size > 1) (currentPresets[1] / 60).toString() else "15") }
    var preset3 by rememberSaveable { mutableStateOf(if (currentPresets.size > 2) (currentPresets[2] / 60).toString() else "30") }
    var preset4 by rememberSaveable { mutableStateOf(if (currentPresets.size > 3) (currentPresets[3] / 60).toString() else "60") }

    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    val invalidInputStr = stringResource(R.string.dialog_invalid_input)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.dialog_presets_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.dialog_presets_help),
                    style = MaterialTheme.typography.bodyMedium
                )

                listOf(
                    Triple("#1", preset1, { v: String -> preset1 = v }),
                    Triple("#2", preset2, { v: String -> preset2 = v }),
                    Triple("#3", preset3, { v: String -> preset3 = v }),
                    Triple("#4", preset4, { v: String -> preset4 = v }),
                ).forEach { (fieldLabel, value, setter) ->
                    OutlinedTextField(
                        value = value,
                        onValueChange = {
                            setter(it)
                            errorMessage = null
                        },
                        label = { Text(fieldLabel) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val parsed = listOf(preset1, preset2, preset3, preset4).map { it.trim().toLongOrNull() }
                    if (parsed.all { it != null && it in 1L..120L }) {
                        onSave(parsed.filterNotNull())
                    } else {
                        errorMessage = invalidInputStr
                    }
                },
                shapes = ButtonDefaults.shapes(
                    shape = CircleShape,
                    pressedShape = RoundedCornerShape(percent = 18)
                )
            ) {
                Text(stringResource(R.string.dialog_btn_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shapes = ButtonDefaults.shapes(
                    shape = CircleShape,
                    pressedShape = RoundedCornerShape(percent = 18)
                )
            ) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    )
}

/**
 * Dialog explaining why Nightjar needs SYSTEM_ALERT_WINDOW and redirecting to Android Settings.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun OverlayPermissionDialog(
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.dialog_overlay_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Text(
                text = stringResource(R.string.dialog_overlay_body),
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(
                onClick = onOpenSettings,
                shapes = ButtonDefaults.shapes(
                    shape = CircleShape,
                    pressedShape = RoundedCornerShape(percent = 18)
                )
            ) {
                Text(stringResource(R.string.dialog_btn_open_settings))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shapes = ButtonDefaults.shapes(
                    shape = CircleShape,
                    pressedShape = RoundedCornerShape(percent = 18)
                )
            ) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    )
}

/**
 * Permission row for optional integrations (e.g. Shizuku) using a neutral tint when inactive
 * rather than an error color so users are not alarmed by missing optional tools.
 */
@Composable
internal fun SettingsOptionalPermissionRow(
    title: String,
    description: String,
    statusText: String,
    icon: ImageVector,
    authorized: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val statusColor = if (authorized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    SettingsListItem(
        title = title,
        leadingIcon = icon,
        leadingIconTint = statusColor,
        supportingContent = {
            Column {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = statusColor,
                    fontWeight = if (authorized) FontWeight.Bold else FontWeight.Medium
                )
            }
        },
        trailingContent = if (authorized) {
            {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        } else null,
        modifier = modifier.clickable(onClick = onClick)
    )
}

/**
 * Dialog informing the user that a device PIN, pattern, or password must be configured in
 * Android Settings before enabling PIN-protected timer stop.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NoDeviceLockDialog(
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.dialog_no_device_lock_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Text(
                text = stringResource(R.string.dialog_no_device_lock_body),
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(
                onClick = onOpenSettings,
                shapes = ButtonDefaults.shapes(
                    shape = CircleShape,
                    pressedShape = RoundedCornerShape(percent = 18)
                )
            ) {
                Text(stringResource(R.string.dialog_btn_open_settings))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shapes = ButtonDefaults.shapes(
                    shape = CircleShape,
                    pressedShape = RoundedCornerShape(percent = 18)
                )
            ) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    )
}

/**
 * Dialog explaining optional Shizuku integration for automatic unpinning on timer expiry.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ShizukuInfoDialog(
    authorized: Boolean,
    onLearnMore: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.dialog_shizuku_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Text(
                text = stringResource(
                    if (authorized) R.string.dialog_shizuku_body_active
                    else R.string.dialog_shizuku_body
                ),
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            if (!authorized) {
                TextButton(
                    onClick = onLearnMore,
                    shapes = ButtonDefaults.shapes(
                        shape = CircleShape,
                        pressedShape = RoundedCornerShape(percent = 18)
                    )
                ) {
                    Text(stringResource(R.string.dialog_shizuku_learn_more))
                }
            } else {
                TextButton(
                    onClick = onDismiss,
                    shapes = ButtonDefaults.shapes(
                        shape = CircleShape,
                        pressedShape = RoundedCornerShape(percent = 18)
                    )
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            }
        },
        dismissButton = if (!authorized) {
            {
                TextButton(
                    onClick = onDismiss,
                    shapes = ButtonDefaults.shapes(
                        shape = CircleShape,
                        pressedShape = RoundedCornerShape(percent = 18)
                    )
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        } else null
    )
}
