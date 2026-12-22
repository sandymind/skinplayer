package id.my.sandymind.skinplayer.ui

import android.content.Context
import androidx.core.content.edit
import id.my.sandymind.skinplayer.skin.EqStyle
import java.util.Locale

class Prefs(context: Context) {
    private val p = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    var skinId: String
        get() = p.getString("skin", "graphite")!!
        set(v) = p.edit { putString("skin", v) }

    /** null = use the skin's own equalizer style. */
    var eqOverride: EqStyle?
        get() = p.getString("eq", null)?.let { EqStyle.of(it) }
        set(v) = p.edit { if (v == null) remove("eq") else putString("eq", v.key) }

    var indonesian: Boolean
        get() = p.getBoolean("id", Locale.getDefault().language in setOf("in", "id"))
        set(v) = p.edit { putBoolean("id", v) }

    var lyricsMode: LyricsMode
        get() = LyricsMode.of(p.getString("lyrics", null))
        set(v) = p.edit { putString("lyrics", v.key) }

    /** The library tab last open, by name (tabs were inserted since it was an index). */
    var libraryTab: String
        get() = p.getString("libtab", null) ?: "MEDIATOOLS"
        set(v) = p.edit { putString("libtab", v) }

    /** Starred songs, by MediaStore id. */
    var favorites: Set<Long>
        get() = p.getStringSet("favorites", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()
        set(v) = p.edit { putStringSet("favorites", v.map { it.toString() }.toSet()) }

    /** Folder the "add songs" list opened last; null = all folders. */
    var addFolder: String?
        get() = p.getString("addfolder", "Music/MediaTools/").takeIf { it != "*" }
        set(v) = p.edit { if (v == null) putString("addfolder", "*") else putString("addfolder", v) }

    /** The old look: player with the 3×3 keypad and no Home / Library bar. Off by default. */
    var classicUi: Boolean
        get() = p.getBoolean("classic", false)
        set(v) = p.edit { putBoolean("classic", v) }

    /** The library's folder (and subfolders); Home and the library tabs read only this one. */
    var libraryFolder: String
        get() = p.getString("libfolder", null) ?: "Music/MediaTools/"
        set(v) = p.edit { putString("libfolder", v) }

    var artMode: Boolean
        get() = p.getBoolean("artmode", false)
        set(v) = p.edit { putBoolean("artmode", v) }

    var artLyrics: ArtLyrics
        get() = ArtLyrics.of(p.getString("artlyrics", null))
        set(v) = p.edit { putString("artlyrics", v.key) }

    var songSort: SongSort
        get() = SongSort.of(p.getString("sort", null))
        set(v) = p.edit { putString("sort", v.key) }

    var playlistSort: SongSort
        get() = SongSort.of(p.getString("plsort", null), SongSort.ORDER)
        set(v) = p.edit { putString("plsort", v.key) }

    /** Equalizer timing while casting, in ms. Belongs to the TV or speaker at home, so it isn't in backups. */
    var castEqDelay: Int
        get() = p.getInt("casteq", 0).coerceIn(-2000, 2000)
        set(v) = p.edit { putInt("casteq", v) }

    /** Settings for a backup; favorites go separately, since song numbers differ between phones. */
    fun export(): Map<String, Any> = p.all.filterKeys { it in TEXTS || it in SWITCHES }.mapNotNull { (k, v) -> v?.let { k to it } }.toMap()

    /** Takes over a backup's settings; anything unknown or of the wrong kind is ignored. */
    fun import(settings: Map<String, Any>) = p.edit {
        if ("eq" !in settings) remove("eq") // the skin's own equalizer style
        settings.forEach { (k, v) ->
            if (k in TEXTS && v is String) putString(k, v)
            if (k in SWITCHES && v is Boolean) putBoolean(k, v)
        }
    }

    companion object {
        const val LIBRARY_FOLDER = "libfolder"
        private val TEXTS = setOf("skin", "eq", "lyrics", "libtab", "addfolder", LIBRARY_FOLDER, "artlyrics", "sort", "plsort")
        private val SWITCHES = setOf("id", "classic", "artmode")
    }
}
