package id.my.sandymind.skinplayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import id.my.sandymind.skinplayer.playback.SpectrumBus
import id.my.sandymind.skinplayer.skin.EqLook
import id.my.sandymind.skinplayer.skin.EqStyle
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Bar levels and falling peaks, advanced once per display frame from SpectrumBus. */
private class VizState {
    val level = FloatArray(MAX_BARS)
    val peak = FloatArray(MAX_BARS)
    val hold = FloatArray(MAX_BARS)
    val wave = FloatArray(SpectrumBus.WAVE)
    var lastNanos = 0L

    fun step(now: Long, bars: Int, peakFall: Float, playing: Boolean) {
        val dt = if (lastNanos == 0L) 0.016f else min(0.1f, (now - lastNanos) / 1e9f)
        lastNanos = now
        val frame = SpectrumBus.current
        val fresh = playing && frame != null && now - frame.shownAtNanos < 400_000_000L
        val n = SpectrumBus.BANDS
        for (i in 0 until bars) {
            var target = 0f
            if (fresh) {
                val b0 = i * n / bars
                val b1 = max(b0 + 1, (i + 1) * n / bars)
                for (b in b0 until b1) target = max(target, frame!!.bands[b])
            }
            // Fast attack, slower release, like a real LED meter.
            level[i] = if (target > level[i]) level[i] + (target - level[i]) * min(1f, dt * 28f)
            else max(target, level[i] - dt * 1.5f)
            if (level[i] >= peak[i]) { peak[i] = level[i]; hold[i] = 0.35f }
            else if (hold[i] > 0f) hold[i] -= dt
            else peak[i] = max(level[i], peak[i] - peakFall * dt)
        }
        if (fresh) frame!!.wave.copyInto(wave)
        else for (i in wave.indices) wave[i] *= 0.88f
    }

    companion object { const val MAX_BARS = 32 }
}

@Composable
fun Visualizer(look: EqLook, style: EqStyle, playing: Boolean, idle: Color, modifier: Modifier = Modifier) {
    val state = remember { VizState() }
    val tick = remember { mutableLongStateOf(0L) }
    val isPlaying by rememberUpdatedState(playing)
    val currentLook by rememberUpdatedState(look)
    LaunchedEffect(Unit) {
        while (true) withFrameNanos { now ->
            state.step(now, currentLook.bars, currentLook.peakFall, isPlaying)
            tick.longValue = now
        }
    }
    Canvas(modifier) {
        if (tick.longValue < 0) return@Canvas // reading the tick redraws every frame
        when (style) {
            EqStyle.LED -> if (look.smooth) smoothBars(state, look, idle) else ledBars(state, look, idle)
            EqStyle.LCD -> lcdPixels(state, look, idle)
            EqStyle.SCOPE -> scope(state, look, idle)
        }
    }
}

/** Keeps segments about 12 dp tall on a tall screen; the skin's count is the minimum. */
private fun DrawScope.segmentsFor(min: Int, target: Float = 12.dp.toPx()) =
    max(min, (size.height / target).toInt()).coerceAtMost(48)

private fun colorAt(look: EqLook, f: Float) = when {
    f < 0.55f -> look.low
    f < 0.8f -> look.mid
    else -> look.high
}

/** Style A: segmented LED columns with a peak cap that holds, then falls. */
private fun DrawScope.ledBars(s: VizState, look: EqLook, idle: Color) {
    val bars = look.bars; val segs = segmentsFor(look.segments)
    val gap = size.width / bars * 0.18f
    val bw = size.width / bars - gap
    val sh = size.height / segs
    val sGap = max(1f, sh * 0.22f)
    for (i in 0 until bars) {
        val x = i * (bw + gap) + gap / 2
        val lit = (s.level[i] * segs).toInt()
        for (j in 0 until segs) {
            val y = size.height - (j + 1) * sh
            val on = j < lit
            drawRect(
                color = if (on) colorAt(look, (j + 0.5f) / segs) else idle.copy(alpha = 0.07f),
                topLeft = Offset(x, y + sGap / 2), size = Size(bw, sh - sGap),
            )
        }
        val py = size.height - s.peak[i] * size.height
        if (s.peak[i] > 0.02f) drawRect(look.peak, Offset(x, min(py, size.height - sh * 0.5f)), Size(bw, max(2f, sh * 0.32f)))
    }
}

/** Style A, smooth variant used by the glass skins: rounded gradient columns. */
private fun DrawScope.smoothBars(s: VizState, look: EqLook, idle: Color) {
    val bars = look.bars
    val gap = size.width / bars * 0.32f
    val bw = size.width / bars - gap
    val r = CornerRadius(bw / 2, bw / 2)
    val brush = Brush.verticalGradient(listOf(look.high, look.mid, look.low), startY = 0f, endY = size.height)
    for (i in 0 until bars) {
        val x = i * (bw + gap) + gap / 2
        drawRoundRect(idle.copy(alpha = 0.08f), Offset(x, 0f), Size(bw, size.height), r)
        val h = max(bw, s.level[i] * size.height)
        drawRoundRect(brush, Offset(x, size.height - h), Size(bw, h), r)
        if (s.peak[i] > 0.02f) {
            val py = size.height - s.peak[i] * size.height - bw * 0.9f
            drawRoundRect(look.peak, Offset(x, max(0f, py)), Size(bw, max(3f, bw * 0.35f)), CornerRadius(bw, bw))
        }
    }
}

/** Style B: a monochrome LCD dot matrix with unlit pixels faintly visible. */
private fun DrawScope.lcdPixels(s: VizState, look: EqLook, idle: Color) {
    val rows = segmentsFor(look.segments, 9.dp.toPx())
    val px = size.height / rows
    val cols = max(look.bars, (size.width / px).toInt())
    val pw = size.width / cols
    val inset = max(1f, px * 0.12f)
    for (c in 0 until cols) {
        val i = c * look.bars / cols
        val lit = (s.level[i] * rows).toInt()
        val peakRow = (s.peak[i] * rows).toInt().coerceAtMost(rows - 1)
        for (r in 0 until rows) {
            val on = r < lit || (r == peakRow && s.peak[i] > 0.04f)
            drawRect(
                color = if (on) look.low else idle.copy(alpha = 0.10f),
                topLeft = Offset(c * pw + inset, size.height - (r + 1) * px + inset),
                size = Size(pw - inset * 2, px - inset * 2),
            )
        }
    }
}

/** Style C: an oscilloscope trace of the waveform being heard, on a faint grid. */
private fun DrawScope.scope(s: VizState, look: EqLook, idle: Color) {
    val grid = idle.copy(alpha = 0.12f)
    for (g in 1 until 4) drawLine(grid, Offset(0f, size.height * g / 4), Offset(size.width, size.height * g / 4), 1f)
    for (g in 1 until 8) drawLine(grid, Offset(size.width * g / 8, 0f), Offset(size.width * g / 8, size.height), 1f)
    var peak = 0.05f
    for (v in s.wave) peak = max(peak, abs(v))
    val gain = min(4f, 0.9f / peak) // keep quiet passages visible
    val path = Path()
    val n = s.wave.size
    for (i in 0 until n) {
        val x = size.width * i / (n - 1)
        val y = size.height / 2 - s.wave[i] * gain * size.height * 0.45f
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    clipRect {
        drawPath(path, look.mid.copy(alpha = 0.25f), style = Stroke(width = 9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, look.mid, style = Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    // A thin level strip along the bottom, with the peak markers.
    val bars = look.bars
    val bw = size.width / bars
    for (i in 0 until bars) {
        val h = s.level[i] * size.height * 0.12f
        drawRect(look.low.copy(alpha = 0.7f), Offset(i * bw + 1, size.height - h), Size(bw - 2, h))
        if (s.peak[i] > 0.02f) drawRect(look.peak, Offset(i * bw + 1, size.height - s.peak[i] * size.height * 0.12f - 2f), Size(bw - 2, 2f))
    }
}
