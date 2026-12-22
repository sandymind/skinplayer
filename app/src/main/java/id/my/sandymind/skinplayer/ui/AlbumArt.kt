package id.my.sandymind.skinplayer.ui

import android.graphics.BitmapFactory
import android.content.Context
import android.net.Uri
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import id.my.sandymind.skinplayer.tags.CoverSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Covers already loaded, keyed by song and edit generation. */
object ArtCache {
    // Sized by bytes: list thumbnails are small, the player's cover is big.
    private val cache = object : LruCache<String, ImageBitmap>(32 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }
    private val missing = HashSet<String>()

    /** Bumped after tags are saved, so every cover is read again. */
    var generation by mutableIntStateOf(0); private set
    fun invalidate() { cache.evictAll(); synchronized(missing) { missing.clear() }; generation++ }

    // One request at a time per song: rows, cards and the player often want the same cover at once.
    private val locks = Array(16) { Mutex() }
    fun lock(uri: String): Mutex = locks[(uri.hashCode() and Int.MAX_VALUE) % locks.size]

    fun peek(key: String): ImageBitmap? = cache.get(key)
    fun isMissing(key: String) = synchronized(missing) { key in missing }
    fun put(key: String, bmp: ImageBitmap?) {
        if (bmp != null) cache.put(key, bmp) else synchronized(missing) { missing += key }
    }
}

/** The cover embedded in the song at [uri] (as MediaStore sees it), or [fallback] when there is none. */
@Composable
fun AlbumArt(uri: String?, modifier: Modifier = Modifier, px: Int = 512, fallback: @Composable () -> Unit) {
    val context = LocalContext.current
    val gen = ArtCache.generation
    val key = "$uri#$px#$gen"
    // produceState keeps its last value when the key changes, so the previous song's cover
    // stayed up; start every song from its own cached cover (or none) instead.
    val bmp by produceState(ArtCache.peek(key), key) {
        value = ArtCache.peek(key)
        if (uri == null || value != null || ArtCache.isMissing(key)) return@produceState
        value = withContext(Dispatchers.IO) {
            ArtCache.lock(uri).withLock {
                ArtCache.peek(key) ?: load(context, uri, px).also { ArtCache.put(key, it) }
            }
        }
    }
    Box(modifier) {
        val b = bmp
        if (b != null) Image(b, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        else fallback()
    }
}

/**
 * Android 10 can fail to hand out a cover while it is still making the small picture for another
 * request, so a cover only counts as missing after a few tries.
 */
private suspend fun load(context: Context, uri: String, px: Int): ImageBitmap? {
    repeat(3) { n ->
        if (n > 0) delay(200L * n)
        runCatching { context.contentResolver.loadThumbnail(Uri.parse(uri), Size(px, px), null).asImageBitmap() }.onSuccess { return it }
    }
    return null
}

/** A cover-sized placeholder: a small disc drawn in the LCD colour. */
@Composable
fun ArtPlaceholder(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.12f))) {
        val r = size.minDimension * 0.32f
        val c = Offset(size.width / 2, size.height / 2)
        drawCircle(color.copy(alpha = 0.5f), r, c, style = Stroke(width = size.minDimension * 0.05f))
        drawCircle(color.copy(alpha = 0.5f), r * 0.22f, c)
    }
}

/** A picture from the web (search results), or raw bytes when given. */
@Composable
fun WebImage(url: String?, modifier: Modifier = Modifier, bytes: ByteArray? = null, fallback: @Composable () -> Unit) {
    val bmp by produceState<ImageBitmap?>(bytes?.let { decode(it) }, url, bytes) {
        value = bytes?.let { decode(it) }
        if (value != null || url.isNullOrBlank()) return@produceState
        value = CoverSearch.download(url).getOrNull()?.let { decode(it) }
    }
    Box(modifier) {
        val b = bmp
        if (b != null) Image(b, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        else fallback()
    }
}

private fun decode(b: ByteArray): ImageBitmap? = runCatching { BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() }.getOrNull()
