package net.mbullington.data.scanner

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.mbullington.data.db.dao.EpisodeDao
import net.mbullington.data.db.dao.MovieDao
import net.mbullington.data.db.dao.SeasonDao
import net.mbullington.data.db.dao.ShowDao
import net.mbullington.data.db.entity.EpisodeEntity
import net.mbullington.data.db.entity.MovieEntity
import net.mbullington.data.db.entity.SeasonEntity
import net.mbullington.data.db.entity.ShowEntity
import net.mbullington.data.nfo.NfoParser

private const val TAG = "MediaScanner"

class MediaScanner(
    private val context: Context,
    private val movieDao: MovieDao,
    private val showDao: ShowDao,
    private val seasonDao: SeasonDao,
    private val episodeDao: EpisodeDao
) {
    private val contentResolver = context.contentResolver
    companion object {
        private val VIDEO_EXTENSIONS = setOf("mkv", "mp4", "m2ts", "ts", "avi", "mov")

        // Regex for detecting TV episode patterns like S01E01, 1x01, etc.
        private val EPISODE_PATTERN = Regex(
            """[Ss](\d{1,2})[Ee](\d{1,2})|(\d{1,2})x(\d{1,2})""",
            RegexOption.IGNORE_CASE
        )

        // Regex for detecting season folder patterns
        private val SEASON_FOLDER_PATTERN = Regex(
            """[Ss]eason\s*(\d{1,2})|[Ss](\d{1,2})""",
            RegexOption.IGNORE_CASE
        )
    }

    suspend fun scan(rootUri: Uri) = withContext(Dispatchers.IO) {
        Log.d(TAG, "Starting scan of: $rootUri")

        val rootDoc = if (rootUri.scheme == "file") {
            val file = java.io.File(rootUri.path ?: return@withContext)
            DocumentFile.fromFile(file)
        } else {
            DocumentFile.fromTreeUri(context, rootUri)
        } ?: run {
            Log.e(TAG, "Failed to open root document: $rootUri")
            return@withContext
        }

        val scannedMovieUris = mutableListOf<String>()
        val scannedShowUris = mutableListOf<String>()
        val scannedSeasonUris = mutableListOf<String>()
        val scannedEpisodeUris = mutableListOf<String>()

        try {
            scanDirectory(
                rootDoc,
                scannedMovieUris,
                scannedShowUris,
                scannedSeasonUris,
                scannedEpisodeUris
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error during scan", e)
        }

        Log.d(TAG, "Scan complete. Found ${scannedMovieUris.size} movies, ${scannedShowUris.size} shows")

        // Clean up stale entries
        try {
            movieDao.deleteStale(scannedMovieUris)
            showDao.deleteStale(scannedShowUris)
            seasonDao.deleteStale(scannedSeasonUris)
            episodeDao.deleteStale(scannedEpisodeUris)
        } catch (e: Exception) {
            Log.e(TAG, "Error cleaning up stale entries", e)
        }
    }

    private suspend fun scanDirectory(
        dir: DocumentFile,
        scannedMovieUris: MutableList<String>,
        scannedShowUris: MutableList<String>,
        scannedSeasonUris: MutableList<String>,
        scannedEpisodeUris: MutableList<String>
    ) {
        val dirName = dir.name ?: "unknown"
        Log.v(TAG, "Scanning directory: $dirName")

        val files = try {
            dir.listFiles()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to list files in $dirName", e)
            return
        }

        val videoFiles = files.filter { it.isFile && isVideoFile(it.name) }
        val subdirs = files.filter { it.isDirectory }

        // Determine if this is a TV show, movie folder, or mixed content
        val hasTvShowNfo = files.any { it.name == "tvshow.nfo" }
        val hasSeasonFolders = subdirs.any { isSeasonFolder(it.name) }

        when {
            hasTvShowNfo || hasSeasonFolders -> {
                // This is a TV show root - don't recurse further
                try {
                    scanTvShow(dir, files, subdirs, scannedShowUris, scannedSeasonUris, scannedEpisodeUris)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to scan TV show: $dirName", e)
                }
            }
            else -> {
                // Check for videos that look like TV episodes
                val looksLikeTv = videoFiles.any { EPISODE_PATTERN.containsMatchIn(it.name ?: "") }
                if (looksLikeTv) {
                    // Treat as a TV show without proper folder structure
                    try {
                        scanTvShow(dir, files, subdirs, scannedShowUris, scannedSeasonUris, scannedEpisodeUris)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to scan TV show: $dirName", e)
                    }
                } else {
                    // Scan any video files that have matching .nfo files as movies
                    for (video in videoFiles) {
                        val baseName = video.name?.substringBeforeLast('.') ?: ""
                        val hasNfo = files.any { it.name == "$baseName.nfo" }
                        if (hasNfo) {
                            try {
                                scanMovie(video, files, scannedMovieUris)
                            } catch (e: Exception) {
                                Log.e(TAG, "Failed to scan movie: ${video.name}", e)
                            }
                        } else {
                            Log.v(TAG, "Skipping video without NFO: ${video.name}")
                        }
                    }

                    // Always recurse into subdirectories
                    for (subdir in subdirs) {
                        try {
                            scanDirectory(subdir, scannedMovieUris, scannedShowUris, scannedSeasonUris, scannedEpisodeUris)
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to scan subdirectory: ${subdir.name}", e)
                        }
                    }
                }
            }
        }
    }

    private suspend fun scanMovie(
        videoFile: DocumentFile,
        siblingFiles: Array<DocumentFile>,
        scannedMovieUris: MutableList<String>
    ) {
        val videoUri = videoFile.uri.toString()
        scannedMovieUris.add(videoUri)

        // Check if already exists
        val existing = movieDao.getByUri(videoUri)
        if (existing != null) return

        // Look for NFO with same base name
        val baseName = videoFile.name?.substringBeforeLast('.') ?: ""
        val nfoFile = siblingFiles.find { it.name == "$baseName.nfo" }
        val nfo = nfoFile?.let { parseMovieNfo(it) }

        // Look for artwork
        val posterUri = findArtwork(siblingFiles.toList(), listOf("poster.jpg", "poster.png", "$baseName-poster.jpg", "folder.jpg"))
        val fanartUri = findArtwork(siblingFiles.toList(), listOf("fanart.jpg", "fanart.png", "$baseName-fanart.jpg"))

        val movie = MovieEntity(
            uri = videoUri,
            title = nfo?.title ?: baseName.cleanTitle(),
            plot = nfo?.plot,
            year = nfo?.year ?: baseName.extractYear(),
            rating = nfo?.rating,
            runtime = nfo?.runtime,
            genre = nfo?.genre,
            tagline = nfo?.tagline,
            studio = nfo?.studio,
            posterUri = posterUri,
            fanartUri = fanartUri
        )
        movieDao.upsert(movie)
    }

    private suspend fun scanTvShow(
        showFolder: DocumentFile,
        files: Array<DocumentFile>,
        subdirs: List<DocumentFile>,
        scannedShowUris: MutableList<String>,
        scannedSeasonUris: MutableList<String>,
        scannedEpisodeUris: MutableList<String>
    ) {
        val showUri = showFolder.uri.toString()
        scannedShowUris.add(showUri)

        // Parse tvshow.nfo if present
        val tvShowNfoFile = files.find { it.name == "tvshow.nfo" }
        val tvShowNfo = tvShowNfoFile?.let { parseTvShowNfo(it) }

        // Look for artwork
        val posterUri = findArtwork(files.toList(), listOf("poster.jpg", "poster.png", "folder.jpg"))
        val fanartUri = findArtwork(files.toList(), listOf("fanart.jpg", "fanart.png"))

        val show = ShowEntity(
            uri = showUri,
            title = tvShowNfo?.title ?: showFolder.name?.cleanTitle() ?: "Unknown Show",
            plot = tvShowNfo?.plot,
            year = tvShowNfo?.year,
            rating = tvShowNfo?.rating,
            genre = tvShowNfo?.genre,
            studio = tvShowNfo?.studio,
            posterUri = posterUri,
            fanartUri = fanartUri
        )
        showDao.upsert(show)

        // Scan season folders
        val seasonFolders = subdirs.filter { isSeasonFolder(it.name) }
        if (seasonFolders.isNotEmpty()) {
            for (seasonFolder in seasonFolders) {
                try {
                    scanSeason(showUri, seasonFolder, scannedSeasonUris, scannedEpisodeUris)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to scan season: ${seasonFolder.name}", e)
                }
            }
        } else {
            // Episodes directly in show folder
            val videoFiles = files.filter { it.isFile && isVideoFile(it.name) }
            if (videoFiles.isNotEmpty()) {
                // Create a virtual "Season 1"
                val virtualSeasonUri = "$showUri/season1"
                scannedSeasonUris.add(virtualSeasonUri)

                val season = SeasonEntity(
                    uri = virtualSeasonUri,
                    showUri = showUri,
                    seasonNumber = 1,
                    posterUri = posterUri
                )
                seasonDao.upsert(season)

                for (video in videoFiles) {
                    try {
                        scanEpisode(virtualSeasonUri, video, files, scannedEpisodeUris)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to scan episode: ${video.name}", e)
                    }
                }
            }
        }
    }

    private suspend fun scanSeason(
        showUri: String,
        seasonFolder: DocumentFile,
        scannedSeasonUris: MutableList<String>,
        scannedEpisodeUris: MutableList<String>
    ) {
        val seasonUri = seasonFolder.uri.toString()
        scannedSeasonUris.add(seasonUri)

        val seasonNumber = extractSeasonNumber(seasonFolder.name ?: "") ?: 1
        val files = seasonFolder.listFiles()

        val posterUri = findArtwork(files.toList(), listOf("poster.jpg", "folder.jpg", "season${seasonNumber}.jpg"))

        val season = SeasonEntity(
            uri = seasonUri,
            showUri = showUri,
            seasonNumber = seasonNumber,
            posterUri = posterUri
        )
        seasonDao.upsert(season)

        // Scan episodes
        val videoFiles = files.filter { it.isFile && isVideoFile(it.name) }
        for (video in videoFiles) {
            try {
                scanEpisode(seasonUri, video, files, scannedEpisodeUris)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to scan episode: ${video.name}", e)
            }
        }
    }

    private suspend fun scanEpisode(
        seasonUri: String,
        videoFile: DocumentFile,
        siblingFiles: Array<DocumentFile>,
        scannedEpisodeUris: MutableList<String>
    ) {
        val episodeUri = videoFile.uri.toString()
        scannedEpisodeUris.add(episodeUri)

        // Check if already exists
        val existing = episodeDao.getByUri(episodeUri)
        if (existing != null) return

        val fileName = videoFile.name ?: ""
        val baseName = fileName.substringBeforeLast('.')

        // Extract episode number from filename
        val episodeNumber = extractEpisodeNumber(fileName) ?: 0

        // Look for NFO
        val nfoFile = siblingFiles.find { it.name == "$baseName.nfo" }
        val nfo = nfoFile?.let { parseEpisodeNfo(it) }

        val episode = EpisodeEntity(
            uri = episodeUri,
            seasonUri = seasonUri,
            episodeNumber = nfo?.episode ?: episodeNumber,
            title = nfo?.title ?: baseName.cleanTitle(),
            plot = nfo?.plot,
            runtime = nfo?.runtime
        )
        episodeDao.upsert(episode)
    }

    private fun openInputStream(file: DocumentFile): java.io.InputStream? {
        val uri = file.uri
        return if (uri.scheme == "file") {
            uri.path?.let { java.io.FileInputStream(it) }
        } else {
            contentResolver.openInputStream(uri)
        }
    }

    private fun parseMovieNfo(file: DocumentFile): net.mbullington.data.nfo.MovieNfo? {
        return try {
            openInputStream(file)?.use { stream ->
                NfoParser.parseMovie(stream)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse movie NFO: ${file.name}", e)
            null
        }
    }

    private fun parseTvShowNfo(file: DocumentFile): net.mbullington.data.nfo.TvShowNfo? {
        return try {
            openInputStream(file)?.use { stream ->
                NfoParser.parseTvShow(stream)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse TV show NFO: ${file.name}", e)
            null
        }
    }

    private fun parseEpisodeNfo(file: DocumentFile): net.mbullington.data.nfo.EpisodeNfo? {
        return try {
            openInputStream(file)?.use { stream ->
                NfoParser.parseEpisode(stream)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse episode NFO: ${file.name}", e)
            null
        }
    }

    private fun findArtwork(files: List<DocumentFile>, names: List<String>): String? {
        for (name in names) {
            val file = files.find { it.name?.equals(name, ignoreCase = true) == true }
            if (file != null) return file.uri.toString()
        }
        return null
    }

    private fun isVideoFile(name: String?): Boolean {
        val ext = name?.substringAfterLast('.')?.lowercase() ?: return false
        return ext in VIDEO_EXTENSIONS
    }

    private fun isSeasonFolder(name: String?): Boolean {
        return name != null && SEASON_FOLDER_PATTERN.containsMatchIn(name)
    }

    private fun extractSeasonNumber(folderName: String): Int? {
        val match = SEASON_FOLDER_PATTERN.find(folderName) ?: return null
        return match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.toIntOrNull()
    }

    private fun extractEpisodeNumber(fileName: String): Int? {
        val match = EPISODE_PATTERN.find(fileName) ?: return null
        // Groups 2 or 4 contain the episode number depending on pattern matched
        return match.groupValues.getOrNull(2)?.takeIf { it.isNotEmpty() }?.toIntOrNull()
            ?: match.groupValues.getOrNull(4)?.toIntOrNull()
    }

    private fun String.cleanTitle(): String {
        return this
            .replace(Regex("""\(\d{4}\)"""), "") // Remove (YYYY)
            .replace(Regex("""\[\d{4}\]"""), "") // Remove [YYYY]
            .replace(Regex("""[._-]"""), " ")    // Replace separators with spaces
            // Remove quality/resolution tags
            .replace(Regex("""\b(2160p|1440p|1080p|720p|480p|4K|UHD)\b""", RegexOption.IGNORE_CASE), "")
            // Remove HDR tags
            .replace(Regex("""\b(HDR10\+?|HDR|DV|Dolby Vision|HLG|SDR)\b""", RegexOption.IGNORE_CASE), "")
            // Remove audio codec tags
            .replace(Regex("""\b(TrueHD|Atmos|DTS[ -]?(HD|MA|X)?|DD\+?|EAC3|AC3|AAC|FLAC|LPCM|Opus|MA|7\.1|5\.1|2\.0)\b""", RegexOption.IGNORE_CASE), "")
            // Remove video codec tags
            .replace(Regex("""\b(HEVC|H\.?265|H\.?264|x265|x264|AVC|VP9|AV1|MPEG[24]?|VC-1|10bit|10 bit)\b""", RegexOption.IGNORE_CASE), "")
            // Remove source tags
            .replace(Regex("""\b(BluRay|Blu-Ray|BDRip|BRRip|WEB-DL|WEB|WEBRip|HDTV|DVDRip|REMUX|Hybrid|PROPER|REPACK)\b""", RegexOption.IGNORE_CASE), "")
            // Remove release group tags (typically at end in brackets or after dash)
            .replace(Regex("""\[.*?\]"""), "")
            .replace(Regex("""\s+"""), " ")      // Collapse multiple spaces
            .trim()
    }

    private fun String.extractYear(): Int? {
        val match = Regex("""\((\d{4})\)""").find(this)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()
    }
}
