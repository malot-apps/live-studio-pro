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
> - The referenced repository (`https://github.com/malot-apps/live-studio-pro.git`) and **`Dadu Studio.apk`** were **not accessible / not present** in this offline build container, so no binary inspection of `Dadu Studio.apk` could be performed and no remote Git push could be executed. All upgrades, modular engines, automated tests, and CI/CD updates were built cleanly inside this workspace.
> - Wire-level RTMP handshake, AMF0 framing, chunking, `PingRequest`→`PingResponse`, FLV/AVCC sequence headers, Annex-B→AVCC conversion, monotonic A/V timestamps, HLS URL validation, playlist/Stop-at-End/Loop transitions, rotation metadata orientation, GOP clamping, Facebook presets, and no-video diagnosis are **verified by automated unit and local TCP loopback integration tests** (`:app:testDebugUnitTest`).
> - **A live broadcast test against real Facebook Live ingest (`rtmps://live-api-s.facebook.com:443/rtmp/`) and publishing/verifying the remote GitHub release asset URL cannot be executed inside this offline container** without pushing to GitHub with signing secrets and broadcasting with a real Facebook Stream Key on an Android device.

## Root Causes Fixed for Facebook Live Publishing

1. **Screen Capture (`MediaProjection` → `ImageReader`)**: Calls `buffer.rewind()` before reading, uses safe row-by-row RGBA copying when `rowStride` contains padding bytes (fixing silent `Buffer not large enough` drops on Android 13/14 GPUs), and counts real captured frames and errors so you can prove frames reach the encoder.
2. **Hardware Encoder Compatibility (`MediaCodec`)**: Prefers `COLOR_FormatYUV420Flexible` via `getInputImage()` (exact per-plane `rowStride`/`pixelStride`), fixes odd-slice `NV12`/`I420` buffer sizing, enforces strict capacity checks (never truncates chroma), prefers hardware encoders with software fallback, and uses a 2-second GOP with immediate sync-frame request.
3. **H.264 SPS/PPS, NAL Units & FLV Muxing**: Extracts SPS (NAL 7) and PPS (NAL 8) from separate `csd-0`/`csd-1`, combined Annex-B `csd-0`, or `BUFFER_FLAG_CODEC_CONFIG`, strips `AUD`/`SPS`/`PPS`/`FILLER`, drops empty tags, and validates every `AVCDecoderConfigurationRecord` and 4-byte AVCC length prefix before transmission.
4. **RTMPS Reader, Cumulative Acknowledgements & Keep-Alive**:
   - Fixes a critical bug where `SocketTimeoutException` inside the background reader terminated healthy broadcasts after 30 seconds of server silence.
   - Fixes RTMP `Acknowledgement (3)` to send the **cumulative** total byte count received (per RTMP spec §5.4.3) instead of a reset delta.
   - Answers server `PingRequest (6)` with `PingResponse (7)`, handles extended-timestamp `fmt=3` continuations, sends `FCUnpublish` before `deleteStream` on clean stop, and enforces `HTTPS` TLS hostname verification on port 443.
5. **Separate Connection / Publish / Media-Transmission States**: `NetStream.Publish.Start` moves the app to **`PUBLISHING`** (NOT `LIVE`). The app only enters **`LIVE`** after a validated AVC Sequence Header, a valid IDR keyframe, and real media bytes are written to the socket. If no video packets transmit for >5s while `LIVE`, media status switches to **`STALLED`**.
6. **Full Pipeline Diagnostics (Key-Safe)**: Exposes captured frames, queued/encoded frames, video/audio packets, keyframes, dropped/skipped frames, video/audio/total bytes, AVC/AAC header status, SPS/PPS sizes and profile/level, pings/acks, last video/audio timestamps, encoder errors, and RTMP failures — with stream keys encrypted at rest and redacted from logs and error messages.

## Features

- **Direct Phone-Based RTMP / RTMPS Broadcasting**: Raw TCP/TLS publishing directly from Android — no VPS or cloud relay.
- **Automatic Reconnection & Connection Monitoring**: Exponential-backoff auto-retry (up to 5 attempts) for transient drops, while surfacing non-retryable auth/stream-key rejections clearly.
- **Real Video Sources**:
  - **Local Video (MP4) & Playlist** via zero-permission Android Photo Picker (`PickMultipleVisualMedia` `VideoOnly`), decoded with **Jetpack Media3 (`ExoPlayer`)**, supporting **portrait & landscape orientation**, **play/pause/seek/prev/next**, reorder/remove, **Stop-at-End** (graceful RTMP finish), **Loop**, and **Next Track** modes, plus real **PCM audio tapping** into the AAC-LC encoder.
  - **M3U8 / HLS Stream** via **Jetpack Media3 (`media3-exoplayer-hls`)** with upfront URL validation, HTTPS recommendation, and live frame/audio re-encoding to RTMP.
  - **Screen / App Capture** via Android `MediaProjection` + `VirtualDisplay` + `ImageReader` (Android 14+ compliant).
  - **Front & Rear Camera** via `CameraX` with automatic orientation rotation and front-camera mirroring.
  - **Local Image Source** via zero-permission Android Photo Picker (`PickVisualMedia`).
  - **Facebook Live URL / Embed Preview** via hardened, HTTPS-allowlisted WebView (**preview only** — not fed into the RTMP encoder).
- **Live Composition & Overlay Layers**: Zoom, pan X/Y, rotate, horizontal flip, L/T/R/B crop, and draggable/pinch-zoomable/rotatable Text, Lower Third, Watermark, Logo, and Image Overlay layers.
- **Output Formats & Facebook Presets**: `16:9` (1280×720), `9:16` (720×1280), and `1:1` (720×720) with configurable bitrate (`1.5M`–`6M`), FPS (`24`/`30`/`60`), audio bitrate (`64k`–`192k`), **keyframe interval / GOP (`1s`–`4s`)**, and one-tap **Facebook Live presets** (`720p30`, `720p HQ`, `720p60`, `9:16 Live`, `Low BW`).
- **Actionable Diagnostics**: Real-time counts for captured/decoded/queued/encoded frames, decoder/encoder/RTMP errors, AVC/AAC headers, keyframes, bytes sent, pings/acks, and a live **Diagnosis** banner explaining the exact bottleneck when Facebook receives no video.
- **Security**: Stream keys encrypted at rest with **Android Keystore (`AES-256-GCM`)**, backups disabled (`allowBackup="false"`), and stream keys redacted from logs.

## Streaming Engine Evaluation: Pedro `RootEncoder` vs. Custom RTMP Engine

We evaluated **`com.github.pedroSG94.RootEncoder:library:2.8.2`** (latest stable via JitPack):
- **Why we kept and extended our hardened direct RTMP/RTMPS engine (`RtmpClient` + `FlvMuxerHelper` + `MediaCodec`)**:
  1. **JitPack dependency risk**: Adding JitPack introduces an external non-Google Maven dependency that is blocked or brittle in restricted CI/container builds, whereas **AndroidX Media3 (`1.11.2`)** resolves cleanly from `google()`.
  2. **Strict state gating & diagnostics**: `RootEncoder` encapsulates its own encoder/RTMP session and does not directly expose our exact pipeline telemetry (`avcSeqHeaderSent`, `spsSizeBytes`, `ppsSizeBytes`, `acksSent`, `pingsAnswered`, `skippedEmptyTags`, `Publishing` vs. `Live` vs. `Stalled` transitions, and cumulative RTMP spec §5.4.3 `Acknowledgement` verification).
  3. **Seamless scene compositing**: Our `FrameCompositor` blends live overlays, crops, rotations, flips, and **Media3 MP4/HLS decoded frames** uniformly across Screen Share, Camera, Image, Local MP4, and HLS without maintaining duplicate RTMP stacks.
  4. **Verified by loopback tests**: Our custom `RtmpClient` + `FlvMuxerHelper` already passes automated local TCP loopback handshake/AMF0/chunking/keep-alive/FCUnpublish/redaction tests.
- **When to reconsider Pedro**: If future releases require Enhanced-RTMP HEVC/H.265 publishing, SRT, or RTSP output, `RootEncoder` can be added as an optional transport module once JitPack access and end-to-end device ingest testing are enabled.

## Changelog

### v2.3 (Current)
- **Facebook Embed-to-Live Separation (`Preview Mode` vs. `Live Input`)**: Explicitly separated sandboxed WebView preview (`PREVIEW_ONLY`, never encoded into RTMP) from real Android `MediaProjection` capture (`LIVE_SCREEN_CAPTURE`) in `SourcesAndFacebookPanel` and `StudioCanvasStage`. Added a hard **Go Live guard** in both `StudioViewModel` and `LiveBroadcastEngine` so attempting to broadcast while on `FACEBOOK_EMBED` without active Screen Capture refuses to transmit a blank standby canvas and prompts the user to switch to **Live Input**.
- **URL Classification, Login-Wall Detection & External Unwrapping**: Upgraded `FacebookEmbedParser` to support `fb.gg`, detect `Group / Private`, `Share Link`, `Reel`, `Watch`, `Public Video / Live`, and `Video Plugin` categories, flag login-walled URLs (`likelyLoginRestricted`), block unsafe WebView attempts on shortlinks/private paths, and unwrap `video.php?href=...` so **`1. Open in Facebook / Browser`** launches the actual video page securely (`https://` allowlist).
- **Android 10+ Internal Audio Capture & Mixing (`AudioPlaybackCapture`)**: Added `CaptureAudioSource` (`App + Mic`, `App Audio`, `Mic Only`) inside `LiveBroadcastEngine`, capturing permitted internal playback audio via `AudioPlaybackCaptureConfiguration` (`USAGE_MEDIA`, `USAGE_GAME`, `USAGE_UNKNOWN`) mixed in real time with Microphone and BGM PCM streams, plus silent-buffer detection for apps that block internal capture (`ALLOW_CAPTURE_BY_NONE`).
- **DRM / `FLAG_SECURE` Blank-Frame Detection & Lifecycle Hardening**: Added zero-allocation `ScreenCaptureAnalyzer` (6×6 luminance sampling inside `ImageReader`) to flag `PROTECTED_OR_BLANK` on consecutive black frames with stage overlay and diagnostics warnings. Added explicit `ScreenCaptureState` handling for consent cancellation (`DENIED`), `BroadcastForegroundService` `SecurityException` reporting (`ERROR`), and system-initiated `MediaProjection.Callback.onStop()` (`STOPPED_BY_SYSTEM`), plus prevented WebView reloads on recomposition and fixed `setActiveSource(FACEBOOK_EMBED)` so it no longer tears down an active capture session.
- **Updated Telemetry & Added `FacebookEmbedToLiveTest.kt`**: Added `CAPTURE` and `AUDIO SRC` readouts in `StreamAndMonitorPanel`, `PREVIEW ONLY • NOT LIVE` / `LIVE CAPTURE` / `PROTECTED / BLANK` stage badges, and 11 new automated tests covering `fb.gg`/groups/share/reel/watch/iframe parsing, DRM/black-frame & silent-PCM analysis, diagnostics, Go Live guard, capture lifecycle transitions, and `FrameCompositor` overlay blending on captured frames. *(Note: Real Facebook Live ingest and DRM-protected apps still require testing on a physical Android device.)*

### v2.2
- **Preview-to-RTMP Graphics Parity**: Fixed `FrameCompositor` and `StudioCanvasStage` so **Ticker** layers respect selected animations (`Scroll`, `Static`, `Breathe`) instead of forcing continuous scrolling, share identical marquee offset math (`StudioGraphicsMath.computeTickerOffsetX`), respect backdrop toggles (`showBackground`) with drop-shadow fallback over bright video, add a top accent hairline, and compute contrast-safe badge ink (`pickContrastForeground`). Fixed **Lower Third** backdrop toggle parity and added live **Image / Logo edge crop** preview matching the encoded RTMP frame.
- **Compositor Performance & Heap Safety**: Upgraded `FrameCompositor` image caching to a true access-order LRU `LinkedHashMap` (max 12 bitmaps) with negative URI caching, **2-pass `inJustDecodeBounds` + `inSampleSize` decoding** (`maxDim = 1280`), and reused `Path`/`RectF`/shadow `Paint` objects to cut per-frame GC allocations during 60fps encoding.
- **Auto-Synced Scene-Specific Graphics**: Editing, adding, aligning, reordering, or deleting overlays now automatically syncs into the active scene and persists both `layers` and `scenes` to DataStore — no manual save required before switching scenes.
- **Pro Graphics Panel & Templates**: Added an **Active Scene** banner (`SCENE GRAPHICS • <SCENE>`) clarifying that overlays render directly into encoded RTMP & MP4 output, one-tap **Broadcast Templates** (`Breaking`, `Presenter`, `LIVE Bug`, `Promo`), **Quick Position Alignment** chips (`TL`, `Top`, `TR`, `Center`, `BL`, `Bottom`, `BR`), accessible **`48.dp` color swatch targets** with Accent (Lower Third + Ticker), Text, and Backdrop presets, and **Edge Crop sliders** for Logos & Images.
- **Live Monitor HUD & Bezel Tally**: Added a preview-only top-right telemetry HUD inside the stage bezel (`kbps • fps • drop` while `LIVE`, or `PUBLISHING`/`CONNECTING`/`RETRY` badge) with dynamic tally bezel border color, and migrated `CameraXLivePreview` to `androidx.lifecycle.compose.LocalLifecycleOwner`.
- **Added `BroadcastGraphicsTest.kt`**: Covers Ticker marquee math, contrast ink selection, `inSampleSize` downsampling, safe alignment bounds, and pixel-level `FrameCompositor` verification for Lower Third accent bars, backdrop toggling, Ticker `SCROLL` vs `NONE` animation parity, cached logo edge cropping, scene-specific graphic switching, and hidden-layer skipping.

### v2.1
- **Android SAF Playlist Import & Persistence**: Switched multi-MP4 import to `ActivityResultContracts.OpenMultipleDocuments()` with `takePersistableUriPermission`, saving duration, resolution, rotation, file size (`OpenableColumns.SIZE`), and cached JPEG thumbnails across app restarts. Startup URI verification flags moved/deleted/revoked files as `MISSING` and auto-skips them cleanly.
- **Gapless ExoPlayer Queueing & Anti-Black-Frame Hold**: Upgraded `LocalVideoEngine` to queue the entire playlist via `ExoPlayer.setMediaSources(...)` with `onMediaItemTransition(...)`, `REPEAT_MODE_ALL` (**Loop All**), `REPEAT_MODE_ONE` (**Loop One**), and `REPEAT_MODE_OFF` (**Play Once** / **Stop at End**). Holds the last decoded frame during transitions so the H.264 RTMP stream never flashes black frames.
- **Playlist Timeline & Drag-and-Drop Reordering**: Added a proportional clip timeline bar with live progress fill, drag handle reordering (`detectVerticalDragGestures`), rename dialog, **Verify Files** button, `MISSING` warning banner/badges, and large `48.dp–56.dp` broadcast transport controls.
- **Zero-Restart Live Scene Switching & Per-Scene Config**: Each scene now stores its **video source, playback mode, optional linked playlist clip, PiP layout, and output format**. Switching scenes updates sources, overlays, PiP, and playback mode instantly without restarting the RTMP connection (output resolution stays locked while live to prevent encoder/RTMP reconnects). Added `ACTIVE` pill badge, top-bar scene indicator, and `SceneConfigDialog`.
- **Added `PlaylistAndSceneTest.kt`**: Covers drag-and-drop reordering, `Loop All` / `Loop One` / `Play Once` / `Stop at End`, missing-file auto-skip, metadata formatting, DataStore JSON round-trip persistence, and **multi-clip RTMP loopback timestamp continuity on a single publish session**.

### v2.0
- **5-Tab Professional Broadcast Console**: Reorganized navigation into **`Scenes`**, **`Sources`**, **`Graphics`**, **`Audio`**, and **`Stream`** with responsive Compact (phone `NavigationBar`) and Expanded (tablet `NavigationRail` + split deck) layouts.
- **Multi-Scene Switcher & Dashboard**: Starter scenes (`Main Live`, `Screen + PiP`, `Intermission`) with instant 1-tap live switching, create/save/rename/duplicate/delete, and live Studio Overview pills (`NETWORK`, `SCENE`, `REC`).
- **Picture-in-Picture & Split Layouts**: Corner CameraX PiP overlays (`BR`, `BL`, `TR`, `TL`) and `Side-by-Side` split layout with adjustable PiP scale, rendered live in both preview and H.264 output.
- **Broadcast Graphics & Animations**: Added scrolling **`Ticker`** news-style marquee bar with accent badge, plus deterministic **`Pulse`**, **`Float`**, **`Breathe`**, and **`Scroll`** animations with adjustable speed (`0.5×–2.5×`).
- **Video Thumbnails**: Real cached JPEG thumbnails extracted via `MediaMetadataRetriever` and rendered in the playlist with Coil.
- **Master Audio Mixer & Background Music Deck**: Independent gain sliders for **Microphone**, **Video/HLS**, and **Background Music** (loaded via zero-permission `OpenDocument` SAF picker) mixed in real-time PCM-16 (`StudioGraphicsMath.mixPcm16`) into the AAC-LC encoder.
- **Local MP4 Recording (`MediaMuxer`)**: Shares the existing H.264/AAC hardware encoders (zero duplicate encoder) to record **either standalone** (no RTMP required) **or simultaneously while streaming live**. Saved clips support **Play** and **Share** via `FileProvider` and in-app delete.
- **Real Network Monitor**: Live `ConnectivityManager.NetworkCallback` telemetry reporting transport (`Wi-Fi`, `Cellular`, `Ethernet`, `Offline`), metered warning, quality badge, and link bandwidth estimate.
- **Explicit Scheduled Stream / Record**: Countdown scheduler (`1m`–`60m`) for **Go Live**, **Start Recording**, or **Notify Only**, with high-priority notification alert.
- **Added `StudioProFeaturesTest.kt`**: Covers animation math, PiP bounds, PCM-16 mixing/clipping/mute, network quality thresholds, and v2.0 model defaults.

### v1.1
- Added **Local Video (MP4) source & playlist manager** using zero-permission `PickMultipleVisualMedia` (`VideoOnly`) and **Media3 ExoPlayer** decoding with real portrait/landscape metadata extraction (`MediaMetadataRetriever`).
- Added **Stop-at-End**, **Loop**, and **Next Track** playback modes (Stop-at-End triggers a graceful `FCUnpublish` + `deleteStream` broadcast finish).
- Added **M3U8 / HLS stream source** (`media3-exoplayer-hls`) with `HlsUrlValidator` and real PCM audio tapping into the AAC-LC encoder (`PcmAudioTapProcessor`).
- Added configurable **Keyframe Interval (GOP `1s`–`4s`)** and **Facebook Live presets** (`720p30`, `720p HQ`, `720p60`, `9:16 Live`, `Low BW`).
- Added **decoder diagnostics** (`DECODED`, `DEC ERRS`, `GOP / SRC`, `lastDecoderError`) and live `diagnoseNoVideoReason()` diagnostics card.
- Updated GitHub Actions workflow to publish both **versioned `v*` releases** and the permanent rolling **`latest`** release.
- Added `LocalVideoAndHlsTest.kt` covering HLS validation, playlist transitions, rotation orientation, GOP clamping, presets, and no-video diagnosis.

### v1.0
- Fixed Facebook RTMPS publishing root causes: `ImageReader` `rewind()`/padded `rowStride`, `COLOR_FormatYUV420Flexible`, Annex-B→AVCC filtering, cumulative RTMP `Acknowledgement (3)`, `SocketTimeoutException`-safe keep-alive, `PingRequest`→`PingResponse`, `FCUnpublish`, strict `Connecting`→`Publishing`→`Live` gating, AES-256-GCM key encryption, and loopback test suite.

## Honest Limitations (Facebook Embed, RTMP & Scheduling)

- A Facebook `<iframe>` embed or `facebook.com` video URL **cannot** be read as a raw video stream because of Facebook's `X-Frame-Options`, CSP, login walls, and DRM protections.
- The **Facebook Embed** source loads strictly inside a sandboxed **preview-only** WebView (`https://www.facebook.com/plugins/video.php`). It is **not** captured directly by the RTMP encoder.
- **Scheduled Streams on Android 14+**: Android prohibits silently starting `MediaProjection` screen capture or camera capture from the background without explicit foreground user interaction. Keep **Live Studio Pro** open when using auto-start countdowns, or pick **Notify Only** to receive a launch reminder notification.
- Use Android **Screen / App Capture** (`MediaProjection`) to capture another app window, or **Camera** / **Local Image** / **MP4** / **HLS** for native compositing.

## Permissions

- `INTERNET` / `ACCESS_NETWORK_STATE`: Direct RTMP/RTMPS broadcast, handshake testing, and live Network Monitor.
- `CAMERA` (runtime): Required only when using Rear/Front Camera or PiP Camera overlay.
- `RECORD_AUDIO` (runtime): Required for AAC-LC microphone audio capture.
- `POST_NOTIFICATIONS` (runtime, Android 13+): Persistent foreground broadcast notification and scheduled stream alerts.
- `FOREGROUND_SERVICE_*`: Keeps capture/streaming/recording active when switching apps.
- No broad storage permissions are requested — media/audio selection uses Android's zero-permission Photo Picker and SAF `OpenDocument`.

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
