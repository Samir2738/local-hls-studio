# LocalHLS Studio (v1.1.0)

Offline Android app (`com.local.hlsstudio`) that converts local MP4 videos into separate MP4 quality files (`360p`, `480p`, `720p`) and a single **strictly flat** adaptive-bitrate HLS `.zip` package — 100% locally on the device using FFmpeg.

## Download APK

Grab the prebuilt signed **universal ARM** APK (`40.7 MB`, includes both `arm64-v8a` and `armeabi-v7a` NEON, 16 KB page aligned, `minSdk 26`, `targetSdk 36`):
- **[Direct Download `LocalHLS-Studio-v1.1.0-universal.apk`](https://github.com/Samir2738/local-hls-studio/raw/main/release/LocalHLS-Studio-v1.1.0-universal.apk)**
- Or browse the file at [`release/LocalHLS-Studio-v1.1.0-universal.apk`](release/LocalHLS-Studio-v1.1.0-universal.apk)

## What's New in v1.1.0

### 1. Flat HLS ZIP Layout (No Subfolders)
```text
<output_id>_hls.zip
├── master.m3u8
├── playlist-1.m3u8   # Highest quality (or Audio track in Demuxed mode)
├── playlist-2.m3u8
├── playlist-3.m3u8
├── segment-1-001.ts  # Starts at #1 (-start_number 1), zero-padded default
├── segment-1-002.ts
└── ...
```
- **Muxed by default** (`-c:v copy -c:a copy`), optional **Demuxed Audio** (`playlist-1.m3u8` AAC + video-only `playlist-2..N.m3u8` with `#EXT-X-MEDIA:TYPE=AUDIO`).
- Optional toggle for unpadded segments (`segment-1-1.ts`).
- `ZipOutputStream` with `Deflater.NO_COMPRESSION`, real `System.currentTimeMillis()` entry timestamps, and deterministic numeric sorting.
- Manifests emit `#EXTM3U`, `#EXT-X-VERSION:3`, `#EXT-X-INDEPENDENT-SEGMENTS`, bare relative paths, measured `AVERAGE-BANDWIDTH`, `BANDWIDTH`, `RESOLUTION`, `FRAME-RATE`, and probed RFC 6381 `CODECS`.

### 2. Material 3 Studio Redesign
- **Dark-mode first Indigo/Teal aesthetic** with persistent **Light / Dark theme toggle** in the Top App Bar and `tnum` tabular figures.
- **2-Tab NavigationBar:** **Studio** & **Exports** (DataStore history, file verification, Share ZIP, View Files bottom sheet, Delete entry/files).
- **Studio Screen:** Dashed drop-zone / 16:9 thumbnail preview with duration overlay, editable **Output Folder / Video ID** (sanitized to `[a-zA-Z0-9_-]`), 3 equal-width MP4 cards (`Copy` pill on 720p), dynamic **Preview ZIP Structure** accordion, **Encoding Settings** `ModalBottomSheet`, and sticky storage/CTA bar.
- **Active Conversion & Completion UX:** Thumbnail + circular progress ring + live **Elapsed / ETA**, **4-stage vertical stepper**, collapsible **500-line FFmpeg console drawer** with Copy button, Cancel confirmation dialog, and itemized Completion view with Share buttons.

## FFmpeg Dependency & License Notice

This project wraps FFmpeg behind `com.local.hlsstudio.media.MediaEngine` and uses:
- `com.antonkarpenko:ffmpeg-kit-min-gpl:3.0.1` (FFmpeg 9.1, `arm64-v8a` 16 KB aligned + `armeabi-v7a` NEON)

Because `ffmpeg-kit-min-gpl` bundles **`libx264`** and other GPL-3.0 components, this repository and APK are provided under **GPL-3.0** terms. To swap in a locally built AAR, place it in `app/libs/` and update `app/build.gradle.kts`.

## Build Locally

```bash
./gradlew testDebugUnitTest assembleRelease
```

The prebuilt APK is signed with the local debug keystore (`androiddebugkey`, v2 + v3 schemes) for personal sideloading; configure a release keystore before external distribution.
