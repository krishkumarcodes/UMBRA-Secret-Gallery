<div align="center">

<br />

<img src="docs/assets/umbra-icon.png" width="112" height="112" alt="UMBRA App Icon" />

# UMBRA

### **Secret Offline App & Media Gallery** · *Keep it in the dark.*

*An uncompromisingly private, zero-network photo & video vault for Android—crafted with Kotlin, Jetpack Compose, Obsidian & Porcelain Material 3 aesthetics, and hardware-backed encryption.*

<p>
  <a href="https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/latest"><img src="https://img.shields.io/badge/Latest%20%26%20Most%20Stable-v0.9.0%20(build13)-34C759?style=for-the-badge&labelColor=111114" alt="Latest & Most Stable Release v0.9.0" /></a>
  <a href="#f-droid--open-source-compliance"><img src="https://img.shields.io/badge/F--Droid-Ready-1976D2?style=for-the-badge&logo=f-droid&logoColor=white&labelColor=111114" alt="F-Droid Ready" /></a>
  <a href="https://developer.android.com"><img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026--36)-3DDC84?style=for-the-badge&logo=android&logoColor=white&labelColor=111114" alt="Android 8.0+" /></a>
  <a href="https://kotlinlang.org"><img src="https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white&labelColor=111114" alt="Kotlin 2.4" /></a>
  <a href="PRIVACY.md"><img src="https://img.shields.io/badge/Network-100%25%20Offline-FF3B30?style=for-the-badge&labelColor=111114" alt="100% Offline" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-34C759?style=for-the-badge&labelColor=111114" alt="MIT License" /></a>
</p>

<p>
  <a href="https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/stargazers"><img src="https://img.shields.io/github/stars/krishkumarcodes/UMBRA-Secret-Gallery?style=flat-square&color=F4F4F6&labelColor=18181C" alt="GitHub Stars" /></a>
  <a href="https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/network/members"><img src="https://img.shields.io/github/forks/krishkumarcodes/UMBRA-Secret-Gallery?style=flat-square&color=F4F4F6&labelColor=18181C" alt="GitHub Forks" /></a>
  <a href="https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/issues"><img src="https://img.shields.io/github/issues/krishkumarcodes/UMBRA-Secret-Gallery?style=flat-square&color=F4F4F6&labelColor=18181C" alt="GitHub Issues" /></a>
  <a href="https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/commits/main"><img src="https://img.shields.io/github/last-commit/krishkumarcodes/UMBRA-Secret-Gallery?style=flat-square&color=F4F4F6&labelColor=18181C" alt="Last Commit" /></a>
</p>

<p>
  <a href="#app-preview">Preview</a> •
  <a href="#why-umbra">Why UMBRA</a> •
  <a href="#features">Features</a> •
  <a href="#security-architecture">Security Flow</a> •
  <a href="#releases--apk-archive">Releases</a> •
  <a href="#f-droid--open-source-compliance">F-Droid</a> •
  <a href="#building-from-source">Build</a> •
  <a href="#creator">Creator</a>
</p>

</div>

---

## App Preview

> Full chronological walkthrough (`01 → 16`) captured directly on device running **UMBRA v0.4.0 (build5)**.

<div align="center">

<table>
  <tr>
    <th colspan="4" align="left">01 – 04 · Lock Screen, Bento Home, Gallery &amp; Albums</th>
  </tr>
  <tr>
    <td align="center" width="25%"><img src="docs/screenshots/01-pin-lock.png" width="195" alt="01 - Scrambled PIN Lock" /><br /><sub><strong>01 · Scrambled PIN Lock</strong><br />Randomized keypad &amp; custom bg</sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/02-home-vault.png" width="195" alt="02 - Home Bento Dashboard" /><br /><sub><strong>02 · Home Vault</strong><br />Bento stats &amp; recent imports</sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/03-gallery-grid.png" width="195" alt="03 - Gallery Grid" /><br /><sub><strong>03 · Gallery Grid</strong><br />Paging 3 grids &amp; view switcher</sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/04-albums-collections.png" width="195" alt="04 - Albums & Smart Collections" /><br /><sub><strong>04 · Albums &amp; Collections</strong><br />Smart buckets &amp; custom albums</sub></td>
  </tr>
  <tr>
    <th colspan="4" align="left">05 – 08 · Vault Hub, Security, Appearance &amp; Storage</th>
  </tr>
  <tr>
    <td align="center" width="25%"><img src="docs/screenshots/05-vault-hub.png" width="195" alt="05 - Vault Hub" /><br /><sub><strong>05 · Vault Hub</strong><br />Local profile &amp; quick import</sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/06-security-lock.png" width="195" alt="06 - Security & Lock" /><br /><sub><strong>06 · Security &amp; Lock</strong><br />AES-256-GCM, PIN &amp; disguise</sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/07-appearance.png" width="195" alt="07 - Appearance & Background" /><br /><sub><strong>07 · Appearance</strong><br />Themes, blur &amp; dim preview</sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/08-import-storage.png" width="195" alt="08 - Import & Storage" /><br /><sub><strong>08 · Import &amp; Storage</strong><br />Dedup, GPS strip &amp; WebP tiers</sub></td>
  </tr>
  <tr>
    <th colspan="4" align="left">09 – 12 · Playback, Offline Proof, Import Sheet &amp; Trash</th>
  </tr>
  <tr>
    <td align="center" width="25%"><img src="docs/screenshots/09-playback-settings.png" width="195" alt="09 - Playback Settings" /><br /><sub><strong>09 · Playback Settings</strong><br />Speed, gestures &amp; HW decode</sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/10-about-offline.png" width="195" alt="10 - About & Offline Proof" /><br /><sub><strong>10 · Offline Proof</strong><br />Version info &amp; zero network</sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/11-import-sheet.png" width="195" alt="11 - Import to UMBRA Sheet" /><br /><sub><strong>11 · Import Sheet</strong><br />In-app OverlayHost bottom sheet</sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/12-trash-selection.png" width="195" alt="12 - Trash Selection Mode" /><br /><sub><strong>12 · 30-Day Trash</strong><br />Countdown pills &amp; restore dock</sub></td>
  </tr>
  <tr>
    <th colspan="4" align="left">13 – 16 · Search, Filters, Opaque Viewer &amp; Photo Editor</th>
  </tr>
  <tr>
    <td align="center" width="25%"><img src="docs/screenshots/13-search-categories.png" width="195" alt="13 - Search Categories" /><br /><sub><strong>13 · Search Categories</strong><br />Media buckets &amp; quick filters</sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/14-search-results.png" width="195" alt="14 - Search Results" /><br /><sub><strong>14 · Search Results</strong><br />150ms debounced tag search</sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/15-media-viewer.png" width="195" alt="15 - Media Viewer" /><br /><sub><strong>15 · Media Viewer</strong><br />5-icon dock &amp; Delete squircle</sub></td>
    <td align="center" width="25%"><img src="docs/screenshots/16-photo-editor.png" width="195" alt="16 - Photo Editor" /><br /><sub><strong>16 · Photo Editor</strong><br />Crop, filters &amp; adjustments</sub></td>
  </tr>
</table>

</div>

---

## Why UMBRA

Most gallery "vault" apps pack ads, analytics trackers, cloud lock-in, or full internet access behind a simple lock screen. **UMBRA** takes a strict privacy-first engineering approach:

| Capability | Typical Vault Apps | UMBRA |
| :--- | :--- | :--- |
| **Internet Permission** | Often requested for ads or telemetry | **Explicitly stripped** (`tools:node="remove"`) |
| **Network Security** | Plaintext or cloud sync endpoints | **Deny-all** `network_security_config.xml` |
| **Cloud Auto-Backup** | Often enabled by default | **Disabled** (`android:allowBackup="false"`) |
| **Keypad Privacy** | Fixed layout vulnerable to smudges/glances | **Scrambled 0–9 dial pad** on every unlock |
| **File Protection** | Simple hidden `.nomedia` folder | **Sharded `noBackupFilesDir` Shield Storage + optional AES-256-GCM** |
| **Licensing & Transparency** | Closed source with in-app subscriptions | **100% Free & Open Source (MIT)** |

---

## Features

<table>
<tr>
<td width="50%" valign="top">

### Security & Stealth
- **Zero Storage, Media, Camera, or Internet Permissions:** `INTERNET`, `ACCESS_NETWORK_STATE`, `CAMERA`, `READ_MEDIA_*`, and legacy storage permissions are stripped via `tools:node="remove"` and guarded at build time—imports use Android Photo Picker / SAF and system camera intents via `FileProvider`.
- **Shield Storage (Default ON) + AES-256-GCM:** Opaque 32-hex filenames inside two-level sharded `noBackupFilesDir` folders with streaming `SplitMix64` header scrambling, optional chunked Android Keystore AES-256-GCM encryption, and best-effort **Secure delete** header overwrite.
- **Scrambled 0–9 PIN Dial Pad:** Zero-lag draw-phase `PinDialPad` randomized on every unlock, salted PBKDF2 hashing, exponential lockout, dedicated geometric lock pattern, and tapjacking protection.
- **Disguise & Privacy Controls:** Switch launcher icon/label to **Calculator** or **Notes**, toggle `FLAG_SECURE` screenshot blocking anytime, and export/restore encrypted `.umbra` v2 backups with SHA-256 verification.

</td>
<td width="50%" valign="top">

### Gallery, Viewer & Editor
- **Bento Home & Unified Grid Gestures:** Live storage breakdown, cohesive `280ms` Hold-to-Peek previews, and `>14dp` Hold-and-Drag range multi-select with circular action dock across every grid.
- **Paging 3 + 4-Tier 92% WebP Cache:** Smooth scrolling with deterministic tie-breaker sorting (`Newest`, `Oldest`, `Name`, `Size`, `Recently imported`, `Type`), `6dp`/`16dp` hairline tiles, sticky Timeline headers, and fast date scrubber.
- **Frozen-Snapshot `HorizontalPager` Viewer & `ZoomableImage`:** Immutable session ID snapshot with `key(mediaId)` pages (zero shuffling on favorite, import, or delete), centroid pinch-zoom (`1×–8×`), `BitmapRegionDecoder` tiling (`>4096px`), **Rotate view**, and **Fit / Fill**.
- **Swipe-Up Half/Full Overview Panel & Real Search:** 1:1 finger-tracked swipe-up **Overview** sheet with quick **Favorite / Tag / Delete** actions & 4-column date-grouped jump grid, plus diacritic/case-insensitive AND/OR **Search & Filters**.
- **Two-Photo Compare, Media3 Player & Photo Editor:** Linked-zoom **Side-by-side** / **Reveal slider** Compare mode, single shared ExoPlayer (`±10s` skips, brightness/volume swipes, subtitles, PiP), darkroom Photo Editor, and EXIF/GPS scrubber.

</td>
</tr>
</table>

---

## Security Architecture

```mermaid
flowchart LR
    A["Photo Picker / SAF / FileProvider Camera"] --> B["MediaImporter<br/>(SHA-256 Dedup + Optional EXIF GPS Strip)"]
    B --> C["Shield Storage (noBackupFilesDir)<br/>32-Hex Sharded + SplitMix64 Header Scramble"]
    C --> D{"AES-256-GCM<br/>Enabled?"}
    D -- Yes --> E["Android Keystore<br/>Chunked AES-GCM Cipher"]
    D -- No --> F["Shielded Private Storage"]
    E --> G["4-Tier WebP Cache<br/>160 / 384 / 768 / 1536px"]
    F --> G
    G --> H["Room v4 (FTS4 + WAL) + Paging 3<br/>Indexed Local DB"]
    H --> I["Frozen-Snapshot Viewer / Media3 / Editor"]

    style A fill:#18181C,stroke:#33333A,color:#F4F4F6
    style B fill:#18181C,stroke:#33333A,color:#F4F4F6
    style C fill:#18181C,stroke:#33333A,color:#F4F4F6
    style D fill:#24242A,stroke:#555562,color:#F4F4F6
    style E fill:#1C1214,stroke:#FF3B30,color:#F4F4F6
    style F fill:#18181C,stroke:#33333A,color:#F4F4F6
    style G fill:#18181C,stroke:#33333A,color:#F4F4F6
    style H fill:#18181C,stroke:#33333A,color:#F4F4F6
    style I fill:#18181C,stroke:#3DDC84,color:#F4F4F6
```

> **Zero Network Boundary:** `INTERNET` and `ACCESS_NETWORK_STATE` are stripped at manifest merge time—see the full [`PRIVACY.md`](PRIVACY.md).

---

## Releases & APK Archive

> [!TIP]
> **Recommended Download — [`UMBRA v0.9.0 (build13)`](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/tag/v0.9.0)** is the **latest and most stable** release. It freezes an immutable viewer ID snapshot (`key(mediaId)` + deterministic SQL/Kotlin tie-breakers) to completely eliminate photo shuffling, rebuilds the viewer **Overview** panel (`1:1` finger swipe-up with Half Quick Actions + Full date-grouped 4-column jump grid while removing the dial slider), unifies tab switching via `TabNavigationController`, unifies `280ms` Hold-to-Peek + `>14dp` Hold-and-Drag selection (no toggle needed), enforces **zero storage, media, camera, or internet permissions** at build time, powers ViewModel-backed diacritic/case-insensitive AND/OR **Search & Filters**, and delivers a full Light/Dark/AMOLED UI pass—while keeping the exact same signing certificate so you can update directly over `v0.1.0–v0.8.0` without uninstalling.

<div align="center">

<table>
  <tr>
    <td align="center">
      <strong>Recommended · Latest &amp; Most Stable Release</strong><br /><br />
      <a href="https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/tag/v0.9.0"><img src="https://img.shields.io/badge/Download%20APK-UMBRA%20v0.9.0%20(Most%20Stable)-34C759?style=for-the-badge&logo=android&logoColor=white&labelColor=111114" alt="Download UMBRA v0.9.0" /></a>
      &nbsp;
      <a href="https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases"><img src="https://img.shields.io/badge/All%20GitHub%20Releases-v0.1.0%20--%20v0.9.0-F4F4F6?style=for-the-badge&logo=github&logoColor=111114&labelColor=18181C" alt="All GitHub Releases" /></a>
    </td>
  </tr>
</table>

</div>

All versioned APKs are available on [GitHub Releases](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases) and archived in [`APK/`](APK/). Every build shares package ID `com.aistudio.umbravault.xkqmv` and the same signing certificate so updates install cleanly in place without losing vault data:

| Version | Status | Build | Highlights | Download |
| :--- | :--- | :--- | :--- | :--- |
| **[`v0.9.0`](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/tag/v0.9.0)** | **Latest · Most Stable** | `build13` | Frozen viewer ID snapshot & tie-breakers (zero shuffling); rebuilt 1:1 swipe-up Half/Full Overview panel (dial slider removed); unified `TabNavigationController`; cohesive Hold-to-Peek + Drag-select state machine; zero storage/media/camera/internet permissions + build-time verification; ViewModel Search & UI token pass | [GitHub Release](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/download/v0.9.0/UMBRA-v0.9.0-build13.apk) • [Repo APK](APK/UMBRA-v0.9.0-build13.apk) |
| **[`v0.8.0`](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/tag/v0.8.0)** | Archived | `build12` | Shield Storage (default ON) with opaque 32-hex sharded no-backup files & streaming header scrambling; central `VaultFileAccess`; atomic resumable migrator + Secure delete; tapjacking & API 33+ recents hardening; collapsing titles, stacked album covers, empty illustrations & settings hero headers | [GitHub Release](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/download/v0.8.0/UMBRA-v0.8.0-build12.apk) • [Repo APK](APK/UMBRA-v0.8.0-build12.apk) |
| **[`v0.7.0`](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/tag/v0.7.0)** | Archived | `build11` | Zero-lag draw-phase PIN dial & off-thread unlock; cached geometric Lock Screen pattern (custom wallpaper inside unlocked app only); removed redundant item/album locks; R8 full mode, Baseline Profile, Room v3 FTS4 + WAL & `.umbra` v2 SHA-256 backups | [GitHub Release](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/download/v0.7.0/UMBRA-v0.7.0-build11.apk) • [Repo APK](APK/UMBRA-v0.7.0-build11.apk) |
| **[`v0.6.0`](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/tag/v0.6.0)** | Archived | `build10` | Unified Hold-to-Peek + Hold-and-Drag range multi-select & circular dock across all grids; original-resolution screen-fit + tiled decoding (`ARGB_8888`, `92%` WebP tiers); polished Timeline Dial & Peek card; redesigned edge-to-edge Photo Editor with intensity filters & full-res saving | [GitHub Release](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/download/v0.6.0/UMBRA-v0.6.0-build10.apk) • [Repo APK](APK/UMBRA-v0.6.0-build10.apk) |
| **[`v0.5.3`](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/tag/v0.5.3)** | Archived | `build9` | Hold-and-Drag range multi-select coexisting with Hold-to-Peek across Gallery, Albums, Trash & Search; original-resolution `ARGB_8888` viewer & `92–95%` WebP thumbnails/peek; enhanced Timeline Dial, unclipped `UmbraSlider`, bounded Peek card & tabbed darkroom Photo Editor | [GitHub Release](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/download/v0.5.3/UMBRA-v0.5.3-build9.apk) • [Repo APK](APK/UMBRA-v0.5.3-build9.apk) |
| **[`v0.5.2`](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/tag/v0.5.2)** | Archived | `build8` | Fixed Photo Editor crop sampling & EXIF orientation handling, wired real Media3 audio track selection, fixed API 26 display cutout & restricted EXIF lint errors, added Android 12+ PiP params, and verified 0 lint errors / 0 warnings | [GitHub Release](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/download/v0.5.2/UMBRA-v0.5.2-build8.apk) • [Repo APK](APK/UMBRA-v0.5.2-build8.apk) |
| **[`v0.5.1`](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/tag/v0.5.1)** | Archived | `build7` | Redesigned **Timeline Dial** (32-bar overview strip, fisheye ruler, ember center needle, month labels, grab handle) and **Circular Action Dock** (64dp capsule with 5 circular action buttons + separate round red Delete button), plus full collection viewer and compare mode | [GitHub Release](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/download/v0.5.1/UMBRA-v0.5.1-build7.apk) • [Repo APK](APK/UMBRA-v0.5.1-build7.apk) |
| **[`v0.5.0`](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/tag/v0.5.0)** | Archived | `build6` | Full-collection `HorizontalPager` viewer, centroid `ZoomableImage`, dial slider, Quick panel, and shared ExoPlayer | [GitHub Release](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/download/v0.5.0/UMBRA-v0.5.0-build6.apk) • [Repo APK](APK/UMBRA-v0.5.0-build6.apk) |
| **[`v0.4.0`](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/tag/v0.4.0)** | Archived | `build5` | True edge-to-edge full-screen, root `OverlayHost` (zero bottom cropping), redesigned viewer dock, complete EXIF/details sheet with GPS removal, Trash redesign + daily auto-purge, uniform 48dp menus, matching adaptive icon, Sora numerals, Room indexes & Baseline Profile | [GitHub Release](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/download/v0.4.0/UMBRA-v0.4.0-build5.apk) • [Repo APK](APK/UMBRA-v0.4.0-build5.apk) |
| **[`v0.3.0`](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/tag/v0.3.0)** | Archived | `build4` | 100% offline permission lock-down, scrambled PIN dial keypad, biometric removal, four-tier WebP thumbnail cache + Paging 3, bundled Phosphor icon set & redesigned Search | [GitHub Release](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/download/v0.3.0/UMBRA-v0.3.0-build4.apk) • [Repo APK](APK/UMBRA-v0.3.0-build4.apk) |
| **[`v0.2.0`](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/tag/v0.2.0)** | Archived | `build3` | Obsidian & Porcelain Liquid Glass redesign, bundled Inter Tight & Instrument Serif typography, frosted floating pill nav, and modal bottom sheets | [GitHub Release](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/download/v0.2.0/UMBRA-v0.2.0-build3.apk) • [Repo APK](APK/UMBRA-v0.2.0-build3.apk) |
| **[`v0.1.1`](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/tag/v0.1.1)** | Archived | `build2` | Added **Allow / Block In-App Screenshots** (`FLAG_SECURE`) toggle in Vault Security Settings, Bento Home tile, and Media Viewer menu | [GitHub Release](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/download/v0.1.1/UMBRA-v0.1.1-build2.apk) • [Repo APK](APK/UMBRA-v0.1.1-build2.apk) |
| **[`v0.1.0`](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/tag/v0.1.0)** | Archived | `build1` | Initial release with private vault storage, PIN lock, AES-256-GCM encryption, Bento Home, Albums carousel & collage, Photo Editor, and Media3 player | [GitHub Release](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery/releases/download/v0.1.0/UMBRA-v0.1.0-build1.apk) • [Repo APK](APK/UMBRA-v0.1.0-build1.apk) |

> See [`CHANGELOG.md`](CHANGELOG.md) for the complete version-by-version changelog. Older releases are kept for transparency and testing—**always install `v0.9.0` for daily use.**

---

## F-Droid & Open Source Compliance

UMBRA is structured to meet F-Droid's FOSS and reproducible-build guidelines:

- **OSI-Approved License:** Distributed under the [MIT License](LICENSE).
- **100% FOSS Dependencies:** Zero proprietary libraries, Google Play Services, Firebase, or closed-source SDKs in [`gradle/libs.versions.toml`](gradle/libs.versions.toml) and [`app/build.gradle.kts`](app/build.gradle.kts).
- **Reproducible Build Flags:** `dependenciesInfo { includeInApk = false }` omits Google Play dependency metadata blocks from release APKs.
- **No Anti-Features:** Zero network permissions, zero ads, zero tracking, zero non-free assets.
- **Fastlane Store Metadata Included:** Complete listing text, descriptions, changelogs (`5.txt`–`13.txt`), icon, and phone screenshots under [`fastlane/metadata/android/en-US/`](fastlane/metadata/android/en-US/).

<details>
<summary><strong>Verify APK permissions &amp; authentic signing certificate</strong></summary>

```bash
# 1. Confirm zero network, camera, or storage permissions
aapt2 dump permissions APK/UMBRA-v0.9.0-build13.apk
# Confirms INTERNET, ACCESS_NETWORK_STATE, CAMERA, READ_MEDIA_*, and READ/WRITE_EXTERNAL_STORAGE are absent

# 2. Verify consistent developer signing certificate across v0.1.0 -> v0.9.0 (in-place upgrades)
apksigner verify --print-certs APK/UMBRA-v0.9.0-build13.apk
# Expected SHA-256 digest: b33d2e4906a67cb208e898963eba81522cd2cfb1a32a5842d0d760e0d872337d
```

</details>

---

## Tech Stack & Project Structure

| Layer | Libraries & APIs |
| :--- | :--- |
| **Language & UI** | Kotlin `2.4` • Jetpack Compose (BOM `2024.09.00`) • Material 3 • Navigation Compose |
| **Database & Paging** | Room `2.7.0` (KSP + Paging 3) • Jetpack DataStore `1.1.7` |
| **Media & Graphics** | Media3 ExoPlayer `1.5.1` • Coil `2.7.0` (GIF + Video) • ExifInterface • Palette |
| **Security & Scheduling** | Android Keystore AES-256-GCM • PBKDF2 • WorkManager `2.10.0` (offline) |
| **Build Optimization** | R8 Minification • Resource Shrinking • Baseline Profile • SplashScreen API |

<details>
<summary><strong>Expand full repository directory tree</strong></summary>

```text
UMBRA-Secret-Gallery/
├── APK/                                    # Versioned release APKs (v0.1.0 – v0.9.0)
├── docs/
│   ├── assets/                             # App icon asset
│   └── screenshots/                        # 16 chronological app screenshots (01 – 16)
├── fastlane/metadata/android/en-US/        # F-Droid store listing, changelogs (5.txt–13.txt) & screenshots
├── app/
│   ├── build.gradle.kts                    # Android config, R8 minification, resource shrinking & manifest permission check
│   ├── proguard-rules.pro                  # ProGuard/R8 rules for Room, WorkManager & Exif
│   └── src/main/
│       ├── AndroidManifest.xml             # Offline & zero-storage/camera manifest, FileProvider & disguise aliases
│       ├── baseline-prof.txt               # Startup & grid scroll Baseline Profile
│       ├── java/com/example/
│       │   ├── UmbraApplication.kt         # Lazy AppContainer, Coil factory & TrashPurgeWorker
│       │   ├── MainActivity.kt             # Edge-to-edge host, SplashScreen, PiP & OverlayHost
│       │   ├── di/AppContainer.kt          # Manual dependency container
│       │   ├── data/
│       │   │   ├── db/                     # Room v4 entities (FTS4), DAOs, indexes & migrations
│       │   │   ├── prefs/                  # Jetpack DataStore preferences
│       │   │   ├── security/               # CryptoManager (AES-GCM), PinManager (PBKDF2) & ShieldScrambler
│       │   │   └── vault/                  # VaultFileAccess, ShieldMigrator, SearchFilterEngine, ViewerSnapshotState, etc.
│       │   └── ui/
│       │       ├── UmbraViewModel.kt       # Reactive StateFlow, Paging 3 & ViewModel Search pipeline
│       │       ├── navigation/             # Unified TabNavigationController & BackHandler routing
│       │       ├── theme/                  # Obsidian/Porcelain theme, Color, Type & Shapes
│       │       ├── components/             # OverlayHost, ZoomableImage, ViewerQuickPanel, GridGestureStateMachine, Haptics, UmbraIcons
│       │       └── screens/                # HomeBento, Gallery, Albums, Search, Viewer, Compare, Editor, Trash & Settings
│       └── res/                            # Adaptive icons, Phosphor vectors, fonts & XML configs
├── CHANGELOG.md
├── LICENSE
├── PRIVACY.md
├── README.md
└── SUBMISSION.md
```

</details>

---

## Building from Source

### Prerequisites
- **Android Studio** Ladybug or newer (AGP `9.1.1`)
- **JDK 11**
- **Android SDK 36** (Min SDK `26` / Android 8.0+)

```bash
# Clone the repository
git clone https://github.com/krishkumarcodes/UMBRA-Secret-Gallery.git
cd UMBRA-Secret-Gallery

# Assemble debug APK
./gradlew :app:assembleDebug

# Assemble R8-minified release APK (configure signing keystore env vars first)
./gradlew :app:assembleRelease

# Run local unit tests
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

<br />

If **UMBRA** keeps your private media safe, consider giving the repository a **Star** ⭐

</div>

---

## License & Privacy

UMBRA is free and open-source software licensed under the **[MIT License](LICENSE)** · **[Privacy Policy](PRIVACY.md)**  
Contributions, issues, and pull requests are welcome—please keep all changes strictly **100% offline** with zero network permissions or third-party tracking.
