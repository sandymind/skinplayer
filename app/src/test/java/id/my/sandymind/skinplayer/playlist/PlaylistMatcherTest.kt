package id.my.sandymind.skinplayer.playlist

import id.my.sandymind.skinplayer.library.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaylistMatcherTest {
    private fun t(id: Long, title: String, artist: String, folder: String = "Music/") =
        Track(id, title, artist, "", 0, 200_000, folder, 1)

    private val lib = listOf(
        t(1, "Dynamite", "BTS", "Music/MediaTools/"),
        t(2, "Hello", "Adele"),
        t(3, "Hello", "Lionel Richie"),
        t(4, "Renegade (feat. Taylor Swift)", "Big Red Machine"),
    )
    private val m = PlaylistMatcher(lib)

    @Test fun matchesTitleAndArtist() {
        assertEquals(3L, m.find(PlaylistItem("Hello", "Lionel Richie"))?.id)
        assertEquals(2L, m.find(PlaylistItem("Hello", "Adele"))?.id)
    }

    @Test fun ignoresFeatAndVideoSuffixes() {
        assertEquals(4L, m.find(PlaylistItem("Renegade", "Big Red Machine, Taylor Swift"))?.id)
        assertEquals(1L, m.find(PlaylistItem("Dynamite (Official MV)", "BTS"))?.id)
    }

    @Test fun missingSongIsNull() {
        assertNull(m.find(PlaylistItem("Butter", "BTS")))
        assertNull(m.find(PlaylistItem("Dynamite", "Someone Else")))
    }

    @Test fun parsesPastedText() {
        val items = PlaylistMatcher.parseText("1. BTS - Dynamite\nAdele – Hello\n\nJust A Title")
        assertEquals(PlaylistItem("Dynamite", "BTS"), items[0])
        assertEquals(PlaylistItem("Hello", "Adele"), items[1])
        assertEquals(PlaylistItem("Just A Title", ""), items[2])
    }
}
