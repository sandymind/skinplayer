package id.my.sandymind.skinplayer.sync

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.core.content.edit
import id.my.sandymind.skinplayer.library.Track
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream

/** Pairing, choices and the list of songs copied by sync. Kept out of backups: a restored list would describe another phone. */
class SyncStore(private val context: Context) {
    private val dir = File(context.noBackupFilesDir, "sync").apply { mkdirs() }
    private val pcFile = File(dir, "pc.json")

    /** One list per PC folder. The first version kept a single one, taken over by the first folder seen. */
    private fun sentFile(folder: String) = File(dir, "sent-$folder.json").also { f ->
        val old = File(dir, "sent.json")
        if (folder.isNotEmpty() && old.exists() && !f.exists()) old.renameTo(f)
    }
    private val p = context.getSharedPreferences("sync", Context.MODE_PRIVATE)

    fun pc(): Pc? = runCatching {
        val o = JSONObject(pcFile.readText())
        Pc(o.getString("hosts").split(",").filter { it.isNotBlank() }, o.getInt("port"), o.getString("code"), o.getString("name"))
    }.getOrNull()

    fun savePc(pc: Pc?) {
        if (pc == null) { pcFile.delete(); p.edit { clear() } }
        else write(pcFile, JSONObject().put("hosts", pc.hosts.joinToString(",")).put("port", pc.port).put("code", pc.code).put("name", pc.name))
    }

    var always: Boolean
        get() = p.getBoolean("always", false)
        set(v) = p.edit { putBoolean("always", v) }
    var exact: Boolean
        get() = p.getBoolean("exact", false)
        set(v) = p.edit { putBoolean("exact", v) }
    var send: Boolean
        get() = p.getBoolean("send", true)
        set(v) = p.edit { putBoolean("send", v) }
    var lastPress: Long
        get() = p.getLong("press", 0)
        set(v) = p.edit { putLong("press", v) }
    var declined: Int
        get() = p.getInt("declined", 0)
        set(v) = p.edit { putInt("declined", v) }
    var lastSync: Long
        get() = p.getLong("last", 0)
        set(v) = p.edit { putLong("last", v) }

    fun sent(folder: String): MutableMap<String, Sent> {
        val out = HashMap<String, Sent>()
        runCatching {
            val o = JSONObject(sentFile(folder).readText())
            for (k in o.keys()) o.getJSONObject(k).let { out[k] = Sent(it.getLong("s"), it.getLong("m"), it.getString("l"), it.optBoolean("p")) }
        }
        return out
    }

    fun saveSent(folder: String, m: Map<String, Sent>) = write(sentFile(folder), JSONObject().apply {
        m.forEach { (k, s) -> put(k, JSONObject().put("s", s.size).put("m", s.mtime).put("l", s.local).put("p", s.mine)) }
    })

    private fun write(f: File, o: JSONObject) {
        val tmp = File(f.path + ".tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(f)) throw IOException("Could not save ${f.name}")
    }

    // ── Songs on the phone ──

    /** Songs under Music/MediaTools: keyed by lower-case path below that folder. */
    fun present(): Map<String, LocalFile> {
        val out = HashMap<String, LocalFile>()
        context.contentResolver.query(
            AUDIO, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE),
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?", arrayOf("$ROOT%"), null,
        )?.use { c -> while (c.moveToNext()) {
            val path = c.getString(1).drop(ROOT.length) + c.getString(2)
            out[path.lowercase()] = LocalFile(path, c.getLong(3), c.getLong(0))
        } }
        return out
    }

    /** Opens a song for sending, with its real size (the library's figure can be out of date). */
    fun <T> read(f: LocalFile, use: (InputStream, Long) -> T): T =
        (context.contentResolver.openAssetFileDescriptor(uri(f.id), "r") ?: throw IOException("Could not read the song")).use { fd ->
            if (fd.length <= 0) throw IOException("Could not read the song")
            fd.createInputStream().use { use(it, fd.length) }
        }

    fun freeBytes(): Long = StatFs(Environment.getExternalStorageDirectory().path).availableBytes

    /** Copies a new song in; it becomes visible to players only once complete. Returns where it landed. */
    fun insert(f: RemoteFile, fetch: ((ByteArray, Int) -> Unit) -> Unit): String {
        val cr = context.contentResolver
        val sub = f.path.substringBeforeLast("/", "")
        val uri = cr.insert(AUDIO, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, f.path.substringAfterLast("/"))
            put(MediaStore.MediaColumns.RELATIVE_PATH, ROOT + if (sub.isEmpty()) "" else "$sub/")
            put(MediaStore.MediaColumns.MIME_TYPE, MIME[f.path.substringAfterLast(".").lowercase()] ?: "audio/mpeg")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }) ?: throw IOException("Could not create the song")
        var ok = false
        try {
            (cr.openOutputStream(uri) ?: throw IOException("Could not write the song")).use { o -> fetch { b, n -> o.write(b, 0, n) } }
            cr.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            ok = true
        } finally {
            if (!ok) runCatching { cr.delete(uri, null, null) }
        }
        // MediaStore may adjust the name; remember the real one.
        return cr.query(uri, arrayOf(MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0).drop(ROOT.length) + it.getString(1) else null } ?: f.path
    }

    /** Replaces a song's content. It is fetched completely first, so a lost connection never leaves half a song. */
    fun replace(id: Long, fetch: ((ByteArray, Int) -> Unit) -> Unit) {
        val tmp = File(context.cacheDir, "sync.part")
        try {
            tmp.outputStream().use { o -> fetch { b, n -> o.write(b, 0, n) } }
            (context.contentResolver.openOutputStream(uri(id), "wt") ?: throw IOException("Could not write the song"))
                .use { o -> tmp.inputStream().use { it.copyTo(o) } }
        } finally { tmp.delete() }
    }

    /** Only works for songs this app made; Android refuses the rest. */
    fun delete(id: Long): Boolean = runCatching { context.contentResolver.delete(uri(id), null, null) > 0 }.getOrDefault(false)

    private fun uri(id: Long): Uri = ContentUris.withAppendedId(AUDIO, id)

    companion object {
        const val ROOT = Track.MEDIATOOLS_FOLDER + "/"
        private val AUDIO = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        private val MIME = mapOf("mp3" to "audio/mpeg", "flac" to "audio/flac", "wav" to "audio/x-wav", "m4a" to "audio/mp4",
            "aac" to "audio/aac", "ogg" to "audio/ogg", "opus" to "audio/ogg")
    }
}
