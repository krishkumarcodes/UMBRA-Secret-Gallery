<div align="center">

<img src="docs/assets/umbra-icon.png" width="96" height="96" alt="UMBRA App Icon" />

# UMBRA

**Private Offline Media Vault & Gallery** — *Keep it in the dark.*

[![Latest Release](https://img.shields.io/badge/Release-v0.4.0%20(build5)-F4F4F6?style=for-the-badge&labelColor=141418)](APK/UMBRA-v0.4.0-build5.apk)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026--36)-3DDC84?style=for-the-badge&logo=android&logoColor=white&labelColor=141418)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white&labelColor=141418)](https://kotlinlang.org)
[![Offline](https://img.shields.io/badge/Network-100%25%20Offline-FF3B30?style=for-the-badge&labelColor=141418)](#privacy--offline-guarantee)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue?style=for-the-badge&labelColor=141418)](LICENSE)

<br />

<img src="docs/assets/umbra-showcase.jpg" width="100%" alt="UMBRA Obsidian UI Showcase — Bento Dashboard, Gallery Grid, and Scrambled PIN Keypad" />

</div>

---

## Overview

**UMBRA** is a private, 100% offline media vault and gallery for Android built with **Kotlin**, **Jetpack Compose**, and **Material Design 3**. Designed around an **Obsidian (`#0A0A0C`) & Porcelain (`#F4F4F6`)** aesthetic with bundled **Inter Tight**, **Instrument Serif**, and **Sora** typography, UMBRA keeps personal photos, videos, and GIFs isolated inside private app storage with optional AES-256-GCM encryption and zero network access.

---

## Privacy & Offline Guarantee

UMBRA is engineered so it **cannot** communicate over the network:

- `android.permission.INTERNET` and `android.permission.ACCESS_NETWORK_STATE` are explicitly stripped via `tools:node="remove"` in [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml).
- `android:usesCleartextTraffic="false"` and a strict deny-all [`network_security_config.xml`](app/src/main/res/xml/network_security_config.xml) block all outbound connections.
- `android:allowBackup="false"` prevents automatic cloud backups from exposing vault contents.
- Media files are stored privately inside `filesDir/vault/` and excluded from system media scanners.

---

## Key Features

### Security & Disguise
- **Scrambled 0–9 PIN Dial Keypad:** Randomized digit layout on every unlock (`PinDialPad`) with crimson touch-ring feedback, exponential lockout, and `Reduce motion` support.
- **Chunked AES-256-GCM Encryption:** Optional file-level encryption backed by the Android Keystore (`CryptoManager`) and salted PBKDF2 PIN hashing (`PinManager`), plus O(1) encrypted video seek streaming.
- **Disguise Launcher Mode:** Switch the home-screen launcher icon and label to **Calculator** or **Notes** via Android activity aliases.
- **Screenshot Guard (`FLAG_SECURE`):** Toggle in-app screenshot blocking from Vault Security Settings, the Home Bento quick tile, or the Media Viewer menu.
- **Encrypted `.umbra` Backups:** Password-protected full vault export and restore, plus album ZIP and MediaStore exports.

### Gallery, Albums & Organization
- **Bento Home Dashboard:** At-a-glance storage metrics, quick screenshot toggle, recently imported strip, and smart collection shortcuts.
- **Paging 3 Media Grids:** Smooth scrolling across thousands of items with Timeline, Grid, Masonry, and Card layouts plus a fast-scroll date indicator.
- **Four-Tier WebP Thumbnail Cache:** Adaptive `160px`, `384px`, `768px`, and `1536px` thumbnail tiers with Auto or manual Low / Medium / High quality presets.
- **Albums & Interactive Collage Canvas:** Coverflow carousel, PIN-locked albums, custom covers, and interactive collage layouts.
- **Search, Smart Cleanup & 30-Day Trash:** 150ms-debounced search across file names and tags, SHA-256 / perceptual-hash duplicate & blur detection, and a 30-day Trash bin with daily offline `WorkManager` auto-purge.

### Viewer, Player & Editor
- **Opaque Immersive Viewer:** True edge-to-edge viewer with gesture zoom/pan/dismiss and a floating 64dp squircle 5-icon action dock (**Favorite**, **Info**, **Tag**, **Share**, **Edit**) alongside a separate **Delete** squircle with instant Undo.
- **Media3 ExoPlayer:** Hardware-accelerated playback, speed/loop/mute controls, swipe brightness/volume gestures, sidecar subtitles, audio track selection, and Picture-in-Picture.
- **Full EXIF & Metadata Sheet:** Displays camera, lens, exposure, video codec/bitrate, tag chips, and optional GPS coordinates with one-tap offline location stripping.
- **Built-in Photo Editor & Slideshow:** Off-thread rotate, flip, crop, brightness/contrast/saturation adjustments, filters, and a low-overhead slideshow mode.

---

## Releases & APK Downloads

All release APKs are archived in the [`APK/`](APK/) directory so every version remains available for inspection and testing:

| Version | Build | Notes | Download |
| :--- | :--- | :--- | :--- |
| **v0.4.0** | `build5` | **Latest** — True edge-to-edge full-screen, in-app `OverlayHost` (zero bottom cropping), redesigned viewer dock, complete EXIF/details sheet, Trash redesign, uniform 48dp menus, matching launcher icon, Sora numerals, Room indexes, Baseline Profile & R8 release optimization | [`UMBRA-v0.4.0-build5.apk`](APK/UMBRA-v0.4.0-build5.apk) |
| **v0.3.0** | `build4` | 100% offline permission lock-down, scrambled PIN dial keypad, biometric removal, four-tier WebP cache + Paging 3, Phosphor icon set & redesigned Search | [`UMBRA-v0.3.0-build4.apk`](APK/UMBRA-v0.3.0-build4.apk) |
| **v0.2.0** | `build3` | Obsidian & Porcelain visual redesign, bundled Inter Tight & Instrument Serif typography, frosted floating pill nav, and modal bottom sheets | [`UMBRA-v0.2.0-build3.apk`](APK/UMBRA-v0.2.0-build3.apk) |
| **v0.1.1** | `build2` | Added **Allow / Block In-App Screenshots** (`FLAG_SECURE`) toggle in Settings, Bento Home tile, and Viewer menu | [`UMBRA-v0.1.1-build2.apk`](APK/UMBRA-v0.1.1-build2.apk) |
| **v0.1.0** | `build1` | Initial release with private vault storage, PIN lock, AES-256-GCM encryption, Bento Home, Albums, Photo Editor, and Media3 player | [`UMBRA-v0.1.0-build1.apk`](APK/UMBRA-v0.1.0-build1.apk) |

> See [`CHANGELOG.md`](CHANGELOG.md) for the complete version-by-version breakdown.

---

## Architecture & Project Structure

UMBRA is structured around **MVVM** with a clean separation between data/security layers, dependency injection, and Jetpack Compose UI:

```text
UMBRA/
├── APK/                                  # Archived versioned APK builds (build1 – build5)
├── docs/
│   └── assets/                           # README icon & showcase artwork
├── app/
│   ├── build.gradle.kts                  # Android application config, R8 & resource shrinking
│   ├── proguard-rules.pro                # Keep rules for Room, Serialization, WorkManager & Exif
│   └── src/main/
│       ├── AndroidManifest.xml           # Offline permissions, FileProvider & disguise aliases
│       ├── baseline-prof.txt             # Startup & scroll Baseline Profile
│       ├── java/com/example/
│       │   ├── UmbraApplication.kt       # Lazy AppContainer, Coil factory & daily TrashPurgeWorker
│       │   ├── MainActivity.kt           # Edge-to-edge host, SplashScreen, PiP & root OverlayHost
│       │   ├── di/
│       │   │   └── AppContainer.kt       # Manual constructor DI graph
│       │   ├── data/
│       │   │   ├── db/                   # Room v2 database, entities, DAOs, indexes & MIGRATION_1_2
│       │   │   ├── prefs/                # Jetpack DataStore user preferences
│       │   │   ├── security/             # CryptoManager (AES-GCM) & PinManager (PBKDF2)
│       │   │   └── vault/                # VaultRepository, Thumbnails, ImportForegroundService, TrashPurgeWorker
│       │   └── ui/
│       │       ├── UmbraViewModel.kt     # Reactive StateFlow & Paging3 state management
│       │       ├── theme/                # Obsidian/Porcelain ColorScheme, Typography & Shapes
│       │       ├── components/           # OverlayHost, FloatingGlassNav, PinDialPad, CollectionHeader, UmbraIcons
│       │       └── screens/              # HomeBento, Gallery, Albums, Search, Viewer, Editor, Trash & Settings
│       └── res/                          # Adaptive/legacy icons, Phosphor vectors, bundled TTF fonts & XML configs
├── build.gradle.kts                      # Root Gradle plugin setup
├── gradle/libs.versions.toml             # Centralized version catalog
├── CHANGELOG.md                          # Detailed release notes
├── LICENSE                               # MIT License
└── README.md
```

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Language & UI** | Kotlin `2.4`, Jetpack Compose (BOM `2024.09.00`), Material 3, Navigation Compose |
| **Persistence & Paging** | Room `2.7.0` (with KSP & Paging 3 integration), Jetpack DataStore `1.1.7` |
| **Media & Imaging** | Media3 ExoPlayer `1.5.1`, Coil `2.7.0` (GIF & Video), AndroidX ExifInterface & Palette |
| **Security & Background** | Android Keystore AES-256-GCM, PBKDF2 PIN hashing, WorkManager `2.10.0` (offline daily purge) |
| **Optimization** | R8 minification, resource shrinking, Baseline Profile (`profileinstaller`), Android SplashScreen API |

---

## Building from Source

### Prerequisites
- **Android Studio** Ladybug or newer (AGP `9.1.1`)
- **JDK 11**
- **Android SDK 36** (Min SDK `26` / Android 8.0+)

### Commands

```bash
# Build debug APK
gradle :app:assembleDebug

# Build R8-minified release APK (configure signing env vars or keystore first)
gradle :app:assembleRelease

# Run local unit tests
gradle :app:testDebugUnitTest
```

---

## Contributing

Contributions, bug reports, and pull requests are welcome! Please keep all changes strictly **100% offline**—any PR introducing network permissions, analytics SDKs, or external telemetry will not be accepted.

---

## License

Licensed under the [MIT License](LICENSE).
