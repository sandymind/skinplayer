package id.my.sandymind.skinplayer.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import id.my.sandymind.skinplayer.library.Track

/** Compose-observable view of the MediaController that talks to PlaybackService. */
class PlayerUi(private val c: MediaController) : Player.Listener {
    var playing by mutableStateOf(false); private set
    var title by mutableStateOf(""); private set
    var artist by mutableStateOf(""); private set
    var mediaId by mutableStateOf<String?>(null); private set
    var durationMs by mutableLongStateOf(0L); private set
    var positionMs by mutableLongStateOf(0L); private set
    var shuffle by mutableStateOf(false); private set
    var repeat by mutableIntStateOf(Player.REPEAT_MODE_ALL); private set
    var index by mutableIntStateOf(0); private set
    var count by mutableIntStateOf(0); private set

    init { c.addListener(this); sync() }

    override fun onEvents(player: Player, events: Player.Events) = sync()

    private fun sync() {
        playing = c.isPlaying
        val m = c.mediaMetadata
        title = m.title?.toString().orEmpty()
        artist = m.artist?.toString().orEmpty()
        mediaId = c.currentMediaItem?.mediaId
        durationMs = c.duration.takeIf { it > 0 } ?: 0L
        positionMs = c.currentPosition
        shuffle = c.shuffleModeEnabled
        repeat = c.repeatMode
        index = c.currentMediaItemIndex
        count = c.mediaItemCount
    }

    fun tick() { positionMs = c.currentPosition }

    /** Live position for lyrics, read without recomposing. */
    fun positionNow(): Long = c.currentPosition

    /**
     * Puts [item] (same song, new tags) back into the queue. The file's bytes changed under the
     * player, so the item is reloaded rather than only relabelled; the current song keeps its spot.
     */
    fun reload(item: androidx.media3.common.MediaItem, resumeAt: Long, play: Boolean) {
        val current = c.currentMediaItemIndex
        for (i in 0 until c.mediaItemCount) {
            if (c.getMediaItemAt(i).mediaId != item.mediaId) continue
            c.removeMediaItem(i)
            c.addMediaItem(i, item)
        }
        if (c.mediaItemCount > 0 && current in 0 until c.mediaItemCount) {
            c.seekTo(current, resumeAt)
            c.prepare()
            if (play) c.play()
        }
    }

    fun pause() = c.pause()

    /** The queue as it plays (shuffle order aside): title, artist and mediaId per item. */
    fun queue(): List<Triple<String, String, String>> = (0 until c.mediaItemCount).map { i ->
        val m = c.getMediaItemAt(i)
        Triple(m.mediaMetadata.title?.toString().orEmpty(), m.mediaMetadata.artist?.toString().orEmpty(), m.mediaId)
    }

    fun playAt(index: Int) { c.seekTo(index, 0L); c.play() }

    /** Drops a deleted song from the queue. */
    fun removeById(mediaId: String) {
        for (i in c.mediaItemCount - 1 downTo 0) if (c.getMediaItemAt(i).mediaId == mediaId) c.removeMediaItem(i)
    }

    fun play(tracks: List<Track>, start: Int) {
        if (tracks.isEmpty()) return
        c.setMediaItems(tracks.map { it.toMediaItem() }, start, 0L)
        c.prepare()
        c.play()
    }

    /** [fallback] supplies songs to start with when nothing is queued yet. */
    fun toggle(fallback: () -> List<Track> = { emptyList() }) {
        if (c.isPlaying) { c.pause(); return }
        if (c.mediaItemCount == 0) { play(fallback(), 0); return }
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition()
        c.play()
    }

    fun previous() = c.seekToPrevious()
    fun next() = c.seekToNext()
    fun seekTo(ms: Long) { c.seekTo(ms); positionMs = ms }
    fun toggleShuffle() { c.shuffleModeEnabled = !c.shuffleModeEnabled }
    fun cycleRepeat() {
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
            else -> Player.REPEAT_MODE_ALL
        }
    }

    fun release() = c.removeListener(this)
}

fun formatTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
}
