package com.local.hlsstudio.ui.screen

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.FileDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.ui.PlayerView
import com.local.hlsstudio.R
import com.local.hlsstudio.data.model.ExportedFileInfo
import com.local.hlsstudio.media.HlsPreviewHelper
import com.local.hlsstudio.media.PreparedPreviewSource
import com.local.hlsstudio.media.StorageUtils
import com.local.hlsstudio.ui.theme.StudioTheme
import com.local.hlsstudio.ui.theme.TabularNumberStyle
import kotlinx.coroutines.delay

private data class VideoTrackOption(
    val id: String,
    val label: String,
    val detail: String,
    val shortEdge: Int,
    val group: Tracks.Group?,
    val trackIndex: Int,
)

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@OptIn(UnstableApi::class)
@Composable
fun HlsPreviewDialog(
    file: ExportedFileInfo,
    onDismiss: () -> Unit,
) {
    val c = StudioTheme.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isLoading by remember(file) { mutableStateOf(true) }
    var loadingStatus by remember(file) { mutableStateOf("Preparing preview...") }
    var errorMessage by remember(file) { mutableStateOf<String?>(null) }
    var preparedSource by remember(file) { mutableStateOf<PreparedPreviewSource?>(null) }

    LaunchedEffect(file) {
        isLoading = true
        errorMessage = null
        preparedSource = null
        runCatching {
            HlsPreviewHelper.preparePreview(context, file) { status ->
                loadingStatus = status
            }
        }.onSuccess { src ->
            preparedSource = src
            isLoading = false
        }.onFailure { t ->
            errorMessage = t.message ?: "Could not open preview."
            isLoading = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            HlsPreviewHelper.deletePreviewDir(preparedSource)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF05070A)),
        ) {
            when {
                isLoading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(color = c.teal, strokeWidth = 3.dp)
                        Text(
                            text = loadingStatus,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                        )
                        Text(
                            text = file.fileName,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8),
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(12.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_close),
                            contentDescription = "Close preview",
                            tint = Color.White,
                        )
                    }
                }

                errorMessage != null -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(c.dangerContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_warning),
                                contentDescription = null,
                                tint = c.danger,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Text(
                            text = "Preview Unavailable",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                        )
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFCBD5E1),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            color = c.elevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onDismiss() },
                        ) {
                            Text(
                                text = "Close",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                            )
                        }
                    }
                }

                preparedSource != null -> {
                    val source = preparedSource!!
                    val exoPlayer = remember(source) {
                        ExoPlayer.Builder(context).build().apply {
                            val mediaSource = when (source) {
                                is PreparedPreviewSource.HlsLocal -> {
                                    HlsMediaSource.Factory(FileDataSource.Factory())
                                        .createMediaSource(MediaItem.fromUri(Uri.fromFile(source.masterPlaylist)))
                                }
                                is PreparedPreviewSource.Mp4Uri -> {
                                    val dataSourceFactory = DefaultDataSource.Factory(context)
                                    androidx.media3.exoplayer.source.ProgressiveMediaSource.Factory(dataSourceFactory)
                                        .createMediaSource(MediaItem.fromUri(source.uri))
                                }
                            }
                            setMediaSource(mediaSource)
                            prepare()
                            playWhenReady = true
                        }
                    }

                    var isPlaying by remember { mutableStateOf(true) }
                    var positionMs by remember { mutableLongStateOf(0L) }
                    var durationMs by remember { mutableLongStateOf(0L) }
                    var isDraggingSlider by remember { mutableStateOf(false) }
                    var sliderFraction by remember { mutableFloatStateOf(0f) }
                    var controlsVisible by remember { mutableStateOf(true) }
                    var isMuted by remember { mutableStateOf(false) }
                    var playbackSpeed by remember { mutableFloatStateOf(1f) }
                    var activeVideoLabel by remember { mutableStateOf("Auto") }
                    var trackOptions by remember { mutableStateOf<List<VideoTrackOption>>(emptyList()) }
                    var selectedTrackId by remember { mutableStateOf("auto") }
                    var qualitySheetOpen by remember { mutableStateOf(false) }
                    var playbackError by remember { mutableStateOf<String?>(null) }
                    var controlInteractionTick by remember { mutableIntStateOf(0) }

                    DisposableEffect(exoPlayer, lifecycleOwner) {
                        val listener = object : Player.Listener {
                            override fun onIsPlayingChanged(playing: Boolean) {
                                isPlaying = playing
                            }

                            override fun onPlaybackStateChanged(playbackState: Int) {
                                if (playbackState == Player.STATE_READY) {
                                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                                }
                            }

                            override fun onVideoSizeChanged(videoSize: VideoSize) {
                                if (videoSize.width > 0 && videoSize.height > 0) {
                                    val shortEdge = minOf(videoSize.width, videoSize.height)
                                    activeVideoLabel = "${shortEdge}p"
                                }
                            }

                            override fun onTracksChanged(tracks: Tracks) {
                                val options = mutableListOf<VideoTrackOption>()
                                for (group in tracks.groups) {
                                    if (group.type != C.TRACK_TYPE_VIDEO) continue
                                    for (idx in 0 until group.length) {
                                        val format = group.getTrackFormat(idx)
                                        if (format.width <= 0 || format.height <= 0) continue
                                        val shortEdge = minOf(format.width, format.height)
                                        val bitrateMbps = if (format.bitrate > 0) {
                                            String.format(java.util.Locale.US, " • %.1f Mbps", format.bitrate / 1_000_000.0)
                                        } else {
                                            ""
                                        }
                                        val label = "${shortEdge}p"
                                        val detail = "${format.width}×${format.height}$bitrateMbps"
                                        options.add(
                                            VideoTrackOption(
                                                id = "${shortEdge}_${format.bitrate}_${idx}",
                                                label = label,
                                                detail = detail,
                                                shortEdge = shortEdge,
                                                group = group,
                                                trackIndex = idx,
                                            ),
                                        )
                                    }
                                }
                                trackOptions = options.sortedByDescending { it.shortEdge }
                            }

                            override fun onPlayerError(error: PlaybackException) {
                                playbackError = error.localizedMessage ?: "Playback error."
                            }
                        }

                        val lifecycleObs = LifecycleEventObserver { _, event ->
                            if (event == Lifecycle.Event.ON_STOP) {
                                exoPlayer.pause()
                            }
                        }

                        exoPlayer.addListener(listener)
                        lifecycleOwner.lifecycle.addObserver(lifecycleObs)

                        onDispose {
                            lifecycleOwner.lifecycle.removeObserver(lifecycleObs)
                            exoPlayer.removeListener(listener)
                            exoPlayer.release()
                            HlsPreviewHelper.deletePreviewDir(source)
                        }
                    }

                    // Position polling
                    LaunchedEffect(exoPlayer) {
                        while (true) {
                            if (!isDraggingSlider) {
                                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                                durationMs = exoPlayer.duration.coerceAtLeast(0L)
                                sliderFraction = if (durationMs > 0L) {
                                    (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                            }
                            delay(250L)
                        }
                    }

                    // Auto-hide controls while playing
                    LaunchedEffect(controlsVisible, isPlaying, controlInteractionTick, qualitySheetOpen) {
                        if (controlsVisible && isPlaying && !qualitySheetOpen && !isDraggingSlider) {
                            delay(3500L)
                            controlsVisible = false
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                controlsVisible = !controlsVisible
                                controlInteractionTick++
                            },
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    player = exoPlayer
                                    useController = false
                                    layoutParams = FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )

                        if (playbackError != null) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.82f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(24.dp),
                            ) {
                                Text(
                                    text = playbackError.orEmpty(),
                                    color = c.danger,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = controlsVisible,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Black.copy(alpha = 0.72f),
                                                Color.Black.copy(alpha = 0.18f),
                                                Color.Black.copy(alpha = 0.78f),
                                            ),
                                        ),
                                    ),
                            ) {
                                // Top bar
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.TopCenter)
                                        .statusBarsPadding()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = file.fileName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val modeTag = if (source is PreparedPreviewSource.HlsLocal) {
                                            if (selectedTrackId == "auto") "Adaptive • $activeVideoLabel" else activeVideoLabel
                                        } else {
                                            "MP4 • $activeVideoLabel"
                                        }
                                        Text(
                                            text = "Offline Preview • $modeTag",
                                            style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                            color = c.teal,
                                        )
                                    }

                                    if (trackOptions.size > 1) {
                                        Surface(
                                            color = Color.White.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(999.dp),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .clickable {
                                                    qualitySheetOpen = true
                                                    controlInteractionTick++
                                                },
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            ) {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_tune),
                                                    contentDescription = "Quality",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    text = if (selectedTrackId == "auto") "Auto" else activeVideoLabel,
                                                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                                    color = Color.White,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            }
                                        }
                                    }

                                    IconButton(
                                        onClick = onDismiss,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.14f)),
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_close),
                                            contentDescription = "Close preview",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }

                                // Center transport controls
                                Row(
                                    modifier = Modifier.align(Alignment.Center),
                                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconButton(
                                        onClick = {
                                            exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                                            controlInteractionTick++
                                        },
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.45f)),
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_replay_10),
                                            contentDescription = "Back 10 seconds",
                                            tint = Color.White,
                                            modifier = Modifier.size(26.dp),
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                            controlInteractionTick++
                                        },
                                        modifier = Modifier
                                            .size(66.dp)
                                            .clip(CircleShape)
                                            .background(c.primary),
                                    ) {
                                        Icon(
                                            painter = painterResource(
                                                id = if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                                            ),
                                            contentDescription = if (isPlaying) "Pause" else "Play",
                                            tint = Color.White,
                                            modifier = Modifier.size(32.dp),
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            val maxDur = exoPlayer.duration.coerceAtLeast(0L)
                                            exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(maxDur))
                                            controlInteractionTick++
                                        },
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.45f)),
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_forward_10),
                                            contentDescription = "Forward 10 seconds",
                                            tint = Color.White,
                                            modifier = Modifier.size(26.dp),
                                        )
                                    }
                                }

                                // Bottom scrubber & speed/mute controls
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomCenter)
                                        .navigationBarsPadding()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                ) {
                                    Slider(
                                        value = sliderFraction,
                                        onValueChange = { frac ->
                                            isDraggingSlider = true
                                            sliderFraction = frac
                                            positionMs = (frac * durationMs).toLong()
                                            controlInteractionTick++
                                        },
                                        onValueChangeFinished = {
                                            exoPlayer.seekTo((sliderFraction * durationMs).toLong())
                                            isDraggingSlider = false
                                            controlInteractionTick++
                                        },
                                        colors = SliderDefaults.colors(
                                            thumbColor = c.teal,
                                            activeTrackColor = c.teal,
                                            inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                                        ),
                                        modifier = Modifier.fillMaxWidth(),
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "${StorageUtils.formatDuration(positionMs)} / ${StorageUtils.formatDuration(durationMs)}",
                                            style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                            color = Color.White,
                                        )

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            val speeds = listOf(0.5f, 1f, 1.25f, 1.5f, 2f)
                                            Surface(
                                                color = Color.White.copy(alpha = 0.14f),
                                                shape = RoundedCornerShape(999.dp),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .clickable {
                                                        val nextIdx = (speeds.indexOf(playbackSpeed) + 1) % speeds.size
                                                        playbackSpeed = speeds[nextIdx]
                                                        exoPlayer.setPlaybackSpeed(playbackSpeed)
                                                        controlInteractionTick++
                                                    },
                                            ) {
                                                Text(
                                                    text = if (playbackSpeed % 1f == 0f) "${playbackSpeed.toInt()}×" else "${playbackSpeed}×",
                                                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                                    color = Color.White,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                )
                                            }

                                            IconButton(
                                                onClick = {
                                                    isMuted = !isMuted
                                                    exoPlayer.volume = if (isMuted) 0f else 1f
                                                    controlInteractionTick++
                                                },
                                                modifier = Modifier.size(34.dp),
                                            ) {
                                                Icon(
                                                    painter = painterResource(
                                                        id = if (isMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_on,
                                                    ),
                                                    contentDescription = if (isMuted) "Unmute" else "Mute",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (qualitySheetOpen) {
                        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                        ModalBottomSheet(
                            onDismissRequest = { qualitySheetOpen = false },
                            sheetState = sheetState,
                            containerColor = c.card,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 20.dp)
                                    .padding(bottom = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Stream Quality",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = c.textPrimary,
                                )
                                Text(
                                    text = "Switch between adaptive mode and individual renditions inside your HLS package.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                )
                                Spacer(modifier = Modifier.height(4.dp))

                                QualityChoiceRow(
                                    title = "Auto (Adaptive)",
                                    subtitle = "Lets the player switch qualities automatically",
                                    selected = selectedTrackId == "auto",
                                    onClick = {
                                        selectedTrackId = "auto"
                                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                            .buildUpon()
                                            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                                            .build()
                                        qualitySheetOpen = false
                                    },
                                )

                                trackOptions.forEach { option ->
                                    QualityChoiceRow(
                                        title = option.label,
                                        subtitle = option.detail,
                                        selected = selectedTrackId == option.id,
                                        onClick = {
                                            val grp = option.group ?: return@QualityChoiceRow
                                            selectedTrackId = option.id
                                            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                                .buildUpon()
                                                .setOverrideForType(
                                                    TrackSelectionOverride(grp.mediaTrackGroup, option.trackIndex),
                                                )
                                                .build()
                                            qualitySheetOpen = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QualityChoiceRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val c = StudioTheme.colors
    Surface(
        color = if (selected) c.tealContainer else c.elevated,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (selected) c.teal else c.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) c.teal else c.textPrimary,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                    color = c.textSecondary,
                )
            }
            if (selected) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_check_circle),
                    contentDescription = "Selected",
                    tint = c.teal,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
