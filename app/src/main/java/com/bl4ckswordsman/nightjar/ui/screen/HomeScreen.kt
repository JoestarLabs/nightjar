@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.bl4ckswordsman.nightjar.ui.screen

import android.Manifest
import android.os.CancellationSignal
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bl4ckswordsman.nightjar.R
import com.bl4ckswordsman.nightjar.data.TimerState
import com.bl4ckswordsman.nightjar.receiver.LockDeviceAdminReceiver
import com.bl4ckswordsman.nightjar.security.AndroidDeviceCredentialAuthenticator
import com.bl4ckswordsman.nightjar.security.DeviceAuthOutcome
import com.bl4ckswordsman.nightjar.security.DeviceCredentialAuthenticator
import com.bl4ckswordsman.nightjar.ui.animation.liquidRipple
import com.bl4ckswordsman.nightjar.ui.effects.EffectsQuality
import com.bl4ckswordsman.nightjar.ui.effects.rememberEffectsQuality
import com.bl4ckswordsman.nightjar.ui.components.AnimatedAppTitle
import com.bl4ckswordsman.nightjar.ui.components.DeviceAdminPermissionDialog
import com.bl4ckswordsman.nightjar.ui.components.DialExit
import com.bl4ckswordsman.nightjar.ui.components.DurationPickerSheet
import com.bl4ckswordsman.nightjar.ui.components.LockButton
import com.bl4ckswordsman.nightjar.ui.components.NotificationPermissionDialog
import com.bl4ckswordsman.nightjar.ui.components.PresetChips
import com.bl4ckswordsman.nightjar.ui.components.StatusChip
import com.bl4ckswordsman.nightjar.ui.components.ZenTimerDial
import com.bl4ckswordsman.nightjar.ui.feedback.HapticEvent
import com.bl4ckswordsman.nightjar.ui.feedback.rememberNightjarHaptics
import com.bl4ckswordsman.nightjar.viewmodel.TimerViewModel

/**
 * Main timer screen displaying the active or idle dial, quick presets, and start/lock controls.
 *
 * @param viewModel Shared [TimerViewModel] managing timer state and actions.
 * @param onNavigateToSettings Navigation callback to open the settings screen.
 * @param modifier Modifier applied to the root screen layout.
 * @param deviceAuthenticator Verifies device credentials for PIN-protected emergency unlock.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: TimerViewModel,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier,
    deviceAuthenticator: DeviceCredentialAuthenticator = remember { AndroidDeviceCredentialAuthenticator() },
) {
    val timerState by viewModel.timerState.collectAsStateWithLifecycle()
    val commitmentMode by viewModel.commitmentMode.collectAsStateWithLifecycle()
    val requirePinToStopPolicy by viewModel.requirePinToStopPolicy.collectAsStateWithLifecycle()
    val presets by viewModel.presets.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val isRunning = timerState is TimerState.Running
    val isFinished = timerState is TimerState.Finished
    val isPinnedShield = timerState is TimerState.PinnedShield

    val runningState = timerState as? TimerState.Running
    val runningSeconds = runningState?.remainingSeconds
    val runningTotalSeconds = runningState?.totalSeconds
    val runningStartedAt = runningState?.startedAtMillis
    val effectiveCommitmentMode = runningState?.commitmentMode ?: commitmentMode
    val effectiveRequirePinPolicy = runningState?.requirePinToStop ?: requirePinToStopPolicy

    // ── Permission dialog state ───────────────────────────────────────────────
    var showNotifDialog by rememberSaveable { mutableStateOf(false) }
    var showAdminDialog by rememberSaveable { mutableStateOf(false) }
    var showDurationSheet by rememberSaveable { mutableStateOf(false) }
    var showEmergencySheet by rememberSaveable { mutableStateOf(false) }
    var isAuthenticating by remember { mutableStateOf(false) }
    var activeAuthSignal by remember { mutableStateOf<CancellationSignal?>(null) }

    LaunchedEffect(isRunning) {
        if (!isRunning) {
            activeAuthSignal?.cancel()
            activeAuthSignal = null
            isAuthenticating = false
            showEmergencySheet = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activeAuthSignal?.cancel()
            activeAuthSignal = null
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && !LockDeviceAdminReceiver.isEnabled(context)) {
            showAdminDialog = true
        }
    }

    // ── Settings gear spin & shape morphing ────────────────────────────────────
    var gearRotation by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        // Spin the gear on entry to look playful
        androidx.compose.animation.core.animate(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessVeryLow
            )
        ) { value, _ -> gearRotation = value }
    }

    // ── Liquid ripple effect on start (sameerasw/essentials v19.0) ───────────
    var rippleTrigger by remember { mutableIntStateOf(0) }
    var buttonCenterInRoot by remember { mutableStateOf(Offset.Zero) }


    // ── Dialogs ───────────────────────────────────────────────────────────────
    if (showNotifDialog) {
        NotificationPermissionDialog(
            onAllow = {
                showNotifDialog = false
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
            onDismiss = { showNotifDialog = false }
        )
    }
    if (showAdminDialog) {
        DeviceAdminPermissionDialog(
            onOpenSettings = {
                showAdminDialog = false
                context.startActivity(LockDeviceAdminReceiver.getRegisterIntent(context))
            },
            onDismiss = { showAdminDialog = false }
        )
    }
    if (showDurationSheet) {
        DurationPickerSheet(
            initialSeconds = viewModel.selectedSeconds,
            onDismissRequest = { showDurationSheet = false },
            onConfirm = { totalSeconds ->
                showDurationSheet = false
                viewModel.setSelectedSeconds(totalSeconds)
            }
        )
    }

    val effectsQuality by rememberEffectsQuality()
    val haptics = rememberNightjarHaptics()
    var exitHint by remember { mutableStateOf(DialExit.Stop) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    AnimatedAppTitle()
                },
                actions = {
                    FilledTonalIconButton(
                        onClick = onNavigateToSettings,
                        enabled = !isRunning && !isPinnedShield,
                        shapes = IconButtonDefaults.shapes(
                            shape = androidx.compose.foundation.shape.CircleShape,
                            pressedShape = RoundedCornerShape(percent = 18)
                        ),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(
                                alpha = 0.5f
                            ),
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                alpha = 0.5f
                            )
                        ),
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.cd_settings_icon),
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer { rotationZ = gearRotation }
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
            .fillMaxSize()
            .liquidRipple(
                trigger = rippleTrigger,
                origin = buttonCenterInRoot,
                enabled = effectsQuality != EffectsQuality.MINIMAL,
                durationMillis = 2800,
                amplitudeDp = 34f,
                frequency = 12f,
                decay = 4.5f,
                speedDp = 1400f,
            ),
    ) { innerPadding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()),
        ) {
                Spacer(Modifier.height(16.dp))

                // ── Zen timer dial ────────────────────────────────────────────────
                ZenTimerDial(
                    selectedSeconds = viewModel.selectedSeconds,
                    runningSeconds = runningSeconds,
                    runningTotalSeconds = runningTotalSeconds,
                    startedAtMillis = runningStartedAt,
                    onDialClicked = { showDurationSheet = true },
                    onSecondsChanged = { viewModel.setSelectedSeconds(it) },
                    contentDesc = stringResource(R.string.cd_timer_dial),
                    isFinishing = isFinished,
                    commitmentMode = effectiveCommitmentMode,
                    effectsQuality = effectsQuality,
                    exitHint = exitHint,
                    haptics = haptics,
                    modifier = Modifier.padding(vertical = 8.dp),
                )

                Spacer(Modifier.height(8.dp))

                // ── Preset chips ──────────────────────────────────────────────────
                AnimatedVisibility(
                    visible = !isRunning && !isFinished && !isPinnedShield,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut(),
                ) {
                    PresetChips(
                        selectedSeconds = viewModel.selectedSeconds,
                        onPresetSelected = { viewModel.setSelectedSeconds(it) },
                        enabled = !isRunning && !isPinnedShield,
                        presets = presets,
                    )
                }

                Spacer(Modifier.height(24.dp))

                // ── Status chip ───────────────────────────────────────────────────
                StatusChip(
                    isRunning = isRunning,
                    isFinishing = isFinished,
                    isPinnedShield = isPinnedShield,
                )

                Spacer(Modifier.height(16.dp))

                val lockedHintMsg = stringResource(R.string.hint_commitment_hold_to_stop)

                // ── Start / Stop button ───────────────────────────────────────────
                LockButton(
                    isRunning = isRunning,
                    isFinishing = isFinished || isPinnedShield,
                    isLocked = isRunning && effectiveCommitmentMode,
                    enabled = !isPinnedShield && !isFinished,
                    onClick = {
                        if (isPinnedShield || isFinished) return@LockButton
                        when {
                            isRunning -> {
                                exitHint = DialExit.Stop
                                haptics.perform(HapticEvent.TimerStop)
                                viewModel.stopTimer()
                            }
                            !LockDeviceAdminReceiver.isEnabled(context) -> showAdminDialog = true
                            !hasNotificationPermission(context) -> showNotifDialog = true

                            else -> {
                                exitHint = DialExit.Stop
                                haptics.perform(
                                    if (commitmentMode) HapticEvent.TimerStartCommitted
                                    else HapticEvent.TimerStart
                                )
                                rippleTrigger++
                                viewModel.startTimer()
                            }
                        }
                    },
                    onRevealSlider = {
                        haptics.perform(HapticEvent.LockedHoldRevealed)
                        showEmergencySheet = true
                    },
                    onLockedShortTap = {
                        haptics.perform(HapticEvent.LockedTapRejected)
                        android.widget.Toast.makeText(context, lockedHintMsg, android.widget.Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .padding(bottom = 16.dp)
                        .onGloballyPositioned { coords ->
                            val pos = coords.positionInRoot()
                            buttonCenterInRoot = Offset(
                                pos.x + coords.size.width / 2f,
                                pos.y + coords.size.height / 2f
                            )
                        },
                )
            }
    }

    if (showEmergencySheet) {
        val requiresPinNow = (effectiveRequirePinPolicy != false) &&
            deviceAuthenticator.isDeviceSecure(context)
        val authTitle = stringResource(R.string.auth_stop_timer_title)
        val authSubtitle = stringResource(R.string.auth_stop_timer_subtitle)

        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = {
                activeAuthSignal?.cancel()
                activeAuthSignal = null
                isAuthenticating = false
                showEmergencySheet = false
            },
            sheetState = androidx.compose.material3.rememberBottomSheetState(
                initialValue = androidx.compose.material3.SheetValue.Hidden,
                enabledValues = setOf(
                    androidx.compose.material3.SheetValue.Hidden,
                    androidx.compose.material3.SheetValue.Expanded,
                ),
            ),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.sheet_emergency_unlock_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = stringResource(
                        if (requiresPinNow) R.string.sheet_emergency_unlock_pin_desc
                        else R.string.sheet_emergency_unlock_desc
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )

                Spacer(Modifier.height(24.dp))

                com.bl4ckswordsman.nightjar.ui.components.EmergencyUnlockSlider(
                    onConfirmUnlock = {
                        val liveRunning = viewModel.timerState.value as? TimerState.Running
                        if (liveRunning == null) {
                            showEmergencySheet = false
                            return@EmergencyUnlockSlider
                        }
                        val liveRequirePinPolicy =
                            liveRunning.requirePinToStop ?: viewModel.requirePinToStopPolicy.value
                        val pinRequired = (liveRequirePinPolicy != false) &&
                            deviceAuthenticator.isDeviceSecure(context)
                        if (!pinRequired) {
                            exitHint = DialExit.EmergencyUnlock
                            viewModel.stopTimer(
                                force = true,
                                expectedStartedAtMillis = liveRunning.startedAtMillis,
                            )
                            showEmergencySheet = false
                        } else if (!isAuthenticating) {
                            val expectedStartedAt = liveRunning.startedAtMillis
                            isAuthenticating = true
                            val signal = CancellationSignal()
                            activeAuthSignal = signal
                            deviceAuthenticator.authenticate(
                                context = context,
                                title = authTitle,
                                subtitle = authSubtitle,
                                cancellationSignal = signal,
                            ) { outcome, errorMsg ->
                                if (activeAuthSignal !== signal || signal.isCanceled) return@authenticate
                                activeAuthSignal = null
                                isAuthenticating = false
                                val currentState = viewModel.timerState.value
                                val sameRunningTimer = currentState is TimerState.Running &&
                                    currentState.startedAtMillis == expectedStartedAt
                                if (!sameRunningTimer) {
                                    showEmergencySheet = false
                                    return@authenticate
                                }
                                when (outcome) {
                                    DeviceAuthOutcome.AUTHENTICATED,
                                    DeviceAuthOutcome.NO_CREDENTIAL_ENROLLED -> {
                                        exitHint = DialExit.EmergencyUnlock
                                        viewModel.stopTimer(
                                            force = true,
                                            expectedStartedAtMillis = expectedStartedAt,
                                            credentialVerified = true,
                                        )
                                        showEmergencySheet = false
                                    }

                                    DeviceAuthOutcome.CANCELED -> {
                                        showEmergencySheet = false
                                    }

                                    DeviceAuthOutcome.ERROR -> {
                                        showEmergencySheet = false
                                        if (!errorMsg.isNullOrBlank()) {
                                            android.widget.Toast.makeText(
                                                context,
                                                errorMsg,
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                            }
                        }
                    },
                    onCancel = {
                        activeAuthSignal?.cancel()
                        activeAuthSignal = null
                        isAuthenticating = false
                        showEmergencySheet = false
                    }
                )

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

/** Checks whether POST_NOTIFICATIONS runtime permission has been granted. */
private fun hasNotificationPermission(context: android.content.Context): Boolean {
    return context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED
}
