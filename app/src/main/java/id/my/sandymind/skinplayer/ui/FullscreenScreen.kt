package id.my.sandymind.skinplayer.ui

import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material.icons.rounded.StayCurrentLandscape
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.Icons
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.my.sandymind.skinplayer.lyrics.RomaLyricsLink
import id.my.sandymind.skinplayer.skin.EqStyle
import id.my.sandymind.skinplayer.skin.Skin
import kotlinx.coroutines.delay

/**
 * The equalizer filling the screen, portrait or landscape. Controls stay hidden; one tap shows
 * them and they fade out again after a few seconds without a touch.
 */
@Composable
fun FullscreenScreen(
    skin: Skin, player: PlayerUi?, eqStyle: EqStyle, onCycleEq: () -> Unit,
    lyricsMode: LyricsMode, onCycleLyrics: () -> Unit, link: RomaLyricsLink,
    onRotate: () -> Unit, onExit: () -> Unit,
    /** Release year of the song playing; 0 hides it. */
    year: Int = 0,
) {
    BackHandler(onBack = onExit)
    val landscape = LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    var visible by remember { mutableStateOf(true) }
    var touches by remember { mutableIntStateOf(0) }
    val poke = { visible = true; touches++ }
    LaunchedEffect(visible, touches) { if (visible) { delay(3_500); visible = false } }
    LaunchedEffect(player, player?.playing) { while (player != null) { player.tick(); delay(500) } }

    val key = TextStyle(color = skin.keyText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    SkinBackground(skin) {
        Box(
            Modifier.fillMaxSize().background(skin.lcdBg)
                .pointerInput(Unit) { detectTapGestures { if (visible) visible = false else poke() } },
        ) {
            VisualizerArea(
                skin, eqStyle, player?.playing == true, lyricsMode, link,
                position = { player?.positionNow() ?: 0L },
                lines = if (landscape) 3 else 5, textSize = if (landscape) 22.sp else 20.sp,
                landscape = landscape, modifier = Modifier.fillMaxSize(),
                // The equalizer runs to every edge of the display; only the words keep clear of them.
                sides = if (landscape) 40.dp else 18.dp, ends = if (landscape) 18.dp else 36.dp,
            )
        }
        AnimatedVisibility(visible, enter = fadeIn(tween(200)), exit = fadeOut(tween(600)), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                // Top: what is playing.
                Column(
                    Modifier.fillMaxWidth().align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)))
                        .padding(horizontal = 18.dp, vertical = 22.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AlbumArt(player?.mediaId, Modifier.size(48.dp).clip(RoundedCornerShape(6.dp))) {
                            ArtPlaceholder(Color.White, Modifier.fillMaxSize())
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(player?.title.orEmpty(), maxLines = 1, style = TextStyle(color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold), modifier = Modifier.basicMarquee())
                            // The year stays whole; a long artist name is cut short first.
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val sub = TextStyle(color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                                Text(player?.artist.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis, style = sub, modifier = Modifier.weight(1f, fill = false))
                                if (year > 0 && player?.mediaId != null) Text((if (player.artist.isNotBlank()) " · " else "") + year, maxLines = 1, softWrap = false, style = sub)
                            }
                        }
                    }
                }
                // Bottom, within thumb reach: seek, transport, then back and the switches.
                Column(
                    Modifier.fillMaxWidth().align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f))))
                        .padding(horizontal = 22.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val dur = player?.durationMs ?: 0L
                    val pos = (player?.positionMs ?: 0L).coerceIn(0L, dur.coerceAtLeast(0L))
                    SeekBar(if (dur > 0) pos.toFloat() / dur else 0f, Color.White.copy(alpha = 0.3f), Color.White,
                        { f -> if (dur > 0) player?.seekTo((f * dur).toLong()); poke() }, Modifier.widthIn(max = 640.dp))
                    Row(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                        Text(formatTime(pos), style = TextStyle(color = Color.White, fontSize = 12.sp))
                        Spacer(Modifier.weight(1f))
                        Text(formatTime(dur), style = TextStyle(color = Color.White, fontSize = 12.sp))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
                        SkinKey(skin, { player?.previous(); poke() }, Modifier.size(width = 84.dp, height = 54.dp)) { GlyphIcon(Glyph.PREV, skin.keyText, 18.dp) }
                        SkinKey(skin, { player?.toggle(); poke() }, Modifier.size(70.dp), round = true, lit = player?.playing == true) {
                            GlyphIcon(if (player?.playing == true) Glyph.PAUSE else Glyph.PLAY, skin.keyText, 24.dp)
                        }
                        SkinKey(skin, { player?.next(); poke() }, Modifier.size(width = 84.dp, height = 54.dp)) { GlyphIcon(Glyph.NEXT, skin.keyText, 18.dp) }
                    }
                    Spacer(Modifier.height(12.dp))
                    // Icons only; the mode they switch to shows for a moment above them.
                    val eqName = when (eqStyle) { EqStyle.LED -> "EQ: LED"; EqStyle.LCD -> "EQ: LCD"; EqStyle.SCOPE -> tr("EQ: Scope", "EQ: Osiloskop"); EqStyle.ENERGY -> tr("EQ: Energy", "EQ: Energi") }
                    val lyricsName = lyricsModeLabel(lyricsMode)
                    var hint by remember { mutableStateOf<String?>(null) }
                    LaunchedEffect(hint) { if (hint != null) { kotlinx.coroutines.delay(1500); hint = null } }
                    Text(when (hint) { "eq" -> eqName; "lyrics" -> lyricsName; else -> "" }, style = key.copy(color = Color.White), modifier = Modifier.height(20.dp))
                    val dim = Color.White.copy(alpha = 0.5f)
                    Row(Modifier.widthIn(max = 480.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        IconKey(Icons.AutoMirrored.Rounded.ArrowBack, tr("Back", "Kembali"), Color.White, size = 24.dp) { onExit() }
                        IconKey(Icons.Rounded.Equalizer, eqName, Color.White, size = 24.dp) { onCycleEq(); hint = "eq"; poke() }
                        IconKey(Icons.Rounded.Lyrics, lyricsName, if (lyricsMode != LyricsMode.OFF) Color.White else dim, size = 24.dp) { onCycleLyrics(); hint = "lyrics"; poke() }
                        IconKey(if (landscape) Icons.Rounded.StayCurrentPortrait else Icons.Rounded.StayCurrentLandscape,
                            if (landscape) tr("Portrait", "Tegak") else tr("Landscape", "Mendatar"), Color.White, size = 24.dp) { onRotate(); poke() }
                    }
                }
            }
        }
    }
}
