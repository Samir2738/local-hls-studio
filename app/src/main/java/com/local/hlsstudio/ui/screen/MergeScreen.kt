package com.local.hlsstudio.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.local.hlsstudio.R
import com.local.hlsstudio.media.StorageUtils
import com.local.hlsstudio.ui.StudioUiState
import com.local.hlsstudio.ui.UiMergeClip
import com.local.hlsstudio.ui.theme.StudioTheme
import com.local.hlsstudio.ui.theme.TabularNumberStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MergeScreen(
    state: StudioUiState,
    onAddClips: () -> Unit,
    onMoveClip: (index: Int, delta: Int) -> Unit,
    onRemoveClip: (id: String) -> Unit,
    onClearClips: () -> Unit,
    onOutputIdChanged: (String) -> Unit,
    onMergeSaveOnly: () -> Unit,
    onMergeAndConvert: () -> Unit,
) {
    val c = StudioTheme.colors
    val clips = state.mergeClips
    val compat = state.mergeCompatibility
    val estimate = state.mergeEstimatedSize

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
            // Header / Empty drop zone
            if (clips.isEmpty() && !state.isAddingMergeClips) {
                MergeEmptyDropZone(
                    enabled = !state.isRunning,
                    onAddClick = onAddClips,
                )
            } else {
                StudioCard(contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Clip Timeline (${clips.size})",
                                style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                                color = c.textPrimary,
                            )
                            Text(
                                text = "Order clips top to bottom using the arrows",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                            )
                        }
                        if (clips.isNotEmpty()) {
                            IconButton(
                                onClick = onClearClips,
                                enabled = !state.isRunning && !state.isAddingMergeClips,
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_delete),
                                    contentDescription = "Clear all clips",
                                    tint = c.danger,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }

                    if (state.isAddingMergeClips) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = c.primary,
                            trackColor = c.elevated,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = state.mergeImportStatusText.ifBlank { "Adding video clips..." },
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary,
                        )
                    }

                    if (clips.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            clips.forEachIndexed { index, clip ->
                                MergeClipRow(
                                    index = index,
                                    totalCount = clips.size,
                                    clip = clip,
                                    enabled = !state.isRunning && !state.isAddingMergeClips,
                                    onMoveUp = { onMoveClip(index, -1) },
                                    onMoveDown = { onMoveClip(index, 1) },
                                    onRemove = { onRemoveClip(clip.id) },
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    FilledTonalButton(
                        onClick = onAddClips,
                        enabled = !state.isRunning && !state.isAddingMergeClips,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = c.primaryContainer,
                            contentColor = c.primary,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_add),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Videos", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (state.mergeError != null) {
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
                        Text(state.mergeError, style = MaterialTheme.typography.bodySmall, color = c.danger)
                    }
                }
            }

            // Live Summary & Compatibility Card
            if (clips.isNotEmpty() && compat != null) {
                StudioCard(
                    borderColor = if (compat.canStreamCopy) c.teal.copy(alpha = 0.5f) else c.primary.copy(alpha = 0.45f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Merge Summary",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.textPrimary,
                        )
                        PillBadge(
                            text = if (compat.canStreamCopy) "Fast Join" else "Smart Match",
                            containerColor = if (compat.canStreamCopy) c.tealContainer else c.primaryContainer,
                            contentColor = if (compat.canStreamCopy) c.teal else c.primary,
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = compat.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = c.cardBorder)
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text("Total Duration", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                            Text(
                                text = StorageUtils.formatDuration(compat.totalDurationMs),
                                style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                                color = c.textPrimary,
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Output Size", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                            Text(
                                text = estimate?.formatCompact() ?: "—",
                                style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                                color = if (compat.canStreamCopy) c.teal else c.primary,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Resolution", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                            Text(
                                text = "${compat.targetWidth}×${compat.targetHeight}",
                                style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                                color = c.textPrimary,
                            )
                        }
                    }
                }

                // Output Name Card
                StudioCard {
                    Text("Save Merged As", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.mergeOutputIdInput,
                        onValueChange = onOutputIdChanged,
                        enabled = !state.isRunning,
                        singleLine = true,
                        label = { Text("Output name (e.g., course-part-1-2)") },
                        placeholder = { Text("merged-video") },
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
                        text = "Saves to: Downloads/LocalHLS/${state.effectiveMergeOutputId}/",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.teal,
                    )
                }

                // Action Buttons
                GradientPrimaryButton(
                    text = "Merge & Open in Studio",
                    iconRes = R.drawable.ic_merge,
                    enabled = state.canMerge,
                    onClick = onMergeAndConvert,
                )

                OutlinedButton(
                    onClick = onMergeSaveOnly,
                    enabled = state.canMerge,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (state.canMerge) c.teal else c.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Text(
                        text = "Merge & Save MP4 Only",
                        color = if (state.canMerge) c.teal else c.textMuted,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun MergeEmptyDropZone(
    enabled: Boolean,
    onAddClick: () -> Unit,
) {
    val c = StudioTheme.colors
    val dashColor = c.teal.copy(alpha = if (enabled) 0.65f else 0.3f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(c.card)
            .clickable(enabled = enabled, onClick = onAddClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(1.dp)) {
            drawRoundRect(
                color = dashColor,
                cornerRadius = CornerRadius(17.dp.toPx(), 17.dp.toPx()),
                style = Stroke(
                    width = 1.6.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 12f), 0f),
                ),
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 24.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(c.tealContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_merge),
                    contentDescription = null,
                    tint = c.teal,
                    modifier = Modifier.size(26.dp),
                )
            }
            Text(
                text = "Merge Multiple Videos",
                style = MaterialTheme.typography.titleLarge,
                color = c.textPrimary,
            )
            Text(
                text = "Combine 2 or more MP4 clips in order — then save as one MP4 or convert straight to HLS.",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            FilledTonalButton(
                onClick = onAddClick,
                enabled = enabled,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = c.tealContainer,
                    contentColor = c.teal,
                ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            ) {
                Icon(painter = painterResource(id = R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Select Videos", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MergeClipRow(
    index: Int,
    totalCount: Int,
    clip: UiMergeClip,
    enabled: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val c = StudioTheme.colors
    Surface(
        color = c.elevated,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, c.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.card),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = clip.thumbnail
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
                        modifier = Modifier.size(20.dp),
                    )
                }
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(3.dp),
                ) {
                    Text(
                        text = "#${index + 1}",
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = clip.displayName,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PillBadge(clip.probe.detectedTier.label, c.primaryContainer, c.primary)
                    PillBadge(StorageUtils.formatDuration(clip.probe.durationMs), c.card, c.textSecondary, tabular = true)
                    PillBadge(StorageUtils.formatBytes(clip.probe.fileSizeBytes), c.card, c.textSecondary, tabular = true)
                    if (!clip.probe.hasAudio) {
                        PillBadge("No Audio", c.warningContainer, c.warning)
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row {
                    IconButton(
                        onClick = onMoveUp,
                        enabled = enabled && index > 0,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_arrow_up),
                            contentDescription = "Move up",
                            tint = if (enabled && index > 0) c.textPrimary else c.textMuted.copy(alpha = 0.4f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = enabled && index < totalCount - 1,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_arrow_down),
                            contentDescription = "Move down",
                            tint = if (enabled && index < totalCount - 1) c.textPrimary else c.textMuted.copy(alpha = 0.4f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                IconButton(
                    onClick = onRemove,
                    enabled = enabled,
                    modifier = Modifier.size(26.dp),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_close),
                        contentDescription = "Remove clip",
                        tint = c.danger,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}
