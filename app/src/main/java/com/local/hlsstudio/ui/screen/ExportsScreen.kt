package com.local.hlsstudio.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.local.hlsstudio.R
import com.local.hlsstudio.data.model.ExportHistoryEntry
import com.local.hlsstudio.media.ShareHelper
import com.local.hlsstudio.media.StorageUtils
import com.local.hlsstudio.ui.StudioUiState
import com.local.hlsstudio.ui.theme.StudioTheme
import com.local.hlsstudio.ui.theme.TabularNumberStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ExportsScreen(
    state: StudioUiState,
    onClearTempCache: () -> Unit,
    onPreviewFile: (com.local.hlsstudio.data.model.ExportedFileInfo) -> Unit,
    onRemoveHistoryOnly: (ExportHistoryEntry) -> Unit,
    onDeleteFilesAndEntry: (ExportHistoryEntry) -> Unit,
) {
    val c = StudioTheme.colors
    val context = LocalContext.current

    var inspectedEntry by remember { mutableStateOf<ExportHistoryEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<ExportHistoryEntry?>(null) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Auto-hide Temporary Files card when no temporary storage is used
        if (state.cacheSizeBytes > 0L) {
            item {
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Temporary Files",
                                style = MaterialTheme.typography.titleMedium,
                                color = c.textPrimary,
                            )
                            Text(
                                text = "${StorageUtils.formatBytes(state.cacheSizeBytes)} used",
                                style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                                color = c.textSecondary,
                            )
                        }
                        FilledTonalButton(
                            onClick = onClearTempCache,
                            enabled = !state.isRunning && !state.isImporting,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = c.elevated,
                                contentColor = c.textPrimary,
                            ),
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_delete),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Clean Up")
                        }
                    }
                }
            }
        }

        if (state.history.isEmpty()) {
            item {
                StudioCard(
                    modifier = Modifier.padding(top = 12.dp),
                    contentPadding = PaddingValues(vertical = 44.dp, horizontal = 24.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(c.elevated),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_history),
                                contentDescription = null,
                                tint = c.textMuted,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        Text(
                            text = "No exports yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.textPrimary,
                        )
                        Text(
                            text = "Converted MP4 videos, merged clips, and streaming ZIP packages will appear here for easy preview and sharing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else {
            items(state.history, key = { it.id }) { entry ->
                val existingSet = state.verifiedExistingFiles[entry.id]
                val previewTarget = entry.files.firstOrNull { it.fileName.endsWith(".zip", ignoreCase = true) }
                    ?: entry.files.firstOrNull { it.fileName.endsWith(".mp4", ignoreCase = true) }
                val zipFile = previewTarget ?: entry.files.firstOrNull()
                val canPreview = previewTarget != null &&
                    (existingSet == null || previewTarget.fileName in existingSet)
                val formattedDate = remember(entry.createdAtEpochMs) {
                    SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.getDefault())
                        .format(Date(entry.createdAtEpochMs))
                }

                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.outputId,
                                style = MaterialTheme.typography.titleMedium,
                                color = c.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = formattedDate,
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                color = c.textMuted,
                            )
                        }
                        Text(
                            text = StorageUtils.formatBytes(entry.totalSizeBytes),
                            style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                            color = c.primary,
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (entry.hasHlsZip) {
                            PillBadge("HLS ZIP", c.tealContainer, c.teal)
                        }
                        entry.qualities.forEach { q ->
                            PillBadge(q, c.elevated, c.textSecondary)
                        }
                        if (existingSet != null && existingSet.isEmpty()) {
                            PillBadge("Files Moved/Deleted", c.warningContainer, c.warning)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = c.cardBorder)
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (previewTarget != null) {
                            FilledTonalButton(
                                onClick = { onPreviewFile(previewTarget) },
                                enabled = canPreview,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = c.tealContainer,
                                    contentColor = c.teal,
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_preview),
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Preview", maxLines = 1)
                            }
                        }

                        FilledTonalButton(
                            onClick = { zipFile?.let { ShareHelper.shareFile(context, it) } },
                            enabled = zipFile != null,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = c.primaryContainer,
                                contentColor = c.primary,
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_share),
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(if (entry.hasHlsZip) "Share" else "Share", maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = { inspectedEntry = entry },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, c.cardBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text("Files", color = c.textPrimary, maxLines = 1)
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        IconButton(onClick = { deleteTarget = entry }) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_delete),
                                contentDescription = "Delete ${entry.outputId}",
                                tint = c.danger,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }
    }
    }

    // View Files Bottom Sheet
    val viewed = inspectedEntry
    if (viewed != null) {
        ModalBottomSheet(
            onDismissRequest = { inspectedEntry = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = c.card,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "${viewed.outputId} • Files",
                    style = MaterialTheme.typography.titleLarge,
                    color = c.textPrimary,
                )
                Text(
                    text = viewed.outputFolder,
                    style = MaterialTheme.typography.labelSmall,
                    color = c.teal,
                )
                Spacer(modifier = Modifier.height(4.dp))
                viewed.files.forEach { file ->
                    val exists = state.verifiedExistingFiles[viewed.id]?.contains(file.fileName) ?: true
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.elevated)
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = file.fileName,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (exists) c.textPrimary else c.textMuted,
                            )
                            Text(
                                text = StorageUtils.formatBytes(file.sizeBytes) + if (!exists) " • Missing" else "",
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                color = if (exists) c.textSecondary else c.warning,
                            )
                        }
                        IconButton(
                            onClick = {
                                inspectedEntry = null
                                onPreviewFile(file)
                            },
                            enabled = exists,
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_preview),
                                contentDescription = "Preview ${file.fileName}",
                                tint = if (exists) c.teal else c.textMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = { ShareHelper.shareFile(context, file) },
                            enabled = exists,
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_share),
                                contentDescription = "Share ${file.fileName}",
                                tint = if (exists) c.primary else c.textMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    // Delete Entry / Files Confirmation Dialog
    val target = deleteTarget
    if (target != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = c.card,
            title = { Text("Delete ${target.outputId}?", color = c.textPrimary) },
            text = {
                Text(
                    "Remove just the history entry or also delete the exported MP4/ZIP files from Downloads?",
                    color = c.textSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        deleteTarget = null
                        onDeleteFilesAndEntry(target)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.danger, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text("Delete Files")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        deleteTarget = null
                        onRemoveHistoryOnly(target)
                    }) {
                        Text("Entry Only", color = c.textPrimary)
                    }
                    TextButton(onClick = { deleteTarget = null }) {
                        Text("Cancel", color = c.textSecondary)
                    }
                }
            },
        )
    }
}
