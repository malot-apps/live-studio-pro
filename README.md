# Live Studio Pro

[![Android Build & Release APK](https://github.com/malot-apps/live-studio-pro/actions/workflows/android-build.yml/badge.svg)](https://github.com/malot-apps/live-studio-pro/actions/workflows/android-build.yml)

## Download Latest APK

[**Download LiveStudioPro.apk (Latest Rolling Release)**](https://github.com/malot-apps/live-studio-pro/releases/latest/download/LiveStudioPro.apk)

Permanent URL:
```text
https://github.com/malot-apps/live-studio-pro/releases/latest/download/LiveStudioPro.apk
```

- **Release Tag**: `latest` (permanent rolling release — updated automatically on every passing push to `main`)
- **Asset Name**: `LiveStudioPro.apk` (replaces the previous asset cleanly)
- **Signing**: Uses the repository's stable release keystore secrets so future updates install in place over existing installs
- **Minimum OS**: Android 7.0 (API 24); full Android 10–16+ compatibility (`targetSdk 37`)

### Installation Instructions

1. Download **`LiveStudioPro.apk`** from the permanent link above.
2. On your Android device, allow **Install unknown apps** for your browser or file manager when prompted.
3. Tap **`LiveStudioPro.apk`** to install (or install over USB via ADB):
   ```bash
   adb install -r LiveStudioPro.apk
   ```
4. Launch **Live Studio Pro**, grant Camera / Microphone / Notification permissions when prompted, and configure your Facebook RTMPS Server URL and Stream Key in the **Stream** tab.

---

**Live Studio Pro** is a native Android live streaming studio built with **Kotlin**, **Jetpack Compose**, **CameraX**, **MediaProjection**, **MediaCodec (H.264 / AAC-LC)**, and a direct TCP/TLS **RTMP / RTMPS** publishing engine — **no VPS or cloud streaming relay required**.

> **Audit & Verification Honesty Note:**
> - The referenced repository (`https://github.com/malot-apps/live-studio-pro`) was not accessible from this build container, so all fixes, automated tests, and CI/CD updates were applied directly to the Android project in this workspace.
> - Wire-level RTMP handshake, AMF0 framing, chunking, `PingRequest`→`PingResponse`, FLV/AVCC sequence headers, Annex-B→AVCC conversion, and monotonic A/V timestamps are **verified by automated unit and local TCP loopback integration tests** (`:app:testDebugUnitTest`).
> - **A live broadcast test against real Facebook Live ingest (`rtmps://live-api-s.facebook.com:443/rtmp/`) and publishing/verifying the remote GitHub release asset URL cannot be executed inside this offline container** without pushing to GitHub with signing secrets and broadcasting with a real Facebook Stream Key on an Android device.

## Root Causes Fixed for Facebook Live Publishing

1. **H.264 SPS/PPS Extraction & AVC Sequence Header**: Extracts NAL types 7 (SPS) and 8 (PPS) from separate `csd-0`/`csd-1`, combined Annex-B `csd-0`, or `BUFFER_FLAG_CODEC_CONFIG` output buffers, and writes a valid ISO/IEC 14496-15 `AVCDecoderConfigurationRecord`.
2. **Annex-B → AVCC & Slice Filtering**: Strips `AUD (9)`, `SPS (7)`, `PPS (8)`, and `FILLER (12)` NAL units from media tags, auto-detects `IDR (5)` keyframes, and drops empty non-slice tags instead of transmitting invalid 5-byte AVC packets.
3. **RTMP Chunking, Keep-Alive & Flow Control**: Assigns dedicated chunk stream IDs (`control=2`, `command=3`, `metadata=4`, `audio=5`, `video=6`), negotiates `Window Acknowledgement Size` (`2_500_000`), sends `type="nonprivate"` + `objectEncoding=0.0` in `connect`, runs a live background reader thread answering server `PingRequest (6)` with `PingResponse (7)`, and enforces strict monotonic per-track timestamps.
4. **RTMPS TLS Hostname Verification**: Enables `HTTPS` endpoint identification on `SSLSocket` connections for port 443 RTMPS ingest.
5. **MediaCodec Stride / SliceHeight & Keyframe Delivery**: Honors hardware encoder `KEY_STRIDE` and `KEY_SLICE_HEIGHT` during NV12/I420 conversion, prefers hardware encoders with software fallback, requests an immediate sync frame, enforces a 2-second GOP, and waits for an actual IDR keyframe as the first video frame.
6. **AAC-LC Audio Sync**: Uses exact sample-counted PTS timestamps, strips ADTS headers if emitted by an encoder, and provides a valid `AudioSpecificConfig` fallback (`[0x12, 0x10]` for 44.1 kHz stereo).
7. **Honest `LIVE` State & Real Diagnostics**: Stays in `Connecting` until the AVC Sequence Header and first IDR keyframe are transmitted over the RTMP socket; the **Stream** tab displays real counters (`AVC HDR`, `AAC HDR`, `KEYFRAMES`, `AAC PKTS`, `PINGS`, and active encoder info).

## Features

- **Direct Phone-Based RTMP / RTMPS Broadcasting**: Raw TCP/TLS publishing directly from Android — no VPS or cloud relay.
- **Automatic Reconnection & Connection Monitoring**: Exponential-backoff auto-retry (up to 5 attempts) for transient drops, while surfacing non-retryable auth/stream-key rejections clearly.
- **Real Video Sources**:
  - **Screen / App Capture** via Android `MediaProjection` + `VirtualDisplay` + `ImageReader` (Android 14+ compliant).
  - **Front & Rear Camera** via `CameraX` with automatic orientation rotation and front-camera mirroring.
  - **Local Image Source** via zero-permission Android Photo Picker (`PickVisualMedia`).
  - **Facebook Live URL / Embed Preview** via hardened, HTTPS-allowlisted WebView (**preview only** — not fed into the RTMP encoder).
- **Live Composition & Overlay Layers**: Zoom, pan X/Y, rotate, horizontal flip, L/T/R/B crop, and draggable/pinch-zoomable/rotatable Text, Lower Third, Watermark, Logo, and Image Overlay layers.
- **Output Formats**: `16:9` (1280×720), `9:16` (720×1280), and `1:1` (720×720) with configurable bitrate (`1.5M`–`6M`), FPS (`24`/`30`/`60`), and AAC audio bitrate (`64k`–`192k`).
- **Security**: Stream keys encrypted at rest with **Android Keystore (`AES-256-GCM`)**, backups disabled (`allowBackup="false"`), and stream keys redacted from logs.

## Honest Limitations (Facebook Embed vs. RTMP)

- A Facebook `<iframe>` embed or `facebook.com` video URL **cannot** be read as a raw video stream because of Facebook's `X-Frame-Options`, CSP, login walls, and DRM protections.
- The **Facebook Embed** source loads strictly inside a sandboxed **preview-only** WebView (`https://www.facebook.com/plugins/video.php`). It is **not** captured directly by the RTMP encoder.
- Use Android **Screen / App Capture** (`MediaProjection`) to capture another app window, or **Camera** / **Local Image** for native compositing.

## Permissions

- `INTERNET` / `ACCESS_NETWORK_STATE`: Direct RTMP/RTMPS broadcast and handshake testing.
- `CAMERA` (runtime): Required only when using Rear/Front Camera sources.
- `RECORD_AUDIO` (runtime): Required for AAC-LC microphone audio capture.
- `POST_NOTIFICATIONS` (runtime, Android 13+): Persistent foreground broadcast notification with Stop control.
- `FOREGROUND_SERVICE_*`: Keeps capture/streaming active when switching apps.
- No broad storage permissions are requested — media selection uses the zero-permission Android Photo Picker.

## Build & GitHub Actions Release Setup

### Local Build & Tests
```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

### Signed Release Build (Local)
```bash
export KEYSTORE_PATH=/path/to/my-upload-key.jks
export STORE_PASSWORD=your_store_password
export KEY_PASSWORD=your_key_password
./gradlew :app:assembleRelease
```

### GitHub Actions Rolling Release (`latest`)
`.github/workflows/android-build.yml` runs on every push to `main`:
1. Runs `./gradlew :app:testDebugUnitTest --stacktrace` (fails fast if any unit, FLV, H.264, or RTMP loopback test fails).
2. Decodes the stable signing keystore from repository secrets (**never committed to git**):
   - `KEYSTORE_BASE64`: Base64-encoded `.jks` keystore (`keyAlias = "upload"`)
   - `STORE_PASSWORD`: Keystore password
   - `KEY_PASSWORD`: Key password
3. Builds `LiveStudioPro.apk` (signed release when secrets are configured; debug fallback with a clear warning otherwise).
4. Uploads `LiveStudioPro.apk` as a workflow artifact and replaces the `LiveStudioPro.apk` asset on the permanent **`latest`** GitHub Release.

To generate `KEYSTORE_BASE64` locally without committing secrets:
```bash
base64 -w 0 my-upload-key.jks
```

## Troubleshooting

- **Connects and gets `Publish.Start`, but Facebook shows offline**: Verify the **Stream** tab shows `AVC HDR: SENT`, `KEYFRAMES > 0`, and `AAC HDR: SENT` (when audio is enabled). Facebook Live requires RTMPS on port `443` (`rtmps://live-api-s.facebook.com:443/rtmp/`), a 2-second keyframe interval, and a fresh single-use or persistent stream key.
- **"Broadcast rejected (BadName / Failed)"**: Your Facebook Stream Key is invalid, expired, or already used. Generate a fresh key in Facebook Live Producer.
- **Screen capture stops when locking screen**: Expected Android 14/15+ privacy behavior. Unlock and restart Screen Capture from **Sources**.
- **No audio in stream**: Grant Microphone permission in Android Settings → Apps → Live Studio Pro → Permissions, and confirm **Include Microphone Audio** is toggled on in the **Stream** tab.
- **Slow or dropped frames**: Lower video bitrate to `1500`–`2500 kbps` or FPS to `24`/`30` in the **Canvas** tab when on mobile data.
- **Facebook embed renders blank**: Private, group, age-gated, or `fb.watch` shortlinks cannot render inside an unauthenticated WebView. Use a public `https://www.facebook.com/.../videos/...` URL.
- **Update fails to install ("App not installed as package conflicts")**: The previously installed APK was signed with a different key. Uninstall the old build once, then ensure GitHub Actions uses your single stable `KEYSTORE_BASE64` secret for all future releases.
