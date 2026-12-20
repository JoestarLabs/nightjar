package com.bl4ckswordsman.nightjar.service

import android.content.Context
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SunsetAudioPlayerTest {

    private fun createContext(): Context = RuntimeEnvironment.getApplication()

    private fun setRingerState(context: Context, mode: Int, notificationVolume: Int) {
        val am = context.getSystemService(AudioManager::class.java)
        am.ringerMode = mode
        am.setStreamVolume(AudioManager.STREAM_NOTIFICATION, notificationVolume, 0)
    }

    @Test
    fun playChime_skipsPlayback_whenRingerModeIsSilentOrVibrate() {
        val context = createContext()
        var factoryCalls = 0
        val player = AndroidSunsetAudioPlayer(
            context = context,
            resolveUri = { Uri.parse("content://media/external/audio/media/1") },
            mediaPlayerFactory = {
                factoryCalls++
                mock()
            },
        )

        setRingerState(context, AudioManager.RINGER_MODE_SILENT, notificationVolume = 0)
        player.playChime()
        assertEquals(0, factoryCalls)

        setRingerState(context, AudioManager.RINGER_MODE_VIBRATE, notificationVolume = 0)
        player.playChime()
        assertEquals(0, factoryCalls)
    }

    @Test
    fun playChime_preparesStartsAndReleasesOnCompletion() {
        val context = createContext()
        setRingerState(context, AudioManager.RINGER_MODE_NORMAL, notificationVolume = 5)

        val mockMp: MediaPlayer = mock()
        var preparedListener: MediaPlayer.OnPreparedListener? = null
        var completionListener: MediaPlayer.OnCompletionListener? = null

        doAnswer { inv ->
            preparedListener = inv.getArgument(0)
            Unit
        }.whenever(mockMp).setOnPreparedListener(any())

        doAnswer { inv ->
            completionListener = inv.getArgument(0)
            Unit
        }.whenever(mockMp).setOnCompletionListener(any())

        val player = AndroidSunsetAudioPlayer(
            context = context,
            resolveUri = { Uri.parse("content://media/external/audio/media/42") },
            mediaPlayerFactory = { mockMp },
        )

        player.playChime()
        verify(mockMp).prepareAsync()
        verify(mockMp, never()).start()
        assertNotNull(preparedListener)
        assertNotNull(completionListener)

        preparedListener!!.onPrepared(mockMp)
        verify(mockMp).start()

        completionListener!!.onCompletion(mockMp)
        verify(mockMp).release()
    }

    @Test
    fun stop_beforePrepareCompletes_preventsStartAndReleasesPlayer() {
        val context = createContext()
        setRingerState(context, AudioManager.RINGER_MODE_NORMAL, notificationVolume = 5)

        val mockMp: MediaPlayer = mock()
        var preparedListener: MediaPlayer.OnPreparedListener? = null
        doAnswer { inv ->
            preparedListener = inv.getArgument(0)
            Unit
        }.whenever(mockMp).setOnPreparedListener(any())

        val player = AndroidSunsetAudioPlayer(
            context = context,
            resolveUri = { Uri.parse("content://media/external/audio/media/42") },
            mediaPlayerFactory = { mockMp },
        )

        player.playChime()
        verify(mockMp).prepareAsync()

        // Cleanup occurs before async preparation completes
        player.stop()
        verify(mockMp).release()

        // Late onPrepared callback must not start playback
        preparedListener!!.onPrepared(mockMp)
        verify(mockMp, never()).start()
    }

    @Test
    fun stop_duringUriResolution_preventsPrepareAndStart() {
        val context = createContext()
        setRingerState(context, AudioManager.RINGER_MODE_NORMAL, notificationVolume = 5)

        val mockMp: MediaPlayer = mock()
        var factoryCalled = false
        lateinit var player: AndroidSunsetAudioPlayer
        player = AndroidSunsetAudioPlayer(
            context = context,
            resolveUri = {
                // Simulate onDestroy()/stop() running while resolveUri is in flight
                player.stop()
                Uri.parse("content://media/external/audio/media/42")
            },
            mediaPlayerFactory = {
                factoryCalled = true
                mockMp
            },
        )

        player.playChime()
        assertFalse(factoryCalled)
        verify(mockMp, never()).prepareAsync()
        verify(mockMp, never()).start()
    }

    @Test
    fun playChime_inSilentMode_stopsAndReleasesPreviousPlayer() {
        val context = createContext()
        setRingerState(context, AudioManager.RINGER_MODE_NORMAL, notificationVolume = 5)

        val mockMp: MediaPlayer = mock()
        var factoryCalls = 0
        val player = AndroidSunsetAudioPlayer(
            context = context,
            resolveUri = { Uri.parse("content://media/external/audio/media/42") },
            mediaPlayerFactory = {
                factoryCalls++
                mockMp
            },
        )

        player.playChime()
        assertEquals(1, factoryCalls)
        verify(mockMp).prepareAsync()

        // Switching to silent and invoking playChime() must release the previous player
        setRingerState(context, AudioManager.RINGER_MODE_SILENT, notificationVolume = 0)
        player.playChime()
        assertEquals(1, factoryCalls)
        verify(mockMp).release()
    }
}
