package net.mbullington.ui.shows

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.tv.material3.Card
import androidx.tv.material3.FilterChip
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.flow.Flow
import net.mbullington.data.db.entity.EpisodeEntity
import net.mbullington.data.db.entity.SeasonEntity
import net.mbullington.data.db.entity.ShowEntity

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun ShowDetailScreen(
    showFlow: Flow<ShowEntity?>,
    seasonsFlow: Flow<List<SeasonEntity>>,
    episodesFlow: Flow<List<EpisodeEntity>>,
    onEpisodeClick: (EpisodeEntity, ShowEntity) -> Unit
) {
    val show by showFlow.collectAsState(initial = null)
    val seasons by seasonsFlow.collectAsState(initial = emptyList())
    val allEpisodes by episodesFlow.collectAsState(initial = emptyList())

    var selectedSeasonIndex by remember { mutableIntStateOf(0) }

    val currentSeason = seasons.getOrNull(selectedSeasonIndex)
    val currentEpisodes = currentSeason?.let { season ->
        allEpisodes.filter { it.seasonUri == season.uri }
    } ?: emptyList()

    val showData = show ?: return

    Row(
        modifier = Modifier.fillMaxSize()
    ) {
        // Left side: Show info and poster
        Box(
            modifier = Modifier
                .weight(0.4f)
                .fillMaxHeight()
        ) {
            // Background fanart
            if (showData.fanartUri != null) {
                AsyncImage(
                    model = showData.fanartUri?.toUri(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Gradient overlay
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.9f),
                                Color.Black.copy(alpha = 0.7f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp)
            ) {
                // Poster
                if (showData.posterUri != null) {
                    Card(
                        onClick = {},
                        modifier = Modifier
                            .width(180.dp)
                            .height(270.dp)
                    ) {
                        AsyncImage(
                            model = showData.posterUri?.toUri(),
                            contentDescription = showData.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }

                Text(
                    text = showData.title,
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White
                )

                showData.year?.let { year ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = year.toString(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }

                showData.genre?.let { genre ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = genre,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.5f)
                    )
                }

                showData.plot?.let { plot ->
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = plot,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.8f),
                        maxLines = 6
                    )
                }
            }
        }

        // Right side: Seasons and episodes
        Column(
            modifier = Modifier
                .weight(0.6f)
                .fillMaxHeight()
                .padding(24.dp)
        ) {
            // Season selector
            if (seasons.size > 1) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    itemsIndexed(seasons) { index, season ->
                        FilterChip(
                            selected = index == selectedSeasonIndex,
                            onClick = { selectedSeasonIndex = index }
                        ) {
                            Text("Season ${season.seasonNumber}")
                        }
                    }
                }
            } else if (seasons.isNotEmpty()) {
                Text(
                    text = "Season ${seasons.first().seasonNumber}",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }

            // Episodes list
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(currentEpisodes, key = { it.uri }) { episode ->
                    EpisodeCard(
                        episode = episode,
                        onClick = { onEpisodeClick(episode, showData) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun EpisodeCard(
    episode: EpisodeEntity,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Episode number
            Text(
                text = "%02d".format(episode.episodeNumber),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(48.dp)
            )

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = episode.title,
                    style = MaterialTheme.typography.titleMedium
                )

                episode.plot?.let { plot ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = plot,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        maxLines = 2
                    )
                }

                episode.runtime?.let { runtime ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${runtime}min",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
            }

            // Watched indicator
            if (episode.watched) {
                Box(
                    modifier = Modifier
                        .background(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.shapes.small
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Complete",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            } else if (episode.resumePositionMs > 0) {
                Text(
                    text = "Resume",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
