package com.local.hlsstudio.data.model

import java.io.Serializable

/**
 * Full standard streaming resolution ladder ordered highest -> lowest.
 * Use [VideoQuality.availableFor] and [VideoQuality.defaultSelectionFor] to filter
 * dynamically based on the probed source video dimensions.
 */
enum class VideoQuality(
    val rank: Int,
    val label: String,
    val fileSuffix: String,
    val shortEdge: Int,
    val landscapeTargetWidth: Int,
    val landscapeTargetHeight: Int,
    val crf: Int,
    val maxRateKbps: Int,
    val bufSizeKbps: Int,
    val audioBitrateKbps: Int,
    val hwTargetBitrateKbps: Int,
    val baseH264Level: Int,
    val highFpsH264Level: Int,
    val workWeight: Float,
) : Serializable {
    UHD_4K(
        rank = 6,
        label = "4K",
        fileSuffix = "2160p",
        shortEdge = 2160,
        landscapeTargetWidth = 3840,
        landscapeTargetHeight = 2160,
        crf = 23,
        maxRateKbps = 14000,
        bufSizeKbps = 20000,
        audioBitrateKbps = 192,
        hwTargetBitrateKbps = 9800,
        baseH264Level = 51,
        highFpsH264Level = 52,
        workWeight = 180f,
    ),
    QHD_1440(
        rank = 5,
        label = "2K",
        fileSuffix = "1440p",
        shortEdge = 1440,
        landscapeTargetWidth = 2560,
        landscapeTargetHeight = 1440,
        crf = 23,
        maxRateKbps = 8500,
        bufSizeKbps = 12000,
        audioBitrateKbps = 160,
        hwTargetBitrateKbps = 6000,
        baseH264Level = 50,
        highFpsH264Level = 50,
        workWeight = 120f,
    ),
    FHD_1080(
        rank = 4,
        label = "1080p",
        fileSuffix = "1080p",
        shortEdge = 1080,
        landscapeTargetWidth = 1920,
        landscapeTargetHeight = 1080,
        crf = 24,
        maxRateKbps = 5000,
        bufSizeKbps = 7500,
        audioBitrateKbps = 128,
        hwTargetBitrateKbps = 3500,
        baseH264Level = 41,
        highFpsH264Level = 42,
        workWeight = 85f,
    ),
    HD_720(
        rank = 3,
        label = "720p",
        fileSuffix = "720p",
        shortEdge = 720,
        landscapeTargetWidth = 1280,
        landscapeTargetHeight = 720,
        crf = 24,
        maxRateKbps = 2800,
        bufSizeKbps = 4200,
        audioBitrateKbps = 128,
        hwTargetBitrateKbps = 2000,
        baseH264Level = 31,
        highFpsH264Level = 32,
        workWeight = 55f,
    ),
    SD_480(
        rank = 2,
        label = "480p",
        fileSuffix = "480p",
        shortEdge = 480,
        landscapeTargetWidth = 854,
        landscapeTargetHeight = 480,
        crf = 25,
        maxRateKbps = 1400,
        bufSizeKbps = 2100,
        audioBitrateKbps = 96,
        hwTargetBitrateKbps = 1000,
        baseH264Level = 30,
        highFpsH264Level = 30,
        workWeight = 35f,
    ),
    SD_360(
        rank = 1,
        label = "360p",
        fileSuffix = "360p",
        shortEdge = 360,
        landscapeTargetWidth = 640,
        landscapeTargetHeight = 360,
        crf = 26,
        maxRateKbps = 800,
        bufSizeKbps = 1200,
        audioBitrateKbps = 64,
        hwTargetBitrateKbps = 600,
        baseH264Level = 30,
        highFpsH264Level = 30,
        workWeight = 22f,
    ),
    SD_240(
        rank = 0,
        label = "Original",
        fileSuffix = "original",
        shortEdge = 240,
        landscapeTargetWidth = 426,
        landscapeTargetHeight = 240,
        crf = 27,
        maxRateKbps = 450,
        bufSizeKbps = 700,
        audioBitrateKbps = 64,
        hwTargetBitrateKbps = 350,
        baseH264Level = 30,
        highFpsH264Level = 30,
        workWeight = 14f,
    );

    val consumerName: String
        get() = when (this) {
            UHD_4K -> "4K"
            QHD_1440 -> "2K"
            FHD_1080 -> "Full HD"
            HD_720 -> "HD"
            SD_480 -> "Standard"
            SD_360 -> "Small"
            SD_240 -> "Original"
        }

    val detectedBadgeLabel: String
        get() = when (this) {
            UHD_4K -> "4K (2160p)"
            QHD_1440 -> "2K (1440p)"
            FHD_1080 -> "1080p Full HD"
            HD_720 -> "720p HD"
            SD_480 -> "480p Standard"
            SD_360 -> "360p Small"
            SD_240 -> "Original"
        }

    fun h264LevelForFps(fps: Double): Int =
        if (fps > 30.5) highFpsH264Level else baseH264Level

    fun h264LevelStringForFps(fps: Double): String {
        val level = h264LevelForFps(fps)
        return "${level / 10}.${level % 10}"
    }

    val isHighResolution: Boolean
        get() = this == UHD_4K || this == QHD_1440

    val isHdPlus: Boolean
        get() = rank >= HD_720.rank

    fun displayChipLabel(probe: VideoProbeResult?): String =
        if (this == SD_240 && probe != null) "Original" else label

    companion object {
        /** Ordered ascending for UI display grids: 360p -> 480p -> 720p -> 1080p -> 2K -> 4K. */
        fun availableFor(detectedTier: VideoQuality): List<VideoQuality> {
            return if (detectedTier == SD_240) {
                listOf(SD_240)
            } else {
                entries
                    .filter { it != SD_240 && it.rank <= detectedTier.rank }
                    .sortedBy { it.rank }
            }
        }

        /**
         * Smart auto-selection defaults so picking a 4K video doesn't accidentally queue 6 heavy encodes:
         * - 4K / 2K: [Top Source Tier, 1080p, 720p, 480p, 360p]
         * - 1080p:   [1080p, 720p, 480p, 360p]
         * - <= 720p: all available tiers <= source
         */
        fun defaultSelectionFor(detectedTier: VideoQuality): Set<VideoQuality> {
            val available = availableFor(detectedTier)
            return when (detectedTier) {
                UHD_4K, QHD_1440 -> setOf(detectedTier, FHD_1080, HD_720, SD_480, SD_360)
                    .intersect(available.toSet())
                FHD_1080 -> setOf(FHD_1080, HD_720, SD_480, SD_360)
                    .intersect(available.toSet())
                else -> available.toSet()
            }
        }
    }
}

enum class EncodePreset(
    val ffmpegName: String,
    val displayLabel: String,
    val helperText: String,
) : Serializable {
    ULTRAFAST("ultrafast", "Fastest", "Quickest conversion with the lowest battery use; slightly larger files."),
    VERYFAST("veryfast", "Balanced", "Good mix of conversion speed and file size for everyday videos."),
    FAST("fast", "Best Quality", "Smallest files and sharpest text; takes longer and uses more battery."),
}

enum class EncoderEngine(
    val displayLabel: String,
    val shortLabel: String,
    val helperText: String,
) : Serializable {
    SOFTWARE(
        displayLabel = "High Compatibility (Software)",
        shortLabel = "Standard",
        helperText = "Best playback compatibility and sharp text on all devices (recommended).",
    ),
    HARDWARE(
        displayLabel = "Hardware Accelerated (Faster)",
        shortLabel = "Hardware accelerated",
        helperText = "Faster for 1080p and 4K; switches automatically if your device doesn't support it.",
    ),
}

enum class SegmentDuration(val seconds: Int, val displayLabel: String) : Serializable {
    FOUR(4, "4s"),
    SIX(6, "6s"),
    TEN(10, "10s"),
}

enum class HlsAudioMode(
    val displayLabel: String,
    val shortLabel: String,
) : Serializable {
    MUXED("Combined Audio & Video (Recommended)", "Standard audio"),
    DEMUXED("Separate Audio Track (playlist-1)", "Separate audio"),
}

enum class PipelineStage(val title: String) {
    INSPECTING("Reading video details"),
    ENCODING_MP4("Creating MP4 videos"),
    SLICING_HLS("Preparing streaming segments"),
    PACKAGING_EXPORTING("Creating ZIP & saving files"),
}

enum class JobKind {
    CONVERT,
    MERGE,
}

data class VideoProbeResult(
    val filePath: String,
    val fileSizeBytes: Long,
    val durationMs: Long,
    val storedWidth: Int,
    val storedHeight: Int,
    val rotationDegrees: Int,
    val frameRate: Double,
    val videoCodec: String,
    val videoProfile: String?,
    val videoLevel: Int?,
    val pixelFormat: String,
    val videoBitrateBps: Long?,
    val hasAudio: Boolean,
    val audioCodec: String?,
    val audioProfile: String?,
    val audioSampleRate: Int?,
    val audioChannels: Int?,
    val audioBitrateBps: Long?,
    val detectedTier: VideoQuality = classifyTier(
        if (rotationDegrees == 90 || rotationDegrees == 270) storedHeight else storedWidth,
        if (rotationDegrees == 90 || rotationDegrees == 270) storedWidth else storedHeight,
    ),
) : Serializable {
    val displayWidth: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) storedHeight else storedWidth

    val displayHeight: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) storedWidth else storedHeight

    val isPortrait: Boolean
        get() = displayHeight > displayWidth

    val shortEdge: Int
        get() = minOf(displayWidth, displayHeight)

    val longEdge: Int
        get() = maxOf(displayWidth, displayHeight)

    val durationSeconds: Double
        get() = (durationMs / 1000.0).coerceAtLeast(0.001)

    val canStreamCopySource: Boolean
        get() = videoCodec.equals("h264", ignoreCase = true) &&
            pixelFormat.equals("yuv420p", ignoreCase = true) &&
            (!hasAudio || audioCodec.equals("aac", ignoreCase = true))

    val recommendedDiskBytes: Long
        get() = fileSizeBytes * 3L

    companion object {
        /**
         * Classifies source video using both short-edge and long-edge thresholds so portrait,
         * ultrawide/cropped (e.g., 1920x800), and DCI 4K (4096x2160) videos map cleanly.
         */
        fun classifyTier(displayWidth: Int, displayHeight: Int): VideoQuality {
            val shortEdge = minOf(displayWidth, displayHeight)
            val longEdge = maxOf(displayWidth, displayHeight)
            return when {
                shortEdge >= 2000 || longEdge >= 3600 -> VideoQuality.UHD_4K
                shortEdge >= 1360 || longEdge >= 2400 -> VideoQuality.QHD_1440
                shortEdge >= 1000 || longEdge >= 1800 -> VideoQuality.FHD_1080
                shortEdge >= 680 || longEdge >= 1200 -> VideoQuality.HD_720
                shortEdge >= 440 || longEdge >= 780 -> VideoQuality.SD_480
                shortEdge >= 320 || longEdge >= 580 -> VideoQuality.SD_360
                else -> VideoQuality.SD_240
            }
        }
    }
}

data class ConversionRequest(
    val jobId: String,
    val inputFilePath: String,
    val sourceDisplayName: String,
    val outputId: String,
    val probe: VideoProbeResult,
    val mp4Qualities: Set<VideoQuality>,
    val exportHlsZip: Boolean,
    val hlsQualities: Set<VideoQuality>,
    val encodePreset: EncodePreset,
    val encoderEngine: EncoderEngine = EncoderEngine.SOFTWARE,
    val segmentDuration: SegmentDuration,
    val audioMode: HlsAudioMode = HlsAudioMode.MUXED,
    val zeroPadSegments: Boolean = true,
    val forceAlignedKeyframesOnSource: Boolean = false,
    val consumesHdUnlockCredit: Boolean = false,
) : Serializable {
    /**
     * Union of standalone MP4 exports and HLS renditions, ordered highest -> lowest
     * so matching top-tier stream-copy completes first and Step A encodes each tier once.
     */
    val stepAQualities: List<VideoQuality>
        get() = VideoQuality.entries
            .filter { it in mp4Qualities || (exportHlsZip && it in hlsQualities) }
            .sortedByDescending { it.rank }

    /**
     * Selected HLS qualities ordered highest -> lowest so playlist-1 = highest quality.
     */
    val orderedHlsQualitiesDescending: List<VideoQuality>
        get() = if (exportHlsZip) {
            VideoQuality.entries
                .filter { it in hlsQualities }
                .sortedByDescending { it.rank }
        } else {
            emptyList()
        }

    val useDemuxedAudio: Boolean
        get() = exportHlsZip && audioMode == HlsAudioMode.DEMUXED && probe.hasAudio
}

data class MergeClipInput(
    val id: String,
    val filePath: String,
    val displayName: String,
    val probe: VideoProbeResult,
) : Serializable

data class MergeCompatibility(
    val canStreamCopy: Boolean,
    val reason: String,
    val targetWidth: Int,
    val targetHeight: Int,
    val targetFps: Int,
    val includeAudio: Boolean,
    val totalDurationMs: Long,
    val totalInputBytes: Long,
) : Serializable

data class MergeRequest(
    val jobId: String,
    val outputId: String,
    val clips: List<MergeClipInput>,
    val compatibility: MergeCompatibility,
    val encodePreset: EncodePreset,
    val encoderEngine: EncoderEngine,
    val sendToStudioAfterMerge: Boolean,
) : Serializable

data class ExportedFileInfo(
    val fileName: String,
    val relativeFolder: String,
    val sizeBytes: Long,
    val mimeType: String,
    val uriString: String?,
)

data class ExportHistoryEntry(
    val id: String,
    val outputId: String,
    val createdAtEpochMs: Long,
    val elapsedMs: Long,
    val outputFolder: String,
    val hasHlsZip: Boolean,
    val qualities: List<String>,
    val totalSizeBytes: Long,
    val files: List<ExportedFileInfo>,
)

enum class JobStatus {
    IDLE,
    IMPORTING,
    RUNNING,
    COMPLETED,
    CANCELLED,
    FAILED,
}

data class LiveJobSnapshot(
    val jobKind: JobKind = JobKind.CONVERT,
    val status: JobStatus = JobStatus.IDLE,
    val jobId: String? = null,
    val outputId: String? = null,
    val activeStage: PipelineStage = PipelineStage.INSPECTING,
    val completedStages: Set<PipelineStage> = emptySet(),
    val stageSubLabels: Map<PipelineStage, String> = emptyMap(),
    val stageLabel: String = "",
    val detailLabel: String = "",
    val stepProgress: Float = 0f,
    val overallProgress: Float = 0f,
    val speedLabel: String? = null,
    val etaMs: Long? = null,
    val errorMessage: String? = null,
    val outputFolderLabel: String? = null,
    val exportedFiles: List<ExportedFileInfo> = emptyList(),
    val logLines: List<String> = emptyList(),
    val elapsedMs: Long = 0L,
    val mergedStagedPath: String? = null,
    val mergedDisplayName: String? = null,
    val mergedJobId: String? = null,
)
