package id.my.sandymind.skinplayer.backup

import id.my.sandymind.skinplayer.library.Track
import id.my.sandymind.skinplayer.playback.SongStats
import id.my.sandymind.skinplayer.playlist.Playlist
import id.my.sandymind.skinplayer.playlist.PlaylistItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupTest {
    private fun t(id: Long, title: String, artist: String, ms: Long = 200_000, size: Long = id * 1000) =
        Track(id, title, artist, "", 0, ms, "Music/", size)

    private val sample = Backup(
        created = 123, settings = mapOf("skin" to "graphite", "classic" to true),
        songs = mapOf(7L to SongRef(7, "Lagu \"é\"", "BTS & 방탄", 200_000, 7000)),
        playlists = listOf(Playlist("a", "Kuda", listOf(PlaylistItem("Lagu \"é\"", "BTS & 방탄", 7), PlaylistItem("Only text", "")), "https://x")),
        favorites = listOf(7), stats = mapOf(7L to SongStats(3, 1, 99)),
    )

    @Test fun roundTrip() = assertEquals(sample, Backup.parse(sample.toJson()))

    @Test fun refusesOtherFiles() {
        assertThrows(IllegalArgumentException::class.java) { Backup.parse("""{"format":1}""") }
        assertThrows(Backup.Companion.NewerFormat::class.java) { Backup.parse("""{"app":"SkinPlayer","format":2}""") }
    }

    @Test fun findsSameSongOnSamePhone() {
        val f = SongFinder(listOf(t(1, "Hello", "Adele")))
        assertEquals(1L, f.find(SongRef(1, "Hello", "Adele", 200_000, 1000))?.id)
        assertEquals("tags edited since", 1L, f.find(SongRef(1, "helo", "", 200_000, 1000))?.id)
    }

    @Test fun ignoresNumberOfAnotherSong() {
        val f = SongFinder(listOf(t(1, "Hello", "Adele"), t(2, "Dynamite", "BTS")))
        assertEquals(2L, f.find(SongRef(1, "Dynamite", "BTS", 201_000, 5))?.id)
        assertNull(f.find(SongRef(1, "Gone", "Nobody", 200_000, 5)))
        assertNull("another artist", f.find(SongRef(9, "Hello", "Lionel Richie", 200_000, 5)))
    }

    @Test fun picksVersionByLength() {
        val f = SongFinder(listOf(t(1, "Hello", "Adele", 200_000), t(2, "Hello", "Adele", 300_000)))
        assertEquals(2L, f.find(SongRef(9, "Hello", "Adele", 299_000, 5))?.id)
        assertNull(f.find(SongRef(9, "Hello", "Adele", 250_000, 5)))
    }

    @Test fun mergeKeepsChangedPlaylistsAndIsRepeatable() {
        val old = Playlist("a", "Kuda", listOf(PlaylistItem("X", "Y", 1)))
        val changed = old.copy(items = old.items + PlaylistItem("Z", "Y", 2))
        val other = Playlist("b", "Top", emptyList())
        val once = mergePlaylists(listOf(changed), listOf(old, other), "(backup)") { "new" }
        assertEquals(listOf(changed, old.copy(id = "new", name = "Kuda (backup)"), other), once)
        assertEquals(once, mergePlaylists(once, listOf(old, other), "(backup)") { "again" })
        assertEquals(listOf(old), mergePlaylists(emptyList(), listOf(old), "(backup)") { "new" })
    }

    @Test fun statsKeepTheHigherCount() =
        assertEquals(SongStats(5, 2, 90), mergeStats(SongStats(5, 0, 80), SongStats(3, 2, 90)))
}
