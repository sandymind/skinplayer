package id.my.sandymind.skinplayer.ui

import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.Box
import id.my.sandymind.skinplayer.library.formatSize
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.lazy.items
import id.my.sandymind.skinplayer.playback.PlayStats
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.my.sandymind.skinplayer.library.Track
import id.my.sandymind.skinplayer.playlist.Playlist
import id.my.sandymind.skinplayer.playlist.PlaylistItem
import id.my.sandymind.skinplayer.playlist.PlaylistMatcher
import id.my.sandymind.skinplayer.skin.Skin

/** What the playlist screen can do; MainActivity does the work. */
class PlaylistActions(
    val create: (name: String, items: List<PlaylistItem>) -> Unit,
    val delete: (Playlist) -> Unit,
    val removeItem: (Playlist, Int) -> Unit,
    /** Adds a song on the phone to the end of the playlist. */
    val add: (Playlist, Track) -> Unit,
    val play: (List<Track>, Int) -> Unit,
    /** Pauses / resumes the song already playing. */
    val toggle: () -> Unit,
    /** Import from a Spotify / YouTube link through MediaTools; null when MediaTools can't. */
    val importLink: ((String) -> Unit)?,
    /** Download with MediaTools; null in the Play build or without MediaTools. */
    val download: ((List<PlaylistItem>) -> Unit)?,
    /** MediaTools missing, so import/download can't work: explains where to get it (full build only). */
    val needMediaTools: (() -> Unit)?,
)

@Composable
fun PlaylistScreen(
    skin: Skin,
    playlists: List<Playlist>,
    tracks: List<Track>,
    currentId: String?,
    playing: Boolean,
    addFolder: String?,
    onAddFolder: (String?) -> Unit,
    openId: String?,
    onOpen: (String?) -> Unit,
    actions: PlaylistActions,
    onBack: () -> Unit,
    /** One order for the playlist list and the songs inside a playlist; "playlist order" keeps them as saved. */
    sort: SongSort = SongSort.ORDER,
    onSort: (SongSort) -> Unit = {},
    onSettings: (() -> Unit)? = null,
    /** Home / Play / Library look: the bar stays at the bottom, the playlist keys sit where the library tabs were. */
    navBar: (@Composable () -> Unit)? = null,
) {
    val open = playlists.firstOrNull { it.id == openId }
    // Picking songs for the open playlist; a new playlist opens straight into it.
    var adding by rememberSaveable { mutableStateOf(false) }
    val back = { if (adding && open != null) adding = false else if (open != null) onOpen(null) else onBack() }
    BackHandler(onBack = back)
    val matcher = remember(tracks) { PlaylistMatcher(tracks) }
    val lcd = TextStyle(color = skin.lcdText, fontFamily = skin.font)
    val key = TextStyle(color = skin.keyText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    var dialog by remember { mutableStateOf<String?>(null) }
    var removeAt by remember { mutableStateOf<Int?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var pickingSort by remember { mutableStateOf(false) }
    val statsVersion = PlayStats.version
    val q = query.trim()
    fun played(t: Track) = PlayStats.get(t.uri.toString()).lastPlayed

    SkinBackground(skin) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp).skinBody(skin).padding(16.dp)) {
            TitleBar(skin, if (adding && open != null) tr("Add to ${open.name}", "Tambah ke ${open.name}") else open?.name ?: "Playlist", onSettings)
            Spacer(Modifier.height(10.dp))

            if (open == null) {
                LcdBox(skin, Modifier.fillMaxWidth().weight(1f)) {
                    if (playlists.isEmpty()) Message(lcd, if (actions.importLink != null || actions.needMediaTools != null) tr(
                        "No playlists yet. Make one, import a Spotify / YouTube Music playlist, or paste a list of \"Artist - Title\" lines.",
                        "Belum ada playlist. Buat baru, impor playlist Spotify / YouTube Music, atau tempel daftar \"Artis - Judul\".",
                    ) else tr(
                        "No playlists yet. Make one, or paste a list of \"Artist - Title\" lines.",
                        "Belum ada playlist. Buat baru, atau tempel daftar \"Artis - Judul\".",
                    ))
                    val rows = remember(playlists, matcher, q, sort, statsVersion) {
                        val all = playlists.filter { q.isEmpty() || it.name.contains(q, true) }.map { it to it.items.mapNotNull { i -> matcher.find(i) } }
                        when (sort) {
                            SongSort.ORDER -> all
                            SongSort.TITLE -> all.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.first.name })
                            SongSort.SAVED -> all.sortedByDescending { (_, f) -> f.maxOfOrNull { it.dateAdded } ?: 0 }
                            SongSort.PLAYED -> all.sortedByDescending { (_, f) -> f.maxOfOrNull { played(it) } ?: 0 }
                            SongSort.ACTIVITY -> all.sortedByDescending { (_, f) -> f.maxOfOrNull { maxOf(it.dateAdded * 1000, played(it)) } ?: 0 }
                        }
                    }
                    Column(Modifier.fillMaxSize()) {
                        if (playlists.isNotEmpty()) { SearchSortRow(skin, query, { query = it }, sort) { pickingSort = true }; Spacer(Modifier.height(8.dp)) }
                        LazyColumn(Modifier.fillMaxSize()) {
                            itemsIndexed(rows, key = { _, r -> r.first.id }) { _, (p, found) ->
                                ArtRow(skin, { Mosaic(skin, found.take(4).map { it.uri.toString() }, 52.dp) }, p.name,
                                    tr("${found.size} of ${p.items.size} songs on this phone", "${found.size} dari ${p.items.size} lagu ada di HP")) { adding = false; query = ""; onOpen(p.id) }
                            }
                        }
                    }
                }
                BottomBar(skin, back) {
                    Chip(skin, key, tr("New", "Baru")) { dialog = "new" }
                    if (actions.importLink != null || actions.needMediaTools != null)
                        Chip(skin, key, tr("Import link", "Impor link")) { if (actions.importLink != null) dialog = "link" else actions.needMediaTools?.invoke() }
                    Chip(skin, key, tr("Paste text", "Tempel teks")) { dialog = "text" }
                }
            } else if (adding) {
                val found = open.items.map { matcher.find(it) }
                AddSongsPanel(
                    skin, tracks, inPlaylist = found.mapNotNull { it?.id }.toSet(), folder = addFolder, onFolder = onAddFolder,
                    currentId = currentId, playing = playing,
                    onAdd = { actions.add(open, it) },
                    onRemove = { t -> found.indexOfLast { it?.id == t.id }.takeIf { it >= 0 }?.let { actions.removeItem(open, it) } },
                    onDone = { adding = false }, onBack = back,
                )
            } else {
                val found = open.items.map { matcher.find(it) }
                val missing = open.items.filterIndexed { i, _ -> found[i] == null }
                val playable = found.filterNotNull()
                Text(
                    tr("${playable.size} of ${open.items.size} on this phone. Missing songs appear by themselves once they are in Music/MediaTools.",
                        "${playable.size} dari ${open.items.size} ada di HP. Lagu yang belum ada otomatis muncul begitu sudah ada di Music/MediaTools."),
                    style = TextStyle(color = skin.text.copy(alpha = 0.75f), fontSize = 12.sp),
                )
                Spacer(Modifier.height(10.dp))
                // Positions in the saved playlist, sorted and searched; songs not on the phone stay last.
                val order = remember(open, found, q, sort, statsVersion) {
                    val idx = open.items.indices.filter { i ->
                        q.isEmpty() || open.items[i].title.contains(q, true) || open.items[i].artist.contains(q, true)
                    }
                    val (have, gone) = idx.partition { found[it] != null }
                    val byTrack = have.associateBy { found[it]!! }
                    have.map { found[it]!! }.sortedBy(sort).map { byTrack.getValue(it) } + gone
                }
                // Plays in the order shown.
                val shownPlayable = order.mapNotNull { found[it] }
                val chips = @Composable {
                    IconChip(skin, Icons.Rounded.PlayArrow, tr("Play", "Putar")) { actions.play(shownPlayable, 0) }
                    IconChip(skin, Icons.AutoMirrored.Rounded.PlaylistAdd, tr("Add songs", "Tambah lagu")) { adding = true }
                    if (missing.isNotEmpty()) {
                        val dl = actions.download
                        val label = tr("Download missing (${missing.size})", "Unduh yang belum ada (${missing.size})")
                        if (dl != null) IconChip(skin, Icons.Rounded.Download, label, missing.size) { dl(missing) }
                        else actions.needMediaTools?.let { need -> IconChip(skin, Icons.Rounded.Download, label, missing.size) { need() } }
                    }
                    IconChip(skin, Icons.Rounded.DeleteOutline, tr("Delete playlist", "Hapus playlist")) { dialog = "delete" }
                }
                LcdBox(skin, Modifier.fillMaxWidth().weight(1f)) {
                    Column(Modifier.fillMaxSize()) {
                        if (open.items.isNotEmpty()) { SearchSortRow(skin, query, { query = it }, sort) { pickingSort = true }; Spacer(Modifier.height(8.dp)) }
                        if (open.items.isEmpty()) Message(lcd, tr("This playlist is empty.", "Playlist ini masih kosong."), tr("+ Add songs", "+ Tambah lagu"), skin) { adding = true }
                        LazyColumn(Modifier.fillMaxSize()) {
                            items(order.size, key = { order[it] }) { k ->
                                val i = order[k]
                                val item = open.items[i]
                                val t = found[i]
                                val sub = if (t != null) listOf(t.artist.ifBlank { item.artist }, if (t.year > 0) "${t.year}" else "", formatTime(t.durationMs), formatSize(t.sizeBytes)).filter { it.isNotBlank() }.joinToString(" · ")
                                else listOf(item.artist, if (actions.download != null) tr("not on this phone · tap to download", "belum ada · ketuk untuk unduh") else tr("not on this phone", "belum ada di HP"))
                                    .filter { it.isNotBlank() }.joinToString(" · ")
                                val isCurrent = t != null && t.uri.toString() == currentId
                                Box(Modifier.alpha(if (t == null) 0.5f else 1f)) {
                                    ArtRow(skin, { Cover(skin, t?.uri?.toString(), 48.dp, 160) }, item.title, sub,
                                        nowPlaying = if (isCurrent) playing else null, onLongClick = { removeAt = i }) {
                                        if (isCurrent) actions.toggle()
                                        else if (t != null) actions.play(shownPlayable, shownPlayable.indexOf(t))
                                        else actions.download?.invoke(listOf(item)) ?: actions.needMediaTools?.invoke()
                                    }
                                }
                            }
                        }
                    }
                }
                BottomBar(skin, back) { chips() }
            }
            navBar?.invoke()
        }
    }

    when (dialog) {
        "new" -> NameDialog(skin, tr("New playlist", "Playlist baru"), onDismiss = { dialog = null }) { name -> actions.create(name, emptyList()); dialog = null; adding = true }
        "link" -> {
            var link by remember { mutableStateOf("") }
            SkinDialog(skin, tr("Import playlist", "Impor playlist"), { dialog = null }) {
                DialogText(skin, tr("Paste a public Spotify or YouTube Music playlist / album link. MediaTools reads the song list; songs that aren't on your phone yet show as text.",
                    "Tempel link playlist / album Spotify atau YouTube Music yang publik. MediaTools membaca daftar lagunya; lagu yang belum ada di HP tampil sebagai teks."))
                LcdField(skin, link, { link = it }, "https://open.spotify.com/playlist/…")
                DialogKeys(skin, tr("Cancel", "Batal"), tr("Import", "Impor"), { dialog = null }) {
                    if (link.isNotBlank()) { actions.importLink?.invoke(link.trim()); dialog = null }
                }
            }
        }
        "text" -> {
            var name by remember { mutableStateOf("") }
            var text by remember { mutableStateOf("") }
            SkinDialog(skin, tr("Paste a song list", "Tempel daftar lagu"), { dialog = null }) {
                DialogText(skin, tr("One song per line: Artist - Title", "Satu lagu per baris: Artis - Judul"))
                LcdField(skin, name, { name = it }, tr("Playlist name", "Nama playlist"))
                Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                    LcdField(skin, text, { text = it }, "BTS - Dynamite\nAdele - Hello", singleLine = false, minHeight = 140)
                }
                DialogKeys(skin, tr("Cancel", "Batal"), tr("Save", "Simpan"), { dialog = null }) {
                    val items = PlaylistMatcher.parseText(text)
                    if (items.isNotEmpty()) { actions.create(name.ifBlank { "Playlist" }, items); dialog = null }
                }
            }
        }
        "delete" -> if (open != null) SkinDialog(skin, tr("Delete playlist?", "Hapus playlist?"), { dialog = null }) {
            DialogText(skin, tr("\"${open.name}\" is removed. The songs stay on your phone.", "\"${open.name}\" dihapus. Lagu-lagunya tetap ada di HP."))
            DialogKeys(skin, tr("Cancel", "Batal"), tr("Delete", "Hapus"), { dialog = null }) { actions.delete(open); onOpen(null); dialog = null }
        }
    }
    if (pickingSort) SortDialog(skin, sort, onSort, SongSort.entries) { pickingSort = false }
    val r = removeAt
    if (r != null && open != null && r < open.items.size) SkinDialog(skin, open.items[r].title, { removeAt = null }) {
        DialogKey(skin, tr("Remove from playlist", "Hapus dari playlist"), { actions.removeItem(open, r); removeAt = null })
        DialogKey(skin, tr("Cancel", "Batal"), { removeAt = null })
    }
}

/** A key with only an icon, as tall as the text keys beside it. */
@Composable
private fun IconChip(skin: Skin, icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, count: Int = 0, onClick: () -> Unit) {
    SkinKey(skin, onClick, Modifier.height(38.dp).widthIn(min = 52.dp)) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, label, tint = skin.keyText, modifier = Modifier.size(22.dp))
            // How many are missing, small beside the icon.
            if (count > 0) Text("$count", style = TextStyle(color = skin.keyText, fontSize = 12.sp, fontWeight = FontWeight.Bold), modifier = Modifier.padding(start = 4.dp))
        }
    }
}

@Composable
private fun Chip(skin: Skin, style: TextStyle, label: String, onClick: () -> Unit) {
    SkinKey(skin, onClick, Modifier.height(38.dp)) { Text(label, style = style, modifier = Modifier.padding(horizontal = 14.dp), maxLines = 1) }
}

@Composable
fun NameDialog(skin: Skin, title: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    SkinDialog(skin, title, onDismiss) {
        LcdField(skin, name, { name = it }, tr("Playlist name", "Nama playlist"))
        DialogKeys(skin, tr("Cancel", "Batal"), "OK", onDismiss) { if (name.isNotBlank()) onOk(name.trim()) }
    }
}
