package id.my.sandymind.skinplayer.playback

/**
 * What the visualizer draws: log-spaced band levels (0..1) and a short mono waveform (-1..1).
 * Written on ExoPlayer's playback thread, read by the UI each frame.
 */
class SpectrumFrame(val bands: FloatArray, val wave: FloatArray) {
    /** System.nanoTime() when this frame became the one being heard. */
    @Volatile var shownAtNanos: Long = 0
}

object SpectrumBus {
    const val BANDS = 32
    const val WAVE = 256

    @Volatile var current: SpectrumFrame? = null
        internal set
}
