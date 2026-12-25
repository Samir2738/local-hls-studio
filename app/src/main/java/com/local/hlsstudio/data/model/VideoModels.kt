package com.local.hlsstudio.data.model

import java.io.Serializable

enum class QualityPreset(
    val label: String,
    val shortEdge: Int,
    val crf: Int,
    val maxRateKbps: Int,
    val bufSizeKbps: Int,
    val audioBitrateKbps: Int,
    val workWeight: Float,
) : Serializable {
    P360(
        label = "360p",
        shortEdge = 360,
        crf = 26,
        maxRateKbps = 850,
        bufSizeKbps = 1200,
        audioBitrateKbps = 80,
        workWeight = 24f,
    ),
    P480(
        label = "480p",
        shortEdge = 480,
        crf = 25,
        maxRateKbps = 1500,
        bufSizeKbps = 2100,
        audioBitrateKbps = 112,
        workWeight = 38f,
    ),
    P720(
        label = "720p",
        shortEdge = 720,
        crf = 24,
        maxRateKbps = 3000,
        bufSizeKbps = 4200,
        audioBitrateKbps = 128,
        workWeight = 60f,
    ),
}

enum class EncodePreset(val ffmpegName: String, val displayLabel: String) : Serializable {
    ULTRAFAST("ultrafast", "ultrafast"),
    VERYFAST("veryfast", "veryfast"),
    FAST("fast", "fast"),
}

enum class SegmentDuration(val seconds: Int, val displayLabel: String) : Serializable {
    FOUR(4, "4s"),
    SIX(6, "6s"),
    TEN(10, "10s"),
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
) : Serializable {
    val displayWidth: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) storedHeight else storedWidth

    val displayHeight: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) storedWidth else storedHeight

    val isPortrait: Boolean
        get() = displayHeight > displayWidth

    val shortEdge: Int
        get() = minOf(displayWidth, displayHeight)

    val durationSeconds: Double
        get() = (durationMs / 1000.0).coerceAtLeast(0.001)

    val canStreamCopy720pDefault: Boolean
        get() = videoCodec.equals("h264", ignoreCase = true) &&
            pixelFormat.equals("yuv420p", ignoreCase = true) &&
            (!hasAudio || audioCodec.equals("aac", ignoreCase = true)) &&
            shortEdge <= 720

    val recommendedDiskBytes: Long
        get() = fileSizeBytes * 3L
}

data class ConversionRequest(
    val jobId: String,
    val inputFilePath: String,
    val sourceDisplayName: String,
    val sanitizedBaseName: String,
    val probe: VideoProbeResult,
    val mp4Qualities: Set<QualityPreset>,
    val exportHlsZip: Boolean,
    val hlsQualities: Set<QualityPreset>,
    val encodePreset: EncodePreset,
    val segmentDuration: SegmentDuration,
    val forceAlignedKeyframes720p: Boolean,
) : Serializable {
    /**
     * Union of standalone MP4 exports and HLS renditions.
     * Step A encodes each quality in this set exactly once to avoid double encoding.
     */
    val stepAQualities: List<QualityPreset>
        get() = QualityPreset.entries.filter { it in mp4Qualities || (exportHlsZip && it in hlsQualities) }

    val orderedHlsQualities: List<QualityPreset>
        get() = if (exportHlsZip) QualityPreset.entries.filter { it in hlsQualities } else emptyList()
}

data class ExportedFileInfo(
    val fileName: String,
    val relativeFolder: String,
    val sizeBytes: Long,
    val mimeType: String,
    val uriString: String?,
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
    val status: JobStatus = JobStatus.IDLE,
    val jobId: String? = null,
    val stageLabel: String = "",
    val detailLabel: String = "",
    val stepProgress: Float = 0f,
    val overallProgress: Float = 0f,
    val speedLabel: String? = null,
    val errorMessage: String? = null,
    val outputFolderLabel: String? = null,
    val exportedFiles: List<ExportedFileInfo> = emptyList(),
    val logLines: List<String> = emptyList(),
    val elapsedMs: Long = 0L,
)
