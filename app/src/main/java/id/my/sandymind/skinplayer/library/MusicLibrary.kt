package id.my.sandymind.skinplayer.library

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val folder: String, // MediaStore RELATIVE_PATH, e.g. "Music/MediaTools/"
    val sizeBytes: Long,
    /** When the file landed on the phone (seconds), for "newest first". */
    val dateAdded: Long = 0,
    /** From the file's tags; Android 11+ only. */
    val genre: String = "",
    val podcast: Boolean = false,
    /** Release year from the tags; 0 when unknown. */
    val year: Int = 0,
) {
    val uri: Uri get() = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
    val artUri: Uri get() = ContentUris.withAppendedId(ALBUM_ART, albumId)
    /** Songs the MediaTools app downloaded, which it saves under Music/MediaTools. */
    val fromMediaTools: Boolean get() = folder.startsWith(MEDIATOOLS_FOLDER, ignoreCase = true)

    fun toMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(uri.toString())
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title).setArtist(artist).setAlbumTitle(album)
                .setArtworkUri(artUri)
                .setIsPlayable(true).setIsBrowsable(false)
                .build()
        )
        .build()

    companion object {
        const val MEDIATOOLS_FOLDER = "Music/MediaTools"
        private val ALBUM_ART by lazy { Uri.parse("content://media/external/audio/albumart") }
    }
}

/** "8.4 MB" */
fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> "%.1f GB".format(bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
    else -> "%d KB".format((bytes / 1024).coerceAtLeast(1))
}

object MusicLibrary {
    private const val UNKNOWN = "<unknown>"

    fun load(context: Context): List<Track> {
        val cols = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.RELATIVE_PATH, MediaStore.Audio.Media.SIZE, MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.IS_PODCAST,
            MediaStore.Audio.Media.YEAR,
        ) + (if (android.os.Build.VERSION.SDK_INT >= 30) arrayOf(MediaStore.Audio.Media.GENRE) else emptyArray())
        val out = ArrayList<Track>()
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols,
            "(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.IS_PODCAST} != 0) AND ${MediaStore.Audio.Media.DURATION} >= 10000",
            null, "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE",
        )?.use { c ->
            while (c.moveToNext()) {
                out += Track(
                    id = c.getLong(0),
                    title = c.getString(1)?.takeIf { it.isNotBlank() } ?: "?",
                    artist = c.getString(2)?.takeIf { it.isNotBlank() && it != UNKNOWN } ?: "",
                    album = c.getString(3)?.takeIf { it.isNotBlank() && it != UNKNOWN } ?: "",
                    albumId = c.getLong(4),
                    durationMs = c.getLong(5),
                    folder = c.getString(6) ?: "",
                    sizeBytes = c.getLong(7),
                    dateAdded = c.getLong(8),
                    podcast = c.getInt(9) != 0,
                    year = c.getInt(10).takeIf { it in 1000..9999 } ?: 0,
                    genre = if (cols.size > 11) c.getString(11)?.takeIf { it.isNotBlank() && it != UNKNOWN } ?: "" else "",
                )
            }
        }
        return out
    }

    /**
     * Which of these content URIs still exist. Without permission to read the music
     * all of them are returned, and playback reports any that are gone.
     */
    fun existing(context: Context, uris: List<String>): Set<String> {
        val ids = uris.mapNotNull { Uri.parse(it).lastPathSegment?.toLongOrNull() }
        val found = HashSet<String>()
        try {
            ids.chunked(500).forEach { chunk ->
                context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Audio.Media._ID),
                    "${MediaStore.Audio.Media._ID} IN (${chunk.joinToString(",")})", null, null,
                )?.use { c -> while (c.moveToNext()) found += ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, c.getLong(0)).toString() }
            }
        } catch (_: SecurityException) {
            return uris.toSet()
        }
        return found
    }

    /** Rebuilds a playable item from a mediaId (the track's content URI), for the session. */
    fun resolve(item: MediaItem): MediaItem =
        if (item.localConfiguration != null) item
        else item.buildUpon().setUri(Uri.parse(item.mediaId)).build()
}
