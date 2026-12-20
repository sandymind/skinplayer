package id.my.sandymind.skinplayer.tags

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** One song found online, with the cover at two sizes. */
data class FoundSong(
    val title: String, val artist: String, val album: String, val year: String,
    val genre: String, val track: String, val coverSmall: String, val coverLarge: String,
) {
    fun applyTo(t: TagData) = t.copy(
        title = title.ifBlank { t.title }, artist = artist.ifBlank { t.artist }, album = album.ifBlank { t.album },
        albumArtist = t.albumArtist.ifBlank { artist }, year = year.ifBlank { t.year },
        genre = genre.ifBlank { t.genre }, track = track.ifBlank { t.track },
    )
}

/**
 * Looks songs up with Apple's free iTunes Search API (no account or key). This is the only
 * time SkinPlayer goes online, and only when the user taps Search: it sends the words typed.
 */
object CoverSearch {
    private const val UA = "SkinPlayer/1 (Android)"

    suspend fun search(term: String): Result<List<FoundSong>> = withContext(Dispatchers.IO) {
        runCatching {
            val q = URLEncoder.encode(term.trim(), "UTF-8")
            val body = String(get("https://itunes.apple.com/search?media=music&entity=song&limit=15&term=$q", 512 * 1024))
            val results = JSONObject(body).optJSONArray("results") ?: return@runCatching emptyList()
            (0 until results.length()).map { results.getJSONObject(it) }.map { o ->
                val small = o.optString("artworkUrl100")
                FoundSong(
                    title = o.optString("trackName"), artist = o.optString("artistName"),
                    album = o.optString("collectionName"), year = o.optString("releaseDate").take(4),
                    genre = o.optString("primaryGenreName"),
                    track = o.optInt("trackNumber", 0).takeIf { it > 0 }?.toString().orEmpty(),
                    coverSmall = small, coverLarge = small.replace("100x100bb", "600x600bb"),
                )
            }
        }
    }

    suspend fun download(url: String): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching { get(url, 4 * 1024 * 1024) }
    }

    /** GET over HTTPS only, at most [limit] bytes. */
    private fun get(url: String, limit: Int): ByteArray {
        require(url.startsWith("https://")) { "https only" }
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            c.setRequestProperty("User-Agent", UA)
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            c.inputStream.use { inp ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = inp.read(buf); if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > limit) error("too large")
                }
                return out.toByteArray()
            }
        } finally { c.disconnect() }
    }
}
