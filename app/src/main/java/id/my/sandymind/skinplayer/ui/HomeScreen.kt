package id.my.sandymind.skinplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.my.sandymind.skinplayer.library.Track
import id.my.sandymind.skinplayer.playback.PlayStats
import id.my.sandymind.skinplayer.playlist.Playlist
import id.my.sandymind.skinplayer.playlist.PlaylistMatcher
import id.my.sandymind.skinplayer.skin.Skin

/**
 * Home: newest songs with a dice to shuffle everything, most played, playlists, a row per
 * genre and forgotten songs (rarely played or often skipped). Only the library folder counts.
 */
@Composable
fun HomeScreen(
    skin: Skin,
    tracks: List<Track>,
    playlists: List<Playlist>,
    onPlay: (List<Track>, Int) -> Unit,
    currentId: String?,
    playing: Boolean,
    onToggle: () -> Unit,
    onPlayPlaylist: (Playlist) -> Unit,
    onShuffleAll: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onSettings: () -> Unit,
    navBar: @Composable () -> Unit,
) {
    val statsVersion = PlayStats.version
    val newest = remember(tracks) { tracks.sortedByDescending { it.dateAdded }.take(5) }
    val most = remember(tracks, statsVersion) {
        tracks.map { it to PlayStats.get(it.uri.toString()) }.filter { it.second.plays > 0 }
            .sortedByDescending { it.second.plays }.take(20).map { it.first }
    }
    val forgotten = remember(tracks, statsVersion) {
        tracks.map { it to PlayStats.get(it.uri.toString()) }
            .sortedWith(compareBy({ it.second.plays - 2 * it.second.skips }, { it.second.lastPlayed }))
            .take(20).map { it.first }
    }
    val genres = remember(tracks) {
        tracks.filter { it.genre.isNotBlank() }.groupBy { it.genre }.toList().sortedByDescending { it.second.size }.take(4)
    }
    val matcher = remember(tracks) { PlaylistMatcher(tracks) }
    // Tapping the song that is playing pauses / resumes it instead of restarting it.
    val play = { list: List<Track>, i: Int -> if (list[i].uri.toString() == currentId) onToggle() else onPlay(list, i) }
    val now = NowPlaying(currentId, playing)
    var held by remember { mutableStateOf<Playlist?>(null) }
    val section = TextStyle(color = skin.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)

    SkinBackground(skin) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp).skinBody(skin).padding(16.dp)) {
            TitleBar(skin, "SkinPlayer", onSettings)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(18.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                item {
                    Text(tr("Recently added", "Baru ditambahkan"), style = section)
                    Spacer(Modifier.height(8.dp))
                    if (tracks.isEmpty()) Text(tr("No songs in the library folder yet.", "Belum ada lagu di folder pustaka."), style = section.copy(fontSize = 14.sp, fontWeight = FontWeight.Normal))
                    else NewestGrid(skin, newest, now, { play(newest, it) }, onShuffleAll)
                }
                if (most.isNotEmpty()) item { CardRow(skin, tr("Most played", "Paling sering diputar"), most, now, play) }
                if (playlists.isNotEmpty()) item {
                    Text("Playlist", style = section)
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(playlists, key = { it.id }) { p ->
                            val found = p.items.mapNotNull { matcher.find(it) }
                            Column(Modifier.width(132.dp).clip(RoundedCornerShape(8.dp)).combinedClickable(onLongClick = { held = p }) { onOpenPlaylist(p.id) }) {
                                Mosaic(skin, found.take(4).map { it.uri.toString() }, 132.dp)
                                Spacer(Modifier.height(6.dp))
                                Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = skin.text, fontSize = 13.sp, fontWeight = FontWeight.Bold))
                                Text(tr("${p.items.size} songs", "${p.items.size} lagu"), style = TextStyle(color = skin.text.copy(alpha = 0.7f), fontSize = 12.sp))
                            }
                        }
                    }
                }
                genres.forEach { (g, list) -> item(key = "genre-$g") { CardRow(skin, g, list, now, play) } }
                if (tracks.size > 5) item { CardRow(skin, tr("Forgotten songs", "Lagu terlupakan"), forgotten, now, play) }
            }
            navBar()
        }
    }
    held?.let { p ->
        SkinDialog(skin, p.name, { held = null }) {
            DialogKey(skin, tr("Play playlist", "Putar playlist"), { onPlayPlaylist(p); held = null })
            DialogKey(skin, tr("Open", "Buka"), { onOpenPlaylist(p.id); held = null })
        }
    }
}

/** Which song plays, for the bars drawn over its cover. */
data class NowPlaying(val id: String?, val playing: Boolean) {
    fun of(t: Track?): Boolean? = if (t != null && t.uri.toString() == id) playing else null
}

/** The moving bars in the middle of a cover, on a dark disc so they show on any picture. */
@Composable
fun BoxScope.CoverBars(state: Boolean?) {
    if (state == null) return
    Box(Modifier.align(Alignment.Center).size(44.dp).clip(androidx.compose.foundation.shape.CircleShape)
        .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
        NowPlayingBars(androidx.compose.ui.graphics.Color.White, state, Modifier.size(22.dp))
    }
}

/** Five newest covers and the dice, 3 × 2. */
@Composable
private fun NewestGrid(skin: Skin, newest: List<Track>, now: NowPlaying, onPlay: (Int) -> Unit, onDice: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (r in 0 until 2) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in 0 until 3) {
                val i = r * 3 + c
                val cell = Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(10.dp))
                if (i == 5) Box(cell.background(skin.lcdBg).clickable(onClick = onDice), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.Casino, null, tint = skin.lcdText, modifier = Modifier.size(40.dp))
                        Text(tr("Shuffle all", "Acak semua"), style = TextStyle(color = skin.lcdText, fontSize = 11.sp))
                    }
                } else {
                    val t = newest.getOrNull(i)
                    Box(cell.clickable(enabled = t != null) { onPlay(i) }) {
                        AlbumArt(t?.uri?.toString(), Modifier.fillMaxSize(), 320) { ArtPlaceholder(skin.lcdText, Modifier.fillMaxSize()) }
                        if (t != null) Text(
                            t.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = TextStyle(color = androidx.compose.ui.graphics.Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold),
                            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                                .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f)).padding(horizontal = 6.dp, vertical = 3.dp),
                        )
                        CoverBars(now.of(t))
                    }
                }
            }
        }
    }
}

@Composable
private fun CardRow(skin: Skin, title: String, list: List<Track>, now: NowPlaying, onPlay: (List<Track>, Int) -> Unit) {
    Column {
        Text(title, style = TextStyle(color = skin.text, fontSize = 17.sp, fontWeight = FontWeight.Bold))
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(list.size) { i -> SongCard(skin, list[i], { onPlay(list, i) }, now = now.of(list[i])) }
        }
    }
}
