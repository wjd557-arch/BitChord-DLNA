package com.music.bitchord.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.*
import kotlinx.coroutines.*

private data class ArtistTile(val pick: TopPick, val songs: List<Song>? = null)
private data class DiscoverySeed(val id: String, val name: String, val photo: String?, val page: ArtistPage)

@Composable
internal fun ArtistDiscovery(picks: List<TopPick>, play: (TopPick, String, List<Song>?) -> Unit) {
    val seeds = remember(picks) {
        picks.filter { !it.artistBrowseId.isNullOrBlank() && !it.artistName.isNullOrBlank() }
            .distinctBy { it.artistBrowseId }.take(4)
    }
    if (seeds.isEmpty()) return
    key(seeds) {
        var artists by remember { mutableStateOf(emptyList<DiscoverySeed>()) }
        var records by remember { mutableStateOf(emptyList<ArtistTile>()) }
        LaunchedEffect(Unit) {
            artists = seeds.map { pick ->
                async(Dispatchers.IO) {
                    val id = pick.artistBrowseId ?: return@async null
                    val page = YtMusicRepository.artistLanding(id).getOrNull() ?: return@async null
                    DiscoverySeed(id, pick.artistName.orEmpty(), page.thumbnailUrl ?: pick.images.firstOrNull(), page)
                }
            }.awaitAll().filterNotNull()
            val source = artists.firstOrNull { it.page.radio != null } ?: return@LaunchedEffect
            val related = source.page.sections.flatMap { it.items }
                .filter { it.browseId?.startsWith("UC") == true && it.browseId != source.id }
                .distinctBy { it.browseId }.take(4)
            records = related.map { ref ->
                async(Dispatchers.IO) {
                    val other = YtMusicRepository.artistLanding(ref.browseId!!).getOrNull() ?: return@async null
                    val record = other.sections.asSequence().flatMap { it.items.asSequence() }
                        .firstOrNull { it.browseId?.startsWith("MPRE") == true } ?: return@async null
                    ArtistTile(TopPick(kind = TopPickKind.LATEST_RELEASE, title = record.title,
                        subtitle = ref.title, artistName = ref.title, browseId = record.browseId,
                        images = listOfNotNull(record.thumbnailUrl)))
                }
            }.awaitAll().filterNotNull().distinctBy { it.pick.browseId }
        }
        val essentials = artists.filter { it.page.songs.isNotEmpty() }.map { artist ->
            ArtistTile(TopPick(kind = TopPickKind.FEATURED_ARTIST, title = artist.name,
                artistBrowseId = artist.id, artistName = artist.name, images = listOfNotNull(artist.photo),
                subtitle = stringResource(R.string.discovery_essentials)), artist.page.songs.distinctBy { it.videoId })
        }
        DiscoveryRow(stringResource(R.string.discovery_artists), essentials, play)
        val seed = artists.firstOrNull { it.page.radio != null }
        if (seed != null) {
            val station = ArtistTile(TopPick(kind = TopPickKind.ARTIST_AND_SIMILAR,
                title = seed.name, subtitle = stringResource(R.string.discovery_station),
                artistName = seed.name, artistBrowseId = seed.id, images = listOfNotNull(seed.photo),
                watch = seed.page.radio))
            DiscoveryRow(stringResource(R.string.discovery_related, seed.name), listOf(station) + records, play)
        }
    }
}

@Composable
private fun DiscoveryRow(label: String, tiles: List<ArtistTile>, play: (TopPick, String, List<Song>?) -> Unit) {
    if (tiles.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(label, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(12.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(tiles) { tile ->
                val pick = tile.pick
                Column(Modifier.width(154.dp).clip(RoundedCornerShape(12.dp)).clickable {
                    play(pick, pick.title + " · " + pick.subtitle, tile.songs)
                }) {
                    AsyncImage(model = pick.images.firstOrNull(), contentDescription = null,
                        modifier = Modifier.size(154.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                    Text(pick.title, Modifier.padding(top = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall)
                    Text(pick.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
