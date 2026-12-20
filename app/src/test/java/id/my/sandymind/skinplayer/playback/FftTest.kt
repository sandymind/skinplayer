package id.my.sandymind.skinplayer.playback

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class FftTest {
    @Test fun sinePeaksAtItsBin() {
        val n = 2048; val rate = 44100; val hz = 1000.0
        val input = FloatArray(n) { sin(2 * PI * hz * it / rate).toFloat() }
        val out = FloatArray(n / 2)
        Fft(n).magnitudes(input, out)
        val peak = out.indices.maxBy { out[it] }
        assertEquals((hz * n / rate).toInt().toDouble(), peak.toDouble(), 1.0)
        // A full-scale sine through a Hann window peaks near n/4.
        assertEquals(n / 4.0, out[peak].toDouble(), n / 4.0 * 0.2)
    }
}
