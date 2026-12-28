# Live Studio Pro

**Live Studio Pro** is a native Android live streaming studio built with **Kotlin**, **Jetpack Compose**, **CameraX**, **MediaProjection**, **MediaCodec (H.264 / AAC-LC)**, and a direct TCP/TLS **RTMP / RTMPS** publishing engine — no VPS or cloud streaming relay required.

> **Important Note:** The referenced repository URL (`https://github.com/malot-apps/live-studio-pro`) was not publicly accessible during this audit, so all auditing, hardening, testing, and CI/CD setup were applied to the **Live Studio Pro** Android project in this workspace.

## Features

- **Direct Phone-Based RTMP / RTMPS Broadcasting**: Raw TCP/TLS RTMP v3 handshake, AMF0 command exchange (`connect`, `releaseStream`, `FCPublish`, `createStream`, `publish`, `@setDataFrame` / `onMetaData`), and FLV packet publishing directly from Android.
- **Automatic Reconnection & Connection Monitoring**: Exponential-backoff auto-retry (up to 5 attempts) for transient network drops, while distinguishing non-retryable auth/stream-key rejections. Real-time bitrate, FPS, frame count, dropped frames, bytes sent, and diagnostic log.
- **Real Video Sources**:
  - **Screen / App Capture** via Android `MediaProjection` + `VirtualDisplay` + `ImageReader` (with Android 14+ foreground service callback support).
  - **Front & Rear Camera** via `CameraX` with automatic orientation rotation and front-camera mirroring.
  - **Local Image Source** via zero-permission Android Photo Picker (`PickVisualMedia`).
  - **Facebook Live URL / Embed Preview** via hardened, HTTPS-allowlisted WebView (**preview only** — see limitations below).
- **Live Composition & Overlay Layers**:
  - Real-time source transforms: **zoom, pan X/Y, rotate, horizontal flip, and L/T/R/B crop**.
  - Draggable, pinch-to-zoom, rotatable overlay layers: **Text**, **Lower Third**, **Watermark**, **Logo**, and **Image Overlay**.
  - Z-order stack controls, visibility toggle, lock/unlock, duplicate, delete, opacity, font size, backdrop pill, and accent color swatches.
- **Output Formats & Encoder Profiles**: `16:9` (1280×720), `9:16` (720×1280), and `1:1` (720×720) with configurable video bitrate (`1.5M`–`6M`), FPS (`24`/`30`/`60`), and AAC audio bitrate (`64k`–`192k`).
- **Secure Credential Storage**: Facebook RTMP Stream Keys are encrypted at rest using **Android Keystore (`AES-256-GCM`)**, backups are disabled (`allowBackup="false"`), and stream keys are redacted from diagnostic logs.
- **Foreground Service & Lifecycle**: Android 14/15/16 compliant `BroadcastForegroundService` with dynamic permission-checked types (`mediaProjection`, `camera`, `microphone`, `dataSync`), wake lock, persistent notification, and Stop action.
- **Adaptive OBS-Inspired UI**: Dark broadcast console that adapts cleanly between phones (`NavigationBar`) and tablets/foldables (`NavigationRail` + split stage/inspector).

## Honest Limitations (Facebook Embed vs. RTMP)

- A Facebook `<iframe>` embed or `facebook.com` video URL **cannot** be treated as a raw, directly accessible video stream because of Facebook's `X-Frame-Options`, CSP, login walls, and DRM protections.
- The **Facebook Embed** source loads strictly inside a sandboxed **preview-only** WebView (`https://www.facebook.com/plugins/video.php`). It is **not** mixed directly into the outgoing RTMP encoder.
- To include public playback or another app window in your live broadcast, use Android **Screen / App Capture** (`MediaProjection`). For native compositing, use **Camera** or **Local Image**.

## Requirements & Permissions

- **Minimum OS**: Android 7.0 (API 24); full Android 10–16+ compatibility (`targetSdk 37`).
- **Permissions**:
  - `INTERNET` / `ACCESS_NETWORK_STATE`: Direct RTMP/RTMPS broadcast and handshake testing.
  - `CAMERA` (runtime): Required only when using Rear/Front Camera sources.
  - `RECORD_AUDIO` (runtime): Required for AAC-LC microphone audio capture.
  - `POST_NOTIFICATIONS` (runtime, Android 13+): Displays the active foreground broadcast notification with Stop control.
  - `FOREGROUND_SERVICE_*`: Keeps active capture/streaming alive when switching apps.
  - **No broad storage permissions** are requested — media selection uses the zero-permission Android Photo Picker.

## Build & Installation

### Build Debug APK locally
```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

### Build Signed Release APK
Set these environment variables (or configure GitHub Actions secrets) and run:
```bash
export KEYSTORE_PATH=/path/to/my-upload-key.jks
export STORE_PASSWORD=your_store_password
export KEY_PASSWORD=your_key_password
./gradlew :app:assembleRelease
```
Output APK: `app/build/outputs/apk/release/app-release.apk`

### Install on an Android Phone
1. Enable **Install unknown apps** for your file manager or browser (or enable **USB debugging** for ADB).
2. Transfer `app-debug.apk` (or signed `app-release.apk`) to your phone and tap it to install — **or** via ADB:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

## GitHub Actions CI

`.github/workflows/android-build.yml` automatically:
1. Runs all unit and Robolectric tests (`:app:testDebugUnitTest`).
2. Builds and uploads `LiveStudioPro-debug-apk` as a downloadable artifact on every push/PR.
3. Builds and uploads `LiveStudioPro-release-apk` whenever repository secrets `KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` are configured.

## Troubleshooting

- **"Broadcast rejected (BadName / Failed)"**: Your Facebook Stream Key is invalid, expired, or single-use. Generate a fresh key in Facebook Live Producer.
- **Screen capture stops when locking screen**: Expected Android 14/15+ privacy behavior. Unlock and restart Screen Capture from Sources.
- **No audio in stream**: Grant Microphone permission in Android Settings → Apps → Live Studio Pro → Permissions, and ensure **Include Microphone Audio** is toggled on in the **Stream** tab.
- **Slow or dropped frames**: Lower video bitrate to `1500`–`2500 kbps` or FPS to `24`/`30` in the **Canvas** tab when on mobile data.
- **Facebook embed renders blank**: Private, group, age-gated, or `fb.watch` shortlinks cannot render inside an unauthenticated WebView. Use a public `https://www.facebook.com/.../videos/...` URL.
