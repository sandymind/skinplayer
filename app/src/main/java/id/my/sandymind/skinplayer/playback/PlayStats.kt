package id.my.sandymind.skinplayer.playback

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import id.my.sandymind.skinplayer.backup.mergeStats
import org.json.JSONObject
import java.io.File

/** How often each song was heard or skipped, for Home's "most played" and "forgotten" rows. */
data class SongStats(val plays: Int = 0, val skips: Int = 0, val lastPlayed: Long = 0)

/**
 * Listening statistics in filesDir/stats.json, keyed by mediaId (the song's content URI).
 * The playback service writes them; the screens read them. Same process, so one shared object.
 */
object PlayStats {
    /** A song counts as heard after this much; leaving it earlier is a skip. */
    const val HEARD_MS = 30_000L

    private var file: File? = null
    private val map = HashMap<String, SongStats>()
    /** Bumped on every change, so Home recomposes. */
    var version by mutableIntStateOf(0); private set

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val f = File(context.filesDir, "stats.json").also { file = it }
        runCatching {
            val o = JSONObject(f.readText())
            o.keys().forEach { k ->
                val s = o.getJSONObject(k)
                map[k] = SongStats(s.optInt("p"), s.optInt("s"), s.optLong("t"))
            }
        }
    }

    @Synchronized
    fun get(id: String): SongStats = map[id] ?: SongStats()

    /** null when the song was never played or skipped. */
    @Synchronized
    fun find(id: String): SongStats? = map[id]

    /** Adds the counts from a backup. */
    @Synchronized
    fun merge(stats: List<Pair<String, SongStats>>) {
        stats.forEach { (id, s) -> map[id] = mergeStats(get(id), s) }
        save()
        version++
    }

    @Synchronized
    fun record(id: String, heard: Boolean) {
        val s = get(id)
        map[id] = if (heard) s.copy(plays = s.plays + 1, lastPlayed = System.currentTimeMillis()) else s.copy(skips = s.skips + 1)
        save()
        version++
    }

    private fun save() {
        val f = file ?: return
        val o = JSONObject()
        map.forEach { (k, s) -> o.put(k, JSONObject().put("p", s.plays).put("s", s.skips).put("t", s.lastPlayed)) }
        runCatching { File(f.path + ".tmp").apply { writeText(o.toString()) }.renameTo(f) }
    }
}
