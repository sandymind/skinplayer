package id.my.sandymind.skinplayer.backup

import android.content.Context
import android.net.Uri
import id.my.sandymind.skinplayer.library.MusicLibrary
import id.my.sandymind.skinplayer.playback.PlayStats
import id.my.sandymind.skinplayer.playlist.PlaylistStore
import id.my.sandymind.skinplayer.skin.SkinRepository
import id.my.sandymind.skinplayer.ui.Prefs
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** What a backup file holds, shown before restoring. */
class BackupInfo(val uri: Uri, val backup: Backup, val skins: Int)

/** [missing]: favorites whose song isn't on this phone. */
data class Restored(val playlists: Int, val favorites: Int, val skins: Int, val missing: Int)

/**
 * Saves playlists, favorites, play counts, settings and imported skins to one zip the user keeps:
 * backup.json and skins/<id>/<file>. The PC pairing stays out: it holds the pairing code, and its
 * list of synced songs describes this phone only. Music files aren't included.
 */
class BackupManager(private val context: Context) {
    private val prefs = Prefs(context)
    private val store = PlaylistStore(context)
    private val skins = SkinRepository(context)

    fun save(to: Uri): Backup {
        PlayStats.init(context)
        val tracks = MusicLibrary.load(context).associateBy { it.id }
        val playlists = store.load()
        val favorites = prefs.favorites.filter { it in tracks }
        val stats = tracks.values.mapNotNull { t -> PlayStats.find(t.uri.toString())?.let { t.id to it } }.toMap()
        val used = (playlists.flatMap { p -> p.items.mapNotNull { it.trackId } } + favorites + stats.keys).toSet()
        val backup = Backup(System.currentTimeMillis(), prefs.export(), used.mapNotNull { tracks[it]?.toRef() }.associateBy { it.id }, playlists, favorites, stats)

        // Built and read back here first, so a failure can't leave a half-written file that looks fine.
        val tmp = File(context.cacheDir, "backup.zip")
        try {
            ZipOutputStream(tmp.outputStream().buffered()).use { zip ->
                zip.putNextEntry(ZipEntry(JSON)); zip.write(backup.toJson().toByteArray()); zip.closeEntry()
                skins.importedFiles().forEach { (id, files) ->
                    files.forEach { f -> zip.putNextEntry(ZipEntry("$SKINS$id/${f.name}")); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry() }
                }
            }
            read(tmp.inputStream())
            val out = context.contentResolver.openOutputStream(to, "wt") ?: error("Can't write the file")
            out.use { o -> tmp.inputStream().use { it.copyTo(o) } }
        } finally {
            tmp.delete()
        }
        return backup
    }

    fun open(uri: Uri): BackupInfo = stream(uri).let(::read).let { (backup, skins) -> BackupInfo(uri, backup, skins) }

    fun restore(info: BackupInfo, suffix: String): Restored {
        PlayStats.init(context)
        val b = info.backup
        val tracks = MusicLibrary.load(context)
        val finder = SongFinder(tracks)
        val here = b.songs.mapValues { (_, ref) -> finder.find(ref) }

        val newSkins = restoreSkins(info.uri)
        val before = store.load()
        val merged = mergePlaylists(before, b.playlists.map { p ->
            p.copy(items = p.items.map { i -> i.copy(trackId = i.trackId?.let { here[it]?.id }) })
        }, suffix, PlaylistStore::newId)
        store.save(merged)
        val found = b.favorites.mapNotNull { here[it]?.id }.toSet()
        prefs.favorites = prefs.favorites + found
        PlayStats.merge(b.stats.mapNotNull { (id, s) -> here[id]?.let { it.uri.toString() to s } })
        // A library folder this phone doesn't have would leave the library empty.
        val folder = b.settings[Prefs.LIBRARY_FOLDER] as? String
        val known = folder != null && tracks.any { it.folder.startsWith(folder, ignoreCase = true) }
        prefs.import(if (known) b.settings else b.settings - Prefs.LIBRARY_FOLDER)
        return Restored(merged.size - before.size, found.size, newSkins, b.favorites.size - b.favorites.count { here[it] != null })
    }

    private fun stream(uri: Uri) = context.contentResolver.openInputStream(uri) ?: error("Can't open the file")

    private fun read(input: InputStream): Pair<Backup, Int> {
        var json: String? = null
        val ids = HashSet<String>()
        entries(input) { name, zip ->
            if (name == JSON) json = zip.readAtMost(MAX_JSON).toString(Charsets.UTF_8)
            else if (name.startsWith(SKINS) && name.endsWith("/skin.json")) ids += name
        }
        return Backup.parse(requireNotNull(json) { "Not a SkinPlayer backup" }) to ids.size
    }

    /** Skins already on the phone stay as they are. Files of one skin follow each other in the zip. */
    private fun restoreSkins(uri: Uri): Int {
        val have = skins.importedFiles().keys
        var id = ""
        var size = 0L
        var added = 0
        val files = LinkedHashMap<String, ByteArray>()
        fun install() {
            if (files.isNotEmpty() && runCatching { skins.install(files, id) }.isSuccess) added++
            files.clear(); size = 0
        }
        entries(stream(uri)) { name, zip ->
            val parts = name.split('/')
            if (parts.size != 3 || parts[0] + "/" != SKINS || parts[1] in have) return@entries
            if (parts[1] != id) { install(); id = parts[1] }
            val bytes = zip.readAtMost(SkinRepository.MAX_ZIP_BYTES - size)
            size += bytes.size
            files[parts[2]] = bytes
        }
        install()
        return added
    }

    private fun entries(input: InputStream, each: (String, InputStream) -> Unit) {
        var count = 0
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                require(++count <= 5_000) { "The backup has too many files" }
                if (!e.isDirectory) each(e.name, zip)
            }
        }
    }

    private fun InputStream.readAtMost(limit: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = read(buf)
            if (n < 0) return out.toByteArray()
            require(out.size() + n <= limit) { "The backup is too large" }
            out.write(buf, 0, n)
        }
    }

    private companion object {
        const val JSON = "backup.json"
        const val SKINS = "skins/"
        const val MAX_JSON = 32L * 1024 * 1024
    }
}
