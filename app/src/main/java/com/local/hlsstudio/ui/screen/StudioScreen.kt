package com.local.hlsstudio.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.hlsstudio.R
import com.local.hlsstudio.data.model.EncodePreset
import com.local.hlsstudio.data.model.EncoderEngine
import com.local.hlsstudio.data.model.ExportHistoryEntry
import com.local.hlsstudio.data.model.HlsAudioMode
import com.local.hlsstudio.data.model.SegmentDuration
import com.local.hlsstudio.data.model.VideoQuality
import com.local.hlsstudio.media.FfmpegCommandBuilder
import com.local.hlsstudio.media.HlsManifestGenerator
import com.local.hlsstudio.media.StorageUtils
import com.local.hlsstudio.ui.StudioTab
import com.local.hlsstudio.ui.StudioUiState
import com.local.hlsstudio.ui.theme.MonospaceTreeStyle
import com.local.hlsstudio.ui.theme.StudioTheme
import com.local.hlsstudio.ui.theme.TabularNumberStyle
import java.util.Locale

@Composable
fun StudioScreen(
    state: StudioUiState,
    onSelectTab: (StudioTab) -> Unit,
    onToggleDarkTheme: () -> Unit,
    onPickVideo: () -> Unit,
    onOutputIdChanged: (String) -> Unit,
    onClearOutputId: () -> Unit,
    onToggleMp4Quality: (VideoQuality) -> Unit,
    onToggleExportHls: (Boolean) -> Unit,
    onToggleHlsQuality: (VideoQuality) -> Unit,
    onSelectAllHls: () -> Unit,
    onSelectMobileLadderHls: () -> Unit,
    onTogglePreviewZipExpanded: () -> Unit,
    onSetSettingsSheetOpen: (Boolean) -> Unit,
    onSelectPreset: (EncodePreset) -> Unit,
    onSelectEncoderEngine: (EncoderEngine) -> Unit,
    onSelectSegmentDuration: (SegmentDuration) -> Unit,
    onSelectAudioMode: (HlsAudioMode) -> Unit,
    onToggleZeroPad: (Boolean) -> Unit,
    onToggleForceAlignedOnSource: (Boolean) -> Unit,
    onToggleLogExpanded: () -> Unit,
    onConvertClick: () -> Unit,
    onSetCancelDialogOpen: (Boolean) -> Unit,
    onConfirmCancel: () -> Unit,
    onDoneNewVideo: () -> Unit,
    onClearCacheClick: () -> Unit,
    onRemoveHistoryOnly: (ExportHistoryEntry) -> Unit,
    onDeleteHistoryFilesAndEntry: (ExportHistoryEntry) -> Unit,
    onToastShown: () -> Unit,
) {
    val c = StudioTheme.colors
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onToastShown()
    }

    Scaffold(
        containerColor = c.canvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            StudioTopBar(
                isDarkTheme = state.isDarkTheme,
                cacheSizeBytes = state.cacheSizeBytes,
                cacheEnabled = !state.isRunning && !state.isImporting,
                onToggleTheme = onToggleDarkTheme,
                onClearCache = onClearCacheClick,
            )
        },
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (state.selectedTab == StudioTab.STUDIO && !state.showProgressOverlay) {
                    StickyConvertBar(
                        state = state,
                        onConvertClick = onConvertClick,
                    )
                }
                StudioNavigationBar(
                    selectedTab = state.selectedTab,
                    historyCount = state.history.size,
                    isRunning = state.isRunning,
                    onSelectTab = onSelectTab,
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            AnimatedContent(
                targetState = state.selectedTab,
                label = "tabTransition",
            ) { tab ->
                when (tab) {
                    StudioTab.STUDIO -> {
                        if (state.showProgressOverlay) {
                            ConversionProgressView(
                                state = state,
                                onToggleLogExpanded = onToggleLogExpanded,
                                onRequestCancel = { onSetCancelDialogOpen(true) },
                                onDoneNewVideo = onDoneNewVideo,
                                onOpenExports = { onSelectTab(StudioTab.EXPORTS) },
                            )
                        } else {
                            StudioFormContent(
                                state = state,
                                onPickVideo = onPickVideo,
                                onOutputIdChanged = onOutputIdChanged,
                                onClearOutputId = onClearOutputId,
                                onToggleMp4Quality = onToggleMp4Quality,
                                onToggleExportHls = onToggleExportHls,
                                onToggleHlsQuality = onToggleHlsQuality,
                                onSelectAllHls = onSelectAllHls,
                                onSelectMobileLadderHls = onSelectMobileLadderHls,
                                onTogglePreviewZipExpanded = onTogglePreviewZipExpanded,
                                onOpenSettings = { onSetSettingsSheetOpen(true) },
                            )
                        }
                    }

                    StudioTab.EXPORTS -> {
                        ExportsScreen(
                            state = state,
                            onClearTempCache = onClearCacheClick,
                            onRemoveHistoryOnly = onRemoveHistoryOnly,
                            onDeleteFilesAndEntry = onDeleteHistoryFilesAndEntry,
                        )
                    }
                }
            }
        }
    }

    if (state.settingsSheetOpen) {
        EncodingSettingsBottomSheet(
            state = state,
            onDismiss = { onSetSettingsSheetOpen(false) },
            onSelectPreset = onSelectPreset,
            onSelectEncoderEngine = onSelectEncoderEngine,
            onSelectSegmentDuration = onSelectSegmentDuration,
            onSelectAudioMode = onSelectAudioMode,
            onToggleZeroPad = onToggleZeroPad,
            onToggleForceAlignedOnSource = onToggleForceAlignedOnSource,
        )
    }

    if (state.cancelDialogOpen) {
        CancelConversionDialog(
            onConfirmCancel = onConfirmCancel,
            onDismiss = { onSetCancelDialogOpen(false) },
        )
    }
}

@Composable
private fun StudioTopBar(
    isDarkTheme: Boolean,
    cacheSizeBytes: Long,
    cacheEnabled: Boolean,
    onToggleTheme: () -> Unit,
    onClearCache: () -> Unit,
) {
    val c = StudioTheme.colors
    Surface(color = c.card) {
        Column(modifier = Modifier.statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(c.primary),
                    )
                    Text(
                        text = "LocalHLS Studio",
                        style = MaterialTheme.typography.headlineSmall,
                        color = c.textPrimary,
                    )
                    PillBadge(
                        text = "v1.2",
                        containerColor = c.primaryContainer,
                        contentColor = c.primary,
                        tabular = true,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        color = c.elevated,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, c.cardBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(enabled = cacheEnabled, onClick = onClearCache),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_delete),
                                contentDescription = "Clear temp cache",
                                tint = if (cacheSizeBytes > 0L) c.warning else c.textMuted,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Cache: ${StorageUtils.formatBytes(cacheSizeBytes)}",
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                color = c.textSecondary,
                            )
                        }
                    }

                    IconButton(onClick = onToggleTheme, modifier = Modifier.size(34.dp)) {
                        Icon(
                            painter = painterResource(
                                id = if (isDarkTheme) R.drawable.ic_light_mode else R.drawable.ic_dark_mode,
                            ),
                            contentDescription = if (isDarkTheme) "Switch to Light theme" else "Switch to Dark theme",
                            tint = c.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            HorizontalDivider(color = c.cardBorder)
        }
    }
}

@Composable
private fun StudioNavigationBar(
    selectedTab: StudioTab,
    historyCount: Int,
    isRunning: Boolean,
    onSelectTab: (StudioTab) -> Unit,
) {
    val c = StudioTheme.colors
    Column {
        HorizontalDivider(color = c.cardBorder)
        NavigationBar(
            containerColor = c.card,
            contentColor = c.textPrimary,
            tonalElevation = 0.dp,
            modifier = Modifier.navigationBarsPadding(),
        ) {
            NavigationBarItem(
                selected = selectedTab == StudioTab.STUDIO,
                onClick = { onSelectTab(StudioTab.STUDIO) },
                icon = {
                    Box {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_video_file),
                            contentDescription = "Studio",
                            modifier = Modifier.size(22.dp),
                        )
                        if (isRunning) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .align(Alignment.TopEnd)
                                    .clip(CircleShape)
                                    .background(c.teal),
                            )
                        }
                    }
                },
                label = { Text("Studio", fontWeight = FontWeight.Medium) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = c.primary,
                    selectedTextColor = c.primary,
                    indicatorColor = c.primaryContainer,
                    unselectedIconColor = c.textMuted,
                    unselectedTextColor = c.textMuted,
                ),
            )
            NavigationBarItem(
                selected = selectedTab == StudioTab.EXPORTS,
                onClick = { onSelectTab(StudioTab.EXPORTS) },
                icon = {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_history),
                        contentDescription = "Exports",
                        modifier = Modifier.size(22.dp),
                    )
                },
                label = {
                    Text(
                        text = if (historyCount > 0) "Exports ($historyCount)" else "Exports",
                        fontWeight = FontWeight.Medium,
                        style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = c.primary,
                    selectedTextColor = c.primary,
                    indicatorColor = c.primaryContainer,
                    unselectedIconColor = c.textMuted,
                    unselectedTextColor = c.textMuted,
                ),
            )
        }
    }
}

@Composable
private fun StudioFormContent(
    state: StudioUiState,
    onPickVideo: () -> Unit,
    onOutputIdChanged: (String) -> Unit,
    onClearOutputId: () -> Unit,
    onToggleMp4Quality: (VideoQuality) -> Unit,
    onToggleExportHls: (Boolean) -> Unit,
    onToggleHlsQuality: (VideoQuality) -> Unit,
    onSelectAllHls: () -> Unit,
    onSelectMobileLadderHls: () -> Unit,
    onTogglePreviewZipExpanded: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SourceHeroCard(state = state, onPickVideo = onPickVideo)

        if (state.isImporting) {
            ImportingBannerCard(state = state)
        }

        OutputIdentityCard(
            state = state,
            onOutputIdChanged = onOutputIdChanged,
            onClearOutputId = onClearOutputId,
        )

        ExportFormatsCard(
            state = state,
            onToggleMp4Quality = onToggleMp4Quality,
            onToggleExportHls = onToggleExportHls,
            onToggleHlsQuality = onToggleHlsQuality,
            onSelectAllHls = onSelectAllHls,
            onSelectMobileLadderHls = onSelectMobileLadderHls,
            onTogglePreviewZipExpanded = onTogglePreviewZipExpanded,
        )

        EncodingSettingsSummaryRow(
            summary = state.settingsSummaryText,
            enabled = !state.isRunning,
            onClick = onOpenSettings,
        )

        Spacer(modifier = Modifier.height(4.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourceHeroCard(
    state: StudioUiState,
    onPickVideo: () -> Unit,
) {
    val c = StudioTheme.colors
    val probe = state.probe

    if (probe == null && !state.isImporting) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DashedVideoDropZone(
                enabled = !state.isRunning,
                onBrowseClick = onPickVideo,
            )
            if (state.importError != null) {
                Surface(
                    color = c.dangerContainer,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, c.danger.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_warning),
                            contentDescription = null,
                            tint = c.danger,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(state.importError, style = MaterialTheme.typography.bodySmall, color = c.danger)
                    }
                }
            }
        }
        return
    }

    if (probe == null) return

    StudioCard(contentPadding = PaddingValues(12.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(c.elevated),
            contentAlignment = Alignment.Center,
        ) {
            val bmp = state.thumbnail
            if (bmp != null && !bmp.isRecycled) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Video thumbnail",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    painter = painterResource(id = R.drawable.ic_video_file),
                    contentDescription = null,
                    tint = c.textMuted,
                    modifier = Modifier.size(38.dp),
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)),
                        ),
                    ),
            )

            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
            ) {
                Text(
                    text = StorageUtils.formatDuration(probe.durationMs),
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }

            if (probe.isPortrait) {
                Surface(
                    color = c.primary.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                ) {
                    Text(
                        text = "Portrait",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = state.sourceDisplayName ?: "video.mp4",
                style = MaterialTheme.typography.titleMedium,
                color = c.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onPickVideo,
                enabled = !state.isRunning && !state.isImporting,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text("Change", color = c.primary, fontWeight = FontWeight.SemiBold)
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PillBadge(
                text = "Detected: ${probe.detectedTier.label}",
                containerColor = c.primaryContainer,
                contentColor = c.primary,
            )
            PillBadge("${probe.displayWidth}×${probe.displayHeight}", c.elevated, c.textPrimary, tabular = true)
            PillBadge(
                String.format(Locale.US, "%.0f fps", probe.frameRate),
                c.elevated,
                c.textSecondary,
                tabular = true,
            )
            PillBadge(StorageUtils.formatBytes(probe.fileSizeBytes), c.elevated, c.textSecondary, tabular = true)
            PillBadge(probe.videoCodec.uppercase(Locale.ROOT), c.elevated, c.textSecondary)
            if (probe.rotationDegrees != 0) {
                PillBadge("${probe.rotationDegrees}°", c.elevated, c.textSecondary, tabular = true)
            }
            if (probe.hasAudio) {
                PillBadge(
                    "${(probe.audioCodec ?: "Audio").uppercase(Locale.ROOT)} Audio",
                    c.tealContainer,
                    c.teal,
                )
            } else {
                PillBadge("No Audio", c.warningContainer, c.warning)
            }
        }
    }
}

@Composable
private fun ImportingBannerCard(state: StudioUiState) {
    val c = StudioTheme.colors
    StudioCard(borderColor = c.primary.copy(alpha = 0.5f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Importing video...",
                style = MaterialTheme.typography.titleMedium,
                color = c.primary,
            )
            Text(
                text = "${(state.importProgress * 100f).toInt()}%",
                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                color = c.textPrimary,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(state.importStatusText, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        Spacer(modifier = Modifier.height(8.dp))
        if (state.importProgress <= 0f) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = c.primary,
                trackColor = c.elevated,
            )
        } else {
            LinearProgressIndicator(
                progress = { state.importProgress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = c.primary,
                trackColor = c.elevated,
            )
        }
    }
}

@Composable
private fun OutputIdentityCard(
    state: StudioUiState,
    onOutputIdChanged: (String) -> Unit,
    onClearOutputId: () -> Unit,
) {
    val c = StudioTheme.colors
    StudioCard {
        Text(
            text = "Output Identity",
            style = MaterialTheme.typography.titleMedium,
            color = c.textPrimary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = state.outputIdInput,
            onValueChange = onOutputIdChanged,
            enabled = !state.isRunning,
            singleLine = true,
            label = { Text("Output Folder / Video ID") },
            placeholder = { Text("vid-1") },
            trailingIcon = {
                if (state.outputIdInput.isNotEmpty()) {
                    IconButton(onClick = onClearOutputId) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_close),
                            contentDescription = "Clear Output ID",
                            tint = c.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            },
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = c.primary,
                unfocusedBorderColor = c.cardBorder,
                focusedContainerColor = c.elevated,
                unfocusedContainerColor = c.elevated,
                focusedTextColor = c.textPrimary,
                unfocusedTextColor = c.textPrimary,
                focusedLabelColor = c.primary,
                unfocusedLabelColor = c.textSecondary,
                cursorColor = c.primary,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Downloads/LocalHLS/${state.effectiveOutputId}/",
            style = MaterialTheme.typography.labelSmall,
            color = c.teal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExportFormatsCard(
    state: StudioUiState,
    onToggleMp4Quality: (VideoQuality) -> Unit,
    onToggleExportHls: (Boolean) -> Unit,
    onToggleHlsQuality: (VideoQuality) -> Unit,
    onSelectAllHls: () -> Unit,
    onSelectMobileLadderHls: () -> Unit,
    onTogglePreviewZipExpanded: () -> Unit,
) {
    val c = StudioTheme.colors
    val probe = state.probe
    val available = state.availableQualities

    StudioCard {
        Text(
            text = "Export Formats",
            style = MaterialTheme.typography.titleMedium,
            color = c.textPrimary,
        )
        if (probe != null) {
            Text(
                text = "Showing qualities up to source resolution (${probe.detectedTier.label}) — upscaling disabled.",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))

        // Section A — Responsive FlowRow MP4 Quality Grid (3 cards per row, wraps cleanly for 1080p/2K/4K)
        Text(
            text = "MP4 Files",
            style = MaterialTheme.typography.labelMedium,
            color = c.textSecondary,
        )
        Spacer(modifier = Modifier.height(8.dp))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            maxItemsInEachRow = 3,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            available.forEach { quality ->
                val isStreamCopy = probe != null &&
                    FfmpegCommandBuilder.canStreamCopyTier(probe, quality, state.forceAlignedKeyframesOnSource)
                val selected = quality in state.mp4Qualities
                val cardTitle = if (quality == VideoQuality.SD_240 && probe != null) {
                    "Original"
                } else {
                    quality.label
                }
                val cardSub = when {
                    isStreamCopy -> "Copy"
                    quality == VideoQuality.SD_240 && probe != null -> "${probe.displayWidth}×${probe.displayHeight}"
                    else -> "CRF ${quality.crf}"
                }

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !state.isRunning) {
                            onToggleMp4Quality(quality)
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) c.primaryContainer else c.elevated,
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) c.primary else c.cardBorder,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = cardTitle,
                            style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                            fontWeight = FontWeight.Bold,
                            color = if (selected) c.primary else c.textPrimary,
                            maxLines = 1,
                        )
                        if (isStreamCopy) {
                            PillBadge("Copy", c.tealContainer, c.teal)
                        } else {
                            Text(
                                text = cardSub,
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                color = c.textSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // Advisory banner when 2K or 4K is selected for re-encoding (not stream copy)
        if (state.hasHighResReencodeSelected) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                color = c.warningContainer,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, c.warning.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_warning),
                        contentDescription = null,
                        tint = c.warning,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Re-encoding 2K/4K on mobile takes longer and uses more battery. Keep the screen unlocked or charger connected for long videos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.warning,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = c.cardBorder)
        Spacer(modifier = Modifier.height(12.dp))

        // Section B — Flat HLS Package (.zip)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Export HLS ZIP",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textPrimary,
                )
                Text(
                    text = "Flat root • master.m3u8 + playlist-N.m3u8 + segment-N-001.ts",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = state.exportHlsZip,
                onCheckedChange = onToggleExportHls,
                enabled = !state.isRunning,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = c.teal,
                    uncheckedTrackColor = c.elevated,
                    uncheckedBorderColor = c.cardBorder,
                ),
            )
        }

        AnimatedVisibility(visible = state.exportHlsZip) {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                // Quick-select helpers when source >= 1080p
                if (probe != null && probe.detectedTier.rank >= VideoQuality.FHD_1080.rank) {
                    Row(
                        modifier = Modifier.padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PillBadge(
                            text = "Select All",
                            containerColor = c.elevated,
                            contentColor = c.textPrimary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(enabled = !state.isRunning, onClick = onSelectAllHls),
                        )
                        PillBadge(
                            text = "Mobile Ladder (≤1080p)",
                            containerColor = c.tealContainer,
                            contentColor = c.teal,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(enabled = !state.isRunning, onClick = onSelectMobileLadderHls),
                        )
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    available.sortedByDescending { it.rank }.forEach { quality ->
                        val selected = quality in state.hlsQualities
                        val isStreamCopy = probe != null &&
                            FfmpegCommandBuilder.canStreamCopyTier(probe, quality, state.forceAlignedKeyframesOnSource)
                        val label = buildString {
                            append(quality.displayChipLabel(probe))
                            if (isStreamCopy) append(" • Copy")
                        }
                        FilterChip(
                            selected = selected,
                            onClick = { onToggleHlsQuality(quality) },
                            enabled = !state.isRunning,
                            label = {
                                Text(
                                    label,
                                    style = TabularNumberStyle,
                                    fontWeight = FontWeight.Medium,
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = c.tealContainer,
                                selectedLabelColor = c.teal,
                                containerColor = c.elevated,
                                labelColor = c.textSecondary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = !state.isRunning,
                                selected = selected,
                                borderColor = c.cardBorder,
                                selectedBorderColor = c.teal,
                            ),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Surface(
                    color = c.elevated,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, c.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onTogglePreviewZipExpanded() }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_zip),
                                    contentDescription = null,
                                    tint = c.teal,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Preview ZIP Structure",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.textPrimary,
                                )
                            }
                            Icon(
                                painter = painterResource(id = R.drawable.ic_expand_more),
                                contentDescription = if (state.previewZipExpanded) "Collapse" else "Expand",
                                tint = c.textSecondary,
                                modifier = Modifier
                                    .size(20.dp)
                                    .rotate(if (state.previewZipExpanded) 180f else 0f),
                            )
                        }

                        AnimatedVisibility(
                            visible = state.previewZipExpanded,
                            enter = expandVertically(),
                            exit = shrinkVertically(),
                        ) {
                            val allowedSelected = state.hlsQualities.intersect(available.toSet())
                            val treeLines = HlsManifestGenerator.buildZipPreviewLines(
                                outputId = state.effectiveOutputId,
                                selectedQualities = allowedSelected,
                                hasAudio = probe?.hasAudio ?: true,
                                audioMode = state.audioMode,
                                zeroPadSegments = state.zeroPadSegments,
                            )
                            Surface(
                                color = c.consoleBg,
                                shape = RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = treeLines.joinToString("\n"),
                                    style = MonospaceTreeStyle,
                                    color = c.consoleText,
                                    modifier = Modifier
                                        .horizontalScroll(rememberScrollState())
                                        .padding(12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EncodingSettingsSummaryRow(
    summary: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val c = StudioTheme.colors
    StudioCard(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_tune),
                    contentDescription = null,
                    tint = c.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Encoding Settings",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.textPrimary,
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                    color = c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                painter = painterResource(id = R.drawable.ic_chevron_right),
                contentDescription = "Open settings",
                tint = c.textMuted,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun StickyConvertBar(
    state: StudioUiState,
    onConvertClick: () -> Unit,
) {
    val c = StudioTheme.colors
    val probe = state.probe
    val lowSpace = !state.hasEnoughRecommendedSpace

    Surface(
        color = c.card,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = c.cardBorder)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (probe != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (lowSpace) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_warning),
                                    contentDescription = null,
                                    tint = c.warning,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                            }
                            Text(
                                text = "Est. needed (${state.requiredStorageMultiplierLabel}): ~${StorageUtils.formatBytes(state.recommendedDiskBytes)}",
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                color = if (lowSpace) c.warning else c.textSecondary,
                            )
                        }
                        Text(
                            text = "Free: ${StorageUtils.formatBytes(state.freeStorageBytes)}",
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                            color = if (lowSpace) c.warning else c.success,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Button(
                    onClick = onConvertClick,
                    enabled = state.canConvert,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.primary,
                        contentColor = c.onPrimary,
                        disabledContainerColor = c.elevated,
                        disabledContentColor = c.textMuted,
                    ),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_play),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Convert Video",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    )
                }
            }
        }
    }
}
