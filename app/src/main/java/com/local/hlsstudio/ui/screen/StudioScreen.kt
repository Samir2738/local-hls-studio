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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.local.hlsstudio.ads.RewardedAdGate
import com.local.hlsstudio.data.model.EncodePreset
import com.local.hlsstudio.data.model.EncoderEngine
import com.local.hlsstudio.data.model.ExportHistoryEntry
import com.local.hlsstudio.data.model.ExportedFileInfo
import com.local.hlsstudio.data.model.HlsAudioMode
import com.local.hlsstudio.data.model.JobKind
import com.local.hlsstudio.data.model.SegmentDuration
import com.local.hlsstudio.data.model.VideoQuality
import com.local.hlsstudio.media.FfmpegCommandBuilder
import com.local.hlsstudio.media.HlsManifestGenerator
import com.local.hlsstudio.media.OutputSizeEstimate
import com.local.hlsstudio.media.StorageUtils
import com.local.hlsstudio.ui.StudioTab
import com.local.hlsstudio.ui.StudioUiState
import com.local.hlsstudio.ui.theme.MonospaceTreeStyle
import com.local.hlsstudio.ui.theme.StudioTheme
import com.local.hlsstudio.ui.theme.TabularNumberStyle

@Composable
fun StudioScreen(
    state: StudioUiState,
    isLiveAdSdkConnected: Boolean,
    rewardedAdStatusLabel: String,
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
    onOpenRewardedUnlock: () -> Unit,
    onRewardEarned: () -> Unit,
    onDismissRewardedUnlock: () -> Unit,
    onTogglePreviewZipExpanded: () -> Unit,
    onSetSettingsSheetOpen: (Boolean) -> Unit,
    onSetAboutSheetOpen: (Boolean) -> Unit,
    onAllowNotificationsFromRationale: () -> Unit,
    onDismissNotificationRationale: () -> Unit,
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
    onPreviewFile: (ExportedFileInfo) -> Unit,
    onDismissPreview: () -> Unit,
    onDoneNewVideo: () -> Unit,
    // Merge callbacks
    onAddMergeClips: () -> Unit,
    onMoveMergeClip: (index: Int, delta: Int) -> Unit,
    onRemoveMergeClip: (id: String) -> Unit,
    onClearMergeClips: () -> Unit,
    onMergeOutputIdChanged: (String) -> Unit,
    onMergeSaveOnly: () -> Unit,
    onMergeAndConvert: () -> Unit,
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
                hdCredits = state.hdUnlockCredits,
                onToggleTheme = onToggleDarkTheme,
                onOpenAbout = { onSetAboutSheetOpen(true) },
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
                    mergeCount = state.mergeClips.size,
                    isRunning = state.isRunning,
                    runningKind = state.liveJob.jobKind,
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
                                onPreviewFile = onPreviewFile,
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
                                onOpenRewardedUnlock = onOpenRewardedUnlock,
                                onTogglePreviewZipExpanded = onTogglePreviewZipExpanded,
                                onOpenSettings = { onSetSettingsSheetOpen(true) },
                            )
                        }
                    }

                    StudioTab.MERGE -> {
                        MergeScreen(
                            state = state,
                            onAddClips = onAddMergeClips,
                            onMoveClip = onMoveMergeClip,
                            onRemoveClip = onRemoveMergeClip,
                            onClearClips = onClearMergeClips,
                            onOutputIdChanged = onMergeOutputIdChanged,
                            onMergeSaveOnly = onMergeSaveOnly,
                            onMergeAndConvert = onMergeAndConvert,
                        )
                    }

                    StudioTab.EXPORTS -> {
                        ExportsScreen(
                            state = state,
                            onClearTempCache = onClearCacheClick,
                            onPreviewFile = onPreviewFile,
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

    if (state.aboutSheetOpen) {
        AboutBottomSheet(onDismiss = { onSetAboutSheetOpen(false) })
    }

    if (state.rewardedUnlockDialogOpen) {
        RewardedUnlockDialog(
            isLiveAdSdkConnected = isLiveAdSdkConnected,
            statusLabel = rewardedAdStatusLabel,
            onRewardEarned = onRewardEarned,
            onDismiss = onDismissRewardedUnlock,
        )
    }

    if (state.notificationRationaleDialogOpen) {
        NotificationRationaleDialog(
            onAllow = onAllowNotificationsFromRationale,
            onNotNow = onDismissNotificationRationale,
        )
    }

    if (state.cancelDialogOpen) {
        CancelConversionDialog(
            onConfirmCancel = onConfirmCancel,
            onDismiss = { onSetCancelDialogOpen(false) },
        )
    }

    state.previewFile?.let { file ->
        HlsPreviewDialog(
            file = file,
            onDismiss = onDismissPreview,
        )
    }
}

@Composable
private fun StudioTopBar(
    isDarkTheme: Boolean,
    hdCredits: Int,
    onToggleTheme: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val c = StudioTheme.colors
    Surface(color = c.card) {
        Column(modifier = Modifier.statusBarsPadding()) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(c.primary, c.teal)),
                                ),
                        )
                        Text(
                            text = "LocalHLS Studio",
                            style = MaterialTheme.typography.headlineSmall,
                            color = c.textPrimary,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (hdCredits > 0) {
                            PillBadge(
                                text = "HD+ ×$hdCredits",
                                containerColor = c.successContainer,
                                contentColor = c.success,
                                tabular = true,
                            )
                        }
                        IconButton(onClick = onToggleTheme, modifier = Modifier.size(38.dp)) {
                            Icon(
                                painter = painterResource(
                                    id = if (isDarkTheme) R.drawable.ic_light_mode else R.drawable.ic_dark_mode,
                                ),
                                contentDescription = if (isDarkTheme) "Switch to Light theme" else "Switch to Dark theme",
                                tint = c.textSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(onClick = onOpenAbout, modifier = Modifier.size(38.dp)) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_info),
                                contentDescription = "About LocalHLS Studio",
                                tint = c.textSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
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
    mergeCount: Int,
    isRunning: Boolean,
    runningKind: JobKind,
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
                        if (isRunning && runningKind == JobKind.CONVERT) {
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
                selected = selectedTab == StudioTab.MERGE,
                onClick = { onSelectTab(StudioTab.MERGE) },
                icon = {
                    Box {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_merge),
                            contentDescription = "Merge",
                            modifier = Modifier.size(22.dp),
                        )
                        if (isRunning && runningKind == JobKind.MERGE) {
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
                label = {
                    Text(
                        text = if (mergeCount > 0) "Merge ($mergeCount)" else "Merge",
                        fontWeight = FontWeight.Medium,
                        style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = c.teal,
                    selectedTextColor = c.teal,
                    indicatorColor = c.tealContainer,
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
    onOpenRewardedUnlock: () -> Unit,
    onTogglePreviewZipExpanded: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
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
                onOpenRewardedUnlock = onOpenRewardedUnlock,
                onTogglePreviewZipExpanded = onTogglePreviewZipExpanded,
            )

            state.outputSizeEstimate?.let { estimate ->
                if (!estimate.grandTotal.isZero) {
                    EstimatedSizeCard(estimate = estimate)
                }
            }

            EncodingSettingsSummaryRow(
                summary = state.settingsSummaryText,
                enabled = !state.isRunning,
                onClick = onOpenSettings,
            )

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun EstimatedSizeCard(estimate: OutputSizeEstimate) {
    val c = StudioTheme.colors
    val mp4Mid = estimate.mp4Total.midpointBytes.coerceAtLeast(0L).toFloat()
    val hlsMid = estimate.hlsZip.midpointBytes.coerceAtLeast(0L).toFloat()
    val totalMid = (mp4Mid + hlsMid).coerceAtLeast(1f)
    val mp4Fraction = (mp4Mid / totalMid).coerceIn(0f, 1f)

    StudioCard(borderColor = c.teal.copy(alpha = 0.35f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Estimated Output Size",
                style = MaterialTheme.typography.titleMedium,
                color = c.textPrimary,
            )
            Text(
                text = estimate.grandTotal.formatCompact(),
                style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                fontWeight = FontWeight.Bold,
                color = c.teal,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Stacked proportional bar (Indigo = MP4 files, Teal = HLS ZIP)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(c.elevated),
        ) {
            if (mp4Fraction > 0.01f) {
                Box(
                    modifier = Modifier
                        .weight(mp4Fraction)
                        .height(8.dp)
                        .background(c.primary),
                )
            }
            if (1f - mp4Fraction > 0.01f) {
                Box(
                    modifier = Modifier
                        .weight(1f - mp4Fraction)
                        .height(8.dp)
                        .background(c.teal),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(c.primary))
                Text(
                    text = "MP4 files: ${estimate.mp4Total.formatCompact()}",
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                    color = c.textSecondary,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(c.teal))
                Text(
                    text = "HLS ZIP: ${estimate.hlsZip.formatCompact()}",
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                    color = c.textSecondary,
                )
            }
        }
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
                    .height(52.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)),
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
                    color = c.primary.copy(alpha = 0.92f),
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
                text = probe.detectedTier.detectedBadgeLabel,
                containerColor = c.primaryContainer,
                contentColor = c.primary,
            )
            PillBadge(StorageUtils.formatBytes(probe.fileSizeBytes), c.elevated, c.textPrimary, tabular = true)
            PillBadge(StorageUtils.formatDuration(probe.durationMs), c.elevated, c.textSecondary, tabular = true)
            if (probe.hasAudio) {
                PillBadge("Has Audio", c.tealContainer, c.teal)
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
                text = "Preparing video...",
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
            text = "Save As",
            style = MaterialTheme.typography.titleMedium,
            color = c.textPrimary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = state.outputIdInput,
            onValueChange = onOutputIdChanged,
            enabled = !state.isRunning,
            singleLine = true,
            label = { Text("File or folder name (e.g., lecture-1)") },
            placeholder = { Text("lecture-1") },
            trailingIcon = {
                if (state.outputIdInput.isNotEmpty()) {
                    IconButton(onClick = onClearOutputId) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_close),
                            contentDescription = "Clear name",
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
            text = "Saves to: Downloads/LocalHLS/${state.effectiveOutputId}/",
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
    onOpenRewardedUnlock: () -> Unit,
    onTogglePreviewZipExpanded: () -> Unit,
) {
    val c = StudioTheme.colors
    val probe = state.probe
    val available = state.availableQualities
    val estimate = state.outputSizeEstimate
    val hdUnlocked = state.isHdUnlockedForNextConversion

    StudioCard {
        Text(
            text = "Export Formats",
            style = MaterialTheme.typography.titleMedium,
            color = c.textPrimary,
        )
        if (probe != null) {
            Text(
                text = "Showing qualities up to your video's resolution (${probe.detectedTier.consumerName}) — no upscaling.",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                modifier = Modifier.padding(top = 2.dp),
            )
        }

        // Rewarded Unlock Status Banner when HD+ qualities exist for this video
        if (state.hasAnyLockedHdQualityAvailable) {
            Spacer(modifier = Modifier.height(10.dp))
            if (hdUnlocked) {
                Surface(
                    color = c.successContainer,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, c.success.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_lock_open),
                            contentDescription = null,
                            tint = c.success,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "HD+ unlocked (${state.hdUnlockCredits} conversion${if (state.hdUnlockCredits > 1) "s" else ""} ready) — 720p to 4K available.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.success,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            } else {
                Surface(
                    color = c.primaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, c.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = !state.isRunning, onClick = onOpenRewardedUnlock),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_lock),
                                contentDescription = null,
                                tint = c.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "360p & 480p are free. Watch 1 short ad to unlock 720p–4K.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textPrimary,
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        PillBadge("Unlock", c.primary, Color.White)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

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
                val isLocked = RewardedAdGate.requiresHdUnlock(quality) && !hdUnlocked
                val selected = quality in state.mp4Qualities && !isLocked
                val cardTitle = if (quality == VideoQuality.SD_240 && probe != null) {
                    "Original"
                } else {
                    quality.label
                }
                val estText = estimate?.perQuality?.get(quality)?.formatCompact()
                val cardSub = when {
                    quality == VideoQuality.SD_240 && probe != null -> "${probe.displayWidth}×${probe.displayHeight}"
                    estText != null -> estText
                    else -> quality.consumerName
                }

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !state.isRunning) {
                            onToggleMp4Quality(quality)
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = when {
                        selected -> c.primaryContainer
                        isLocked -> c.elevated.copy(alpha = 0.7f)
                        else -> c.elevated
                    },
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = when {
                            selected -> c.primary
                            isLocked -> c.cardBorder
                            else -> c.cardBorder
                        },
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 9.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            if (isLocked) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_lock),
                                    contentDescription = "Locked",
                                    tint = c.warning,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                            Text(
                                text = cardTitle,
                                style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                                fontWeight = FontWeight.Bold,
                                color = if (selected) c.primary else if (isLocked) c.textSecondary else c.textPrimary,
                                maxLines = 1,
                            )
                        }
                        if (isStreamCopy && !isLocked) {
                            PillBadge("Fast Copy", c.tealContainer, c.teal)
                        } else if (isLocked) {
                            Text(
                                text = "Watch Ad",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.warning,
                                fontSize = 10.sp,
                                maxLines = 1,
                            )
                        } else {
                            Text(
                                text = quality.consumerName,
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textMuted,
                                fontSize = 10.sp,
                                maxLines = 1,
                            )
                        }
                        Text(
                            text = cardSub,
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                            color = c.textSecondary,
                            fontSize = 10.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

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
                        text = "Converting 2K or 4K on mobile takes longer and uses more battery. Keep your charger connected for long videos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.warning,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = c.cardBorder)
        Spacer(modifier = Modifier.height(12.dp))

        // Streaming Package (HLS ZIP)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Streaming Package (HLS ZIP)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textPrimary,
                )
                Text(
                    text = "Ready-to-upload adaptive streaming package (.zip)",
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
                        val isLocked = RewardedAdGate.requiresHdUnlock(quality) && !hdUnlocked
                        val selected = quality in state.hlsQualities && !isLocked
                        val isStreamCopy = probe != null &&
                            FfmpegCommandBuilder.canStreamCopyTier(probe, quality, state.forceAlignedKeyframesOnSource)
                        val label = buildString {
                            append(quality.displayChipLabel(probe))
                            if (isStreamCopy && !isLocked) append(" • Fast Copy")
                        }
                        FilterChip(
                            selected = selected,
                            onClick = { onToggleHlsQuality(quality) },
                            enabled = !state.isRunning,
                            leadingIcon = if (isLocked) {
                                {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_lock),
                                        contentDescription = "Locked",
                                        tint = c.warning,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            } else null,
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
                                labelColor = if (isLocked) c.warning else c.textSecondary,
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
                                    text = "Preview ZIP Contents",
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
                    text = "Advanced Settings",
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
                contentDescription = "Open advanced settings",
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
    val est = state.outputSizeEstimate

    Surface(
        color = c.card,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = c.cardBorder)
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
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
                                    text = "Est. space needed: ~${StorageUtils.formatBytes(state.recommendedDiskBytes)}",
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

                    val ctaText = if (est != null && !est.grandTotal.isZero) {
                        "Convert Video • ${est.grandTotal.formatCompact()}"
                    } else {
                        "Convert Video"
                    }

                    GradientPrimaryButton(
                        text = ctaText,
                        iconRes = R.drawable.ic_play,
                        enabled = state.canConvert,
                        onClick = onConvertClick,
                    )
                }
            }
        }
    }
}
