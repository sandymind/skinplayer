package id.my.sandymind.skinplayer.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.my.sandymind.skinplayer.library.Track
import id.my.sandymind.skinplayer.skin.Skin
import id.my.sandymind.skinplayer.tags.CoverSearch
import id.my.sandymind.skinplayer.tags.FoundSong
import id.my.sandymind.skinplayer.tags.TagData
import id.my.sandymind.skinplayer.tags.TagEditor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Edits a song's tags and cover. [onSave] gets the new tags; MainActivity asks Android for
 * write access and writes them. [saving] and [error] come back from that.
 */
@Composable
fun TagScreen(
    skin: Skin, track: Track, saving: Boolean, error: String?,
    onSave: (TagData) -> Unit, onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val info = remember(track.id) { TagEditor.info(context, track.uri) }
    var original by remember(track.id) { mutableStateOf<TagData?>(null) }
    var data by remember(track.id) { mutableStateOf(TagData()) }
    var loadError by remember(track.id) { mutableStateOf<String?>(null) }
    var results by remember(track.id) { mutableStateOf<List<FoundSong>?>(null) }
    var searching by remember { mutableStateOf(false) }
    var searchNote by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(track.id) {
        TagEditor.read(context, track.uri)
            .onSuccess { t ->
                // Untagged files: start from what the library shows.
                val start = t.copy(title = t.title.ifBlank { track.title }, artist = t.artist.ifBlank { track.artist }, album = t.album.ifBlank { track.album })
                original = t; data = start
            }
            .onFailure { loadError = it.message ?: it.javaClass.simpleName; data = TagData(track.title, track.artist, track.album); original = TagData() }
    }

    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() }?.let { TagEditor.prepareCover(it) } }.getOrNull()
            }
            if (bytes != null) data = data.copy(cover = bytes, coverMime = "image/jpeg")
        }
    }

    val label = TextStyle(color = skin.text.copy(alpha = 0.75f), fontSize = 12.sp)
    val key = TextStyle(color = skin.keyText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    val lcd = TextStyle(color = skin.lcdText, fontFamily = skin.font)
    val editable = info?.editable == true && loadError == null

    SkinBackground(skin) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = 14.dp, vertical = 10.dp)
                .skinBody(skin).padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SkinKey(skin, onBack, Modifier.size(44.dp), round = true) { GlyphIcon(Glyph.BACK, skin.keyText, 18.dp) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("Edit tags", "Edit tag"), style = TextStyle(color = skin.text, fontSize = 18.sp, fontWeight = FontWeight.Bold))
                    Text(info?.displayName ?: track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = label)
                }
            }
            Spacer(Modifier.height(12.dp))

            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (original == null) {
                    Text(tr("Reading tags…", "Membaca tag…"), style = label)
                    return@Column
                }
                if (!editable) Text(
                    loadError?.let { tr("Can't read this file's tags: $it", "Tag file ini tidak bisa dibaca: $it") }
                        ?: tr("This file type can't be edited.", "Jenis file ini tidak bisa diedit."),
                    style = label.copy(color = skin.text),
                )

                // Cover.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WebImage(null, Modifier.size(120.dp).clip(RoundedCornerShape(10.dp)), bytes = data.cover) {
                        ArtPlaceholder(skin.text, Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DialogKey(skin, tr("Change cover", "Ganti cover"), { if (editable) pickCover.launch("image/*") })
                        if (data.cover != null) DialogKey(skin, tr("Remove cover", "Hapus cover"), { data = data.copy(cover = null) })
                    }
                }

                // Search online.
                if (editable) {
                    val needWords = tr("Type a title or artist first.", "Isi judul atau artis dulu.")
                    val noneFound = tr("Nothing found. Try a shorter title.", "Tidak ditemukan. Coba judul yang lebih singkat.")
                    val failed = tr("Search failed. Check the internet connection.", "Pencarian gagal. Periksa koneksi internet.")
                    DialogKey(skin, if (searching) tr("Searching…", "Mencari…") else tr("Search the internet", "Cari di internet"), {
                        if (searching) return@DialogKey
                        val term = listOf(data.artist, data.title).filter { it.isNotBlank() }.joinToString(" ")
                        if (term.isBlank()) { searchNote = needWords; return@DialogKey }
                        searching = true; searchNote = null
                        scope.launch {
                            CoverSearch.search(term)
                                .onSuccess { results = it; if (it.isEmpty()) searchNote = noneFound }
                                .onFailure { searchNote = failed }
                            searching = false
                        }
                    }, lit = true)
                    Text(tr("Looks up the title and artist on the iTunes catalog; fills in the tags and a 600×600 cover.",
                        "Mencari judul dan artis di katalog iTunes; mengisi tag dan cover 600×600."), style = label)
                    searchNote?.let { Text(it, style = label.copy(color = skin.text)) }
                    results?.takeIf { it.isNotEmpty() }?.let { list ->
                        LcdBox(skin, Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(6.dp)) {
                                list.forEach { r ->
                                    Row(
                                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable {
                                            data = r.applyTo(data)
                                            results = null
                                            scope.launch {
                                                CoverSearch.download(r.coverLarge).getOrNull()?.let { data = data.copy(cover = it, coverMime = "image/jpeg") }
                                            }
                                        }.padding(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        WebImage(r.coverSmall, Modifier.size(48.dp).clip(RoundedCornerShape(6.dp))) {
                                            ArtPlaceholder(skin.lcdText, Modifier.fillMaxSize())
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(r.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = lcd.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold))
                                            Text(listOf(r.artist, r.album, r.year).filter { it.isNotBlank() }.joinToString(" · "),
                                                maxLines = 1, overflow = TextOverflow.Ellipsis, style = lcd.copy(fontSize = 12.sp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Fields.
                @Composable
                fun field(name: String, value: String, set: (String) -> Unit) {
                    Column {
                        Text(name, style = label)
                        Spacer(Modifier.height(4.dp))
                        if (editable) LcdField(skin, value, set, name) else Text(value.ifBlank { "—" }, style = lcd.copy(color = skin.text))
                    }
                }
                field(tr("Title", "Judul"), data.title) { data = data.copy(title = it) }
                field(tr("Artist", "Artis"), data.artist) { data = data.copy(artist = it) }
                field("Album", data.album) { data = data.copy(album = it) }
                field(tr("Album artist", "Artis album"), data.albumArtist) { data = data.copy(albumArtist = it) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) { field(tr("Year", "Tahun"), data.year) { data = data.copy(year = it.filter(Char::isDigit).take(4)) } }
                    Box(Modifier.weight(1f)) { field("Track", data.track) { data = data.copy(track = it.filter(Char::isDigit).take(3)) } }
                }
                field("Genre", data.genre) { data = data.copy(genre = it) }
                Spacer(Modifier.height(4.dp))
            }

            if (error != null) Text(error, style = label.copy(color = skin.text), modifier = Modifier.padding(top = 8.dp))
            if (editable && original != null) {
                Spacer(Modifier.height(10.dp))
                DialogKeys(skin, tr("Cancel", "Batal"), if (saving) tr("Saving…", "Menyimpan…") else tr("Save", "Simpan"), onBack) {
                    if (!saving && data != original) onSave(data) else if (data == original) onBack()
                }
            }
        }
    }
}

