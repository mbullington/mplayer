package net.mbullington.ui.home

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import net.mbullington.data.StoragePreferences
import net.mbullington.data.db.dao.EpisodeDao
import net.mbullington.data.db.dao.MovieDao
import net.mbullington.data.db.dao.SeasonDao
import net.mbullington.data.db.dao.ShowDao
import net.mbullington.data.db.dao.EpisodeWithShowPoster
import net.mbullington.data.db.entity.MovieEntity
import net.mbullington.data.db.entity.ShowEntity
import net.mbullington.data.scanner.MediaScanner

class HomeViewModel(
    private val movieDao: MovieDao,
    private val showDao: ShowDao,
    private val seasonDao: SeasonDao,
    private val episodeDao: EpisodeDao,
    private val storagePreferences: StoragePreferences,
    private val mediaScanner: MediaScanner
) : ViewModel() {

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning

    val recentMovies: Flow<List<MovieEntity>> = movieDao.getAllMovies()
    val recentShows: Flow<List<ShowEntity>> = showDao.getAllShowsWithContent()
    val continueWatchingMovies: Flow<List<MovieEntity>> = movieDao.getContinueWatching()
    val continueWatchingEpisodes: Flow<List<EpisodeWithShowPoster>> = episodeDao.getContinueWatchingWithShowPoster()
    val upNextEpisodes: Flow<List<EpisodeWithShowPoster>> = episodeDao.getUpNextWithShowPoster()

    init {
        // Only scan if database is empty
        viewModelScope.launch {
            val hasMovies = movieDao.getCount() > 0
            val hasShows = showDao.getCount() > 0
            if (!hasMovies && !hasShows) {
                rescan()
            }
        }
    }

    fun rescan() {
        viewModelScope.launch {
            val uri = storagePreferences.libraryUri.first() ?: return@launch

            _isScanning.value = true
            try {
                mediaScanner.scan(uri)
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun refreshLibrary() {
        viewModelScope.launch {
            _isScanning.value = true
            try {
                // Delete all existing data
                movieDao.deleteAll()
                showDao.deleteAll()
                seasonDao.deleteAll()
                episodeDao.deleteAll()

                // Rescan from scratch
                val uri = storagePreferences.libraryUri.first() ?: return@launch
                mediaScanner.scan(uri)
            } finally {
                _isScanning.value = false
            }
        }
    }
}
