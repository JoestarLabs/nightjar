package com.bl4ckswordsman.nightjar.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Contract for playing an audio alert when timer transitions into the sunset warning window.
 */
interface SunsetAudioPlayer {
    /**
     * Plays the sunset warning chime. Non-blocking and silent-profile-aware.
     */
    fun playChime()

    /**
     * Stops and releases any currently active or pending chime player.
     */
    fun stop() {}
}

/**
 * Plays the system default notification chime directly through [MediaPlayer] (with haptic channels
 * muted) rather than [android.media.Ringtone], avoiding Android 16's automatic vibration lookup
 * which requires `android.permission.VIBRATE`.
 *
 * A monotonically increasing [generation] token ensures that a [stop] called during URI
 * resolution, data-source setup, or async preparation invalidates the pending playback and
 * releases the player without ever calling [MediaPlayer.start].
 */
@Singleton
class AndroidSunsetAudioPlayer internal constructor(
    private val context: Context,
    private val resolveUri: (Context) -> Uri?,
    private val mediaPlayerFactory: () -> MediaPlayer,
) : SunsetAudioPlayer {

    @Inject
    constructor(@ApplicationContext context: Context) : this(
        context = context,
        resolveUri = ::resolveDefaultChimeUri,
        mediaPlayerFactory = ::MediaPlayer,
    )

    private val lock = Any()
    private var activePlayer: MediaPlayer? = null
    private var generation = 0L

    override fun playChime() {
        val myGen: Long
        val previousPlayer: MediaPlayer?
        synchronized(lock) {
            myGen = ++generation
            previousPlayer = activePlayer
            activePlayer = null
        }
        previousPlayer?.let(::stopAndRelease)

        val audioManager = context.getSystemService(AudioManager::class.java)
        if (audioManager != null &&
            (audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL ||
                audioManager.getStreamVolume(AudioManager.STREAM_NOTIFICATION) <= 0)
        ) {
            return
        }
        if (isStale(myGen)) return

        var createdPlayer: MediaPlayer? = null
        try {
            val alertUri = resolveUri(context) ?: return
            if (isStale(myGen)) return

            val player = mediaPlayerFactory()
            createdPlayer = player
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setHapticChannelsMuted(true)
                    .build()
            )
            player.setDataSource(context, alertUri)
            player.setOnPreparedListener { mp ->
                var shouldRelease = false
                var startFailed = false
                synchronized(lock) {
                    if (activePlayer === mp && generation == myGen) {
                        try {
                            mp.start()
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed to start sunset warning chime", e)
                            activePlayer = null
                            startFailed = true
                        }
                    } else {
                        shouldRelease = true
                    }
                }
                if (startFailed || shouldRelease) {
                    releaseIfActive(mp)
                }
            }
            player.setOnCompletionListener { mp ->
                releaseIfActive(mp)
            }
            player.setOnErrorListener { mp, what, extra ->
                Log.w(TAG, "MediaPlayer error while playing chime (what=$what, extra=$extra)")
                releaseIfActive(mp)
                true
            }

            val prepared = synchronized(lock) {
                if (generation == myGen) {
                    activePlayer = player
                    player.prepareAsync()
                    true
                } else {
                    false
                }
            }
            if (!prepared) {
                stopAndRelease(player)
                return
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to play sunset warning chime", e)
            createdPlayer?.let(::releaseIfActive)
        }
    }

    override fun stop() {
        val toStop = synchronized(lock) {
            generation++
            activePlayer.also { activePlayer = null }
        }
        toStop?.let(::stopAndRelease)
    }

    private fun isStale(myGen: Long): Boolean = synchronized(lock) { generation != myGen }

    private fun releaseIfActive(mp: MediaPlayer) {
        synchronized(lock) {
            if (activePlayer === mp) {
                activePlayer = null
            }
        }
        stopAndRelease(mp)
    }

    private fun stopAndRelease(mp: MediaPlayer) {
        runCatching {
            if (mp.isPlaying) {
                mp.stop()
            }
        }
        runCatching {
            mp.release()
        }
    }

    companion object {
        private const val TAG = "SunsetAudioPlayer"

        private fun resolveDefaultChimeUri(context: Context): Uri? =
            RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
    }
}
