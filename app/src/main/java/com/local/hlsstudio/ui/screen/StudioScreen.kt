package com.local.hlsstudio.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.hlsstudio.R
import com.local.hlsstudio.data.model.EncodePreset
import com.local.hlsstudio.data.model.JobStatus
import com.local.hlsstudio.data.model.QualityPreset
import com.local.hlsstudio.data.model.SegmentDuration
import com.local.hlsstudio.data.model.VideoProbeResult
import com.local.hlsstudio.media.FfmpegCommandBuilder
import com.local.hlsstudio.media.StorageUtils
import com.local.hlsstudio.ui.StudioUiState
import com.local.hlsstudio.ui.theme.StudioAmber
import com.local.hlsstudio.ui.theme.StudioAmberDim
import com.local.hlsstudio.ui.theme.StudioBackground
import com.local.hlsstudio.ui.theme.StudioBorder
import com.local.hlsstudio.ui.theme.StudioCoral
import com.local.hlsstudio.ui.theme.StudioCoralDim
import com.local.hlsstudio.ui.theme.StudioCyan
import com.local.hlsstudio.ui.theme.StudioCyanDim
import com.local.hlsstudio.ui.theme.StudioCyanText
import com.local.hlsstudio.ui.theme.StudioEmerald
import com.local.hlsstudio.ui.theme.StudioEmeraldDim
import com.local.hlsstudio.ui.theme.StudioSurface
import com.local.hlsstudio.ui.theme.StudioSurfaceElevated
import com.local.hlsstudio.ui.theme.StudioTextMuted
import com.local.hlsstudio.ui.theme.StudioTextPrimary
import com.local.hlsstudio.ui.theme.StudioTextSecondary
import java.util.Locale

@Composable
fun StudioScreen(
    state: StudioUiState,
    onPickVideo: () -> Unit,
    onToggleMp4Quality: (QualityPreset) -> Unit,
    onToggleExportHls: (Boolean) -> Unit,
    onToggleHlsQuality: (QualityPreset) -> Unit,
    onSelectPreset: (EncodePreset) -> Unit,
    onSelectSegmentDuration: (SegmentDuration) -> Unit,
    onToggleForceAligned720p: (Boolean) -> Unit,
    onToggleLogExpanded: () -> Unit,
    onConvertClick: () -> Unit,
    onCancelClick: () -> Unit,
    onClearCacheClick: () -> Unit,
    onToastShown: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollState = rememberScrollState()
    val context = LocalContext.current

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onToastShown()
    }

    Scaffold(
        containerColor = StudioBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            StudioBottomActionBar(
                state = state,
                onConvertClick = onConvertClick,
                onCancelClick = onCancelClick,
                onClearCacheClick = onClearCacheClick,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StudioHeader(cacheSizeBytes = state.cacheSizeBytes)

            SourceVideoCard(
                state = state,
                onPickVideo = onPickVideo,
            )

            if (state.isImporting || state.liveJob.status != JobStatus.IDLE) {
                PipelineStatusCard(state = state)
            }

            Mp4OutputsCard(
                state = state,
                onToggleQuality = onToggleMp4Quality,
            )

            HlsPackageCard(
                state = state,
                onToggleExportHls = onToggleExportHls,
                onToggleHlsQuality = onToggleHlsQuality,
            )

            EncodingSettingsCard(
                state = state,
                onSelectPreset = onSelectPreset,
                onSelectSegmentDuration = onSelectSegmentDuration,
                onToggleForceAligned720p = onToggleForceAligned720p,
            )

            FfmpegLogViewerCard(
                logLines = state.liveJob.logLines,
                expanded = state.logExpanded,
                onToggleExpanded = onToggleLogExpanded,
                onCopyLogs = {
                    val text = state.liveJob.logLines.joinToString("\n")
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("FFmpeg Logs", text))
                    Toast.makeText(context, "Copied ${state.liveJob.logLines.size} log lines", Toast.LENGTH_SHORT).show()
                },
            )

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun StudioHeader(cacheSizeBytes: Long) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(StudioCyan),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "LocalHLS Studio",
                    style = MaterialTheme.typography.headlineSmall,
                    color = StudioTextPrimary,
                )
            }
            Text(
                text = "Offline MP4 & ABR HLS packager • ARM64 & ARMv7",
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary,
                modifier = Modifier.padding(top = 2.dp),
            )
        }

        Surface(
            color = StudioSurfaceElevated,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, StudioBorder),
        ) {
            Text(
                text = "Cache ${StorageUtils.formatBytes(cacheSizeBytes)}",
                style = MaterialTheme.typography.labelSmall,
                color = StudioTextSecondary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourceVideoCard(
    state: StudioUiState,
    onPickVideo: () -> Unit,
) {
    StudioCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Source Video",
                style = MaterialTheme.typography.titleMedium,
                color = StudioTextPrimary,
            )
            if (state.probe != null) {
                StatusPill(
                    text = if (state.probe.isPortrait) "Portrait" else "Landscape",
                    containerColor = StudioCyanDim,
                    contentColor = StudioCyan,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
            onClick = onPickVideo,
            enabled = !state.isRunning && !state.isImporting,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, if (state.probe == null) StudioCyan else StudioBorder),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = if (state.probe == null) StudioCyanDim.copy(alpha = 0.45f) else StudioSurfaceElevated,
                contentColor = if (state.probe == null) StudioCyan else StudioTextPrimary,
            ),
            contentPadding = PaddingValues(vertical = 12.dp, horizontal = 16.dp),
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_folder_open),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (state.probe == null) "Pick MP4 Video" else "Replace MP4 Video",
                fontWeight = FontWeight.SemiBold,
            )
        }

        if (state.importError != null) {
            Spacer(modifier = Modifier.height(10.dp))
            InlineBanner(
                text = state.importError,
                containerColor = StudioCoralDim,
                accentColor = StudioCoral,
                iconRes = R.drawable.ic_warning,
            )
        }

        val probe = state.probe
        if (probe != null) {
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = state.sourceDisplayName ?: "video.mp4",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = StudioTextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (state.sanitizedBaseName != null) {
                Text(
                    text = "Export folder: Downloads/LocalHLS/${state.sanitizedBaseName}/",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MetaChip("${probe.displayWidth}×${probe.displayHeight}")
                MetaChip(StorageUtils.formatDuration(probe.durationMs))
                MetaChip(StorageUtils.formatBytes(probe.fileSizeBytes))
                MetaChip(String.format(Locale.US, "%.2f fps", probe.frameRate))
                MetaChip("${probe.videoCodec.uppercase(Locale.ROOT)} • ${probe.pixelFormat}")
                if (probe.rotationDegrees != 0) {
                    MetaChip("Rot ${probe.rotationDegrees}°")
                }
                if (probe.hasAudio) {
                    val khz = probe.audioSampleRate?.let { "${it / 1000.0}kHz" }.orEmpty()
                    val ch = probe.audioChannels?.let { "${it}ch" }.orEmpty()
                    StatusPill(
                        text = "Audio: ${(probe.audioCodec ?: "yes").uppercase(Locale.ROOT)} $khz $ch".trim(),
                        containerColor = StudioEmeraldDim,
                        contentColor = StudioEmerald,
                    )
                } else {
                    StatusPill(
                        text = "No Audio Track",
                        containerColor = StudioAmberDim,
                        contentColor = StudioAmber,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = StudioBorder)
            Spacer(modifier = Modifier.height(8.dp))

            val estText = "Recommended free space (3×): ${StorageUtils.formatBytes(probe.recommendedDiskBytes)} • Free: ${StorageUtils.formatBytes(state.freeStorageBytes)}"
            if (state.hasEnoughRecommendedSpace) {
                Text(
                    text = estText,
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioEmerald,
                )
            } else {
                InlineBanner(
                    text = "Low storage warning! $estText",
                    containerColor = StudioAmberDim,
                    accentColor = StudioAmber,
                    iconRes = R.drawable.ic_warning,
                )
            }

            if (state.stagedInputPath == null && !state.isRunning) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Temp copy was cleaned after the previous run. Pick the MP4 again to re-convert.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioAmber,
                )
            }
        }
    }
}

@Composable
private fun PipelineStatusCard(state: StudioUiState) {
    val isImporting = state.isImporting
    val live = state.liveJob

    val accent = when {
        isImporting -> StudioCyan
        live.status == JobStatus.RUNNING -> StudioCyan
        live.status == JobStatus.COMPLETED -> StudioEmerald
        live.status == JobStatus.CANCELLED -> StudioAmber
        live.status == JobStatus.FAILED -> StudioCoral
        else -> StudioCyan
    }

    StudioCard(borderColor = accent.copy(alpha = 0.55f)) {
        val title = if (isImporting) "Importing video..." else live.stageLabel
        val detail = if (isImporting) state.importStatusText else live.detailLabel
        val overallProgress = if (isImporting) state.importProgress else live.overallProgress

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                if (live.status == JobStatus.COMPLETED && !isImporting) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_check_circle),
                        contentDescription = null,
                        tint = StudioEmerald,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                } else if (live.status == JobStatus.FAILED && !isImporting) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_warning),
                        contentDescription = null,
                        tint = StudioCoral,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "${(overallProgress * 100f).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = StudioTextPrimary,
            )
        }

        if (detail.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (isImporting && overallProgress <= 0f) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = accent,
                trackColor = StudioSurfaceElevated,
            )
        } else {
            LinearProgressIndicator(
                progress = { overallProgress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = accent,
                trackColor = StudioSurfaceElevated,
            )
        }

        if (!isImporting && live.status == JobStatus.RUNNING) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Step ${(live.stepProgress * 100f).toInt()}%" +
                        (live.speedLabel?.let { " • $it" } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextSecondary,
                )
                Text(
                    text = "Elapsed ${StorageUtils.formatDuration(live.elapsedMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextMuted,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { live.stepProgress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = StudioCyan.copy(alpha = 0.65f),
                trackColor = StudioSurfaceElevated,
            )
        }

        if (!isImporting && live.status == JobStatus.COMPLETED && live.exportedFiles.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = StudioBorder)
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                live.exportedFiles.forEach { file ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = file.fileName,
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = StorageUtils.formatBytes(file.sizeBytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioEmerald,
                        )
                    }
                }
            }
            Text(
                text = "Finished in ${StorageUtils.formatDuration(live.elapsedMs)} • Temp cache cleaned",
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextMuted,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun Mp4OutputsCard(
    state: StudioUiState,
    onToggleQuality: (QualityPreset) -> Unit,
) {
    val probe = state.probe
    StudioCard {
        Text(
            text = "Step A • Standalone MP4 Outputs",
            style = MaterialTheme.typography.titleMedium,
            color = StudioTextPrimary,
        )
        Text(
            text = "Constrained CRF libx264, yuv420p, +faststart, even aspect-ratio scaling",
            style = MaterialTheme.typography.bodySmall,
            color = StudioTextSecondary,
            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            QualityPreset.entries.forEach { quality ->
                val upscaleBlocked = probe != null && FfmpegCommandBuilder.isUpscaleBlocked(probe, quality)
                val isStreamCopy720 = quality == QualityPreset.P720 &&
                    probe != null &&
                    FfmpegCommandBuilder.canStreamCopy720p(probe, state.forceAlignedKeyframes720p)
                val checked = quality in state.mp4Qualities && !upscaleBlocked

                val subtitle = when {
                    upscaleBlocked -> "Skipped to prevent upscaling (source ${probe?.shortEdge}p)"
                    isStreamCopy720 -> "Stream copy (-c copy) • Instant, zero quality loss"
                    else -> "CRF ${quality.crf} • max ${quality.maxRateKbps}k • buf ${quality.bufSizeKbps}k • AAC ${quality.audioBitrateKbps}k"
                }

                Surface(
                    color = if (checked) StudioSurfaceElevated else StudioBackground.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (checked) StudioCyan.copy(alpha = 0.45f) else StudioBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !state.isRunning && !upscaleBlocked) {
                            onToggleQuality(quality)
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { onToggleQuality(quality) },
                            enabled = !state.isRunning && !upscaleBlocked,
                            colors = CheckboxDefaults.colors(
                                checkedColor = StudioCyan,
                                checkmarkColor = StudioCyanText,
                                uncheckedColor = StudioTextMuted,
                            ),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = quality.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (upscaleBlocked) StudioTextMuted else StudioTextPrimary,
                                )
                                if (isStreamCopy720) {
                                    StatusPill("Stream Copy", StudioEmeraldDim, StudioEmerald)
                                } else if (quality == QualityPreset.P720 && probe != null) {
                                    StatusPill("Re-encode", StudioAmberDim, StudioAmber)
                                } else if (upscaleBlocked) {
                                    StatusPill("No Upscale", StudioSurfaceElevated, StudioTextMuted)
                                }
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (upscaleBlocked) StudioTextMuted else StudioTextSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HlsPackageCard(
    state: StudioUiState,
    onToggleExportHls: (Boolean) -> Unit,
    onToggleHlsQuality: (QualityPreset) -> Unit,
) {
    val probe = state.probe
    StudioCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Steps B–C • Export HLS Zip",
                    style = MaterialTheme.typography.titleMedium,
                    color = StudioTextPrimary,
                )
                Text(
                    text = "Zero re-encode slice + master.m3u8 + flat uncompressed zip",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextSecondary,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = state.exportHlsZip,
                onCheckedChange = onToggleExportHls,
                enabled = !state.isRunning,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = StudioCyanText,
                    checkedTrackColor = StudioCyan,
                    uncheckedTrackColor = StudioSurfaceElevated,
                    uncheckedBorderColor = StudioBorder,
                ),
            )
        }

        AnimatedVisibility(visible = state.exportHlsZip) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                Text(
                    text = "Renditions in master.m3u8",
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioTextSecondary,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QualityPreset.entries.forEach { quality ->
                        val upscaleBlocked = probe != null && FfmpegCommandBuilder.isUpscaleBlocked(probe, quality)
                        val selected = quality in state.hlsQualities && !upscaleBlocked
                        FilterChip(
                            selected = selected,
                            onClick = { onToggleHlsQuality(quality) },
                            enabled = !state.isRunning && !upscaleBlocked,
                            label = { Text(quality.label, fontWeight = FontWeight.Medium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudioCyanDim,
                                selectedLabelColor = StudioCyan,
                                containerColor = StudioSurfaceElevated,
                                labelColor = StudioTextSecondary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = !state.isRunning && !upscaleBlocked,
                                selected = selected,
                                borderColor = StudioBorder,
                                selectedBorderColor = StudioCyan,
                            ),
                        )
                    }
                }
                if (state.hlsOnlyQualities.isNotEmpty()) {
                    val labels = state.hlsOnlyQualities.joinToString(", ") { it.label }
                    Text(
                        text = "$labels will be encoded once in Step A, sliced into HLS, and omitted from standalone MP4 exports.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioCyan,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EncodingSettingsCard(
    state: StudioUiState,
    onSelectPreset: (EncodePreset) -> Unit,
    onSelectSegmentDuration: (SegmentDuration) -> Unit,
    onToggleForceAligned720p: (Boolean) -> Unit,
) {
    StudioCard {
        Text(
            text = "Encoding Settings",
            style = MaterialTheme.typography.titleMedium,
            color = StudioTextPrimary,
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "x264 Preset (speed vs compression)",
            style = MaterialTheme.typography.labelMedium,
            color = StudioTextSecondary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EncodePreset.entries.forEach { preset ->
                val selected = state.encodePreset == preset
                FilterChip(
                    selected = selected,
                    onClick = { onSelectPreset(preset) },
                    enabled = !state.isRunning,
                    label = { Text(preset.displayLabel) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudioCyanDim,
                        selectedLabelColor = StudioCyan,
                        containerColor = StudioSurfaceElevated,
                        labelColor = StudioTextSecondary,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = !state.isRunning,
                        selected = selected,
                        borderColor = StudioBorder,
                        selectedBorderColor = StudioCyan,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "HLS Segment Duration",
            style = MaterialTheme.typography.labelMedium,
            color = StudioTextSecondary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SegmentDuration.entries.forEach { seg ->
                val selected = state.segmentDuration == seg
                FilterChip(
                    selected = selected,
                    onClick = { onSelectSegmentDuration(seg) },
                    enabled = !state.isRunning,
                    label = { Text(seg.displayLabel) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudioCyanDim,
                        selectedLabelColor = StudioCyan,
                        containerColor = StudioSurfaceElevated,
                        labelColor = StudioTextSecondary,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = !state.isRunning,
                        selected = selected,
                        borderColor = StudioBorder,
                        selectedBorderColor = StudioCyan,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = StudioBorder)
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Force aligned keyframes on 720p",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = StudioTextPrimary,
                )
                Text(
                    text = "Off by default for instant stream copy. Enable to re-encode 720p with 2s GOP for seamless ABR switching.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextSecondary,
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Switch(
                checked = state.forceAlignedKeyframes720p,
                onCheckedChange = onToggleForceAligned720p,
                enabled = !state.isRunning,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = StudioCyanText,
                    checkedTrackColor = StudioAmber,
                    uncheckedTrackColor = StudioSurfaceElevated,
                    uncheckedBorderColor = StudioBorder,
                ),
            )
        }
    }
}

@Composable
private fun FfmpegLogViewerCard(
    logLines: List<String>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onCopyLogs: () -> Unit,
) {
    StudioCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleExpanded() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "FFmpeg Log Viewer",
                    style = MaterialTheme.typography.titleMedium,
                    color = StudioTextPrimary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                MetaChip("${logLines.size} lines")
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (expanded && logLines.isNotEmpty()) {
                    IconButton(onClick = onCopyLogs, modifier = Modifier.size(32.dp)) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_copy),
                            contentDescription = "Copy logs",
                            tint = StudioTextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Icon(
                    painter = painterResource(id = R.drawable.ic_expand_more),
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = StudioTextSecondary,
                    modifier = Modifier
                        .size(22.dp)
                        .rotate(if (expanded) 180f else 0f),
                )
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(),
            exit = shrinkVertically(),
        ) {
            val hScroll = rememberScrollState()
            val vScroll = rememberScrollState()
            LaunchedEffect(logLines.size) {
                if (logLines.isNotEmpty()) {
                    vScroll.animateScrollTo(vScroll.maxValue)
                }
            }

            Surface(
                color = Color(0xFF080B10),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .heightIn(min = 100.dp, max = 240.dp),
            ) {
                if (logLines.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = "FFmpeg output will appear here once conversion starts...",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextMuted,
                        )
                    }
                } else {
                    Text(
                        text = logLines.joinToString("\n"),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        color = Color(0xFFB7C4D3),
                        modifier = Modifier
                            .verticalScroll(vScroll)
                            .horizontalScroll(hScroll)
                            .padding(10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioBottomActionBar(
    state: StudioUiState,
    onConvertClick: () -> Unit,
    onCancelClick: () -> Unit,
    onClearCacheClick: () -> Unit,
) {
    Surface(
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (state.isRunning) {
                Button(
                    onClick = onCancelClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioCoral,
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_stop),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Cancel Conversion", fontWeight = FontWeight.Bold)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = onClearCacheClick,
                        enabled = !state.isImporting,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StudioBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = StudioTextSecondary,
                        ),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_delete),
                            contentDescription = "Clear temp cache",
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear Cache")
                    }

                    Button(
                        onClick = onConvertClick,
                        enabled = state.canConvert,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioCyan,
                            contentColor = StudioCyanText,
                            disabledContainerColor = StudioSurfaceElevated,
                            disabledContentColor = StudioTextMuted,
                        ),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_play),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Convert", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioCard(
    borderColor: Color = StudioBorder,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = StudioSurface),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            content()
        }
    }
}

@Composable
private fun MetaChip(text: String) {
    Surface(
        color = StudioSurfaceElevated,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, StudioBorder),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = StudioTextSecondary,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(999.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun InlineBanner(
    text: String,
    containerColor: Color,
    accentColor: Color,
    iconRes: Int,
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = accentColor,
            )
        }
    }
}
