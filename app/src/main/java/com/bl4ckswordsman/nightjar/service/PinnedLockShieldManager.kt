package com.bl4ckswordsman.nightjar.service

import android.content.Context
import android.graphics.PixelFormat
import android.util.Log
import android.view.View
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

    private var activeWindowManager: WindowManager? = null
    private var composeView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var lifecycleOwner: ServiceLifecycleOwner? = null

    /** Whether the shield overlay window is currently attached. */
    val isShowing: Boolean get() = composeView != null

    /** Attaches and displays the opaque shield overlay above the pinned app. Returns true if attached. */
    fun show(onLockScreenClick: () -> Unit): Boolean {
        if (composeView != null) return true

        val windowCtx = resolveOverlayWindowContext(context)
        val wm = windowCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val owner = ServiceLifecycleOwner()
        owner.create()

        val view = ComposeView(windowCtx).apply {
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
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                owner.resume()
            }

            override fun onViewDetachedFromWindow(v: View) = Unit
        })

        val params = createLayoutParams()
        return try {
            wm.addView(view, params)
            if (view.isAttachedToWindow) {
                owner.resume()
            }
            this.lifecycleOwner = owner
            this.composeView = view
            this.layoutParams = params
            this.activeWindowManager = wm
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
            activeWindowManager?.updateViewLayout(view, params)
            view.requestLayout()
            view.invalidate()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update pinned lock shield layout", e)
        }
    }

    /** Removes the shield overlay window and tears down its lifecycle owner. */
    fun dismiss() {
        val view = composeView ?: return
        val wm = activeWindowManager
        composeView = null
        layoutParams = null
        activeWindowManager = null

        try {
            wm?.removeView(view)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to remove pinned lock shield overlay", e)
        }

        lifecycleOwner?.stop()
        lifecycleOwner = null
    }

    internal fun createLayoutParams(): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.OPAQUE,
        ).apply {
            title = SHIELD_WINDOW_TITLE
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    internal companion object {
        const val TAG = "PinnedLockShieldManager"
        const val SHIELD_WINDOW_TITLE = "NightjarPinnedLockShield"
    }
}

