package id.my.sandymind.skinplayer.ui

import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.my.sandymind.skinplayer.skin.BodyStyle
import id.my.sandymind.skinplayer.skin.KeyShape
import id.my.sandymind.skinplayer.skin.Skin
import kotlin.math.cos
import kotlin.math.sin

/** The screen behind the device body: a gradient, soft colour blobs (drifting if animated), or an image. */
@Composable
fun SkinBackground(skin: Skin, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    if (LocalSharedBackground.current) return Box(modifier.fillMaxSize(), content = content)
    // The animated value is read only while drawing, so the drift redraws the background
    // without recomposing the screen on every frame.
    val t: State<Float>? = if (skin.animatedBackground) {
        val inf = rememberInfiniteTransition(label = "bg")
        inf.animateFloat(0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    } else null
    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().drawBehind { drawSkinBackground(skin, t?.value ?: 0f) })
        skin.backgroundImage?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        content()
    }
}

fun DrawScope.drawSkinBackground(skin: Skin, t: Float) {
    drawSkinColors(skin, t)
    if (skin.energyPattern) drawEnergyPattern(skin)
}

private fun DrawScope.drawSkinColors(skin: Skin, t: Float) {
    val c = skin.background
    if (c.size <= 2) {
        drawRect(Brush.verticalGradient(if (c.size == 1) listOf(c[0], c[0]) else c))
        return
    }
    drawRect(c[0])
    val blobs = c.drop(1)
    blobs.forEachIndexed { i, color ->
        val a = t + i * 2.1f
        val cx = size.width * (0.5f + 0.38f * cos(a + i).toFloat() * if (i % 2 == 0) 1 else -1)
        val cy = size.height * (0.22f + 0.3f * i + 0.08f * sin(a * 1.3f).toFloat())
        val r = size.maxDimension * 0.55f
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.85f), color.copy(alpha = 0f)), Offset(cx, cy), r), r, Offset(cx, cy))
    }
}

/** The device body (or any skinned panel): brushed metal, frosted glass, or flat plastic. */
fun Modifier.skinBody(skin: Skin, shape: Shape = RoundedCornerShape(36.dp), edge: Boolean = true): Modifier {
    val fill = Brush.verticalGradient(if (skin.body.size == 1) listOf(skin.body[0], skin.body[0]) else skin.body)
    return when (skin.bodyStyle) {
        BodyStyle.METAL -> this
            .clip(shape)
            .background(fill)
            .drawBehind {
                // Fine horizontal brushing, then a soft top highlight.
                var y = 0f
                while (y < size.height) { drawLine(Color.White.copy(alpha = 0.025f), Offset(0f, y), Offset(size.width, y), 1f); y += 3f }
                drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent), 0f, size.height * 0.25f))
            }
            .then(if (edge) Modifier.border(1.5.dp, Brush.verticalGradient(listOf(skin.edge, skin.edge.copy(alpha = 0.2f))), shape) else Modifier)
        BodyStyle.GLASS -> this
            .clip(shape)
            .background(fill)
            .drawBehind {
                drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent, Color.White.copy(alpha = 0.06f)),
                    Offset.Zero, Offset(size.width, size.height)))
            }
            .then(if (edge) Modifier.border(1.2.dp, Brush.linearGradient(listOf(skin.edge, skin.edge.copy(alpha = 0.05f), skin.edge.copy(alpha = 0.5f))), shape) else Modifier)
        BodyStyle.FLAT -> this.clip(shape).background(fill).then(if (edge) Modifier.border(1.dp, skin.edge, shape) else Modifier)
    }
}

/** true in the Home / Play / Library look: screens fill the display edge to edge, like a music app. */
val LocalFullScreen = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * true for Home, Play and Library: the background and body are drawn once behind them and their bar.
 * Drawn per page they ended at the page's height, which left a visible seam above the bar.
 */
val LocalSharedBackground = androidx.compose.runtime.staticCompositionLocalOf { false }

/** A screen's body: edge to edge with square corners in the new look, a rounded device on the background in the classic one. */
@Composable
fun Modifier.screenFrame(skin: Skin, ime: Boolean = false): Modifier {
    val keyboard = if (ime) Modifier.imePadding() else Modifier
    return if (LocalFullScreen.current)
        fillMaxSize().then(if (LocalSharedBackground.current) Modifier else Modifier.skinBody(skin, androidx.compose.ui.graphics.RectangleShape, edge = false)).systemBarsPadding().then(keyboard)
            .padding(start = 16.dp, end = 16.dp, top = 8.dp)
    else fillMaxSize().systemBarsPadding().then(keyboard).padding(horizontal = 14.dp, vertical = 10.dp).skinBody(skin).padding(16.dp)
}

/** The display window. */
@Composable
fun LcdBox(skin: Skin, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(if (skin.lcdGlass) 22.dp else 10.dp)
    Box(
        modifier
            .clip(shape)
            .background(skin.lcdBg)
            .drawBehind {
                if (!skin.lcdGlass) {
                    // Inset shadow along the top and left, like a recessed screen.
                    drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent), 0f, 18f))
                    drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.2f), Color.Transparent), 0f, 12f))
                }
            }
            .border(1.dp, if (skin.lcdGlass) Color.White.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.5f), shape)
            .padding(12.dp),
        content = content,
    )
}

fun keyShapeOf(skin: Skin, round: Boolean = false): Shape = when {
    round && skin.keyShape != KeyShape.SQUARE -> CircleShape
    skin.keyShape == KeyShape.SQUARE -> RoundedCornerShape(8.dp)
    else -> RoundedCornerShape(50)
}

@Composable
fun SkinKey(
    skin: Skin,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    round: Boolean = false,
    lit: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = keyShapeOf(skin, round)
    val bg = if (skin.bodyStyle == BodyStyle.METAL)
        Brush.verticalGradient(listOf(lerp(skin.keyBg, Color.White, 0.12f), skin.keyBg, lerp(skin.keyBg, Color.Black, 0.18f)))
    else Brush.verticalGradient(listOf(skin.keyBg, skin.keyBg))
    Box(
        modifier
            .clip(shape)
            .background(bg)
            .border(if (lit) 1.5.dp else 1.dp, if (lit) skin.accent else skin.edge.copy(alpha = 0.6f), shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

fun lerp(a: Color, b: Color, f: Float) = Color(
    a.red + (b.red - a.red) * f, a.green + (b.green - a.green) * f, a.blue + (b.blue - a.blue) * f, a.alpha,
)

enum class Glyph { PREV, PLAY, PAUSE, NEXT, BACK, STAR, STAR_OPEN, PLUS, CHECK }

/** Simple drawn transport glyphs, so the app needs no icon library. */
@Composable
fun GlyphIcon(glyph: Glyph, color: Color, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        fun tri(x0: Float, x1: Float) = Path().apply { moveTo(x0, 0f); lineTo(x1, h / 2); lineTo(x0, h); close() }
        when (glyph) {
            Glyph.PLAY -> drawPath(tri(w * 0.15f, w * 0.95f), color)
            Glyph.PAUSE -> {
                drawRoundRect(color, Offset(w * 0.15f, 0f), Size(w * 0.25f, h), CornerRadius(w * 0.05f))
                drawRoundRect(color, Offset(w * 0.6f, 0f), Size(w * 0.25f, h), CornerRadius(w * 0.05f))
            }
            Glyph.NEXT -> { drawPath(tri(0f, w * 0.75f), color); drawRect(color, Offset(w * 0.78f, 0f), Size(w * 0.16f, h)) }
            Glyph.PREV -> { drawPath(tri(w, w * 0.25f), color); drawRect(color, Offset(w * 0.06f, 0f), Size(w * 0.16f, h)) }
            Glyph.STAR, Glyph.STAR_OPEN -> {
                val star = Path().apply {
                    for (i in 0 until 10) {
                        val r = if (i % 2 == 0) w / 2 else w * 0.21f
                        val a = Math.PI * (i / 5.0) - Math.PI / 2
                        val x = w / 2 + r * Math.cos(a).toFloat(); val y = h * 0.53f + r * Math.sin(a).toFloat()
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    close()
                }
                if (glyph == Glyph.STAR) drawPath(star, color)
                else drawPath(star, color, style = Stroke(width = w * 0.09f, join = StrokeJoin.Round))
            }
            Glyph.PLUS -> {
                val t = w * 0.14f
                drawRoundRect(color, Offset(0f, (h - t) / 2), Size(w, t), CornerRadius(t / 2))
                drawRoundRect(color, Offset((w - t) / 2, 0f), Size(t, h), CornerRadius(t / 2))
            }
            Glyph.CHECK -> drawPath(
                Path().apply { moveTo(w * 0.08f, h * 0.55f); lineTo(w * 0.38f, h * 0.85f); lineTo(w * 0.94f, h * 0.18f) }, color,
                style = Stroke(width = w * 0.14f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            Glyph.BACK -> drawPath(Path().apply { moveTo(w * 0.7f, 0f); lineTo(w * 0.2f, h / 2); lineTo(w * 0.7f, h); lineTo(w * 0.7f, h * 0.72f); lineTo(w * 0.48f, h / 2); lineTo(w * 0.7f, h * 0.28f); close() }, color)
        }
    }
}

/**
 * Three little bars bouncing next to the song that is playing; they stand still when paused.
 */
@Composable
fun NowPlayingBars(color: Color, playing: Boolean, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "bars")
    val phase = t.animateFloat(0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(900, easing = LinearEasing)), label = "phase")
    Canvas(modifier.size(14.dp)) {
        val bw = size.width / 4.6f
        for (i in 0 until 3) {
            // Read the animation only while playing, so a paused row doesn't redraw every frame.
            val f = if (playing) 0.35f + 0.65f * ((sin(phase.value + i * 2.1f) + 1f) / 2f) else 0.3f + i * 0.2f
            val bh = size.height * f
            drawRoundRect(color, Offset(i * bw * 1.8f, size.height - bh), Size(bw, bh), CornerRadius(bw / 3))
        }
    }
}

/** A thin progress bar you can tap or drag to seek. */
@Composable
fun SeekBar(fraction: Float, track: Color, fill: Color, onSeek: (Float) -> Unit, modifier: Modifier = Modifier) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val shown = if (dragging) dragFraction else fraction
    Canvas(
        modifier
            .fillMaxWidth()
            .height(22.dp)
            .pointerInput(Unit) { detectTapGestures { onSeek((it.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true; dragFraction = (it.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = { dragging = false; onSeek(dragFraction) },
                    onDragCancel = { dragging = false },
                ) { change, _ -> dragFraction = (change.position.x / size.width).coerceIn(0f, 1f) }
            }
    ) {
        val h = 5.dp.toPx(); val y = (size.height - h) / 2
        drawRoundRect(track, Offset(0f, y), Size(size.width, h), CornerRadius(h / 2))
        drawRoundRect(fill, Offset(0f, y), Size(size.width * shown.coerceIn(0f, 1f), h), CornerRadius(h / 2))
        drawCircle(fill, 7.dp.toPx(), Offset(size.width * shown.coerceIn(0f, 1f), size.height / 2))
    }
}
