package com.bl4ckswordsman.nightjar.service

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.util.Log
import android.view.Display
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.bl4ckswordsman.nightjar.ui.components.PinnedLockShieldOverlay
import com.bl4ckswordsman.nightjar.ui.theme.NightjarTheme

/**
 * Manages the opaque touch-blocking [PinnedLockShieldOverlay] window shown above a pinned app
 * after timer expiry.
 *
 * Intentionally uses [WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE] and
 * [WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN] WITHOUT `FLAG_NOT_TOUCHABLE` or
 * `FLAG_LAYOUT_NO_LIMITS`, so touches to the pinned app are blocked while system navigation
 * buttons and swipe-up-and-hold unpin gestures remain functional.
 */
class PinnedLockShieldManager(private val context: Context) {

    private val windowContext: Context by lazy {
        val displayManager = context.getSystemService(DisplayManager::class.java)
        val defaultDisplay = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
        if (defaultDisplay != null) {
            context.createWindowContext(
                defaultDisplay,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                null
            )
        } else {
            context
        }
    }

    private val windowManager: WindowManager by lazy {
        windowContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    private var composeView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var lifecycleOwner: ServiceLifecycleOwner? = null

    /** Whether the shield overlay window is currently attached. */
    val isShowing: Boolean get() = composeView != null

    /** Attaches and displays the opaque shield overlay above the pinned app. Returns true if attached. */
    fun show(onLockScreenClick: () -> Unit): Boolean {
        if (composeView != null) return true

        val owner = ServiceLifecycleOwner()
        owner.start()

        val view = ComposeView(windowContext).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            fitsSystemWindows = false
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setContent {
                NightjarTheme {
                    PinnedLockShieldOverlay(onLockScreenClick = onLockScreenClick)
                }
            }
        }

        val params = createLayoutParams()
        return try {
            windowManager.addView(view, params)
            this.lifecycleOwner = owner
            this.composeView = view
            this.layoutParams = params
            true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to attach pinned lock shield overlay", e)
            owner.stop()
            false
        }
    }

    /** Refreshes layout bounds on orientation or configuration changes. */
    fun onConfigurationChanged() {
        val view = composeView ?: return
        val params = layoutParams ?: return
        try {
            windowManager.updateViewLayout(view, params)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update pinned lock shield layout", e)
        }
    }

    /** Removes the shield overlay window and tears down its lifecycle owner. */
    fun dismiss() {
        val view = composeView ?: return
        composeView = null
        layoutParams = null

        try {
            windowManager.removeView(view)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to remove pinned lock shield overlay", e)
        }

        lifecycleOwner?.stop()
        lifecycleOwner = null
    }

    private fun createLayoutParams(): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.OPAQUE,
        ).apply {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private companion object {
        const val TAG = "PinnedLockShieldManager"
    }
}
