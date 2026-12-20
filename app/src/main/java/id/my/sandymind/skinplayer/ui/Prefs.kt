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

    var libraryTab: Int
        get() = p.getInt("tab", 0)
        set(v) = p.edit { putInt("tab", v) }
}
