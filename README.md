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
4. Launch **Live Studio Pro**, grant Camera / Microphone / Notification permissions when prompted, follow the **Guided Setup Wizard** on the **Home (Dashboard)** tab, and configure your Facebook RTMPS Server URL and Stream Key in the **Settings** tab.

---

**Live Studio Pro** is a native Android live streaming platform built with **Kotlin**, **Jetpack Compose**, **CameraX**, **MediaProjection**, **MediaCodec (H.264 / H.265 / AAC-LC)**, and a direct TCP/TLS **RTMP / RTMPS** publishing engine — **no VPS or cloud streaming relay required**.

> **Audit & Verification Honesty Note (v3.0):**
> - **Automated JVM & local TCP loopback tests** (`:app:testDebugUnitTest` — **89 tests, 0 failures**) verify v3.0 additions (`AudioDspProcessor`, `AppUpdateManager` semver/SHA-256 verification, `AdManager` broadcast-safety & frequency cap guards, `StudioStrings` Bengali/English parity, `StudioAccentPreset` themes, `RemoteConfig` safe defaults, `StorageManagerHelper`) alongside all v1.0–v2.5 suites (6-tab navigation, `StudioAdvisor`, resolution/4K gating, `FacebookVideoOnlyHelper`, `AdaptiveBitrateController`, Enhanced-RTMP H.265 `hvc1` muxing, H.264/AMF0/keep-alive/playlist/scene/graphics tests).
> - **Firestore Security Rules** (`firestore.rules`) passed **6/6 emulator tests** (`firestore.test.js` on database `ai-studio-android-livestud-1c4884ae-fb0e-4e7b-b35f-420a9881b11a`) and deployed to Firebase project `gen-lang-client-0098598904`.
> - **NOT validated inside this offline cloud container** (no physical Android device, GPU encoder, adb, live Start.io fill, Facebook account, RTMP ingest key, or Vercel host): real Facebook WebView video-only `PixelCopy` capture, real hardware `MediaCodec` 4K encoding stability/thermals, real H.264/H.265 & multi-destination RTMPS publishing, live Start.io SDK ad fill (ships with modular adapter + test/house slots until `com.startapp:inapp-sdk` + App ID are added), real `PackageInstaller` APK in-place upgrades, and live Vercel deployment/TypeScript build of `/admin-web/`. Do **not** treat physical-device streaming, ads, or updates as verified until tested on real hardware and live accounts.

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

### v3.0 (Current)
- **Customizable Themes, Bengali (`bn`) / English (`en`) Live Localization & Polish**:
  - Added selectable **`StudioAccentPreset`** studio accent themes alongside Dark, Light, and System modes, persisted via DataStore.
  - Added live **Bengali / English** language switching (`StudioStrings.kt` + `res/values-bn/strings.xml`) updating navigation tabs, dashboard controls, settings, dialogs, and notifications without restarting the app.
- **Modular Broadcast-Safe Monetization (`AdManager.kt`)**:
  - Supports **Banner**, **Native**, and **Interstitial** placements with remote ON/OFF switches, frequency capping, and Test Mode controlled from Firestore.
  - **Strict Live-Safety Guard**: Never displays or interrupts active broadcasts or recordings with ads.
  - Ships with a clean `AdNetworkAdapter` (`ModularStartIoAdapter`) using test/house preview slots until `com.startapp:inapp-sdk` and a live Start.io App ID are plugged in for production builds.
- **Automatic APK Updater (`AppUpdateManager.kt`)**:
  - Queries the **GitHub Latest Release API**, compares `versionCode` / `versionName`, and reads optional `version.json` + `.sha256` release metadata.
  - Presents a changelog dialog with **Optional** or **Mandatory (Force)** update handling, download progress, **SHA-256 verification**, **package ID & signing certificate checks**, and Android `FileProvider` `PackageInstaller` confirmation while preserving user settings.
- **Audio DSP, Multi-Destination RTMP, Scene Presets & Storage Tools**:
  - Added **`AudioDspProcessor.kt`**: high-pass filter, noise gate, voice compressor/limiter, and background music auto-ducking wired into `LiveBroadcastEngine`.
  - Added **`MultiDestinationPublisher.kt`**: secondary RTMP fan-out destinations with stream keys encrypted via **Android Keystore (`AES-256-GCM`)** and never uploaded to Firestore.
  - Added reusable **Scene Presets** persistence and **`StorageManagerHelper.kt`** for inspecting recordings/cache usage and cleaning temporary files.
- **Firebase Cloud Sync, Support Center & Hardened Security**:
  - Added Google Sign-In via **Jetpack Credential Manager** exclusively (zero anonymous or email/password auth) targeting named Firestore database `ai-studio-android-livestud-1c4884ae-fb0e-4e7b-b35f-420a9881b11a` (`gen-lang-client-0098598904`).
  - Added remote announcements, maintenance mode screen, Developer Profile & social links sheet, anonymous install heartbeats, sanitized session/crash telemetry (zero stream keys uploaded), and in-app Support Center.
  - Deployed zero-trust **`firestore.rules`** (default-deny, verified bootstrap admin `tonmoymirmoloy@gmail.com`, owner-isolated `/users/**`, allowlisted public non-PII `/config/*`, append-only `/admin_logs`, `<= request.time` timestamp checks), verified by **`firestore.test.js`** (6/6 passing).
- **Web Admin Panel (`/admin-web/`)**:
  - Added a standalone responsive **Next.js / React / Tailwind** dashboard ready for Vercel deployment with Firebase Auth (Google Sign-In) and Firestore integration: Overview KPIs, Analytics & Crash Reports, Branding & Feature Flags, Update Manager, Ads Manager, Announcements & Maintenance Mode, Developer Profile & Social Links, Support Center, RBAC Admin management, and immutable Audit Logs.
- **Added `V3UpgradeTest.kt`**: Covers Audio DSP processing, update version/SHA-256 checks, broadcast-safe ad gating & frequency capping, Bengali/English localization strings, accent presets, remote config defaults, and storage formatting.

### v2.5
- **Professional 6-Tab Platform Architecture**: Reorganized navigation into **`Dashboard (Home)`**, **`Studio`** (with **`Audio & Format`**, **`Overlays`**, and **`Encoder`** sub-tabs), **`Sources`**, **`Scenes`**, **`Analytics (Stats)`**, and **`Settings`** — using compact `NavigationBar` on phones and `NavigationRail` + split deck on tablets (`>= 840.dp`).
- **Dark & Light Themes (`StudioTheme.palette`)**: Added semantic **Obsidian Broadcast (Dark)**, **Daylight Control Room (Light)**, and **System** theme modes with dynamic edge-to-edge system bar style syncing.
- **Beginner / Advanced Modes, Guided Setup & Customizable Workspace**:
  - Added **Experience Mode** toggle (**Beginner** with contextual tooltips & smart recommendations vs. **Advanced** with full encoder/GOP/CBR/VBR/HW-strict controls).
  - Added **4-step Guided Setup Wizard** (`Hardware & Link Check` → `Choose Video Source` → `Broadcast Destination` → `Ready for Broadcast`).
  - Added **Workspace Layout Density** (`Compact`, `Balanced`, `Large Stage`) dynamically adjusting the phone preview stage split ratio, persisted via DataStore.
- **Command Center (`DashboardPanel`) & Searchable Settings (`SettingsPanel`)**:
  - Command Center features live status hero card, real-time telemetry tiles, 4-point Readiness Checklist, Smart Recommendation one-tap apply, quick scene switcher, recent sessions, loading/offline/empty states.
  - Instant searchable Settings filtering across Appearance, Workspace, RTMP/RTMPS, Pro Encoder, Local Recording, Scheduler, and honest Device Capabilities.
- **Real-Time Analytics & Intelligent Advisor (`StudioAdvisor.kt`, `AnalyticsPanel.kt`)**:
  - Live Canvas-drawn **bitrate & FPS sparklines** populated strictly from real 1-second broadcast samples (empty state shown when idle — zero simulated graphs).
  - Persistent **Session History** (capped at 50 records via DataStore JSON) with aggregate totals, **Network & Error Recovery Advisor**, and filterable Engine Logs (`All`, `OK`, `Warn`, `Error`).
- **Added `PlatformUpgradeTest.kt`**: Covers 6-tab navigation enums, Dark/Light palettes, `StudioAdvisor` recommendations & recovery guidance, searchable settings filtering, session aggregation, safe host extraction, and session history JSON round-trips.

### v2.4
- **Facebook Video-Only Capture (`FacebookVideoOnlyCapture.kt`)**:
  - Adds a third explicit mode tab (**`Video Only`**) alongside `Preview` and `Live Input` inside **Sources → Facebook Embed → Live**.
  - Runs an isolated, HTTPS-allowlisted `WebView` with **zero `addJavascriptInterface` exposure** and a read-only DOM probe that locates the active `<video>` player element bounding box (CSS → DPR → Window coordinates, strictly clamped inside the WebView bounds so phone UI, browser chrome, comments, and reactions are excluded).
  - Captures ONLY the cropped player region via **`PixelCopy.request(window, rect, ...)`** on a dedicated `HandlerThread` with double-buffered bitmaps (requires **Android 8.0 / API 26+**).
  - **No silent full-screen fallback**: missing `<video>`, API `< 26`, non-Facebook URLs, paused playback, cross-origin `<iframe>` limitations, EME `mediaKeys` DRM signals, sustained black frames, and `PixelCopy` error codes all surface explicit error states on the stage, diagnostics card, and Go Live guard.
- **Professional Live Output & Hardware Capability Detection (`DeviceCapabilityDetector.kt`)**:
  - Configurable output resolution tiers: **`360p` (640×360)**, **`480p` (854×480)**, **`720p` (1280×720)**, **`1080p` (1920×1080)**, **`1440p` (2560×1440)**, and **`2160p 4K` (3840×2160)** — dynamically resolved to exact even dimensions for `16:9`, `9:16`, and `1:1`.
  - Frame rates: **`24`, `25`, `30`, `50`, and `60 FPS`**, filtered dynamically per resolution against `MediaCodecInfo.VideoCapabilities.areSizeAndRateSupported(...)`.
  - Memory & encoder gating: **never advertises software-only or low-RAM 1440p/4K** (`>= 3 GB RAM` for 1440p, `>= 5 GB RAM` for 4K, hardware encoder strictly required). Unsupported tiers are disabled with the exact hardware/RAM reason.
  - **Genuine 4K vs. Upscaled Honesty**: Tracks source dimensions alongside actual encoded dimensions and displays an explicit **`UPSCALED (NOT genuine 4K)`** warning when the input source is smaller than the configured output resolution.
- **Enhanced-RTMP H.265 (`hvc1`), Rate Control & Adaptive Bitrate (`AdaptiveBitrateController.kt`)**:
  - Added selectable **`H.264 (AVC)`** and **Enhanced-RTMP `H.265 (HEVC / hvc1)`** video encoding + FLV `HEVCDecoderConfigurationRecord` muxing (`FlvMuxerHelper`) + `fourCcList: ["hvc1"]` negotiation in `RtmpClient`. *(Note: Facebook Live RTMPS primarily requires H.264; the UI warns explicitly if H.265 is selected for a Facebook endpoint.)*
  - Added **`CBR` / `VBR`** rate control selection (with graceful fallback when hardware omits CBR), bitrate slider up to device max (capped at 25 Mbps), GOP `1s–4s`, **Hardware-Preferred vs Hardware-Only** toggle, and hysteresis-guarded **Adaptive Bitrate (ABR)** reacting to dropped frames, RTMP write latency, and upstream bandwidth.
  - Upgraded **Pipeline Stages & Diagnostics** and stage HUD with actual vs. target resolution, source resolution, genuine-4K/upscaled banner, codec + HW/SW badge, ABR vs. target bitrate, target vs. actual FPS, A/V sync drift (`ms`), socket send latency (`ms`), connection health (`GOOD` / `LIMITED` / `CONGESTED` / `CRITICAL` / `STALLED`), and Facebook video-only status.
- **Added `ProOutputAndVideoOnlyTest.kt`**: Verifies all 6 resolution tiers × 3 aspect ratios, SW/low-RAM 4K blocking, upscaling authenticity, Facebook allowlist/crop/DRM/error evaluation, ABR congestion step-down & recovery, Enhanced-RTMP HEVC muxing, and loopback `fourCcList: ["hvc1"]` negotiation.

### v2.3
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

## Supported Devices, Genuine 4K & Limitations

### Supported Resolution & Codec Matrix (Device-Gated at Runtime)
| Tier | 16:9 | 9:16 | 1:1 | Typical Requirements |
| :--- | :--- | :--- | :--- | :--- |
| **360p SD** | 640×360 | 360×640 | 360×360 | All API 24+ devices |
| **480p SD** | 854×480 | 480×854 | 480×480 | All API 24+ devices |
| **720p HD** | 1280×720 | 720×1280 | 720×720 | Recommended default for mobile & Facebook Live |
| **1080p FHD** | 1920×1080 | 1080×1920 | 1080×1080 | Modern mid-range/flagship hardware encoder |
| **1440p QHD** | 2560×1440 | 1440×2560 | 1440×1440 | Hardware encoder + `>= 3 GB` RAM |
| **2160p 4K UHD** | 3840×2160 | 2160×3840 | 2160×2160 | Hardware encoder + `>= 5 GB` RAM (flagship SoCs) |

### Honest Limitations (Facebook Video-Only, DRM, 4K & RTMP)
- **Facebook Video-Only Audio**: Android `PixelCopy` captures video pixels strictly from the cropped `<video>` rectangle (no internal WebView audio). Mix stream audio using **Microphone** and/or **Background Music (BGM)**.
- **Cross-Origin `<iframe>` & Login Walls**: Embedded `plugins/video.php` iframes block DOM inspection of `<video>` width/DRM flags. Direct public `https://www.facebook.com/.../videos/...` URLs work best; private/group videos require user login or **Live Input (`MediaProjection`)**.
- **DRM / Protected Video**: Content protected by Widevine/EME (`mediaKeys`) or `FLAG_SECURE` cannot and will not be bypassed. Capture stops honestly and displays **`DRM PROTECTED`**.
- **API `< 26` Devices**: `PixelCopy` requires Android 8.0 (API 26+); older devices see **`UNSUPPORTED`** with no silent full-screen fallback.
- **Facebook Live Codec Requirement**: Facebook Live RTMPS (`rtmps://live-api-s.facebook.com:443/rtmp/`) expects **H.264 (`avc1`)**. Use **H.265 (`hvc1`)** only with Enhanced-RTMP-compatible ingest servers (YouTube Live, custom SRS/NGINX/MediaMTX builds).
- **Genuine 4K vs. Upscaling**: Selecting `2160p 4K` encodes a 3840×2160 bitstream, but it is **only genuine 4K** when your camera/MP4/source delivers `>= 3840×2160` native pixels. Lower-resolution sources trigger an explicit **`UPSCALED (NOT genuine 4K)`** diagnostic warning.
- **Scheduled Streams on Android 14+**: Android prohibits silently starting `MediaProjection` or camera capture from the background without foreground user interaction. Keep **Live Studio Pro** open when using auto-start countdowns, or pick **Notify Only**.

## Physical Device Validation Checklist (Not Yet Run in Cloud Container)

Before declaring production readiness on target hardware, run these checks on physical Android devices (recommended: one mid-range 4–6 GB phone + one flagship `>= 8 GB` 4K-capable phone):
1. **Facebook Video-Only Capture**: Load a public Facebook video URL in `Video Only` mode; verify the PixelCopy crop contains **only** the video player (no navigation bar, comments, or reactions). Verify DRM/private videos halt cleanly with an error instead of falling back to full-screen capture.
2. **Real 4K Encoding Diagnostics**: Select `2160p 4K` with a native 4K camera or 4K MP4 source on a flagship phone; verify **Stream → Diagnostics** shows `ENCODED: 3840×2160`, `SOURCE: 3840×2160` (or higher), `HW` encoder name, green **Genuine 4K verified** banner, stable FPS, and acceptable thermals over 10+ minutes.
3. **Upscaling Detection**: Switch source to 720p/1080p while output remains `2160p 4K`; confirm the amber **Upscaled output warning** appears.
4. **Live RTMP / RTMPS Ingest**: Stream **H.264** to Facebook Live Producer (`rtmps://live-api-s.facebook.com:443/rtmp/`) and verify `AVC HDR: SENT`, `KEYFRAMES > 0`, smooth playback, and A/V sync (`A/V DRIFT`). Inspect received stream dimensions/FPS/bitrate server-side (`ffprobe` / ingest dashboard) to confirm actual published quality matches selected quality.
5. **Enhanced-RTMP H.265 Test**: Test `H.265 (HEVC)` against an Enhanced-RTMP-compatible server (e.g., MediaMTX / SRS / YouTube) and verify `HEVC HDR: SENT` and clean decoding.
6. **ABR & Reconnect Drill**: Toggle Wi-Fi/airplane mode or throttle uplink mid-stream; verify ABR steps down bitrate under congestion, recovers after stability, and auto-reconnects cleanly within 5 attempts.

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
1. Runs `./gradlew :app:testDebugUnitTest --stacktrace` (fails fast if any unit, FLV, H.264, Enhanced-RTMP, or v3.0 test fails).
2. Generates a monotonically increasing `VERSION_CODE` (`300 + github.run_number`) and matching `VERSION_NAME`, passing `-PVERSION_CODE` and `-PVERSION_NAME` to Gradle.
3. Decodes the stable signing keystore from repository secrets (**never committed to git**):
   - `KEYSTORE_BASE64`: Base64-encoded `.jks` keystore (`keyAlias = "upload"`)
   - `STORE_PASSWORD`: Keystore password
   - `KEY_PASSWORD`: Key password
4. Builds `LiveStudioPro.apk` (signed release when secrets are configured; debug fallback with a clear warning otherwise), computes `LiveStudioPro.apk.sha256`, and emits `version.json`.
5. Uploads versioned artifacts and updates the permanent **`latest`** GitHub Release with `LiveStudioPro.apk`, `LiveStudioPro.apk.sha256`, and `version.json`.

### Web Admin Panel Deployment (`/admin-web/` on Vercel)
1. Import the repository into **Vercel** and set the **Root Directory** to `admin-web`.
2. Copy keys from `admin-web/.env.example` into Vercel Environment Variables (public Firebase Web config only — **never** add Firebase Admin SDK service-account credentials to the frontend or APK).
3. Ensure `NEXT_PUBLIC_FIREBASE_DATABASE_ID` matches `ai-studio-android-livestud-1c4884ae-fb0e-4e7b-b35f-420a9881b11a`.
4. Add your Vercel production domain to **Firebase Console → Authentication → Settings → Authorized domains**.
5. Sign in with the verified bootstrap admin account (`tonmoymirmoloy@gmail.com`) to manage branding, updates, ads, announcements, feature flags, developer profile, support tickets, and RBAC admins.

### Firebase Cloud Messaging (FCM) Push Notifications Setup
The Admin Web Panel (**Alerts & Maintenance** tab) dispatches real FCM HTTP v1 topic notifications via secure server-side Next.js API routes (`/api/fcm/status` and `/api/fcm/send`), while Android (`StudioMessagingService`) automatically subscribes to `all_users`, `announcements`, `maintenance`, and `updates`:
1. In **Firebase Console → Project settings → Cloud Messaging**, verify **Firebase Cloud Messaging API (V1)** is enabled.
2. In **Project settings → Service accounts**, generate a private key JSON for your backend server **only** (never commit it to git, never put it in the Android APK, and never prefix variables with `NEXT_PUBLIC_`).
3. In **Vercel → Project Settings → Environment Variables**, set `FIREBASE_SERVICE_ACCOUNT_JSON` (or the split `FIREBASE_PROJECT_ID`, `FIREBASE_CLIENT_EMAIL`, `FIREBASE_PRIVATE_KEY` variables) and `ADMIN_BOOTSTRAP_EMAIL` (`tonmoymirmoloy@gmail.com`).
4. Redeploy `/admin-web/` and use **Dry-Run Mode** first to confirm FCM connectivity before sending live announcements or high-priority maintenance alerts.
5. Push history is stored server-side in `/push_notifications` (admin-read only; client writes blocked by `firestore.rules`).

### Enabling Live Unity Ads & Start.io Mediation (Optional Production Step)
- The app ships with a modular dual-network `AdManager` (`ModularUnityAdsAdapter` + `ModularStartIoAdapter`) supporting configurable primary/fallback order, test mode, and error diagnostics.
- Banners appear **only** on non-streaming screens (`Dashboard`, `Analytics`, `Settings`), and all ads are unconditionally suppressed during live streams, recording, on the Premium/Payment screen, and for active subscribers or temporary rewarded-ad pass holders.
- To serve live ad inventory, add `com.unity3d.ads:unity-ads` and/or `com.startapp:inapp-sdk` to `app/build.gradle.kts`, bind their SDK calls inside the corresponding adapter, and configure your Game/App IDs and Ad Unit IDs in the Admin Web Panel (**Ads Mediation** tab).

### Premium Packages, bKash/Nagad/Rocket & Server-Side Expiry
- Manage plans and bKash/Nagad/Rocket wallet numbers & instructions in the Admin Web Panel (**Packages & Pay Info** tab).
- Verify incoming requests in the **Payment Requests** tab. Approvals run inside a server-side Firestore transaction (`/api/payments/approve`) that blocks duplicate TrxID approvals, reads authoritative durations/benefits from `/config/packages`, and writes read-only `/user_entitlements/{userId}`.
- Run **Run Expiry Sweep** (or trigger `POST /api/entitlements/expire` via a scheduled cron with an admin token) to expire elapsed server records. The Android client also auto-restores ads and free-tier limits immediately when `expiresAt` passes.
- For **direct APK distribution**, manual mobile-banking verification works as configured; if you publish on **Google Play**, digital in-app feature unlocks normally require Google Play Billing.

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
