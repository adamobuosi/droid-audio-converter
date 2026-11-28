# Audio Converter (Android)

[![License: GPL v3](https://img.shields.io/badge/License-GPL_v3-blue.svg)](LICENSE)
[![Platform: Android 10+](https://img.shields.io/badge/platform-Android%2010%2B-green.svg)](#)
[![Kotlin 2.2.0](https://img.shields.io/badge/Kotlin-2.2.0-7F52FF.svg?logo=kotlin)](https://kotlinlang.org/)
[![PRs welcome](https://img.shields.io/badge/PRs-welcome-brightgreen.svg)](CONTRIBUTING.md)

A free and open-source Android app — built with **Kotlin + Jetpack Compose (Material 3)** — that converts audio files to **MP3, WMA or WAV**, accepting **any source format FFmpeg can decode**: MP3, **M4A/AAC**, FLAC, OGG/Opus, WAV, WMA, AMR, 3GP, AIFF, APE and others.

Source code: [github.com/adamobuosi/droid-audio-converter](https://github.com/adamobuosi/droid-audio-converter) · Licensed under [GPL-3.0](LICENSE) · Contributions are welcome!

## Table of contents

1. [Features](#features)
2. [Architecture and project structure](#architecture-and-project-structure)
3. [Environment prerequisites (mise)](#environment-prerequisites-mise)
4. [Building](#building)
5. [Unit tests](#unit-tests)
6. [Install and run on a device/emulator](#install-and-run-on-a-deviceemulator)
7. [Using Android Studio](#using-android-studio)
8. [Release build and signing](#release-build-and-signing)
9. [Known limitations](#known-limitations)
10. [Contributing](#contributing)
11. [License](#license)
    - [Dependency license audit](#dependency-license-audit)
12. [Acknowledgments](#acknowledgments)
13. [Troubleshooting](#troubleshooting)

---

## Features

- Pick a file with the **system file picker (SAF)** or via **"Share"** from any app
- Output formats:
  | Format | Encoder | Options |
  |---|---|---|
  | **MP3** | libmp3lame | 128 / 192 / 256 / 320 kbps |
  | **WMA** | wmav2 | 96 / 128 / 160 / 192 kbps (codec limit) |
  | **WAV** | PCM | 16 or 24 bits |
- **Progress bar** with percentage (processed time / duration via ffprobe) and a **Cancel** button
- Result saved to `Downloads/AudioConverter/` via **MediaStore** — no storage permission requests
- **Share** and **Open** buttons for the converted file
- Metadata (title, artist, ...) is copied when the target format supports it
- Material You (dynamic system colors on Android 12+)
- Open source: no ads, no tracking, no network calls — all conversion happens on your device

## Architecture and project structure

```
app/src/main/java/com/abuosi/audioconverter/
├── MainActivity.kt             # Activity, file picker, share/send intents
├── ConverterViewModel.kt       # UI state (StateFlow) and conversion flow
├── converter/
│   ├── AudioConverter.kt       # Engine: copy to cache, format detection, ffprobe, FFmpegKit, MediaStore
│   ├── ConversionLogic.kt      # Pure, testable logic: FFmpeg arguments, ADTS detection, output name
│   ├── ConversionRequest.kt    # (inside AudioConverter.kt) request data
│   ├── ConversionResult.kt     # (inside AudioConverter.kt) Success / Failure / Cancelled
│   └── OutputFormat.kt         # MP3 / WMA / WAV enum (extension, MIME type, bitrates)
└── ui/
    ├── ConverterScreen.kt      # Compose screen (selection, format, progress, result)
    └── Theme.kt                # Material 3 theme + dynamic colors
app/src/test/java/...           # Unit tests (JVM, no device required)
```

Stack: **FFmpegKit** through the maintained Maven Central fork
`dev.ffmpegkit-maintained:ffmpeg-kit-full:8.1.7` (same `com.arthenica.ffmpegkit` API as the
original `com.arthenica` project, discontinued in April 2025), plus the required
`com.arthenica:smart-exception-java:0.2.1` dependency (**not transitive** in the fork — without it
the app compiles but crashes with `NoClassDefFoundError` on the first conversion).

Conversion flow (`AudioConverter.convert`):

1. The source file is **copied to the local cache** via `ContentResolver` — FFmpegKit's `saf:`
   protocol does not support seeking and fails with `End of file` on some devices; with the file on
   disk, FFmpeg can read, seek and detect the format normally
2. `ConversionLogic.detectInputFormat` identifies the **actual format from the content** of the
   first bytes — voice recorders often save raw AAC (ADTS) streams with an `.m4a` extension, which
   breaks FFmpeg's automatic detection (it picks the MP4 demuxer based only on the extension and
   fails with `moov atom not found`); in those cases the demuxer is forced with `-f aac`
3. ffprobe measures the duration (for the progress bar) and FFmpeg converts to a temporary file in
   the cache
4. The result is saved to `Downloads/AudioConverter/` via **MediaStore**

## Environment prerequisites (mise)

The repo includes a **`mise.toml`** pinning tool versions. With [mise](https://mise.jdx.dev) installed:

```sh
git clone https://github.com/adamobuosi/droid-audio-converter.git
cd droid-audio-converter
mise install            # installs Java (Temurin 21), Gradle 9.1.0 and android-sdk (cmdline-tools)
mise current            # checks the active versions
```

Tools installed by mise:

| Tool | Version | Role |
|---|---|---|
| `java` (Temurin) | 21.0.13 | CompileJava / Gradle / JVM |
| `gradle` | 9.1.0 | Wrapper migrator (`gradle-wrapper.properties` points to the same version) |
| `android-sdk` | 23.0 (cmdline-tools) | Base SDK, at `~/.local/share/mise/installs/android-sdk/23.0` |

Important notes about the SDK:

- `local.properties` is **not versioned** (it is in `.gitignore`). The build uses the
  `ANDROID_HOME` / `ANDROID_SDK_ROOT` environment variables; if you prefer, create a local
  `local.properties` with `sdk.dir=/path/to/sdk` (with mise:
  `~/.local/share/mise/installs/android-sdk/23.0`).
- Accept the SDK licenses on your machine (via Android Studio or `sdkmanager --licenses`);
  the files are stored in `<SDK>/licenses/`.
- Required platforms (`platforms;android-36`, `build-tools;35.0.0`, `platform-tools`) are
  **downloaded automatically by AGP** on the first build — there is no need to run
  `sdkmanager --install` manually (the `sdkmanager` from cmdline-tools 23 is deprecated; the new
  binary is `android`).

## Building

All commands below assume the mise environment is active (`mise x --` injects the PATH):

```sh
# Debug APK (fast)
mise x -- gradle :app:assembleDebug

# Release APK (signed with the debug key — installable for testing)
mise x -- gradle :app:assembleRelease

# Compile only (validation), without producing artifacts
mise x -- gradle :app:compileDebugKotlin
```

Output: `app/build/outputs/apk/debug/app-debug.apk` (≈121 MB: includes full FFmpeg for the
`arm64-v8a` and `x86_64` ABIs configured in `ndk.abiFilters`). The release APK is written to
`app/build/outputs/apk/release/app-release.apk` — **signed with the debug key** (see
[Release build and signing](#release-build-and-signing)), so it can be installed on a device for
testing.

```sh
# Build + install on the connected phone in one step
mise x -- gradle :app:installDebug
```

To regenerate the wrapper (if needed):

```sh
mise x -- gradle wrapper --gradle-version 9.1.0
```

## Unit tests

Tests run **on the JVM, with no emulator/device**, covering the pure logic (`ConversionLogic`):

```sh
# Run all unit tests
mise x -- gradle :app:testDebugUnitTest

# Open the HTML report after running
xdg-open app/build/reports/tests/testDebugUnitTest/index.html
```

Current coverage (27 tests, `app/src/test/java/com/abuosi/audioconverter/converter/`):

| File | What it validates |
|---|---|
| `ConversionLogicTest` | FFmpeg arguments per format (MP3 libmp3lame, WMA wmav2, WAV pcm_s16le/s24le), bitrate and absence of `-b:a` for WAV, `-vn`/`-map_metadata`, forced input `-f` (inserted before `-i`; absent when null), format detection by content (ADTS → `aac`; MP4/WAV/MP3 → null), output name (extension replacement, illegal characters → `_`, `audio` fallback, multiple dots), friendly failure message, log truncation for diagnostics |
| `OutputFormatTest` | Extensions/MIME types/labels, bitrate limits (WMA ≤ 192 kbps, MP3 ≤ 320), default ∈ options, format list |

Tests involving real Android APIs (FFmpegKit, MediaStore, Compose UI) are not covered here — for
those, test manually on a device (or use instrumented tests via
`:app:connectedDebugAndroidTest` with an emulator, not included in this project). Contributions
that add test coverage are very welcome.

## Install and run on a device/emulator

```sh
# 1) Connect a phone with USB debugging enabled (or start an arm64/x86_64 emulator)
mise x -- adb devices

# 2) Install the APK
mise x -- adb install -r app/build/outputs/apk/debug/app-debug.apk

# 3) Launch the app and view logs (FFmpeg tag from the conversion engine)
mise x -- adb shell am start -n com.abuosi.audioconverter/.MainActivity
mise x -- adb logcat -s FFmpegLog
```

In the app:

1. **Choose file** → select the audio (m4a, mp3, flac, ogg, wma, ...)
2. Pick **MP3 / WMA / WAV**, bitrate or PCM depth
3. **Convert** → watch the progress bar (or cancel)
4. The file appears in **Downloads/AudioConverter/** and in the Share/Open buttons

Tip: you can also launch the app directly from any app's share sheet (e.g. Voice Recorder → Share → Audio Converter).

### Debugging on a device

The conversion engine logs all FFmpeg output to logcat with the tag **`FFmpegLog`**
(format errors, failure `returnCode`, etc.):

```sh
mise x -- adb logcat -s FFmpegLog          # FFmpeg log (conversion errors)
mise x -- adb logcat AndroidRuntime:E *:S  # crashes only
mise x -- adb logcat --pid=$(mise x -- adb shell pidof -s com.abuosi.audioconverter)  # everything from the app
```

Typical workflow: clear the log (`adb logcat -c`), reproduce the issue in the app, capture it with
the filter above and analyze it — conversion errors show up as `Conversion failed, returnCode=N`
followed by the FFmpeg lines explaining the cause (unsupported format, invalid file, etc.). Please
include these lines when reporting an issue.

## Using Android Studio

1. **File → Open** → select the root of this repository (`droid-audio-converter`)
2. Android Studio will use the project's **Gradle wrapper** — check in
   *Settings → Build Tools → Gradle* that the JDK is mise's **Temurin 21**
   (File → Project Structure → SDK Location → Gradle JDK → point to
   `~/.local/share/mise/installs/java/temurin-21.0.13+9.0.LTS`)
3. If an SDK warning appears, check `local.properties` (the mise path)
4. Run with the ▶ Run button on the `app | debug` profile; **Run → Tests** for unit tests

## Release build and signing

`assembleRelease` already produces an APK **signed with the debug key** (`signingConfig =
signingConfigs.getByName("debug")` in `app/build.gradle.kts`) — directly installable on a device
for testing, with no extra step. Android **refuses unsigned APKs** with the message "app appears to
be invalid" — that is why release builds are never `unsigned` in this project.

To **publish** (Play Store or other distribution), generate your own production key:

1. Generate the keystore:
   ```sh
   mise x -- keytool -genkeypair -v -keystore audio-converter.jks \
     -keyalg RSA -keysize 4096 -validity 10000 -alias audioconverter
   ```
2. Create your own `signingConfigs` in `app/build.gradle.kts` (never commit the password!) and
   point the `release` build type to it
3. Recommended alternative for Play Store: **AAB** (`mise x -- gradle :app:bundleRelease`).

Also, when publishing to the Play Store, declare the LGPL-3.0 ffmpeg-kit library (see
[License](#license) and add attribution in the app's "About" screen).

## Known limitations

- **DRM-protected M4A** (FairPlay — protected Apple Music/iTunes purchases) **cannot be converted**;
  only DRM-free M4A files (recorded on the phone, downloaded without DRM, etc.)
- Voice recorders that save **raw AAC streams (ADTS) with an `.m4a` extension** are detected by
  content and converted normally (`-f aac` forced) — as long as the frames are aligned; genuinely
  corrupted files still fail with the friendly error message
- **WMA limited to ~192 kbps** — wmav2 is the only open encoder; use MP3 for higher bitrates
- **Architectures**: the fork's prebuilt binaries cover `arm64-v8a` and `x86_64` — very old 32-bit
  devices (armeabi-v7a) are not supported
- The app saves to `Downloads/AudioConverter/` — the destination cannot be changed for now

## Contributing

Contributions of any size are welcome — bug reports, documentation fixes, translations, tests and
code. See [CONTRIBUTING.md](CONTRIBUTING.md) for the full guide. The short version:

1. Search [existing issues](https://github.com/adamobuosi/droid-audio-converter/issues) first; if
   yours is new, open an issue with reproduction steps, device/Android version and the `FFmpegLog`
   output
2. Fork the repo, create a branch (`fix/...`, `feat/...`), make your change and keep it focused
3. Run `mise x -- gradle :app:testDebugUnitTest` and `mise x -- gradle :app:compileDebugKotlin`
   before opening a pull request
4. Describe what changed and why in the PR, and link the related issue

By contributing, you agree that your work is licensed under [GPL-3.0](LICENSE), the same license as
this project. Please be respectful and constructive in issues and pull requests.

## License

- **App code**: **GPL-3.0** — see the [LICENSE](LICENSE) file at the root of the repository
- **ffmpeg-kit** (`dev.ffmpegkit-maintained:ffmpeg-kit-full:8.1.7`, the non-GPL build): **LGPL-3.0**
  for the artifact, with license texts for FFmpeg and the bundled codecs in
  `res/raw/license*.txt` inside the AAR (Apache-2.0, BSD/ISC, MIT, LGPL-2.1-or-later, GPL-3.0 and
  other permissive licenses). When distributing the app, keep these notices in the APK or include
  the attribution in release notes / an "About" screen
- All other runtime dependencies are **Apache-2.0** or **BSD-3-Clause**, both GPL-3.0 compatible.

### Dependency license audit

Verified on 2026-11-28 against the resolved `debug`/`release` runtime classpaths (67 artifacts) with
AGP 8.13.0 and Gradle 9.1.0, by reading each artifact's POM (and the license resources inside the
ffmpeg-kit AAR):

| Dependency group | Declared license | Shipped in APK? | GPL-3.0 compatibility |
|---|---|---|---|
| AndroidX + Jetpack Compose (55 artifacts) | Apache-2.0 | Yes | ✅ Compatible |
| Kotlin stdlib, kotlinx-coroutines, kotlinx-serialization, annotations, JSpecify (8 artifacts) | Apache-2.0 | Yes | ✅ Compatible |
| `dev.ffmpegkit-maintained:ffmpeg-kit-full:8.1.7` | LGPL-3.0 (non-GPL flavor; no x264/x265/xvid/vidstab) | Yes | ✅ Compatible — the GPL-3.0 app code can link LGPL-3.0 code |
| `com.arthenica:smart-exception-java` / `-common:0.2.1` | BSD-3-Clause | Yes | ✅ Compatible |
| `com.google.guava:listenablefuture:1.0` | Apache-2.0 (inherited from `guava-parent` POM) | Yes | ✅ Compatible |
| `junit:junit:4.13.2` | EPL-1.0 | No — test-only | Not distributed, so no conflict with GPL-3.0 |
| `org.hamcrest:hamcrest-core:1.3` | BSD-3-Clause (`LICENSE.txt` in the JAR) | No — test-only | ✅ Compatible |
| AGP 8.13.0, Kotlin/Compose Gradle plugins | Apache-2.0 | No — build-time only | ✅ Compatible |

To re-check: `mise x -- gradle :app:dependencies --configuration releaseRuntimeClasspath`.

> **Note:** AGP 8.13's resource optimizer removes unused `res/raw/` files from release APKs, which
> would drop ffmpeg-kit's bundled license texts. `android.enableResourceOptimizations=false` in
> `gradle.properties` keeps them in the release APK (cost: a few KB). This flag is deprecated in
> AGP 9.0 — if it is removed, provide the notices another way (e.g. an "About" screen or release
> notes). Do not switch to the `ffmpeg-kit-*-gpl` artifacts without reviewing the resulting
> GPL-3.0 obligations.

## Acknowledgments

- [FFmpeg](https://ffmpeg.org/) and the [ffmpeg-kit maintained fork](https://central.sonatype.com/artifact/dev.ffmpegkit-maintained/ffmpeg-kit-full) for the conversion engine
- [Jetpack Compose](https://developer.android.com/jetpack/compose) and Material 3 for the UI
- [mise](https://mise.jdx.dev/) for reproducible toolchain versions
- Everyone who reports bugs, tests builds or contributes — this project is better because of you

## Troubleshooting

| Problem | Cause / solution |
|---|---|
| `SDK location not found` | Missing/incorrect `local.properties` — check `sdk.dir` (the mise path) |
| `Failed to install the following Android SDK packages … licences have not been accepted` | Licenses not accepted in `<SDK>/licenses/`; check the `android-sdk-license` / `android-sdk-preview-license` files |
| `Unsupported class file major version` | Gradle is running on a too-new JDK (e.g. 26) — use `mise x --` for the project's Temurin 21 |
| `Could not resolve dev.ffmpegkit-maintained:ffmpeg-kit-full` | After changing the dependency, run with `--refresh-dependencies` (do not use the old `com.arthenica`) |
| `Duplicate class com.arthenica.ffmpegkit.*` | Old `com.arthenica` dependency still in the cache tree — remove it and use `--refresh-dependencies` |
| App crashes when tapping **Convert** with `NoClassDefFoundError: com/arthenica/smartexception/java/Exceptions` | Missing `com.arthenica:smart-exception-java:0.2.1` in `app/build.gradle.kts` — the ffmpeg-kit fork **does not** bring it in transitively |
| Installing the APK shows "app appears to be invalid and cannot be installed" | **Unsigned** APK (`app-release-unsigned.apk`) — Android requires a signature; in this project release builds are already signed with the debug key |
| `INSTALL_FAILED_USER_RESTRICTED: Install canceled by user` (Xiaomi/MIUI/HyperOS) | The phone blocked USB installation: enable **"Install via USB"** and **"USB debugging (Security settings)"** in Developer Options (may require a Mi account and SIM); keep the screen **unlocked** during install and accept the popup — it expires in seconds. If it persists, disable "MIUI optimization" and reboot |
| Conversion fails: `moov atom not found` / `Invalid data found` on `.m4a` | The file is a **raw AAC (ADTS) stream with the wrong extension** — FFmpeg picks the MP4 demuxer from the extension alone. The app detects the content and forces `-f aac` automatically; if it still fails, the file is genuinely corrupted |
| Conversion fails: `saf:1.m4a: End of file` | Instability of FFmpegKit's `saf:` protocol (no seek support); the current app **copies the source to the cache** and uses a regular file path — if you see this error, your build is outdated |
| Install fails with `INSTALL_FAILED_OLDER_SDK` | `minSdk = 29` (Android 10+) — test on a compatible device/emulator |
| x86_64 emulator produces no converted audio | Prebuilt binaries include `x86_64` ✓; if using an old image, prefer **arm64** (physical device) |
| Conversion fails with a "Permission denied" log | The app copies the source via SAF/MediaStore; if the file came from an app that revoked permission, pick it again with the file picker |
| Deprecation warnings in Gradle | `kotlinOptions` warnings are harmless (migration to `compilerOptions` is pending) |
