package id.my.sandymind.skinplayer.playback

import id.my.sandymind.skinplayer.playback.CastSpectrum.Companion.steer
import id.my.sandymind.skinplayer.playback.CastSpectrum.Steer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CastSpectrumTest {
    @Test fun leavesSmallGapsAlone() {
        assertEquals(Steer.Speed(1f), steer(0, false))
        assertEquals(Steer.Speed(1f), steer(-70, false))
    }

    @Test fun jumpsOnlyOverLargeGaps() {
        assertEquals(Steer.Jump, steer(5_000, false))
        assertEquals(Steer.Jump, steer(-400, true))
        assertEquals(Steer.Speed(1.06f), steer(300, false))
        assertEquals(Steer.Speed(0.94f), steer(-300, false))
    }

    /** Following at 250 ms steps closes a gap either way and then stays put. */
    @Test fun closesTheGap() {
        for (start in listOf(340.0, -340.0, 100.0)) {
            var gap = start
            var nudging = false
            repeat(100) {
                val s = steer(gap.toLong(), nudging) as Steer.Speed
                nudging = s.factor != 1f
                gap -= 250 * (s.factor - 1.0)
            }
            assertTrue("left with $gap", kotlin.math.abs(gap) <= 26 && !nudging)
        }
    }
}
