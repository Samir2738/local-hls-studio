# Privacy Policy — LocalHLS Studio

**Last updated:** December 26, 2026

**LocalHLS Studio** (`io.github.samir2738.localhlsstudio`) is built for **100% offline, on-device video conversion**. Your privacy is protected by design.

## 1. Data Collection & Sharing
- **No personal data is collected, transmitted, stored on remote servers, or shared with third parties.**
- The app does **not** request the Android `INTERNET` permission.
- There are **no analytics SDKs, crash-reporting trackers, advertising identifiers, or user accounts**.

## 2. How Your Videos & Files Are Handled
- Videos you select are accessed only through Android's system file picker (Storage Access Framework) after your explicit selection.
- Selected videos are copied temporarily into the app's private cache folder on your device during conversion.
- Converted MP4 videos and streaming ZIP packages are saved to your device's `Downloads/LocalHLS/` folder via Android MediaStore.
- Temporary working files are automatically deleted when conversion completes, is cancelled, or encounters an error.

## 3. On-Device Preferences & History
- Theme preference (Light/Dark), notification prompt status, and your list of recent exports are stored **locally on your device** using Android Jetpack DataStore.
- You can remove history entries or delete exported files at any time from the **Exports** tab, or clear all app data via Android System Settings.

## 4. Permissions Used
- **Notifications (`POST_NOTIFICATIONS`, Android 13+):** Optional permission used only to show live conversion progress and a Cancel button while converting videos.
- **Foreground Service (`FOREGROUND_SERVICE_MEDIA_PROCESSING` on Android 15+, `FOREGROUND_SERVICE_DATA_SYNC` fallback on Android 14):** Keeps active user-started video conversion running reliably while the screen is off or you switch apps.
- **Wake Lock (`WAKE_LOCK`):** Prevents CPU sleep during active video conversion (released automatically when finished or cancelled).
- **Storage (Android 8–9 only, `maxSdkVersion="28"`):** Used to save converted files to your Downloads folder on older Android versions.

## 5. Contact
For questions about this privacy policy or LocalHLS Studio, please open an issue at:
https://github.com/Samir2738/local-hls-studio/issues
