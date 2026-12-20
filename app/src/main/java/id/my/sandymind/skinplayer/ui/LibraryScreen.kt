package id.my.sandymind.skinplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import id.my.sandymind.skinplayer.playback.PlayStats
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.my.sandymind.skinplayer.library.Track
import id.my.sandymind.skinplayer.library.formatSize
import id.my.sandymind.skinplayer.playlist.Playlist
import id.my.sandymind.skinplayer.playlist.PlaylistMatcher
import id.my.sandymind.skinplayer.skin.Skin

/** How song lists are ordered. */
enum class SongSort(val key: String) {
    ORDER("order"), ACTIVITY("activity"), SAVED("saved"), PLAYED("played"), TITLE("title");
    companion object {
        fun of(s: String?, default: SongSort = ACTIVITY) = entries.firstOrNull { it.key == s } ?: default
        /** The library has no "own order"; playlists do. */
        val forLibrary = entries - ORDER
    }
}

@Composable
fun songSortLabel(s: SongSort) = when (s) {
    SongSort.ORDER -> tr("Playlist order", "Urutan playlist")
    SongSort.ACTIVITY -> tr("Recent activity", "Aktivitas terbaru")
    SongSort.SAVED -> tr("Recently saved", "Baru disimpan")
    SongSort.PLAYED -> tr("Recently played", "Baru diputar")
    SongSort.TITLE -> tr("Title A–Z", "Judul A–Z")
}

/** Newest first by the time it was saved, last played, or whichever of the two is later. */
fun List<Track>.sortedBy(sort: SongSort): List<Track> {
    fun played(t: Track) = PlayStats.get(t.uri.toString()).lastPlayed
    return when (sort) {
        SongSort.SAVED -> sortedByDescending { it.dateAdded }
        SongSort.PLAYED -> sortedWith(compareByDescending<Track> { played(it) }.thenByDescending { it.dateAdded })
        SongSort.ACTIVITY -> sortedByDescending { maxOf(it.dateAdded * 1000, played(it)) }
        SongSort.TITLE -> sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        SongSort.ORDER -> this
    }
}

private enum class Tab { FOLDER, PLAYLISTS, FAVORITES, PODCASTS, SONGS, ARTISTS, ALBUMS, OTHERS }

/**
 * The library. Every tab but "Others" reads only the library folder (Music/MediaTools unless
 * changed in settings); "Others" lists the other folders that hold audio.
 */
@Composable
fun LibraryScreen(
    skin: Skin,
    tracks: List<Track>?,
    folder: String,
    hasPermission: Boolean,
    currentId: String?,
    playing: Boolean,
    favorites: Set<Long>,
    playlists: List<Playlist>,
    initialTab: String,
    sort: SongSort,
    onSort: (SongSort) -> Unit,
    onTab: (String) -> Unit,
    onAskPermission: () -> Unit,
    /** Plays from the list and stays here; tapping the song already playing pauses / resumes it. */
    onPlay: (List<Track>, Int) -> Unit,
    onToggle: () -> Unit,
    onTrackMenu: (Track) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onManagePlaylists: () -> Unit,
    onSettings: (() -> Unit)?,
    /** Classic look only: a back key in the bottom bar. */
    onBack: (() -> Unit)?,
    navBar: (@Composable () -> Unit)?,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.entries.firstOrNull { it.name == initialTab } ?: Tab.FOLDER) }
    var group by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    BackHandler(enabled = group != null || onBack != null) { if (group != null) group = null else onBack?.invoke() }

    val lcd = TextStyle(color = skin.lcdText, fontFamily = skin.font)
    val key = TextStyle(color = skin.keyText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    val all = tracks.orEmpty()
    val inLib = remember(all, folder) { all.filter { it.folder.startsWith(folder, ignoreCase = true) } }
    val q = query.trim()
    fun List<Track>.search() = if (q.isEmpty()) this else filter {
        it.title.contains(q, true) || it.artist.contains(q, true) || it.album.contains(q, true)
    }
    var shownCount by remember { mutableStateOf(0) }
    var pickingSort by remember { mutableStateOf(false) }
    val statsVersion = PlayStats.version
    val unknownArtist = tr("Unknown artist", "Artis tak dikenal")
    val unknownAlbum = tr("Unknown album", "Album tak dikenal")
    val folderName = folderLabel(folder)

    SkinBackground(skin) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp).skinBody(skin).padding(16.dp)) {
            TitleBar(skin, group?.let { if (tab == Tab.OTHERS) folderLabel(it) else it } ?: tr("Library", "Pustaka"), onSettings) {
                Text("$shownCount", style = TextStyle(color = skin.text, fontSize = 13.sp, fontFamily = skin.font), modifier = Modifier.padding(end = 6.dp))
            }
            Spacer(Modifier.height(10.dp))
            LcdBox(skin, Modifier.fillMaxWidth().weight(1f)) {
                Column(Modifier.fillMaxSize()) {
                    if (tab != Tab.PLAYLISTS) {
                        SearchSortRow(skin, query, { query = it }, sort) { pickingSort = true }
                        Spacer(Modifier.height(8.dp))
                    }
                    when {
                        !hasPermission -> Message(lcd, tr("Allow access to your music to see your songs.", "Izinkan akses ke musik agar lagu Anda tampil."),
                            tr("Allow", "Izinkan"), skin, onAskPermission)
                        tracks == null -> Message(lcd, tr("Reading your music…", "Membaca musik…"))
                        tab == Tab.PLAYLISTS -> {
                            val matcher = remember(all) { PlaylistMatcher(all) }
                            SideEffect { shownCount = playlists.size }
                            LazyColumn(Modifier.fillMaxSize()) {
                                item {
                                    ArtRow(skin, { IconTile(skin, Icons.Rounded.Add) }, tr("New / import playlist", "Playlist baru / impor"), "", onClick = onManagePlaylists)
                                }
                                items(playlists, key = { it.id }) { p ->
                                    val found = p.items.mapNotNull { matcher.find(it) }
                                    ArtRow(skin, { Mosaic(skin, found.take(4).map { it.uri.toString() }, 52.dp) }, p.name,
                                        tr("${found.size} of ${p.items.size} songs on this phone", "${found.size} dari ${p.items.size} lagu ada di HP")) { onOpenPlaylist(p.id) }
                                }
                            }
                        }
                        else -> {
                            // Tabs that list groups first (artists, albums, other folders).
                            val outside = remember(all, folder) { all.filter { !it.folder.startsWith(folder, ignoreCase = true) } }
                            val groupBy: ((Track) -> String)? = when (tab) {
                                Tab.ARTISTS -> { t -> t.artist.ifBlank { unknownArtist } }
                                Tab.ALBUMS -> { t -> t.album.ifBlank { unknownAlbum } }
                                Tab.OTHERS -> { t -> t.folder }
                                else -> null
                            }
                            val source = if (tab == Tab.OTHERS) outside else inLib
                            if (groupBy != null && group == null) {
                                val groups = remember(source, q, tab) { source.search().groupBy(groupBy).toSortedMap(String.CASE_INSENSITIVE_ORDER).toList() }
                                SideEffect { shownCount = groups.size }
                                if (groups.isEmpty()) Message(lcd, if (tab == Tab.OTHERS && q.isEmpty())
                                    tr("No audio outside $folderName.", "Tidak ada audio di luar $folderName.") else tr("Nothing found.", "Tidak ditemukan."))
                                LazyColumn(Modifier.fillMaxSize()) {
                                    items(groups, key = { it.first }) { (name, list) ->
                                        ArtRow(skin, {
                                            if (tab == Tab.OTHERS) IconTile(skin, Icons.Rounded.Folder)
                                            else Cover(skin, list.first().uri.toString(), 48.dp, 160)
                                        }, if (tab == Tab.OTHERS) folderLabel(name) else name,
                                            (if (tab == Tab.OTHERS) name.trimEnd('/') + " · " else "") + tr("${list.size} songs", "${list.size} lagu")) { group = name }
                                    }
                                }
                            } else {
                                val list = remember(source, q, tab, group, favorites, sort, statsVersion) {
                                    val s = source.search()
                                    when (tab) {
                                        Tab.FAVORITES -> s.filter { it.id in favorites }
                                        Tab.PODCASTS -> s.filter { it.podcast }
                                        else -> if (groupBy != null) s.filter { groupBy(it) == group } else s
                                    }.sortedBy(sort)
                                }
                                SideEffect { shownCount = list.size }
                                if (list.isEmpty()) Message(lcd, when {
                                    q.isNotEmpty() -> tr("Nothing found.", "Tidak ditemukan.")
                                    tab == Tab.FAVORITES -> tr("No favorites yet. Tap the ☆ on the player, or long-press a song here.",
                                        "Belum ada favorit. Ketuk ☆ di layar Putar, atau tekan lama sebuah lagu di sini.")
                                    tab == Tab.PODCASTS -> tr("No podcasts in $folderName.", "Tidak ada podcast di $folderName.")
                                    else -> tr("No songs in $folderName yet.", "Belum ada lagu di $folderName.")
                                })
                                LazyColumn(Modifier.fillMaxSize()) {
                                    items(list.size, key = { list[it].id }) { i ->
                                        val t = list[i]
                                        val isCurrent = t.uri.toString() == currentId
                                        val sub = listOf(t.artist, if (t.year > 0) "${t.year}" else "", formatTime(t.durationMs), formatSize(t.sizeBytes)).filter { it.isNotBlank() }.joinToString(" · ")
                                        ArtRow(skin, { Cover(skin, t.uri.toString(), 48.dp, 160) }, t.title, sub,
                                            nowPlaying = if (isCurrent) playing else null, onLongClick = { onTrackMenu(t) }) {
                                            if (isCurrent) onToggle() else onPlay(list, i)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            BottomBar(skin, onBack?.let { b -> { if (group != null) group = null else b() } }) {
                Tab.entries.forEach { t ->
                    val (icon, label) = when (t) {
                        Tab.FOLDER -> Icons.Rounded.Folder to folderName
                        Tab.PLAYLISTS -> Icons.AutoMirrored.Rounded.QueueMusic to null
                        Tab.FAVORITES -> Icons.Rounded.Star to null
                        Tab.PODCASTS -> Icons.Rounded.Podcasts to null
                        Tab.SONGS -> null to tr("Songs", "Lagu")
                        Tab.ARTISTS -> null to tr("Artists", "Artis")
                        Tab.ALBUMS -> null to "Album"
                        Tab.OTHERS -> null to tr("Others", "Lainnya")
                    }
                    val lit = tab == t
                    SkinKey(skin, { tab = t; group = null; onTab(t.name) }, Modifier.height(40.dp), lit = lit) {
                        Row(Modifier.padding(horizontal = if (label == null) 12.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            val c = if (lit) skin.keyLit else skin.keyText
                            if (icon != null) Icon(icon, label ?: t.name, tint = c, modifier = Modifier.size(20.dp))
                            if (icon != null && label != null) Spacer(Modifier.width(6.dp))
                            if (label != null) Text(label, style = key.copy(color = c), maxLines = 1)
                        }
                    }
                }
            }
            navBar?.invoke()
        }
    }
    if (pickingSort) SortDialog(skin, sort, onSort) { pickingSort = false }
}

/** The search box with the sort key beside it, on the LCD. */
@Composable
fun SearchSortRow(skin: Skin, query: String, onQuery: (String) -> Unit, sort: SongSort, onSortClick: () -> Unit) {
    val lcd = TextStyle(color = skin.lcdText, fontFamily = skin.font)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).background(skin.lcdText.copy(alpha = 0.1f)).padding(horizontal = 10.dp, vertical = 8.dp)) {
            if (query.isEmpty()) Text(tr("Search…", "Cari…"), style = lcd.copy(fontSize = 14.sp, color = skin.lcdText.copy(alpha = 0.5f)))
            BasicTextField(query, onQuery, singleLine = true, textStyle = lcd.copy(fontSize = 14.sp),
                cursorBrush = SolidColor(skin.lcdText), modifier = Modifier.fillMaxWidth())
        }
        // Sort: the icon opens the choices; the label says which one is on.
        Row(Modifier.padding(start = 8.dp).clip(RoundedCornerShape(6.dp)).background(skin.lcdText.copy(alpha = 0.1f))
            .clickable(onClick = onSortClick).padding(horizontal = 8.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Rounded.Sort, tr("Sort", "Urutkan"), tint = skin.lcdText, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(songSortLabel(sort), style = lcd.copy(fontSize = 12.sp), maxLines = 1, modifier = Modifier.widthIn(max = 110.dp), overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun SortDialog(skin: Skin, sort: SongSort, onSort: (SongSort) -> Unit, options: List<SongSort> = SongSort.forLibrary, onClose: () -> Unit) {
    SkinDialog(skin, tr("Sort by", "Urutkan"), onClose) {
        options.forEach { s ->
            DialogKey(skin, (if (s == sort) "✓ " else "") + songSortLabel(s), { onSort(s); onClose() })
        }
    }
}

/** A cover-sized square with an icon, for folders and "new playlist". */
@Composable
private fun IconTile(skin: Skin, icon: ImageVector) {
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(skin.lcdText.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = skin.lcdText, modifier = Modifier.size(26.dp))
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
