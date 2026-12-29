package com.local.hlsstudio.ads

import com.local.hlsstudio.data.model.VideoQuality

/**
 * Clean abstraction for rewarded ad unlocking of HD+ quality options (720p, 1080p, 2K, 4K).
 *
 * Intentionally decoupled from Google Mobile Ads (`play-services-ads`) until the
 * GPLv3 (`ffmpeg-kit-min-gpl`) vs. LGPL (`ffmpeg-kit-min` + `MediaCodec`) compliance
 * decision in `COMPLIANCE_CHECKLIST.md` is finalized and production AdMob IDs are provided.
 */
interface RewardedAdManager {
    val isLiveAdSdkConnected: Boolean
    val statusLabel: String
}

object RewardedAdGate {
    /**
     * Free tiers: 360p, 480p, and Original (<360p).
     * Rewarded-unlock tiers: 720p, 1080p, 2K (1440p), 4K (2160p).
     */
    fun requiresHdUnlock(quality: VideoQuality): Boolean =
        quality.rank >= VideoQuality.HD_720.rank

    fun usesHdPlusQuality(
        mp4Qualities: Set<VideoQuality>,
        exportHlsZip: Boolean,
        hlsQualities: Set<VideoQuality>,
    ): Boolean {
        val selected = if (exportHlsZip) mp4Qualities + hlsQualities else mp4Qualities
        return selected.any(::requiresHdUnlock)
    }
}

/**
 * Offline preview implementation used while `INTERNET` permission and AdMob SDK
 * remain unlinked. Swap for an AdMob-backed implementation after completing
 * `COMPLIANCE_CHECKLIST.md` (switching FFmpeg to LGPL + supplying real Ad Unit IDs).
 */
class PreviewRewardedAdManager : RewardedAdManager {
    override val isLiveAdSdkConnected: Boolean = false
    override val statusLabel: String = "Preview mode — connect AdMob after finalizing license"
}
