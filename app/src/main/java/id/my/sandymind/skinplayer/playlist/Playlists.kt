package id.my.sandymind.skinplayer.playlist

import android.content.Context
import id.my.sandymind.skinplayer.library.Track
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.Normalizer
import java.util.UUID

/** One song of a playlist. Imported songs are only text until a matching file is on the phone. */
data class PlaylistItem(val title: String, val artist: String, val trackId: Long? = null)

data class Playlist(
    val id: String,
    val name: String,
    val items: List<PlaylistItem>,
    /** The Spotify / YouTube link it was imported from, if any. */
    val source: String? = null,
)

/** Playlists in filesDir/playlists.json. */
class PlaylistStore(context: Context) {
    private val file = File(context.filesDir, "playlists.json")

    fun load(): List<Playlist> {
        val a = runCatching { JSONArray(file.readText()) }.getOrNull() ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val items = o.optJSONArray("items") ?: JSONArray()
            Playlist(
                id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                name = o.optString("name"),
                source = o.optString("source").ifBlank { null },
                items = (0 until items.length()).mapNotNull { j ->
                    val it = items.optJSONObject(j) ?: return@mapNotNull null
                    PlaylistItem(it.optString("title"), it.optString("artist"), it.optLong("track", -1).takeIf { id -> id >= 0 })
                },
            )
        }
    }

    fun save(list: List<Playlist>) {
        val a = JSONArray()
        list.forEach { p ->
            a.put(JSONObject().apply {
                put("id", p.id); put("name", p.name); p.source?.let { put("source", it) }
                put("items", JSONArray().apply {
                    p.items.forEach { i ->
                        put(JSONObject().apply { put("title", i.title); put("artist", i.artist); i.trackId?.let { put("track", it) } })
                    }
                })
            })
        }
        val tmp = File(file.path + ".tmp")
        tmp.writeText(a.toString())
        tmp.renameTo(file)
    }

    companion object {
        fun newId(): String = UUID.randomUUID().toString()
    }
}

/**
 * Finds the file for each playlist song: by the id it was added with, else by title and artist,
 * so songs downloaded later (e.g. by MediaTools) are picked up on their own.
 */
class PlaylistMatcher(tracks: List<Track>) {
    private val byId = tracks.associateBy { it.id }
    // MediaTools downloads first, so the tagged copy wins over a stray duplicate.
    private val byTitle = tracks.sortedByDescending { it.fromMediaTools }.groupBy { norm(it.title) }

    fun find(item: PlaylistItem): Track? {
        item.trackId?.let { id -> byId[id]?.let { return it } }
        val candidates = byTitle[norm(item.title)] ?: byTitle[norm(stripExtras(item.title))] ?: return null
        val artists = splitArtists(item.artist)
        if (artists.isEmpty()) return candidates.first()
        return candidates.firstOrNull { t -> splitArtists(t.artist).any { it in artists } }
            ?: candidates.firstOrNull { t -> artists.any { a -> norm(t.artist).contains(a) } }
    }

    companion object {
        fun norm(s: String): String = Normalizer.normalize(stripExtras(s).lowercase(), Normalizer.Form.NFKD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^\\p{L}\\p{N}]+"), "")

        /** "Song (feat. X)", "Song - Remastered 2011", "Song [Official Video]" -> "Song" */
        fun stripExtras(s: String): String = s
            .replace(Regex("""\s*[(\[][^)\]]*(feat|ft\.|with|official|video|audio|lyric|remaster|version|mv)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+-\s+.*(remaster|version|edit|mix|live).*$""", RegexOption.IGNORE_CASE), "")
            .trim()

        fun splitArtists(s: String): Set<String> =
            s.split(Regex("""\s*(,|&| x | feat\.? | ft\.? | and )\s*""", RegexOption.IGNORE_CASE))
                .map { norm(it) }.filter { it.isNotEmpty() }.toSet()

        /** "Artist - Title" per line; lines without a dash are titles. */
        fun parseText(text: String): List<PlaylistItem> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
            .map { line ->
                val l = line.removePrefix("•").removePrefix("-").trim().replace(Regex("""^\d+[.)]\s*"""), "")
                val dash = Regex("""\s+[-–—]\s+""").find(l)
                if (dash == null) PlaylistItem(l, "")
                else PlaylistItem(l.substring(dash.range.last + 1).trim(), l.substring(0, dash.range.first).trim())
            }
    }
}
