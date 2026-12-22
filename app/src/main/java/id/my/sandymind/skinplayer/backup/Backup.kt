package id.my.sandymind.skinplayer.backup

import id.my.sandymind.skinplayer.library.Track
import id.my.sandymind.skinplayer.playback.SongStats
import id.my.sandymind.skinplayer.playlist.Playlist
import id.my.sandymind.skinplayer.playlist.PlaylistItem
import id.my.sandymind.skinplayer.playlist.PlaylistMatcher
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/** A song as written in a backup: its number on that phone, and enough to find it on another one. */
data class SongRef(val id: Long, val title: String, val artist: String, val durationMs: Long, val size: Long)

fun Track.toRef() = SongRef(id, title, artist, durationMs, sizeBytes)

/** What backup.json holds. Playlist songs keep their id only when [songs] says which song it was. */
data class Backup(
    val created: Long,
    val settings: Map<String, Any>, // String or Boolean
    val songs: Map<Long, SongRef>,
    val playlists: List<Playlist>,
    val favorites: List<Long>,
    val stats: Map<Long, SongStats>,
) {
    fun toJson(): String = JSONObject().apply {
        put("app", APP); put("format", FORMAT); put("created", created)
        put("settings", JSONObject().also { o -> settings.forEach { (k, v) -> o.put(k, v) } })
        put("songs", JSONArray().also { a ->
            songs.values.forEach { a.put(JSONObject().put("id", it.id).put("title", it.title).put("artist", it.artist).put("ms", it.durationMs).put("size", it.size)) }
        })
        put("playlists", JSONArray().also { a ->
            playlists.forEach { p ->
                a.put(JSONObject().put("id", p.id).put("name", p.name).apply { p.source?.let { put("source", it) } }
                    .put("items", JSONArray().also { items ->
                        p.items.forEach { i ->
                            items.put(JSONObject().put("title", i.title).put("artist", i.artist).apply { if (i.trackId in songs) put("song", i.trackId) })
                        }
                    }))
            }
        })
        put("favorites", JSONArray().also { a -> favorites.forEach { a.put(it) } })
        put("stats", JSONArray().also { a ->
            stats.forEach { (id, s) -> a.put(JSONObject().put("song", id).put("p", s.plays).put("s", s.skips).put("t", s.lastPlayed)) }
        })
    }.toString()

    companion object {
        const val APP = "SkinPlayer"
        const val FORMAT = 1

        class NewerFormat : Exception("The backup was made by a newer SkinPlayer")

        fun parse(json: String): Backup {
            val o = JSONObject(json)
            require(o.optString("app") == APP) { "Not a SkinPlayer backup" }
            if (o.getInt("format") > FORMAT) throw NewerFormat()
            val songs = o.objects("songs").associate {
                it.getLong("id") to SongRef(it.getLong("id"), it.optString("title"), it.optString("artist"), it.optLong("ms"), it.optLong("size"))
            }
            val settings = o.optJSONObject("settings") ?: JSONObject()
            val fav = o.optJSONArray("favorites") ?: JSONArray()
            return Backup(
                created = o.optLong("created"),
                settings = settings.keys().asSequence().associateWith { settings.get(it) }.filterValues { it is String || it is Boolean },
                songs = songs,
                playlists = o.objects("playlists").map { p ->
                    Playlist(p.getString("id"), p.optString("name"), p.objects("items").map { i ->
                        PlaylistItem(i.optString("title"), i.optString("artist"), i.optLong("song", -1).takeIf { it in songs })
                    }, p.optString("source").ifBlank { null })
                },
                favorites = (0 until fav.length()).map { fav.optLong(it, -1) }.filter { it in songs },
                stats = o.objects("stats").filter { it.optLong("song", -1) in songs }.associate {
                    it.getLong("song") to SongStats(it.optInt("p").coerceAtLeast(0), it.optInt("s").coerceAtLeast(0), it.optLong("t"))
                },
            )
        }

        private fun JSONObject.objects(key: String): List<JSONObject> =
            optJSONArray(key)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()
    }
}

/**
 * Finds a backup's songs on this phone. Song numbers differ between phones, so a number only counts
 * when the song behind it is the same one; otherwise title, artist and length decide.
 */
class SongFinder(tracks: List<Track>) {
    private val byId = tracks.associateBy { it.id }
    private val byTitle = tracks.groupBy { PlaylistMatcher.norm(it.title) }

    fun find(ref: SongRef): Track? {
        byId[ref.id]?.let { if (it.sizeBytes == ref.size || sameName(it, ref)) return it }
        val same = byTitle[PlaylistMatcher.norm(ref.title)].orEmpty().filter { sameName(it, ref) }
        return same.firstOrNull { it.sizeBytes == ref.size }
            ?: same.minByOrNull { abs(it.durationMs - ref.durationMs) }?.takeIf { abs(it.durationMs - ref.durationMs) <= 5_000 }
    }

    private fun sameName(t: Track, r: SongRef) = plain(t.title) == plain(r.title) && plain(t.artist) == plain(r.artist)

    private fun plain(s: String) = s.trim().lowercase()
}

/**
 * Adds a backup's playlists to the ones on the phone; nothing is removed. A playlist that was changed
 * since the backup stays, and the backup's version is added next to it as "name [suffix]".
 */
fun mergePlaylists(now: List<Playlist>, backup: List<Playlist>, suffix: String, newId: () -> String): List<Playlist> {
    val out = now.toMutableList()
    backup.forEach { p ->
        val here = out.firstOrNull { it.id == p.id }
        when {
            here == null -> if (out.none { it.name == p.name && it.sameSongs(p) }) out += p
            here.sameSongs(p) -> {} // already there, maybe renamed
            else -> {
                val name = "${p.name} $suffix"
                if (out.none { it.name == name && it.sameSongs(p) }) out += p.copy(id = newId(), name = name)
            }
        }
    }
    return out
}

private fun Playlist.sameSongs(o: Playlist) = items.map { it.title to it.artist } == o.items.map { it.title to it.artist }

/** The higher count of both, so restoring twice doesn't count twice. */
fun mergeStats(a: SongStats, b: SongStats) =
    SongStats(maxOf(a.plays, b.plays), maxOf(a.skips, b.skips), maxOf(a.lastPlayed, b.lastPlayed))
