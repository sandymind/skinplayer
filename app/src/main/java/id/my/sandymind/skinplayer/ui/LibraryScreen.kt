package id.my.sandymind.skinplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.my.sandymind.skinplayer.library.Track
import id.my.sandymind.skinplayer.library.formatSize
import id.my.sandymind.skinplayer.skin.Skin

private enum class Tab { MEDIATOOLS, FAVORITES, SONGS, ARTISTS, ALBUMS }

@Composable
fun LibraryScreen(
    skin: Skin,
    tracks: List<Track>?,
    hasPermission: Boolean,
    currentId: String?,
    playing: Boolean,
    favorites: Set<Long>,
    initialTab: String,
    onTab: (String) -> Unit,
    onAskPermission: () -> Unit,
    /** Plays from the list and stays here; tapping the song already playing pauses / resumes it. */
    onPlay: (List<Track>, Int) -> Unit,
    onToggle: () -> Unit,
    onTrackMenu: (Track) -> Unit,
    onBack: () -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.entries.firstOrNull { it.name == initialTab } ?: Tab.MEDIATOOLS) }
    var group by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    BackHandler { if (group != null) group = null else onBack() }

    val lcd = TextStyle(color = skin.lcdText, fontFamily = skin.font)
    val key = TextStyle(color = skin.keyText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    val all = tracks.orEmpty()
    val q = query.trim()
    val filtered = remember(all, q) {
        if (q.isEmpty()) all else all.filter {
            it.title.contains(q, true) || it.artist.contains(q, true) || it.album.contains(q, true)
        }
    }
    var shownCount by remember { mutableStateOf(0) }
    val unknownArtist = tr("Unknown artist", "Artis tak dikenal")
    val unknownAlbum = tr("Unknown album", "Album tak dikenal")

    SkinBackground(skin) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp)
                .skinBody(skin).padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SkinKey(skin, { if (group != null) group = null else onBack() }, Modifier.size(44.dp), round = true) {
                    GlyphIcon(Glyph.BACK, skin.keyText, 18.dp)
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    group ?: tr("Library", "Pustaka"), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = skin.text, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                )
                Text("$shownCount", style = TextStyle(color = skin.text, fontSize = 13.sp, fontFamily = skin.font))
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tab.entries.forEach { t ->
                    val label = when (t) {
                        Tab.MEDIATOOLS -> "MediaTools"; Tab.FAVORITES -> tr("★ Favorites", "★ Favorit"); Tab.SONGS -> tr("Songs", "Lagu")
                        Tab.ARTISTS -> tr("Artists", "Artis"); Tab.ALBUMS -> "Album"
                    }
                    SkinKey(skin, { tab = t; group = null; onTab(t.name) }, Modifier.height(38.dp), lit = tab == t) {
                        Text(label, style = if (tab == t) key.copy(color = skin.keyLit) else key, modifier = Modifier.padding(horizontal = 16.dp))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            LcdBox(skin, Modifier.fillMaxWidth().weight(1f)) {
                Column(Modifier.fillMaxSize()) {
                    // Search line, drawn as part of the display.
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(skin.lcdText.copy(alpha = 0.1f)).padding(horizontal = 10.dp, vertical = 8.dp)) {
                        if (query.isEmpty()) Text(tr("Search…", "Cari…"), style = lcd.copy(fontSize = 14.sp, color = skin.lcdText.copy(alpha = 0.5f)))
                        BasicTextField(
                            query, { query = it }, singleLine = true,
                            textStyle = lcd.copy(fontSize = 14.sp), cursorBrush = SolidColor(skin.lcdText),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    when {
                        !hasPermission -> Message(lcd, tr("Allow access to your music to see your songs.", "Izinkan akses ke musik agar lagu Anda tampil."),
                            tr("Allow", "Izinkan"), skin, onAskPermission)
                        tracks == null -> Message(lcd, tr("Reading your music…", "Membaca musik…"))
                        else -> {
                            val groupBy: ((Track) -> String)? = when (tab) {
                                Tab.ARTISTS -> { t -> t.artist.ifBlank { unknownArtist } }
                                Tab.ALBUMS -> { t -> t.album.ifBlank { unknownAlbum } }
                                else -> null
                            }
                            if (groupBy != null && group == null) {
                                val groups = remember(filtered, tab) { filtered.groupBy(groupBy).toSortedMap(String.CASE_INSENSITIVE_ORDER).toList() }
                                SideEffect { shownCount = groups.size }
                                if (groups.isEmpty()) Message(lcd, tr("Nothing found.", "Tidak ditemukan."))
                                LazyColumn(Modifier.fillMaxSize()) {
                                    itemsIndexed(groups, key = { _, g -> g.first }) { _, (name, list) ->
                                        LcdRow(skin, lcd, name, tr("${list.size} songs", "${list.size} lagu"), false) { group = name }
                                    }
                                }
                            } else {
                                val list = remember(filtered, tab, group, favorites) {
                                    when {
                                        tab == Tab.MEDIATOOLS -> filtered.filter { it.fromMediaTools }
                                        tab == Tab.FAVORITES -> filtered.filter { it.id in favorites }
                                        groupBy != null -> filtered.filter { groupBy(it) == group }
                                        else -> filtered
                                    }
                                }
                                SideEffect { shownCount = list.size }
                                if (list.isEmpty()) Message(
                                    lcd,
                                    if (tab == Tab.MEDIATOOLS && q.isEmpty()) tr(
                                        "No songs in Music/MediaTools yet. Songs you download with the MediaTools app show up here.",
                                        "Belum ada lagu di Music/MediaTools. Lagu yang diunduh dengan aplikasi MediaTools akan muncul di sini.",
                                    ) else if (tab == Tab.FAVORITES && q.isEmpty()) tr(
                                        "No favorites yet. Tap the ☆ next to a playing song, or long-press a song here.",
                                        "Belum ada favorit. Ketuk ☆ di samping lagu yang diputar, atau tekan lama sebuah lagu di sini.",
                                    ) else tr("Nothing found.", "Tidak ditemukan."),
                                )
                                LazyColumn(Modifier.fillMaxSize()) {
                                    itemsIndexed(list, key = { _, t -> t.id }) { i, t ->
                                        val sub = listOf(t.artist, formatTime(t.durationMs), formatSize(t.sizeBytes)).filter { it.isNotBlank() }.joinToString(" · ")
                                        val isCurrent = t.uri.toString() == currentId
                                        LcdRow(skin, lcd, t.title, sub, isCurrent, nowPlaying = if (isCurrent) playing else null,
                                            onLongClick = { onTrackMenu(t) }) { if (isCurrent) onToggle() else onPlay(list, i) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A menu line on the LCD; the selected one is drawn inverted, like an old phone menu. */
@Composable
fun LcdRow(
    skin: Skin, lcd: TextStyle, title: String, sub: String, selected: Boolean, dim: Boolean = false,
    /** Non-null on the song in the player: bars beside the title, moving while it plays. */
    nowPlaying: Boolean? = null,
    onLongClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val fg = if (selected) skin.lcdBg.copy(alpha = 1f) else skin.lcdText.copy(alpha = if (dim) 0.5f else 1f)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
            .then(if (selected) Modifier.background(skin.lcdText) else Modifier)
            .combinedClickable(onLongClick = onLongClick, onClick = onClick).padding(start = 10.dp, end = if (trailing != null) 4.dp else 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (nowPlaying != null) {
                    NowPlayingBars(fg, nowPlaying)
                    Spacer(Modifier.width(8.dp))
                }
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = lcd.copy(color = fg, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            }
            if (sub.isNotBlank()) Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis, style = lcd.copy(color = fg.copy(alpha = 0.75f), fontSize = 12.sp))
        }
        trailing?.invoke()
    }
}

@Composable
fun Message(lcd: TextStyle, text: String, action: String? = null, skin: Skin? = null, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, style = lcd.copy(fontSize = 14.sp))
        if (action != null && skin != null) {
            Spacer(Modifier.height(14.dp))
            SkinKey(skin, onAction, Modifier.height(42.dp)) {
                Text(action, style = TextStyle(color = skin.keyText, fontSize = 14.sp, fontWeight = FontWeight.Medium), modifier = Modifier.padding(horizontal = 22.dp))
            }
        }
    }
}
