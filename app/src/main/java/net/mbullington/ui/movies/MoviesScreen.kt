package net.mbullington.ui.movies

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.flow.Flow
import net.mbullington.data.db.entity.MovieEntity
import net.mbullington.ui.components.MediaCard

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun MoviesScreen(
    moviesFlow: Flow<List<MovieEntity>>,
    onMovieClick: (MovieEntity) -> Unit
) {
    val movies by moviesFlow.collectAsState(initial = emptyList())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 24.dp)
    ) {
        Text(
            text = "Movies",
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.padding(horizontal = 48.dp, vertical = 16.dp)
        )

        LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp),
            contentPadding = PaddingValues(horizontal = 48.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(movies, key = { it.uri }) { movie ->
                MediaCard(
                    title = movie.title,
                    posterUri = movie.posterUri,
                    onClick = { onMovieClick(movie) },
                    subtitle = movie.year?.toString(),
                    watched = movie.watched
                )
            }
        }
    }
}
