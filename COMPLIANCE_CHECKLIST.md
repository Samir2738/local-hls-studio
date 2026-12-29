# LocalHLS Studio — Legal & Google Play Compliance Research Checklist

Please research each item below and fill in your **Decision / Answer** so we can finalize the Play Store release build (`v1.5.0`) accurately and safely.

> **Disclaimer:** This checklist is for product & engineering preparation only — not formal legal advice. Consult a qualified IP/corporate lawyer for final sign-off before large-scale commercial distribution.

---

## 1. FFmpeg & `libx264` Open-Source License *(CRITICAL — Blocks AdMob Integration)*
- **Current state (`v1.4.0`):** Uses `com.antonkarpenko:ffmpeg-kit-min-gpl:3.0.1` (FFmpeg 9.1 + GPLv2+/v3 `libx264`).
- **Issue:** Linking proprietary, closed-source SDKs (such as **Google AdMob** or **Google Play Billing**) inside a **GPLv3** binary creates a license conflict. GPLv3 also requires disclosing the full app source code and allowing users to rebuild/replace modified versions.
- **Options to research:**
  - **Option A — LGPL Build (Recommended for AdMob / closed-source):** Switch to `com.antonkarpenko:ffmpeg-kit-min:3.0.1` (no `libx264`) and encode with Android's built-in hardware **`h264_mediacodec`** (or AndroidX Media3 `Transformer`) + LGPL FFmpeg for probing/HLS slicing/merging. Verify LGPL dynamic-linking attribution, source-offer notice, and exact configure flags of `ffmpeg-kit-min:3.0.1`.
  - **Option B — Open-Source GPLv3:** Keep `ffmpeg-kit-min-gpl:3.0.1`, add a GPLv3 `LICENSE`, keep full source public, and **do not** link proprietary ad SDKs.
- **Your Decision:** `[ ] Option A (LGPL + MediaCodec)` / `[ ] Option B (GPLv3, no AdMob)` / Notes: `__________`

---

## 2. H.264 / AAC Video Codec Patents
- **Issue:** H.264/AVC and AAC are covered by patent pools (e.g., Via LA). Software encoders (`libx264`) carry higher commercial scrutiny than relying on the Android device OEM's hardware-licensed `MediaCodec` encoder.
- **Research question:** Are you comfortable relying on Android `MediaCodec` hardware encoding (Option A above) for Play Store commercial distribution, and will you confirm expected distribution volume vs. Via LA de minimis/free-app thresholds?
- **Your Decision / Notes:** `__________`

---

## 3. Rewarded Ads SDK (`Google AdMob`) & Privacy Compliance
- **Current state (`v1.4.0`):** Ad gate UI + DataStore unlock credits are implemented behind [`RewardedAdManager`](app/src/main/java/com/local/hlsstudio/ads/RewardedAdManager.kt), **without** linking `play-services-ads` or adding `INTERNET` permission yet.
- **What changes once you enable live AdMob:**
  - Add `android.permission.INTERNET` and `com.google.android.gms.permission.AD_ID`.
  - Update `PRIVACY_POLICY.md` to disclose Google AdMob, Advertising ID, IP/approx location, diagnostics, and opt-out controls.
  - Update Google Play **Data Safety** form (no longer "No data collected").
  - Implement **Google UMP (User Messaging Platform) Consent Form** for EEA, UK, and Switzerland users (required by Google AdMob policies).
  - Create and host `app-ads.txt` on your developer website domain.
- **Information needed to wire live AdMob:**
  - AdMob **App ID** (`ca-app-pub-XXXXXXXXXXXXXXXX~XXXXXXXXXX`): `__________`
  - Rewarded **Ad Unit ID** (`ca-app-pub-XXXXXXXXXXXXXXXX/XXXXXXXXXX`): `__________`
  - Developer website URL (for `app-ads.txt` & Play Store listing): `__________`
  - Show ads in EEA/UK/CH with UMP consent? `[ ] Yes` / `[ ] Exclude those regions for v1`

---

## 4. App Identity (`applicationId`) & Brand / Trademark Check
- **Current state:** `io.github.samir2738.localhlsstudio` (**cannot be changed after your very first Play Store upload**).
- **Research questions:**
  - Do you want to keep `io.github.samir2738.localhlsstudio` or change it to a custom reverse-domain (e.g., `com.yourbrand.hlsstudio`)?
  - Did you check Google Play, India IP/Trademark registry (IP India), and USPTO to confirm **"LocalHLS Studio"** does not conflict with an existing trademark?
- **Your Final `applicationId`:** `__________`
- **Your Final App Name:** `__________`

---

## 5. Google Play Developer Account, Signing & Closed Testing
- **Upload Keystore:** Create a permanent `.jks` upload keystore (keep backups safely outside Git) and enroll in **Play App Signing**. Never upload a `debug`-signed `.aab`.
- **14-Day Closed Testing Requirement:** Personal developer accounts created after Nov 2023 must run a closed test with **12+ opted-in testers for 14 continuous days** before applying for production access.
- **Your Status:**
  - Personal or Organization account? `[ ] Personal` / `[ ] Organization`
  - Upload keystore created locally? `[ ] Yes` / `[ ] Not yet`
  - 12+ testers lined up? `[ ] Yes` / `[ ] Working on it`

---

## 6. Foreground Service Declaration (Android 14 / 15 / 16)
- **Current state:** Uses `mediaProcessing` on API 35+ and `dataSync` strictly scoped to `maxSdkVersion="34"` for Android 14 fallback.
- **Research / Play Console task:** Confirm you can record a short **demo video** showing a user tapping Convert/Merge → persistent notification with progress & Cancel button → completion, in case Play Console requests verification.
- **Your Status / Notes:** `__________`

---

## 7. Data Safety, Content Rating (IARC) & Target Audience
- **Content Rating:** Complete the IARC questionnaire (Utility / Productivity / Video Tools — no user-generated social feed).
- **Target Age Group:** Select **13+** or **18+** (avoid targeting children under 13 unless you specifically comply with Google Play **Families Policy** + child-directed ad settings).
- **Privacy Policy Hosting:** Must be a live public HTTPS URL (currently `https://github.com/Samir2738/local-hls-studio/blob/main/PRIVACY_POLICY.md`, or your own website URL — confirm it matches your developer contact email).
- **Your Support Email (for Play listing & Privacy Policy):** `__________`
- **Your Target Age Group:** `[ ] 13+` / `[ ] 18+`

---

## 8. Taxes, Payouts & India Developer Compliance *(For AdMob / Play Revenue)*
- **Google AdMob / AdSense Payments (India):**
  - **PAN card** + **US Tax Form (W-8BEN)** inside AdSense/AdMob (reduces US withholding under India–US tax treaty).
  - **Bank account with SWIFT/IFSC** for USD/INR wire payouts + **FIRCs / e-FIRA** records if needed for accounting.
  - **GST registration:** Research with a CA whether your annual aggregate turnover (including export of services / AdMob revenue) requires GST registration and LUT filing for zero-rated service exports.
- **Your Status / Notes:** `__________`

---

## 9. Terms of Service & User-Content Responsibility
- Include a short clause in your Terms / Privacy Policy confirming that:
  - Users are solely responsible for owning rights/permission to videos they convert or merge.
  - Output file sizes, hardware encoder support, and conversion speed depend on the user's device.
  - Keep a note explaining that temporary preview/merge files remain inside app cache and are cleared automatically on close, cancel, or completion.
- **Your Decision:** `[ ] Add TERMS.md / link inside About sheet` / `[ ] Skip for v1`

---

## 10. Optional Future Monetization Check (One-Time "Pro" Unlock)
- If you later add a **one-time Pro unlock** (remove ads permanently) via **Google Play Billing**:
  - Verify Play Store merchant account setup, refund policy, and GST/Play Billing tax handling.
- **Your Decision:** `[ ] Rewarded Ads only for launch` / `[ ] Rewarded Ads + One-Time Pro Unlock`
