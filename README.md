[繁體中文](README.zh-TW.md)

# CJR VR (Native Android VR Player)

Native Android VR video player designed for Cardboard-style headsets, supporting **VR180 side-by-side**, **360° mono**, and **Cinema 2D** virtual screen playback from **local folders (SAF)** or **NAS (SMB)** shares.

Built with Kotlin, Jetpack Compose, OpenGL ES 3.0, and Media3 ExoPlayer. Hardware-first decoding, in-VR calibration (lens, scene, Cinema 2D, and subtitles), full gaze **Dwell Click**, Bluetooth controller support, and zero telemetry.

## Features

- **3 Playback Modes:** Cycle seamlessly inside VR between **VR180** (180° SBS), **360°** (equirectangular mono), and **Cinema 2D** (resizable/repositionable virtual screen).
- **Full Gaze & Dwell Click:** Enabled by default (can be toggled in VR Settings) across all VR menus, buttons, thumbnail library cards, calibration `−`/`+` steppers, and the video timeline bar.
- **In-VR Thumbnail Library:** Browse and switch between any video in the current folder directly inside VR via a paginated 3×2 thumbnail grid.
- **SRT Subtitles:** Automatically loads matching `.srt` files from the same local or SMB folder as the video, with an interactive in-VR subtitle size and position editor.
- **Reticle-Aligned Recenter & Drift Stabilization:** Centers the view toward your exact gaze reticle in all 3 modes, with optional gyro drift calibration and yaw stabilization.
- **Hardware-First Decoding & Multi-Variant Fallback:** Automatically groups resolution variants (`_8K`, `_6K`, `_5.7K`, `_4K`, and Original) and falls back cleanly if a variant exceeds hardware decoder limits.
- **Local (SAF) & NAS (SMB) Sources:** Access internal storage, SD cards, USB drives (without broad storage permissions), or SMB2/SMB3 shares on your LAN.

## Requirements

- **OS:** Android 12 or later (`minSdk 31`)
- **Hardware:** Gyroscope sensor + OpenGL ES 3.0 GPU
- **Build from source:** JDK 17/21, Android SDK (`compileSdk 37`), Gradle `9.9.1`

## Download Compiled APK

Pre-built APK releases are distributed exclusively via **GitHub Releases** (APKs are not committed to the Git source tree):

1. Open **GitHub → Releases** and select the latest version (e.g., `v1.0.0`).
2. Download the `.apk` asset (e.g., `CJR-VR-v1.0.0-Android.apk`).
3. Optionally verify integrity against the published `SHA256SUMS.txt`:
   ```powershell
   Get-FileHash .\CJR-VR-v1.0.0-Android.apk -Algorithm SHA256
   ```
4. Transfer to your Android device and install (enable *Install unknown apps* when prompted).

## Build from Source

### Command Line (Gradle)

```bash
# Run all unit tests
gradle testDebugUnitTest

# Run Android Lint checks
gradle lintDebug

# Build debug APK
gradle assembleDebug
```

The generated APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

### Android Studio

1. Clone this repository and open the root folder in Android Studio supporting the AGP version declared in `gradle/libs.versions.toml`.
2. Sync Gradle and run on a connected Android 12+ device.

### Cloud Build (GitHub Actions)

The repository includes `.github/workflows/build.yml` (GLSL shader validation with `glslangValidator`, JVM unit tests, and debug APK build) and `.github/dependabot.yml` for weekly dependency updates.

## Network, Permissions & Privacy

- **Zero Internet Telemetry:** No Google Play Services, analytics, ads, or crash reporting.
- **Permissions:**
  - `INTERNET` / `ACCESS_LOCAL_NETWORK` / `CHANGE_WIFI_MULTICAST_STATE` — used solely to connect to user-configured NAS shares over SMB and discover `_smb._tcp` hosts on the LAN.
  - Local folders use Android Storage Access Framework (SAF) — the app can read only the folders you explicitly grant.
  - Bluetooth gamepads/remotes work via standard Android HID events and require no Bluetooth permission.
- **Security:** See [SECURITY.md](SECURITY.md) for security architecture details and vulnerability reporting.

## Controls Summary

- **Without controller (Hands-free / Cardboard):**
  - **Dwell Click (ON by default):** Look steadily at any button, icon, thumbnail card, `−`/`+` stepper, or point on the video timeline to activate it automatically. Can be toggled off in VR *Settings*.
  - **Screen tap:** Open menu / select aimed item; long-press to recenter.
- **Bluetooth Gamepad / One-hand Controller:**
  - Standard gamepads, keyboards, D-pad remotes, and one-hand controllers (e.g. MOCUTE) are supported and configurable under **Settings → Controller test**.

## Developer Documentation

Detailed architecture, data format specifications, and development notes are available in [docs/README.md](docs/README.md).

---

*Designed and developed by CJRDOOM — © 2026 Carlos Junior.*
