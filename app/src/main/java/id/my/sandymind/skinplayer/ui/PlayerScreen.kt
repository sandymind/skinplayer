package id.my.sandymind.skinplayer.ui

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Album
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import id.my.sandymind.skinplayer.skin.EqStyle
import id.my.sandymind.skinplayer.skin.Skin
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PlayerScreen(
    skin: Skin,
    player: PlayerUi?,
    eqStyle: EqStyle,
    onCycleEq: () -> Unit,
    startList: () -> List<id.my.sandymind.skinplayer.library.Track>,
    onLibrary: () -> Unit,
    onPlaylists: () -> Unit,
    lyricsMode: LyricsMode,
    onCycleLyrics: () -> Unit,
    link: id.my.sandymind.skinplayer.lyrics.RomaLyricsLink,
    onFullscreen: () -> Unit,
    onArt: () -> Unit,
    favorite: Boolean,
    onFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onSkins: () -> Unit,
    onAbout: () -> Unit,
    /** false: the Home / Play / Library look, with [navBar] at the bottom and no keypad. */
    classic: Boolean = true,
    onSettings: () -> Unit = onAbout,
    navBar: @Composable () -> Unit = {},
    /** Album-art mode: the cover takes the equalizer's place and the equalizer shrinks beside the title. */
    artMode: Boolean = false,
    artLyrics: ArtLyrics = ArtLyrics.WITH_LYRICS,
    onArtMode: () -> Unit = {},
    onCycleArtLyrics: () -> Unit = {},
    /** The playlist being played, if any; swiping up lists it (otherwise the songs coming next). */
    queueName: String? = null,
    /** Release year of the song playing; 0 hides it. */
    year: Int = 0,
) {
    var clock by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val f = SimpleDateFormat("HH:mm", Locale.getDefault())
        while (true) { clock = f.format(Date()); delay(5_000) }
    }
    LaunchedEffect(player, player?.playing) {
        while (player != null) { player.tick(); delay(if (player.playing) 250 else 1000) }
    }
    // Briefly show the equalizer style's name on the LCD when it changes.
    var eqLabelUntil by remember { mutableStateOf(0L) }
    var showQueue by remember { mutableStateOf(false) }
    var showCast by remember { mutableStateOf(false) }
    // And the lyrics layout's name, now that there are six to step through.
    var lyricsLabelUntil by remember { mutableStateOf(0L) }
    var now by remember { mutableStateOf(0L) }
    LaunchedEffect(eqLabelUntil, lyricsLabelUntil) {
        while (true) {
            now = System.currentTimeMillis()
            val next = listOf(eqLabelUntil, lyricsLabelUntil).filter { it > now }.minOrNull() ?: break
            delay(next - now)
        }
    }

    val lcd = TextStyle(color = skin.lcdText, fontFamily = skin.font)
    val body = TextStyle(color = skin.text)

    SkinBackground(skin) {
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .skinBody(skin)
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            // Status line on the body, above the screen.
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("SKINPLAYER", style = body.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp))
                Spacer(Modifier.weight(1f))
                Text(clock, style = body.copy(fontSize = 12.sp, fontFamily = skin.font))
                if (!classic) IconKey(Icons.Rounded.Settings, tr("Settings", "Setelan"), skin.text, size = 22.dp, box = 36.dp, onClick = onSettings)
            }
            Spacer(Modifier.height(10.dp))

            LcdBox(skin, Modifier.fillMaxWidth().weight(1f).then(if (classic) Modifier else Modifier.pointerInput(Unit) {
                var dy = 0f
                detectVerticalDragGestures(onDragStart = { dy = 0f }, onDragEnd = { if (dy < -120f) showQueue = true }) { _, d -> dy += d }
            })) {
                Column(Modifier.fillMaxSize()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (player?.playing == true) "▶" else "❚❚",
                            style = lcd.copy(fontSize = 11.sp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (player != null && player.count > 0) "%02d/%02d".format(player.index + 1, player.count) else "--/--",
                            style = lcd.copy(fontSize = 11.sp),
                        )
                        Spacer(Modifier.weight(1f))
                        if (player?.shuffle == true) Text(tr("SHUF", "ACAK"), style = lcd.copy(fontSize = 11.sp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when (player?.repeat) { Player.REPEAT_MODE_ONE -> tr("RPT 1", "ULANG 1"); Player.REPEAT_MODE_ALL -> tr("RPT", "ULANG"); else -> "" },
                            style = lcd.copy(fontSize = 11.sp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    // Cover next to the title; tapping it opens the tag editor.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val hasSong = player?.mediaId != null
                        if (artMode) Box(
                            Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(skin.lcdText.copy(alpha = 0.08f))
                                .clickable { onCycleEq(); eqLabelUntil = System.currentTimeMillis() + 1200 }.padding(4.dp)
                        ) { Visualizer(skin.eq, eqStyle, player?.playing == true, skin.lcdText, Modifier.fillMaxSize()) }
                        else AlbumArt(
                            player?.mediaId,
                            Modifier.size(56.dp).clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = hasSong, onClick = onArt),
                        ) { ArtPlaceholder(skin.lcdText, Modifier.fillMaxSize()) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                        val title = player?.title?.ifBlank { null } ?: tr("No song selected", "Belum ada lagu")
                        Text(
                            title, maxLines = 1,
                            style = lcd.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                            modifier = Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1500),
                        )
                        // The year stays whole; a long artist name is cut short first.
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                player?.artist?.ifBlank { null } ?: if (player?.count == 0 || player == null) tr("Open the library to pick music", "Buka pustaka untuk memilih lagu") else "",
                                maxLines = 1, overflow = TextOverflow.Ellipsis, style = lcd.copy(fontSize = 13.sp), modifier = Modifier.weight(1f, fill = false),
                            )
                            if (year > 0 && player?.mediaId != null) Text(
                                (if (player.artist.isNotBlank()) " · " else "") + year,
                                maxLines = 1, softWrap = false, style = lcd.copy(fontSize = 13.sp),
                            )
                        }
                        }
                        if (hasSong) {
                            Spacer(Modifier.width(6.dp))
                            if (classic) LcdIcon(if (favorite) Glyph.STAR else Glyph.STAR_OPEN, skin.lcdText, onFavorite)
                            LcdIcon(Glyph.PLUS, skin.lcdText, onAddToPlaylist)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier.fillMaxWidth().weight(1f)
                            .clickable(remember { MutableInteractionSource() }, indication = null) {
                                onCycleEq(); eqLabelUntil = System.currentTimeMillis() + 1200
                            }
                    ) {
                        if (artMode) ArtArea(skin, player?.mediaId, artLyrics, link, { player?.positionNow() ?: 0L }, Modifier.fillMaxSize())
                        else VisualizerArea(
                            skin, eqStyle, player?.playing == true, lyricsMode, link,
                            position = { player?.positionNow() ?: 0L }, lines = 5, textSize = 15.sp,
                            landscape = false, modifier = Modifier.fillMaxSize(),
                        )
                        if (lyricsLabelUntil > now) Text(
                            (if (artMode) artLyricsLabel(artLyrics) else lyricsModeLabel(lyricsMode)).uppercase(),
                            style = lcd.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                            modifier = Modifier.align(Alignment.TopStart),
                        )
                        if (eqLabelUntil > now) Text(
                            when (eqStyle) { EqStyle.LED -> "LED BAR"; EqStyle.LCD -> tr("LCD PIXEL", "LCD PIKSEL"); EqStyle.SCOPE -> tr("SCOPE", "OSILOSKOP") },
                            style = lcd.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                            modifier = Modifier.align(Alignment.TopEnd),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    val dur = player?.durationMs ?: 0L
                    val pos = (player?.positionMs ?: 0L).coerceIn(0L, dur.coerceAtLeast(0L))
                    SeekBar(
                        fraction = if (dur > 0) pos.toFloat() / dur else 0f,
                        track = skin.lcdText.copy(alpha = 0.22f), fill = skin.lcdText,
                        onSeek = { f -> if (dur > 0) player?.seekTo((f * dur).toLong()) },
                    )
                    Row(Modifier.fillMaxWidth()) {
                        Text(formatTime(pos), style = lcd.copy(fontSize = 12.sp))
                        Spacer(Modifier.weight(1f))
                        Text(formatTime(dur), style = lcd.copy(fontSize = 12.sp))
                    }
                }
            }

            if (!classic) {
                // Small switches above the transport, then the transport itself, like a music app.
                val dim = skin.text.copy(alpha = 0.45f)
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    IconKey(if (favorite) Icons.Rounded.Star else Icons.Rounded.StarOutline, tr("Favorite", "Favorit"), skin.text, size = 24.dp, onClick = onFavorite)
                    val lyricsOn = if (artMode) artLyrics != ArtLyrics.ART_ONLY else lyricsMode != LyricsMode.OFF
                    IconKey(Icons.Rounded.Lyrics, tr("Lyrics", "Lirik"), if (lyricsOn) skin.text else dim, size = 24.dp) {
                        if (artMode) onCycleArtLyrics() else onCycleLyrics(); lyricsLabelUntil = System.currentTimeMillis() + 1500
                    }
                    IconKey(Icons.Rounded.Album, tr("Album art", "Album art"), if (artMode) skin.text else dim, size = 24.dp) {
                        onArtMode(); lyricsLabelUntil = System.currentTimeMillis() + 1500
                    }
                    IconKey(Icons.Rounded.Fullscreen, tr("Full screen", "Layar penuh"), skin.text, size = 26.dp, onClick = onFullscreen)
                    val castTo = id.my.sandymind.skinplayer.cast.CastState.device
                    IconKey(if (castTo != null) Icons.Rounded.CastConnected else Icons.Rounded.Cast, "Cast", if (castTo != null) skin.text else dim, size = 22.dp) { showCast = true }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    IconKey(Icons.Rounded.Shuffle, tr("Shuffle", "Acak"), if (player?.shuffle == true) skin.text else dim, size = 26.dp) { player?.toggleShuffle() }
                    IconKey(Icons.Rounded.SkipPrevious, tr("Previous", "Sebelumnya"), skin.text, size = 36.dp, box = 56.dp) { player?.previous() }
                    SkinKey(skin, { player?.toggle(startList) }, Modifier.size(68.dp), round = true, lit = player?.playing == true) {
                        GlyphIcon(if (player?.playing == true) Glyph.PAUSE else Glyph.PLAY, skin.keyText, 26.dp)
                    }
                    IconKey(Icons.Rounded.SkipNext, tr("Next", "Berikutnya"), skin.text, size = 36.dp, box = 56.dp) { player?.next() }
                    IconKey(if (player?.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, tr("Repeat", "Ulang"),
                        if (player?.repeat != Player.REPEAT_MODE_OFF) skin.text else dim, size = 26.dp) { player?.cycleRepeat() }
                }
                navBar()
            } else {
            Spacer(Modifier.height(14.dp))
            // Transport keys.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                SkinKey(skin, { player?.previous() }, Modifier.weight(1f).height(54.dp)) { GlyphIcon(Glyph.PREV, skin.keyText, 20.dp) }
                SkinKey(skin, { player?.toggle(startList) }, Modifier.size(68.dp), round = true, lit = player?.playing == true) {
                    GlyphIcon(if (player?.playing == true) Glyph.PAUSE else Glyph.PLAY, skin.keyText, 26.dp)
                }
                SkinKey(skin, { player?.next() }, Modifier.weight(1f).height(54.dp)) { GlyphIcon(Glyph.NEXT, skin.keyText, 20.dp) }
            }
            Spacer(Modifier.height(12.dp))
            // A 3×3 keypad, like the number keys of an old phone.
            val key = body.copy(color = skin.keyText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            val rows = listOf(
                listOf(
                    Triple(tr("Library", "Pustaka"), onLibrary, false),
                    Triple("Playlist", onPlaylists, false),
                    Triple(tr("Lyrics", "Lirik"), { onCycleLyrics(); lyricsLabelUntil = System.currentTimeMillis() + 1500 }, lyricsMode != LyricsMode.OFF),
                ),
                listOf(
                    Triple(tr("Shuffle", "Acak"), { player?.toggleShuffle(); Unit }, player?.shuffle == true),
                    Triple(tr("Repeat", "Ulang"), { player?.cycleRepeat(); Unit }, player?.repeat != Player.REPEAT_MODE_OFF),
                    Triple("EQ", { onCycleEq(); eqLabelUntil = System.currentTimeMillis() + 1200 }, false),
                ),
                listOf(
                    Triple(tr("Full screen", "Layar penuh"), onFullscreen, false),
                    Triple("Skin", onSkins, false),
                    Triple(tr("Settings", "Setelan"), onAbout, false),
                ),
            )
            rows.forEachIndexed { r, row ->
                if (r > 0) Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (label, action, lit) -> SoftKey(skin, label, key, action, Modifier.weight(1f), lit = lit) }
                }
            }
            }
        }
        if (player != null) QueueSheet(skin, player, queueName, showQueue) { showQueue = false }
        if (showCast) CastDialog(skin) { showCast = false }
    }
}

/** A small tappable icon on the LCD (favourite star, add to playlist). */
@Composable
private fun LcdIcon(glyph: Glyph, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { GlyphIcon(glyph, color, 20.dp) }
}

@Composable
private fun SoftKey(skin: Skin, label: String, style: TextStyle, onClick: () -> Unit, modifier: Modifier, lit: Boolean = false) {
    SkinKey(skin, onClick, modifier.height(42.dp), lit = lit) {
        Text(label, style = if (lit) style.copy(color = skin.keyLit) else style, maxLines = 1)
    }
}
