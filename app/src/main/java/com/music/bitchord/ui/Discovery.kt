package com.music.bitchord.ui

import com.music.bitchord.data.YtMusicRepository as Music
import com.music.bitchord.data.model.*
import com.music.bitchord.data.scrobbling.LastFM
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.data.stats.ReplayPeriod
import kotlinx.coroutines.*
import java.time.LocalDate
import java.util.Locale
import kotlin.random.Random

internal object Discovery {
    private fun entry(ko: String, en: String, key: String) =
        MoodGenre(if (Locale.getDefault().language == "ko") ko else en, "discover/$key", null)

    val categories get() = listOf(
        entry("오늘의 발견", "Daily discovery", "daily"),
        entry("최신 앨범·싱글", "New releases", "new"),
        entry("한국 차트", "Korea charts", "KR"),
        entry("글로벌 차트", "Global charts", "ZZ"),
        entry("일본 차트", "Japan charts", "JP"),
        entry("미국 차트", "US charts", "US"),
        entry("이번 주 발견", "Weekly discovery", "weekly"),
        entry("장르별 인기곡", "Genre playlists", "genres"),
        entry("인기 음악 찾기", "Trending playlists", "trends"),
    ) + if (LastFM.canDiscover()) listOf(entry("Last.fm 유사 음악", "Last.fm similar", "similar"))
        else emptyList()

    suspend fun load(category: MoodGenre): List<HomeShelf> {
        val key = category.browseId.removePrefix("discover/")
        val shelves = when (key) {
            "new" -> releases()
            "genres" -> coroutineScope {
                listOf("Jazz fusion", "Funk", "Progressive rock", "Metal").map { genre ->
                    async { playlists("Top $genre songs", genre).map { it.copy(title = genre, subtitle = it.title) } }
                }.awaitAll().flatten()
            }
            "daily", "weekly", "similar" -> mix(category, key)
            "trends" -> playlists("Trending music", "YouTube Music")
            else -> {
                val region = mapOf("KR" to "South Korea", "ZZ" to "Global", "JP" to "Japan", "US" to "United States").getValue(key)
                Music.charts(key).getOrNull().orEmpty().filter { it.items.isNotEmpty() }
                    .ifEmpty { playlists("Top songs $region", region) }
            }
        }
        return shelves.filter { it.items.isNotEmpty() }
    }

    private val trending = Regex("급상승|인기 상승|trending|on the rise|rising|急上昇", RegexOption.IGNORE_CASE)

    internal fun chartRows(regions: List<List<HomeShelf>>, rising: Boolean): List<ShelfItem> {
        val lists = regions.map { shelves ->
            shelves.filter { trending.containsMatchIn(it.title) == rising }
                .flatMap { it.items }.filterNot { it.videoId.isNullOrBlank() }
        }
        return (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { i ->
            lists.mapNotNull { it.getOrNull(i) }
        }.distinctBy { it.videoId }.take(30)
    }

    suspend fun homeMixes(): List<HomeShelf> = coroutineScope {
        val korean = Locale.getDefault().language == "ko"
        val regions = listOf("KR", "ZZ").map { code -> async {
            withTimeoutOrNull(9000) { Music.charts(code).getOrNull() }.orEmpty()
        } }.awaitAll()
        listOf(false, true).map { rising -> async {
            val title = when {
                rising -> if (korean) "인기 급상승 믹스" else "Trending mix"
                else -> if (korean) "최신 차트 믹스" else "Latest chart mix"
            }
            val rows = chartRows(regions, rising)
            val fallback = if (rows.size >= 5) emptyList() else withTimeoutOrNull(9000) {
                val query = if (rising) "인기 급상승 음악 Korea trending music" else "Top songs South Korea"
                val playlist = playlists(query, "").first().items.firstOrNull { it.browseId?.startsWith("VL") == true }
                playlist?.browseId?.let { Music.browseSongs(it).getOrNull() }?.songs.orEmpty()
                    .filterNot { it.isPodcast || it.videoId.isBlank() }
                    .map { ShelfItem(it.title, it.artist, it.thumbnailUrl, it.videoId, null, it.isVideo) }
            }.orEmpty()
            val tracks = (rows + fallback).distinctBy { it.videoId }.take(30)
            val source = if (tracks.size > rows.size) {
                if (korean) "재생목록 검색 결과 포함" else "Includes playlist search results"
            } else "YouTube Music"
            HomeShelf(title, tracks, source, layout = ShelfLayout.LIST)
        } }.awaitAll().filter { it.items.isNotEmpty() }
    }

    private suspend fun releases(): List<HomeShelf> {
        val shelves = Music.homeSupplement("FEmusic_new_releases").getOrThrow()
        val names = ListeningStats.summary(ReplayPeriod.ALL_TIME).artists.take(40)
            .map { it.title.trim().lowercase() }.toSet()
        val matching = shelves.flatMap { it.items }.filter { item ->
            item.subtitle.split(" • ", " · ", ", ").any { it.trim().lowercase() in names }
        }.distinctBy { it.browseId ?: it.videoId ?: it.title }
        if (matching.isEmpty()) return shelves
        val title = if (Locale.getDefault().language == "ko") "자주 듣는 아티스트의 신곡" else "New from your artists"
        return listOf(HomeShelf(title, matching)) + shelves.map { it.copy(items = it.items - matching.toSet()) }
    }

    // Never present community search results as a verified ranking.
    private suspend fun playlists(query: String, region: String): List<HomeShelf> {
        val rows = Music.search(query, SearchFilter.PLAYLISTS).getOrNull().orEmpty()
            .filterIsInstance<SearchResult.Browse>().map { it.item }.distinctBy { it.browseId }
            .map { ShelfItem(it.title, it.subtitle, it.thumbnailUrl, null, it.browseId) }
        val label = if (Locale.getDefault().language == "ko") "재생목록 검색 결과" else "Playlist search results"
        return listOf(HomeShelf(label, rows, region))
    }

    private suspend fun mix(category: MoodGenre, key: String): List<HomeShelf> = coroutineScope {
        val recent = async { Music.recentHistory().getOrNull().orEmpty() }
        val local = ListeningStats.summary(ReplayPeriod.ALL_TIME).songs.map { it.song }
        val history = (recent.await() + local).distinctBy { it.videoId }
        val day = LocalDate.now().toEpochDay()
        val rng = Random(if (key == "weekly") (day + 3) / 7 else day)
        val youtubeId = Regex("[a-zA-Z0-9_-]{11}")
        val seeds = history.filter { it.artist.isNotBlank() && !it.isPodcast && youtubeId.matches(it.videoId) }.distinctBy { artist(it) }.take(40).shuffled(rng)
        val genres = listOf("jazz fusion", "funk", "progressive rock", "metal", "soul")
        val requests = when {
            key == "similar" -> seeds.take(1).map { seed -> async {
                val name = ListeningStats.primaryArtist(seed.artist) ?: seed.artist
                LastFM.similarArtists(name).shuffled(rng).take(3).map { related -> async {
                    tracks(related).filter { it.artist.contains(related, ignoreCase = true) }
                } }.awaitAll().flatten()
            } }
            seeds.isEmpty() -> genres
                .shuffled(rng).take(3).map { genre -> async { tracks(genre) } }
            else -> seeds.take(4).map { seed -> async { Music.radio(seed.videoId).getOrNull().orEmpty() } }
        }
        val primary = requests.awaitAll().flatten().shuffled(rng)
        val first = select(primary, history)
        val songs = if (key != "similar" && seeds.isNotEmpty() && first.size < 10) {
            val extra = genres.shuffled(rng).take(2).map { genre -> async { tracks(genre) } }
            select(first + extra.awaitAll().flatten().shuffled(rng), history)
        } else first
        val items = songs.map { ShelfItem(it.title, it.artist, it.thumbnailUrl, it.videoId, null, it.isVideo) }
        listOf(HomeShelf(category.title, items, layout = ShelfLayout.LIST))
    }

    private suspend fun tracks(query: String) = Music.search(query, SearchFilter.SONGS)
        .getOrNull().orEmpty().filterIsInstance<SearchResult.Track>().map { it.song }

    private fun artist(song: Song) = (ListeningStats.primaryArtist(song.artist) ?: song.artist).trim().lowercase()

    internal fun select(candidates: List<Song>, history: List<Song>): List<Song> {
        val ids = history.mapTo(hashSetOf()) { it.videoId }
        val titles = history.mapTo(hashSetOf()) { artist(it) to it.title.trim().lowercase() }
        val counts = mutableMapOf<String, Int>()
        return candidates.filter { song ->
            val name = artist(song)
            val count = counts[name] ?: 0
            if (song.isPodcast || name.isBlank() || song.title.isBlank() || song.videoId.isBlank() || count >= 2 ||
                !ids.add(song.videoId) || !titles.add(name to song.title.trim().lowercase())) false
            else { counts[name] = count + 1; true }
        }.take(30)
    }
}
