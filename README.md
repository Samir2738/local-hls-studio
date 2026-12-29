# LocalHLS Studio (v1.4.0)

Offline Android app (`io.github.samir2738.localhlsstudio`) that **merges**, **converts** (up to **4K / 2160p**), **previews**, and packages local MP4 videos into separate MP4 quality files and adaptive-bitrate HLS `.zip` packages — 100% locally on your device.

## Download v1.4.0

- **Universal ARM APK (`43,727,742` bytes, `arm64-v8a` + `armeabi-v7a`, sideload ready):**
  [Direct Download `LocalHLS-Studio-v1.4.0-universal.apk`](https://github.com/Samir2738/local-hls-studio/raw/main/release/LocalHLS-Studio-v1.4.0-universal.apk)
  - SHA-256: `708773f97ba58fdff6bab315d2d7bfdb46a9806fbda11a96f177042194936417`
- **Android App Bundle (Play Store `.aab` — `26,182,048` bytes):**
  [Direct Download `LocalHLS-Studio-v1.4.0.aab`](https://github.com/Samir2738/local-hls-studio/raw/main/release/LocalHLS-Studio-v1.4.0.aab)
  - SHA-256: `67cf00ed03e5f8a681e806cafeb9a93b64f84b1d75d207d39c7adb43f2370169`

> **Signing note:** Signed with the local debug keystore (`androiddebugkey`) until you configure your private Play Store upload key via an untracked `keystore.properties` file.

## What's New in v1.4.0

- **Built-in Offline HLS & MP4 Preview Player (Media3 ExoPlayer 1.11.2):** Extracts `.zip` packages safely into cache (Zip-Slip protected) and plays `master.m3u8` via `FileDataSource` with **zero `INTERNET` permission** — includes **Auto / Manual Quality Switcher**, **±10s**, **Speed (`0.5×–2×`)**, **Mute**, and automatic temp cleanup on close.
- **Estimated Output File Size:** Live min–max MB predictions per quality chip and a stacked **Output Size Estimator** bar (MP4 files vs HLS ZIP), plus merged video size estimation.
- **Merge Videos Tab:** Pick multiple MP4 clips, reorder (`↑`/`↓`), remove clips, and automatically choose **Fast Join** (`-f concat -c copy` when matching) or **Smart Match** (safe normalized scaling + silent audio padding for mixed clips). Choose **Merge & Open in Studio** or **Merge & Save MP4 Only**.
- **Rewarded Ad Unlock Gate (`RewardedAdManager`):** `360p` and `480p` are always free; `720p`, `1080p`, `2K`, and `4K` unlock for 1 conversion via a decoupled rewarded-ad preview flow (persisted in DataStore). Live AdMob is intentionally unlinked until you finish [`COMPLIANCE_CHECKLIST.md`](COMPLIANCE_CHECKLIST.md).
- **Elevated Studio UI/UX:** Deeper obsidian canvas, crisp hairline card borders, Indigo–Violet gradient CTAs, 3-tab NavigationBar (**Studio | Merge | Exports**), and live HD+ credit badge.

## Legal & Play Store Compliance Research

- **Fill-in Checklist:** [`COMPLIANCE_CHECKLIST.md`](COMPLIANCE_CHECKLIST.md) (FFmpeg GPLv3 vs LGPL, H.264 patents, AdMob/UMP/Data Safety, `applicationId`, 14-day closed testing, India tax/GST/PAN, FGS demo).
- **Privacy Policy:** [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md)
