# LocalHLS Studio

Offline Android app (`com.local.hlsstudio`) that converts local MP4 videos into separate MP4 quality files (`360p`, `480p`, `720p`) and a single portable adaptive-bitrate HLS `.zip` package — 100% locally on the device using FFmpeg.

## Download APK

Grab the prebuilt signed **universal ARM** APK (`40.3 MB`, includes both `arm64-v8a` and `armeabi-v7a` NEON, 16 KB page aligned, `minSdk 26`, `targetSdk 36`):
- **[Direct Download `LocalHLS-Studio-v1.0.1-universal.apk`](https://github.com/Samir2738/local-hls-studio/raw/main/release/LocalHLS-Studio-v1.0.1-universal.apk)**
- Or browse the file at [`release/LocalHLS-Studio-v1.0.1-universal.apk`](release/LocalHLS-Studio-v1.0.1-universal.apk)

## Features & Pipeline (Zero Double Encoding)

1. **Import & Probe (`ffprobe`):** Picks a video via Storage Access Framework (`OpenDocument`), streams it with 64 KB buffers to `cacheDir/work/<job_id>/input.mp4`, extracts resolution, display-matrix rotation, frame rate, codec, pixel format, duration, and audio stream status. Warns when free storage is below `3×` input size.
2. **Step A — MP4 Outputs (`360p`, `480p`, `720p`):**
   - Aspect-ratio-preserving even scaling for both landscape (`scale=-2:360/480`) and portrait (`scale=360/480:-2`), with no-upscale guards.
   - Constrained CRF (`libx264`, `yuv420p`, `-movflags +faststart`, 2-second GOP alignment, `-threads 4` for 4 GB RAM phones, graceful `-an` handling when silent).
   - `720p` automatically **stream-copies** (`-c copy -movflags +faststart`) when compatible unless **Force aligned keyframes on 720p** is toggled on.
3. **Step B — Zero Re-encode HLS Slicing:** Reuses Step A MP4 files (`-c:v copy -c:a copy`, `-hls_playlist_type vod`, `-hls_flags independent_segments`, selectable `4s`/`6s`/`10s`) and generates a relative-path `master.m3u8` with probed RFC 6381 `CODECS`, `RESOLUTION`, `FRAME-RATE`, measured `AVERAGE-BANDWIDTH`, and `BANDWIDTH`.
4. **Step C — Flat Uncompressed Zip:** `ZipOutputStream` with `Deflater.NO_COMPRESSION` and 64 KB buffers (`master.m3u8` + `360p/` + `480p/` + `720p/` directly at zip root).
5. **Step D — MediaStore Export:** Saves outputs to `Downloads/LocalHLS/<sanitized_name>/` via `MediaStore.Downloads` on API 29+ (scoped fallback on API 26–28).
6. **Foreground Service:** Sequential execution (`Mutex`), Android 15+ `mediaProcessing` / Android 14 `dataSync` foreground service types, `PARTIAL_WAKE_LOCK` with safety timeout, throttled progress notification with **Cancel**, and automatic temp cache cleanup on completion, cancellation, timeout, or error.

## FFmpeg Dependency & License Notice

This project wraps FFmpeg behind `com.local.hlsstudio.media.MediaEngine` and uses the actively maintained multi-ABI community fork:
- `com.antonkarpenko:ffmpeg-kit-min-gpl:3.0.1` (FFmpeg 9.1, `arm64-v8a` 16 KB aligned + `armeabi-v7a` NEON)

Because `ffmpeg-kit-min-gpl` bundles **`libx264`** and other GPL-3.0 components, this repository and APK are provided under **GPL-3.0** terms. To plug in your own locally built FFmpegKit AAR instead, drop it in `app/libs/` and update the dependency block in `app/build.gradle.kts`.

## Build Locally

```bash
./gradlew testDebugUnitTest assembleRelease
```

The APK built in CI/dev is signed with the local debug keystore (`androiddebugkey`) for personal sideloading; configure a dedicated release keystore before external distribution.
