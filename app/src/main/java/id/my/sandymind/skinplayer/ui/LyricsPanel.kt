package id.my.sandymind.skinplayer.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.my.sandymind.skinplayer.lyrics.LyricsStatus
import id.my.sandymind.skinplayer.lyrics.RomaLyricsLink
import id.my.sandymind.skinplayer.skin.EqStyle
import id.my.sandymind.skinplayer.skin.Skin
import kotlinx.coroutines.delay

enum class LyricsMode(val key: String) {
    OFF("off"), TOP("top"), OVER("over"), BOTTOM("bottom"),
    /** Half and half: lyrics in the top half and the equalizer below, or the other way round. */
    HALF_TOP("half_top"), HALF_BOTTOM("half_bottom");
    fun next() = entries[(ordinal + 1) % entries.size]
    companion object { fun of(s: String?) = entries.firstOrNull { it.key == s } ?: OFF }
}

@Composable
fun lyricsModeLabel(m: LyricsMode) = when (m) {
    LyricsMode.OFF -> tr("Lyrics off", "Lirik mati")
    LyricsMode.TOP -> tr("Lyrics on top", "Lirik di atas")
    LyricsMode.OVER -> tr("Lyrics over EQ", "Lirik di atas EQ")
    LyricsMode.BOTTOM -> tr("Lyrics below", "Lirik di bawah")
    LyricsMode.HALF_TOP -> tr("Lyrics ½ top", "Lirik ½ atas")
    LyricsMode.HALF_BOTTOM -> tr("Lyrics ½ bottom", "Lirik ½ bawah")
}

/**
 * The visualizer, alone or combined with RomaLyrics' lyrics: lyrics above it, over it (the
 * equalizer dimmed behind), below it, or half and half (lyrics in the top or bottom half). The lyrics always take the full width, so in
 * landscape they get bigger instead of sharing the row with the equalizer.
 */
@Composable
fun VisualizerArea(
    skin: Skin, eqStyle: EqStyle, playing: Boolean, mode: LyricsMode, link: RomaLyricsLink,
    position: () -> Long, lines: Int, textSize: TextUnit, landscape: Boolean, modifier: Modifier = Modifier,
    /** Room kept around the lyrics, not the equalizer: left and right, and at the top or bottom of the area. */
    sides: Dp = 0.dp, ends: Dp = 0.dp,
) {
    val viz = @Composable { m: Modifier -> Visualizer(skin.eq, eqStyle, playing, skin.lcdText, m) }
    when (mode) {
        LyricsMode.OFF -> viz(modifier)
        LyricsMode.OVER -> Box(modifier) {
            viz(Modifier.fillMaxSize().alpha(0.3f))
            LyricsPanel(skin, link, position, lines, textSize, Modifier.fillMaxSize().padding(horizontal = sides, vertical = ends), fill = true)
        }
        LyricsMode.TOP, LyricsMode.BOTTOM -> Column(modifier, verticalArrangement = Arrangement.spacedBy(if (landscape) 6.dp else 10.dp)) {
            if (mode == LyricsMode.TOP) LyricsPanel(skin, link, position, lines, textSize, Modifier.fillMaxWidth().padding(start = sides, end = sides, top = ends))
            viz(Modifier.fillMaxWidth().weight(1f))
            if (mode == LyricsMode.BOTTOM) LyricsPanel(skin, link, position, lines, textSize, Modifier.fillMaxWidth().padding(start = sides, end = sides, bottom = ends))
        }
        LyricsMode.HALF_TOP, LyricsMode.HALF_BOTTOM -> Column(modifier, verticalArrangement = Arrangement.spacedBy(if (landscape) 6.dp else 10.dp)) {
            val half = @Composable { LyricsPanel(skin, link, position, lines, textSize, Modifier.fillMaxWidth().weight(1f).padding(start = sides, end = sides,
                top = if (mode == LyricsMode.HALF_TOP) ends else 0.dp, bottom = if (mode == LyricsMode.HALF_BOTTOM) ends else 0.dp), fill = true) }
            if (mode == LyricsMode.HALF_TOP) half()
            viz(Modifier.fillMaxWidth().weight(1f))
            if (mode == LyricsMode.HALF_BOTTOM) half()
        }
    }
}

/** RomaLyrics' "Smooth" motion: an eased 650 ms scroll and a 500 ms line fade. */
private const val SCROLL_MS = 650
private const val FADE_MS = 500

/**
 * About [lines] lyric lines with the one being sung in the middle. Like RomaLyrics, the list
 * glides to the next line and the current line brightens and grows a little. The font follows
 * the width (at least [textSize]); [fill] uses all the height given instead of [lines] lines.
 */
@Composable
fun LyricsPanel(
    skin: Skin, link: RomaLyricsLink, position: () -> Long, lines: Int, textSize: TextUnit,
    modifier: Modifier = Modifier, fill: Boolean = false,
) = BoxWithConstraints(modifier) {
    val size = (maxWidth.value / 26f).coerceIn(textSize.value, 40f).sp
    val density = LocalDensity.current
    val lineDp = with(density) { (size * 1.3f).toDp() }
    val panelH = if (fill && constraints.hasBoundedHeight) maxHeight else lineDp * lines + 8.dp
    // A soft halo in the LCD colour keeps the words readable over the equalizer.
    val base = TextStyle(color = skin.lcdText, fontFamily = skin.font, fontSize = size, textAlign = TextAlign.Center,
        shadow = Shadow(skin.lcdBg.copy(alpha = 1f), Offset.Zero, 12f))
    val context = LocalContext.current

    if (link.status != LyricsStatus.LOADED || link.lines.isEmpty()) {
        val msg = when (link.status) {
            LyricsStatus.NOT_INSTALLED -> tr("Lyrics need the RomaLyrics app.", "Lirik butuh aplikasi RomaLyrics.")
            LyricsStatus.NEEDS_UPDATE -> tr("Update RomaLyrics to see lyrics here.", "Perbarui RomaLyrics agar lirik tampil di sini.")
            LyricsStatus.NO_ACCESS -> tr("Open RomaLyrics and allow notification access.", "Buka RomaLyrics dan izinkan akses notifikasi.")
            LyricsStatus.LOADING -> tr("Looking for lyrics…", "Mencari lirik…")
            LyricsStatus.NOT_FOUND -> tr("No lyrics found for this song.", "Lirik lagu ini tidak ditemukan.")
            LyricsStatus.OFFLINE -> tr("Lyrics not saved and no internet.", "Lirik belum tersimpan dan tidak ada internet.")
            LyricsStatus.OTHER_SONG -> tr("RomaLyrics is following another app's song.", "RomaLyrics sedang mengikuti lagu di aplikasi lain.")
            LyricsStatus.LOADED -> ""
        }
        val tappable = link.status == LyricsStatus.NO_ACCESS || link.status == LyricsStatus.NOT_INSTALLED || link.status == LyricsStatus.NEEDS_UPDATE
        Box(
            Modifier.fillMaxWidth().height(panelH).then(if (tappable) Modifier.clickable {
                if (link.status == LyricsStatus.NO_ACCESS) link.openRomaLyrics(context) else link.openStore(context)
            } else Modifier).padding(8.dp),
            contentAlignment = Alignment.Center,
        ) { Text(msg, style = base.copy(fontSize = 14.sp, color = skin.lcdText.copy(alpha = 0.75f))) }
        return@BoxWithConstraints
    }

    val pos by rememberUpdatedState(position)
    var now by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { now = pos(); delay(100) } }
    val all = link.lines
    val synced = link.synced
    val idx = if (synced) RomaLyricsLink.indexAt(all, now + link.offsetMs) else -1

    val state = rememberLazyListState()
    var placed by remember(all) { mutableStateOf(false) }
    LaunchedEffect(idx, all, panelH) {
        if (!synced) return@LaunchedEffect
        centerOn(state, idx.coerceAtLeast(0), smooth = placed)
        placed = true
    }
    val pad = if (synced) panelH / 2 else 0.dp
    LazyColumn(
        state = state, userScrollEnabled = !synced,
        contentPadding = PaddingValues(top = pad, bottom = pad),
        modifier = Modifier.fillMaxWidth().height(panelH).fadeEdges(if (synced) 0.18f else 0f),
    ) {
        itemsIndexed(all) { i, line ->
            val active = i == idx
            val alpha by animateFloatAsState(if (!synced || active) 1f else 0.45f, tween(FADE_MS, easing = FastOutSlowInEasing), label = "alpha")
            val scale by animateFloatAsState(if (active) 1.06f else 1f, tween(FADE_MS, easing = FastOutSlowInEasing), label = "scale")
            val text = line.romanized.ifBlank { line.original }.ifBlank { "♪" }
            Column(
                Modifier.fillMaxWidth().graphicsLayer { this.alpha = alpha; scaleX = scale; scaleY = scale }.padding(vertical = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(text, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(),
                    style = base.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Normal))
                // Songs in another script: the original under the romanized line.
                if (line.original.isNotBlank() && line.original != text) Text(
                    line.original, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(),
                    style = base.copy(fontSize = size * 0.72f, color = skin.lcdText.copy(alpha = 0.75f)),
                )
            }
        }
    }
}

/** Brings item [index] to the middle of the list: an eased glide when it is near, else a jump. */
private suspend fun centerOn(state: LazyListState, index: Int, smooth: Boolean) {
    fun delta(): Float? {
        val info = state.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return null
        val viewport = info.viewportEndOffset - info.viewportStartOffset
        return (item.offset - info.viewportStartOffset + item.size / 2f) - viewport / 2f
    }
    val d = delta()
    if (d != null && smooth) {
        state.animateScrollBy(d, tween(SCROLL_MS, easing = FastOutSlowInEasing))
    } else {
        if (d == null) state.scrollToItem(index)
        delta()?.let { state.scrollBy(it) }
    }
}

/** Fades the top and bottom [part] of the content out, so cut-off lines melt away. */
private fun Modifier.fadeEdges(part: Float): Modifier = if (part <= 0f) this else this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent, part to Color.Black, 1f - part to Color.Black, 1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

/** What album-art mode shows with the cover. */
enum class ArtLyrics(val key: String) {
    WITH_LYRICS("with"), ART_ONLY("only"), ON_ART("on");
    fun next() = entries[(ordinal + 1) % entries.size]
    companion object { fun of(s: String?) = entries.firstOrNull { it.key == s } ?: WITH_LYRICS }
}

@Composable
fun artLyricsLabel(m: ArtLyrics) = when (m) {
    ArtLyrics.WITH_LYRICS -> tr("Cover + lyrics", "Cover + lirik")
    ArtLyrics.ART_ONLY -> tr("Cover only", "Cover saja")
    ArtLyrics.ON_ART -> tr("Lyrics on cover", "Lirik di atas cover")
}

/** Album-art mode: the big cover where the equalizer was, with lyrics under it or over it. */
@Composable
fun ArtArea(skin: Skin, uri: String?, mode: ArtLyrics, link: RomaLyricsLink, position: () -> Long, modifier: Modifier = Modifier) {
    val cover = @Composable { m: Modifier ->
        AlbumArt(uri, m, 1024) { ArtPlaceholder(skin.lcdText, Modifier.fillMaxSize()) }
    }
    when (mode) {
        ArtLyrics.ART_ONLY -> Box(modifier, contentAlignment = Alignment.Center) {
            cover(Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)))
        }
        ArtLyrics.WITH_LYRICS -> Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                cover(Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)))
            }
            LyricsPanel(skin, link, position, 3, 15.sp, Modifier.fillMaxWidth())
        }
        ArtLyrics.ON_ART -> Box(modifier.clip(RoundedCornerShape(12.dp))) {
            cover(Modifier.fillMaxSize().alpha(0.35f))
            LyricsPanel(skin, link, position, 5, 15.sp, Modifier.fillMaxSize(), fill = true)
        }
    }
}
