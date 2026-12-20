package id.my.sandymind.skinplayer.tags

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.TagOptionSingleton
import org.jaudiotagger.tag.images.AndroidArtwork
import org.jaudiotagger.tag.reference.ID3V2Version
import org.jaudiotagger.tag.reference.PictureTypes
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.coroutines.resume
import kotlin.math.max

/** The tags SkinPlayer can edit. [cover] is a JPEG or PNG, or null for none. */
data class TagData(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val albumArtist: String = "",
    val year: String = "",
    val genre: String = "",
    val track: String = "",
    val cover: ByteArray? = null,
    val coverMime: String = "image/jpeg",
) {
    override fun equals(other: Any?) = other is TagData && title == other.title && artist == other.artist &&
        album == other.album && albumArtist == other.albumArtist && year == other.year && genre == other.genre &&
        track == other.track && coverMime == other.coverMime && cover.contentEquals(other.cover)
    override fun hashCode() = listOf(title, artist, album, albumArtist, year, genre, track).hashCode()
}

/**
 * Reads and writes song tags with jaudiotagger. A song belongs to MediaStore (often to the
 * MediaTools app), so it is copied to a private temporary file, edited there and copied back
 * over the original through MediaStore; Android asks the user for write access first.
 */
object TagEditor {
    private val EDITABLE = setOf("mp3", "m4a", "mp4", "aac", "flac", "ogg", "opus", "wav", "aif", "aiff", "wma")

    init {
        TagOptionSingleton.getInstance().isAndroid = true
        // New MP3 tags as ID3v2.3: the version car stereos and older players read best.
        TagOptionSingleton.getInstance().setID3V2Version(ID3V2Version.ID3_V23)
        Logger.getLogger("org.jaudiotagger").level = Level.OFF
    }

    class Info(val displayName: String, val path: String?, val ext: String) {
        val editable get() = ext in EDITABLE
    }

    fun info(context: Context, uri: Uri): Info? = runCatching {
        @Suppress("DEPRECATION")
        context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATA), null, null, null)?.use { c ->
            if (!c.moveToFirst()) return@use null
            val name = c.getString(0).orEmpty()
            Info(name, c.getString(1), name.substringAfterLast('.', "").lowercase())
        }
    }.getOrNull()

    suspend fun read(context: Context, uri: Uri): Result<TagData> = withContext(Dispatchers.IO) {
        runCatching {
            val info = info(context, uri) ?: error("not found")
            val tmp = copyIn(context, uri, info.ext)
            try {
                val tag = AudioFileIO.read(tmp).tag ?: return@runCatching TagData()
                fun get(k: FieldKey) = runCatching { tag.getFirst(k) }.getOrNull().orEmpty().trim()
                val art = runCatching { tag.firstArtwork }.getOrNull()
                TagData(
                    title = get(FieldKey.TITLE), artist = get(FieldKey.ARTIST), album = get(FieldKey.ALBUM),
                    albumArtist = get(FieldKey.ALBUM_ARTIST), year = get(FieldKey.YEAR), genre = get(FieldKey.GENRE),
                    track = get(FieldKey.TRACK), cover = art?.binaryData, coverMime = art?.mimeType?.ifBlank { null } ?: "image/jpeg",
                )
            } finally { tmp.delete() }
        }
    }

    /** Writes [data] into the song; the caller must already hold write access to [uri]. */
    suspend fun write(context: Context, uri: Uri, data: TagData): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val info = info(context, uri) ?: error("not found")
            val tmp = copyIn(context, uri, info.ext)
            try {
                val file = AudioFileIO.read(tmp)
                val tag = file.tagOrCreateAndSetDefault
                fun put(k: FieldKey, v: String) {
                    val t = v.trim()
                    if (t.isEmpty()) runCatching { tag.deleteField(k) } else tag.setField(k, t)
                }
                put(FieldKey.TITLE, data.title)
                put(FieldKey.ARTIST, data.artist)
                put(FieldKey.ALBUM, data.album)
                put(FieldKey.ALBUM_ARTIST, data.albumArtist)
                put(FieldKey.YEAR, data.year)
                put(FieldKey.GENRE, data.genre)
                put(FieldKey.TRACK, data.track.filter { it.isDigit() })
                tag.deleteArtworkField()
                data.cover?.let { bytes ->
                    tag.setField(AndroidArtwork().apply {
                        binaryData = bytes
                        mimeType = data.coverMime
                        pictureType = PictureTypes.DEFAULT_ID
                        description = ""
                    })
                }
                file.commit()
                check(tmp.length() > 0) { "empty result" }
                context.contentResolver.openOutputStream(uri, "wt")!!.use { out -> tmp.inputStream().use { it.copyTo(out) } }
            } finally { tmp.delete() }
            rescan(context, info.path)
        }
    }

    private fun copyIn(context: Context, uri: Uri, ext: String): File {
        val tmp = File.createTempFile("tag", ".${ext.ifBlank { "mp3" }}", context.cacheDir)
        context.contentResolver.openInputStream(uri)!!.use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
        return tmp
    }

    /** Makes MediaStore read the new tags now (title, artist, album art in the library). */
    private suspend fun rescan(context: Context, path: String?) {
        if (path == null) return
        suspendCancellableCoroutine { cont ->
            MediaScannerConnection.scanFile(context, arrayOf(path), null) { _, _ -> if (cont.isActive) cont.resume(Unit) }
        }
    }

    /** Shrinks a picked picture to at most 1000 px and re-encodes it as JPEG. */
    fun prepareCover(bytes: ByteArray): ByteArray? {
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val longest = max(bmp.width, bmp.height)
        val scaled = if (longest > 1000) {
            val f = 1000f / longest
            Bitmap.createScaledBitmap(bmp, (bmp.width * f).toInt().coerceAtLeast(1), (bmp.height * f).toInt().coerceAtLeast(1), true)
        } else bmp
        return ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }
}
