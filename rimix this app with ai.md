# Rimix This App With AI — Complete IPTV App Guide

This file is written in **two versions**:
- **[Part 1 — Easy Guide (For Everyone, No Tech Knowledge Needed)](#part-1--easy-guide-for-everyone)** — explains every feature in simple everyday language and gives you an easy copy-paste prompt to customize the app with AI.
- **[Part 2 — Full Technical Blueprint (For Developers & AI Builders)](#part-2--full-technical-blueprint-for-developers--ai)** — exact architecture, files, settings, buffers, Multi-View logic, backup schema, storage keys, and build rules matching the real codebase.

---

# Part 1 — Easy Guide (For Everyone)

## What Is This App?
**IPTV** is a clean, dark, living-room-friendly **Android TV app** made for **Xiaomi TV Box** and other Android TV / Google TV boxes (even budget ones with only **2 GB RAM**). It also comes with a **Web Preview** so you can test the exact same TV layout and buttons right in a web browser.

It opens fast, stays easy to read from the sofa, and lets you browse, scan, organize, and watch live TV channels with just the normal TV remote.

---

## Everyday Features (In Plain English)

### 1. Clean Home Screen & Simple Left Menu
- The screen looks calm and modern like Google TV — dark background, big clear channel logos, and crisp white focus highlights when you move the remote.
- A slim menu sits on the **left edge** with: **Home**, **Favorites**, **Playlists**, **Search**, your **pinned shortcuts**, optional **Private Profile**, and **Settings**.
- **It never pops open by surprise.** It only opens when you are at the far left and press **Left**. Press **Right** or **Back** to close it.

### 2. Three Built-In Playlists (Ready to Watch)
The app comes pre-loaded with 3 playlists (**BDIX IPTV**, **Mrgify BDIX IPTV**, and **Rokon IPTV**) plus live TV guide (EPG) info showing what is playing now. You can also add, edit, turn off, or scan your own playlists in batches of 500 channels.

### 3. Smooth Channel Switching (No Black Flash)
- When you change channels with **Left / Right** or **CH+ / CH-**, the current channel keeps playing while the next channel prepares quietly in the background.
- Once the next channel is ready, it switches smoothly with **no black screen**.
- If the next channel is dead or too slow, the app stays on your current working channel and shows a small message.
- **Clean Loading Indicators**:
  - If the **same channel** is buffering for a moment, you only see a quiet spinning circle in the **top-left corner** (no arrow).
  - If you are **loading the next or previous channel**, a side loading card shows that channel's **logo inside a spinning ring** with an arrow.

### 4. The 4-Step Remote Menu (Press Down While Watching)
- **Step 0 (Full Screen)**: Just video. `Left / Right` or `CH+ / CH-` switches channels. `OK` or `Down` opens the menu.
- **Step 1 (Main Controls)**: Shows the channel name, live show progress, **Play/Pause**, **Audio Sync** (fix lip-sync delay per channel), **Multi-View**, **Favorite**, **Hide**, and **Exit**.
- **Steps 2, 3, 4 (Quick Channel Bars)**: Three customizable horizontal bars (for example: **Recent**, **Frequent**, **Favorites**, **Category**, **All**, or **Off**).
- The bar glides smoothly with your active channel resting around the **left-center** so you can always see what comes before and after.

### 5. Two Ways to Browse the Quick Bars (Pick Your Style)
In **Settings → Player & Remote**, choose how **Left / Right** behaves inside Steps 2–4:
- **Way 1 — Auto-Load (Default)**: Every press of Left or Right immediately starts loading the highlighted channel.
- **Way 2 — Move First, OK to Load**: Move the highlight freely across the bar while the current channel keeps playing, then press **OK** to switch when you find the one you want.

### 6. Dual-Screen Multi-View: Customizable `50/50`–`90/10` Split
Works in **both** the **Main Profile** and the **Private Profile**!
- Open **Step 1** while watching and click the **direct Split-Screen icon** (no extra popup menu!).
  - From **1 Screen**, it immediately opens **2 Screens** (default **`70/30`** split) while handing off your running channel **with zero re-buffering** and loading only the second channel.
  - From **2 Screens**, clicking the **Single-Screen icon** expands the active channel to Full Screen **without re-buffering** and **stops only the other channel in the background** to save RAM and battery.
- **Active Stays Big on Its Own Side (Default `70/30` ↔ `30/70`, Customizable `50%–90%`)**:
  - In **Settings → Player & Remote → Dual-Screen split ratio**, adjust the active screen width from **`50%` to `90%`** in **`1%` steps** (e.g., `71/29`) using `-5%`, `-1%`, `+1%`, `+5%`, and `Reset 70/30`.
  - When the left channel is active, the layout is **`N%` Left / `(100−N)%` Right**.
  - Press **`Right`** and the right channel expands to **`N%`** right where it sits (**`(100−N)%` Left / `N%` Right**) and takes over live audio — **with zero buffering or reload**.
- **Clean Picture + Full Details Right Below Each Video**: No `1` / `2` badges or `Audio` pills sit on top of the videos. Directly beneath each video is its own column showing the **channel logo, name, category (`· Audio` on the active screen, `· Paused` when paused), live show, and progress bar**.
- **Simple Remote Rules & Optional Hints**:
  - **`Left / Right`** switches the active screen (`70/30` ↔ `30/70` or your custom ratio) and audio with zero buffering.
  - **`OK` (or `Space` on Web)** pauses or resumes the active channel (shows a clean centered pause icon on that frame).
  - **`Down`** opens the **exact same floating transparent 4-step menu** used in single-screen mode right over the bottom edge so you can see the screens behind it and control or swap **only that active screen**.
  - In **Settings → Player & Remote → Remote hints**, show or hide button-key hints across the player, Dual-Screen bar, channel strips, and audio sync panel, and pick their opacity (default **On at 45%**, preset chips `25%`, `50%`, `75%`, `100%`).
- **Coming Back From Full Screen Keeps Your New Channel**:
  - Example: Watching **`a, b`** → open Step 1 → click the **1-Screen icon** on **`a`** (zero re-buffering on `a`; channel `b` stops completely in the background) → switch to channel **`f`**.
  - Press **Back** (or click the **2-Screen icon** again) → hands off `f` seamlessly with zero re-buffering to **`f, b`**! *(Swaps neatly if `f` was already on the other side.)*
  - Press **Back** again from 2 screens → exits the player cleanly.
- **Separate Memory**: Main and Private profiles remember their own 2-channel pairs separately.
- **Built for 2 GB TV Boxes**: Dual-Screen caps each stream at `720p` with a light `6 MB` buffer so your TV box stays smooth without freezing.

### 7. Private Profile (Profile 2)
- An optional second, completely separate space inside the app.
- Can be locked with a **PIN** and even given an **auto-delete timer** (7, 14, 30, 60, or 90 days).
- Has its own playlists, favorites, watch history, hidden channels, audio sync settings, and Multi-View screens — nothing mixes with the Main Profile.
- Gets the exact same player features as Main, including Multi-View and smooth switching.

### 8. Easy Backup & Restore (Works Inside the App)
- Everything is saved **inside the app** — no extra file manager app needed (helpful because many TV boxes don't have one).
- Tap **Settings → Profile & Data → Export Data** to save **`iptv-data-backup.json`** to your TV's public **Downloads** folder (or a USB drive / custom folder).
- To keep your TV storage clean, each new export **overwrites `iptv-data-backup.json`** instead of piling up dozens of copies.
- When you tap **Restore Backup**, the app automatically finds **`iptv-data-backup.json`** *plus* any older dated backup files you saved before.
- Backups include both profiles, playlists, scan results, favorites, hidden channels, history, audio sync offsets, and settings.

### 9. One-Click In-App Updates
- Open **Settings → Profile & Data → App Updates** to check if a newer version is available.
- You can download and install updates right on the TV **without uninstalling the old app** and **without losing your channels or settings**.

---

## Easy Copy-Paste Prompt (For Non-Tech People)

Copy the box below into an AI assistant and replace the bullet points at the bottom with whatever you want changed:

```text
I want to customize my Android TV app called "IPTV" (plus its Web Preview).
Please keep these things exactly the same unless I ask to change them:
- Calm dark Google TV look, easy to read from the couch with a TV remote.
- Smoothly runs on a Xiaomi TV Box with 2 GB RAM.
- The left sidebar stays closed until I press Left at the edge.
- Switching channels loads quietly in the background with no black flash.
- The 4-step Down menu works the same (Step 1 controls + Steps 2–4 smooth channel bars).
- Dual-Screen Multi-View lets me watch 2 clean 16:9 channels in a customizable 50/50–90/10 split (default 70/30, adjustable in 1% steps) where the active screen stays big on its own side with zero buffering (no 1/2 or Audio badges inside the video frames), shows full details right below each video, uses OK for Play/Pause, Down for the exact same floating transparent 4-step menu over the bottom (with direct 1↔2 toggle icon), hands off the active stream across 1↔2 with zero re-buffering while stopping only the passive channel when I click 1-Screen, restores my pair on Back keeping any new channel (a,b -> expand a -> f -> Back -> f,b), and exits on the next Back.
- Remote button hints default to On at 45% opacity and can be shown/hidden or adjusted (25%, 50%, 75%, 100%) in Settings → Player & Remote across the player, Dual-Screen, channel strips, and audio sync panel.
- Main and Private profiles stay completely separate (including Multi-View slots).
- Backup saves inside the app as "iptv-data-backup.json" and overwrites the old one to save space, while Restore still finds older backups too.
- In-app Updates install cleanly over the old app.

Here are the changes I want to make:
- [Example: Change the app name to "My Family TV"]
- [Example: Change the red highlight color to bright blue]
- [Example: Add my own M3U playlist link by default: https://...]
- [Example: Make the 2-screen layout stack top and bottom instead of left and right]
```

*(Tip: If the AI is building the code from scratch or doing deep technical changes, also share **Part 2** below!)*

---
---

# Part 2 — Full Technical Blueprint (For Developers & AI)

Copy and paste this section to an AI coding assistant or developer to rebuild, extend, or debug the exact **IPTV** Android TV APK and its matching **React + Vite Web Preview**.

---

## 1. Identity, Signing, Target Hardware & Tech Stack
- **User-Visible App Name**: `IPTV`
- **Android `applicationId`**: `com.sirony.iptv` *(internal Kotlin `namespace` remains `com.cinemahub.tv`)*
- **Developer Credit**: Shahidul Islam (`sirony15@gmail.com`)
- **Primary Target Hardware**: **Xiaomi TV Box (`MiTV-AFKR0`), Android TV 14, 2 GB RAM** (`minSdk = 23`, `compileSdk = 34`, `targetSdk = 34`).
- **Android Core Stack**:
  - Kotlin + Jetpack Compose for TV (`androidx.tv:tv-material:1.0.0`, Compose BOM `2024.09.02`, Kotlin/JVM `17`)
  - **Media3 ExoPlayer `1.4.1`** (`media3-exoplayer`, `media3-exoplayer-hls`, `media3-ui`, `media3-common`)
  - **Jetpack DataStore Preferences `1.1.1`** + JSON catalog cache files in app storage
  - **Coil `2.7.0`** (memory cache capped at 15%, disk cache 24 MB in `coil_logo_cache`, `allowRgb565(true)`, `crossfade(false)`)
  - **OkHttp `4.12.0`** (parallel M3U/EPG fetching, stream health probing, and APK updates)
- **Web Preview Stack** (`/src/`):
  - React + TypeScript + Vite + Tailwind CSS + `hls.js`
  - Mirrors the Google TV visual system, D-pad/keyboard navigation, Multi-View grid, Backup dialogs, and App Updates card.
- **Release Signing & CI/CD**:
  - Fixed PKCS#12 release keystore at `android/app/iptv-release.p12` (configured in `android/app/build.gradle.kts` `signingConfigs.create("fixed")` via `IPTV_KEYSTORE_PASS`, `IPTV_KEY_ALIAS`, `IPTV_KEY_PASS`). Used for **both** `release` and `debug` builds so updates install cleanly in place with zero signature conflict.
  - GitHub Actions workflow `.github/workflows/build-apk.yml` auto-increments `versionCode` and publishes **`IPTV-AndroidTV.apk`** and **`version.json`** to GitHub Releases (`latest`) and workflow artifacts.
  - `AppUpdater.kt` checks `https://github.com/sironybd/iptv/releases/download/latest/version.json`, downloads `IPTV-AndroidTV.apk`, and triggers package installation via **`FileProvider`** (`${applicationId}.fileprovider`) and `REQUEST_INSTALL_PACKAGES`.

---

## 2. Visual Design Tokens (`CinemaHubTheme.kt`)
Native Google TV dark aesthetic with matte surfaces, hairline borders, and stadium-pill focus states (zero layout shift on focus):
- `CinemaBlack` (App Canvas): `#0E0E12`
- `CinemaRail` (Collapsed Left Rail): `#121218`
- `CinemaSurface` (Cards & Modals): `#18181F`
- `CinemaSurfaceVariant` (Elevated Inputs/Tiles): `#23232D`
- `CinemaRed` (Primary Brand Accent): `#E50914`
- `CinemaText` (Primary Ink): `#F5F5F8`
- `CinemaMuted` (Secondary Ink): `#A8A8B8`
- **Profile 2 (Private Workspace) Accent**:
  - `IncognitoAccent`: `#818CF8`
  - `IncognitoSurface`: `#13131B`
  - `IncognitoCanvas`: `#0B0B12`
- **Shapes & Focus Rules**:
  - Action buttons (`TvActionButton`), filter chips (`TvFilterChip`), and sidebar nav items (`SidebarNavItem` / `SidebarShortcutItem`): **stadium pills (`RoundedCornerShape(999.dp)`)**, solid `#F5F5F8` fill + `#0E0E12` ink + `1.dp` white border + `1.03f` scale on focus. Same `rounded-full` pill discipline in Web Preview (`TvControls.tsx`, `SettingsView.tsx`, `IncognitoView.tsx`).
  - Settings & dialog cards (`SettingCard`, `SettingRowCard`, `BackupFolderPickerDialog`, `BackupFileChooserDialog`): matte rounded cards (`16.dp`–`20.dp` radius) with `White 8%`–`14%` hairline border.
  - Strip tiles in `DetailsAndPlayerScreens.kt`: hoisted static shapes (`StripCardShape`, `StripBadgeShape`) and memoized `Brush.radialGradient` to avoid per-frame allocations during fast Left/Right scrolling.

---

## 3. Repository Architecture Map

### Android App (`android/app/src/main/java/com/cinemahub/tv/`)
- `MainActivity.kt` — Entry point, installs `CrashDiagnostics`, configures low-RAM Coil `ImageLoader`, wires Google TV Voice Search (`RecognizerIntent`) and playlist file picker (`OpenMultipleDocuments` safely wrapped). Zero external intents used for Backup/Restore.
- **Data Layer (`data/`)**:
  - `Models.kt` — `IptvPlaylist`, `IptvChannel`, `ChannelStatus` (`WORKING`, `OFFLINE`, `RESTRICTED`, `UNTESTED`), `EpgProgram`, `EpgSnapshot`, `NavSection`, `PlaylistScope` (`STANDARD`, `INCOGNITO`), `ScanProgress`.
  - `CatalogData.kt` — Default 3 playlists + EPG URLs, `inferChannelLanguage(...)`, `detectBrandGroups(...)`, `buildDisplayCategories(...)`, `effectiveCategory(...)`, `normalizeStreamUrl(...)`, `findEpgSnapshot(...)`, `MAX_RECENT_DISPLAY = 10`, `DEFAULT_SELECTED_LANGUAGES`, `ALL_LANGUAGES_SENTINEL`, `sha256Hex(...)`.
  - `MediaServerClient.kt` — Parallel M3U/M3U8 parser, XMLTV / `.xml.gz` EPG fetcher, fast stream health prober returning `status`, `latencyMs`, `statusReason`.
  - `PreferencesRepository.kt` — 3-phase boot models (`FastBootData`, `StartupData`), all DataStore keys, cached JSON catalog files, `loadMultiViewSlots` / `saveMultiViewSlots` (wiped in `clearIncognitoAll` & `deleteProfile2All`), and Full Backup v3 serialization/parsing.
  - `BackupStorage.kt` — **100% in-app storage engine** (`FIXED_BACKUP_FILE_NAME = "iptv-data-backup.json"`). Uses `MediaStore.Downloads` / `MediaStore.Files` (`IS_PENDING`) on Android 10–14 so backups survive uninstall with zero special permissions, plus POSIX access for USB drives, subfolders, and private app storage fallback.
  - `AppUpdater.kt` — Release checker against `version.json`, downloader for `IPTV-AndroidTV.apk`, and `FileProvider` install launcher.
  - `CrashDiagnostics.kt` — Captures uncaught exceptions with crash code, summary, last remote action, exception line, and full stack trace in `filesDir`.
- **UI Theme (`ui/theme/`)**:
  - `CinemaHubTheme.kt` — Google TV dark theme tokens.
- **UI Screens & State (`ui/screens/`)** *(modularized from the original monolithic `CinemaHubApp` to avoid JVM `Method too large`)*:
  - `CinemaHubAppState.kt` — Holds reactive app state (`ScopeCatalogState` including `multiViewSlots`, player settings including `playerStripNavMode`, dialog state, backup/update state).
  - `CinemaHubController.kt` — Business logic, 3-phase boot loader (loads `multiViewSlots` after `bootLoaded`), playlist scanning, backup/restore runners, Profile 2 management, update checks, and persistence callbacks.
  - `CinemaHubScreens.kt` — Root `CinemaHubApp` UI composition, strict opt-in left sidebar rail, navigation router, `IptvPlayerScreen` wiring (full parity for Main & Profile 2), `SettingsScreen` wiring, and modal backup dialogs.
  - `HomeAndCatalogScreens.kt` — `HomeIptvScreen` (shelves, search bar, voice search, Hold-OK quick menu) and `FavoritesIptvScreen`.
  - `LiveTvAndSearchScreens.kt` — `PlaylistsIptvScreen`, `IncognitoWorkspaceScreen` (Profile 2), `SearchIptvScreen`, and `TvTextField` (click-to-activate keyboard).
  - `DetailsAndPlayerScreens.kt` — `IptvPlayerScreen`: standby load-first-then-switch `PlayerHolder`, `ChannelAudioDelayProcessor`, unified floating transparent 4-step Down overlay (`PlayerBottomOverlay`) shared across 1-Screen & 2-Screen, direct `1 ↔ 2` zero-buffer ExoPlayer handoff (`handoffActiveToDualSlot` / `reclaimDualSlotToSingle`), `restoreMultiViewFromZoom()`, virtualized left-center `LazyRow` strips, same-channel vs directional loading indicators, and auto-skip error overlay.
  - `MultiViewPlayer.kt` — Persistent 2-slot `DualViewStage` (`BoxWithConstraints` + stable `key(slotIdx)`), customizable `50/50`–`90/10` (default `70/30`) in-place split via `splitActivePct`, external `ExoPlayer` adoption/surface-safe handoff for zero-buffer `1 ↔ 2` switching, spotless 16:9 video frames with quiet centered Pause overlay when paused, per-column details below each video (`DualViewColumn`), `720p / 6 MB` per-slot ExoPlayer pool, per-tile audio muting, lifecycle pause/resume, isolated error/Retry overlay, and guarded `DisposableEffect` decoder release.
  - `SettingsScreen.kt` — 4-tab Google TV settings interface (includes global **Dual-Screen split ratio** and **Remote hints** cards under `Player & Remote`).
  - `AppUpdatesCard.kt` — In-app update check / progress / install card inside `Settings → Profile & Data`.
  - `BackupDialogs.kt` — Modal Compose `Dialog` + `BackHandler` + `focusGroup()` for `BackupFolderPickerDialog` and `BackupFileChooserDialog` (prevents focus leaking to background or Back exiting the app).
  - `BackupRestoreHelpers.kt` — Builds/applies v3 backup snapshot JSON including `playerStripNavMode`, `dualViewSplitPct`, `showRemoteHints`, `remoteHintsOpacity`, and Profile 2 data.
  - `TvComponents.kt` — `TvActionButton`, `TvIconActionButton`, crisp vector icons (`Play`, `Pause`, `SplitScreen`, `SingleScreen`, `Sliders`, `Star`, `EyeOff`, `Close`), `TvFilterChip`, `YouTubeChannelCard`, `CrashReportDialog`, `LoadingCircleSpinner`.

### Web Preview (`src/`)
- `src/App.tsx` — Root shell, Google TV sidebar rail, routing, keyboard/D-pad handlers.
- `src/hooks/useIptvStore.ts` — Persistent store (`localStorage`), separate Standard & Incognito state, `playerStripNavMode`, `dualViewSplitPct`, `showRemoteHints`, `remoteHintsOpacity`, `multiViewSlots` / `incMultiViewSlots` (`setMultiViewSlots`, cleared in `clearIncognitoAll`).
- `src/components/WatchView.tsx` — TV-parity player view with unified floating transparent 4-step bottom overlay (identical in 1-Screen & 2-Screen), HLS playback, zero-buffer `hls.js` `detachMedia`/`attachMedia` handoff across `1 ↔ 2`, fixed-stride (`144px` + `10px` = `154px`) virtualized strip track with cancelable 180ms `easeOutCubic` `requestAnimationFrame` glide toward `(cursorStripIdx - 2) * 154`, direct 1-click `1 ↔ 2` toggle, `restoreMultiViewFromZoom()`, and global remote-hint visibility/opacity.
- `src/components/MultiViewGrid.tsx` — Persistent 2-slot `DualViewStage` (`key={slotIdx}`) using CSS `left`/`width` repositioning for zero-buffer dynamic `splitActivePct` (`50/50`–`90/10`) flips, `bindManagedHlsListeners` / `DualSlotClaimFn` zero-buffer `Hls` handoff, spotless 16:9 video frames with quiet centered Pause overlay, full per-column details below each video, and `hls.js` tuned with `capLevelToPlayerSize: true`.
- `src/components/TvControls.tsx`, `SettingsView.tsx`, `IncognitoView.tsx`, `TvBackupDialogs.tsx`, `TvAppUpdatesCard.tsx`, `LiveTvView.tsx`, `PlaylistsView.tsx`, `SearchView.tsx`, `ChannelCard.tsx`, `ChannelShelf.tsx`.

---

## 4. Built-in Default Playlists & EPG URLs
Enabled by default on first launch:
1. **BDIX IPTV**
   - Playlist: `https://raw.githubusercontent.com/saeidrahmanbd/BDIX-IPTV/main/IPTV-Playlist.m3u`
   - EPG: `https://raw.githubusercontent.com/saeidrahmanbd/BDIX-IPTV/main/epg/epg.xml`
2. **Mrgify BDIX IPTV**
   - Playlist: `https://github.com/abusaeeidx/Mrgify-BDIX-IPTV/raw/main/playlist.m3u`
3. **Rokon IPTV**
   - Playlist: `https://raw.githubusercontent.com/time2shine/Rokon-IPTV/main/playlist.m3u`
   - EPG: `https://rokon-iptv.pages.dev/epg.xml.gz`

---

## 5. Strict Left Sidebar Rail Focus Contract
- Collapsed **64dp icon rail** (expands to **220dp overlay** with scrim; never reflows main content).
- Focus order: `Home` → `Favorites` → `Playlists` → `Search` → up to 5 pinned Brand/Category shortcuts + `More (N)` → optional `Profile 2` (hidden until enabled) → `Settings`.
- `sidebarFocusArmed` defaults to `false`; rail must **never** steal focus on startup, scan finish, item removal, or route transitions.
- Opens only on `DPAD_LEFT` from the far-left edge (or direct click/tap). Closes on `DPAD_RIGHT` or `Back`.
- Modals, backup dialogs, and Hold-OK menus set `sidebarFocusGuard = true`.

---

## 6. Single-Player Engine, Buffers & Loading Indicators
Works identically in **Main Profile** and **Profile 2**:
- **Zero-Black-Screen Standby Handoff (`PlayerHolder`)**:
  - `PlayerView` sets `setKeepContentOnPlayerReset(true)` and `setShutterBackgroundColor(TRANSPARENT)`.
  - 220ms rapid-zap debounce spawns an on-demand muted `standbyPlayer` (`volume = 0f`, no video surface, `handleAudioFocus = false`).
  - On `Player.STATE_READY`: atomic swap (`playerView.player = standbyPlayer`, `volume = 1f`, update history/watch count, release old player).
  - Non-decoder error or 10s timeout discards standby and keeps the current live channel playing uninterrupted. Decoder/codec conflicts fall back once to direct single-player load.
- **Buffer Profiles (tuned for 2 GB RAM)**:
  - **Android Main Active ExoPlayer**: `minBufferMs = 6_000`, `maxBufferMs = 18_000`, `bufferForPlaybackMs = 1_200`, `bufferForPlaybackAfterRebufferMs = 4_000`, `targetBufferBytes = 14 MB`.
  - **Android Standby Preload ExoPlayer**: `minBufferMs = 2_000`, `maxBufferMs = 6_000`, `bufferForPlaybackMs = 1_000`, `bufferForPlaybackAfterRebufferMs = 1_800`, `targetBufferBytes = 4 MB`.
  - **Web Single Player (`WatchView.tsx` `hls.js`)**: `backBufferLength: 12`, `maxBufferLength: 18`, `maxMaxBufferLength: 24`.
- **Distinct Buffering Indicators**:
  - **Same-channel rebuffer (`isSameChannelBuffering`)**: quiet **top-left corner spinner only — NO directional arrow**.
  - **Channel-switch preload (`isPreloadingNext`)**: side loading card showing the **target channel's logo inside a spinning ring** + directional arrow next to `"Loading next…"`.
- **Audio Delay**: Stock Media3 sink at `0ms`; attaches `ChannelAudioDelayProcessor` only when per-channel positive offset (`> 0ms`) is active.
- **Error Overlay & Auto-Skip**: Configurable countdown (`Off` or `1s–10s`, default `3s`) with optional `Skip now`, `Stay here`, `Retry`, `Exit`.

---

## 7. 4-Step Controller, Strip Nav Modes & Smooth Scrolling
- **Step 0 (Fullscreen)**: `Left/Right` seamless zap, `CH+/CH-` zap all, `OK/Down` open Step 1, `Back` exit (or `restoreMultiViewFromZoom()` if zoomed from Multi-View).
- **Step 1 (Compact Icon-Only Bar)**: Channel title, category, live EPG progress on the left, plus uniform icon-only circular controls on the right: **Play/Pause**, direct **1 ↔ 2 Screen toggle**, **Audio Sync**, **Favorite**, **Hide**, and **Close** (plus Web-only Mute/Prev/Next/Reload/Browser Fullscreen icons where applicable).
- **Steps 2–4 (Quick Strips)**: Customizable (`Recent`, `Frequent`, `Favorites`, `Category`, `All`, or `Off` for Steps 3–4).
- **Left/Right Browse Mode (`playerStripNavMode`)**:
  - `"instant"` (**Way 1**, default): moving Left/Right auto-loads the highlighted channel.
  - `"confirm"` (**Way 2**): moves highlight freely; pressing `OK` loads the highlighted channel.
- **Smooth Left-Center Strip Scrolling**:
  - **Android (`DetailsAndPlayerScreens.kt`)**: Full deduplicated `activeStripChannels` passed directly to natively virtualized `LazyRow` (no `subList` slicing!) with `contentType = { _, _ -> "strip_card" }`. Auto-scroll `LaunchedEffect` keyed directly on `cursorStripIdx` targeting `(safeCursor - 2)` (left-center slot), smooth `animateScrollToItem` for short steps (`1..6`), instant `scrollToItem` for wraps/mode changes, plus Coil `memoryCacheKey`/`diskCacheKey`/`Precision.INEXACT`/`size(160, 90)`.
  - **Web (`WatchView.tsx`)**: Fixed-stride virtual track (`144px` tile + `10px` gap = `154px` stride with `paddingLeft`/`paddingRight` spacers inside inner `w-max` flex track) + cancelable 180ms `easeOutCubic` `requestAnimationFrame` glide toward `(cursorStripIdx - 2) * 154` using GPU-only `transition-transform`.

---

## 8. Dual-Screen Multi-View (`50/50`–`90/10`, Default `70/30`) Technical Spec
Full parity in **Main** and **Profile 2** across both **Android TV APK** and **Web Preview**:
- **Direct 1-Click Entry / Exit (No Sub-Panel)**: Single **Split-Screen / Single-Screen** icon button in Step 1 (`toggleDualScreenMode()`). No popup picker.
- **Customizable In-Place Split (`dualViewSplitPct`, clamped `50..90`, default `70`)**:
  - Both slot players stay mounted inside one persistent container keyed by slot index (`key(slotIdx)` in Compose `BoxWithConstraints`, `key={slotIdx}` in React `relative` container).
  - `focusedSlot == 0`: Left = `N%`, Right = `(100−N)%`. `focusedSlot == 1`: Left = `(100−N)%`, Right = `N%`.
  - Flipping `Left / Right` only repositions/resizes existing live players — **never unmounts, recreates, or re-buffers either stream**.
- **Spotless Video Tiles + Identical Floating Transparent 4-Step Menu**:
  - **Inside the 16:9 video frame**: NO `1`/`2` badge and NO `Audio` pill. Only a crisp focus border, a quiet top-left corner buffering spinner while loading, a quiet centered Pause icon when paused, and an isolated error/Retry overlay on failure.
  - **Directly beneath each video**: its own column displaying **Logo, Channel Name, Category (`· Audio` inline in accent color when active, `· Paused` when paused), Live EPG Show + Time Range, and Slim Progress Bar**.
  - When `downStep > 0`: Dual-Screen tiles stay full-height and per-column details temporarily hide (`showDetails = !menuOpen`) while the **exact same floating transparent `PlayerBottomOverlay` / scrim overlay** floats cleanly over the bottom edge identically to Single-Screen mode targeting `focusedSlot`.
- **Zero-Buffer `1 ↔ 2` Active Stream Handoff & Background-Stopped Passive Decoder**:
  - **1 → 2 (`enterMultiViewMode(2)` / `restoreMultiViewFromZoom()`)**: Detaches the running active `ExoPlayer` (Android) or `Hls` instance (Web) from Single-Screen (`playerView.player = null` / `hls.detachMedia()`), adopts it straight into Dual-Screen's target slot without calling `stop()`/`prepare()`/`loadSource()`, and starts ONLY the second passive channel.
  - **2 → 1 (`zoomIntoMultiTile(focusedSlot)` / `enterMultiViewMode(1)`)**: Saves `zoomReturnState` (pair + active slot), stops & releases **only the passive decoder**, detaches the Dual-Screen `PlayerView` / `hls` from the active tile, and hands the live `ExoPlayer` (unless audio-delay sink rebuild is needed) or `Hls` instance directly into Single-Screen's active slot — zero re-buffering on expand.
  - Pressing **`Back` / `Escape`** (or clicking the **2-Screen icon**) runs `restoreMultiViewFromZoom()`, handing off `currentChannel` seamlessly back to Dual-Screen (`a, b` → expand `a` → zap to `f` → Back → **`f, b`**, swapping if duplicate) and clearing `zoomReturnState`.
  - Pressing **`Back` / `Escape`** again from 2 screens exits the player cleanly.
- **Audio Focus & Per-Slot Pause**:
  - Only `focusedSlot` is unmuted (`volume = 1f`); the passive slot stays muted (`volume = 0f`).
  - `pausedSlots` (`[boolean, boolean]`) tracks pause independently per slot; pressing `OK` / `Enter` (Step 0) or `Space` (Web) or `MEDIA_PLAY_PAUSE` toggles pause on the active slot only.
- **Low-RAM Dual-Player Tuning**:
  - **Android (`MultiViewPlayer.kt`)**: Shared `DefaultHttpDataSource.Factory`, `DefaultRenderersFactory.setEnableDecoderFallback(true)`, `DefaultTrackSelector.setMaxVideoSize(1280, 720)`, `min/max/play/rebuffer = 3_000 / 8_000 / 1_000 / 2_500 ms`, `targetBufferBytes = 6 MB` per tile, `setPreferredAudioLanguages("bn", "en", "hi")`, `LocalLifecycleOwner` observer pauses on `ON_STOP` / resumes on `ON_START` respecting `isPaused`, `DisposableEffect` releases decoders on mode change/expand/exit.
  - **Web (`MultiViewGrid.tsx`)**: `hls.js` with `capLevelToPlayerSize: true`, `backBufferLength: 4`, `maxBufferLength: 10`, `maxMaxBufferLength: 16`.
- **Separate Persistent Slot Memory (capped to 2 IDs)**:
  - Android: `std_multiview_slots_json` / `inc_multiview_slots_json` (`.take(2)`, cleared in `clearIncognitoAll` & `deleteProfile2All`).
  - Web: `iptv_multiview_slots_v1` / `iptv_inc_multiview_slots_v1` (`.slice(0, 2)`, cleared in `clearIncognitoAll`).

---

## 9. 3-Phase Fast Boot & 500-Batch Scanner
- **Phase 1**: Load settings, favorites, history, playlists, and compact `homePreviewChannels` for instant Home render.
- **Phase 2**: Load full cached Standard catalog & imported file channels on a background thread.
- **Phase 3**: Lazily load Profile 2 data and enforce auto-delete timer (`7d`, `14d`, `30d`, `60d`, `90d`).
- **500-Batch Scanner (`PlaylistsIptvScreen`)**: Scans up to 500 channels per batch (prioritizing favorites/recents), with `Continue Next 500`, `Scan All`, `Rescan 500`, `Stop Scan`, per-playlist `On/Off`/`Scan 500`/`Edit`/`Delete`, inspector filters (`All`, `Non-working`, `Unscanned`, `Working`, `Hidden`), and duplicate cleanup preserving favorites and fastest streams.

---

## 10. 100% In-App Backup & Restore (Fixed Filename Overwrite)
Many Android TV boxes lack `com.android.documentsui`, so Backup & Restore runs **100% internally** with zero external file picker intents:
- **Manifest Permissions**: `READ_EXTERNAL_STORAGE` (`maxSdkVersion="32"`), `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="29"`), optional `MANAGE_EXTERNAL_STORAGE` for custom subfolders on Android 11–14.
- **Fixed Filename (`BackupStorage.kt`)**: Exports always write/overwrite **`iptv-data-backup.json`** (`FIXED_BACKUP_FILE_NAME`) in the selected folder (default: public **Downloads** via `MediaStore.Downloads` with `IS_PENDING`, surviving app uninstall).
- **Restore Discovery (`BackupFileChooserDialog`)**: Scans MediaStore Downloads/Documents, preferred folder, `IPTV-Backups` subfolders, connected USB drives, and private app storage; prioritizes `iptv-data-backup.json` first, followed by legacy dated `iptv-data-backup-*.json` files newest-first (25 MB read limit).
- **Modal Focus Trap (`BackupDialogs.kt`)**: Wrapped in Compose `Dialog` + `BackHandler` + `focusGroup()` so D-pad stays strictly inside the modal and `Back` dismisses only the dialog.
- **Backup JSON Schema (v3)**:
  - **Main Profile**: `playlists`, `channels` (up to 20,000, with `status`, `latencyMs`, `statusReason`, `lastCheckedAt`), `favorites`, `hidden`, `recentIds`, `watchCounts`, `channelSyncOffsets`, `lastScanAt`.
  - **Settings**: `selectedLanguages`, `disabledCategories`, `disabledBrandGroups`, `sidebarPinned`, `scanMode`, `scanIntervalDays`, `thumbnailSize`, `maxLatencyMs`, `playerStep2Mode`, `playerStep3Mode`, `playerStep4Mode`, `playerStripNavMode`, `playerControlsTimeoutSeconds`, `dualViewSplitPct`, `showRemoteHints`, `remoteHintsOpacity`, `showHomeFavorites`, `showHomeFrequent`, `showHomeRecent`, `showHomeCategories`, `customBrandRowsEnabled`, `errorSkipSeconds`, `showSkipNowButton`, `showStayHereButton`.
  - **Profile 2 (`profile2`)**: `enabled`, `name`, `autoDeleteDays`, `lastUsedAt`, `pinHash`, `playlists`, `channels` (up to 10,000), `favorites`, `hidden`, `recentIds`, `watchCounts`, `channelSyncOffsets`.

---

## 11. Complete Storage Keys

### Android DataStore (`PreferencesRepository.kt`)
- **Standard**: `std_playlists_json`, `std_favorites_json`, `std_recent_json`, `std_watch_counts_json`, `std_hidden_ids_json`, `std_file_channels_json`, `std_channel_sync_offsets_json`, `std_multiview_slots_json`, `std_selected_languages_json`, `std_selected_languages_configured_v1`, `std_selected_languages_sentinel_v2`
- **Display & Filters**: `thumbnail_size`, `max_latency_ms`, `show_home_favorites`, `show_home_frequent`, `show_home_recent`, `show_home_categories`, `custom_brand_rows_enabled`, `disabled_brand_groups_json`, `disabled_categories_json`, `sidebar_pinned_json`
- **Scanning**: `auto_scan_launch`, `scan_mode`, `scan_interval_days`, `last_scan_at`
- **Player**: `player_step2_mode`, `player_step3_mode`, `player_step4_mode`, `player_controls_timeout_sec`, `player_strip_nav_mode`, `dual_view_split_pct` (`50..90`, default `70`), `show_remote_hints` (default `true`), `remote_hints_opacity` (`10..100`, default `45`), `error_skip_seconds`, `show_skip_now_button`, `show_stay_here_button`
- **Profile 2 (Isolated)**: `profile2_enabled`, `profile2_name`, `profile2_autodelete_days`, `profile2_last_used_at`, `inc_pin_hash`, `inc_playlists_json`, `inc_favorites_json`, `inc_recent_json`, `inc_watch_counts_json`, `inc_hidden_ids_json`, `inc_file_channels_json`, `inc_channel_sync_offsets_json`, `inc_multiview_slots_json`
- **Backup Folder**: `backup_folder_id`, `backup_folder_path`, `backup_folder_label`

### Key Web Preview `localStorage` Keys (`src/hooks/useIptvStore.ts`)
- `iptv_player_strip_nav_mode_v1` (`"instant"` | `"confirm"`)
- `iptv_dual_view_split_pct_v1` (`50..90`, default `70`)
- `iptv_show_remote_hints_v1` (boolean, default `true`)
- `iptv_remote_hints_opacity_v1` (`10..100`, default `45`)
- `iptv_multiview_slots_v1` (Main Profile Multi-View slots)
- `iptv_inc_multiview_slots_v1` (Private Profile Multi-View slots, wiped in `clearIncognitoAll`)

---

## 12. Settings Tabs (4 Sections) & Diagnostics
1. **Filters & Sidebar**: Languages (default Bangla + Hindi), Categories ON/OFF, Sidebar pinned shortcuts, Restore Hidden Channels.
2. **Home & Display**: Thumbnail Size (`Small` 4/row, `Medium` 3/row, `Large` 2/row), Home shelf toggles, Custom Brand rows, Latency filter (`Any`, `≤800ms`, `≤400ms`, `≤200ms`).
3. **Player & Remote**: Step 2–4 Down-button modes, **Step 2–4 Left / Right mode** (`Auto-load on Left / Right` vs `Move highlight, OK to load`), **Dual-Screen split ratio** (`50%–90%` active via `-5%`, `-1%`, `+1%`, `+5%`, `Reset 70/30`), **Remote hints** (`Show`/`Hide`, default `On · 45%`, opacity chips `25%`/`50%`/`75%`/`100%`), overlay timeout (`5s–60s`), auto-skip delay (`Off`, `1s–10s`), `Skip now` / `Stay here` button toggles.
4. **Profile & Data**: Scan schedule (`First time`, `On launch`, `Every N days 1–365`), Profile 2 manager (name, PIN lock, auto-delete timer, delete), **In-App Backup & Restore** (`iptv-data-backup.json` save location, Main & Profile 2 counts, `Export Data`, `Choose Folder`, `Restore Backup`), **App Updates** (`AppUpdatesCard` / `TvAppUpdatesCard`), Refresh EPG, Reset Default 3 Playlists, **Crash Code & Diagnostics** (`HEALTHY` / `[CODE]` badge + `CrashReportDialog` viewer), About/Developer credit.
