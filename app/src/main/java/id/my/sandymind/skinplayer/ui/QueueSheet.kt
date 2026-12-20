package id.my.sandymind.skinplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.my.sandymind.skinplayer.skin.Skin

/**
 * Swiped up from the player: the playlist being played, or else the songs coming next.
 * Tapping one plays it; swiping down, tapping outside or Back closes the sheet.
 */
@Composable
fun BoxScope.QueueSheet(skin: Skin, player: PlayerUi, playlistName: String?, visible: Boolean, onClose: () -> Unit) {
    BackHandler(enabled = visible, onBack = onClose)
    AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.matchParentSize()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).clickable(remember { MutableInteractionSource() }, null, onClick = onClose))
    }
    AnimatedVisibility(
        visible, enter = slideInVertically { it }, exit = slideOutVertically { it },
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.72f),
    ) {
        val items = remember(player.count, player.index, visible) { player.queue() }
        val current = player.index
        // A playlist shows whole; otherwise only what comes after the current song.
        val shown = if (playlistName != null) items.indices.toList() else ((current + 1) until items.size).toList()
        val state = rememberLazyListState(if (playlistName != null) (current - 1).coerceAtLeast(0) else 0)
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 14.dp)
                // An opaque backing so a glass skin does not show the player through the sheet.
                .clip(RoundedCornerShape(28.dp)).background(androidx.compose.ui.graphics.Brush.verticalGradient(skin.background.map { it.copy(alpha = 1f) }.ifEmpty { listOf(Color.White, Color.White) }.let { if (it.size == 1) it + it else it }))
                .skinBody(skin).padding(16.dp)
                .pointerInput(Unit) {
                    var dy = 0f
                    detectVerticalDragGestures(onDragStart = { dy = 0f }, onDragEnd = { if (dy > 120f) onClose() }) { _, d -> dy += d }
                }
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(width = 40.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(skin.text.copy(alpha = 0.4f)))
            Spacer(Modifier.height(10.dp))
            Text(playlistName ?: tr("Up next", "Berikutnya"), style = TextStyle(color = skin.text, fontSize = 18.sp, fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(10.dp))
            LcdBox(skin, Modifier.fillMaxWidth().weight(1f)) {
                if (shown.isEmpty()) Message(TextStyle(color = skin.lcdText, fontFamily = skin.font), tr("Nothing after this song.", "Tidak ada lagu setelah ini."))
                LazyColumn(Modifier.fillMaxSize(), state = state) {
                    items(shown.size) { k ->
                        val i = shown[k]
                        val (title, artist, id) = items[i]
                        ArtRow(skin, { Cover(skin, id, 44.dp, 160) }, title, artist,
                            nowPlaying = if (i == current) player.playing else null) { if (i == current) player.toggle() else player.playAt(i) }
                    }
                }
            }
        }
    }
}
