# UMBRA — REDESIGN PROMPT v2 (replaces the entire visual layer)

> Paste everything below the line into the same Google AI Studio project. Attach the same 7 reference screenshots again.

---

The first build of UMBRA works functionally, but **the visual design is broken and is rejected.** I am attaching my 7 reference screenshots again. This prompt **replaces the whole visual design, layout and typography**, and fixes the layout bugs listed below.

**Keep:** all existing features, the data model, the PIN/security logic, import logic, the APK versioning rules (bump to v0.2.0, new APK in `APK/`, never delete older APKs, update CHANGELOG.md), and **the temporary screenshot-toggle feature (do NOT remove it yet; I will ask later).**

**Throw away:** the cyan/neon glow, cyberpunk styling, Nothing-style dot-matrix numerals, monospace all-caps labels, red pixel dots, adaptive/dynamic accent colors, glitch effects, scanlines, grain, and the current fonts (Playfair Display and Space Mono). None of that should remain anywhere.

**New direction in one sentence:** a calm, premium, futuristic **dark-first photo vault** in the spirit of my reference screenshots: near-black surfaces, crisp white typography, soft rounded shapes, tasteful frosted glass only where it sits on top of photos or floats above content, and generous spacing. Think "Apple Photos meets a luxury dark UI", not "sci-fi HUD".

---

## 1. WHAT WENT WRONG (read this, then fix every item)

I looked at screenshots of the first build. These are real bugs, not style opinions:

1. **Text is invisible.** Titles such as "Create your first album", "Photos & Videos", "Security & Lock", "Import Folder as Album", "All Media", "Vault is quiet" and the "Select" / "Clean" button labels are dark text on a dark card. Some text was drawn with the wrong color, and some was drawn *under* a blur layer.
2. **Dark rectangles behind every rounded card.** Behind almost every tile, button and sheet there is a visible, hard-edged, slightly lighter or darker **square** that ignores the rounded corners. Cause: blur/`RenderEffect`/`graphicsLayer` layers and elevation shadows applied to translucent surfaces **without clipping to the shape**. Shadows of translucent surfaces show through the surface and look like squares.
3. **Stray dark octagon shapes** appear behind the "+" icons (top-right of Albums, the bottom "+" button). Remove them.
4. **The Import sheet is a mess.** It stretches edge to edge with giant corner radii, is semi-transparent so the Albums screen shows through it and collides with its text, and its bottom items run underneath the floating nav bar and off-screen.
5. **The "Vault notice" dialog** has the same problem: transparent, overlaps the Home screen underneath, buttons collide with the nav bar.
6. **Content hides under the floating bottom nav** (the Import Media button on Home, the bottom of the settings list on Vault). No bottom padding was reserved.
7. **Things go off-screen:** the segmented chips in Gallery ("3-Col, 4-Col, Masonry, Timeline, Cards") are cut off, the Smart Collections row cuts off "Photos", and the bottom quick-action row on Home is cropped.
8. **Everything is crammed and misaligned**: inconsistent margins, text hugging card edges, no consistent grid.
9. Fonts look cheap and inconsistent (a serif mixed with monospace everywhere).

---

## 2. HARD RENDERING RULES (non-negotiable, these fix bugs 1–4)

Create ONE reusable component set and use it everywhere. Never improvise surfaces inline.

- **`AppSurface(shape, tone)`** — draws, in this order: `Modifier.clip(shape)` → `.background(color, shape)` → `.border(1.dp, hairline, shape)`. **No `shadow()`/`elevation` anywhere.** Depth comes from surface color steps and hairline borders only.
- **Never apply `blur`, `RenderEffect` or `graphicsLayer { renderEffect }` to a container that holds text, icons or children.** Blur may only be applied to a *separate backdrop layer that is a sibling placed behind* the content, always clipped to the same rounded shape. If a reliable backdrop blur is not possible, use the fallback below instead.
- **Glass (`GlassSurface`)** is allowed ONLY for: (a) the floating bottom nav, (b) circular icon buttons sitting on top of photos/headers, (c) small info pills drawn on top of photos (duration, favorite, share), (d) the viewer's top and bottom bars. It is built as: clipped shape → real backdrop blur if a library such as **Haze (chrisbanes/haze)** can be used, otherwise a **solid fallback fill of 88% opacity** → 1dp border → no shadow. With the fallback it must still look clean, never murky.
- **Every `Text` and `Icon` gets an explicit color** from the theme tokens below. Never rely on default/inherited content color. Wrap each screen in `CompositionLocalProvider(LocalContentColor provides textPrimary)`. Disable any Material default container colors that tint things (set `surfaceTint = Transparent`).
- **Z-order:** background → surfaces → content (text/icons) → overlays. Nothing may draw above text.
- **Dialogs and sheets are opaque** (surface color at 100%, not translucent) with a 60% black scrim behind them.
- **No translucent card may ever show another screen's content through it.** A card is either opaque, or sits on a plain background that contains no other content.

---

## 3. DESIGN SYSTEM

### 3.1 Colors (no neon, no gradients except where stated)

**Dark theme ("Obsidian", the default)**
- `bg` #0A0A0C
- `surface` #131316 (cards, tiles, sheets)
- `surfaceRaised` #1B1B20 (icon tiles, chips, inputs, pressed states)
- `hairline` white at 8%
- `textPrimary` #F5F5F7 · `textSecondary` #A3A3AD · `textTertiary` #6E6E78
- `onAccent` #0A0A0C
- `destructive` #FF5A52 · `success` #34C759 (tiny status dots only)

**Light theme ("Porcelain")**
- `bg` #F4F4F6 · `surface` #FFFFFF · `surfaceRaised` #ECECF0 · `hairline` black at 8%
- `textPrimary` #0B0B0F · `textSecondary` #5C5C66 · `textTertiary` #8E8E99

**Accent:** white (dark theme) / near-black (light theme). Active states are shown by a **filled white pill with dark text/icon**, not by color glow.

**The only gradient:** the primary call-to-action "Import media" button and the Vault profile CTA use a soft pastel gradient, left to right: `#8DB8FF → #FFD98A → #FF9DBB` with dark text `#0A0A0C`. (Same feel as my casino/profile screenshot.)

**Ambient background:** the app background is `bg` plus a very soft, large radial glow: pink `#FF9DBB` at 7% in the top-right corner and blue `#8DB8FF` at 6% in the bottom-left corner (light theme: 12%/10%). Drawn **once, full screen, behind everything**, never behind individual components. It must be subtle enough that text contrast is never affected.

**Contrast:** every text/background pair must reach WCAG AA (4.5:1 body, 3:1 large). Verify programmatically for each token pair.

### 3.2 Typography (bundle the font files in `res/font`, work fully offline)

- **UI font: Inter Tight** (fallback Inter). Weights 400, 500, 600, 700. Used for everything except the display accent.
- **Display accent: Instrument Serif** (regular + italic), used **sparingly**: the Home greeting title, the "Albums" screen title, album names on carousel cards, onboarding headlines. Never for buttons, labels, body or numbers.
- **No monospace. No dot-matrix. No all-caps spaced labels.** Small labels are sentence case.

Type scale (sp): Display serif 44/48 · Title XL 32/38 Inter Tight 700 · Title L 24/30 600 · Title M 20/26 600 · Body L 16/24 400-500 · Body M 14/20 400 · Caption 12/16 500 (tracking +1%) · Numerals large 48/52 Inter Tight 600 with tabular figures.
Support system font scaling up to 130% without clipping or overlap.

### 3.3 Shape, spacing, icons

- **Spacing scale (dp):** 4, 8, 12, 16, 20, 24, 32, 40. **Screen horizontal margin: 20dp, everywhere, no exceptions.** Gap between tiles: 12dp. Gap between sections: 28dp.
- **Radii:** tiles 24 · cards 28 · bottom sheet top corners 28 · dialog 28 · grid thumbnails 16 · masonry thumbnails 20 · chips/pills fully round · circular buttons 44dp · album carousel card 32 · avatars: squircle.
- **Icons:** one consistent set, **outline, rounded, 1.75dp stroke, 24dp** (use Material Symbols Rounded outlined or Lucide/Phosphor-style). Color = `textPrimary` or `textSecondary`. No filled cyan icons. Touch targets at least 44dp.
- **Circular icon button:** 44dp, `surfaceRaised` fill (or Glass over photos), hairline border, 22dp icon.
- **Chip:** 36dp tall, 14dp horizontal padding, `surfaceRaised` fill, Body M. Selected chip: white fill, dark text.

### 3.4 Motion

Spring animations (damping 0.8, medium stiffness), 200–320ms. Press feedback: scale 0.97. Page and tab transitions: soft fade + 8dp slide. Shared-element zoom from thumbnail to viewer and from album card to album detail. **No glow pulses, no glitch, no flicker.** Respect system "remove animations".

---

## 4. LAYOUT & SAFE-AREA RULES (these fix bugs 5–8)

- Run edge-to-edge but **always apply insets**: `statusBarsPadding()` at the top of every screen; the floating nav and "+" button are lifted by `navigationBarsPadding()` plus 12dp.
- **Bottom nav height block = 64dp (capsule) + 12dp + navigation-bar inset.** Every scrollable screen must set `contentPadding(bottom = navBlockHeight + 24dp)` so the last item can scroll fully above the nav. **Nothing may ever be hidden behind the nav.**
- No horizontal overflow, ever. Rows use `weight(1f)`/`fillMaxWidth`; text uses `maxLines` + ellipsis; any row that could exceed the width is a `LazyRow` with `contentPadding(horizontal = 20.dp)` so it scrolls cleanly (and visibly peeks at the edge on purpose).
- Test layouts at **360×800dp, 412×915dp and 1.3× font scale**. Nothing may be clipped, overlapped or pushed off-screen.
- Sheets and dialogs: see sections 6.5 and 6.6.

---

## 5. GLOBAL COMPONENTS

### 5.1 Floating bottom navigation
- A capsule 64dp tall, left/right margin 20dp, bottom as in section 4, **plus a separate 64dp circular "+" button** to its right with a 12dp gap. Capsule width = screen width − 40dp − 12dp − 64dp.
- Both are `GlassSurface` (backdrop blur via Haze if possible, else 88% opaque `surface`) with hairline border and **no shadow, no colored glow**.
- 4 destinations: Home, Gallery, Albums, Vault. Inactive: icon only (textSecondary). **Active: expands into a white filled pill containing icon + label** in dark text (the active slot takes ~1.7× the width of the others, animated with a spring). This keeps everything inside the capsule at any screen width.
- The "+" is a white-outline circle with a 28dp white plus; tapping opens the Import sheet (6.5). No long-press radial menu.
- The bar hides when scrolling down and returns when scrolling up; it is hidden in the viewer, lock screen and sheets.

### 5.2 Empty states
No big cards. Centered column: 72dp circle (`surfaceRaised`) with a 28dp outline icon, Title M title, Body M secondary subtitle (max 280dp wide, centered), and optionally one white pill button. Vertically centered in the free space.

### 5.3 Section header
Title M (left) and optional "See all" text button (right, textSecondary), 12dp below to content.

### 5.4 Switches / checkboxes
Use real switches in 56dp tall settings rows (label left, switch right). Replace small bare checkboxes (like "Remove location data (GPS)" and "Don't show again") with a labeled row that has a proper 24dp rounded checkbox with a visible white border and white check when selected, label in `textPrimary`.

---

## 6. SCREENS

### 6.1 Home
Vertical scroll, 20dp margins.
1. **Top bar (56dp):** left: 36dp UMBRA logo mark (squircle) + a status pill "Unlocked" (white 6px green dot + text, Caption); right: 44dp circular **Search** button.
2. **Greeting block:** Caption "Wednesday afternoon" in textSecondary; below it **"Your vault."** in Instrument Serif 44sp, textPrimary. (No clock widget.)
3. **Library tile**, full width, 168dp tall, `surface`. If the vault has media, show the latest photo as a full-bleed background with a bottom-to-top black gradient (60% → 0%). Content padded 20dp: big number (Numerals 48) with "items" caption, then "1,204 photos · 52 videos" Body M secondary. Top-right: 36dp circular ↗ button that opens Gallery.
4. **Two tiles in a row** (each (width − 40 − 12)/2, 168dp tall): **Albums** (fan of up to 3 overlapping rounded cover thumbnails, "12 albums" bottom-left) and **Favorites** (outline heart in a 44dp circle, count in Title L, label). ↗ button top-right of each.
5. **Recently imported** section: header + `LazyRow` of **72dp circular thumbnails** (like my "search" screenshot) with 12dp gaps; tapping opens the viewer. Empty: a one-line Body M hint in a `surface` rounded row.
6. **Two tiles in a row (120dp tall):** **Storage** (title "Storage", "2.3 GB in vault", a 6dp thin rounded progress bar, "15.5 GB free" caption) and **Appearance** tile with sun/moon icon and a real switch for Light/Dark (circular reveal animation on toggle).
7. **Quick actions:** a row of 3 equal tiles (each (width − 40 − 24)/3, 84dp tall): Search, Clean up, Trash. Icon (24dp) above a Caption label, centered. **Fully visible, never cropped.**
8. **Primary CTA:** full-width 56dp pill with the pastel gradient, "Import media" + plus icon, dark text 16sp 600. 24dp from the previous section. Last item has bottom padding per section 4.

### 6.2 Gallery (All media)
- **Top bar (56dp):** left: Title XL "Gallery". Right: three 44dp circular buttons: Search, Sort (⇅, opens a small popup menu), Select (check-circle icon; in selection mode becomes a "Done" white pill). **Icons only, no invisible text buttons.**
- **Sub row (44dp):** left: "All media" + count in textSecondary ("1,256 items"). Right: a **compact segmented control with 3 icon segments** (Grid, Masonry, Timeline), 40dp tall, 132dp wide, selected segment = white pill with dark icon. Pinch gesture changes grid columns 2–6. The "Clean up" action lives in the overflow (⋯) menu and on Home, not as a cramped header pill.
- **Grid:** 3 columns, 6dp gaps, 16dp radius thumbnails, square aspect, full 20dp side margins. Videos: bottom-left glass pill with play glyph + duration (Caption, white). GIF/RAW/HEIC get a tiny format pill. Favorites: small white heart top-right.
- **Timeline mode:** sticky date headers like **"02 Dec 2026"** where the day and month are textPrimary and the year is textTertiary (Title M), with the grid underneath, exactly like my light-gallery screenshot's heading style.
- **Masonry mode:** 2 columns, 20dp radius, 8dp gaps, floating glass pills on the bottom of each tile on long-press preview only.
- **Fast scroller:** thin handle at the right edge with a date bubble while dragging.
- **Selection mode:** top bar shows "3 selected" + "Select all"; a floating glass action bar replaces the nav (Move, Favorite, Share, Export, Delete, More). Selected thumbs get a white check circle and a 2dp white inner border.
- **Empty state:** section 5.2: icon `photo-library`, title "Nothing here yet", subtitle "Tap + to import photos and videos. They'll be hidden from your phone's gallery.", button "Import media".

### 6.3 Albums
- **Top bar:** left: **"Albums"** in Instrument Serif 40sp. Right: two 44dp circular buttons: layout toggle (carousel/grid) and New album (folder-plus icon). Remove the duplicate plus icon and the octagon artifact.
- **Empty state:** section 5.2, icon folder, title "Create your first album", subtitle "Group trips, private moments or build free-form collages.", white pill button "New album".
- **Carousel (when albums exist):** like my Japan screenshot. A snapping pager, 440dp tall. The centered card is 72% of screen width, 32dp radius, full-bleed cover photo with a bottom gradient, album name in Instrument Serif 30sp white at the bottom-left, meta "Jan 14 – Jan 22 · 24 items" in Body M white 80%, and a small stack of 3 overlapping 28dp circular thumbnails. Neighbor cards are 88% scale, 60% alpha and peek ~16dp on each side. Below the carousel: 3 small page dots. Tapping a card opens the album with a shared-element transition.
- **Grid layout:** 2 columns of cover cards, 4:5 aspect, name bottom-left on a gradient, count in a small glass pill.
- **Smart collections:** section header, then a **2-column grid of 64dp-tall compact tiles** (icon in a 40dp circle, name, count at right): All media, Favorites, Videos, Photos, GIFs, Trash. All six fully visible, no horizontal cut-off, no green dots.

### 6.4 Album detail
Header: circular back button, centered title (serif 28sp) with "42 items" caption below, circular ⋯ button. Mode switch: Grid / Masonry / Collage (same compact segmented icon control). ⋯ menu: Rename, Change cover, Change background, Sort, Lock album, Export, Delete album. Collage mode as in the first prompt (draggable, scalable, rotatable photos with glass text stickers), with a clean toolbar at the bottom in the floating glass style.

### 6.5 Import bottom sheet (rebuild completely)
- A real **modal bottom sheet**: opaque `surface`, 28dp top corners, a 36×4dp drag handle centered, max height 88% of the screen, scrollable internally, `navigationBarsPadding()` at the bottom, 60% black scrim over the screen behind it. **Nothing from the underlying screen may be visible through the sheet.**
- Content (20dp padding):
  1. Title L **"Import to vault"**, Body M secondary "Choose where the media goes, then pick a source."
  2. Section label "Destination" (Caption, textSecondary) and a horizontally scrolling chip row: **Unsorted**, **New album**, then existing albums. Selected chip is white.
  3. Row with switch: "Remove location data (GPS)".
  4. Section label "Source" and a list of tappable rows, each 72dp tall, separated by hairlines, inside one rounded `surface` group: 44dp circular icon tile (`surfaceRaised`, white outline icon) · title Body L 600 · subtitle Body M secondary (max 2 lines) · chevron. Rows: **Photos & videos** ("Pick from your gallery"), **Import folder as album**, **Browse any file** ("RAW, MKV, AVI and more"), **Take photo or video**, **From clipboard or share**.
- Text colors explicit. All rows fully visible when scrolled; the last row clears the nav-bar inset.

### 6.6 Dialogs (Vault notice, confirmations)
A centered card, **opaque `surface`, 28dp radius, max width 340dp, 24dp padding**, with a 60% black scrim. Structure: 48dp circle icon, Title M, Body M secondary text, a labeled checkbox row ("Don't show again"), then a full-width white pill primary button ("Got it") and an optional text-button secondary. It must never overlap the nav bar (hide the nav while a dialog is open).

### 6.7 Search
Keep my "search by title or tag…" reference layout, but make it real and clean:
- Back circular button top-left; layout toggle top-right (plain `surfaceRaised`, no glow).
- A **real text field** (auto-focused, with cursor and keyboard) styled as large light text, search icon above. Placeholder in textTertiary.
- Filter chips row below (dismissible chips with ×) and a "See all filters" chip; suggestion chips (portrait, landscape, video, recent, large) in a scrolling row with 20dp content padding.
- Results as **circular-masked thumbnails** in an organic 2-column layout with a small caption, or a standard grid via the toggle. Empty result: section 5.2, "No matching items".

### 6.8 Photo & Video viewer
Pure black background. Tap toggles the chrome. Top: circular glass back button, centered date/title, circular glass ⋯ button. Bottom: **a floating glass pill bar** (like my Fuji screenshot) with Favorite, Info, Tag, Share, Delete (icon + tiny count/label), above the safe area. Swipe down to close, swipe up for the details sheet (opaque sheet like 6.5). All video controls from the previous spec remain, restyled: thin white seek bar, 44dp circular play/pause, times in Inter Tight tabular.

### 6.9 Vault (profile & settings)
1. **Profile card** (like my profile screenshot): `surface` card, 28dp radius, 20dp padding. Top row: 72dp squircle avatar (the UMBRA mark or a chosen image) on the left, and a small "Edit" pill button on the right. Then name **"My Vault"** (Title XL), handle "@local" (Body M secondary), a short description (max 2 lines). Then a **stat row of 3 equal columns** separated by vertical hairlines: number (Title L) over label (Caption): Photos / Videos / Albums, always aligned in a single row within the card. Then the **pastel-gradient "Import media" pill**, full width, 52dp.
2. **Settings list:** one inset-grouped `surface` container with rows 68dp tall separated by hairlines. Each row: 40dp rounded-square icon tile (`surfaceRaised`, white outline icon) · title Body L 600 · single-line subtitle Body M secondary with ellipsis · chevron. Rows: **Security & lock**, **Appearance**, **Import & storage**, **Backup & export**, **Playback**, **About**. The list scrolls fully above the nav (section 4).
3. Each settings page uses the same grouped-row pattern with proper switches, sliders (white thumb, thin track) and dropdown rows. Every control persists and applies immediately.

### 6.10 Lock screen & PIN
Plain `bg` with the ambient glow, UMBRA mark centered, "Enter PIN" Title M. PIN indicators: 14dp circles, outlined when empty, white-filled when entered. Keypad: 3×4 grid of **76dp circular solid keys** (`surfaceRaised`), digits Inter Tight 28sp 500, with a biometric key and a delete key. Wrong PIN: horizontal shake + haptic, no glitch effect. Everything centered with a safe margin; fits small screens.

### 6.11 Onboarding & splash
Splash: black screen, the logo fades and scales in over 400ms, then continues. Onboarding: 3 pages on the ambient-glow background with an Instrument Serif headline (mix italic on one or two words, as in my "artfolio" screenshot), Body L subtitle, a simple line illustration, page dots and a white pill "Continue".

### 6.12 Logo
Simple and timeless: a black squircle with a **clean white crescent-eclipse mark** (a white circle partly covered by a black circle offset to the lower-right). Monochrome only. **Remove the red dot, cyan edge glow and gradients.** Provide an adaptive icon with a monochrome (themed-icon) layer.

---

## 7. CUSTOM BACKGROUND FEATURE (keep, but make it safe)
Default background is Obsidian + ambient glow. The user can choose **Custom image** (from the vault or the phone) with Blur (0–100, default 24) and Dim (0–80%, default 55%). When a custom image is active: tiles and cards switch to `surface` at 82% alpha with hairline borders (still **no shadows, no rectangles**, shape-clipped), and a dark scrim guarantees text contrast above 4.5:1. Per-album backgrounds work the same way. A live preview is shown while adjusting.

---

## 8. QUALITY CHECKLIST (verify before finishing, fix anything that fails)

- [ ] Every title, label, button text and icon is clearly visible in dark AND light theme (no dark-on-dark).
- [ ] **No hard-edged rectangles** behind rounded components anywhere; no octagons; no shadows on translucent surfaces.
- [ ] No neon/cyan glow, no monospace, no dot-matrix, no all-caps spaced labels, no adaptive color shifts.
- [ ] Fonts are Inter Tight + Instrument Serif (accent only), loaded from bundled files.
- [ ] 20dp side margins and the spacing scale are used consistently on every screen.
- [ ] Nothing is hidden behind the floating nav; every list scrolls fully above it.
- [ ] Nothing overflows or is cut off horizontally at 360dp width and 1.3× font scale.
- [ ] The Import sheet and the Vault notice are opaque, centered/anchored correctly, and fully usable.
- [ ] Gallery header, segmented control, smart collections, quick actions and settings rows all fit on screen.
- [ ] All previously working features still work; screenshot toggle still present.
- [ ] New versioned APK (v0.2.0) saved in `APK/`; older APKs untouched; CHANGELOG.md updated.

Rebuild the complete visual layer now, screen by screen, following the attached reference screenshots for mood, layout and glass treatment, and this document for exact rules. When something is ambiguous, choose the cleaner, calmer, more premium option.
