# Changelog

## v0.5.2 (build8)
- **Photo Editor Cropping & EXIF Alignment Fix:** Fixed `saveEditedImage` drawing the uncropped bitmap into the cropped canvas buffer, applied EXIF orientation before transforms so rotated photos never save sideways, added error feedback if saving fails, and removed stale source files when overwriting across formats.
- **Real Video Audio Track Switching:** Wired ExoPlayer `TrackSelectionOverride` when selecting an alternate audio stream in the video player menu.
- **Android Compatibility & PiP Polish:** Fixed API 26 display cutout resource compatibility (`values-v27`), replaced restricted `ExifInterface.dateTimeOriginal` reflection with public EXIF date/offset parsing, added explicit `Locale.US` formatting, and added Android 12+ `PictureInPictureParams` auto-enter (video only) with source rect bounds.
- **Stability & Audit Pass:** Eliminated all Android Lint errors and Kotlin compiler warnings while preserving full offline boundaries and seamless in-place upgrades over `v0.1.0–v0.5.1`.

## v0.5.1 (build7)
- **Timeline Dial Redesign:** Replaced the flat tick dial with a precision 100dp Timeline Dial featuring an overview strip (32 slim bars showing done/remaining/ember boundary bar), fisheye ruler with fine tick marks, fixed ember center needle with soft glow, month labels, ‹ › step buttons with press-and-hold acceleration, and a top grab handle to open the Quick panel.
- **Circular Action Dock Redesign:** Replaced the squarish viewer dock with a cohesive round action dock (64dp capsule with 5 circular 48dp action buttons for Favorite, Info, Tag, Share, Edit, plus a separate 64dp round red Delete button).
- **Version v0.5.1 Build 7:** Optimized R8 release build maintaining full backward compatibility and clean in-place updates.

## v0.5.0 (build6)
- **Full-Collection Viewer & `HorizontalPager` Engine:** Every collection (Gallery, Albums, Smart collections, Search, Recently imported, Trash) passes its sorted/filtered ID list into a GPU-accelerated `HorizontalPager` with `beyondViewportPageCount = 1`, `16dp` gaps, subtle leave depth (`1.0→0.94`, alpha `1.0→0.6`), `24dp` rubber-band edge overscroll with light haptic bump, instant `768px` neighbor preloading, TalkBack page announcements/actions, and return scroll-back to the last viewed item.
- **Rebuilt Pinch-Zoom, Pan & Tiled Sharpness (`ZoomableImage`):** Two-finger centroid-anchored pinch zoom (`1×–8×` with `0.85×` / `1.15×` elastic bounds), clamped pan with `40dp` overscroll & natural fling deceleration, single/double-tap arbitration (`200ms` Fill/`2.5×` toggle), zoom-edge horizontal pager handoff, progressive `1536px → full-res` crossfade, and off-thread `BitmapRegionDecoder` tiling for `>4096px` photos.
- **Unified Gesture Arbitration & Viewer Layout:** `12dp` axis lock (`|dy| > |dx| × 1.2`) above the bottom `24dp` gesture bar so horizontal swipes, pinch zoom, swipe-down close (`120dp` / fling + `200ms` transition), and swipe-up Quick panel (`80dp`) never fight; `120ms` tap chrome fade preserving the status bar; **Rotate view** (90° view-only, `180ms`) and persistent **Fit / Fill** in the viewer `⋯` menu.
- **Precision Dial Slider:** `56dp` tick-track scrubber above the viewer dock for multi-photo lists with fixed center needle, edge fade mask, adaptive stepping above `600dp/s`, spring snap, `25ms` rate-limited haptic ticks, floating Sora `14sp` + `72dp` preview bubble (instant `384px` → `150ms` sharp swap), and left `40dp` grid trigger.
- **Quick Panel & Pull-Up Neighbor Grid:** Spring-animated overlay sheet with Collapsed (`Quick actions`: Favorite, Tag, Delete / Restore) and Expanded (`Nearby` 4-column neighbor grid centered & ringed on the active photo, instant jump on tap).
- **Shared Media3 Video Engine:** Single reused `ExoPlayer` across all video pages with instant `768px` poster frame, `UmbraSlider` seekbar with Sora `12sp` timestamps, `56dp` play squircle, centered `72dp` play trigger when chrome is hidden, double-tap `±10s` skips, brightness/volume swipes, pinch zoom, mute toggle, and inline export fallback on decode errors.
- **Long-Press Grid Peek, Compare Mode & Polish Pass:** `300ms` long-press peek preview across all grids (slide up `60dp` opens viewer, selection via header **Select**); full-screen two-photo **Compare** route (Side-by-side L/R or T/B, Reveal slider, linked zoom ON by default, Swap, Sora metadata chips); `Vault → Appearance → Viewer` settings (`Default view mode`, `Haptic feedback`, `Preview on long-press`); central `UmbraHaptics`, custom `UmbraSwitch` & `UmbraSlider`, `6dp`/`16dp` hairline grid tiles, opaque sticky Timeline date headers, and Sora fast-scroll bubble.

## v0.4.0 (build5)
- **True Full-Screen & Edge-to-Edge:** Enabled transparent navigation and status bars (`isNavigationBarContrastEnforced = false`) with cutout support (`LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES`), keeping the status bar visible while extending app surfaces cleanly behind system bars.
- **In-Composition `OverlayHost`:** Replaced window-based sheets, dialogs, and popups with a single root `OverlayHost` so bottom sheets (`Import to UMBRA`, `Media details`), centered dialogs, popup menus, and snackbars respect system insets with zero bottom cropping.
- **Photo & Video Viewer Redesign:** Replaced the bottom pill with a `64dp` squircle (`24dp` radius) 5-icon dock (Favorite, Info, Tag, Share, Edit) and a separate `64×64dp` red Delete squircle, over an opaque viewer canvas with all legacy neon/mono artifacts removed.
- **Complete Viewer & Details Actions:** Wired optimistic Favorite toggle, interactive Tag sheet with autocomplete & top suggestions, lightweight Slideshow, downscaled "Set as app background" with Undo/Adjust, "Set as album cover", MediaStore "Export to phone gallery", Rename, off-thread Photo Editor, instant Delete + Undo, and auto-cleaned Share temp files. Rebuilt Media Details with a fixed **Done** footer, full EXIF/video metadata, GPS removal, and Tag chips.
- **Trash & Shared Header Redesign:** Unified all collection screens and Album Detail on the 40sp Instrument Serif `CollectionHeader`, and rebuilt Trash with Sora `"Xd left"` countdown badges, Empty confirmation, Restore/Delete-forever dock, serif empty state, and daily offline WorkManager auto-purge.
- **Uniform Menus, Launcher Icon & Visual Polish:** Standardized 48dp popup menus (`22dp` duotone icons, 120ms scale+fade), unified Phosphor inactive icons (`24dp`, `1.75dp` stroke), added 36dp squircle leading icon tiles on Settings rows, bundled **Sora** for tabular numbers/PIN digits, updated adaptive & legacy launcher icons (`mdpi`–`xxxhdpi` + monochrome crescent) and Android SplashScreen. *(Note: Your device launcher may take a moment—or a quick reinstall—to display the updated launcher icon.)*
- **Speed & Release Optimization:** Removed scroll-triggered and infinite animations, added Room v2 sorting/filter indexes, 150ms debounced Search, a Baseline Profile, and R8 minification + resource shrinking.

## v0.3.0 (build4)
- **100% Offline Lock-down:** Stripped `INTERNET` and `ACCESS_NETWORK_STATE` via `tools:node="remove"`, disabled cleartext traffic, added a strict deny-all `network_security_config.xml`, and added an **Offline by design** verification row in About.
- **Biometric Removal:** Removed `androidx.biometric`, `USE_BIOMETRIC`, `BiometricHelper`, and all fingerprint/face unlock toggles and prompts across Settings and Lock screens.
- **Scrambled Fixed PIN Dial Keypad:** Replaced system-keyboard PIN fields with a dedicated scrambled 0–9 dial pad (`PinDialPad`) featuring crimson `#FF3B30` ripple + ring press feedback, `Reduce motion` accessibility fallback, and dial-pad flows for Lock, Set PIN, Change PIN, Turn Off PIN, and Album Unlock.
- **UI & Modal Polish:** Fixed **"Import to UMBRA"** sheet sizing so **"From clipboard or share"** never clips, audited all modals with opaque sheets, `verticalScroll`, `navigationBarsPadding`, and `BackHandler`, and updated Vault & Backup action rows to wrap cleanly onto two lines without truncation.
- **Tiered WebP Thumbnails & Paging 3:** Implemented a four-tier WebP thumbnail cache (`160px`, `384px`, `768px`, `1536px`) backed by Paging 3 smooth gallery scrolling, plus an **Auto thumbnail quality** toggle with Low / Medium / High manual overrides.
- **Iconography, Typography & Brand Identity:** Bundled **Phosphor** outline/fill vector drawables across every screen with distinct Gallery, Albums, and Vault nav icons, refined the Inter Tight & Instrument Serif type scale, updated the silver-white crescent-sparkle `UmbraLogo`, splash twinkle, and generated crisp density-bucket launcher PNGs + monochrome adaptive icon.
- **Search Redesign & Functional Audit:** Redesigned Search with clear field/filter chips, removed unused `"Background audio playback"`, wired Media3 `DefaultRenderersFactory` to `hardwareDecoding`, added AES-GCM encryption warning confirmation and progress, added dual-password `.umbra` backup validation, cleaned up share temp files, and wired **"Export to gallery"** for albums.

## v0.2.0 (build3)
- Complete visual redesign using the **Obsidian** (`#0A0A0C`) & **Porcelain** (`#F4F4F6`) design system with bundled **Inter Tight** and **Instrument Serif** typography.
- Eliminated rectangular bleed, neon/cyan edges, shadows, octagons, monospace, and dot-matrix typography; rebuilt `AppSurface`, `GlassSurface`, floating pill bottom navigation, and monochrome crescent-eclipse adaptive icon.
- Rebuilt **Import to vault** as a full-width opaque modal bottom sheet with 60% black scrim, clear `AppChip` destinations, GPS switch, and inset-grouped source rows.
- Rebuilt **Vault notice** and all modal dialogs as centered opaque `28dp` cards with proper navigation clearance; rebuilt Home, Gallery, Albums carousel/grid & 6 Smart collections, Album Detail, Search, Photo/Video Viewer, Lock screen, Onboarding, and Vault Settings sub-pages.
- Retained Custom Background image support (Blur default `24`, Dim default `55%`) with live preview and contrast scrims, plus the **Allow In-App Screenshots** (`FLAG_SECURE`) toggle in Vault Security Settings and Media Viewer.

## v0.1.1 (build2)
- Added intuitive **Allow In-App Screenshots** toggle (`FLAG_SECURE` off/on) in Vault Security Settings with descriptive status indicator.
- Added 1-tap `SCR: ON / OFF` quick toggle tile and status readout on the Bento Home Dashboard, plus a quick **Allow / Block In-App Screenshots** option in the Media Viewer menu with live confirmation banners.

## v0.1.0 (build1)
- Initial release of **UMBRA** private offline media vault & gallery.
- Custom adaptive crescent-eclipse launcher icon with monochrome themed layer and Disguise Mode (`Calculator`, `Notes`).
- Liquid Glass UI system (`GlassSurface`, specular borders, blur/dim/parallax backgrounds, 3-4% film grain, Nothing dot-matrix numerals, Space Mono micro-labels, Instrument Serif italic display titles).
- Full offline private vault storage (`filesDir/vault/`) with `allowBackup=false`, SHA-256 duplicate skipping, perceptual dHash, EXIF/video metadata extraction, and Palette dynamic color theming.
- Optional 4/6-digit PIN lock with salted PBKDF2 hash, Android Keystore AES-256-GCM chunked file encryption, BiometricPrompt unlock, exponential lockout, `FLAG_SECURE`, and recovery question.
- Bento Home Dashboard, All Media Timeline/Grid/Masonry/Cards with fast-scroll date bubble and multi-select actions, Albums Coverflow Carousel + Interactive Collage Canvas, Pure-Black Circular Search & Filters, Clean-up duplicate/blurry scanner, and 30-day Trash.
- Media3 ExoPlayer with encrypted O(1) seek streaming, speed/loop/mute/zoom/PiP controls, brightness/volume swipe gestures, sidecar subtitles, audio track selector, and built-in Photo Editor.
- Export to `Pictures/UMBRA Export`, Album ZIP export, and encrypted `.umbra` backup/restore.
