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
        private val ALBUM_ART = Uri.parse("content://media/external/audio/albumart")
    }
}

object MusicLibrary {
    private const val UNKNOWN = "<unknown>"

    fun load(context: Context): List<Track> {
        val cols = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.RELATIVE_PATH,
        )
        val out = ArrayList<Track>()
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 10000",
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
                )
            }
        }
        return out
    }

    /** Rebuilds a playable item from a mediaId (the track's content URI), for the session. */
    fun resolve(item: MediaItem): MediaItem =
        if (item.localConfiguration != null) item
        else item.buildUpon().setUri(Uri.parse(item.mediaId)).build()
}
