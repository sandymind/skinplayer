package id.my.sandymind.skinplayer.sync

import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** The PC this phone is paired with. The code is the shared secret: it signs, and is never sent. */
data class Pc(val hosts: List<String>, val port: Int, val code: String, val name: String) {
    companion object {
        const val PORT = 47631

        /** The QR text MediaTools shows. */
        fun fromQr(text: String): Pc? {
            val p = text.trim().split("|")
            if (p.size != 6 || p[0] != "SKINPLAYER-SYNC" || p[1] != "1") return null
            val code = cleanCode(p[4]) ?: return null
            val port = p[3].toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
            return Pc(p[2].split(",").filter { it.isNotBlank() }, port, code, p[5])
        }

        /** The 16 letters and digits typed by hand, with or without dashes. */
        fun cleanCode(s: String): String? =
            s.uppercase().filter { it.isLetterOrDigit() }.replace('0', 'O').replace('1', 'I')
                .takeIf { c -> c.length == 16 && c.all { it in 'A'..'Z' || it in '2'..'7' } }
    }
}

data class RemoteFile(val path: String, val size: Long, val mtime: Long)

class WrongCode : IOException("Pairing code refused")
class FolderMissing : IOException("Music folder missing on the PC")

/**
 * Talks to MediaTools on the PC. Plain sockets rather than HttpURLConnection, so the app does not
 * have to allow unencrypted web traffic in general; every request and every list is signed.
 */
class SyncClient(private val pc: Pc, private val host: String, private val device: String) {

    fun hello(): String = text("/hello", 4_000)

    fun manifest(): List<RemoteFile> = parseManifest(text("/manifest", 60_000))

    /** Waits up to ~25 s for the PC's Sync button; returns the time it was last pressed (0 = never). */
    fun waitForPress(known: Long): Long = text("/wait?v=$known", 35_000).toLongOrNull() ?: 0L

    fun report(state: String, vararg more: Pair<String, Any>) {
        val q = more.joinToString("") { "&${it.first}=${it.second}" }
        text("/report?state=$state$q", 4_000)
    }

    /** Streams a song; [sink] gets each chunk. Fails if the PC sends fewer or more bytes than listed. */
    fun download(file: RemoteFile, sink: (ByteArray, Int) -> Unit) {
        request("/file?p=" + enc(file.path), 20_000) { status, headers, body, _ ->
            if (status != 200) throw IOException("HTTP $status")
            val length = headers["content-length"]?.toLongOrNull() ?: -1
            if (length != file.size) throw IOException("File changed on the PC")
            val buf = ByteArray(128 * 1024)
            var left = length
            while (left > 0) {
                val n = body.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                if (n < 0) throw IOException("Connection lost")
                sink(buf, n)
                left -= n
            }
        }
    }

    private fun text(target: String, timeout: Int): String = request(target, timeout) { status, headers, body, nonce ->
        val length = headers["content-length"]?.toIntOrNull()?.takeIf { it in 0..MAX_TEXT } ?: throw IOException("Bad answer")
        val bytes = ByteArray(length)
        var at = 0
        while (at < length) { val n = body.read(bytes, at, length - at); if (n < 0) throw IOException("Connection lost"); at += n }
        if (status == 403) throw WrongCode()
        // The PC proves it knows the code too, so nobody else on the network can pose as it.
        if (!same(headers["x-sync-sig"].orEmpty(), sign(pc.code, "R".toByteArray(), nonce.toByteArray(), bytes))) throw IOException("Bad signature")
        if (status == 409) throw FolderMissing()
        if (status != 200) throw IOException("HTTP $status")
        String(bytes, Charsets.UTF_8)
    }

    private fun <T> request(target: String, timeout: Int, read: (Int, Map<String, String>, InputStream, String) -> T): T =
        Socket().use { s ->
            s.connect(InetSocketAddress(host, pc.port), 3_000)
            s.soTimeout = timeout
            val nonce = nonce()
            s.getOutputStream().write(
                ("GET $target HTTP/1.0\r\nHost: $host\r\nX-Sync-Nonce: $nonce\r\nX-Sync-Device: ${enc(device)}\r\n" +
                    "X-Sync-Auth: ${sign(pc.code, "GET".toByteArray(), target.toByteArray(), nonce.toByteArray())}\r\n\r\n").toByteArray()
            )
            val input = BufferedInputStream(s.getInputStream(), 64 * 1024)
            val status = line(input).split(" ").getOrNull(1)?.toIntOrNull() ?: throw IOException("Bad answer")
            val headers = HashMap<String, String>()
            while (true) {
                val l = line(input)
                if (l.isEmpty()) break
                headers[l.substringBefore(":").trim().lowercase()] = l.substringAfter(":").trim()
            }
            read(status, headers, input, nonce)
        }

    private fun line(input: InputStream): String {
        val sb = StringBuilder()
        while (true) {
            val c = input.read()
            if (c < 0) throw IOException("Connection lost")
            if (c == '\n'.code) return sb.toString().trimEnd('\r')
            if (sb.length > 8192) throw IOException("Bad answer")
            sb.append(c.toChar())
        }
    }

    companion object {
        private const val MAX_TEXT = 32 * 1024 * 1024
        private val random = SecureRandom()

        fun nonce() = ByteArray(16).also { random.nextBytes(it) }.hex()

        fun sign(code: String, vararg parts: ByteArray): String {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(code.toByteArray(), "HmacSHA256"))
            parts.forEachIndexed { i, p -> if (i > 0) mac.update('\n'.code.toByte()); mac.update(p) }
            return mac.doFinal().hex()
        }

        private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
        private fun same(a: String, b: String) = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())
        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

        fun parseManifest(text: String): List<RemoteFile> {
            if (!text.endsWith("END")) throw IOException("List cut short")
            return text.removeSuffix("END").lineSequence().filter { it.isNotEmpty() }.mapNotNull { l ->
                val p = l.split("\t", limit = 3)
                val size = p.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
                val time = p.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
                val path = p.getOrNull(2)?.takeIf { x -> x.split("/").none { it.isBlank() || it == "." || it == ".." } } ?: return@mapNotNull null
                RemoteFile(path, size, time)
            }.toList()
        }

        /** Asks the whole Wi-Fi where the paired PC is, for when its address changed. */
        fun discover(code: String, port: Int): Pair<String, Int>? {
            val targets = buildSet {
                add(InetAddress.getByName("255.255.255.255"))
                NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
                    .forEach { n -> n.interfaceAddresses.forEach { a -> a.broadcast?.let { add(it) } } }
            }
            DatagramSocket().use { s ->
                s.broadcast = true
                val nonce = nonce()
                val ask = "SKINSYNC1 $nonce ${sign(code, "Q".toByteArray(), nonce.toByteArray())}".toByteArray()
                repeat(2) {
                    targets.forEach { t -> runCatching { s.send(DatagramPacket(ask, ask.size, t, port)) } }
                    val end = System.nanoTime() + 1_200_000_000L
                    while (true) {
                        val left = ((end - System.nanoTime()) / 1_000_000).toInt()
                        if (left <= 0) break
                        s.soTimeout = left
                        val answer = DatagramPacket(ByteArray(256), 256)
                        try { s.receive(answer) } catch (_: IOException) { break }
                        val p = String(answer.data, 0, answer.length).split(" ")
                        if (p.size == 3 && p[0] == "SKINSYNC1" && same(p[2], sign(code, "D".toByteArray(), nonce.toByteArray(), p[1].toByteArray())))
                            return (answer.address.hostAddress ?: continue) to (p[1].toIntOrNull() ?: continue)
                    }
                }
            }
            return null
        }
    }
}
