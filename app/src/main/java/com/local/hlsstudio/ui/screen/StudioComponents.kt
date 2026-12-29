package com.local.hlsstudio.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import com.local.hlsstudio.BuildConfig
import com.local.hlsstudio.R
import com.local.hlsstudio.data.model.EncodePreset
import com.local.hlsstudio.data.model.EncoderEngine
import com.local.hlsstudio.data.model.HlsAudioMode
import com.local.hlsstudio.data.model.SegmentDuration
import com.local.hlsstudio.ui.StudioUiState
import com.local.hlsstudio.ui.theme.StudioTheme
import com.local.hlsstudio.ui.theme.TabularNumberStyle

private const val PRIVACY_POLICY_URL =
    "https://github.com/Samir2738/local-hls-studio/blob/main/PRIVACY_POLICY.md"
private const val SOURCE_REPO_URL =
    "https://github.com/Samir2738/local-hls-studio"

@Composable
fun StudioCard(
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = StudioTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = c.card,
        border = BorderStroke(1.dp, borderColor ?: c.cardBorder),
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun PillBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    tabular: Boolean = false,
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(999.dp),
    ) {
        Text(
            text = text,
            style = if (tabular) {
                MaterialTheme.typography.labelSmall.merge(TabularNumberStyle)
            } else {
                MaterialTheme.typography.labelSmall
            },
            color = contentColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun DashedVideoDropZone(
    enabled: Boolean,
    onBrowseClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    val dashColor = c.primary.copy(alpha = if (enabled) 0.65f else 0.3f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(164.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.card)
            .clickable(enabled = enabled, onClick = onBrowseClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(1.dp)) {
            drawRoundRect(
                color = dashColor,
                cornerRadius = CornerRadius(15.dp.toPx(), 15.dp.toPx()),
                style = Stroke(
                    width = 1.6.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 12f), 0f),
                ),
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 20.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(c.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_upload_video),
                    contentDescription = null,
                    tint = c.primary,
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                text = "Select Video",
                style = MaterialTheme.typography.titleMedium,
                color = c.textPrimary,
            )
            Text(
                text = "Choose an MP4 video from your device",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
            )
            Spacer(modifier = Modifier.height(2.dp))
            FilledTonalButton(
                onClick = onBrowseClick,
                enabled = enabled,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = c.primaryContainer,
                    contentColor = c.primary,
                ),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
            ) {
                Text("Choose Video", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun FfmpegConsoleDrawer(
    logLines: List<String>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    collapsedLabel: String = "Technical Details",
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    val context = LocalContext.current

    StudioCard(modifier = modifier, contentPadding = PaddingValues(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleExpanded() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (expanded) "Technical Details" else collapsedLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = c.textPrimary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                PillBadge(
                    text = "${logLines.size}",
                    containerColor = c.elevated,
                    contentColor = c.textSecondary,
                    tabular = true,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (expanded && logLines.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Technical Details", logLines.joinToString("\n")))
                            Toast.makeText(context, "Copied ${logLines.size} lines", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_copy),
                            contentDescription = "Copy details",
                            tint = c.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Icon(
                    painter = painterResource(id = R.drawable.ic_expand_more),
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = c.textSecondary,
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
            val vScroll = rememberScrollState()
            val hScroll = rememberScrollState()
            LaunchedEffect(logLines.size) {
                if (logLines.isNotEmpty()) vScroll.animateScrollTo(vScroll.maxValue)
            }
            Surface(
                color = c.consoleBg,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, c.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .heightIn(min = 110.dp, max = 230.dp),
            ) {
                if (logLines.isEmpty()) {
                    Box(modifier = Modifier.padding(14.dp), contentAlignment = Alignment.CenterStart) {
                        Text(
                            text = "Detailed processing logs will appear here while converting...",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = c.textMuted,
                        )
                    }
                } else {
                    Text(
                        text = logLines.joinToString("\n"),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        lineHeight = 14.5.sp,
                        color = c.consoleText,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EncodingSettingsBottomSheet(
    state: StudioUiState,
    onDismiss: () -> Unit,
    onSelectPreset: (EncodePreset) -> Unit,
    onSelectEncoderEngine: (EncoderEngine) -> Unit,
    onSelectSegmentDuration: (SegmentDuration) -> Unit,
    onSelectAudioMode: (HlsAudioMode) -> Unit,
    onToggleZeroPad: (Boolean) -> Unit,
    onToggleForceAlignedOnSource: (Boolean) -> Unit,
) {
    val c = StudioTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.card,
        contentColor = c.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Advanced Settings",
                    style = MaterialTheme.typography.titleLarge,
                    color = c.textPrimary,
                )
                TextButton(onClick = onDismiss) {
                    Text("Done", color = c.primary, fontWeight = FontWeight.SemiBold)
                }
            }

            // Conversion Speed
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (state.encoderEngine == EncoderEngine.HARDWARE) {
                        "Conversion Speed (Fallback)"
                    } else {
                        "Conversion Speed"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = c.textPrimary,
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    EncodePreset.entries.forEachIndexed { idx, preset ->
                        SegmentedButton(
                            selected = state.encodePreset == preset,
                            onClick = { onSelectPreset(preset) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = EncodePreset.entries.size,
                            ),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = c.primaryContainer,
                                activeContentColor = c.primary,
                                inactiveContainerColor = c.elevated,
                                inactiveContentColor = c.textSecondary,
                                activeBorderColor = c.primary,
                                inactiveBorderColor = c.cardBorder,
                            ),
                        ) {
                            Text(preset.displayLabel, maxLines = 1, fontSize = 12.sp)
                        }
                    }
                }
                Text(
                    text = state.encodePreset.helperText,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }

            // Encoder Mode
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Encoder Mode", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                EncoderEngine.entries.forEach { engine ->
                    val selected = state.encoderEngine == engine
                    Surface(
                        color = if (selected) c.primaryContainer else c.elevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (selected) c.primary else c.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectEncoderEngine(engine) },
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                text = engine.displayLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) c.primary else c.textPrimary,
                            )
                            Text(
                                text = engine.helperText,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                            )
                        }
                    }
                }
            }

            // Streaming Clip Length
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Streaming Clip Length", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentDuration.entries.forEachIndexed { idx, seg ->
                        SegmentedButton(
                            selected = state.segmentDuration == seg,
                            onClick = { onSelectSegmentDuration(seg) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = SegmentDuration.entries.size,
                            ),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = c.tealContainer,
                                activeContentColor = c.teal,
                                inactiveContainerColor = c.elevated,
                                inactiveContentColor = c.textSecondary,
                                activeBorderColor = c.teal,
                                inactiveBorderColor = c.cardBorder,
                            ),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(seg.displayLabel, style = TabularNumberStyle, maxLines = 1)
                                if (seg == SegmentDuration.SIX) {
                                    Text(
                                        text = "Recommended",
                                        fontSize = 9.sp,
                                        lineHeight = 10.sp,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
                Text(
                    text = "6s (Recommended) balances smooth quality switching and fewer files.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }

            // Audio Packaging
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Audio Packaging", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                HlsAudioMode.entries.forEach { mode ->
                    val selected = state.audioMode == mode
                    Surface(
                        color = if (selected) c.tealContainer else c.elevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (selected) c.teal else c.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectAudioMode(mode) },
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                text = mode.displayLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) c.teal else c.textPrimary,
                            )
                            Text(
                                text = if (mode == HlsAudioMode.MUXED) {
                                    "Keeps audio and video together in each stream for simpler hosting and faster loading."
                                } else {
                                    "Saves audio once as playlist-1.m3u8; video qualities start at playlist-2.m3u8."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = c.cardBorder)

            // Segment Naming Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Segment Naming",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = c.textPrimary,
                    )
                    Text(
                        text = if (state.zeroPadSegments) {
                            "Zero-padded (001, 002) — stays sorted in file managers"
                        } else {
                            "Simple (1, 2) — shorter segment filenames"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = state.zeroPadSegments,
                    onCheckedChange = onToggleZeroPad,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = c.onPrimary,
                        checkedTrackColor = c.teal,
                        uncheckedTrackColor = c.elevated,
                        uncheckedBorderColor = c.cardBorder,
                    ),
                )
            }

            // Seamless Quality Switching Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Seamless Quality Switching",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = c.textPrimary,
                    )
                    Text(
                        text = "Re-encodes original quality for smoother streaming transitions (slower).",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = state.forceAlignedKeyframesOnSource,
                    onCheckedChange = onToggleForceAlignedOnSource,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = c.onPrimary,
                        checkedTrackColor = c.warning,
                        uncheckedTrackColor = c.elevated,
                        uncheckedBorderColor = c.cardBorder,
                    ),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutBottomSheet(
    onDismiss: () -> Unit,
) {
    val c = StudioTheme.colors
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun openExternalUrl(url: String) {
        val opened = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }.isSuccess
        if (!opened) {
            Toast.makeText(context, "No browser app found to open link.", Toast.LENGTH_SHORT).show()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.card,
        contentColor = c.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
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
                        style = MaterialTheme.typography.titleLarge,
                        color = c.textPrimary,
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Close", color = c.primary, fontWeight = FontWeight.SemiBold)
                }
            }

            Text(
                text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                color = c.textSecondary,
            )

            Text(
                text = "Convert MP4 videos into multiple quality files and adaptive streaming ZIP packages 100% locally on your device. No internet access, no accounts, and no tracking.",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
            )

            HorizontalDivider(color = c.cardBorder)

            // Privacy Policy & Source links
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AboutLinkRow(
                    title = "Privacy Policy",
                    subtitle = "100% offline processing — no data collected or shared",
                    onClick = { openExternalUrl(PRIVACY_POLICY_URL) },
                )
                AboutLinkRow(
                    title = "Source Code & Support",
                    subtitle = "github.com/Samir2738/local-hls-studio",
                    onClick = { openExternalUrl(SOURCE_REPO_URL) },
                )
            }

            HorizontalDivider(color = c.cardBorder)

            // Open-Source Licenses
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Open-Source Licenses",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.textPrimary,
                )
                LicenseItem(
                    name = "FFmpeg / FFmpegKit (ffmpeg-kit-min-gpl 3.0.1)",
                    license = "GPL-3.0 / LGPL-3.0 • Video & audio processing engine (com.antonkarpenko:ffmpeg-kit-min-gpl)",
                )
                LicenseItem(
                    name = "x264",
                    license = "GPL-2.0+ • Software H.264 video encoder bundled inside ffmpeg-kit-min-gpl",
                )
                LicenseItem(
                    name = "AndroidX Media3 ExoPlayer (HLS & UI 1.11.2)",
                    license = "Apache License 2.0 • Built-in offline HLS & MP4 preview player",
                )
                LicenseItem(
                    name = "AndroidX Jetpack Compose, Material 3, DataStore, Lifecycle & Core",
                    license = "Apache License 2.0",
                )
                LicenseItem(
                    name = "Kotlin & Kotlin Coroutines",
                    license = "Apache License 2.0",
                )
            }
        }
    }
}

@Composable
private fun AboutLinkRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val c = StudioTheme.colors
    Surface(
        color = c.elevated,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, c.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textPrimary,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
            Icon(
                painter = painterResource(id = R.drawable.ic_chevron_right),
                contentDescription = "Open $title",
                tint = c.textMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun LicenseItem(name: String, license: String) {
    val c = StudioTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.elevated)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = c.textPrimary,
        )
        Text(
            text = license,
            style = MaterialTheme.typography.labelSmall,
            color = c.textSecondary,
        )
    }
}

@Composable
fun GradientPrimaryButton(
    text: String,
    iconRes: Int,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tealVariant: Boolean = false,
) {
    val c = StudioTheme.colors
    val gradient = if (tealVariant) {
        Brush.horizontalGradient(listOf(c.teal, Color(0xFF0EA5E9)))
    } else {
        Brush.horizontalGradient(listOf(c.primary, c.primaryAccent))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(14.dp))
            .then(
                if (enabled) {
                    Modifier.background(gradient)
                } else {
                    Modifier.background(c.elevated)
                },
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 16.dp),
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = if (enabled) Color.White else c.textMuted,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                color = if (enabled) Color.White else c.textMuted,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun RewardedUnlockDialog(
    isLiveAdSdkConnected: Boolean,
    statusLabel: String,
    onRewardEarned: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = StudioTheme.colors
    var simulatingAd by remember { mutableStateOf(false) }
    var adProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(simulatingAd) {
        if (!simulatingAd) return@LaunchedEffect
        val totalMs = 2400L
        val stepMs = 40L
        var elapsed = 0L
        while (elapsed < totalMs) {
            delay(stepMs)
            elapsed += stepMs
            adProgress = (elapsed.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
        }
        simulatingAd = false
        onRewardEarned()
    }

    AlertDialog(
        onDismissRequest = { if (!simulatingAd) onDismiss() },
        containerColor = c.card,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(c.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_lock_open),
                        contentDescription = null,
                        tint = c.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text("Unlock HD+ Quality", color = c.textPrimary)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Watch 1 short rewarded ad to unlock 720p HD, 1080p Full HD, 2K, and 4K for your next conversion. (360p & 480p are always free.)",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
                if (!isLiveAdSdkConnected) {
                    Surface(
                        color = c.warningContainer,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, c.warning.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = c.warning,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
                }
                if (simulatingAd) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { adProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = c.teal,
                            trackColor = c.elevated,
                        )
                        Text(
                            text = "Playing reward preview... ${(adProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                            color = c.teal,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { simulatingAd = true },
                enabled = !simulatingAd,
                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(if (isLiveAdSdkConnected) "Watch Short Ad" else "Unlock HD+ (Preview)")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !simulatingAd,
                border = BorderStroke(1.dp, c.cardBorder),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text("Use Free Tiers", color = c.textPrimary)
            }
        },
    )
}

@Composable
fun NotificationRationaleDialog(
    onAllow: () -> Unit,
    onNotNow: () -> Unit,
) {
    val c = StudioTheme.colors
    AlertDialog(
        onDismissRequest = onNotNow,
        containerColor = c.card,
        title = { Text("Allow Conversion Notifications?", color = c.textPrimary) },
        text = {
            Text(
                "Notifications let you see live conversion progress and cancel anytime while LocalHLS Studio works in the background.",
                color = c.textSecondary,
            )
        },
        confirmButton = {
            Button(
                onClick = onAllow,
                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text("Allow")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onNotNow,
                border = BorderStroke(1.dp, c.cardBorder),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text("Not Now", color = c.textPrimary)
            }
        },
    )
}

@Composable
fun CancelConversionDialog(
    onConfirmCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = StudioTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        title = { Text("Cancel Conversion?", color = c.textPrimary) },
        text = {
            Text(
                "Stop conversion and clean up temporary files? Partial outputs will be discarded.",
                color = c.textSecondary,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmCancel,
                colors = ButtonDefaults.buttonColors(containerColor = c.danger, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text("Stop & Clean")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.dp, c.cardBorder),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text("Keep Running", color = c.textPrimary)
            }
        },
    )
}
