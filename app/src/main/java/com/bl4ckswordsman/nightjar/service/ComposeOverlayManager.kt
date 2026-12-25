package com.bl4ckswordsman.nightjar.service

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.Log
import android.view.Display
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.bl4ckswordsman.nightjar.BuildConfig
import com.bl4ckswordsman.nightjar.data.SunsetAnimation
import com.bl4ckswordsman.nightjar.ui.components.AuroraOverlay
import com.bl4ckswordsman.nightjar.ui.components.FluidLiquidOverlay
import com.bl4ckswordsman.nightjar.ui.components.MaterialShapesOverlay
import com.bl4ckswordsman.nightjar.ui.components.OVERLAY_DEBUG_TAG
import com.bl4ckswordsman.nightjar.ui.components.RisingWaveOverlay
import com.bl4ckswordsman.nightjar.ui.components.SnowflakesOverlay
import com.bl4ckswordsman.nightjar.ui.theme.NightjarTheme

/**
 * Minimal [LifecycleOwner], [ViewModelStoreOwner], and [SavedStateRegistryOwner] enabling
 * Jetpack Compose composition within an Android Foreground Service window.
 *
 * Transitions strictly follow the Android lifecycle contract:
 * `INITIALIZED -> CREATED` via [create] before attaching the view,
 * `CREATED -> STARTED -> RESUMED` via [resume] once attached to the window, and
 * `RESUMED -> STARTED -> CREATED -> DESTROYED` via [stop] on dismissal.
 */
class ServiceLifecycleOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val controller = SavedStateRegistryController.create(this)

    init {
        controller.performAttach()
        controller.performRestore(null)
    }

    /** Moves the lifecycle from [Lifecycle.State.INITIALIZED] to [Lifecycle.State.CREATED]. */
    fun create() {
        if (lifecycleRegistry.currentState != Lifecycle.State.INITIALIZED) return
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    /** Moves the lifecycle through [Lifecycle.State.STARTED] to [Lifecycle.State.RESUMED]. */
    fun resume() {
        if (lifecycleRegistry.currentState == Lifecycle.State.DESTROYED) return
        create()
        if (!lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        }
        if (!lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }
    }

    /** Steps down to [Lifecycle.State.DESTROYED] and clears the view model store. */
    fun stop() {
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        }
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.CREATED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        }
        store.clear()
    }

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = controller.savedStateRegistry
}

/**
 * Resolves a fresh `TYPE_APPLICATION_OVERLAY` window context bound to [Display.DEFAULT_DISPLAY],
 * falling back to [context] when the default display is unavailable.
 */
internal fun resolveOverlayWindowContext(context: Context): Context {
    val displayManager = context.getSystemService(DisplayManager::class.java)
    val defaultDisplay = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
    return if (defaultDisplay != null) {
        context.createWindowContext(
            defaultDisplay,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            null
        )
    } else {
        context
    }
}

/**
 * Manages the floating system overlay window displaying sunset warning animations.
 *
 * @param context Application or service context used to access [WindowManager].
 */
class ComposeOverlayManager(private val context: Context) {
    private var activeWindowManager: WindowManager? = null
    private var composeView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var lifecycleOwner: ServiceLifecycleOwner? = null

    // State holders for Compose content updates
    private val remainingSecondsState = mutableLongStateOf(0L)
    private val totalSecondsState = mutableLongStateOf(0L)
    private val tiltState = mutableFloatStateOf(0f)
    private val gravityAngleRadState = mutableFloatStateOf(0f)
    private val linearAccelXState = mutableFloatStateOf(0f)
    private val linearAccelYState = mutableFloatStateOf(0f)
    private val rawAccelXState = mutableFloatStateOf(0f)
    private val rawAccelYState = mutableFloatStateOf(9.8f)
    private val animationState = mutableStateOf(SunsetAnimation.FLUID_LIQUID)
    private val startedAtMillisState = mutableLongStateOf(0L)

    /** Indicates whether the overlay window is currently active and attached. */
    val isShowing: Boolean get() = composeView != null

    /**
     * Attaches and displays the sunset animation overlay with the specified parameters.
     *
     * @param remainingSeconds Seconds remaining in the countdown.
     * @param totalSeconds Total duration of the sunset warning window.
     * @param tilt Normalized lateral device tilt in `[-1.0, 1.0]`.
     * @param gravityAngleRad Full 2D gravity orientation angle in radians.
     * @param animation Visual sunset animation style to render.
     * @param startedAtMillis Epoch-ms timestamp when the timer started.
     */
    fun show(
        remainingSeconds: Long,
        totalSeconds: Long,
        tilt: Float = 0f,
        gravityAngleRad: Float = 0f,
        animation: SunsetAnimation = SunsetAnimation.FLUID_LIQUID,
        startedAtMillis: Long? = null
    ) {
        remainingSecondsState.longValue = remainingSeconds
        totalSecondsState.longValue = totalSeconds
        tiltState.floatValue = tilt
        gravityAngleRadState.floatValue = gravityAngleRad
        animationState.value = animation
        startedAtMillisState.longValue = startedAtMillis ?: 0L

        if (composeView != null) return

        val windowCtx = resolveOverlayWindowContext(context)
        val wm = windowCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val owner = ServiceLifecycleOwner()
        owner.create()

        val view = createComposeView(windowCtx, owner)
        val params = createLayoutParams()
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                owner.resume()
                if (BuildConfig.DEBUG) {
                    Log.d(
                        OVERLAY_DEBUG_TAG,
                        "attached: hwAccel=${v.isHardwareAccelerated} vis=${v.windowVisibility} " +
                            "size=${v.width}x${v.height} state=${owner.lifecycle.currentState}"
                    )
                }
            }

            override fun onViewDetachedFromWindow(v: View) {
                if (BuildConfig.DEBUG) {
                    Log.d(OVERLAY_DEBUG_TAG, "detached: state=${owner.lifecycle.currentState}")
                }
            }
        })

        try {
            wm.addView(view, params)
            if (view.isAttachedToWindow) {
                owner.resume()
            }
            view.post { view.performHapticFeedback(HapticFeedbackConstants.CONFIRM) }
            this.lifecycleOwner = owner
            this.composeView = view
            this.layoutParams = params
            this.activeWindowManager = wm
            if (BuildConfig.DEBUG) {
                val display = context.getSystemService(DisplayManager::class.java)
                    ?.getDisplay(Display.DEFAULT_DISPLAY)
                Log.d(
                    OVERLAY_DEBUG_TAG,
                    "show: remaining=$remainingSeconds total=$totalSeconds anim=$animation " +
                        "displayId=${display?.displayId} displayState=${display?.state} " +
                        "refreshRate=${display?.refreshRate}"
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to attach sunset overlay window", e)
            owner.stop()
        }
    }

    /** Creates and configures the [ComposeView] hosting the sunset animation composables. */
    private fun createComposeView(
        windowCtx: Context,
        lifecycleOwner: ServiceLifecycleOwner,
    ): ComposeView {
        return ComposeView(windowCtx).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            fitsSystemWindows = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_HIGH
            }

            // Set Tree Owners for Compose to work outside Activity
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)

            setContent {
                NightjarTheme {
                    when (animationState.value) {
                        SunsetAnimation.OFF -> Unit
                        SunsetAnimation.FLUID_LIQUID -> {
                            FluidLiquidOverlay(
                                remainingSeconds = remainingSecondsState.longValue,
                                totalSeconds = totalSecondsState.longValue,
                                gravityAngleRad = { gravityAngleRadState.floatValue },
                                rawAccelX = { rawAccelXState.floatValue },
                                rawAccelY = { rawAccelYState.floatValue },
                                startedAtMillis = startedAtMillisState.longValue.takeIf { it > 0L }
                            )
                        }
                        SunsetAnimation.CLASSIC_WAVE -> {
                            RisingWaveOverlay(
                                remainingSeconds = remainingSecondsState.longValue,
                                totalSeconds = totalSecondsState.longValue,
                                tilt = tiltState.floatValue,
                                startedAtMillis = startedAtMillisState.longValue.takeIf { it > 0L }
                            )
                        }
                        SunsetAnimation.MATERIAL_SHAPES -> {
                            MaterialShapesOverlay(
                                remainingSeconds = remainingSecondsState.longValue,
                                totalSeconds = totalSecondsState.longValue,
                                startedAtMillis = startedAtMillisState.longValue.takeIf { it > 0L }
                            )
                        }
                        SunsetAnimation.SNOWFLAKES -> {
                            SnowflakesOverlay(
                                remainingSeconds = remainingSecondsState.longValue,
                                totalSeconds = totalSecondsState.longValue,
                                startedAtMillis = startedAtMillisState.longValue.takeIf { it > 0L }
                            )
                        }
                        SunsetAnimation.AURORA -> {
                            AuroraOverlay(
                                remainingSeconds = remainingSecondsState.longValue,
                                totalSeconds = totalSecondsState.longValue,
                                gravityAngleRad = { gravityAngleRadState.floatValue },
                                rawAccelX = { rawAccelXState.floatValue },
                                rawAccelY = { rawAccelYState.floatValue },
                                linearAccelX = { linearAccelXState.floatValue },
                                linearAccelY = { linearAccelYState.floatValue },
                                startedAtMillis = startedAtMillisState.longValue.takeIf { it > 0L }
                            )
                        }
                    }
                }
            }
        }
    }

    /** Creates [WindowManager.LayoutParams] configured for an untargetable, transparent system overlay. */
    internal fun createLayoutParams(): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            title = OVERLAY_WINDOW_TITLE
            // Support drawing behind cutouts and status bars for a true fullscreen wave
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    /** Updates the remaining countdown time displayed by the overlay. */
    fun updateRemainingTime(remainingSeconds: Long) {
        remainingSecondsState.longValue = remainingSeconds
        composeView?.invalidate()
        if (BuildConfig.DEBUG) {
            Log.d(OVERLAY_DEBUG_TAG, "updateRemainingTime: remaining=$remainingSeconds")
        }
    }

    /** Updates sensor values for physical gravity alignment and acceleration across 360 degrees. */
    fun updateSensors(
        tilt: Float,
        gravityAngleRad: Float,
        linearAccelX: Float = 0f,
        linearAccelY: Float = 0f,
        rawAccelX: Float = 0f,
        rawAccelY: Float = 9.8f,
    ) {
        tiltState.floatValue = tilt
        gravityAngleRadState.floatValue = gravityAngleRad
        linearAccelXState.floatValue = linearAccelX
        linearAccelYState.floatValue = linearAccelY
        rawAccelXState.floatValue = rawAccelX
        rawAccelYState.floatValue = rawAccelY
    }

    /** Refreshes the overlay layout after a display orientation or configuration change. */
    fun onConfigurationChanged() {
        val view = composeView ?: return
        val params = layoutParams ?: return
        try {
            activeWindowManager?.updateViewLayout(view, params)
            view.requestLayout()
            view.invalidate()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update sunset overlay layout on configuration change", e)
        }
    }

    /** Dismisses and removes the overlay window from the window manager. */
    fun dismiss() {
        val view = composeView ?: return
        val wm = activeWindowManager
        composeView = null
        layoutParams = null
        activeWindowManager = null

        try {
            wm?.removeView(view)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to remove sunset overlay window", e)
        }

        lifecycleOwner?.stop()
        lifecycleOwner = null
        if (BuildConfig.DEBUG) {
            Log.d(OVERLAY_DEBUG_TAG, "dismiss")
        }
    }

    internal companion object {
        const val TAG = "ComposeOverlayManager"
        const val OVERLAY_WINDOW_TITLE = "NightjarSunsetOverlay"
    }
}

