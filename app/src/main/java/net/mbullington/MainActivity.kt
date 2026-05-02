package net.mbullington

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import kotlinx.coroutines.launch
import net.mbullington.data.StoragePreferences
import net.mbullington.data.scanner.MediaScanner
import net.mbullington.player.PlayerManager
import net.mbullington.ui.home.HomeScreen
import net.mbullington.ui.home.HomeViewModel
import net.mbullington.ui.movies.MoviesScreen
import net.mbullington.ui.navigation.NavRoute
import net.mbullington.ui.player.PlayerScreen
import net.mbullington.ui.setup.SetupScreen
import net.mbullington.ui.shows.ShowDetailScreen
import net.mbullington.ui.shows.ShowsScreen
import net.mbullington.ui.theme.MplayerTheme

private const val COMPLETION_THRESHOLD_MS = 5 * 60 * 1000L

class MainActivity : ComponentActivity() {
    private lateinit var playerManager: PlayerManager

    @OptIn(ExperimentalTvMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        playerManager = PlayerManager(this)

        setContent {
            MplayerTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = RectangleShape
                ) {
                    MplayerRoot(playerManager)
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        playerManager.release()
    }
}

@Composable
fun MplayerRoot(playerManager: PlayerManager) {
    val context = LocalContext.current
    val app = context.applicationContext as MplayerApplication
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()

    val storagePreferences = remember { StoragePreferences(context) }
    val libraryUri by storagePreferences.libraryUri.collectAsState(initial = null)

    val mediaScanner = remember {
        MediaScanner(
            context = context,
            movieDao = app.database.movieDao(),
            showDao = app.database.showDao(),
            seasonDao = app.database.seasonDao(),
            episodeDao = app.database.episodeDao()
        )
    }

    val homeViewModel = remember {
        HomeViewModel(
            movieDao = app.database.movieDao(),
            showDao = app.database.showDao(),
            seasonDao = app.database.seasonDao(),
            episodeDao = app.database.episodeDao(),
            storagePreferences = storagePreferences,
            mediaScanner = mediaScanner
        )
    }

    // Determine start destination based on whether library is configured
    val startDestination: NavRoute = if (libraryUri == null) NavRoute.Setup else NavRoute.Home

    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        composable<NavRoute.Setup> {
            SetupScreen(
                storagePreferences = storagePreferences,
                onSetupComplete = {
                    navController.navigate(NavRoute.Home) {
                        popUpTo(NavRoute.Setup) { inclusive = true }
                    }
                }
            )
        }

        composable<NavRoute.Home> {
            HomeScreen(
                viewModel = homeViewModel,
                onMovieClick = { movie ->
                    navController.navigate(
                        NavRoute.Player(
                            uri = movie.uri,
                            title = movie.title,
                            resumePositionMs = movie.resumePositionMs
                        )
                    )
                },
                onShowClick = { show ->
                    navController.navigate(NavRoute.ShowDetail(showUri = show.uri))
                },
                onContinueWatchingClick = { item ->
                    navController.navigate(
                        NavRoute.Player(
                            uri = item.uri,
                            title = item.title,
                            resumePositionMs = item.resumePositionMs
                        )
                    )
                },
                onViewAllMovies = {
                    navController.navigate(NavRoute.Movies)
                },
                onViewAllShows = {
                    navController.navigate(NavRoute.Shows)
                }
            )
        }

        composable<NavRoute.Movies> {
            MoviesScreen(
                moviesFlow = app.database.movieDao().getAllMovies(),
                onMovieClick = { movie ->
                    navController.navigate(
                        NavRoute.Player(
                            uri = movie.uri,
                            title = movie.title,
                            resumePositionMs = movie.resumePositionMs
                        )
                    )
                }
            )
        }

        composable<NavRoute.Shows> {
            ShowsScreen(
                showsFlow = app.database.showDao().getAllShows(),
                onShowClick = { show ->
                    navController.navigate(NavRoute.ShowDetail(showUri = show.uri))
                }
            )
        }

        composable<NavRoute.ShowDetail> { backStackEntry ->
            val route = backStackEntry.toRoute<NavRoute.ShowDetail>()

            ShowDetailScreen(
                showFlow = app.database.showDao().getByUriFlow(route.showUri),
                seasonsFlow = app.database.seasonDao().getSeasonsForShow(route.showUri),
                episodesFlow = app.database.episodeDao().getEpisodesForShow(route.showUri),
                onEpisodeClick = { episode, show ->
                    navController.navigate(
                        NavRoute.Player(
                            uri = episode.uri,
                            title = episode.title,
                            resumePositionMs = episode.resumePositionMs,
                            subtitleSearchQuery = "${show.title} ${episode.title}"
                        )
                    )
                }
            )
        }

        composable<NavRoute.Player> { backStackEntry ->
            val route = backStackEntry.toRoute<NavRoute.Player>()

            PlayerScreen(
                playerManager = playerManager,
                uri = route.uri,
                title = route.title,
                subtitleSearchQuery = route.subtitleSearchQuery,
                startPositionMs = route.resumePositionMs,
                onBack = { navController.popBackStack() },
                onPositionUpdate = { positionMs, durationMs ->
                    scope.launch {
                        val isComplete = durationMs > 0 &&
                            positionMs > 0 &&
                            durationMs - positionMs <= COMPLETION_THRESHOLD_MS

                        if (isComplete) {
                            app.database.movieDao().setWatched(route.uri, true)
                            app.database.episodeDao().setWatched(route.uri, true)
                        } else {
                            // Update movie or episode position. Only one table has this URI.
                            app.database.movieDao().updatePlaybackPosition(route.uri, positionMs)
                            app.database.episodeDao().updatePlaybackPosition(route.uri, positionMs)
                        }
                    }
                }
            )
        }
    }
}
