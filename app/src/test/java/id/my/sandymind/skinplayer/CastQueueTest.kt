package id.my.sandymind.skinplayer

import id.my.sandymind.skinplayer.playback.CastQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CastQueueTest {
    private val songs = (1..22).map { "s$it" }
    private fun queue() = CastQueue<String> { it }.apply { set(songs) }
    /** What a device reports: every key, but names only around [current]. */
    private fun reported(list: List<String>, current: Int) =
        list.mapIndexed { i, s -> ((songs.indexOf(s) + 100) as Any) to if (i in current - 1..current + 1) s else "" }

    @Test fun namesOnlyThreeSongs() = assertEquals(songs, queue().resolve(reported(songs, 5)))

    @Test fun emptyListIsNotTheQueue() = assertNull(queue().resolve(emptyList()))

    @Test fun nothingNamedYet() = assertNull(queue().resolve(songs.map { (it as Any) to "" }))

    @Test fun removedSongStaysRemoved() {
        val q = queue()
        q.resolve(reported(songs, 5))
        val less = songs - "s15"
        assertEquals(less, q.resolve(reported(less, 5)))
    }

    @Test fun editedSongKeepsTheRest() {
        val q = queue()
        q.resolve(reported(songs, 5))
        q.add(listOf("s6"))
        val now = songs.mapIndexed { i, s -> ((if (s == "s6") 500 else i + 100) as Any) to if (i in 4..6) s else "" }
        assertEquals(songs, q.resolve(now))
    }

    @Test fun unknownListIsNotSaved() = assertNull(queue().resolve(listOf<Pair<Any, String>>(1 to "", 2 to "x", 3 to "")))

    @Test fun newListReplacesTheOld() {
        val q = queue()
        q.resolve(reported(songs, 5))
        q.set(listOf("s3", "s1"))
        assertEquals(listOf("s3", "s1"), q.resolve(listOf<Pair<Any, String>>(900 to "s3", 901 to "")))
    }
}
