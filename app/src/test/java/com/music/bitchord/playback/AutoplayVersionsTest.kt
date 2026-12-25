package com.music.bitchord.playback

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

class AutoplayVersionsTest {
    private fun song(title: String, artist: String = "Radiohead") =
        Song(videoId = title + artist, title = title, artist = artist, thumbnailUrl = null)

    @Test
    fun prefersAudioAndKeepsGroupOrder() {
        val original = song("Creep")
        val other = song("No Surprises")
        val batch = listOf(
            song("Creep (Live)"), other, song("Creep [한글자막]"),
            song("Creep - Remix"), song("Creep anything here"), original,
        )
        assertEquals(listOf(original, other), groupAutoplayVersions(emptyList(), batch))
        val video = original.copy(isVideo = true, videoId = "video")
        val audio = song("Creep (Audio)")
        assertEquals(listOf(audio), groupAutoplayVersions(emptyList(), listOf(video, audio)))
    }

    @Test
    fun respectsArtistAndWordBoundaries() {
        val keep = listOf(song("Creeping"), song("Creep", "Other"), song("Creep", ""))
        val batch = keep + song("Radiohead - Creep (Acoustic)", "Radiohead - Topic")
        assertEquals(keep, groupAutoplayVersions(listOf(song("Creep")), batch))
    }

    @Test
    fun groupsUnknownLabelsWithoutAnOriginal() {
        val first = song("곡명 (공연)")
        assertEquals(listOf(first), groupAutoplayVersions(emptyList(), listOf(first, song("곡명 — 다른 버전"))))
    }

    @Test
    fun topPicksGroupsDifferentUploadsOnlyWhenEnabled() {
        val first = song("Tangerine", "Greg Shilling").copy(videoId = "album", thumbnailUrl = "blue")
        val second = first.copy(videoId = "single", thumbnailUrl = "black")
        val before = song("Cinnamon Curls", "Tom Misch")
        val after = song("three a.m.", "53 Thieves")
        val station = listOf(before, first, second, after)
        assertEquals(listOf(before, first, after), groupTopPickVersions(station, true))
        assertEquals(station, groupTopPickVersions(station, false))
    }

    @Test
    fun topPicksKeepsOneSingleEditAndPrefersAudioToArtistPrefixedVideo() {
        val single = song("This Side Of Sunshine (Single Edit)", "Butcher Brown")
        val alternate = single.copy(videoId = "alternate", thumbnailUrl = "other")
        val track = song("End of Time", "Olive Jones")
        val video = song("Olive Jones - End of Time (Official Music Video)", "Olive Jones")
            .copy(isVideo = true)
        for (pair in listOf(listOf(track, video), listOf(video, track))) {
            val station = listOf(single, alternate) + pair
            assertEquals(listOf(single, track), groupTopPickVersions(station, true))
            assertEquals(station, groupTopPickVersions(station, false))
        }
    }
}
