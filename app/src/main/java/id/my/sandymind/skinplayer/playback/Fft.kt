package id.my.sandymind.skinplayer.playback

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** In-place radix-2 FFT for a fixed power-of-two size, with a Hann window. */
class Fft(val size: Int) {
    private val bits = Integer.numberOfTrailingZeros(size)
    private val cosT = FloatArray(size / 2) { cos(2 * PI * it / size).toFloat() }
    private val sinT = FloatArray(size / 2) { sin(2 * PI * it / size).toFloat() }
    private val window = FloatArray(size) { (0.5 - 0.5 * cos(2 * PI * it / (size - 1))).toFloat() }
    private val re = FloatArray(size)
    private val im = FloatArray(size)

    init { require(size >= 2 && size and (size - 1) == 0) { "size must be a power of two" } }

    /** Writes the magnitude of bins 0 until size/2 into [out]. */
    fun magnitudes(input: FloatArray, out: FloatArray) {
        for (i in 0 until size) {
            val j = Integer.reverse(i) ushr (32 - bits)
            re[j] = input[i] * window[i]
            im[j] = 0f
        }
        var len = 2
        while (len <= size) {
            val half = len / 2
            val step = size / len
            var start = 0
            while (start < size) {
                for (k in 0 until half) {
                    val c = cosT[k * step]; val s = -sinT[k * step]
                    val a = start + k; val b = a + half
                    val tr = re[b] * c - im[b] * s
                    val ti = re[b] * s + im[b] * c
                    re[b] = re[a] - tr; im[b] = im[a] - ti
                    re[a] += tr; im[a] += ti
                }
                start += len
            }
            len = len shl 1
        }
        for (i in 0 until size / 2) out[i] = kotlin.math.sqrt(re[i] * re[i] + im[i] * im[i])
    }
}
