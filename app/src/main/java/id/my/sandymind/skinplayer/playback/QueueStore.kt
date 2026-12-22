package id.my.sandymind.skinplayer.playback

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.cast.CastPlayer
import id.my.sandymind.skinplayer.library.MusicLibrary
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Keeps the play queue across restarts: the items in queue.json (rewritten only when the queue
 * changes) and the light state (current song, position, shuffle, repeat) in preferences.
 */
class QueueStore(private val context: Context) {
    private val file = File(context.filesDir, "queue.json")
    private val prefs = context.getSharedPreferences("queue", Context.MODE_PRIVATE)

    class Saved(val items: List<MediaItem>, val index: Int, val positionMs: Long, val shuffle: Boolean, val repeat: Int)

    fun saveItems(items: List<MediaItem>) {
        val a = JSONArray()
        for (item in items) {
            val m = item.mediaMetadata
            a.put(JSONObject().apply {
                put("id", item.mediaId)
                put("title", m.title?.toString().orEmpty())
                put("artist", m.artist?.toString().orEmpty())
                put("album", m.albumTitle?.toString().orEmpty())
                put("art", m.artworkUri?.toString().orEmpty())
            })
        }
        runCatching {
            val tmp = File(file.path + ".tmp")
            tmp.writeText(a.toString())
            tmp.renameTo(file)
        }
    }

    fun saveState(player: Player) {
        // When casting ends the device has no song any more; keep the last one it had.
        if (player is CastPlayer && player.currentMediaItem?.mediaId.isNullOrEmpty()) return
        prefs.edit {
            putString("current", player.currentMediaItem?.mediaId)
            putInt("index", player.currentMediaItemIndex)
            putLong("pos", player.currentPosition.coerceAtLeast(0))
            // Cast devices have no shuffle here: the phone's setting stays.
            if (player !is CastPlayer) putBoolean("shuffle", player.shuffleModeEnabled)
            putInt("repeat", player.repeatMode)
        }
    }

    /** The saved queue without songs that were deleted meanwhile; null when there is none. */
    fun load(): Saved? {
        val a = runCatching { JSONArray(file.readText()) }.getOrNull() ?: return null
        val all = (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            MediaItem.Builder().setMediaId(id).setUri(Uri.parse(id)).setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(o.optString("title")).setArtist(o.optString("artist")).setAlbumTitle(o.optString("album"))
                    .setArtworkUri(o.optString("art").takeIf { it.isNotBlank() }?.let(Uri::parse))
                    .setIsPlayable(true).setIsBrowsable(false).build()
            ).build()
        }
        val alive = MusicLibrary.existing(context, all.map { it.mediaId })
        val items = all.filter { it.mediaId in alive }
        if (items.isEmpty()) return null
        val current = prefs.getString("current", null)
        val index = items.indexOfFirst { it.mediaId == current }
        return Saved(
            items = items,
            index = index.coerceAtLeast(0),
            positionMs = if (index >= 0) prefs.getLong("pos", 0) else 0,
            shuffle = prefs.getBoolean("shuffle", false),
            repeat = prefs.getInt("repeat", Player.REPEAT_MODE_ALL),
        )
    }
}
