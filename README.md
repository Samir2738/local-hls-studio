# LocalHLS Studio (v1.2.0)

Offline Android app (`com.local.hlsstudio`) that converts local MP4 videos (up to **4K / 2160p**) into separate MP4 quality files and a single **strictly flat** adaptive-bitrate HLS `.zip` package — 100% locally on the device using FFmpeg.

## Download APK

Grab the prebuilt signed **universal ARM** APK (`40.7 MB`, includes both `arm64-v8a` and `armeabi-v7a` NEON, 16 KB page aligned, `minSdk 26`, `targetSdk 36`):
- **[Direct Download `LocalHLS-Studio-v1.2.0-universal.apk`](https://github.com/Samir2738/local-hls-studio/raw/main/release/LocalHLS-Studio-v1.2.0-universal.apk)**
- Or browse the file at [`release/LocalHLS-Studio-v1.2.0-universal.apk`](release/LocalHLS-Studio-v1.2.0-universal.apk)

## What's New in v1.2.0

### 1. Full Resolution Ladder (Up to 4K / 2160p) & Auto-Detection
- Expands `VideoQuality` to **4K (`2160p`)**, **2K (`1440p`)**, **1080p**, **720p**, **480p**, **360p**, and **Original (`<360p`)**.
- Classifies effective display dimensions (after swapping for `90°`/`270°` rotation) using both short-edge and long-edge thresholds so vertical `1080×1920`, cropped `1920×800`, and DCI 4K `4096×2160` classify accurately.
- **Strictly hides resolutions above the source** and uses `scale='min(iw,TARGET_W)':'min(ih,TARGET_H)':force_original_aspect_ratio=decrease:force_divisible_by=2` (never upscales).
- **Dynamic top-tier stream copy:** Whichever tier matches the source resolution stream-copies (`-c copy -movflags +faststart`) when H.264 + `yuv420p` + AAC/silent and aligned keyframes are off.
- **Smart auto-selection defaults:** `4K`/`2K` picks `[Source, 1080p, 720p, 480p, 360p]`; `1080p` picks `[1080p, 720p, 480p, 360p]`; `≤720p` picks all available tiers.

### 2. High-Res RAM Safety, Accurate Codecs & Optional MediaCodec
- Accurate RFC 6381 H.264 levels up to **L5.1 / L5.2** for 4K60 (`avc1.640033` / `avc1.640034`) in `master.m3u8`.
- **4 GB RAM software caps:** `-threads 4 -x264-params rc-lookahead=15` for `1080p`; `-threads 2 -x264-params rc-lookahead=10:ref=2` for `2K`/`4K`; `-pix_fmt yuv420p` for safe 10-bit HDR conversion.
- **Optional Hardware Encoder (`h264_mediacodec`):** Selectable inside Encoding Settings with automatic fallback to `libx264` if unsupported on device.
- **Dynamic storage pre-check:** Requires `4×` input size when re-encoding `2K`/`4K`, `3×` otherwise.

### 3. UI & UX Updates
- Prominent **`Detected: <tier>`** badge in the Source Hero card + upscaling-disabled caption.
- Responsive `FlowRow` (3-per-row) multi-resolution grids for both MP4 and HLS selectors with dynamic teal **`Copy`** badge and 1-tap **`Select All`** / **`Mobile Ladder (≤1080p)`** pills.
- Non-blocking `2K/4K` re-encode battery/thermal advisory banner.
- Renamed toggle to **"Force aligned keyframes on Source Quality"**.

## FFmpeg Dependency & License Notice

This project wraps FFmpeg behind `com.local.hlsstudio.media.MediaEngine` and uses:
- `com.antonkarpenko:ffmpeg-kit-min-gpl:3.0.1` (FFmpeg 9.1, `arm64-v8a` 16 KB aligned + `armeabi-v7a` NEON, `libx264` + `h264_mediacodec` + native `AAC`)

Because `ffmpeg-kit-min-gpl` bundles **`libx264`** and other GPL-3.0 components, this repository and APK are provided under **GPL-3.0** terms.

## Build Locally

```bash
./gradlew testDebugUnitTest assembleRelease
```

The prebuilt APK is signed with the local debug keystore (`androiddebugkey`, v2 + v3 schemes) for personal sideloading; configure a release keystore before external distribution.
