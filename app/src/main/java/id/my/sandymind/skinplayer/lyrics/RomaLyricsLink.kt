package id.my.sandymind.skinplayer.lyrics

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import id.my.sandymind.skinplayer.playlist.PlaylistMatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LyricLine(val timeMs: Long, val original: String, val romanized: String)

enum class LyricsStatus {
    /** RomaLyrics isn't installed: the feature is off. */
    NOT_INSTALLED,
    /** Installed, but a version without the lyrics provider. */
    NEEDS_UPDATE,
    /** RomaLyrics doesn't see any music yet (usually: notification access not granted). */
    NO_ACCESS,
    LOADING, NOT_FOUND, OFFLINE,
    /** RomaLyrics is following another app's song. */
    OTHER_SONG,
    LOADED,
}

/**
 * Reads the lyrics RomaLyrics found for the song that is playing, through its LyricsProvider
 * (see RomaLyrics' share/LyricsProvider.kt). Everything stays on the phone.
 */
class RomaLyricsLink(context: Context) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var status by mutableStateOf(LyricsStatus.NOT_INSTALLED); private set
    var lines by mutableStateOf<List<LyricLine>>(emptyList()); private set
    var synced by mutableStateOf(false); private set
    var offsetMs by mutableStateOf(0L); private set

    private var pkg: String? = null
    private var observer: ContentObserver? = null
    private var expectTitle: String = ""
    private var loadJob: Job? = null

    private fun uri(p: String) = Uri.parse("content://$p.lyrics/current")

    /** Re-checks which RomaLyrics is installed; call on resume. */
    fun refreshInstall() {
        val pm = app.packageManager
        val installed = PACKAGES.filter { runCatching { pm.getPackageInfo(it, 0) }.isSuccess }
        val withProvider = installed.firstOrNull { pm.resolveContentProvider("$it.lyrics", 0) != null }
        pkg = withProvider
        status = when {
            installed.isEmpty() -> LyricsStatus.NOT_INSTALLED
            withProvider == null -> LyricsStatus.NEEDS_UPDATE
            else -> if (status == LyricsStatus.NOT_INSTALLED || status == LyricsStatus.NEEDS_UPDATE) LyricsStatus.LOADING else status
        }
    }

    val available get() = pkg != null

    /** Starts following RomaLyrics for the song titled [title]. */
    fun start(title: String) {
        expectTitle = title
        val p = pkg ?: return
        if (observer == null) {
            observer = object : ContentObserver(main) { override fun onChange(selfChange: Boolean) = load() }
            runCatching { app.contentResolver.registerContentObserver(uri(p), false, observer!!) }
        }
        load()
    }

    fun stop() {
        observer?.let { runCatching { app.contentResolver.unregisterContentObserver(it) } }
        observer = null
        setHostVisible(false)
    }

    /** Asks RomaLyrics to keep its own floating notch closed while we show the lyrics. */
    fun setHostVisible(visible: Boolean) {
        val p = pkg ?: return
        scope.launch(Dispatchers.IO) {
            runCatching { app.contentResolver.call(uri(p), "host_lyrics_visible", null, Bundle().apply { putBoolean("visible", visible) }) }
        }
    }

    private fun load() {
        val p = pkg ?: return
        loadJob?.cancel()
        loadJob = scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.query(uri(p), null, null, null, null)?.use { c ->
                        val list = ArrayList<LyricLine>(c.count)
                        while (c.moveToNext()) list += LyricLine(c.getLong(0), c.getString(1).orEmpty(), c.getString(2).orEmpty())
                        c.extras to list
                    }
                }.getOrNull()
            } ?: return@launch
            val (extras, list) = r
            val state = extras.getString("state")
            val title = extras.getString("title").orEmpty()
            val same = title.isNotBlank() && PlaylistMatcher.norm(title) == PlaylistMatcher.norm(expectTitle)
            offsetMs = extras.getLong("offset_ms")
            synced = extras.getBoolean("synced")
            status = when {
                state == null || state == "idle" || extras.getString("package") == null -> LyricsStatus.NO_ACCESS
                !same -> if (extras.getString("package") == app.packageName) LyricsStatus.LOADING else LyricsStatus.OTHER_SONG
                state == "loading" -> LyricsStatus.LOADING
                state == "offline" -> LyricsStatus.OFFLINE
                state == "loaded" -> LyricsStatus.LOADED
                else -> LyricsStatus.NOT_FOUND
            }
            lines = if (status == LyricsStatus.LOADED) list else emptyList()
        }
    }

    fun openRomaLyrics(context: Context) {
        val p = pkg ?: PACKAGES.first()
        val launch = context.packageManager.getLaunchIntentForPackage(p)
        if (launch != null) context.startActivity(launch) else openStore(context)
    }

    fun openStore(context: Context) {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${PACKAGES.first()}"))
        runCatching { context.startActivity(market) }.onFailure {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${PACKAGES.first()}")))
        }
    }

    companion object {
        /** The Play version first, then a debug build. */
        val PACKAGES = listOf("com.sandymind.romalyrics", "com.sandymind.romalyrics.debug")

        /** Index of the line being sung at [positionMs], or -1 before the first one. */
        fun indexAt(lines: List<LyricLine>, positionMs: Long): Int {
            var lo = 0; var hi = lines.size - 1; var found = -1
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                if (lines[mid].timeMs <= positionMs) { found = mid; lo = mid + 1 } else hi = mid - 1
            }
            return found
        }
    }
}
