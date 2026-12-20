package id.my.sandymind.skinplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.my.sandymind.skinplayer.library.Track
import id.my.sandymind.skinplayer.skin.Skin

enum class NavTab { HOME, PLAY, LIBRARY }

/** Home / Play / Library: icons with a small label, at the bottom of the body. */
@Composable
fun NavBar(skin: Skin, current: NavTab, onSelect: (NavTab) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        NavTab.entries.forEach { t ->
            val (icon, label) = when (t) {
                NavTab.HOME -> Icons.Rounded.Home to tr("Home", "Beranda")
                NavTab.PLAY -> Icons.Rounded.PlayCircle to tr("Play", "Putar")
                NavTab.LIBRARY -> Icons.Rounded.LibraryMusic to tr("Library", "Pustaka")
            }
            val color = if (t == current) skin.text else skin.text.copy(alpha = 0.5f)
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { onSelect(t) }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(icon, label, tint = color, modifier = Modifier.size(26.dp))
                Text(label, style = TextStyle(color = color, fontSize = 11.sp, fontWeight = if (t == current) FontWeight.Bold else FontWeight.Normal))
            }
        }
    }
}

/** A screen title with the settings key on the right. */
@Composable
fun TitleBar(skin: Skin, title: String, onSettings: (() -> Unit)?, end: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            style = TextStyle(color = skin.text, fontSize = 20.sp, fontWeight = FontWeight.Bold))
        end()
        if (onSettings != null) IconKey(Icons.Rounded.Settings, tr("Settings", "Setelan"), skin.text, onClick = onSettings)
    }
}

/** A plain tappable icon (no key behind it). */
@Composable
fun IconKey(icon: ImageVector, label: String, tint: androidx.compose.ui.graphics.Color, size: Dp = 26.dp, box: Dp = 44.dp, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.size(box).clip(RoundedCornerShape(50)).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = if (enabled) tint else tint.copy(alpha = 0.35f), modifier = Modifier.size(size))
    }
}

/** A cover, or the disc placeholder. Small [px] for lists keeps memory low. */
@Composable
fun Cover(skin: Skin, uri: String?, size: Dp, px: Int = 256, corner: Dp = 8.dp) {
    AlbumArt(uri, Modifier.size(size).clip(RoundedCornerShape(corner)), px) { ArtPlaceholder(skin.lcdText, Modifier.fillMaxSize()) }
}

/** Four covers in a square, for playlists. */
@Composable
fun Mosaic(skin: Skin, uris: List<String>, size: Dp) {
    if (uris.size < 4) { Cover(skin, uris.firstOrNull(), size); return }
    val half = size / 2
    Column(Modifier.size(size).clip(RoundedCornerShape(8.dp))) {
        Row { Cover(skin, uris[0], half, 160, 0.dp); Cover(skin, uris[1], half, 160, 0.dp) }
        Row { Cover(skin, uris[2], half, 160, 0.dp); Cover(skin, uris[3], half, 160, 0.dp) }
    }
}

/** A song in a sideways row: cover with title and artist under it. */
@Composable
fun SongCard(skin: Skin, t: Track, onClick: () -> Unit, size: Dp = 132.dp, now: Boolean? = null) {
    Column(Modifier.width(size).clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick)) {
        Box { Cover(skin, t.uri.toString(), size, 320); CoverBars(now) }
        Spacer(Modifier.height(6.dp))
        Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = skin.text, fontSize = 13.sp, fontWeight = FontWeight.Bold))
        Text(t.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = skin.text.copy(alpha = 0.7f), fontSize = 12.sp))
    }
}

/** A list line with a cover, like a music app; the playing song gets the moving bars. */
@Composable
fun ArtRow(
    skin: Skin, art: @Composable () -> Unit, title: String, sub: String,
    nowPlaying: Boolean? = null, onLongClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit,
) {
    val fg = skin.lcdText
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .then(if (nowPlaying != null) Modifier.background(fg.copy(alpha = 0.12f)) else Modifier)
            .combinedClickable(onLongClick = onLongClick, onClick = onClick).padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        art()
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (nowPlaying != null) { NowPlayingBars(fg, nowPlaying); Spacer(Modifier.width(8.dp)) }
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = fg, fontFamily = skin.font, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            }
            if (sub.isNotBlank()) Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = fg.copy(alpha = 0.75f), fontFamily = skin.font, fontSize = 12.sp))
        }
        trailing?.invoke()
    }
}

/** "Music/MediaTools/" -> "MediaTools" */
fun folderLabel(f: String) = f.trimEnd('/').substringAfterLast('/').ifBlank { "/" }
