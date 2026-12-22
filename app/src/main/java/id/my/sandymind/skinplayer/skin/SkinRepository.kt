package id.my.sandymind.skinplayer.skin

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.zip.ZipInputStream

/** Built-in skins from assets/skins/<id>/skin.json, plus skins the user imported as .zip. */
class SkinRepository(private val context: Context) {
    private val importDir = File(context.filesDir, "skins")

    fun all(): List<Skin> = builtIns() + imported()

    private fun builtIns(): List<Skin> {
        val am = context.assets
        val order = listOf("graphite", "emerald-void", "clear-glass", "flow-glass", "lime-lcd", "deep-blue")
        val dirs = am.list("skins")?.toList().orEmpty().sortedBy { order.indexOf(it).let { i -> if (i < 0) 99 else i } }
        return dirs.mapNotNull { dir ->
            runCatching {
                val json = am.open("skins/$dir/skin.json").bufferedReader().use { it.readText() }
                Skin.parse(json, builtIn = true,
                    open = { name -> runCatching { am.open("skins/$dir/${safeName(name)}") }.getOrNull() },
                    fontFile = { name -> copyAssetFont("skins/$dir/${safeName(name)}") })
            }.getOrNull()
        }
    }

    private fun imported(): List<Skin> =
        importDir.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name }?.mapNotNull { load(it) }.orEmpty()

    private fun load(dir: File): Skin? = runCatching {
        Skin.parse(File(dir, "skin.json").readText(), builtIn = false,
            open = { name -> File(dir, safeName(name)).takeIf { it.isFile }?.inputStream() },
            fontFile = { name -> File(dir, safeName(name)).takeIf { it.isFile } })
    }.getOrNull()

    /**
     * Imports a skin zip: skin.json plus optional images/font, at the zip root or inside one folder.
     * Only flat file names are kept, so a crafted zip can't write outside the skin's folder.
     */
    fun import(uri: Uri): Result<Skin> = runCatching {
        val files = LinkedHashMap<String, ByteArray>()
        var total = 0L
        context.contentResolver.openInputStream(uri).use { raw ->
            requireNotNull(raw) { "Can't open the file" }
            ZipInputStream(raw).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (e.isDirectory) continue
                    val name = e.name.replace('\\', '/').substringAfterLast('/')
                    if (name.isEmpty() || name.startsWith(".") || !ALLOWED.any { name.lowercase().endsWith(it) }) continue
                    val bytes = zip.readAtMost(MAX_ZIP_BYTES - total + 1)
                    total += bytes.size
                    require(files.size < 32 && total <= MAX_ZIP_BYTES) { "Skin is too large (max 10 MB)" }
                    files[name] = bytes
                }
            }
        }
        install(files)
    }

    /** The imported skins' files by skin id, for a backup. */
    fun importedFiles(): Map<String, List<File>> =
        importDir.listFiles()?.filter { it.isDirectory }?.associate { d -> d.name to d.listFiles()?.filter { it.isFile }.orEmpty() }.orEmpty()

    /** Checks and stores one skin's files (flat names only). [expectedId]: refuse a skin that calls itself something else. */
    fun install(files: Map<String, ByteArray>, expectedId: String? = null): Skin {
        require(files.keys.all { it == safeName(it) && !it.startsWith(".") && ALLOWED.any { e -> it.lowercase().endsWith(e) } }) { "Unexpected file in the skin" }
        val json = files["skin.json"]?.toString(Charsets.UTF_8) ?: error("skin.json not found in the zip")
        // Parse once to validate before anything is written.
        val probe = Skin.parse(json, builtIn = false, open = { n -> files[safeName(n)]?.inputStream() }, fontFile = { null })
        require(builtIns().none { it.id == probe.id }) { "A built-in skin already uses the id \"${probe.id}\"" }

        require(expectedId == null || probe.id == expectedId) { "Unexpected skin id" }

        val dir = File(importDir, probe.id)
        dir.deleteRecursively()
        dir.mkdirs()
        files.forEach { (name, bytes) -> File(dir, name).writeBytes(bytes) }
        return load(dir) ?: error("Skin could not be loaded")
    }

    fun delete(skin: Skin) {
        if (!skin.builtIn) File(importDir, skin.id).deleteRecursively()
    }

    private fun copyAssetFont(path: String): File? = runCatching {
        val out = File(context.cacheDir, "fonts/" + path.replace('/', '_'))
        if (!out.exists()) {
            out.parentFile?.mkdirs()
            context.assets.open(path).use { i -> out.outputStream().use { i.copyTo(it) } }
        }
        out
    }.getOrNull()

    private fun java.io.InputStream.readAtMost(limit: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (out.size() < limit) {
            val n = read(buf, 0, minOf(buf.size.toLong(), limit - out.size()).toInt())
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun safeName(name: String) = name.replace('\\', '/').substringAfterLast('/')

    companion object {
        const val MAX_ZIP_BYTES = 10L * 1024 * 1024
        private val ALLOWED = listOf(".json", ".png", ".jpg", ".jpeg", ".webp", ".ttf", ".otf")
    }
}
