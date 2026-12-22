package id.my.sandymind.skinplayer.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import id.my.sandymind.skinplayer.skin.EqLook
import id.my.sandymind.skinplayer.skin.Skin
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Comic-book energy: a glowing field eaten away by clusters of dark dots, with sparks around it. */

/** Same numbers every time, so the artwork never changes shape. */
private class Dice(private var x: Int) {
    fun next(): Float { x = (x * 1103515245 + 12345) and 0x7fffffff; return x / 2147483648f }
}

// ── Still pattern behind the screens ──

/** Two streams of energy, across the top right corner and up the left side; the middle stays plain for text. */
private class Stream(val x0: Float, val y0: Float, val cx: Float, val cy: Float, val x1: Float, val y1: Float)
/** Height of the painted picture in screen widths; enough for the lower stream to end by itself. */
private const val TALL = 2.1f
private val STREAMS = listOf(Stream(.52f, -.04f, .86f, .05f, 1.04f, .50f), Stream(-.05f, 1.16f, .10f, 1.52f, .50f, 1.82f))

/** Painted once per size. Two sizes are in use at a time: the screen, and the small preview in the skin list. */
private val painted = object : LinkedHashMap<List<Any>, ImageBitmap>(4, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<List<Any>, ImageBitmap>?) = size > 2
}

/** Sized by the shorter side and hung from the top right, so it stays in place while screens slide and turn. */
fun DrawScope.drawEnergyPattern(skin: Skin) {
    val u = size.minDimension.toInt()
    if (u < 8) return
    val img = painted.getOrPut(listOf(skin.id, u, skin.eq.low, skin.eq.mid)) {
        ImageBitmap(u, (u * TALL).toInt()).also { bmp ->
            CanvasDrawScope().draw(this, layoutDirection, Canvas(bmp), Size(u.toFloat(), u * TALL)) { paintStreams(u.toFloat(), skin) }
        }
    }
    clipRect { drawImage(img, Offset(size.width - u, 0f)) }
}

private class Blob(val x: Float, val y: Float, val off: Float, val a: Float, val b: Float)

private fun DrawScope.paintStreams(u: Float, skin: Skin) {
    val base = skin.background.first().copy(alpha = 1f)
    // Held back, so that light text on top of it stays easy to read.
    fun glow(f: Float) = lerp(base, lerp(skin.eq.low, skin.eq.mid, f), 0.62f)
    val dice = Dice(7)
    for (s in STREAMS) {
        val blobs = List(150) {
            val t = dice.next()
            val off = (dice.next() + dice.next() + dice.next() - 1.5f) / 1.5f
            val a = dice.next()
            val m = 1 - t
            val angle = atan2(2 * m * (s.cy - s.y0) + 2 * t * (s.y1 - s.cy), 2 * m * (s.cx - s.x0) + 2 * t * (s.x1 - s.cx)) + (Math.PI / 2).toFloat()
            Blob(m * m * s.x0 + 2 * t * m * s.cx + t * t * s.x1 + cos(angle) * off * .15f,
                m * m * s.y0 + 2 * t * m * s.cy + t * t * s.y1 + sin(angle) * off * .15f, abs(off), a, dice.next())
        }
        for (p in blobs) if (p.off < .62f)
            drawCircle(glow(max(0f, .55f - p.off) * (.6f + .4f * p.b)), u * (.022f + .040f * p.a) * (1.15f - p.off), Offset(p.x * u, p.y * u))
        blobs.forEachIndexed { i, p ->
            if (i % 5 < 3) drawCircle(base, u * (.010f + .034f * p.b * p.b) * (1.1f - p.off * .5f),
                Offset((p.x + .012f * (p.b - .5f)) * u, (p.y + .02f * (p.a - .5f)) * u))
        }
        for (p in blobs) if (p.off > .45f) drawCircle(glow(.25f + .45f * p.b), u * (.004f + .011f * p.a * p.a), Offset(p.x * u, p.y * u))
    }
}

// ── Equalizer ──

private const val DOTS = 220
private const val CREST = 64
private val dotX = FloatArray(DOTS)
private val dotPhase = FloatArray(DOTS)
private val dotSize = FloatArray(DOTS)
private val dotSpeed = FloatArray(DOTS)
private val crest = FloatArray(CREST + 1)
private val dice = Dice(11).also { d ->
    for (i in 0..CREST) crest[i] = d.next()
    for (i in 0 until DOTS) { dotX[i] = d.next(); dotPhase[i] = d.next(); dotSize[i] = d.next(); dotSpeed[i] = .5f + d.next() }
}

/** The field's height (0–1) at [x] (0–1), flowing smoothly from bar to bar. */
private fun heightAt(level: FloatArray, bars: Int, x: Float): Float {
    val p = (x * bars - .5f).coerceIn(0f, bars - 1.001f)
    val i = p.toInt()
    val f = (p - i).let { it * it * (3 - 2 * it) }
    return max(.05f, level[i] * (1 - f) + level[i + 1] * f)
}

private fun heat(look: EqLook, f: Float) =
    if (f < .55f) lerp(look.low, look.mid, f / .55f) else lerp(look.mid, look.high, ((f - .55f) / .45f).coerceAtMost(1f))

/**
 * Style D: the spectrum as an energy field. Dark dots rise through it and break into sparks above
 * the crest; [flow] is the clock, which runs faster when the music is louder.
 */
internal fun DrawScope.energy(level: FloatArray, flow: Float, look: EqLook, path: Path) {
    val w = size.width; val h = size.height
    val unit = (min(w, h) * .06f).coerceIn(3.dp.toPx(), 13.dp.toPx())
    val lumps = (w / (unit * .8f)).toInt().coerceIn(6, CREST)
    val dots = (w * h / (unit * unit * 2.2f)).toInt().coerceIn(40, DOTS)
    clipRect {
        path.rewind()
        path.moveTo(0f, h)
        val steps = look.bars * 4
        for (i in 0..steps) { val x = i.toFloat() / steps; path.lineTo(x * w, h * (1 - heightAt(level, look.bars, x))) }
        path.lineTo(w, h)
        path.close()
        drawPath(path, Brush.verticalGradient(0f to look.high, .45f to look.mid, 1f to look.low, startY = 0f, endY = h))
        for (i in 0..lumps) {
            val x = i.toFloat() / lumps
            val t = heightAt(level, look.bars, x)
            val r = unit * (.45f + .55f * crest[i])
            drawCircle(heat(look, t), r, Offset(x * w, h * (1 - t) + r * .35f))
        }
        for (i in 0 until dots) {
            val v = (dotPhase[i] + flow * dotSpeed[i]) % 1f
            val t = heightAt(level, look.bars, dotX[i])
            val y = h - v * (t * h * 1.12f + unit * 2.2f)
            val r = unit * (.28f + .85f * dotSize[i] * dotSize[i])
            if (y > h * (1 - t)) drawCircle(look.hollow, r * min(1f, v * 8 + .2f), Offset(dotX[i] * w, y))
            else drawCircle(heat(look, min(1f, t + .15f)), r * .55f * min(1f, (1 - v) * 5), Offset(dotX[i] * w, y))
        }
    }
}
