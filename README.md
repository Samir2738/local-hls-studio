# LocalHLS Studio (v1.3.0)

Offline Android app (`io.github.samir2738.localhlsstudio`) that converts local MP4 videos (up to **4K / 2160p**) into separate MP4 quality files and a single adaptive-bitrate HLS `.zip` package — **100% locally on your device** with zero internet access, ads, or tracking.

## Download v1.3.0

- **Universal ARM APK (sideload on phones & tablets — `42,706,059` bytes, `arm64-v8a` + `armeabi-v7a`):**
  [Direct Download `LocalHLS-Studio-v1.3.0-universal.apk`](https://github.com/Samir2738/local-hls-studio/raw/main/release/LocalHLS-Studio-v1.3.0-universal.apk)
  - SHA-256: `bc958b2fdaa2c9e8edc17446ac587bc058e65a1acd6f834f6fdc6030d1a9baf8`
- **Android App Bundle (Play Store `.aab` — `23,945,246` bytes, split ABI/density/language):**
  [Direct Download `LocalHLS-Studio-v1.3.0.aab`](https://github.com/Samir2738/local-hls-studio/raw/main/release/LocalHLS-Studio-v1.3.0.aab)
  - SHA-256: `4f116bc8ad3c4d8c9a3b2a92bd45422d33b9ea9c2938cf42d986d0ce18a214e8`

> **Signing note:** The prebuilt APK and AAB above are signed with the local debug keystore (`androiddebugkey`) because no production upload keystore is checked into this repo. Before uploading to Google Play Console, configure your own upload keystore via an untracked `keystore.properties` file and run `./gradlew bundleRelease`.

## What's New in v1.3.0 (Play Store Readiness & Consumer UX Polish)

- **Consumer-friendly copy:** Replaced developer terms (`CRF`, `libx264`, `Muxed Audio`, `Flat root`, `cacheDir/work/`, `Video ID`, `yuv420p`) with plain labels (`Small`, `Standard`, `HD`, `Full HD`, `2K`, `4K`, `Fast Copy`, `Save As`, `Streaming Package (HLS ZIP)`, `Advanced Settings`, `Technical Details`, `Temporary Files`).
- **Cleaner Top Bar & About Sheet:** Removed version and cache pills from the top bar; added an info icon opening an **About** sheet with app version, clickable [Privacy Policy](PRIVACY_POLICY.md), source link, and **Open-Source Licenses**.
- **Auto-hiding Temporary Files card:** Hidden on the Exports tab whenever 0 B of temporary space is used.
- **Play Store Technical Compliance:**
  - Finalized unique `applicationId = "io.github.samir2738.localhlsstudio"` (`versionCode = 5`, `versionName = "1.3.0"`).
  - `compileSdk = 36` / `targetSdk = 36` / `minSdk = 26`, edge-to-edge system bars, predictive back (`enableOnBackInvokedCallback="true"`), and centered `680.dp` max-width layouts for tablets and landscape screens.
  - **Foreground Service compliance:** Uses `mediaProcessing` on Android 15/16+ (API 35+) and scopes `FOREGROUND_SERVICE_DATA_SYNC` strictly to `android:maxSdkVersion="34"` for Android 14 fallback.
  - **Polite notification permission flow:** Shows a brief rationale dialog only on the first conversion before requesting `POST_NOTIFICATIONS` on Android 13+.
  - **Zero `INTERNET` permission:** Merged manifest requests no network permissions.
  - **16 KB memory page audit:** All 12 `arm64-v8a` `.so` libraries have `0x4000` (16 KB) `PT_LOAD` alignment and separate `.data`/`.bss` into the next 16 KB page past `GNU_RELRO` with zero overlap (`zipalign -c -P 16 4` passed).

## Privacy Policy & Data Safety

- Read the full policy: [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md)
- Google Play **Data Safety:** **No data collected** and **no data shared** (100% offline processing, no `INTERNET` permission).

## Play Console Foreground Service Declaration

- **`mediaProcessing` (API 35+):** *"Converts a user-selected local MP4 video into lower-resolution MP4 files and an adaptive HLS ZIP package saved to Downloads; runs sequentially with live progress and a Cancel action."*
- **`dataSync` (API 34 fallback only, `maxSdkVersion="34"`):** *"Used strictly on Android 14 devices (where `mediaProcessing` does not exist) to keep user-initiated local MP4 transcoding and file export alive with live progress and cancellation."*

## FFmpeg Dependency & Licensing (Important Before Publishing)

This project isolates FFmpeg behind `com.local.hlsstudio.media.MediaEngine` and currently builds with:
- `com.antonkarpenko:ffmpeg-kit-min-gpl:3.0.1` (FFmpeg 9.1, `arm64-v8a` + `armeabi-v7a` NEON, includes `libx264` + `h264_mediacodec` + native `AAC`)

Choose one licensing path before publishing to Google Play:
1. **Option A — Publish under GPLv3 (keep current build):** Because `ffmpeg-kit-min-gpl` bundles `libx264` (GPLv2+/v3), keep the full app source public (this repository is already public) and add a root GPLv3 `LICENSE` file. Retains `libx264` software fallback on every phone.
2. **Option B — Closed-source LGPL build:** Swap `com.antonkarpenko:ffmpeg-kit-min-gpl:3.0.1` to `com.antonkarpenko:ffmpeg-kit-min:3.0.1` in `gradle/libs.versions.toml` and default to `h264_mediacodec` (Android's built-in hardware H.264 encoder) for encoding while using LGPL FFmpeg for scaling, probing, and HLS slicing/muxing.

## Build & Sign for Google Play

Create an untracked `keystore.properties` in the project root (ignored by `.gitignore`):

```properties
storeFile=/path/to/upload-keystore.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=upload
keyPassword=YOUR_KEY_PASSWORD
```

Then build and run unit tests:

```bash
./gradlew testDebugUnitTest assembleRelease bundleRelease
```

The signed upload bundle will be written to `app/build/outputs/bundle/release/app-release.aab`.
