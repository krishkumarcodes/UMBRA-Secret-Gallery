<div align="center">

<br />

<img src="docs/assets/umbra-icon.png" width="104" height="104" alt="UMBRA App Icon" />

# UMBRA

### **Secret Offline App & Media Gallery** · *Keep it in the dark.*

<p>
  <a href="APK/UMBRA-v0.4.0-build5.apk"><img src="https://img.shields.io/badge/Release-v0.4.0%20(build5)-F4F4F6?style=for-the-badge&labelColor=111114" alt="Latest Release v0.4.0" /></a>
  <a href="#f-droid-readiness"><img src="https://img.shields.io/badge/F--Droid-Ready-1976D2?style=for-the-badge&logo=f-droid&logoColor=white&labelColor=111114" alt="F-Droid Ready" /></a>
  <a href="https://developer.android.com"><img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026--36)-3DDC84?style=for-the-badge&logo=android&logoColor=white&labelColor=111114" alt="Android 8.0+" /></a>
  <a href="https://kotlinlang.org"><img src="https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white&labelColor=111114" alt="Kotlin 2.4" /></a>
  <a href="PRIVACY.md"><img src="https://img.shields.io/badge/Network-100%25%20Offline-FF3B30?style=for-the-badge&labelColor=111114" alt="100% Offline" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-34C759?style=for-the-badge&labelColor=111114" alt="MIT License" /></a>
</p>

<p>
  <a href="#app-preview">Preview</a> •
  <a href="#overview">Overview</a> •
  <a href="#privacy--offline-guarantee">Privacy</a> •
  <a href="#features">Features</a> •
  <a href="#releases--apk-archive">Releases</a> •
  <a href="#f-droid-readiness">F-Droid</a> •
  <a href="#architecture">Architecture</a> •
  <a href="#creator">Creator</a>
</p>

</div>

---

## App Preview

<div align="center">

#### Core Navigation & Vault Flows
<table>
  <tr>
    <td align="center" width="25%"><img src="docs/screenshots/01-pin-lock.png" width="190" alt="01 - Scrambled PIN Lock" /><br /><sub><strong>01 · Scrambled PIN Lock</strong></sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/02-home-vault.png" width="190" alt="02 - Home Bento Dashboard" /><br /><sub><strong>02 · Home Vault</strong></sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/03-gallery-grid.png" width="190" alt="03 - Gallery Grid" /><br /><sub><strong>03 · Gallery Grid</strong></sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/04-albums-collections.png" width="190" alt="04 - Albums & Smart Collections" /><br /><sub><strong>04 · Albums &amp; Collections</strong></sub></td>
  </tr>
</table>

#### Vault Hub & Settings
<table>
  <tr>
    <td align="center" width="25%"><img src="docs/screenshots/05-vault-hub.png" width="190" alt="05 - Vault Hub" /><br /><sub><strong>05 · Vault Hub</strong></sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/06-security-lock.png" width="190" alt="06 - Security & Lock" /><br /><sub><strong>06 · Security &amp; Lock</strong></sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/07-appearance.png" width="190" alt="07 - Appearance & Background" /><br /><sub><strong>07 · Appearance</strong></sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/08-import-storage.png" width="190" alt="08 - Import & Storage" /><br /><sub><strong>08 · Import &amp; Storage</strong></sub></td>
  </tr>
</table>

#### Playback, Import & Trash
<table>
  <tr>
    <td align="center" width="25%"><img src="docs/screenshots/09-playback-settings.png" width="190" alt="09 - Playback Settings" /><br /><sub><strong>09 · Playback Settings</strong></sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/10-about-offline.png" width="190" alt="10 - About & Offline Proof" /><br /><sub><strong>10 · About &amp; Offline Proof</strong></sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/11-import-sheet.png" width="190" alt="11 - Import to UMBRA Sheet" /><br /><sub><strong>11 · Import Sheet</strong></sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/12-trash-selection.png" width="190" alt="12 - Trash Selection Mode" /><br /><sub><strong>12 · Trash &amp; 30d Purge</strong></sub></td>
  </tr>
</table>

#### Search, Viewer & Photo Editor
<table>
  <tr>
    <td align="center" width="25%"><img src="docs/screenshots/13-search-categories.png" width="190" alt="13 - Search Categories" /><br /><sub><strong>13 · Search Categories</strong></sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/14-search-results.png" width="190" alt="14 - Search Results" /><br /><sub><strong>14 · Search Results</strong></sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/15-media-viewer.png" width="190" alt="15 - Media Viewer" /><br /><sub><strong>15 · Media Viewer</strong></sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/16-photo-editor.png" width="190" alt="16 - Photo Editor" /><br /><sub><strong>16 · Photo Editor</strong></sub></td>
  </tr>
</table>

</div>

---

## Overview

**UMBRA** is a private, 100% offline media vault and gallery for Android engineered with **Kotlin**, **Jetpack Compose**, and **Material Design 3**. Built around an **Obsidian (`#0A0A0C`) & Porcelain (`#F4F4F6`)** design system with bundled **Inter Tight**, **Instrument Serif**, and **Sora** typography, UMBRA isolates your personal photos, videos, and GIFs inside private encrypted app storage with zero network access and zero third-party tracking.

---

## Privacy & Offline Guarantee

UMBRA is built from the ground up so it **cannot** transmit data off your device (see the full [Privacy Policy](PRIVACY.md)):

| Safeguard | Implementation |
| :--- | :--- |
| **Zero Network Permissions** | `INTERNET` and `ACCESS_NETWORK_STATE` are explicitly stripped via `tools:node="remove"` in [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml). |
| **Deny-All Network Config** | `android:usesCleartextTraffic="false"` paired with a strict [`network_security_config.xml`](app/src/main/res/xml/network_security_config.xml). |
| **Private Isolated Storage** | Media lives inside `filesDir/vault/`, hidden from Android MediaStore & gallery scanners, with `android:allowBackup="false"`. |
| **Zero Proprietary SDKs** | Pure open-source AndroidX, Kotlin, Coil, and Media3 stack—no Google Play Services, no Firebase, no analytics. |

---

## Features

<table>
<tr>
<td width="50%" valign="top">

### Security & Stealth
- **Scrambled 0–9 PIN Dial Pad:** Randomized key layout on every unlock (`PinDialPad`) with crimson touch-ring feedback, exponential lockout, and `Reduce motion` accessibility mode.
- **Chunked AES-256-GCM Encryption:** File-level encryption backed by the Android Keystore (`CryptoManager`), salted PBKDF2 PIN hashing (`PinManager`), and O(1) encrypted video seek streaming.
- **Disguise Launcher Mode:** Mask the app icon and launcher label as **Calculator** or **Notes** using Android activity aliases.
- **Screenshot Guard (`FLAG_SECURE`):** Toggle in-app screenshot blocking from Security Settings, the Home quick tile, or the Viewer menu.
- **Encrypted `.umbra` Backups:** Password-verified full vault backup/restore, album ZIP archives, and MediaStore export.

</td>
<td width="50%" valign="top">

### Gallery, Viewer & Editor
- **Bento Home Dashboard:** Live vault storage breakdown, screenshot guard tile, recently imported strip, and smart collection shortcuts.
- **Paging 3 + 4-Tier WebP Cache:** Smooth scrolling across 10,000+ items with `160px`, `384px`, `768px`, and `1536px` cached WebP tiers in Timeline, Grid, Masonry, and Card views.
- **Opaque Immersive Viewer:** Edge-to-edge viewer with pinch/double-tap zoom, 64dp squircle 5-icon dock (**Favorite**, **Info**, **Tag**, **Share**, **Edit**), and separate **Delete + Undo** squircle.
- **Media3 ExoPlayer & Photo Editor:** Hardware-accelerated playback, swipe brightness/volume gestures, subtitles, audio tracks, PiP, built-in off-thread Photo Editor, and low-overhead Slideshow.
- **EXIF Inspector & 30-Day Trash:** Full camera/video metadata sheet with one-tap GPS removal, duplicate/blur Clean-up scanner, and daily offline `WorkManager` trash purge.

</td>
</tr>
</table>

---

## Releases & APK Archive

All signed builds are archived in [`APK/`](APK/) for direct inspection, testing, and installation:

| Version | Build | Highlights | APK Download |
| :--- | :--- | :--- | :--- |
| **v0.4.0** | `build5` | **Latest** — True edge-to-edge full-screen, root `OverlayHost` (zero bottom cropping), redesigned viewer dock, complete EXIF/details sheet with GPS removal, Trash redesign + daily auto-purge, uniform 48dp menus, matching adaptive icon, Sora numerals, Room indexes, Baseline Profile & R8 optimization | [`UMBRA-v0.4.0-build5.apk`](APK/UMBRA-v0.4.0-build5.apk) |
| **v0.3.0** | `build4` | 100% offline permission lock-down, scrambled PIN dial keypad, biometric removal, four-tier WebP thumbnail cache + Paging 3, bundled Phosphor icon set & redesigned Search | [`UMBRA-v0.3.0-build4.apk`](APK/UMBRA-v0.3.0-build4.apk) |
| **v0.2.0** | `build3` | Obsidian & Porcelain Liquid Glass redesign, bundled Inter Tight & Instrument Serif typography, frosted floating pill nav, and modal bottom sheets | [`UMBRA-v0.2.0-build3.apk`](APK/UMBRA-v0.2.0-build3.apk) |
| **v0.1.1** | `build2` | Added **Allow / Block In-App Screenshots** (`FLAG_SECURE`) toggle in Vault Security Settings, Bento Home tile, and Media Viewer menu | [`UMBRA-v0.1.1-build2.apk`](APK/UMBRA-v0.1.1-build2.apk) |
| **v0.1.0** | `build1` | Initial release with private vault storage, PIN lock, AES-256-GCM encryption, Bento Home, Albums carousel & collage, Photo Editor, and Media3 player | [`UMBRA-v0.1.0-build1.apk`](APK/UMBRA-v0.1.0-build1.apk) |

> Full version history is documented in [`CHANGELOG.md`](CHANGELOG.md).

---

## F-Droid Readiness

UMBRA is configured to satisfy F-Droid's strict FOSS and reproducible-build policies:

- **OSI-Approved License:** Distributed under the [MIT License](LICENSE).
- **100% FOSS Dependencies:** Zero proprietary libraries, Play Services, Firebase, or closed-source SDKs in [`gradle/libs.versions.toml`](gradle/libs.versions.toml) and [`app/build.gradle.kts`](app/build.gradle.kts).
- **Reproducible Build Flags:** `dependenciesInfo { includeInApk = false }` strips Google Play signing/dependency metadata blocks from release APKs.
- **No Anti-Features:** Zero network permissions, zero ads, zero tracking, zero non-free assets.
- **Fastlane Store Metadata Included:** Complete listing metadata, short/full descriptions, changelog (`5.txt`), icon, and phone screenshots under [`fastlane/metadata/android/en-US/`](fastlane/metadata/android/en-US/).

---

## Architecture

UMBRA uses **MVVM** with manual constructor injection and modular separation across data, security, and UI layers:

```text
UMBRA-Secret-Gallery/
├── APK/                                    # Versioned release APKs (v0.1.0 – v0.4.0)
├── docs/
│   ├── assets/                             # App icon asset
│   └── screenshots/                        # 16 chronological app screenshots (01 – 16)
├── fastlane/metadata/android/en-US/        # F-Droid store listing, changelogs & screenshots
├── app/
│   ├── build.gradle.kts                    # Android config, R8 minification & resource shrinking
│   ├── proguard-rules.pro                  # ProGuard/R8 rules for Room, WorkManager & Exif
│   └── src/main/
│       ├── AndroidManifest.xml             # Offline manifest, FileProvider & disguise aliases
│       ├── baseline-prof.txt               # Startup & grid scroll Baseline Profile
│       ├── java/com/example/
│       │   ├── UmbraApplication.kt         # Lazy AppContainer, Coil factory & TrashPurgeWorker
│       │   ├── MainActivity.kt             # Edge-to-edge host, SplashScreen, PiP & OverlayHost
│       │   ├── di/AppContainer.kt          # Dependency graph
│       │   ├── data/
│       │   │   ├── db/                     # Room v2 entities, DAOs, indexes & MIGRATION_1_2
│       │   │   ├── prefs/                  # Jetpack DataStore preferences
│       │   │   ├── security/               # CryptoManager (AES-GCM) & PinManager (PBKDF2)
│       │   │   └── vault/                  # VaultRepository, thumbnails, importer, exporter & worker
│       │   └── ui/
│       │       ├── UmbraViewModel.kt       # Reactive StateFlow & Paging 3 streams
│       │       ├── theme/                  # Obsidian/Porcelain theme, Color, Type & Shapes
│       │       ├── components/             # OverlayHost, FloatingGlassNav, PinDialPad, UmbraIcons
│       │       └── screens/                # HomeBento, Gallery, Albums, Search, Viewer, Editor, Trash & Settings
│       └── res/                            # Adaptive icons, Phosphor vectors, fonts & XML configs
├── CHANGELOG.md
├── LICENSE
├── PRIVACY.md
└── README.md
```

---

## Tech Stack

| Layer | Libraries & APIs |
| :--- | :--- |
| **Language & UI** | Kotlin `2.4` • Jetpack Compose (BOM `2024.09.00`) • Material 3 • Navigation Compose |
| **Database & Paging** | Room `2.7.0` (KSP + Paging 3) • Jetpack DataStore `1.1.7` |
| **Media & Graphics** | Media3 ExoPlayer `1.5.1` • Coil `2.7.0` (GIF + Video) • ExifInterface • Palette |
| **Security & Scheduling** | Android Keystore AES-256-GCM • PBKDF2 • WorkManager `2.10.0` (offline) |
| **Build Optimization** | R8 Minification • Resource Shrinking • Baseline Profile • SplashScreen API |

---

## Building from Source

### Prerequisites
- **Android Studio** Ladybug or newer (AGP `9.1.1`)
- **JDK 11**
- **Android SDK 36** (Min SDK `26` / Android 8.0+)

### Commands

```bash
# Clone the repository
git clone https://github.com/krishkumarcodes/UMBRA-Secret-Gallery.git
cd UMBRA-Secret-Gallery

# Assemble debug APK
./gradlew :app:assembleDebug

# Assemble R8-minified release APK (configure signing keystore env vars first)
./gradlew :app:assembleRelease

# Run unit tests
./gradlew :app:testDebugUnitTest
```

---

## Creator

<div align="center">

<table>
  <tr>
    <td align="center" width="140">
      <a href="https://github.com/krishkumarcodes">
        <img src="https://avatars.githubusercontent.com/u/300054279?v=4" width="96" height="96" alt="Showden (@krishkumarcodes)" />
      </a>
    </td>
    <td valign="middle">
      <strong>Showden</strong> (<code>@krishkumarcodes</code>)<br />
      <em>Creator &amp; Lead Developer of UMBRA</em><br /><br />
      <a href="https://github.com/krishkumarcodes"><img src="https://img.shields.io/badge/GitHub-krishkumarcodes-F4F4F6?style=flat-square&logo=github&logoColor=111114" alt="GitHub" /></a>
      <a href="mailto:krishkumarcodes@gmail.com"><img src="https://img.shields.io/badge/Email-krishkumarcodes%40gmail.com-FF3B30?style=flat-square&logo=gmail&logoColor=white" alt="Email" /></a>
    </td>
  </tr>
</table>

</div>

---

## License

UMBRA is free and open-source software licensed under the **[MIT License](LICENSE)**.  
Privacy Policy: **[PRIVACY.md](PRIVACY.md)** · Contributions, issues, and pull requests are welcome—please keep all changes strictly **100% offline**.
