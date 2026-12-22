package id.my.sandymind.skinplayer

import id.my.sandymind.skinplayer.sync.LocalFile
import id.my.sandymind.skinplayer.sync.Pc
import id.my.sandymind.skinplayer.sync.RemoteFile
import id.my.sandymind.skinplayer.sync.Sent
import id.my.sandymind.skinplayer.sync.SyncClient
import id.my.sandymind.skinplayer.sync.SyncPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SyncTest {
    private val a = RemoteFile("A.mp3", 10, 1)
    private val b = RemoteFile("Pop/B.flac", 20, 2)

    @Test fun newSongsAreCopied() {
        val p = SyncPlan.of(listOf(a, b), setOf("a.mp3"), emptyMap(), exact = false)
        assertEquals(listOf(b), p.add)
        assertTrue(p.update.isEmpty() && p.remove.isEmpty())
    }

    @Test fun onlySyncedSongsAreReplaced() {
        // A was copied and has since changed on the PC; B is there but came from elsewhere.
        val p = SyncPlan.of(listOf(a, b), setOf("a.mp3", "pop/b.flac"), mapOf("a.mp3" to Sent(9, 1, "A.mp3")), exact = false)
        assertEquals(listOf(a), p.update)
        assertTrue(p.add.isEmpty())
    }

    @Test fun removalNeedsExactAndOnlyTouchesSyncedSongs() {
        val sent = mapOf("old.mp3" to Sent(1, 1, "Old.mp3"), "gone.mp3" to Sent(1, 1, "gone.mp3"))
        val here = setOf("old.mp3", "mine.mp3", "a.mp3")
        assertTrue(SyncPlan.of(listOf(a), here, sent, exact = false).isEmpty)
        assertEquals(listOf("old.mp3"), SyncPlan.of(listOf(a), here, sent, exact = true).remove)
    }

    @Test fun renamedByAndroidIsNotCopiedAgain() {
        val p = SyncPlan.of(listOf(a), setOf("a (1).mp3"), mapOf("a.mp3" to Sent(10, 1, "A (1).mp3")), exact = false)
        assertTrue(p.isEmpty)
    }

    @Test fun songsOnlyOnThePhoneAreSent() {
        val new = LocalFile("New.mp3", 7, 1)
        val mine = listOf(new, LocalFile("a.MP3", 99, 2), LocalFile("B.flac", 20, 3), LocalFile("Gone (1).mp3", 5, 4), LocalFile("x.mid", 5, 5))
        val here = mine.map { it.path.lowercase() }.toSet()
        // A is on the PC, B too (in a folder), Gone was there and has been deleted there, x is no supported format.
        val sent = mapOf("gone.mp3" to Sent(5, 1, "Gone (1).mp3"))
        assertEquals(listOf(new), SyncPlan.of(listOf(a, b), here, sent, exact = false, mine = mine).send)
        assertTrue(SyncPlan.of(listOf(a, b), here, sent, exact = false).send.isEmpty())
    }

    @Test fun songsFromThePhoneAreNeverReplacedOrDeletedHere() {
        val sent = mapOf("a.mp3" to Sent(1, 1, "A.mp3", mine = true), "gone.mp3" to Sent(5, 1, "Gone.mp3", mine = true))
        val mine = listOf(LocalFile("A.mp3", 1, 1), LocalFile("Gone.mp3", 5, 2))
        assertTrue(SyncPlan.of(listOf(a), setOf("a.mp3", "gone.mp3"), sent, exact = true, mine = mine).isEmpty)
    }

    @Test fun manifest() {
        val m = SyncClient.parseManifest("ID\t0\tabc123\nUPLOAD\t0\t1\n10\t1\tA.mp3\nEND")
        assertEquals(Triple(listOf(a), "abc123", true), Triple(m.files, m.id, m.accepts))
        assertEquals(listOf(a, b), SyncClient.parseManifest("10\t1\tA.mp3\n20\t2\tPop/B.flac\n5\t5\t../x.mp3\nEND").files)
        assertThrows(IOException::class.java) { SyncClient.parseManifest("10\t1\tA.mp3\n20\t2\tPo") }
    }

    @Test fun pairing() {
        val pc = Pc.fromQr("SKINPLAYER-SYNC|1|192.168.1.5,10.0.0.2|47631|ABCDEFGHIJKLMNOP|PC-SAYA")!!
        assertEquals(listOf("192.168.1.5", "10.0.0.2"), pc.hosts)
        assertEquals("ABCDEFGHIJKLMNOP", Pc.cleanCode("abcd-efgh ijkl-mnop"))
        assertNull(Pc.fromQr("https://example.com"))
        assertNull(Pc.cleanCode("ABCD"))
    }

    /** Against a running phonesync.py: SYNC_TEST="host|port|code", its folder holding exactly the files named in SYNC_FILES. */
    @Test fun liveServer() {
        val t = System.getenv("SYNC_TEST")?.split("|") ?: return
        val pc = Pc(listOf(t[0]), t[1].toInt(), t[2], "PC")
        val c = SyncClient(pc, t[0], "Tés HP")
        assertTrue(c.hello().isNotEmpty())
        val files = c.manifest().files
        assertEquals(System.getenv("SYNC_FILES")!!.split("|").toSet(), files.map { it.path }.toSet())
        for (f in files) { var n = 0L; c.download(f) { _, k -> n += k }; assertEquals(f.size, n) }
        assertThrows(IOException::class.java) { c.download(RemoteFile("../secret.mp3", 1, 1)) { _, _ -> } }
        assertThrows(IOException::class.java) { SyncClient(pc.copy(code = "AAAAAAAAAAAAAAAA"), t[0], "x").hello() }
        fun put(path: String, data: ByteArray, size: Long = data.size.toLong()) = c.upload(path, size, data.inputStream()) {}
        val song = ByteArray(300_000) { it.toByte() }
        val got = put("Dari HP/Lagu é: 1?.mp3", song)
        assertEquals("Dari HP/Lagu é_ 1_.mp3" to 300_000L, got.path to got.size)
        assertTrue(got in c.manifest().files)
        assertEquals("Dari HP/Lagu é_ 1_ (2).mp3", put("Dari HP/Lagu é: 1?.mp3", ByteArray(5)).path)
        for (bad in listOf("../out.mp3", "a/../../out.mp3", "C:/out.exe", "x.exe", ".hidden.mp3")) assertThrows(IOException::class.java) { put(bad, ByteArray(5)) }
        assertThrows(IOException::class.java) { put("Putus.mp3", song, 900_000) }
        assertThrows(IOException::class.java) { SyncClient(pc.copy(code = "AAAAAAAAAAAAAAAA"), t[0], "x").upload("Salah.mp3", 5, ByteArray(5).inputStream()) {} }
        assertEquals(files.size + 2, c.manifest().files.size)
        assertEquals(pc.port, SyncClient.discover(pc.code, pc.port)?.second)
        assertNull(SyncClient.discover("AAAAAAAAAAAAAAAA", pc.port))
    }
}
