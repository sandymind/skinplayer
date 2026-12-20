package id.my.sandymind.skinplayer.ui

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

    SkinBackground(skin) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp).skinBody(skin).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SkinKey(skin, back, Modifier.size(44.dp), round = true) { GlyphIcon(Glyph.BACK, skin.keyText, 18.dp) }
                Spacer(Modifier.width(12.dp))
                Text(if (adding && open != null) tr("Add to ${open.name}", "Tambah ke ${open.name}") else open?.name ?: "Playlist", maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = skin.text, fontSize = 18.sp, fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))

            if (open == null) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(skin, key, tr("New", "Baru")) { dialog = "new" }
                    if (actions.importLink != null || actions.needMediaTools != null)
                        Chip(skin, key, tr("Import link", "Impor link")) { if (actions.importLink != null) dialog = "link" else actions.needMediaTools?.invoke() }
                    Chip(skin, key, tr("Paste text", "Tempel teks")) { dialog = "text" }
                }
                Spacer(Modifier.height(12.dp))
                LcdBox(skin, Modifier.fillMaxWidth().weight(1f)) {
                    if (playlists.isEmpty()) Message(lcd, if (actions.importLink != null || actions.needMediaTools != null) tr(
                        "No playlists yet. Make one, import a Spotify / YouTube Music playlist, or paste a list of \"Artist - Title\" lines.",
                        "Belum ada playlist. Buat baru, impor playlist Spotify / YouTube Music, atau tempel daftar \"Artis - Judul\".",
                    ) else tr(
                        "No playlists yet. Make one, or paste a list of \"Artist - Title\" lines.",
                        "Belum ada playlist. Buat baru, atau tempel daftar \"Artis - Judul\".",
                    ))
                    LazyColumn(Modifier.fillMaxSize()) {
                        itemsIndexed(playlists, key = { _, p -> p.id }) { _, p ->
                            val have = p.items.count { matcher.find(it) != null }
                            LcdRow(skin, lcd, p.name, tr("$have of ${p.items.size} songs on this phone", "$have dari ${p.items.size} lagu ada di HP"), false) { adding = false; onOpen(p.id) }
                        }
                    }
                }
            } else if (adding) {
                val found = open.items.map { matcher.find(it) }
                AddSongsPanel(
                    skin, tracks, inPlaylist = found.mapNotNull { it?.id }.toSet(), folder = addFolder, onFolder = onAddFolder,
                    currentId = currentId, playing = playing,
                    onAdd = { actions.add(open, it) },
                    onRemove = { t -> found.indexOfLast { it?.id == t.id }.takeIf { it >= 0 }?.let { actions.removeItem(open, it) } },
                    onDone = { adding = false },
                )
            } else {
                val found = open.items.map { matcher.find(it) }
                val missing = open.items.filterIndexed { i, _ -> found[i] == null }
                val playable = found.filterNotNull()
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(skin, key, tr("Play", "Putar")) { actions.play(playable, 0) }
                    Chip(skin, key, tr("+ Add songs", "+ Tambah lagu")) { adding = true }
                    if (missing.isNotEmpty()) {
                        val dl = actions.download
                        if (dl != null) Chip(skin, key, tr("Download missing (${missing.size})", "Unduh yang belum ada (${missing.size})")) { dl(missing) }
                        else actions.needMediaTools?.let { need -> Chip(skin, key, tr("Download missing (${missing.size})", "Unduh yang belum ada (${missing.size})")) { need() } }
                    }
                    Chip(skin, key, tr("Delete playlist", "Hapus playlist")) { dialog = "delete" }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    tr("${playable.size} of ${open.items.size} on this phone. Missing songs appear by themselves once they are in Music/MediaTools.",
                        "${playable.size} dari ${open.items.size} ada di HP. Lagu yang belum ada otomatis muncul begitu sudah ada di Music/MediaTools."),
                    style = TextStyle(color = skin.text.copy(alpha = 0.75f), fontSize = 12.sp),
                )
                Spacer(Modifier.height(10.dp))
                LcdBox(skin, Modifier.fillMaxWidth().weight(1f)) {
                    if (open.items.isEmpty()) Message(lcd, tr("This playlist is empty.", "Playlist ini masih kosong."), tr("+ Add songs", "+ Tambah lagu"), skin) { adding = true }
                    LazyColumn(Modifier.fillMaxSize()) {
                        itemsIndexed(open.items) { i, item ->
                            val t = found[i]
                            val sub = if (t != null) listOf(item.artist, formatTime(t.durationMs)).filter { it.isNotBlank() }.joinToString(" · ")
                            else listOf(item.artist, if (actions.download != null) tr("not on this phone · tap to download", "belum ada · ketuk untuk unduh") else tr("not on this phone", "belum ada di HP"))
                                .filter { it.isNotBlank() }.joinToString(" · ")
                            val isCurrent = t != null && t.uri.toString() == currentId
                            LcdRow(skin, lcd, item.title, sub, selected = isCurrent, dim = t == null, nowPlaying = if (isCurrent) playing else null,
                                onLongClick = { removeAt = i }) {
                                if (t != null) actions.play(playable, playable.indexOf(t))
                                else actions.download?.invoke(listOf(item)) ?: actions.needMediaTools?.invoke()
                            }
                        }
                    }
                }
            }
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
    val r = removeAt
    if (r != null && open != null && r < open.items.size) SkinDialog(skin, open.items[r].title, { removeAt = null }) {
        DialogKey(skin, tr("Remove from playlist", "Hapus dari playlist"), { actions.removeItem(open, r); removeAt = null })
        DialogKey(skin, tr("Cancel", "Batal"), { removeAt = null })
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
