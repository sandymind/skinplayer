package id.my.sandymind.skinplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.my.sandymind.skinplayer.library.Track
import id.my.sandymind.skinplayer.library.formatSize
import id.my.sandymind.skinplayer.skin.Skin

/**
 * Picking songs for a playlist: the songs of one folder (Music/MediaTools first), newest first,
 * each with a + key. A song already in the playlist shows a check; tapping it takes it out again.
 */
@Composable
fun ColumnScope.AddSongsPanel(
    skin: Skin,
    tracks: List<Track>,
    inPlaylist: Set<Long>,
    folder: String?,
    onFolder: (String?) -> Unit,
    currentId: String?,
    playing: Boolean,
    onAdd: (Track) -> Unit,
    onRemove: (Track) -> Unit,
    onDone: () -> Unit,
) {
    val lcd = TextStyle(color = skin.lcdText, fontFamily = skin.font)
    val key = TextStyle(color = skin.keyText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    var newest by rememberSaveable { mutableStateOf(true) }
    var query by rememberSaveable { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }

    // Folders that hold songs, the MediaTools one first.
    val folders = remember(tracks) {
        tracks.groupBy { it.folder }.toList()
            .sortedWith(compareByDescending<Pair<String, List<Track>>> { it.first.startsWith(Track.MEDIATOOLS_FOLDER, true) }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.first })
    }
    // A folder that has no songs any more (or never had) falls back to all of them.
    val shownFolder = folder?.takeIf { f -> folders.any { it.first == f } }
    val q = query.trim()
    val list = remember(tracks, shownFolder, newest, q) {
        tracks.asSequence()
            .filter { shownFolder == null || it.folder == shownFolder }
            .filter { q.isEmpty() || it.title.contains(q, true) || it.artist.contains(q, true) || it.album.contains(q, true) }
            .let { s -> if (newest) s.sortedByDescending { it.dateAdded } else s.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }) }
            .toList()
    }
    val allLabel = tr("All folders", "Semua folder")

    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SkinKey(skin, { picking = true }, Modifier.height(38.dp)) {
            Text("📁 " + (shownFolder?.let { folderName(it) } ?: allLabel) + " ▾", style = key, maxLines = 1, modifier = Modifier.padding(horizontal = 14.dp))
        }
        SkinKey(skin, { newest = !newest }, Modifier.height(38.dp)) {
            Text(if (newest) tr("Newest first", "Terbaru") else "A–Z", style = key, maxLines = 1, modifier = Modifier.padding(horizontal = 14.dp))
        }
        SkinKey(skin, onDone, Modifier.height(38.dp), lit = true) {
            Text(tr("Done", "Selesai"), style = key.copy(color = skin.keyLit), maxLines = 1, modifier = Modifier.padding(horizontal = 14.dp))
        }
    }
    Spacer(Modifier.height(12.dp))
    LcdBox(skin, Modifier.fillMaxWidth().weight(1f)) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(skin.lcdText.copy(alpha = 0.1f)).padding(horizontal = 10.dp, vertical = 8.dp)) {
                if (query.isEmpty()) Text(tr("Search…", "Cari…"), style = lcd.copy(fontSize = 14.sp, color = skin.lcdText.copy(alpha = 0.5f)))
                BasicTextField(query, { query = it }, singleLine = true, textStyle = lcd.copy(fontSize = 14.sp),
                    cursorBrush = SolidColor(skin.lcdText), modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(8.dp))
            if (list.isEmpty()) Message(lcd, if (q.isEmpty()) tr("No songs in this folder.", "Tidak ada lagu di folder ini.") else tr("Nothing found.", "Tidak ditemukan."))
            LazyColumn(Modifier.fillMaxSize()) {
                items(list, key = { it.id }) { t ->
                    val added = t.id in inPlaylist
                    val isCurrent = t.uri.toString() == currentId
                    val sub = listOf(t.artist, formatTime(t.durationMs), formatSize(t.sizeBytes)).filter { it.isNotBlank() }.joinToString(" · ")
                    val toggle = { if (added) onRemove(t) else onAdd(t) }
                    LcdRow(skin, lcd, t.title, sub, selected = false, nowPlaying = if (isCurrent) playing else null, trailing = {
                        Box(
                            Modifier.size(40.dp).clip(RoundedCornerShape(8.dp))
                                .background(skin.lcdText.copy(alpha = if (added) 0.18f else 0.08f))
                                .clickable(onClick = toggle),
                            contentAlignment = Alignment.Center,
                        ) { GlyphIcon(if (added) Glyph.CHECK else Glyph.PLUS, skin.lcdText, 16.dp) }
                    }, onClick = toggle)
                }
            }
        }
    }

    if (picking) SkinDialog(skin, tr("Choose folder", "Pilih folder"), { picking = false }) {
        Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
            MenuLine(skin, allLabel, { onFolder(null); picking = false }, sub = tr("${tracks.size} songs", "${tracks.size} lagu"))
            folders.forEach { (f, songs) ->
                MenuLine(skin, folderName(f), { onFolder(f); picking = false },
                    sub = (f.trimEnd('/').ifBlank { "/" }) + " · " + tr("${songs.size} songs", "${songs.size} lagu"))
            }
        }
    }
}

/** "Music/MediaTools/" -> "MediaTools" */
private fun folderName(f: String) = f.trimEnd('/').substringAfterLast('/').ifBlank { f.trimEnd('/').ifBlank { "/" } }
