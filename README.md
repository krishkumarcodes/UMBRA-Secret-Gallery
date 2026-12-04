<div align="center">

# 🥷 UMBRA
### *Private Offline Media Vault & Gallery*

[![Version](https://img.shields.io/badge/version-v0.4.0-emerald?style=flat-square)](APK/UMBRA-v0.4.0-build5.apk)
[![Android](https://img.shields.io/badge/Platform-Android%2026%2B-blue?style=flat-square)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4-purple?style=flat-square)](https://kotlinlang.org)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-M3-cyan?style=flat-square)](https://developer.android.com/jetpack/compose)
[![License](https://img.shields.io/badge/License-MIT-green?style=flat-square)](LICENSE)

*An uncompromisingly private, offline-first media gallery and secure vault built with Jetpack Compose, Material Design 3, and AES-256 encryption.*

</div>

---

## ✨ Overview

**UMBRA** is a state-of-the-art Android media gallery and encrypted vault designed for users who value absolute digital privacy. Operating **100% offline** (stripped of all internet and network permissions), UMBRA combines an exquisite **Liquid Glass / Obsidian & Porcelain** design system with robust security features including a scrambled PIN dial keypad, AES-256-GCM chunked file encryption, tiered WebP thumbnail caching, Paging 3 pagination, and an in-composition overlay host.

---

## 📸 Screenshots & UI Preview

| Bento Dashboard | Gallery Timeline | Vault Viewer | Secure PIN Lock |
| :---: | :---: | :---: | :---: |
| *Dark Obsidian theme with widgets, status, and instant search* | *Fluid Paging 3 timeline with fast-scroll date bubbles* | *Opaque immersive viewer with 5-icon action dock* | *Scrambled 0–9 dial pad with crimson ripple feedback* |

---

## 🚀 Key Features

- **🛡️ 100% Offline Lock-Down:** Stripped of `INTERNET` and `ACCESS_NETWORK_STATE` permissions with a strict deny-all network security config. Zero telemetry or data leakage.
- **🔐 Encrypted Private Vault:** AES-256-GCM file encryption backed by Android Keystore and salted PBKDF2 PIN hashing.
- **🔢 Scrambled PIN Dial Pad:** Dedicated scrambled 0–9 keypad preventing shoulder-surfing, with crimson tactile touch feedback and spring animations.
- **🎨 Liquid Glass UI & Design System:** Crafted with Obsidian (`#0A0A0C`), Porcelain (`#F4F4F6`), bundled **Inter Tight**, **Instrument Serif**, and **Sora** tabular numbers.
- **📐 True Edge-to-Edge & Overlay Host:** Immersive edge-to-edge rendering with a transparent navigation bar, status bar integration, and an in-composition `OverlayHost` ensuring bottom sheets and dialogs never clip.
- **⚡ High-Performance Architecture:** Four-tier WebP thumbnail cache (`160px`, `384px`, `768px`, `1536px`), Paging 3 grid streaming, Room database indexes, and R8 minification.
- **🎬 Media3 ExoPlayer & Tools:** Encrypted O(1) video streaming, built-in photo editor, EXIF metadata viewer, slideshow mode, and bulk export to phone gallery.

---

## 📦 Release APKs

All tagged release builds are safely stored in the `/APK` directory for direct sideloading and testing:

| Version | Build Tag | Release Date | APK Artifact | Status |
| :--- | :--- | :--- | :--- | :--- |
| **v0.4.0** | `build5` | December 2026 | [`UMBRA-v0.4.0-build5.apk`](APK/UMBRA-v0.4.0-build5.apk) | ⭐ Latest (Edge-to-edge, OverlayHost, Viewer Redesign) |
| **v0.3.0** | `build4` | December 2026 | [`UMBRA-v0.3.0-build4.apk`](APK/UMBRA-v0.3.0-build4.apk) | Offline lock-down, Scrambled PIN, Tiered WebP cache |
| **v0.2.0** | `build3` | November 2026 | [`UMBRA-v0.2.0-build3.apk`](APK/UMBRA-v0.2.0-build3.apk) | Obsidian & Porcelain redesign, Modal sheets |
| **v0.1.1** | `build2` | November 2026 | [`UMBRA-v0.1.1-build2.apk`](APK/UMBRA-v0.1.1-build2.apk) | Screenshot toggle & Bento Quick Tile |
| **v0.1.0** | `build1` | October 2026 | [`UMBRA-v0.1.0-build1.apk`](APK/UMBRA-v0.1.0-build1.apk) | Initial release |

---

## 🏗️ Project Architecture & File Structure

UMBRA follows clean **MVVM architecture** with modular separation of concerns:

```text
/
├── APK/                          # Compiled release APK artifacts (v0.1.0 to v0.4.0)
├── app/
│   ├── build.gradle.kts            # App-level Gradle configuration (R8 enabled)
│   └── src/main/
│       ├── AndroidManifest.xml     # Offline security config & activity aliases
│       ├── baseline-prof.txt       # Baseline Profile for fast cold start & scrolling
│       ├── java/com/example/
│       │   ├── MainActivity.kt     # Root host, edge-to-edge window setup & navigation
│       │   ├── UmbraApplication.kt # Application context & lazy background purge worker
│       │   ├── data/               # Data layer
│       │   │   ├── db/             # Room Database, DAOs, Entities, MIGRATION_1_2
│       │   │   ├── prefs/          # DataStore preferences repository
│       │   │   ├── security/       # AES-256 CryptoManager & PBKDF2 PinManager
│       │   │   └── vault/          # Vault repository & TrashPurgeWorker
│       │   ├── di/                 # Dependency injection container (AppContainer)
│       │   └── ui/                 # Presentation layer
│       │       ├── UmbraViewModel.kt # Central ViewModel managing UI state & flows
│       │       ├── components/     # Reusable UI primitives (OverlayHost, GlassSurface, etc.)
│       │       └── screens/        # Screen composables (Gallery, Albums, Vault, Viewer, etc.)
│       └── res/                    # Resources (drawables, fonts, values, xml)
├── build.gradle.kts                # Project-level build configuration
├── settings.gradle.kts             # Gradle settings & repositories
├── CHANGELOG.md                    # Detailed version history and changelog
└── metadata.json                   # AI Studio platform metadata
```

---

## 🛠️ Building & Development

Prerequisites:
- Android Studio Ladybug / Koala or later
- Android SDK 36 (Compile & Target SDK)
- JDK 11

To build the project locally via terminal:

```bash
# Assemble debug APK
gradle :app:assembleDebug

# Assemble release APK (requires keystore configuration)
gradle :app:assembleRelease

# Run unit and Robolectric test suite
gradle :app:testDebugUnitTest
```

---

## 📄 Changelog

See [CHANGELOG.md](CHANGELOG.md) for full version history, breaking changes, and migration details.

---

## 📜 License

Distributed under the **MIT License**. See [LICENSE](LICENSE) for more information.
