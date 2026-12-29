package com.music.bitchord

import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.Discovery
import org.junit.Assert.assertEquals
import org.junit.Test

class DiscoveryTest {
    private fun track(id: String, name: String = id, artist: String = "Band") =
        Song(id, name, artist, null)

    @Test fun excludesHistoryAndAlternateUploads() {
        val history = listOf(track("old", "Known"))
        val rows = listOf(track("old"), track("other", " KNOWN "), track("1"), track("1"), track("2", "1"))
        assertEquals(listOf(track("1")), Discovery.select(rows, history))
    }

    @Test fun limitsEachArtistAndTheMix() {
        val rows = (1..40).map { track(it.toString()) }
        assertEquals(rows.take(2), Discovery.select(rows, emptyList()))
        val varied = rows.map { it.copy(artist = "Artist " + it.videoId) }
        assertEquals(varied.take(30), Discovery.select(varied, emptyList()))
    }

    @Test fun skipsPodcastsAndEmptyRows() {
        val rows = listOf(track(""), track("a", ""), track("b").copy(isPodcast = true))
        assertEquals(emptyList<Song>(), Discovery.select(rows, emptyList()))
    }
}
