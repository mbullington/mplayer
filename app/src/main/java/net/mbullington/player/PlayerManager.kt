package net.mbullington.player

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.documentfile.provider.DocumentFile
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val TAG = "PlayerManager"

@OptIn(UnstableApi::class)
class PlayerManager(private val context: Context) {

    private var _player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private var selectLastSubtitleOnNextTracksChange = false

    val player: ExoPlayer?
        get() = _player

    private val _videoInfo = MutableStateFlow<VideoInfo?>(null)
    val videoInfo: StateFlow<VideoInfo?> = _videoInfo

    private val _subtitleTracks = MutableStateFlow<List<SubtitleTrack>>(emptyList())
    val subtitleTracks: StateFlow<List<SubtitleTrack>> = _subtitleTracks

    private val _subtitlesEnabled = MutableStateFlow(false)
    val subtitlesEnabled: StateFlow<Boolean> = _subtitlesEnabled

    private val _audioTracks = MutableStateFlow<List<AudioTrack>>(emptyList())
    val audioTracks: StateFlow<List<AudioTrack>> = _audioTracks

    fun initialize() {
        if (_player != null) return

        // Configure load control for high bitrate local files
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 5000,
                /* maxBufferMs = */ 30000,
                /* bufferForPlaybackMs = */ 1000,
                /* bufferForPlaybackAfterRebufferMs = */ 2000
            )
            .build()

        val player = ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .build()
            .apply {
                addListener(object : Player.Listener {
                    override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                        updateTrackInfo(tracks)
                    }
                })
            }

        _player = player
        mediaSession = MediaSession.Builder(context, player).build()
    }

    fun playMedia(
        uri: Uri,
        title: String,
        startPositionMs: Long = 0,
        externalSubtitles: List<Uri> = emptyList()
    ) {
        val player = _player ?: return

        val mediaItemBuilder = MediaItem.Builder()
            .setUri(uri)
            .setMediaMetadata(
                androidx.media3.common.MediaMetadata.Builder()
                    .setTitle(title)
                    .build()
            )

        // Add external subtitles
        if (externalSubtitles.isNotEmpty()) {
            Log.d(TAG, "Found ${externalSubtitles.size} external subtitle files")
            val subtitleConfigs = externalSubtitles.map { subUri ->
                val fileName = subUri.lastPathSegment ?: ""
                val language = extractLanguageFromFilename(fileName)
                val mimeType = getMimeTypeForSubtitle(fileName)
                Log.d(TAG, "Adding subtitle: $subUri (lang=$language, mime=$mimeType)")

                MediaItem.SubtitleConfiguration.Builder(subUri)
                    .setMimeType(mimeType)
                    .setLanguage(language)
                    .setLabel(language.uppercase())
                    .build()
            }
            mediaItemBuilder.setSubtitleConfigurations(subtitleConfigs)
        } else {
            Log.d(TAG, "No external subtitle files found for $uri")
        }

        player.setMediaItem(mediaItemBuilder.build())
        player.seekTo(startPositionMs)
        player.prepare()
        player.play()

        // Disable subtitles by default
        disableSubtitles()
    }

    fun findExternalSubtitles(videoUri: Uri): List<Uri> {
        val subtitleExtensions = setOf("srt", "ass", "ssa", "vtt", "sub")

        return if (videoUri.scheme == "file") {
            // Handle file:// URIs directly
            val videoFile = java.io.File(videoUri.path ?: return emptyList())
            val parent = videoFile.parentFile ?: return emptyList()
            val videoBaseName = videoFile.nameWithoutExtension

            parent.listFiles()
                ?.filter { file ->
                    val ext = file.extension.lowercase()
                    val baseName = file.nameWithoutExtension

                    ext in subtitleExtensions &&
                            (baseName == videoBaseName || baseName.startsWith("$videoBaseName."))
                }
                ?.map { Uri.fromFile(it) }
                ?: emptyList()
        } else {
            // Handle content:// URIs via DocumentFile
            val documentFile = DocumentFile.fromSingleUri(context, videoUri) ?: return emptyList()
            val parent = documentFile.parentFile ?: return emptyList()
            val videoBaseName = documentFile.name?.substringBeforeLast('.') ?: return emptyList()

            parent.listFiles()
                .filter { file ->
                    val name = file.name ?: return@filter false
                    val ext = name.substringAfterLast('.').lowercase()
                    val baseName = name.substringBeforeLast('.')

                    ext in subtitleExtensions &&
                            (baseName == videoBaseName || baseName.startsWith("$videoBaseName."))
                }
                .map { it.uri }
        }
    }

    fun addExternalSubtitle(uri: Uri, label: String, language: String = "en") {
        val player = _player ?: return
        val currentMediaItem = player.currentMediaItem ?: return
        val currentSubtitles = currentMediaItem.localConfiguration?.subtitleConfigurations.orEmpty()

        if (currentSubtitles.any { it.uri == uri }) {
            if (!selectSubtitleTrackByLabel(label)) {
                enableSubtitles()
            }
            return
        }

        val subtitleConfiguration = MediaItem.SubtitleConfiguration.Builder(uri)
            .setMimeType(getMimeTypeForSubtitle(uri.lastPathSegment ?: label))
            .setLanguage(language)
            .setLabel(label)
            .build()
        val currentPosition = player.currentPosition
        val playWhenReady = player.playWhenReady

        selectLastSubtitleOnNextTracksChange = true
        player.setMediaItem(
            currentMediaItem.buildUpon()
                .setSubtitleConfigurations(currentSubtitles + subtitleConfiguration)
                .build(),
            currentPosition
        )
        player.prepare()
        player.playWhenReady = playWhenReady
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .build()
        _subtitlesEnabled.value = true
    }

    fun selectSubtitleTrackByLabel(label: String): Boolean {
        val track = _subtitleTracks.value.firstOrNull { it.label == label } ?: return false
        selectSubtitleTrack(track.index)
        return true
    }

    fun selectSubtitleTrack(trackIndex: Int) {
        val player = _player ?: return
        val trackGroups = player.currentTracks.groups

        // Find text track groups
        var textGroupIndex = 0
        for (group in trackGroups) {
            if (group.type == C.TRACK_TYPE_TEXT) {
                if (textGroupIndex == trackIndex) {
                    player.trackSelectionParameters = player.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setOverrideForType(
                            androidx.media3.common.TrackSelectionOverride(
                                group.mediaTrackGroup,
                                0
                            )
                        )
                        .build()
                    _subtitlesEnabled.value = true
                    return
                }
                textGroupIndex++
            }
        }
    }

    fun disableSubtitles() {
        val player = _player ?: return
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
        _subtitlesEnabled.value = false
    }

    fun enableSubtitles() {
        val player = _player ?: return

        // First, enable text tracks
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .build()

        // Then select the first available text track
        val trackGroups = player.currentTracks.groups
        var foundTextTrack = false
        for (group in trackGroups) {
            if (group.type == C.TRACK_TYPE_TEXT && group.length > 0) {
                Log.d(TAG, "Enabling subtitle track: ${group.mediaTrackGroup.id}, tracks=${group.length}")
                player.trackSelectionParameters = player.trackSelectionParameters
                    .buildUpon()
                    .setOverrideForType(
                        androidx.media3.common.TrackSelectionOverride(
                            group.mediaTrackGroup,
                            listOf(0)
                        )
                    )
                    .build()
                foundTextTrack = true
                break
            }
        }

        if (!foundTextTrack) {
            Log.w(TAG, "No text tracks available to enable")
        }

        _subtitlesEnabled.value = true
    }

    fun toggleSubtitles() {
        if (_subtitlesEnabled.value) {
            disableSubtitles()
        } else {
            enableSubtitles()
        }
    }

    private fun updateTrackInfo(tracks: androidx.media3.common.Tracks) {
        val subtitles = mutableListOf<SubtitleTrack>()
        val audioList = mutableListOf<AudioTrack>()
        var videoInfo: VideoInfo? = null

        Log.d(TAG, "Updating track info, ${tracks.groups.size} track groups")

        for (group in tracks.groups) {
            when (group.type) {
                C.TRACK_TYPE_VIDEO -> {
                    if (group.length > 0) {
                        val format = group.getTrackFormat(0)
                        videoInfo = VideoInfo(
                            width = format.width,
                            height = format.height,
                            frameRate = format.frameRate,
                            codec = format.codecs,
                            hdrType = detectHdrType(format)
                        )
                    }
                }
                C.TRACK_TYPE_TEXT -> {
                    Log.d(TAG, "Found TEXT track group with ${group.length} tracks")
                    for (i in 0 until group.length) {
                        val format = group.getTrackFormat(i)
                        Log.d(TAG, "  Text track $i: lang=${format.language}, label=${format.label}, mime=${format.sampleMimeType}, selected=${group.isTrackSelected(i)}")
                        subtitles.add(
                            SubtitleTrack(
                                index = subtitles.size,
                                language = format.language ?: "Unknown",
                                label = format.label ?: format.language?.uppercase() ?: "Track ${subtitles.size + 1}",
                                isSelected = group.isTrackSelected(i)
                            )
                        )
                    }
                }
                C.TRACK_TYPE_AUDIO -> {
                    for (i in 0 until group.length) {
                        val format = group.getTrackFormat(i)
                        audioList.add(
                            AudioTrack(
                                index = audioList.size,
                                language = format.language ?: "Unknown",
                                label = format.label ?: buildAudioLabel(format),
                                channels = format.channelCount,
                                isSelected = group.isTrackSelected(i)
                            )
                        )
                    }
                }
            }
        }

        _videoInfo.value = videoInfo
        _subtitleTracks.value = subtitles
        _audioTracks.value = audioList

        if (selectLastSubtitleOnNextTracksChange && subtitles.isNotEmpty()) {
            selectLastSubtitleOnNextTracksChange = false
            selectSubtitleTrack(subtitles.lastIndex)
        }
    }

    private fun detectHdrType(format: androidx.media3.common.Format): HdrType {
        val colorInfo = format.colorInfo ?: return HdrType.SDR

        return when (colorInfo.colorTransfer) {
            C.COLOR_TRANSFER_HLG -> HdrType.HLG
            C.COLOR_TRANSFER_ST2084 -> {
                // Check for Dolby Vision
                if (format.codecs?.contains("dvh") == true ||
                    format.codecs?.contains("dva") == true ||
                    format.codecs?.contains("dvhe") == true) {
                    HdrType.DOLBY_VISION
                } else {
                    HdrType.HDR10
                }
            }
            else -> HdrType.SDR
        }
    }

    private fun buildAudioLabel(format: androidx.media3.common.Format): String {
        val parts = mutableListOf<String>()

        format.language?.let { parts.add(it.uppercase()) }

        when (format.channelCount) {
            1 -> parts.add("Mono")
            2 -> parts.add("Stereo")
            6 -> parts.add("5.1")
            8 -> parts.add("7.1")
            else -> if (format.channelCount > 0) parts.add("${format.channelCount}ch")
        }

        return parts.joinToString(" - ").ifEmpty { "Audio" }
    }

    private fun extractLanguageFromFilename(filename: String): String {
        // Look for patterns like ".en.srt", ".eng.srt"
        val parts = filename.substringBeforeLast('.').split('.')
        if (parts.size >= 2) {
            val langPart = parts.last()
            if (langPart.length in 2..3) {
                return langPart.lowercase()
            }
        }
        return "und"
    }

    private fun getMimeTypeForSubtitle(filename: String): String {
        return when (filename.substringAfterLast('.').lowercase()) {
            "srt" -> MimeTypes.APPLICATION_SUBRIP
            "ass", "ssa" -> MimeTypes.TEXT_SSA
            "vtt" -> MimeTypes.TEXT_VTT
            else -> MimeTypes.APPLICATION_SUBRIP
        }
    }

    fun release() {
        mediaSession?.release()
        mediaSession = null
        _player?.release()
        _player = null
    }
}

data class VideoInfo(
    val width: Int,
    val height: Int,
    val frameRate: Float,
    val codec: String?,
    val hdrType: HdrType
)

enum class HdrType(val displayName: String) {
    SDR("SDR"),
    HDR10("HDR10"),
    HDR10_PLUS("HDR10+"),
    HLG("HLG"),
    DOLBY_VISION("Dolby Vision")
}

data class SubtitleTrack(
    val index: Int,
    val language: String,
    val label: String,
    val isSelected: Boolean
)

data class AudioTrack(
    val index: Int,
    val language: String,
    val label: String,
    val channels: Int,
    val isSelected: Boolean
)
