package com.local.hlsstudio.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.hlsstudio.R
import com.local.hlsstudio.data.model.JobStatus
import com.local.hlsstudio.data.model.PipelineStage
import com.local.hlsstudio.media.ShareHelper
import com.local.hlsstudio.media.StorageUtils
import com.local.hlsstudio.ui.StudioUiState
import com.local.hlsstudio.ui.theme.StudioTheme
import com.local.hlsstudio.ui.theme.TabularNumberStyle

@Composable
fun ConversionProgressView(
    state: StudioUiState,
    onToggleLogExpanded: () -> Unit,
    onRequestCancel: () -> Unit,
    onDoneNewVideo: () -> Unit,
    onOpenExports: () -> Unit,
) {
    val live = state.liveJob
    val scrollState = rememberScrollState()

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (live.status) {
                JobStatus.COMPLETED -> CompletionSummaryCard(
                    state = state,
                    onDoneNewVideo = onDoneNewVideo,
                    onOpenExports = onOpenExports,
                )

                JobStatus.CANCELLED, JobStatus.FAILED -> TerminalErrorCard(
                    state = state,
                    onDoneNewVideo = onDoneNewVideo,
                )

                else -> ActiveConversionCard(
                    state = state,
                    onRequestCancel = onRequestCancel,
                )
            }

            FfmpegConsoleDrawer(
                logLines = live.logLines,
                expanded = state.logExpanded,
                onToggleExpanded = onToggleLogExpanded,
                collapsedLabel = "Technical Details",
            )

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ActiveConversionCard(
    state: StudioUiState,
    onRequestCancel: () -> Unit,
) {
    val c = StudioTheme.colors
    val live = state.liveJob
    val percent = (live.overallProgress * 100f).toInt().coerceIn(0, 100)

    StudioCard(borderColor = c.primary.copy(alpha = 0.55f)) {
        // Header with thumbnail, Output ID, circular progress ring
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(54.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.elevated),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = state.thumbnail
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_video_file),
                        contentDescription = null,
                        tint = c.textMuted,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = live.outputId ?: state.effectiveOutputId,
                    style = MaterialTheme.typography.titleMedium,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = live.stageLabel.ifBlank { "Starting..." },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Elapsed ${StorageUtils.formatDurationHuman(live.elapsedMs)}" +
                        (live.etaMs?.let { " • ~${StorageUtils.formatDurationHuman(it)} left" } ?: " • Estimating time left..."),
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                    color = c.textSecondary,
                )
            }

            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(56.dp)) {
                CircularProgressIndicator(
                    progress = { live.overallProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxSize(),
                    color = c.primary,
                    trackColor = c.elevated,
                    strokeWidth = 5.dp,
                )
                Text(
                    text = "$percent%",
                    style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = c.cardBorder)
        Spacer(modifier = Modifier.height(14.dp))

        // 4-Stage Vertical Stepper
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val stages = PipelineStage.entries
            stages.forEachIndexed { index, stage ->
                val isDone = stage in live.completedStages
                val isActive = !isDone && live.activeStage == stage
                val subLabel = live.stageSubLabels[stage].orEmpty()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(28.dp),
                    ) {
                        when {
                            isDone -> Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(c.successContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_check_circle),
                                    contentDescription = "Done",
                                    tint = c.success,
                                    modifier = Modifier.size(16.dp),
                                )
                            }

                            isActive -> Box(
                                modifier = Modifier.size(22.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = c.primary,
                                    trackColor = c.elevated,
                                    strokeWidth = 2.4.dp,
                                )
                            }

                            else -> Box(
                                modifier = Modifier
                                    .size(22.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(c.cardBorder),
                                )
                            }
                        }

                        if (index < stages.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(26.dp)
                                    .background(if (isDone) c.success.copy(alpha = 0.5f) else c.cardBorder),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(bottom = if (index < stages.lastIndex) 14.dp else 2.dp),
                    ) {
                        Text(
                            text = stage.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            color = when {
                                isDone -> c.success
                                isActive -> c.textPrimary
                                else -> c.textMuted
                            },
                        )
                        if (subLabel.isNotBlank()) {
                            Text(
                                text = subLabel,
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                color = if (isActive) c.textSecondary else c.textMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        OutlinedButton(
            onClick = onRequestCancel,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, c.danger),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = c.dangerContainer.copy(alpha = 0.35f),
                contentColor = c.danger,
            ),
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_stop),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Cancel Conversion", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun CompletionSummaryCard(
    state: StudioUiState,
    onDoneNewVideo: () -> Unit,
    onOpenExports: () -> Unit,
) {
    val c = StudioTheme.colors
    val live = state.liveJob
    val context = LocalContext.current

    StudioCard(borderColor = c.success.copy(alpha = 0.55f)) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(c.successContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_check_circle),
                    contentDescription = "Success",
                    tint = c.success,
                    modifier = Modifier.size(34.dp),
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Conversion Complete",
                style = MaterialTheme.typography.titleLarge,
                color = c.textPrimary,
            )
            Text(
                text = "Completed in ${StorageUtils.formatDurationHuman(live.elapsedMs)} • Temporary files cleaned",
                style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                color = c.textSecondary,
                modifier = Modifier.padding(top = 2.dp),
            )
            live.outputFolderLabel?.let { folder ->
                Text(
                    text = folder,
                    style = MaterialTheme.typography.labelSmall,
                    color = c.teal,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        if (live.exportedFiles.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = c.cardBorder)
            Spacer(modifier = Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                live.exportedFiles.forEach { file ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.elevated)
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(
                                id = if (file.fileName.endsWith(".zip")) R.drawable.ic_zip else R.drawable.ic_video_file,
                            ),
                            contentDescription = null,
                            tint = if (file.fileName.endsWith(".zip")) c.teal else c.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = file.fileName,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = c.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = StorageUtils.formatBytes(file.sizeBytes),
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                color = c.textSecondary,
                            )
                        }
                        IconButton(onClick = { ShareHelper.shareFile(context, file) }) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_share),
                                contentDescription = "Share ${file.fileName}",
                                tint = c.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onOpenExports,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, c.cardBorder),
            ) {
                Text("Open Exports", color = c.textPrimary, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = onDoneNewVideo,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
            ) {
                Text("Done / New Video", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun TerminalErrorCard(
    state: StudioUiState,
    onDoneNewVideo: () -> Unit,
) {
    val c = StudioTheme.colors
    val live = state.liveJob
    val isCancelled = live.status == JobStatus.CANCELLED
    val accent = if (isCancelled) c.warning else c.danger
    val bg = if (isCancelled) c.warningContainer else c.dangerContainer

    StudioCard(borderColor = accent.copy(alpha = 0.55f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(bg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(id = if (isCancelled) R.drawable.ic_stop else R.drawable.ic_warning),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isCancelled) "Conversion Cancelled" else "Conversion Failed",
                    style = MaterialTheme.typography.titleMedium,
                    color = accent,
                )
                Text(
                    text = live.detailLabel.ifBlank { "Temporary files were cleaned up." },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Button(
            onClick = onDoneNewVideo,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
        ) {
            Text("Back to Studio", fontWeight = FontWeight.SemiBold)
        }
    }
}
