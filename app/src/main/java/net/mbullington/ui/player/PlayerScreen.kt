package net.mbullington.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.view.KeyEvent as AndroidKeyEvent
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Button
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import net.mbullington.data.opensubtitles.DownloadedOpenSubtitle
import net.mbullington.data.opensubtitles.OpenSubtitleSearchResult
import net.mbullington.data.opensubtitles.OpenSubtitlesClient
import net.mbullington.player.PlayerManager

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun PlayerScreen(
    playerManager: PlayerManager,
    uri: String,
    title: String,
    subtitleSearchQuery: String,
    startPositionMs: Long,
    onBack: () -> Unit,
    onPositionUpdate: (positionMs: Long, durationMs: Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val openSubtitlesClient = remember(context) { OpenSubtitlesClient(context.applicationContext) }
    val containerFocusRequester = remember { FocusRequester() }
    val playButtonFocusRequester = remember { FocusRequester() }
    val subtitleButtonFocusRequester = remember { FocusRequester() }
    val scrubberFocusRequester = remember { FocusRequester() }

    var showControls by remember { mutableStateOf(true) }
    var currentPosition by remember { mutableLongStateOf(startPositionMs) }
    var duration by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(true) }
    var playerReady by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableLongStateOf(startPositionMs) }
    var subtitleSearchState by remember { mutableStateOf<SubtitleSearchState>(SubtitleSearchState.Idle) }
    var downloadedSubtitles by remember { mutableStateOf<List<DownloadedOpenSubtitle>>(emptyList()) }
    var selectedDownloadedFileId by remember { mutableStateOf<Int?>(null) }

    val videoInfo by playerManager.videoInfo.collectAsState()
    val subtitleTracks by playerManager.subtitleTracks.collectAsState()
    val subtitlesEnabled by playerManager.subtitlesEnabled.collectAsState()

    // Keep Android TV screensavers and display sleep from interrupting playback.
    DisposableEffect(context) {
        val window = context.findActivity()?.window
        val hadKeepScreenOn = window
            ?.attributes
            ?.flags
            ?.and(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            ?.let { it != 0 }
            ?: false

        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        onDispose {
            if (!hadKeepScreenOn) {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    // Initialize player and start playback
    LaunchedEffect(uri) {
        playerManager.initialize()
        playerReady = true

        val videoUri = Uri.parse(uri)
        val externalSubs = playerManager.findExternalSubtitles(videoUri)

        playerManager.playMedia(
            uri = videoUri,
            title = title,
            startPositionMs = startPositionMs,
            externalSubtitles = externalSubs
        )
    }

    LaunchedEffect(subtitleSearchQuery) {
        downloadedSubtitles = openSubtitlesClient.getDownloadedSubtitles(subtitleSearchQuery)
    }

    // Hide controls after inactivity, but keep them visible while choosing a seek target.
    LaunchedEffect(showControls, isScrubbing, subtitleSearchState) {
        if (showControls && !isScrubbing && subtitleSearchState is SubtitleSearchState.Idle) {
            delay(5000)
            showControls = false
        }
    }

    // Update position periodically
    LaunchedEffect(Unit) {
        while (true) {
            playerManager.player?.let { player ->
                currentPosition = player.currentPosition
                duration = player.duration.coerceAtLeast(0)
                isPlaying = player.isPlaying
            }
            delay(1000)
        }
    }

    // Save position periodically
    LaunchedEffect(currentPosition, duration) {
        if (currentPosition > 0) {
            onPositionUpdate(currentPosition, duration)
        }
    }

    // Handle cleanup when leaving the screen
    DisposableEffect(Unit) {
        onDispose {
            playerManager.player?.let { player ->
                onPositionUpdate(player.currentPosition, player.duration.coerceAtLeast(0))
                player.stop()
            }
        }
    }

    val displayPosition = if (isScrubbing) scrubPosition else currentPosition

    fun scrubBy(deltaMs: Long) {
        if (duration <= 0) return

        val basePosition = if (isScrubbing) scrubPosition else currentPosition
        scrubPosition = (basePosition + deltaMs).coerceIn(0L, duration)
        isScrubbing = true
        showControls = true
    }

    fun commitScrub(): Boolean {
        if (!isScrubbing) return false

        playerManager.player?.seekTo(scrubPosition)
        currentPosition = scrubPosition
        isScrubbing = false
        showControls = true
        return true
    }

    fun cancelScrub(): Boolean {
        if (!isScrubbing) return false

        isScrubbing = false
        scrubPosition = currentPosition
        showControls = true
        return true
    }

    fun togglePlayPause() {
        playerManager.player?.let { player ->
            if (player.isPlaying) player.pause() else player.play()
        }
        showControls = true
    }

    fun play() {
        playerManager.player?.play()
        showControls = true
    }

    fun pause() {
        playerManager.player?.pause()
        showControls = true
    }

    fun showSubtitlePicker(results: List<OpenSubtitleSearchResult>? = null) {
        subtitleSearchState = SubtitleSearchState.Results(
            subtitles = results.orEmpty(),
            downloadedSubtitles = downloadedSubtitles,
            selectedFileId = selectedDownloadedFileId,
            hasSearched = results != null
        )
        showControls = true
    }

    fun searchOpenSubtitles() {
        if (subtitleSearchState is SubtitleSearchState.Loading ||
            subtitleSearchState is SubtitleSearchState.Downloading) return

        subtitleSearchState = SubtitleSearchState.Loading
        showControls = true

        scope.launch {
            openSubtitlesClient.searchSubtitles(query = subtitleSearchQuery)
                .onSuccess { subtitles ->
                    subtitleSearchState = if (subtitles.isEmpty() && downloadedSubtitles.isEmpty()) {
                        SubtitleSearchState.Error("No English subtitles found for $subtitleSearchQuery")
                    } else {
                        SubtitleSearchState.Results(
                            subtitles = subtitles,
                            downloadedSubtitles = downloadedSubtitles,
                            selectedFileId = selectedDownloadedFileId,
                            hasSearched = true
                        )
                    }
                }
                .onFailure { error ->
                    subtitleSearchState = SubtitleSearchState.Error(
                        error.message ?: "Unable to search OpenSubtitles"
                    )
                }
        }
    }

    fun useDownloadedSubtitle(downloaded: DownloadedOpenSubtitle) {
        selectedDownloadedFileId = downloaded.result.fileId
        playerManager.addExternalSubtitle(
            uri = downloaded.uri,
            label = downloaded.result.displayName,
            language = downloaded.result.language.ifBlank { "en" }
        )
        subtitleSearchState = SubtitleSearchState.Idle
    }

    fun downloadSubtitle(result: OpenSubtitleSearchResult) {
        downloadedSubtitles.firstOrNull { it.result.fileId == result.fileId }?.let { downloaded ->
            useDownloadedSubtitle(downloaded)
            return
        }

        subtitleSearchState = SubtitleSearchState.Downloading(result.id)
        showControls = true

        scope.launch {
            openSubtitlesClient.downloadSubtitle(result, subtitleSearchQuery)
                .onSuccess { downloaded ->
                    downloadedSubtitles = (downloadedSubtitles + downloaded)
                        .distinctBy { it.result.fileId }
                    useDownloadedSubtitle(downloaded)
                }
                .onFailure { error ->
                    subtitleSearchState = SubtitleSearchState.Error(
                        error.message ?: "Unable to download subtitle"
                    )
                }
        }
    }

    fun toggleSubtitles() {
        if (subtitlesEnabled) {
            playerManager.disableSubtitles()
        } else {
            showSubtitlePicker()
            searchOpenSubtitles()
        }
        showControls = true
    }

    fun stopAndGoBack() {
        playerManager.player?.let { player ->
            onPositionUpdate(player.currentPosition, player.duration.coerceAtLeast(0))
            player.stop()
        }
        onBack()
    }

    BackHandler {
        if (subtitleSearchState !is SubtitleSearchState.Idle) {
            subtitleSearchState = SubtitleSearchState.Idle
        } else {
            stopAndGoBack()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(containerFocusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    if (subtitleSearchState !is SubtitleSearchState.Idle) {
                        return@onPreviewKeyEvent when (event.key) {
                            Key.Back, Key.Escape -> {
                                subtitleSearchState = SubtitleSearchState.Idle
                                true
                            }
                            else -> false
                        }
                    }

                    val nativeEvent = event.nativeKeyEvent
                    val isFirstPress = nativeEvent.repeatCount == 0

                    when (nativeEvent.keyCode) {
                        AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                        AndroidKeyEvent.KEYCODE_HEADSETHOOK -> {
                            if (isFirstPress) togglePlayPause()
                            return@onPreviewKeyEvent true
                        }
                        AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> {
                            if (isFirstPress) play()
                            return@onPreviewKeyEvent true
                        }
                        AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> {
                            if (isFirstPress) pause()
                            return@onPreviewKeyEvent true
                        }
                        AndroidKeyEvent.KEYCODE_CAPTIONS -> {
                            if (isFirstPress) toggleSubtitles()
                            return@onPreviewKeyEvent true
                        }
                    }

                    when (event.key) {
                        Key.DirectionCenter, Key.Enter -> {
                            when {
                                commitScrub() -> true
                                !showControls -> {
                                    showControls = true
                                    true
                                }
                                else -> false
                            }
                        }
                        Key.DirectionUp -> {
                            if (showControls) {
                                scrubberFocusRequester.requestFocus()
                            } else {
                                showControls = true
                            }
                            true
                        }
                        Key.DirectionDown -> {
                            if (showControls) {
                                playButtonFocusRequester.requestFocus()
                            } else {
                                showControls = true
                            }
                            true
                        }
                        Key.DirectionLeft, Key.DirectionRight -> {
                            if (!showControls) {
                                showControls = true
                                true
                            } else {
                                false
                            }
                        }
                        Key.Back, Key.Escape -> {
                            when {
                                cancelScrub() -> true
                                showControls -> {
                                    showControls = false
                                    true
                                }
                                else -> {
                                    stopAndGoBack()
                                    true
                                }
                            }
                        }
                        else -> {
                            if (!showControls) {
                                showControls = true
                            }
                            false
                        }
                    }
                } else false
            }
    ) {
        // Video surface - key on playerReady to recreate view when player is initialized
        key(playerReady) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = playerManager.player
                        useController = false
                        layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                    }
                },
                update = { view ->
                    view.player = playerManager.player
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Controls overlay
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            PlayerControls(
                title = title,
                currentPosition = displayPosition,
                duration = duration,
                isPlaying = isPlaying,
                videoInfo = videoInfo,
                subtitlesEnabled = subtitlesEnabled,
                hasSubtitles = subtitleTracks.isNotEmpty(),
                isScrubbing = isScrubbing,
                playButtonFocusRequester = playButtonFocusRequester,
                subtitleButtonFocusRequester = subtitleButtonFocusRequester,
                scrubberFocusRequester = scrubberFocusRequester,
                onPlayPause = { togglePlayPause() },
                inputEnabled = subtitleSearchState is SubtitleSearchState.Idle,
                onScrub = { position ->
                    scrubPosition = position.coerceIn(0L, duration)
                    isScrubbing = true
                    showControls = true
                },
                onToggleSubtitles = { toggleSubtitles() }
            )
        }

        if (subtitleSearchState !is SubtitleSearchState.Idle) {
            SubtitleSearchOverlay(
                state = subtitleSearchState,
                modifier = Modifier.align(Alignment.Center),
                onDismiss = { subtitleSearchState = SubtitleSearchState.Idle },
                onRetry = { searchOpenSubtitles() },
                onSelect = { result -> downloadSubtitle(result) }
            )
        }
    }

    // Manage focus based on control visibility
    LaunchedEffect(showControls, subtitleSearchState) {
        if (subtitleSearchState !is SubtitleSearchState.Idle) return@LaunchedEffect

        if (showControls) {
            // When controls are visible, focus the play button for D-pad navigation.
            playButtonFocusRequester.requestFocus()
        } else {
            // When controls are hidden, focus the container to receive key events.
            containerFocusRequester.requestFocus()
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PlayerControls(
    title: String,
    currentPosition: Long,
    duration: Long,
    isPlaying: Boolean,
    videoInfo: net.mbullington.player.VideoInfo?,
    subtitlesEnabled: Boolean,
    hasSubtitles: Boolean,
    isScrubbing: Boolean,
    playButtonFocusRequester: FocusRequester,
    subtitleButtonFocusRequester: FocusRequester,
    scrubberFocusRequester: FocusRequester,
    onPlayPause: () -> Unit,
    inputEnabled: Boolean,
    onScrub: (Long) -> Unit,
    onToggleSubtitles: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
    ) {
        // Title at top
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(48.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White
            )
            videoInfo?.let { info ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "${info.width}x${info.height}" + (info.codec?.let { " • $it" } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.7f)
                )
            }
        }

        // Control bar at bottom
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 48.dp, vertical = 32.dp)
        ) {
            // Scrubber / Progress bar
            VideoScrubber(
                currentPosition = currentPosition,
                duration = duration,
                isScrubbing = isScrubbing,
                inputEnabled = inputEnabled,
                onScrub = onScrub,
                modifier = Modifier.fillMaxWidth(),
                focusRequester = scrubberFocusRequester,
                downFocusRequester = playButtonFocusRequester
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Control row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Play/Pause button - larger and more prominent
                Surface(
                    onClick = onPlayPause,
                    modifier = Modifier
                        .size(64.dp)
                        .focusRequester(playButtonFocusRequester)
                        .focusProperties {
                            canFocus = inputEnabled
                            up = scrubberFocusRequester
                            right = subtitleButtonFocusRequester
                        },
                    shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.White,
                        focusedContainerColor = Color.White,
                        pressedContainerColor = Color.White.copy(alpha = 0.9f)
                    )
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (isPlaying) {
                            PauseIcon(color = Color.Black)
                        } else {
                            PlayIcon(color = Color.Black)
                        }
                    }
                }

                Spacer(modifier = Modifier.width(16.dp))

                // Time display
                Text(
                    text = "${formatTime(currentPosition)} / ${formatTime(duration)}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )

                // Subtitles button. If no local subtitles are available, this opens OpenSubtitles search.
                ControlButton(
                    onClick = onToggleSubtitles,
                    modifier = Modifier
                        .focusRequester(subtitleButtonFocusRequester)
                        .focusProperties {
                            canFocus = inputEnabled
                            left = playButtonFocusRequester
                            up = scrubberFocusRequester
                        },
                    enabled = inputEnabled
                ) {
                    SubtitlesIcon(
                        enabled = subtitlesEnabled,
                        available = true
                    )
                }
            }
        }
    }
}

private sealed interface SubtitleSearchState {
    data object Idle : SubtitleSearchState
    data object Loading : SubtitleSearchState
    data class Results(
        val subtitles: List<OpenSubtitleSearchResult>,
        val downloadedSubtitles: List<DownloadedOpenSubtitle>,
        val selectedFileId: Int?,
        val hasSearched: Boolean
    ) : SubtitleSearchState
    data class Downloading(val resultId: String) : SubtitleSearchState
    data class Error(val message: String) : SubtitleSearchState
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun SubtitleSearchOverlay(
    state: SubtitleSearchState,
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onSelect: (OpenSubtitleSearchResult) -> Unit
) {
    val overlayFocusRequester = remember { FocusRequester() }
    val firstItemFocusRequester = remember { FocusRequester() }

    LaunchedEffect(state) {
        when (state) {
            is SubtitleSearchState.Results,
            is SubtitleSearchState.Error -> firstItemFocusRequester.requestFocus()
            else -> overlayFocusRequester.requestFocus()
        }
    }

    Box(
        modifier = modifier
            .width(720.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF202124))
            .focusRequester(overlayFocusRequester)
            .focusable()
            .padding(24.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Download subtitles",
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White
            )

            when (state) {
                SubtitleSearchState.Idle -> Unit
                SubtitleSearchState.Loading -> {
                    Text(
                        text = "Searching OpenSubtitles…",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
                is SubtitleSearchState.Downloading -> {
                    Text(
                        text = "Downloading subtitle…",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
                is SubtitleSearchState.Error -> {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = onRetry,
                            modifier = Modifier.focusRequester(firstItemFocusRequester)
                        ) {
                            Text("Retry")
                        }
                        Button(onClick = onDismiss) {
                            Text("Close")
                        }
                    }
                }
                is SubtitleSearchState.Results -> {
                    val downloadedFileIds = state.downloadedSubtitles.map { it.result.fileId }.toSet()
                    val searchResults = state.subtitles.filterNot { it.fileId in downloadedFileIds }
                    val hasAnyOptions = state.downloadedSubtitles.isNotEmpty() || searchResults.isNotEmpty()

                    Text(
                        text = if (state.hasSearched) {
                            "Choose the best English match"
                        } else {
                            "Search OpenSubtitles or reuse a downloaded subtitle"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.7f)
                    )

                    if (hasAnyOptions) {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.height(360.dp)
                        ) {
                            items(
                                state.downloadedSubtitles,
                                key = { "downloaded-${it.result.fileId}" }
                            ) { downloaded ->
                                SubtitleResultRow(
                                    subtitle = downloaded.result,
                                    checked = downloaded.result.fileId == state.selectedFileId,
                                    suffix = "Downloaded",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (downloaded == state.downloadedSubtitles.first()) {
                                                Modifier.focusRequester(firstItemFocusRequester)
                                            } else {
                                                Modifier
                                            }
                                        ),
                                    onClick = { onSelect(downloaded.result) }
                                )
                            }

                            items(searchResults, key = { it.id }) { subtitle ->
                                SubtitleResultRow(
                                    subtitle = subtitle,
                                    checked = subtitle.fileId == state.selectedFileId,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (state.downloadedSubtitles.isEmpty() && subtitle == searchResults.first()) {
                                                Modifier.focusRequester(firstItemFocusRequester)
                                            } else {
                                                Modifier
                                            }
                                        ),
                                    onClick = { onSelect(subtitle) }
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "No downloaded subtitles yet.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = onRetry,
                            modifier = if (!hasAnyOptions) Modifier.focusRequester(firstItemFocusRequester) else Modifier
                        ) {
                            Text(if (state.hasSearched) "Search Again" else "Search OpenSubtitles")
                        }
                        Button(onClick = onDismiss) {
                            Text("Cancel")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun SubtitleResultRow(
    subtitle: OpenSubtitleSearchResult,
    checked: Boolean,
    modifier: Modifier = Modifier,
    suffix: String? = null,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.08f),
            focusedContainerColor = Color.White.copy(alpha = 0.18f),
            pressedContainerColor = Color.White.copy(alpha = 0.12f)
        )
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(14.dp)
        ) {
            Text(
                text = if (checked) "✓" else "",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                modifier = Modifier.width(20.dp)
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = subtitle.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(subtitle.language.uppercase())
                        append(" • ${subtitle.downloads} downloads")
                        if (subtitle.hearingImpaired) append(" • SDH")
                        if (suffix != null) append(" • $suffix")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.65f)
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ControlButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    Surface(
        onClick = { if (enabled) onClick() },
        modifier = modifier.size(48.dp),
        shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.1f),
            focusedContainerColor = Color.White.copy(alpha = 0.3f),
            pressedContainerColor = Color.White.copy(alpha = 0.2f)
        )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun VideoScrubber(
    currentPosition: Long,
    duration: Long,
    isScrubbing: Boolean,
    inputEnabled: Boolean,
    focusRequester: FocusRequester,
    downFocusRequester: FocusRequester,
    onScrub: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val isActive = isFocused || isScrubbing

    val progress = if (duration > 0) {
        (currentPosition.toFloat() / duration).coerceIn(0f, 1f)
    } else 0f

    val trackHeight = if (isActive) 6.dp else 4.dp
    val thumbRadius = if (isActive) 8.dp else 0.dp
    val seekAmount = seekStepForDuration(duration)

    Surface(
        onClick = {},
        modifier = modifier
            .height(40.dp)
            .focusRequester(focusRequester)
            .focusProperties {
                canFocus = inputEnabled
                down = downFocusRequester
            }
            .onFocusChanged { isFocused = it.isFocused }
            .onKeyEvent { event ->
                if (inputEnabled && event.type == KeyEventType.KeyDown && duration > 0) {
                    when (event.key) {
                        Key.DirectionLeft -> {
                            val newPos = (currentPosition - seekAmount).coerceAtLeast(0)
                            onScrub(newPos)
                            true
                        }
                        Key.DirectionRight -> {
                            val newPos = (currentPosition + seekAmount).coerceAtMost(duration)
                            onScrub(newPos)
                            true
                        }
                        else -> false
                    }
                } else false
            },
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(20.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = Color.White.copy(alpha = 0.08f),
            pressedContainerColor = Color.White.copy(alpha = 0.08f)
        )
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 2.dp)
        ) {
            val trackStroke = trackHeight.toPx()
            val thumbRadiusPx = thumbRadius.toPx()
            val trackStart = thumbRadiusPx
            val trackEnd = size.width - thumbRadiusPx
            val trackY = size.height / 2f
            val activeEnd = trackStart + ((trackEnd - trackStart) * progress)
            val inactiveColor = Color.White.copy(alpha = if (isActive) 0.32f else 0.24f)
            val activeColor = Color(0xFFFF0000)

            drawLine(
                color = inactiveColor,
                start = Offset(trackStart, trackY),
                end = Offset(trackEnd, trackY),
                strokeWidth = trackStroke,
                cap = StrokeCap.Round
            )

            drawLine(
                color = activeColor,
                start = Offset(trackStart, trackY),
                end = Offset(activeEnd, trackY),
                strokeWidth = trackStroke,
                cap = StrokeCap.Round
            )

            if (isActive && duration > 0) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.24f),
                    radius = thumbRadiusPx + 4.dp.toPx(),
                    center = Offset(activeEnd, trackY)
                )
                drawCircle(
                    color = activeColor,
                    radius = thumbRadiusPx,
                    center = Offset(activeEnd, trackY)
                )
            }
        }
    }
}

@Composable
private fun PlayIcon(color: Color = Color.White, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(24.dp)) {
        val path = Path().apply {
            moveTo(size.width * 0.25f, size.height * 0.15f)
            lineTo(size.width * 0.85f, size.height * 0.5f)
            lineTo(size.width * 0.25f, size.height * 0.85f)
            close()
        }
        drawPath(path, color, style = Fill)
    }
}

@Composable
private fun PauseIcon(color: Color = Color.White, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(24.dp)) {
        // Left bar
        drawRect(
            color = color,
            topLeft = Offset(size.width * 0.2f, size.height * 0.15f),
            size = Size(size.width * 0.25f, size.height * 0.7f)
        )
        // Right bar
        drawRect(
            color = color,
            topLeft = Offset(size.width * 0.55f, size.height * 0.15f),
            size = Size(size.width * 0.25f, size.height * 0.7f)
        )
    }
}

@Composable
private fun SubtitlesIcon(
    enabled: Boolean,
    available: Boolean,
    modifier: Modifier = Modifier
) {
    val color = when {
        !available -> Color.White.copy(alpha = 0.3f)
        enabled -> Color.Red
        else -> Color.White
    }

    Box(
        modifier = modifier.size(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "CC",
            style = MaterialTheme.typography.labelMedium,
            color = color
        )
        if (enabled) {
            // Underline when enabled
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .width(20.dp)
                    .height(2.dp)
                    .background(color)
            )
        }
    }
}


private fun Context.findActivity(): Activity? {
    return when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}

private fun seekStepForDuration(duration: Long): Long {
    return when {
        duration > 3_600_000 -> 30_000L
        duration > 1_200_000 -> 15_000L
        else -> 10_000L
    }
}

private fun formatTime(millis: Long): String {
    if (millis < 0) return "--:--"
    val totalSeconds = millis / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60

    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}
