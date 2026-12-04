# UMBRA — Master Build Prompt for Google AI Studio

> Attach all 7 reference screenshots together with this prompt. Paste everything below the line.

---

You are a senior Android engineer and a world-class product designer. Build a complete, polished, production-quality **native Android app** called **UMBRA** — a private, offline media vault and gallery. Read every section before writing code. Do not skip features, do not simplify the design, do not leave placeholder buttons. **Every button, chip, tile and gesture described here must actually work.**

Use whatever Android stack you build and compile APKs with. If you have a choice, use **Kotlin + Jetpack Compose + Material3 (heavily restyled), Room (SQLite), Media3/ExoPlayer, Coil (with GIF/HEIF/AVIF/video-frame decoders), AndroidX Biometric, AndroidX Palette, DataStore**. Min SDK 26, target latest. Dark-first, with a full light theme.

---

## 0. BUILD & APK RULES (MANDATORY, EVERY BUILD)

1. Every build must compile a **new versioned APK** into a folder named `APK/` in the project root.
2. File name format: `UMBRA-v{MAJOR}.{MINOR}.{PATCH}-build{N}.apk` (example: `UMBRA-v0.1.0-build1.apk`). Increment on every build.
3. **Never delete or overwrite older APKs** in `APK/`. Keep the full history.
4. Maintain a `CHANGELOG.md` listing what changed in each version.
5. The app must compile with zero errors and launch without crashing on a fresh install.

---

## 1. WHAT THE APP IS

UMBRA is a **private vault gallery**. The user picks photos and videos from their phone's normal storage/gallery and **imports** them into UMBRA. Imported media is **copied into the app's private internal storage**, so:

- It is **not visible** to the system Gallery, Google Photos, file managers or any other app.
- It lives only inside UMBRA. **If UMBRA is uninstalled, all its media is gone.** (Set `android:allowBackup="false"` and `android:fullBackupContent="false"` so nothing leaks into cloud backups.)
- After import, the app offers to **remove the originals** from the public gallery (this is the "hide" behaviour). Because Android requires user consent to delete other apps' files, use `MediaStore.createDeleteRequest()` (Android 11+) and show the system confirmation dialog. On older versions use the legacy delete path where possible. Never silently fail: show a clear result ("12 originals removed, 2 kept").
- Show a **one-time, friendly warning on first launch**: "Media inside UMBRA is deleted if you uninstall the app. Use Export to back up anything important." Include a **Don't show again** checkbox.

Name meaning: *umbra* = the darkest part of a shadow. The brand feeling is **hidden, quiet, dark, luminous glass**.

---

## 2. DESIGN DIRECTION (THIS IS THE MOST IMPORTANT PART)

The look is a deliberate blend of **three languages**:

1. **Apple "Liquid Glass"** — translucent, refractive, softly glowing panels floating above rich imagery.
2. **Nothing Phone** — dot-matrix numerals, monospace micro-labels, stark black/white, one signal-red accent, circular glyph buttons, playful bento tiles.
3. **Cyberpunk** — neon edge-light, scanline/grain hints, glitchy micro-animations, HUD-style readouts, data-terminal labels.

Do NOT make it look like a generic Material app. No default Material colors, no flat gray cards, no default bottom navigation bar.

### 2.1 Reference screenshots — what each one is and how to use it

Study all 7 images and apply them like this:

**Image 1 — Bento portfolio (gray tiles, monospace type, "FAHIM").**
Use for the **Home / Dashboard bento grid** and the **Vault Info screen**. Take: modular rounded-rectangle tiles of different sizes in one tight grid with equal small gaps; ALL-CAPS monospace micro-labels (e.g. "STATUS", "WORKS") in the corner of each tile; small **circular arrow buttons** (↗) at tile corners; a **status tile with a green dot** ("● AVAILABLE"); a **"Switch to dark mode" tile** with a sun icon (use this exact idea for a theme toggle tile); a live clock tile (day name + HH:MM in mono). Make the whole grid sit inside a rounded black device-like frame on the Home screen.

**Image 2 — "Casino app" dark UI (Adverse / Oliver Bennet).**
Use for **Albums overview cards** and the **Profile/Vault settings screen**. Take: very dark background; **squircle (rounded-square) avatars with a small green live dot**; tall rounded cards with a full-bleed photo, a bold heavy-weight white title overlaid bottom-left, and a small glass "LIVE"-style pill with count (use for "24 items", "NEW +5"); the **full-bleed black-and-white portrait header with a frosted dark glass card sliding over it** containing a large name, handle, short description, three stat columns (use: Photos / Videos / Albums), and a **big pill button with a pastel gradient (blue → yellow → pink)** — use this gradient for the primary CTA "Import Media". Floating **glass bottom nav pill** with a glowing active icon.

**Image 3 — Black search screen with circular photos (@ryan, @annelor).**
Use for the **Search & Filters screen**. Take: pure black background; large thin search icon and huge light-grey placeholder text "search by title or tag…"; **dismissible filter chips** with × (e.g. `group ×`, `color ×`) plus a lighter chip "see all filters →"; a second row of dim suggestion chips (portrait, landscape, abstract); **circular-masked photo results** (round thumbnails, different sizes) with a small glass **“+” button** on the bottom-right of the circle and a tiny caption under each; a **floating pill tab bar** "favorites · gallery · profile" with a small dot indicator above the active label. Circular thumbnails are used in Search results and in the "Recently imported" row.

**Image 4 — "artfolio" dark aurora (green/blue streaks, serif-italic mix).**
Use for the **Onboarding / Welcome flow, About screen, and Settings section cards**. Take: black background with **a diagonal aurora/light-streak gradient** (teal, deep green, olive) behind frosted panels; headings that **mix a clean sans with an elegant italic serif** ("More than *just a feed*. A sanctuary for those *who create.*"); **frosted vertical glass cards** with a translucent icon tile at top-left, title and small description (use for Security / Privacy / Backup cards); tiny rounded label chips ("About Us", "Featured Artists"); a hamburger/menu circle in the top-right.

**Image 5 — Light gallery with blurred silhouette hero ("25 Oct 2025", "Clean ✨", "All Images 1,256").**
Use for the **Timeline view (All Media)** and the **Light Theme**. Take: white/very light background; a **large blurred, faded hero image at the top that dissolves into the page via a gradient mask**; floating **circular glass buttons** top-left (back), top-right (sort ⇅) and a pill "Select"; a bold **date heading where the year is grey** ("25 Oct **2025**"); a small pill action "Clean ✨" (use for "Find duplicates / clean up"); section title "All Images" with a grey count on the right; a **3-column grid of softly rounded tiles** (radius ~20dp) on a very light surface; a floating white pill bottom nav with 3 icons (home / gallery / profile).

**Image 6 — "Fuji 富士" dark masonry grid on a pink/lavender frame.**
Use for the **Album detail view** and the **Photo grid in masonry mode**. Take: header with circular glass back button, centered title with a subtitle ("42 photos"), circular "···" button; a **2-column staggered masonry grid** with ~24dp rounded corners and small gaps; **floating glass pills over the bottom of an image** showing ♥ count, comment-style count, bookmark count, share count (map to: Favorite, Info, Tag, Share); thin 1dp inner glass borders on every tile; the soft pink-to-lavender gradient used as a **screen-edge backdrop glow** in light accents.

**Image 7 — Japan trip: album carousel + collage highlights.**
Use for the **Albums home (carousel)** and the **"Highlights / Collage" mode inside an album**. Take: serif display title ("Japan") centered, small grey meta line ("Jan 14 – Jan 22 · 24 highlights"), a **row of tiny overlapping avatars** (use for "tags / people" or last-added thumbnails); a **tall rounded "arch" card in the center with the neighbouring cards peeking at the sides, shaped with concave notches** (a coverflow-style carousel; the center card is large, side cards are smaller and slightly dimmed); bottom **glass nav capsule with the active item shown as a mini photo thumbnail** and a **separate circular "+" glass button** on the right (this is the Import button); the second phone shows a **free-form collage canvas** — photos of different sizes, slightly rotated, with little sticker-like glass labels (e.g. "sexy ramen", "Fuji 富士", "Tea time") — implement this as **Collage View** where the user can drag, scale and rotate items and add text-sticker labels, saved per album.

### 2.2 Global visual system

**Color tokens**
- `bg.void` #000000 · `bg.ink` #07070A · `bg.surface` #0E0E12 · `bg.raise` #16161C
- `light.bg` #F4F4F6 · `light.surface` #FFFFFF
- Text: `text.primary` #FFFFFF (dark) / #0B0B0F (light); `text.secondary` 60% opacity; `text.tertiary` 38%.
- **Signal accent (Nothing red)** #FF3B30 — used for small status dots, delete, the dot-matrix highlights.
- **Neon accents (cyberpunk)**: cyan #00F0FF, magenta #FF2BD6, acid lime #C6FF3D — used sparingly as edge-lights/glows.
- **Primary CTA gradient**: soft pastel `#7FB8FF → #FFD27A → #FF8FB1` (left to right), as in Image 2.
- **Dynamic accent** (see 2.5) overrides neon accents based on the current image.

**Typography (bundle Google Fonts offline)**
- UI sans: **Inter** or **Manrope** (weights 400/500/600/800).
- Display serif italic accent: **Instrument Serif** (or Playfair Display Italic) for album titles and hero phrases.
- Mono micro-labels: **Space Mono** or **JetBrains Mono**, ALL CAPS, letter-spacing +8%, 10–11sp.
- Dot-matrix numerals (counts, clock, storage): **Doto** / **DotGothic16** style. Use for big numbers like `1,256` and the clock.

**Shapes**
- Tiles/grid thumbs: 20–24dp radius. Cards: 28–32dp. Pills: fully rounded. Avatars/album covers can use **squircle** (superellipse) shape. Circular buttons: 44dp touch target.

**Liquid Glass recipe (build ONE reusable `GlassSurface` composable and use it everywhere)**
1. Backdrop blur of what's behind it (RenderEffect blur 24–40dp on Android 12+; on older devices fall back to 85% opaque tinted surface with no blur).
2. Tint: white at 8–14% (dark theme) or white at 55–70% (light theme).
3. Saturation boost on the backdrop (~1.4×) so colors glow through.
4. **1dp gradient border**: bright (white 35%) at top-left fading to transparent at bottom-right — gives the specular edge.
5. Soft inner highlight at the top edge (white 10% → 0 over 12dp).
6. Soft drop shadow (black 35%, blur 24dp, y-offset 8dp).
7. Optional **neon edge-light** (1dp cyan/magenta/dynamic-accent glow) for focused or active states.
8. Press state: scale 0.96 + brightness lift, 120ms spring. Release: spring back with slight overshoot.
Use a subtle **film grain/noise overlay at 3–4% opacity** on the app background to add a tactile cyberpunk feel.

**Motion**
- Springs everywhere (damping 0.75, stiffness medium). Shared-element transitions from grid thumbnail → full-screen viewer, and album cover → album detail.
- Tab switching: glass nav indicator **slides and stretches like liquid** between items.
- Glitch micro-animation (2–3 frames of RGB split, ~120ms) on: app launch logo, lock screen wrong PIN, delete confirm.
- All animations respect "Reduce motion" in Settings.

### 2.3 Floating Glass Navigation (replaces bottom nav)
- A **floating glass capsule** 16dp above the bottom edge, centered, containing **4 items**: Home (grid icon), Gallery (image icon), Albums (stack icon), Vault (profile/lock icon).
- Active item: icon brightens, a small dot appears above the label (as in Image 3), and the capsule shows a liquid blob highlight behind it. On the Albums tab the active slot may show a **mini thumbnail of the current album cover** (as in Image 7).
- To the right of the capsule: a **separate circular glass "+" button** (Import). Long-press the "+" to reveal a radial menu: *Import Photos & Videos*, *Import Folder*, *Take Photo/Video*, *New Album*.
- The capsule **auto-hides on scroll down and returns on scroll up**, and hides in full-screen viewer.

### 2.4 Custom Backgrounds ("Liquid Glass over my image")
- **Global background:** Settings → Appearance → Background lets the user choose from: *Solid Void*, *Aurora* (animated gradient like Image 4), *Dynamic (follows current photo)*, or **Custom Image** (pick from the vault or from the phone). The image is shown full-screen behind everything, with adjustable **Blur (0–100)**, **Dim (0–80%)**, and **Parallax on/off**. All UI sits on top as liquid glass.
- **Per-album background:** each album can have its own background (any vault image, or a gradient preset). When the user opens the album, the background cross-fades to it. Pick from the album's ⋯ menu → *Change album background*.
- Live preview while adjusting sliders. Reset-to-default button.

### 2.5 Adaptive / Dynamic Color
- Use **Palette** to extract Vibrant, Muted and Dominant colors from the current cover/photo.
- The app **accent color, nav indicator glow, glass tint, button gradient and progress bars smoothly animate (600ms) to the extracted colors** whenever the user opens an album, a photo, or scrolls the carousel.
- Guarantee contrast: if text over the accent fails WCAG AA, switch text to black/white automatically.
- Toggle in Settings: *Adaptive color: On/Off/Subtle*.

---

## 3. APP LOGO & NAME

**Name:** UMBRA. Tagline: *"Keep it in the dark."*

**Logo concept:** a rounded-square (squircle) black tile. Inside, a **crescent eclipse**: a bright white circle partly covered by a black circle offset to the lower-right, leaving a thin luminous crescent with a soft cyan→magenta edge glow. A tiny **dot-matrix pixel** in signal red sits at the crescent tip (Nothing-style detail). Provide as an **adaptive icon** (foreground vector + dark background layer + monochrome themed-icon layer). Wordmark "UMBRA" in a wide-tracked geometric sans with the "A" crossbar replaced by a small dot.

Splash screen: black screen, crescent draws itself in with a glitch flicker, wordmark fades in, then transitions to lock screen or home (max 1.2s).

---

## 4. SECURITY & PIN LOCK (OPTIONAL BUT FULL)

- **First-run setup** (after onboarding): "Protect your vault?" → *Set PIN* or *Skip for now*. PIN can be enabled/disabled anytime in Settings → Security.
- **PIN length:** 4 or 6 digits (user chooses). Custom glass numeric keypad with large dot-matrix digits, circular keys, haptic tick on each press, and PIN dots that fill with neon glow. Wrong PIN → shake + glitch + haptic error.
- **Storage:** never store the PIN in plain text. Use a salted hash (PBKDF2/Argon2-like) stored in encrypted DataStore with a key from Android Keystore.
- **Biometric unlock** (fingerprint/face) as optional toggle, with PIN fallback.
- **Lockout:** 5 wrong attempts → 30s lock, then increasing (1 min, 5 min, 15 min). Show a countdown.
- **Auto-lock:** options — Immediately, 15s, 1 min, 5 min — after the app goes to background. Always lock when swiped from recents.
- **Privacy:** `FLAG_SECURE` on by default (blocks screenshots and hides content in the recents screen), with toggle in settings. Optional **"Disguise mode"**: change launcher icon/name to a plain "Calculator" or "Notes" look (use activity-alias).
- **Forgot PIN:** at setup, user may set a security question + answer (hashed). If PIN is forgotten and no recovery set, the only option is "Reset vault (deletes all media)" with a strong confirmation.
- **Optional encryption of files at rest** (toggle during setup: "Encrypt media files"): use `EncryptedFile` (AES-256-GCM, Keystore-backed master key). Thumbnails are cached in an encrypted cache dir and cleared on lock if "Secure cache" is on.

---

## 5. SCREENS & EXACT BEHAVIOUR

### 5.1 Onboarding (3 pages, skippable) — style of Image 4
1. "Your private gallery" — aurora background, mixed sans + italic serif headline.
2. "Import once. Hidden everywhere else." — animated illustration of photos flowing into the crescent logo.
3. "You hold the key." — PIN option + permissions explanation.
Buttons: *Next*, *Skip*, final *Get started*. Request permissions with clear explanations only when needed (Photo Picker needs none; use `READ_MEDIA_IMAGES/VIDEO` only if required for folder import / original deletion).

### 5.2 Lock Screen
Black, crescent logo, "UMBRA" wordmark, dot-matrix PIN dots, glass keypad, biometric button, "Forgot PIN?" link. Background: the dynamic/custom background heavily blurred and dimmed.

### 5.3 Home (Bento Dashboard) — Image 1 style
A bento grid (2 columns, tiles of mixed heights) inside a rounded frame. Tiles (all tappable):
- **Hero tile (large):** greeting in mono caps ("GOOD EVENING") + big italic-serif text "Your vault." + live clock in dot-matrix (e.g. `16:20`) with weekday above. Background: the latest imported photo blurred as a glass tile.
- **Status tile:** "● LOCKED / UNLOCKED" with green dot + "PIN ON/OFF" and a + circle button → opens Security settings.
- **Theme tile:** sun/moon icon with "SWITCH TO LIGHT MODE" — tapping toggles Dark/Light with a smooth circular reveal animation.
- **Library tile:** big dot-matrix number of total items, tiny breakdown "1,204 PHOTOS · 52 VIDEOS", ↗ button → opens Gallery.
- **Albums tile:** three overlapping squircle covers + "12 ALBUMS", ↗ → Albums.
- **Recently imported tile:** horizontal strip of **circular thumbnails** (Image 3 style) with + buttons → opens the viewer.
- **Favorites tile:** heart icon + count, ↗ → Favorites.
- **Storage tile:** thin segmented dot-matrix bar showing vault size vs. free space ("2.3 GB USED"), tap → Storage manager (sizes by album, largest files, clear cache).
- **Import tile:** big pastel-gradient pill "Import Media +".
- **Quick actions row:** Search (opens 5.8), Clean-up (duplicates), Trash.

### 5.4 Gallery / All Media (Timeline) — Image 5 style
- Top: blurred faded hero (most recent item) with gradient mask into the background; circular glass buttons: Back/Menu (left), **Sort ⇅** (newest, oldest, name, size, date imported, type) and **Select** pill (right).
- Big date heading with grey year, e.g. `25 Oct 2025`, and "All Media · 1,256" row. A pill **"Clean ✨"** opens duplicates & junk finder.
- **View modes (toggle via a glass segmented control):** *Grid 3-col*, *Grid 4-col*, *Masonry 2-col* (Image 6), *Timeline by day/month* with sticky date headers, and *Large cards*. Pinch to switch columns (2–6).
- Fast-scroll bar with date bubble. Videos show a duration pill (`0:42`) and a small play glyph; GIFs show "GIF"; RAW/HEIC show a small format tag.
- **Multi-select:** long-press a tile to enter selection; drag-select across tiles; glass top bar shows count + "Select all". Bottom glass action bar: **Move to album, Favorite, Share, Export (restore to phone), Delete, Hide-lock (extra lock), More (Rename, Details, Set as album cover, Set as background)**.
- Pull-to-refresh not needed; auto-updates from database flow.

### 5.5 Import Flow (the + button)
1. Tapping **+** opens a glass bottom sheet: **Photos & Videos** (system Photo Picker, multi-select, unlimited), **Browse Files/Folder** (SAF, can import an entire folder as a new album), **Camera** (capture directly into the vault), **From clipboard/Share** (also accept the Android **Share sheet**: UMBRA appears as a target for images/videos so users can share into it from any app).
2. After picking, show a full-screen **Import Progress** with a circular dot-matrix progress ring, "Importing 14 of 120", file name, per-file thumbnail, speed, **Cancel** and **Run in background**. Use a foreground service so large imports survive leaving the app. Handle 4GB videos by streaming copy in 1MB buffers.
3. Choose the destination: *Existing album*, *New album* (name field + optional cover/background), or *Unsorted*. Remember the last choice.
4. Preserve metadata: original filename, date taken (EXIF/created date), size, resolution, duration, orientation, GPS (stored but hidden unless the user opens Details). Strip nothing by default; offer a "Remove location data" toggle.
5. After import, show: "✓ 120 imported — Remove originals from your phone gallery?" with buttons **Remove originals** (system delete request), **Keep originals**, **Decide later**. This is what makes the media "hidden from the main gallery."
6. Skip duplicates automatically using a content hash (SHA-256 / perceptual hash for near-duplicates) and show "3 duplicates skipped".

### 5.6 Supported Formats (must really work)
- **Images:** JPG/JPEG, PNG, GIF (animated), WebP (animated), HEIC/HEIF, AVIF, BMP, TIFF, ICO, SVG (basic), DNG & common RAW (CR2, NEF, ARW, ORF, RW2 — show embedded preview/thumbnail), JXL if decoder available.
- **Videos:** MP4, M4V, MOV, MKV, WebM, 3GP, AVI, TS, MPEG/MPG, FLV, WMV, OGV; H.264, H.265/HEVC, VP9, AV1 where the device supports it. Generate poster thumbnails for all.
- Unknown extensions: still import as "File" type with a generic glass icon, never crash. Detect type by MIME/magic bytes, not just by extension.

### 5.7 Photo & Video Viewer (full screen)
- Shared-element zoom from the grid. **Swipe left/right** to move through items, **swipe down** to close with a scaling/fading background, **swipe up** to open the Details panel (glass sheet: filename, date, size, resolution, format, duration, path in vault, album, tags, GPS map-less text).
- **Pinch-zoom, double-tap zoom, pan** with inertia and edge bounce.
- Top glass bar (auto-hides on tap): Back, title/date, ♥ Favorite, ⋯ More. Bottom glass pill bar (like Image 6): **Favorite ♥ · Info ⓘ · Tag 🏷 · Share ↗ · Delete 🗑**, plus **Edit** (rotate, crop, flip, brightness/contrast/saturation, 6 filters; save as copy or overwrite).
- A bottom **filmstrip** of neighbouring thumbnails.
- **Video player (Media3):** custom glass controls — play/pause, 10s back/forward (double-tap left/right edges), seek bar with thumbnail preview, current/total time in mono, playback speed (0.25×–3×), loop, mute, fullscreen landscape with auto-rotate, **pinch to zoom/fit/fill**, brightness (left half vertical swipe) and volume (right half vertical swipe) gestures with glass indicators, resume from last position, **picture-in-picture**, subtitles (.srt/.vtt sidecar picker), audio track selector, and background audio toggle.
- Slideshow mode with transition choices (fade, slide, glass blur), interval 2–10s.
- Dynamic accent color changes as you swipe between photos.
- **Set as app background** and **Set as album cover** actions in ⋯ menu.

### 5.8 Albums — Image 7 carousel + Image 2 cards
- **Albums home:** center a **coverflow carousel** of albums: the focused album is a tall arch-shaped rounded card with the notched side peeks; centered serif title (album name), grey meta (`Jan 14 – Jan 22 · 24 items`), avatar stack of the last 3 thumbnails. Swiping changes the background and accent color to match the focused cover. Toggle to **Grid of cards** (Image 2: bold white title bottom-left, glass count pill) via a button.
- **Smart albums (auto, undeletable):** *All Media*, *Favorites*, *Videos*, *Photos*, *Screenshots/Recent*, *GIFs*, *Large files*, *Trash* (30-day recycle, restore or empty).
- **Create album:** glass dialog with name, optional description, cover picker, background picker, optional **per-album PIN lock** (second layer), color tag.
- **Album detail:** header like Image 6 (circular back, centered title + "42 photos", ⋯ button). Mode switch: **Grid / Masonry / Collage**. ⋯ menu: Rename, Change cover, Change background, Sort, Lock album, Merge, Export album as ZIP, Delete album (choose: delete media or move to Unsorted).
- **Collage Mode (Image 7 right):** free-form canvas; user drags, pinch-scales, rotates photos; adds glass text stickers (editable label, emoji); changes persist in the database; button to **export collage as image**.
- Reorder albums by long-press drag. Pin albums to the top.

### 5.9 Search & Filters — Image 3
- Pure black screen, giant faint placeholder "search by title or tag…", live results as the user types.
- Search over filename, album, tags, date ("oct 2025"), type ("video"), and optional on-device ML labels (ML Kit image labeling if available — toggle "Smart tags").
- Active filter chips with × (type, album, date range, color, orientation, size, favorites-only). "see all filters →" opens a glass sheet with: Media type, Date range picker, Album, Orientation (portrait/landscape/square/abstract), **Dominant color swatches**, Duration (videos), Size.
- Suggestions row of dim chips: portrait, landscape, abstract, recent, large.
- Results as **circular-masked thumbnails** in an organic layout (varying sizes), with + button to quick-add to an album and a caption (filename/date). Switch to normal grid with a toggle.

### 5.10 Favorites, Trash, Clean-up
- **Favorites:** heart-marked items, same grid options.
- **Trash:** deleted items stay 30 days (auto-purge), with Restore / Delete forever / Empty trash. Show days left per item.
- **Clean-up ✨:** scans for exact duplicates, near-duplicates (perceptual hash), blurry/low-quality, huge videos; shows groups; "Keep best" auto-select; confirmation before deletion.

### 5.11 Vault / Profile & Settings — Image 2 (profile) + Image 4 (cards)
- Header: full-bleed B&W blurred image (user-chosen or latest photo) with a frosted dark glass card sliding over: vault name (editable, default "My Vault"), handle `@local`, three stats (Photos / Videos / Albums), and the pastel-gradient **Import Media** button.
- Settings as frosted vertical glass cards with icon tiles:
  - **Security:** PIN on/off/change, length, biometric, auto-lock, FLAG_SECURE, disguise mode, encryption, recovery question, per-album locks.
  - **Appearance:** Theme (Dark/Light/System/AMOLED), Adaptive color level, Background (see 2.4), Blur strength, Glass intensity, Accent override, Grid default, Font style (Mono labels on/off), Reduce motion, Dot-matrix numerals on/off, Grain on/off.
  - **Import & Storage:** default destination, auto-prompt to remove originals, duplicate handling, storage usage by album, clear thumbnail cache, compress thumbnails quality.
  - **Backup & Export:** **Export selected/album/all to phone storage** (restores to a visible folder `Pictures/UMBRA Export` via MediaStore so the user can bring media back), export vault as encrypted `.umbra` backup file the user can save anywhere, and **Import backup**. Clear warning that uninstalling erases everything unless a backup exists.
  - **Playback:** default speed, resume playback, loop, gesture toggles, hardware decoding.
  - **About:** version (from the APK versioning), changelog, licenses, "Reset vault".
- Every toggle/slider/dropdown in Settings must persist (DataStore) and take effect immediately.

---

## 6. DATA & ARCHITECTURE

- **Storage layout:** `filesDir/vault/media/{uuid}.{ext}` (or no extension when encrypted), `filesDir/vault/thumbs/`, `filesDir/vault/backgrounds/`. Never write media to shared/external storage except on explicit Export.
- **Room tables:** `MediaItem` (id, uuid, originalName, mime, type[image|video|other], size, width, height, duration, dateTaken, dateImported, albumId, isFavorite, isTrashed, trashedAt, hash, phash, tags, dominantColor, palette JSON, lastPlayedPosition, locked), `Album` (id, name, description, coverMediaId, backgroundType, backgroundRef, blur, dim, colorTag, pinned, sortOrder, locked, createdAt), `Tag`, `MediaTagCrossRef`, `CollageItem` (albumId, mediaId, x, y, scale, rotation, z, label).
- **Architecture:** MVVM + Repository, Kotlin Coroutines/Flow, Hilt or manual DI. Paging 3 for large libraries (10,000+ items must scroll smoothly at 60fps). Thumbnails generated in background, cached, memory-efficient (downsample, never decode full 50MP images into grid).
- **Edge cases to handle:** low storage warning before import, interrupted import resume, file name collisions, corrupted files (show broken-file tile instead of crashing), orientation/EXIF rotation, process death while viewer open, rotation/foldables/tablets (adaptive columns), Android 8–15 permission differences, RTL languages.

---

## 7. QUALITY BAR / ACCEPTANCE CHECKLIST

Before finishing, verify and fix:
- [ ] App installs from the APK and launches without crash on a clean device.
- [ ] Importing 50 mixed photos and 5 videos works; items appear in All Media and in the chosen album.
- [ ] Imported media is **not** visible in the system gallery after "Remove originals".
- [ ] Uninstall removes all vault data (no backup leak).
- [ ] PIN setup, wrong-PIN lockout, biometric, auto-lock all work; `FLAG_SECURE` blocks screenshots.
- [ ] Custom global background and per-album background both apply, with live blur/dim sliders.
- [ ] Adaptive color animates smoothly when moving between photos/albums.
- [ ] All viewer gestures and video controls function.
- [ ] Every button on every screen does something real. **No dead buttons, no "coming soon" toasts.**
- [ ] Dark and Light themes both look polished; glass effect gracefully degrades on older devices.
- [ ] New versioned APK saved in `APK/`, older APKs untouched, `CHANGELOG.md` updated.

Now build the complete app, screen by screen, matching the reference screenshots closely in layout, spacing, glass treatment and typography. When something is ambiguous, choose the option that feels most premium, dark, quiet and luminous. Output the full project code and compile the first APK.
