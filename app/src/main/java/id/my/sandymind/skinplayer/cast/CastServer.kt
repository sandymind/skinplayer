package id.my.sandymind.skinplayer.cast

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Uri
import android.util.Size
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.FileInputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.Executors

/**
 * A small web server on the phone's Wi-Fi address that hands songs and covers to a Cast device,
 * which cannot read the phone's files itself. It runs only while casting, serves only music from
 * the phone's media library, and every address carries a random token.
 */
object CastServer {
    private var server: ServerSocket? = null
    private var base: String? = null
    private val pool = Executors.newCachedThreadPool()

    /** Starts the server if needed; null when the phone has no local network address. */
    @Synchronized
    fun start(context: Context): String? {
        base?.let { return it }
        val ip = localAddress(context) ?: return null
        val socket = ServerSocket(0)
        val token = UUID.randomUUID().toString().replace("-", "")
        val app = context.applicationContext
        server = socket
        pool.execute {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                pool.execute { runCatching { client.use { serve(app, it, token) } } }
            }
        }
        return "http://${ip.hostAddress}:${socket.localPort}/$token".also { base = it }
    }

    @Synchronized
    fun stop() {
        runCatching { server?.close() }
        server = null
        base = null
    }

    fun audioUrl(base: String, mediaId: String) = "$base/a/${Uri.encode(mediaId)}"
    fun artUrl(base: String, mediaId: String) = "$base/art/${Uri.encode(mediaId)}"

    private fun localAddress(context: Context): Inet4Address? {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val props = cm.getLinkProperties(cm.activeNetwork) ?: return null
        return props.linkAddresses.map { it.address }.filterIsInstance<Inet4Address>().firstOrNull { !it.isLoopbackAddress }
    }

    private fun serve(context: Context, client: Socket, token: String) {
        client.soTimeout = 30_000
        val input = BufferedInputStream(client.getInputStream())
        val lines = generateSequence { readLine(input) }.takeWhile { it.isNotEmpty() }.toList()
        val parts = lines.firstOrNull()?.split(" ") ?: return
        val out = client.getOutputStream()
        val head = parts.getOrNull(0) == "HEAD"
        val path = parts.getOrNull(1)?.split("/")?.filter { it.isNotEmpty() } ?: return
        if (path.size != 3 || path[0] != token) return status(out, "404 Not Found")
        val uri = Uri.parse(Uri.decode(path[2]))
        // Only songs and covers from the phone's media library.
        if (uri.scheme != "content" || uri.authority != "media") return status(out, "403 Forbidden")
        when (path[1]) {
            "a" -> audio(context, out, uri, head, lines.firstOrNull { it.startsWith("range:", true) })
            "art" -> art(context, out, uri, head)
            else -> status(out, "404 Not Found")
        }
    }

    private fun audio(context: Context, out: OutputStream, uri: Uri, head: Boolean, rangeHeader: String?) {
        val fd = context.contentResolver.openAssetFileDescriptor(uri, "r") ?: return status(out, "404 Not Found")
        fd.use {
            val length = fd.length
            val mime = context.contentResolver.getType(uri) ?: "audio/mpeg"
            // "Range: bytes=start-end" lets the receiver seek.
            val range = rangeHeader?.substringAfter("=", "")?.split("-")
            val start = range?.getOrNull(0)?.trim()?.toLongOrNull() ?: 0L
            val end = range?.getOrNull(1)?.trim()?.toLongOrNull()?.coerceAtMost(length - 1) ?: (length - 1)
            val partial = range != null && length > 0
            val header = buildString {
                append(if (partial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
                append("Content-Type: $mime\r\nAccept-Ranges: bytes\r\nAccess-Control-Allow-Origin: *\r\nConnection: close\r\n")
                append("Content-Length: ${end - start + 1}\r\n")
                if (partial) append("Content-Range: bytes $start-$end/$length\r\n")
                append("\r\n")
            }
            out.write(header.toByteArray())
            if (head) return
            FileInputStream(fd.fileDescriptor).use { file ->
                file.channel.position(fd.startOffset + start)
                var left = end - start + 1
                val buf = ByteArray(64 * 1024)
                while (left > 0) {
                    val n = file.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    left -= n
                }
            }
            out.flush()
        }
    }

    private fun art(context: Context, out: OutputStream, uri: Uri, head: Boolean) {
        val bmp = runCatching { context.contentResolver.loadThumbnail(uri, Size(600, 600), null) }.getOrNull()
            ?: return status(out, "404 Not Found")
        val bytes = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
        out.write("HTTP/1.1 200 OK\r\nContent-Type: image/jpeg\r\nAccess-Control-Allow-Origin: *\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
        if (!head) out.write(bytes)
        out.flush()
    }

    private fun status(out: OutputStream, s: String) {
        out.write("HTTP/1.1 $s\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
        out.flush()
    }

    private fun readLine(input: BufferedInputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val c = input.read()
            if (c == -1) return if (sb.isEmpty()) null else sb.toString()
            if (c == '\n'.code) return sb.toString().trimEnd('\r')
            if (sb.length > 8192) return null
            sb.append(c.toChar())
        }
    }
}
