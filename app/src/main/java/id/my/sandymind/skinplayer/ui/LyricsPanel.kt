package id.my.sandymind.skinplayer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.my.sandymind.skinplayer.lyrics.LyricsStatus
import id.my.sandymind.skinplayer.lyrics.RomaLyricsLink
import id.my.sandymind.skinplayer.skin.EqStyle
import id.my.sandymind.skinplayer.skin.Skin
import kotlinx.coroutines.delay

enum class LyricsMode(val key: String) {
    OFF("off"), TOP("top"), OVER("over"), BOTTOM("bottom");
    fun next() = entries[(ordinal + 1) % entries.size]
    companion object { fun of(s: String?) = entries.firstOrNull { it.key == s } ?: OFF }
}

@Composable
fun lyricsModeLabel(m: LyricsMode) = when (m) {
    LyricsMode.OFF -> tr("Lyrics off", "Lirik mati")
    LyricsMode.TOP -> tr("Lyrics on top", "Lirik di atas")
    LyricsMode.OVER -> tr("Lyrics over EQ", "Lirik di atas EQ")
    LyricsMode.BOTTOM -> tr("Lyrics below", "Lirik di bawah")
}

/**
 * The visualizer, alone or combined with RomaLyrics' lyrics: lyrics above it, over it (the
 * equalizer dimmed behind) or below it. In landscape, above/below become left/right.
 */
@Composable
fun VisualizerArea(
    skin: Skin, eqStyle: EqStyle, playing: Boolean, mode: LyricsMode, link: RomaLyricsLink,
    position: () -> Long, lines: Int, textSize: TextUnit, landscape: Boolean, modifier: Modifier = Modifier,
) {
    val viz = @Composable { m: Modifier -> Visualizer(skin.eq, eqStyle, playing, skin.lcdText, m) }
    val lyr = @Composable { m: Modifier -> LyricsPanel(skin, link, position, lines, textSize, m) }
    when (mode) {
        LyricsMode.OFF -> viz(modifier)
        LyricsMode.OVER -> Box(modifier) {
            viz(Modifier.fillMaxSize().alpha(0.3f))
            lyr(Modifier.fillMaxSize())
        }
        LyricsMode.TOP, LyricsMode.BOTTOM -> if (landscape) Row(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (mode == LyricsMode.TOP) lyr(Modifier.weight(1f).fillMaxSize())
            viz(Modifier.weight(1f).fillMaxSize())
            if (mode == LyricsMode.BOTTOM) lyr(Modifier.weight(1f).fillMaxSize())
        } else Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (mode == LyricsMode.TOP) lyr(Modifier.fillMaxWidth())
            viz(Modifier.fillMaxWidth().weight(1f))
            if (mode == LyricsMode.BOTTOM) lyr(Modifier.fillMaxWidth())
        }
    }
}

/** [lines] lyric lines around the one being sung; the current line is bright and bold. */
@Composable
fun LyricsPanel(skin: Skin, link: RomaLyricsLink, position: () -> Long, lines: Int, textSize: TextUnit, modifier: Modifier = Modifier) {
    // A soft halo in the LCD colour keeps the words readable over the equalizer.
    val base = TextStyle(color = skin.lcdText, fontFamily = skin.font, fontSize = textSize, textAlign = TextAlign.Center,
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
            modifier.then(if (tappable) Modifier.clickable {
                if (link.status == LyricsStatus.NO_ACCESS) link.openRomaLyrics(context) else link.openStore(context)
            } else Modifier).padding(8.dp),
            contentAlignment = Alignment.Center,
        ) { Text(msg, style = base.copy(fontSize = 14.sp, color = skin.lcdText.copy(alpha = 0.75f))) }
        return
    }

    val pos by rememberUpdatedState(position)
    var now by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { now = pos(); delay(100) } }
    val all = link.lines
    val idx = if (link.synced) RomaLyricsLink.indexAt(all, now + link.offsetMs) else -1
    val half = lines / 2
    val start = if (link.synced) (idx - half).coerceIn(0, (all.size - lines).coerceAtLeast(0)) else 0

    Column(modifier.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        for (i in start until (start + lines).coerceAtMost(all.size)) {
            val line = all[i]
            val current = i == idx
            val text = line.romanized.ifBlank { line.original }.ifBlank { "♪" }
            Text(
                text, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = base.copy(
                    fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                    color = if (current || !link.synced) skin.lcdText else skin.lcdText.copy(alpha = 0.45f),
                    fontSize = if (current) textSize * 1.15f else textSize,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            // Songs in another script: the original under the romanized current line.
            if (current && line.original.isNotBlank() && line.original != line.romanized) Text(
                line.original, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = base.copy(fontSize = textSize * 0.8f, color = skin.lcdText.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(3.dp))
        }
    }
}
