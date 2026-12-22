package id.my.sandymind.skinplayer.skin

import android.graphics.BitmapFactory
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream

enum class EqStyle(val key: String) {
    LED("led"), LCD("lcd"), SCOPE("scope"), ENERGY("energy");
    fun next() = entries[(ordinal + 1) % entries.size]
    companion object { fun of(s: String?) = entries.firstOrNull { it.key == s } ?: LED }
}

enum class BodyStyle(val key: String) {
    METAL("metal"), GLASS("glass"), FLAT("flat");
    companion object { fun of(s: String?) = entries.firstOrNull { it.key == s } ?: FLAT }
}

enum class KeyShape(val key: String) {
    PILL("pill"), ROUND("round"), SQUARE("square");
    companion object { fun of(s: String?) = entries.firstOrNull { it.key == s } ?: PILL }
}

data class EqLook(
    val style: EqStyle,
    val bars: Int,
    val segments: Int,
    val low: Color, val mid: Color, val high: Color, val peak: Color,
    /** Peak caps fall at this many bar-heights per second (after a short hold). */
    val peakFall: Float,
    /** LED style only: one smooth rounded bar instead of separate segments. */
    val smooth: Boolean,
    /** Energy style only: the dark dots in the field, the colour of the screen behind it. */
    val hollow: Color = Color.Black,
)

/** A skin as described in README.md ("Skin format"). Built-ins live in assets/skins, imports in filesDir/skins. */
data class Skin(
    val id: String,
    val name: String,
    val author: String,
    val builtIn: Boolean,
    val background: List<Color>,
    val animatedBackground: Boolean,
    /** Streams of comic-book energy in the equalizer's colours, over the first background colour. */
    val energyPattern: Boolean,
    val bodyStyle: BodyStyle,
    val body: List<Color>,
    val edge: Color,
    val text: Color,
    val accent: Color,
    val lcdBg: Color,
    val lcdText: Color,
    val lcdGlass: Boolean,
    val keyBg: Color,
    val keyText: Color,
    val keyShape: KeyShape,
    /** Label colour of a key that is switched on (shuffle, repeat, selected tab). */
    val keyLit: Color,
    val eq: EqLook,
    val backgroundImage: ImageBitmap?,
    val font: FontFamily,
) {
    val dark: Boolean get() = luminance(background.firstOrNull() ?: body.first()) < 0.5f

    companion object {
        const val FORMAT = 1
        const val MAX_IMAGE_BYTES = 4 * 1024 * 1024

        /** [open] reads another file of the skin (image, font) by its name inside the skin. */
        fun parse(json: String, builtIn: Boolean, open: (String) -> InputStream?, fontFile: (String) -> File?): Skin {
            val o = JSONObject(json)
            val format = o.optInt("format", 1)
            require(format <= FORMAT) { "Skin format $format is newer than this app supports" }
            val id = o.getString("id").lowercase().filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(40)
            require(id.isNotEmpty()) { "Skin id is empty" }

            val bg = o.optJSONObject("background") ?: JSONObject()
            val body = o.optJSONObject("body") ?: JSONObject()
            val lcd = o.optJSONObject("lcd") ?: JSONObject()
            val keys = o.optJSONObject("keys") ?: JSONObject()
            val eq = o.optJSONObject("equalizer") ?: JSONObject()
            val accent = color(o.optString("accent"), Color(0xFFFF8A1F))
            val lcdText = color(lcd.optString("text"), accent)

            val image = bg.optString("image").takeIf { it.isNotBlank() }?.let { name ->
                runCatching {
                    open(name)?.use { s ->
                        val bytes = s.readNBytesCompat(MAX_IMAGE_BYTES + 1)
                        require(bytes.size <= MAX_IMAGE_BYTES) { "Image $name is too large" }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                    }
                }.getOrNull()
            }
            val font = lcd.optString("font").takeIf { it.isNotBlank() }?.let { name ->
                runCatching { fontFile(name)?.let { FontFamily(Typeface.createFromFile(it)) } }.getOrNull()
            } ?: FontFamily.Monospace

            return Skin(
                id = id,
                name = o.optString("name").ifBlank { id },
                author = o.optString("author"),
                builtIn = builtIn,
                background = colors(bg.optJSONArray("colors"), listOf(Color(0xFF1B1C20))),
                animatedBackground = bg.optBoolean("animate", false),
                energyPattern = bg.optString("pattern") == "energy",
                bodyStyle = BodyStyle.of(body.optString("style")),
                body = colors(body.optJSONArray("colors"), listOf(Color(0xFF2B2D31))),
                edge = color(body.optString("edge"), Color(0x33FFFFFF)),
                text = color(o.optString("text"), Color(0xFFE0E0E0)),
                accent = accent,
                lcdBg = color(lcd.optString("bg"), Color(0xFF101010)),
                lcdText = lcdText,
                lcdGlass = lcd.optBoolean("glass", false),
                keyBg = color(keys.optString("bg"), Color(0xFF3D4046)),
                keyText = color(keys.optString("text"), Color(0xFFE7E7E7)),
                keyShape = KeyShape.of(keys.optString("shape")),
                keyLit = color(keys.optString("lit"), accent),
                eq = EqLook(
                    style = EqStyle.of(eq.optString("style")),
                    bars = eq.optInt("bars", 16).coerceIn(4, 32),
                    segments = eq.optInt("segments", 16).coerceIn(4, 40),
                    low = color(eq.optString("low"), accent),
                    mid = color(eq.optString("mid"), lcdText),
                    high = color(eq.optString("high"), Color.White),
                    peak = color(eq.optString("peak"), Color.White),
                    peakFall = eq.optDouble("peakFall", 1.0).toFloat().coerceIn(0.1f, 5f),
                    smooth = eq.optBoolean("smooth", false),
                    hollow = color(eq.optString("hollow"), color(lcd.optString("bg"), Color(0xFF101010)).copy(alpha = 1f)),
                ),
                backgroundImage = image,
                font = font,
            )
        }

        /** "#RRGGBB" or "#AARRGGBB". */
        fun color(s: String?, fallback: Color): Color {
            val h = s?.trim()?.removePrefix("#") ?: return fallback
            val v = h.toLongOrNull(16) ?: return fallback
            return when (h.length) {
                6 -> Color(0xFF000000 or v)
                8 -> Color(v)
                else -> fallback
            }
        }

        private fun colors(a: JSONArray?, fallback: List<Color>): List<Color> {
            if (a == null || a.length() == 0) return fallback
            return (0 until a.length()).map { color(a.optString(it), Color.Gray) }
        }

        private fun luminance(c: Color) = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue

        private fun InputStream.readNBytesCompat(limit: Int): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            while (out.size() < limit) {
                val n = read(buf, 0, minOf(buf.size, limit - out.size()))
                if (n < 0) break
                out.write(buf, 0, n)
            }
            return out.toByteArray()
        }
    }
}
