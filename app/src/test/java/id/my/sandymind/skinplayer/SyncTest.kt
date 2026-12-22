package id.my.sandymind.skinplayer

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

    @Test fun manifest() {
        assertEquals(listOf(a, b), SyncClient.parseManifest("10\t1\tA.mp3\n20\t2\tPop/B.flac\n5\t5\t../x.mp3\nEND"))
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
        val files = c.manifest()
        assertEquals(System.getenv("SYNC_FILES")!!.split("|").toSet(), files.map { it.path }.toSet())
        for (f in files) { var n = 0L; c.download(f) { _, k -> n += k }; assertEquals(f.size, n) }
        assertThrows(IOException::class.java) { c.download(RemoteFile("../secret.mp3", 1, 1)) { _, _ -> } }
        assertThrows(IOException::class.java) { SyncClient(pc.copy(code = "AAAAAAAAAAAAAAAA"), t[0], "x").hello() }
        assertEquals(pc.port, SyncClient.discover(pc.code, pc.port)?.second)
        assertNull(SyncClient.discover("AAAAAAAAAAAAAAAA", pc.port))
    }
}
