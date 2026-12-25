package com.bl4ckswordsman.nightjar.service

import android.graphics.PixelFormat
import android.view.WindowManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ComposeOverlayManagerTest {

    private val context get() = RuntimeEnvironment.getApplication()

    private class TrackingViewModel : ViewModel() {
        var cleared = false
        override fun onCleared() {
            cleared = true
        }
    }

    @Test
    fun `ServiceLifecycleOwner transitions through full lifecycle and clears ViewModelStore`() {
        val owner = ServiceLifecycleOwner()
        assertEquals(Lifecycle.State.INITIALIZED, owner.lifecycle.currentState)

        owner.create()
        assertEquals(Lifecycle.State.CREATED, owner.lifecycle.currentState)

        val vm = ViewModelProvider(
            owner.viewModelStore,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = TrackingViewModel() as T
            }
        )[TrackingViewModel::class.java]
        assertFalse(vm.cleared)

        owner.resume()
        assertEquals(Lifecycle.State.RESUMED, owner.lifecycle.currentState)

        // Idempotency checks
        owner.create()
        assertEquals(Lifecycle.State.RESUMED, owner.lifecycle.currentState)
        owner.resume()
        assertEquals(Lifecycle.State.RESUMED, owner.lifecycle.currentState)

        owner.stop()
        assertEquals(Lifecycle.State.DESTROYED, owner.lifecycle.currentState)
        assertTrue(vm.cleared)

        // Safe no-ops after destruction
        owner.stop()
        owner.create()
        owner.resume()
        assertEquals(Lifecycle.State.DESTROYED, owner.lifecycle.currentState)
    }

    @Test
    fun `ServiceLifecycleOwner resume from INITIALIZED reaches RESUMED`() {
        val owner = ServiceLifecycleOwner()
        owner.resume()
        assertEquals(Lifecycle.State.RESUMED, owner.lifecycle.currentState)
        owner.stop()
        assertEquals(Lifecycle.State.DESTROYED, owner.lifecycle.currentState)
    }

    @Test
    @Suppress("DEPRECATION")
    fun `ComposeOverlayManager createLayoutParams sets hardened non-focusable overlay params`() {
        val params = ComposeOverlayManager(context).createLayoutParams()

        assertEquals(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, params.type)
        assertEquals(PixelFormat.TRANSLUCENT, params.format)
        assertEquals(
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES,
            params.layoutInDisplayCutoutMode
        )
        assertEquals(ComposeOverlayManager.OVERLAY_WINDOW_TITLE, params.title.toString())

        val flags = params.flags
        assertTrue(flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE != 0)
        assertTrue(flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE != 0)
        assertTrue(flags and WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN != 0)
        assertTrue(flags and WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS != 0)
        assertTrue(flags and WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED != 0)
        assertEquals(0, flags and WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS)
        assertEquals(0, flags and WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION)
    }

    @Test
    fun `PinnedLockShieldManager createLayoutParams preserves opaque touch-blocking flags`() {
        val params = PinnedLockShieldManager(context).createLayoutParams()

        assertEquals(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, params.type)
        assertEquals(PixelFormat.OPAQUE, params.format)
        assertEquals(
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES,
            params.layoutInDisplayCutoutMode
        )
        assertEquals(PinnedLockShieldManager.SHIELD_WINDOW_TITLE, params.title.toString())

        val flags = params.flags
        assertTrue(flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE != 0)
        assertTrue(flags and WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN != 0)
        assertTrue(flags and WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED != 0)
        assertEquals(0, flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        assertEquals(0, flags and WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
    }
}
