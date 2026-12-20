package id.my.sandymind.skinplayer.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

/**
 * Sits between ExoPlayer's audio renderer and the real AudioSink and looks at the decoded PCM
 * on its way through, so the visualizer needs no RECORD_AUDIO permission (unlike
 * android.media.audiofx.Visualizer).
 *
 * The sink is fed well ahead of what the speaker plays (the AudioTrack buffer, ~0.25 s+), so
 * each spectrum is kept with the presentation time of its buffer and only published once the
 * sink's own playback position reaches it. Both times are in the renderer's time base, which
 * keeps the bars on the beat. Every method here runs on the playback thread.
 */
@OptIn(UnstableApi::class)
class SpectrumAudioSink(sink: AudioSink) : ForwardingAudioSink(sink) {
    private val fftSize = 2048
    private val fft = Fft(fftSize)
    private val mono = FloatArray(fftSize)   // ring of the latest mono samples
    private var monoPos = 0
    private val window = FloatArray(fftSize)
    private val mags = FloatArray(fftSize / 2)

    private var encoding = C.ENCODING_INVALID
    private var channels = 0
    private var sampleRate = 0
    private var bandEdges = IntArray(0)

    private var lastPts = Long.MIN_VALUE
    private val pending = ArrayDeque<Pair<Long, SpectrumFrame>>()

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        encoding = if (inputFormat.sampleMimeType == "audio/raw") inputFormat.pcmEncoding else C.ENCODING_INVALID
        channels = inputFormat.channelCount
        sampleRate = inputFormat.sampleRate
        if (sampleRate > 0) bandEdges = logBands(sampleRate)
        clear()
        super.configure(inputFormat, specifiedBufferSize, outputChannels)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        // The renderer offers the same buffer again until the sink has taken all of it.
        if (presentationTimeUs != lastPts && buffer.hasRemaining()) {
            lastPts = presentationTimeUs
            analyze(buffer, presentationTimeUs)
        }
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        val pos = super.getCurrentPositionUs(sourceEnded)
        if (pos != AudioSink.CURRENT_POSITION_NOT_SET) {
            var due: SpectrumFrame? = null
            while (pending.isNotEmpty() && pending.first().first <= pos) due = pending.removeFirst().second
            if (due != null) {
                due.shownAtNanos = System.nanoTime()
                SpectrumBus.current = due
            }
        }
        return pos
    }

    override fun flush() { clear(); super.flush() }
    override fun reset() { clear(); super.reset() }

    private fun clear() {
        pending.clear()
        lastPts = Long.MIN_VALUE
        mono.fill(0f)
        SpectrumBus.current = null
    }

    private fun analyze(src: ByteBuffer, pts: Long) {
        if (channels <= 0 || bandEdges.isEmpty()) return
        val b = src.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val frameBytes = when (encoding) {
            C.ENCODING_PCM_16BIT -> 2 * channels
            C.ENCODING_PCM_FLOAT -> 4 * channels
            else -> return
        }
        val frames = b.remaining() / frameBytes
        if (frames == 0) return
        var p = b.position()
        for (f in 0 until frames) {
            var sum = 0f
            for (c in 0 until channels) {
                sum += if (encoding == C.ENCODING_PCM_16BIT) b.getShort(p) / 32768f else b.getFloat(p)
                p += frameBytes / channels
            }
            mono[monoPos] = sum / channels
            monoPos = (monoPos + 1) % fftSize
        }
        for (i in 0 until fftSize) window[i] = mono[(monoPos + i) % fftSize]
        fft.magnitudes(window, mags)

        val bands = FloatArray(SpectrumBus.BANDS)
        val norm = fftSize / 4f // Hann window halves the gain
        for (i in bands.indices) {
            var peak = 0f
            for (k in bandEdges[i] until bandEdges[i + 1]) peak = max(peak, mags[k])
            val db = 20f * log10(max(peak / norm, 1e-6f))
            // -62 dB .. 0 dB -> 0..1, with a gentle lift for the treble bands, which carry less energy.
            val tilt = 9f * i / (bands.size - 1)
            bands[i] = min(1f, max(0f, (db + tilt + 62f) / 62f))
        }
        // ~12 ms of waveform at 44.1 kHz, each point the mean of two samples to tame the jaggies.
        val start = fftSize - SpectrumBus.WAVE * 2
        val wave = FloatArray(SpectrumBus.WAVE) { (window[start + it * 2] + window[start + it * 2 + 1]) / 2f }
        pending.addLast(pts to SpectrumFrame(bands, wave))
        while (pending.size > 120) pending.removeFirst()
    }

    /** Bin edges for BANDS log-spaced bands from 40 Hz to 16 kHz. */
    private fun logBands(rate: Int): IntArray {
        val n = SpectrumBus.BANDS
        val lo = ln(40.0); val hi = ln(min(16000.0, rate / 2.0))
        val binHz = rate.toDouble() / fftSize
        val edges = IntArray(n + 1) { (exp(lo + (hi - lo) * it / n) / binHz).toInt() }
        for (i in 1..n) if (edges[i] <= edges[i - 1]) edges[i] = edges[i - 1] + 1
        for (i in 0..n) edges[i] = min(edges[i], fftSize / 2)
        return edges
    }
}
