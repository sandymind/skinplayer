package id.my.sandymind.skinplayer.playback

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import id.my.sandymind.skinplayer.cast.CastState
import kotlin.math.abs

/** ExoPlayer parts whose sound passes through the visualizer. */
@OptIn(UnstableApi::class)
fun spectrumRenderers(context: Context) = object : DefaultRenderersFactory(context) {
    override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink? =
        super.buildAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams)?.let { SpectrumAudioSink(it) }
}

/**
 * Keeps the equalizer moving while a Cast device plays: the sound is made over there, so the phone
 * plays the same file muted, only to look at it, and follows the device's position. The muted player
 * exists only while the equalizer can be seen. Main thread only.
 */
@OptIn(UnstableApi::class)
class CastSpectrum(private val context: Context, private val cast: Player) {
    private val handler = Handler(Looper.getMainLooper())
    private var muted: ExoPlayer? = null
    private var id: String? = null
    private var unreadable: String? = null
    private var nudging = false
    private var delay = 0
    private var settleUntil = 0L

    private val follow = object : Runnable {
        override fun run() {
            step()
            handler.postDelayed(this, 250)
        }
    }

    fun start() { handler.removeCallbacks(follow); handler.post(follow) }

    fun stop() { handler.removeCallbacks(follow); drop() }

    private fun drop() { muted?.release(); muted = null; id = null; nudging = false }

    private fun step() {
        val song = cast.currentMediaItem?.mediaId
        if (!CastState.eqVisible || song == null || song == unreadable) return drop()
        if (!cast.isPlaying) { muted?.pause(); return }
        val p = muted ?: create().also { muted = it }
        val target = (cast.currentPosition - CastState.eqDelayMs).coerceAtLeast(0)
        if (id != song) {
            id = song
            p.setMediaItem(MediaItem.fromUri(Uri.parse(song)), target)
            p.prepare()
            p.setPlaybackSpeed(1f)
            nudging = false
            settleUntil = SystemClock.elapsedRealtime() + SETTLE_MS
        }
        p.play()
        // Give a start or jump time to get going before judging it.
        if (SystemClock.elapsedRealtime() < settleUntil || p.playbackState != Player.STATE_READY) return
        val moved = delay != CastState.eqDelayMs
        delay = CastState.eqDelayMs
        val drift = target - p.currentPosition
        when (val s = steer(drift, nudging || moved)) {
            is Steer.Jump -> {
                p.setPlaybackSpeed(1f); nudging = false
                p.seekTo(target)
                settleUntil = SystemClock.elapsedRealtime() + SETTLE_MS
            }
            is Steer.Speed -> {
                nudging = s.factor != 1f
                if (p.playbackParameters.speed != s.factor) p.setPlaybackSpeed(s.factor)
            }
        }
    }

    private fun create() = ExoPlayer.Builder(context, spectrumRenderers(context))
        // No audio focus: it makes no sound, so it must not pause other apps.
        .setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ false)
        .build().apply {
            volume = 0f
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) { unreadable = id }
            })
        }

    sealed interface Steer {
        data object Jump : Steer
        data class Speed(val factor: Float) : Steer
    }

    companion object {
        private const val SETTLE_MS = 800L

        /**
         * How to close a gap of [driftMs] (positive: the bars are behind). A jump makes the bars drop
         * for a moment, so small gaps are closed by running a little faster or slower instead.
         */
        fun steer(driftMs: Long, nudging: Boolean): Steer = when {
            abs(driftMs) > 350 -> Steer.Jump
            abs(driftMs) > (if (nudging) 25 else 80) -> Steer.Speed(if (driftMs > 0) 1.06f else 0.94f)
            else -> Steer.Speed(1f)
        }
    }
}
