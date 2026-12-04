# UMBRA — ENHANCEMENT PROMPT v3 (polish, PIN dial, offline lock-down, performance, full functional audit)

> Paste everything below the line into the same Google AI Studio project. You do not need to re-attach the original screenshots, but keep them in context if possible.

---

The v2 redesign is approved. **I like the current look and layout. Do NOT redesign it.** Keep the Obsidian dark theme, the floating glass nav, the grouped settings rows, the serif + sans typography, the pastel Import button and the overall structure. This prompt is about taking the existing design to a **premium, finished, peak-quality level**, fixing the remaining bugs, removing a few things, and making sure **every control that exists actually works**.

Do not make the app feature-heavy or cluttered. **Do not add new features that are not listed here.** Fewer things, done perfectly.

**Keep:** the temporary "Allow in-app screenshots" toggle (do not remove it yet), all APK rules (new version **v0.3.0** APK in `APK/`, never delete older APKs, update `CHANGELOG.md`).

---

## 1. 100% OFFLINE — NO NETWORK OF ANY KIND

UMBRA must be a completely offline, private app.
1. **Remove the `INTERNET` and `ACCESS_NETWORK_STATE` permissions** from `AndroidManifest.xml`. The app must not declare any network permission.
2. Add `android:usesCleartextTraffic="false"` and a `network_security_config` that blocks all traffic.
3. Remove every networking, analytics, crash-reporting, ads, remote-config or cloud SDK. No Firebase, no Google Analytics, no remote logging, no update checks, no downloadable fonts, no remote images or icons.
4. All fonts, icons and any ML model files are **bundled inside the APK**.
5. **Smart search tags (on-device labeling) may stay, but only if it is 100% offline:** use only a model that is bundled inside the APK (for example the bundled, not the Play-services-downloaded, ML Kit image-labeling model). If it cannot work fully offline without any download, **remove Smart search tags entirely** instead of allowing any network. Labels are stored only in the local database.
6. In **Vault → About**, add one small row with a lock icon: **"Offline by design — UMBRA has no internet access."**

---

## 2. REMOVE BIOMETRIC UNLOCK COMPLETELY

Delete everything related to biometrics: the "Biometric unlock" toggle in Security & lock, the biometric key on the lock screen, the AndroidX Biometric dependency, the `USE_BIOMETRIC` permission, onboarding text mentioning it, and all related code paths. The only unlock method is the PIN.

---

## 3. PIN: SETUP, LOCK SCREEN AND THE "DIAL" KEYPAD (make this feel special)

### 3.1 Rules
- PIN length 4 or 6 digits (choose when creating the PIN, with a small 4 / 6 segmented control).
- The **system keyboard must never open** for PIN entry. Do not use any text field for the PIN. Use only the custom in-app keypad below. Set `windowSoftInputMode="stateAlwaysHidden"` on the activity.
- Store only a salted hash of the PIN, never the PIN itself (as already specified). Lockout after 5 wrong attempts: 30s, then 1m, 5m, 15m, with a live countdown.
- Auto-submit as soon as the last digit is entered (no confirm button).
- Flow in Security & lock: **Set PIN** (enter → confirm), **Change PIN** (enter current → enter new → confirm), **Turn off PIN** (enter current). Show these as three clear rows once a PIN exists (replace the single "Set PIN" button with "Change PIN" and "Turn off PIN").

### 3.2 Scrambled keypad layout (generated once, then fixed)
- The digits 0–9 are **not** in the normal 1-2-3-4-5-6-7-8-9-0 order. When the user creates the PIN, generate **one** scrambled layout with a secure random generator and **save it** (encrypted). From then on, **the lock screen always shows that same layout.** It must NOT reshuffle on every launch or on every attempt. It only changes when the user changes or resets the PIN.
- The generator must reject layouts that look sequential (for example, no run of three ascending or descending neighbours in reading order, and 1-2-3 / 4-5-6 / 7-8-9 rows are not allowed). If no saved layout exists, use this fallback: `7 3 9 / 2 6 1 / 8 4 5 / [blank] 0 [delete]`, with the tenth digit placed bottom-center.
- Grid: 3 columns × 4 rows. Rows 1–3 hold nine digits; the bottom row is: **left = empty space (no biometric key), center = the tenth digit, right = delete (⌫)**. Long-press delete clears all entered digits.
- The same scrambled keypad is used while creating or changing the PIN, so the user learns it.

### 3.3 Visual design of the lock screen (cool, calm, premium)
- Background: `bg` + the soft ambient glow. Content centered and fully inside the safe area on all screen sizes (test at 360×640dp too: shrink key size to 68dp if the screen is short, never overflow).
- Top: the UMBRA crescent mark (72dp) with a very soft white halo behind it, then **"Welcome back"** in Instrument Serif 34sp with the word "back" in italic, then a Caption "Enter your PIN to open UMBRA" in textSecondary.
- **PIN dots:** 4 or 6 circles (14dp, 20dp spacing). Empty = hairline ring. Filled = solid white with a small spring "pop" (scale 1.0 → 1.25 → 1.0).
- **Keys:** 80dp circles in a clean grid (24dp horizontal gap, 18dp vertical gap), fill `surfaceRaised`, 1dp gradient hairline ring (brighter at the top-left), digit in Inter Tight 30sp 500, white. No shadows.
- **Entrance animation:** keys spring in with a short staggered scale + fade (about 18ms between keys), dots slide down from the logo.
- **Press feedback (important): when a key is pressed it turns red.** A red ripple expands from the touch point inside the key (crimson `#FF3B30` at about 60% opacity), the key ring turns red, the key scales to 0.94, and then it **fades back to normal over about 450ms** after release. The digit stays white. Add a light haptic tick on every press.
- **Wrong PIN:** all dots turn red, the dot row shakes horizontally, a stronger haptic plays, a red Caption shows "Wrong PIN · 4 attempts left", the dots clear after about 600ms. No glitch effect.
- **Correct PIN:** the dots turn white then fade, the crescent mark gently pulses once, then the app opens with a short fade.
- Honor the "Reduce motion" setting by replacing ripples and shakes with simple fades.

---

## 4. FIX THE IMPORT SHEET (and audit every sheet, dialog and menu)

Problems I see: the last row **"From clipboard or share" is cut off at the bottom of the screen**, and the sheet title is generic.

1. **Rename the title** from "Import to vault" to **"Import to UMBRA"**.
2. Fix the clipping: the sheet must **end exactly at the bottom edge of the screen**, with its content inside the safe area. Implementation rules:
   - Content column uses `verticalScroll` (or a `LazyColumn`) and has `navigationBarsPadding()` plus **32dp extra bottom padding**.
   - Height = wrap content, capped at 90% of the screen height minus the status bar. If everything fits, no scrolling; if not, it scrolls and the **last row can be scrolled fully into view**.
   - The sheet is opened with `skipPartiallyExpanded = true` so it never rests half-open.
   - Hide the floating nav and the "+" button while any sheet or dialog is open.
3. Make every source row a **fixed 72dp height** with a **single-line subtitle** (ellipsis), so rows never grow past the screen. Use these exact texts:
   - Photos & videos — "Pick from your gallery"
   - Import folder as album — "Folder becomes a new album"
   - Browse any file — "RAW, MKV, AVI and more"
   - Take photo or video — "Saved straight into UMBRA"
   - From clipboard or share — "Paste or share from any app"
4. **Audit every other sheet, dialog, popup and screen** for the same problem and fix it: Create album, Rename, Sort menu, Filter sheet, Move to album, Delete confirmation, Details/Info sheet, Export dialogs, PIN dialogs, Collage tools, Appearance settings. Nothing may be cut off, hidden behind the nav bar or the system gesture bar, or run off-screen at 360×640dp, 412×915dp and 1.3× font scale. Opaque surfaces only, as in v2.
5. Rows with long text (for example "Export all to Pictures/UMBRA Ex…" in Backup & export) must **never truncate the main label**. Use a two-line layout: title (Body L 600), subtitle (Body M secondary, up to 2 lines), and a compact action button on the right that does not squeeze the text.

---

## 5. THUMBNAIL ENGINE — AUTOMATIC, SHARP AND FAST

Goal: thumbnails always look sharp at any size, scrolling stays smooth at 60fps+, and nothing feels like it is "processing in the background".

- **Replace the "Thumbnail quality" slider with a toggle "Auto thumbnail quality" (ON by default).** When ON, the app chooses the best size automatically. When the user turns it OFF, show a simple 3-option control: Low / Medium / High.
- **Tiered thumbnails:** generate and cache thumbnails in tiers: **~160px, ~384px, ~768px, ~1536px** (WebP, quality ~80, stored in `thumbs/`). For each tile, pick the smallest tier that is **≥ the displayed pixel size** (view size × screen density). When the user pinches to change the column count, or opens a large card/masonry/viewer, step up to a larger tier automatically; while the larger tier loads, **show the smaller one immediately** and cross-fade (150ms) to the sharp one. Never show a blurry upscale as the final image.
- **Instant first paint:** create the ~160px tier **during import** (in the import service) so a freshly imported item shows right away; generate the larger tiers lazily on demand.
- **Smooth scrolling:** decode off the main thread with a bounded worker pool (2–4 threads), use `inSampleSize`/`ImageDecoder` target-size decoding (never decode a full 50MP photo for a thumbnail), cancel requests for items that scroll off-screen, prioritize visible items, prefetch about one screen ahead, use stable item keys and content types in lazy lists, and use Coil memory cache (~25% of the app heap) + disk cache.
- **Videos:** use a poster frame at ~10% of the duration (or 1s), scaled with the same tiers.
- **Placeholder while loading:** a soft `surfaceRaised` tile with a very subtle shimmer, then a 150ms fade-in. No spinners on tiles.
- Cache invalidation: regenerate a thumbnail only if the source changed (edited, rotated). "Clear thumbnail cache" (Import & storage) deletes cached tiers and they rebuild lazily, with a short confirmation toast.
- Show the real cache size in **Storage breakdown** (Media files / Thumbnail cache).

---

## 6. DESIGN POLISH PASS (take it to peak, without changing the layout)

### 6.1 Icons — a better, consistent, premium set
- Use **one** high-quality icon family, **Phosphor Icons** (Regular for inactive, **Duotone/Fill for the active state**), bundled as vector drawables inside the app (no downloads). Stroke weight consistent everywhere, 24dp, optical alignment.
- **Fix duplicate icons:** right now Gallery, Albums and "All media" look almost identical. Use clearly different icons:
  - Home → `house` / `squares-four`
  - Gallery → `images` (photo grid)
  - Albums → `folders` or `stack` (stacked cards)
  - Vault → `shield-check` or `lock-key`
  - All media → `image-square`, Favorites → `heart`, Videos → `video-camera`, Photos → `image`, GIFs → `gif`, Trash → `trash`
  - Search → `magnifying-glass`, Sort → `arrows-down-up`, Select → `check-circle`, Clean up → `sparkle`, Import → `plus`, Export → `export`, Backup → `archive-box`, Restore → `arrow-counter-clockwise`, Playback → `play-circle`, Appearance → `palette`, Security → `lock-key`, Storage → `hard-drives`, About → `info`
- Use **a duotone, slightly larger icon (28dp) inside 44dp circular tiles** for the Smart collections, settings rows and Home tiles to give them more character.
- The active bottom-nav item uses the filled/duotone variant of its icon.

### 6.2 Typography — use the fonts deliberately, in every area
Keep exactly two families (bundled): **Inter Tight** (UI) and **Instrument Serif** (accent). Apply them with this table everywhere:
| Area | Font |
|---|---|
| Big page titles (Gallery, Albums, Vault, Search) | Instrument Serif 40sp |
| Settings sub-page titles (Security & lock…) | Inter Tight 28sp 600 |
| Greeting / hero lines, lock screen headline, empty-state titles | Instrument Serif with **one italic emphasis word** (for example "Your *vault*.", "Nothing here *yet*.", "Welcome *back*") |
| Section headers (Recently imported, Smart collections) | Inter Tight 20sp 600 |
| Body, rows, chips | Inter Tight 14–16sp |
| Big numbers (counts, storage, PIN digits) | Inter Tight 600 with tabular figures |
| Album names on cards | Instrument Serif 28–30sp |
No monospace, no all-caps labels.

### 6.3 Depth, motion and details
- Give every tile/card a **1dp gradient hairline border** (brighter at the top-left, fading to nearly invisible at the bottom-right) and a faint 4% white top-edge inner highlight, so surfaces feel dimensional. **Still no shadows and no rectangles behind rounded shapes.**
- **Staggered entrance** on Home tiles (about 40ms apart, 12dp rise + fade). Press feedback on everything tappable: scale 0.97 with a light haptic.
- Smooth screen transitions (fade + 8dp slide); shared-element zoom from thumbnails to the viewer and album cards to the album screen.
- Library tile on Home: when media exists, show the latest photo full-bleed with a gradient and a very slow 1.04× zoom; the Albums tile fan shows real cover thumbnails.
- Replace the long truncated Home hint ("No recent imports yet — tap Import media below t…") with a short, complete line: **"Nothing imported yet."**
- Keep empty states consistent: circle icon, serif title with an italic word, one-line subtitle, one white pill button.
- Make sure the **light theme ("Porcelain")** is just as polished as the dark theme; verify every screen in both.
- Refine the settings sliders: 4dp track, white 20dp round thumb, clean value label at the right (no vertical bar thumbs, no stray dots).

---

## 7. SEARCH — A MORE AMAZING SEARCH PANEL

Redesign the Search screen (keep its dark minimal feel):
- **Top:** circular back button, and on the right a layout toggle (circles ⇄ grid).
- **Search field:** a large, real input (auto-focus on open, with a blinking caret) shown as a wide rounded glass-style field (28dp radius, `surfaceRaised`, magnifier icon at left, clear "×" at right) with Instrument Serif placeholder "Search your *vault*". Keyboard opens here (this is the only place the system keyboard is expected).
- **When the field is empty:**
  1. **Browse by category** — a 2×2 grid of duotone icon tiles: Photos, Videos, GIFs, Favorites (each with its count). Tapping one runs that filter immediately.
  2. **Recent searches** — up to 6 chips with a small clock icon and a "Clear" text button (stored locally only).
  3. **Quick filters** — horizontally scrolling chips: Portrait, Landscape, Video, Recent, Large.
- **When typing:** instant results, matching text highlighted in the filename. Match filename, album name, date text ("oct 2025"), type words ("video") and (only if enabled) on-device smart tags.
- **Filters:** active filters appear as dismissible chips with ×. "See all filters" opens an opaque bottom sheet (rules from section 4) with: Type, Album, Date range, Orientation, Duration (videos), Size, plus **Apply** and **Reset** buttons.
- **Results:** default to circular-masked thumbnails in an organic 2-column layout with filename captions; the toggle switches to a regular grid. Each result opens the viewer; long-press selects. Show the result count ("12 results").
- **No results:** the standard empty state, with serif italic emphasis ("No *matches*.").

---

## 8. SCREEN-BY-SCREEN FIXES TO VERIFY

- **Home:** every tile works (Library → Gallery, Albums → Albums, Favorites → Favorites collection, Storage → Import & storage, Appearance switch toggles theme, Search, Clean up, Trash, Import media, Recently imported thumbnails → viewer, ↗ buttons). Status pill "Unlocked/Locked" reflects PIN state, tapping opens Security & lock.
- **Gallery:** Search, Sort (popup with Newest, Oldest, Name, Size, Date imported, Type), Select mode (multi-select, drag-select, Select all, bottom action bar), the 3-icon view switch (Grid / Masonry / Timeline), pinch to change columns, fast scroller. Items open in the viewer.
- **Albums:** layout toggle, **New album** (name, cover, background), carousel/grid, Smart collections tiles (All media, Favorites, Videos, Photos, GIFs, Trash) must each **open a real filtered screen** with a proper back button and title. Album screen: Grid/Masonry/Collage, ⋯ menu with Rename, Change cover, Change background, Sort, Lock album, Export, Delete.
- **Vault:** profile card (Edit works: rename vault, change avatar image), live stats, Import media button, all six settings pages open and work.
- **Navigation:** the bottom nav and "+" button are visible on all main and settings screens, hidden in the viewer, lock screen, sheets and dialogs. System Back always behaves correctly (closes sheets first, then pops screens).

---

## 9. FUNCTIONAL AUDIT — EVERY CONTROL MUST ACTUALLY WORK

**Rule: no dead switches, no placeholder buttons, no "coming soon".** If a control cannot be implemented properly, remove it from the UI rather than leave it non-functional. Walk through and verify this list:

**Security & lock**
- Enable/Change/Turn off PIN with the new keypad; auto-lock delay (Immediate, 15s, 1m, 5m) really locks after the app is in the background that long, and always locks when removed from recents.
- "Allow in-app screenshots" toggles `FLAG_SECURE` correctly (stays for now).
- "Encrypt files (AES-256-GCM)": turning it ON encrypts existing and new files with a progress dialog; turning it OFF decrypts them with progress; media remains viewable either way. Warn that it takes time for large libraries.
- "Secure thumbnail cache": clears the thumbnail cache whenever the app locks.
- "Disguise launcher icon" (None / Calculator / Notes): switches the launcher icon and name via activity aliases, with a one-time note that the launcher may take a moment to refresh.

**Import & storage**
- Prompt to delete phone originals (system delete request after import), Skip exact duplicates (SHA-256), Strip GPS location on import (images via EXIF; show a one-line hint if videos are not covered), Smart search tags (offline only, or removed per section 1), Auto thumbnail quality, Clear thumbnail cache, live Storage breakdown numbers.

**Backup & export** (all must be tested end to end)
- **Export all media** → copies originals back to a visible folder (`Pictures/UMBRA Export` and `Movies/UMBRA Export`) through MediaStore, keeps file names and dates, shows progress and a final result ("120 exported"). Also available for selected items and per album from the gallery's Export action.
- **Export encrypted .umbra backup** → asks for a **backup password** (min 6 characters, entered twice), then writes one encrypted file (AES-256-GCM, key from the password via PBKDF2) through the system file picker, with progress and a success message.
- **Restore from .umbra backup** → file picker, password prompt, progress, merges into the vault, skipping duplicates, and shows a result summary. Wrong password shows a clear error and changes nothing.
- The red warning text at the top stays and is fully visible.

**Playback**
- Default speed, Resume last position, Loop videos, Brightness & volume swipe gestures, Prefer hardware decoding must really change the player's behavior. **If Background audio playback is not truly implemented (media session + foreground notification), remove that toggle.**

**Appearance** (not shown in the screenshots, verify it too): Theme (Dark / Light / System), Background (default, custom image with blur and dim, per-album background), reduce motion. All persist and apply immediately.

**Core media flows:** import (all 5 sources) → appears in the right album; open in viewer; zoom/pan/swipe; video playback with controls; favorite; move to album; delete → Trash → restore/delete forever/empty; Trash auto-purge after 30 days; export; share (via an internal secure share that does not leave readable copies behind after the share finishes where possible); set as cover; set as background; collage mode saves.

---

## 10. LOGO — A LITTLE MORE REFINED (keep the crescent!)

I love the current crescent logo. Keep the same shape and idea. Only refine it slightly:
- Make the crescent a **soft silver-white gradient** (from #FFFFFF at the top to about #BFC3CC at the lower tip) instead of flat white.
- Add a very thin, bright **inner-edge highlight** along the curve, and a faint soft halo behind it (white at about 6%).
- Add a **tiny four-point sparkle** near the upper tip at about 70% opacity, small enough not to change the silhouette.
- Tile background: deep black with a barely visible diagonal gradient (#17171C → #050507) and a 1dp gradient hairline border. **No neon, no colors, no red dot.**
- Update the launcher adaptive icon (with a monochrome themed-icon layer), splash screen, Home top-left mark, Vault avatar, lock screen and onboarding. The splash animation: the crescent fades and scales in over 500ms, the sparkle twinkles once, then the app opens.

---

## 11. PERFORMANCE & QUALITY BAR

- Cold start under 1 second to the lock screen or Home; all screens hold 60fps with 10,000+ items (use Paging 3, stable keys, lightweight composables, avoid recomposition storms, never block the main thread with I/O).
- Large imports (hundreds of files, multi-GB videos) run in the foreground service with progress, stay responsive, and survive leaving the app.
- Test on 360×640dp, 360×800dp, 412×915dp, a tablet width, 1.3× font scale, dark and light themes.

### Final checklist (verify and fix anything that fails)
- [ ] No network permission in the manifest; no network code anywhere; About row says "Offline by design".
- [ ] Biometric completely removed.
- [ ] PIN keypad: scrambled layout created once and then fixed; red press animation; no system keyboard; correct and wrong PIN animations.
- [ ] Import sheet title is **"Import to UMBRA"** and **every row, including "From clipboard or share", is fully visible**; every other sheet and dialog audited.
- [ ] No truncated main labels in settings rows.
- [ ] Thumbnails: auto tiers, instant first paint, sharp at every zoom level, smooth scrolling.
- [ ] Distinct icons for Gallery, Albums and Vault in the nav and everywhere else; Phosphor set used consistently.
- [ ] Typography follows the table in 6.2.
- [ ] Search panel redesigned as described.
- [ ] Every control in section 9 verified working; dead controls removed.
- [ ] Logo refined; new icon, splash and in-app marks updated.
- [ ] Nothing out of the screen anywhere; light and dark both clean.
- [ ] New APK v0.3.0 in `APK/`, older APKs untouched, CHANGELOG.md updated, screenshot toggle still present.

Implement all of this now, carefully and completely, then build the new versioned APK.
