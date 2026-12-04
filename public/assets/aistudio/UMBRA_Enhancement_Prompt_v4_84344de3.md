# UMBRA — ENHANCEMENT PROMPT v4 (viewer redesign, true full-screen, bottom-cropping fix, Trash redesign, launcher icon, speed)

> Paste everything below the line into the same Google AI Studio project.

---

The v3 build looks great and the overall design is approved. **Do not change the overall look, colors, layout language or the bottom navigation.** This prompt fixes the remaining visual bugs, redesigns a few specific parts, makes everything work properly, and makes the app **faster and lighter**.

**Keep:** everything that already works, the "Block / Allow in-app screenshots" feature (still needed for testing), offline-only behavior (no network permission), the scrambled PIN keypad, all APK rules (new version **v0.4.0**, new APK in `APK/`, never delete older APKs, update `CHANGELOG.md`).

**Priority order:** (1) fix the bottom cropping and true full-screen, (2) viewer redesign, (3) media details, (4) Trash redesign, (5) menus, (6) launcher icon, (7) performance.

---

## 1. TRUE FULL-SCREEN AT THE BOTTOM + FIX EVERY CROPPED PANEL (highest priority)

### 1.1 What I see
- The app does **not** reach the bottom edge of the screen: there is a visible strip at the very bottom (the navigation-bar area) that is not part of the app.
- The **Import to UMBRA** sheet is still cropped at the bottom ("From clipboard or share" row is cut).
- The **Media details** sheet is cropped: the **Close** button is partly cut off.
- Menus and floating cards are cut or touch the screen edge.
This is the same root cause everywhere, so fix it once, properly.

### 1.2 Edge-to-edge setup (status bar stays visible, bottom goes full-screen)
- Draw the app **edge-to-edge**: call `enableEdgeToEdge()` (or `WindowCompat.setDecorFitsSystemWindows(window, false)`), make the **navigation bar transparent** (`navigationBarColor = transparent`, and on Android 10+ set `window.isNavigationBarContrastEnforced = false`), and make the status bar transparent too.
- **The status bar must remain visible** with notification icons exactly as it is now (light icons on the dark theme, dark icons on the light theme). Do NOT hide the status bar. Support display cutouts (`layoutInDisplayCutoutMode = shortEdges`).
- The root background (Obsidian + ambient glow, or the custom background) must paint **behind** the status bar and the navigation bar, so there is no black or white strip anywhere.
- Support both **gesture navigation** and **3-button navigation**. With 3 buttons, the bar stays transparent with the app content visible behind it; icons adapt to light/dark.
- Content insets: every screen uses `statusBarsPadding()` at the top and `navigationBarsPadding()` (or the nav block height from v2) at the bottom, so nothing important sits under the system bars.

### 1.3 Build ONE in-app overlay system (do not use window-based sheets/dialogs)
The cropping happens because Material bottom sheets, dialogs and popups open in **separate windows** that do not share the app's insets. Replace them with an **in-composition overlay host** at the root of the app:
- A single `OverlayHost` (a full-screen `Box` above all screens, inside the same edge-to-edge window) renders: **bottom sheets**, **centered dialogs**, **popup menus** and **snackbars**.
- **Scrim** covers the entire screen **including the status bar and navigation bar areas**, black at 60%.
- **Bottom sheet:** aligned to the bottom edge of the physical screen, opaque `surface`, 28dp top corners, drag handle. Its content is a scrollable column with `navigationBarsPadding()` **plus 24dp extra bottom padding**, and max height = screen height − status bar − 24dp. Use measured wrap-content height. If content fits, no scrolling; otherwise it scrolls and the **last element can always be scrolled fully into view**. Dragging down or tapping the scrim dismisses it. Back press closes the topmost overlay first.
- **Dialog:** centered, opaque `surface`, 28dp radius, 24dp padding, max width 340dp, at least 24dp from every screen edge.
- **Popup menu:** see section 6. At least 16dp from every screen edge, auto-flips above/below its anchor to stay fully visible.
- **Snackbar:** floats above the bottom nav/dock with 12dp gap, auto-dismiss after 3s, optional action button (Undo, Adjust).
- Hide the floating nav and "+" while a sheet or dialog is open.

### 1.4 Verify with a bottom-clearance rule
For every screen, sheet and dialog, the **last visible element must end at least 24dp above the physical bottom edge** (or above the nav/dock block when it is visible). Test at 360×640dp, 360×800dp, 412×915dp, 1.3× font scale, gesture nav and 3-button nav, dark and light themes. Audit and fix: Import sheet, Media details, Create/Rename/Move-to album, Sort and Filter, Export dialogs, Tag sheet, Slideshow controls, PIN dialogs, Appearance pickers, Trash actions.

### 1.5 Remove leftovers of the old design
In some screens (the photo viewer and details), the **previous screen shows through** and old styling is visible (mono all-caps labels, cyan glow, dot-matrix text, the old Home). Search the whole project and **delete every remaining piece of the old cyberpunk/neon design**: old fonts, old colors, old components, old screens. The viewer must be a **full-screen route with an opaque black background**; nothing from the screen below may ever show through it.

---

## 2. PHOTO & VIDEO VIEWER — REDESIGN THE BOTTOM CONTROLS

### 2.1 Keep as is
The **top bar** (circular back button, centered file name with date/time, circular ⋯ button) looks perfect. Keep it exactly, with a soft top gradient scrim for readability.

### 2.2 New bottom controls (the current bar looks misaligned)
Replace the current bottom pill (Fav, Info, Tag, Share, Edit, Delete with text labels) with **two separate floating elements**, placed like the main nav and its "+" button:

1. **Action dock** (left): a floating rounded rectangle, **64dp tall, corner radius 24dp** (squarish with soft rounded corners, NOT a fully round pill), `surface` at 92% with a gradient hairline border, no shadow. Width = screen width − 40dp − 12dp − 64dp. It holds **five icon-only buttons in equal slots**: **Favorite, Info, Tag, Share, Edit**. Each button has a **48dp squircle hit area** (radius 16dp) with a 24dp icon centered, perfectly aligned on one horizontal line, even spacing. Pressed state: `surfaceRaised` squircle highlight + scale 0.94. Long-press shows a tiny label tooltip. **No text labels in the dock** (this is what made it look uneven).
2. **Delete button** (right, separate): a **64×64dp squircle (radius 24dp)**, same surface style as the dock, with a **red outline trash icon** (#FF5A52), 12dp gap from the dock. It is a separate floating button, like the "+" button in the main nav.
- Position: 12dp above the bottom safe area (`navigationBarsPadding()` + 12dp), 20dp side margins, identical to the main nav's position and size so the viewer feels consistent.
- Chrome (top bar and bottom controls) toggles with a single tap on the photo, fading in 120ms. For videos, the playback controls sit just above this dock.
- The viewer hides the main bottom nav completely.

### 2.3 Gestures (keep, but lightweight)
Pinch-zoom, double-tap zoom, pan with edge bounce, swipe left/right between items, swipe down to close (background fades to the previous screen), swipe up opens Media details. All animations use `graphicsLayer` transforms only.

---

## 3. EVERYTHING IN THE VIEWER MUST ACTUALLY WORK

**Favorite (heart)**
- Tap toggles favorite instantly (optimistic update), the heart changes from outline to a **filled coral-red heart** with a quick 150ms pop. Light haptic. The item appears/disappears in the **Favorites** collection and the Favorites counts update on Home, Albums and Search immediately. Works in multi-select too.

**Tag**
- Opens a bottom sheet "Tags": current tags as removable chips (× on each), a text field to add a tag (Enter or "Add"), autocomplete from existing tags, and a row of the 8 most-used tags as suggestions. Rules: lowercase, trimmed, max 24 characters, max 20 tags per item, no duplicates. Changes save automatically.
- Tags are **searchable and filterable** (Search and Filters sheet has a "Tags" section with the most-used tags as chips).
- **Remove automatic junk tags:** do NOT auto-create tags like "photo", "portrait" or color names like "cyan". Type, orientation and colors are shown as properties, not tags. Only user tags and (if enabled and offline) smart tags exist. Smart tags show a small sparkle icon and can be removed like any other tag.

**Slideshow** (⋯ → Start slideshow)
- Starts from the current item and runs through the current collection/album in its current sort order. Fullscreen on pure black, screen stays awake while it runs.
- **Fit:** images use "contain" (never cropped). The empty space behind the image is filled with the same image's tiny 160px thumbnail scaled up and dimmed to 50% (naturally soft, no live blur, so it is cheap).
- **Animation:** a simple **cross-fade (400ms)** between items plus a very slow, subtle zoom from 1.00× to 1.05× during each image (GPU `graphicsLayer` scale only). Nothing heavier.
- Photos show for **4 seconds** by default. Videos play to the end (muted by default with a mute toggle) and then advance. GIFs play one loop.
- Tap shows a compact overlay (auto-hides after 2.5s): Previous, Play/Pause, Next, speed chips (3s / 5s / 8s), Loop toggle, Shuffle toggle, Close. Back or swipe down exits. At the end it stops (or loops if Loop is on).

**Set as app background**
- Images only (disabled for videos with a short hint). Creates a downscaled copy (max 1440px on the long edge, WebP/JPEG quality 85) in the app's backgrounds folder and applies it as the global background with the default blur 24 and dim 55%. Shows a snackbar "Background updated" with **Undo** and **Adjust** (opens Appearance → Background). The original photo is untouched.

**Set as album cover**
- If the item belongs to an album: sets it immediately and shows a snackbar "Cover updated". If it is Unsorted, opens a small "Choose album" sheet first. The album carousel/grid shows the new cover immediately.

**Export to phone gallery**
- A small dialog: "Export to your phone gallery? A visible copy is saved to Pictures/UMBRA Export (photos) or Movies/UMBRA Export (videos). The original stays in UMBRA." with a checkbox **"Remove from UMBRA after export"** (off by default) and buttons **Export** / **Cancel**.
- Uses MediaStore (no extra storage permission on Android 10+), keeps the file name and original dates, shows a progress snackbar for big videos, and a final "Exported" snackbar. On failure, shows a clear error and changes nothing. If "Remove after export" is checked, the item moves to Trash only after the export succeeded.

**Rename**: dialog with the file name (without extension); the extension is preserved and invalid characters are rejected.

**Edit**: rotate, flip, crop (free + presets), brightness/contrast/saturation, 6 filters; "Save as copy" (default) or "Overwrite"; keeps EXIF unless the strip-GPS setting says otherwise. Must not freeze the UI (process off the main thread).

**Delete (separate button)**
- Tap moves the item to **Trash instantly** with a snackbar "Moved to Trash · **Undo**" (no blocking confirm dialog). The viewer then shows the next item (or closes if it was the last).
- Share: opens the Android share sheet using a temporary secure copy; remove the temporary copy afterwards.

---

## 4. MEDIA DETAILS SHEET — MORE INFORMATION, NOTHING CROPPED

Rebuild it as an overlay bottom sheet (section 1.3). Opaque `surface`, scrollable, with a **fixed footer** holding the white **Done** pill button (never cropped, always above the bottom safe area).

**Header:** 56dp squircle thumbnail, file name (Title M), a small type pill ("PNG · Image" or "MP4 · Video").

**Sections (show only the rows that have data; label on the left in `textSecondary`, value on the right in `textPrimary`, right-aligned, wraps up to 3 lines, long-press copies the value, hairline between rows):**
- **File:** name, format (MIME), size (friendly + exact bytes), date taken (fall back to "Date modified" if the file has no capture date), date imported, album, storage ("Private storage" or "Encrypted (AES-256)"), internal ID (short).
- **Image:** resolution, megapixels, orientation, color space, bit depth if known.
- **Camera (EXIF):** make, model, lens, aperture (f/), shutter speed, ISO, focal length (and 35mm equivalent), flash, white balance, exposure mode, software.
- **Location:** GPS coordinates (latitude/longitude, altitude) as text only (no map, offline). If the user enabled "Strip GPS", this section is hidden. A small text button **"Remove location data"** rewrites the stored image without GPS (images only).
- **Video:** duration, resolution, frame rate, video codec, bitrate, audio codec, sample rate, rotation.
- **Tags:** the item's tags shown as chips (not comma text), with an **Edit** button that opens the Tag sheet. If there are none, show "No tags".
- **Vault:** shows "Stored privately inside UMBRA" (do not show the long raw path, it was truncated and not useful).
If the EXIF data is not removed, it must all show here. Read EXIF with AndroidX ExifInterface (images) and `MediaMetadataRetriever`/`MediaExtractor` (videos), fully offline.

---

## 5. TRASH — REDESIGN

The current Trash screen (centered sans title, plain empty state) feels unfinished. Redesign it, and use the same header style for **all collection screens** (Favorites, Videos, Photos, GIFs, All media) and the album screen, so the app is consistent:

**Shared header component:** circular back button (left), then the title in **Instrument Serif 40sp left-aligned**, with a Caption subtitle below it (count or note). Right side: 44dp circular action buttons.

**Trash screen:**
- Title "Trash", subtitle "0 items · deleted forever after 30 days".
- Right actions: **Select** (check-circle) and **Empty** (a small pill "Empty", disabled/dimmed when the trash is empty, red text when enabled; tapping asks for confirmation in a dialog).
- A slim info card at the top (when items exist): clock icon + "Items are removed automatically after 30 days." Dismissible per session.
- Content: a 3-column grid of trashed items; each tile shows a small **"12d left"** pill (bottom-left, Caption, uses the Sora numeral font; turns red when 3 days or fewer remain). Tap opens the item in the viewer in read-only mode with **Restore** and **Delete forever** actions in the dock.
- **Selection mode:** the floating bottom area shows the same layout as the viewer: a **dock with "Restore" and "Select all"** and a **separate red squircle button "Delete forever"** (confirm dialog first).
- **Empty state:** 72dp circle with a duotone trash icon and a small sparkle, serif title **"Trash is *empty*."** (italic on "empty"), subtitle "Deleted photos and videos stay here for 30 days before they are removed permanently."
- Auto-purge after 30 days runs when the app opens and once a day in the background (offline, no network).

---

## 6. MENUS & POPUPS — MORE POLISHED

The current ⋯ menu has inconsistent rows (some with icons, some without, misaligned text). Redesign **all popup menus** (viewer ⋯, album ⋯, sort, selection "More"):
- Opaque `surface`, radius 20dp, 8dp padding, 1dp gradient hairline, **min width 220dp, max width = screen − 32dp**, never touching or crossing the screen edge; anchored to its button with a 120ms scale + fade origin at the anchor.
- Every row: **48dp tall, 22dp duotone icon on the left in `textSecondary`, label 15sp Inter Tight on the right, same left alignment for all rows**. Destructive actions in red. Thin dividers between groups.
- Viewer ⋯ menu order and icons: **Start slideshow** (play-circle) · **Edit photo** (pencil-simple) | **Set as app background** (image) · **Set as album cover** (folder-star) | **Rename** (text-aa) · **Export to phone gallery** (export) | **Block in-app screenshots / Allow in-app screenshots** (shield; shows the current state) .
- The menu closes instantly on selection and on outside tap or back.

---

## 7. LAUNCHER ICON — MATCH THE IN-APP LOGO

The icon on my phone's home screen must look **exactly like the refined crescent logo inside the app** (silver-white gradient crescent with the thin inner highlight and the tiny sparkle on a deep-black tile with the subtle diagonal gradient).
- Rebuild the **adaptive icon** from the same artwork: foreground = crescent + sparkle as a vector (keep it inside the 66dp safe zone of the 108dp canvas, centered), background = the dark gradient layer, and a **monochrome layer** (crescent only) for themed icons.
- Update `android:icon` and `android:roundIcon` in the manifest, and **delete all old icon resources** (old mipmaps, old adaptive XML, old round icons) so no outdated version is used. Generate legacy PNG fallbacks (mdpi to xxxhdpi) from the same artwork.
- The "Disguise launcher icon" aliases (Calculator / Notes) keep their own icons.
- Note in the CHANGELOG that the launcher may need a moment (or a reinstall) to show the new icon.
- Use the same artwork for the splash screen (Android SplashScreen API: dark background + the crescent), the Home top-left mark, the Vault avatar and the lock screen, so everything is identical.

---

## 8. DESIGN ENHANCEMENT PASS (same look, more refined)

- **Icons:** keep the Phosphor-style set but make it consistent: **all inactive icons are outline, 24dp, 1.75dp stroke**; filled/duotone only for active or selected states (favorited heart, selected tab). Right now some icons look heavier (filled gray heart, the bold "GIF" badge). Redraw them so every icon in Home, Albums collections, Search categories and settings has the same weight.
- **More icons where they help (not clutter):** small leading icon tiles (36dp squircle, `surfaceRaised`) for **every row in the settings sub-pages** (PIN, Change PIN, Auto-lock, Disguise, Encrypt files, Screenshots, Secure cache; Duplicates, GPS, Smart tags, Thumbnail quality, Clear cache; Export, Backup, Restore; Speed, Resume, Loop, Gestures, Decoding). Add a small icon beside section titles like "Recently imported" (clock) and "Smart collections" (sparkle).
- **Fonts, used deliberately (three bundled families):**
  - **Inter Tight:** all UI text, rows, buttons, chips.
  - **Instrument Serif:** big page titles, empty-state titles with one italic emphasis word, the lock-screen headline, album names.
  - **Sora** (new, bundled): all **numbers and badges**: counters, storage values, duration pills, "12d left", stats, PIN keypad digits, the date year. Use medium weight with tabular figures. If Sora cannot be bundled, fall back to Inter Tight.
- **Text fixes:** shorten truncated subtitles. Vault → Appearance subtitle becomes "Theme, background, layout". The profile description becomes "Private offline vault stored on this device." (only say "encrypted" when encryption is on).
- **Remove small visual artifacts:** faint arc lines above the segmented view switch in Gallery, and any leftover stray shapes.
- Make sure the **light theme** still looks as polished as the dark one on every new/changed screen.

---

## 9. SPEED, SMOOTHNESS AND OPTIMIZATION (important)

I want the whole app to feel **fast and light**. Animations must never cause lag.

### 9.1 Animation diet
- **Maximum durations:** micro-interactions 100–150ms, screen/sheet transitions 180–220ms. Use low-bounce springs or short easing curves. Remove long or bouncy animations.
- Animate **only** with `graphicsLayer` properties (alpha, scale, translation, rotation) or `drawWithContent`/`Animatable` read in the draw phase; never animate size, padding, blur or shadows, and never trigger recomposition per frame.
- **Remove the staggered entrance animations on Home and everywhere else.** In particular: **when I scroll the Home screen, the "Import media" button (and any tile) must appear instantly, with no animation, as it scrolls into view.** Items that enter the screen through scrolling never animate. At most, the screen as a whole may fade in once (120ms) when it first opens.
- Remove the slow zoom on the Library tile, thumbnail shimmer effects and any looping/ambient animations. Placeholders are static `surfaceRaised` tiles with a 100ms fade-in when the image arrives.
- Keep: press feedback (scale 0.97), nav pill morph, the PIN key red ripple (kept short, 350ms), heart pop, and shared-element zoom to the viewer only if it stays smooth (otherwise use a simple fade).
- "Reduce motion" in settings disables all remaining non-essential animation.

### 9.2 Rendering and recomposition
- No real-time blur on anything that scrolls or animates. Surfaces use the opaque/90% fills already defined. Single full-screen background layer, never per-component.
- Make UI state stable: immutable/`@Immutable` data classes, `remember` and `derivedStateOf` where needed, stable keys and `contentType` in every lazy list, small composables, avoid lambdas that allocate every frame, read scroll state in the layout/draw phase (not composition).
- Avoid nested scrolling and deep layout hierarchies; avoid overdraw (one background per screen).

### 9.3 Data and I/O
- Everything heavy runs off the main thread (`Dispatchers.IO`/`Default`): imports, hashing, thumbnails, EXIF, encryption, exports, backups.
- Add database **indexes** on the columns used for sorting and filtering (date taken, date imported, album, favorite, trashed, type, size) and use `COUNT` queries/flows for counters instead of loading lists. Use Paging 3 for grids. Debounce search input by 150ms and cancel previous searches.
- One shared image loader (Coil) for the whole app with a bounded decode pool, memory cache ~25% of the heap, disk cache for thumbnail tiers (as in v3), request cancellation for off-screen tiles.

### 9.4 Startup and build
- Cold start under 800ms to the lock screen/Home on a mid-range phone: no heavy work in `Application.onCreate`, lazy-init Room/Coil/ExoPlayer, use the Android SplashScreen API, ship a **Baseline Profile**.
- Build the APK with release-grade optimization: **R8 minification and resource shrinking enabled**, unused code and libraries removed, only the font/icon files that are actually used, no debug logging. Keep the APK size as small as reasonably possible.
- Targets: scrolling at a steady 60fps (90/120fps on capable devices) with 10,000+ items, no dropped frames on screen transitions, sheets opening in under 200ms.

---

## 10. FINAL CHECKLIST (verify and fix anything that fails)

- [ ] The app draws behind the bottom navigation bar: **no strip at the bottom**; status bar still visible and unchanged; works with gesture and 3-button navigation.
- [ ] All sheets, dialogs, menus and snackbars use the overlay host; **nothing is cropped at the bottom** (Import sheet's last row fully visible, Media details footer button fully visible).
- [ ] No leftover old-style (neon/mono/dot-matrix) UI anywhere; the viewer is opaque and nothing shows through it.
- [ ] Viewer: top bar unchanged; new squircle action dock with five aligned icon buttons; separate floating red Delete squircle button.
- [ ] Favorite, Tag, Slideshow, Set as background, Set as album cover, Export to phone gallery, Rename, Edit, Delete (with Undo), Share all work end to end and match section 3.
- [ ] Media details shows full EXIF/video info, tag chips, hides GPS when stripped, scrolls, and never crops its Done button.
- [ ] Trash redesigned (header, days-left pills, Empty, Restore, separate red Delete forever, nicer empty state); all collection screens share the same header.
- [ ] Menus are uniform: same icon column, same alignment, always fully on-screen.
- [ ] Launcher icon matches the in-app logo; old icon files removed.
- [ ] Icon weights consistent; settings rows have leading icons; Sora used for numbers; text truncations fixed.
- [ ] No scroll-triggered animations (the Home "Import media" button appears instantly); animations are short and GPU-only.
- [ ] Optimized build: R8 on, indexes added, background threading, fast cold start, smooth 60fps+.
- [ ] Still fully offline, PIN keypad intact, in-app screenshot toggle still present, new APK v0.4.0 in `APK/`, older APKs untouched, `CHANGELOG.md` updated.

Implement everything now, carefully and completely, then build the new versioned APK.
