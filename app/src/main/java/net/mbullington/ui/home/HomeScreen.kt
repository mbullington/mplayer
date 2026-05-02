package net.mbullington.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import net.mbullington.data.db.dao.EpisodeWithShowPoster
import net.mbullington.data.db.entity.MovieEntity
import net.mbullington.data.db.entity.ShowEntity
import net.mbullington.ui.components.MediaCard

data class ContinueWatchingItem(
    val uri: String,
    val title: String,
    val posterUri: String?,
    val resumePositionMs: Long,
    val lastPlayedAt: Long?,
    val isEpisode: Boolean
)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onMovieClick: (MovieEntity) -> Unit,
    onShowClick: (ShowEntity) -> Unit,
    onContinueWatchingClick: (ContinueWatchingItem) -> Unit,
    onViewAllMovies: () -> Unit,
    onViewAllShows: () -> Unit
) {
    val movies by viewModel.recentMovies.collectAsState(initial = emptyList())
    val shows by viewModel.recentShows.collectAsState(initial = emptyList())
    val continueWatchingMovies by viewModel.continueWatchingMovies.collectAsState(initial = emptyList())
    val continueWatchingEpisodes by viewModel.continueWatchingEpisodes.collectAsState(initial = emptyList())
    val upNextEpisodes by viewModel.upNextEpisodes.collectAsState(initial = emptyList())
    val isScanning by viewModel.isScanning.collectAsState()

    val continueWatching = buildContinueWatchingList(continueWatchingMovies, continueWatchingEpisodes)
    val upNext = buildUpNextList(upNextEpisodes)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Recently Watched
        if (continueWatching.isNotEmpty()) {
            item {
                MediaRow(
                    title = "Recently Watched",
                    items = continueWatching,
                    onItemClick = onContinueWatchingClick,
                    itemContent = { item ->
                        MediaCard(
                            title = item.title,
                            posterUri = item.posterUri,
                            onClick = { onContinueWatchingClick(item) },
                            subtitle = formatResumePosition(item.resumePositionMs)
                        )
                    }
                )
            }
        }

        // Up Next
        if (upNext.isNotEmpty()) {
            item {
                MediaRow(
                    title = "Up Next",
                    items = upNext,
                    onItemClick = onContinueWatchingClick,
                    itemContent = { item ->
                        MediaCard(
                            title = item.title,
                            posterUri = item.posterUri,
                            onClick = { onContinueWatchingClick(item) },
                            subtitle = if (item.resumePositionMs > 0) {
                                formatResumePosition(item.resumePositionMs)
                            } else {
                                "Next episode"
                            }
                        )
                    }
                )
            }
        }

        // Recently Added Movies
        if (movies.isNotEmpty()) {
            item {
                MediaRow(
                    title = "Movies",
                    items = movies,
                    onItemClick = onMovieClick,
                    onViewAll = onViewAllMovies,
                    itemContent = { movie ->
                        MediaCard(
                            title = movie.title,
                            posterUri = movie.posterUri,
                            onClick = { onMovieClick(movie) },
                            subtitle = movie.year?.toString(),
                            watched = movie.watched
                        )
                    }
                )
            }
        }

        // TV Shows
        if (shows.isNotEmpty()) {
            item {
                MediaRow(
                    title = "TV Shows",
                    items = shows,
                    onItemClick = onShowClick,
                    onViewAll = onViewAllShows,
                    itemContent = { show ->
                        MediaCard(
                            title = show.title,
                            posterUri = show.posterUri,
                            onClick = { onShowClick(show) },
                            subtitle = show.year?.toString()
                        )
                    }
                )
            }
        }

        // Empty state
        if (movies.isEmpty() && shows.isEmpty() && !isScanning) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(48.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "No media found",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Add movies and TV shows to your library folder",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
            }
        }

        // Refresh Library button
        item {
            Column(
                modifier = Modifier.padding(horizontal = 48.dp, vertical = 24.dp)
            ) {
                Button(
                    onClick = { viewModel.refreshLibrary() },
                    enabled = !isScanning
                ) {
                    Text(if (isScanning) "Scanning..." else "Refresh Library")
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun <T> MediaRow(
    title: String,
    items: List<T>,
    onItemClick: (T) -> Unit,
    onViewAll: (() -> Unit)? = null,
    itemContent: @Composable (T) -> Unit
) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 48.dp, bottom = 12.dp)
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(items) { item ->
                itemContent(item)
            }
        }
    }
}

private fun buildContinueWatchingList(
    movies: List<MovieEntity>,
    episodes: List<EpisodeWithShowPoster>
): List<ContinueWatchingItem> {
    val movieItems = movies.map { movie ->
        ContinueWatchingItem(
            uri = movie.uri,
            title = movie.title,
            posterUri = movie.posterUri,
            resumePositionMs = movie.resumePositionMs,
            lastPlayedAt = movie.lastPlayedAt,
            isEpisode = false
        )
    }
    val episodeItems = episodes.map { episode ->
        ContinueWatchingItem(
            uri = episode.uri,
            title = "${episode.showTitle ?: ""} - ${episode.title}",
            posterUri = episode.showPosterUri,
            resumePositionMs = episode.resumePositionMs,
            lastPlayedAt = episode.lastPlayedAt,
            isEpisode = true
        )
    }

    return (movieItems + episodeItems)
        .sortedWith(
            compareByDescending<ContinueWatchingItem> { it.lastPlayedAt ?: 0L }
                .thenBy { it.title }
        )
        .take(10)
}

private fun buildUpNextList(
    episodes: List<EpisodeWithShowPoster>
): List<ContinueWatchingItem> {
    return episodes.map { episode ->
        ContinueWatchingItem(
            uri = episode.uri,
            title = "${episode.showTitle ?: ""} - ${episode.title}",
            posterUri = episode.showPosterUri,
            resumePositionMs = episode.resumePositionMs,
            lastPlayedAt = episode.lastPlayedAt,
            isEpisode = true
        )
    }
}

private fun formatResumePosition(positionMs: Long): String {
    val totalSeconds = positionMs / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60

    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}
