# IPTV — Smart Android TV App

Live static preview & APK download page: **https://sironybd.github.io/iptv/**  
Direct APK release link (built by GitHub Actions): **https://github.com/sironybd/iptv/releases/download/latest/IPTV-AndroidTV.apk**  
Remix / AI rebuild guide (Easy non-tech + Full technical): **[`rimix this app with ai.md`](./rimix%20this%20app%20with%20ai.md)**

## Highlights
- **Smart 4-Step Remote Controller**: Press **Down** or **OK** while watching for uniform circular icon buttons in Step 1 — **Play/Pause**, **Dual-Screen**, **Audio Sync** (`Auto Sync`, `-100ms`, `Reset 0ms`, `+100ms`, saved per channel), **Resolution logo icon** (`Auto` 720p→1080p, `480p`, `720p`, `1080p`), optional **`S1/N` Server Switcher**, **Favorite**, **Hide**, and **Close** — plus customizable quick channel strips in Steps 2–4.
- **Max-5 Verified Running Multi-Server Failover**: Automatically merges up to **5 distinct running mirrors** per channel name across active playlists (excluding offline/unscanned streams and deduplicating identical URLs, sorted fastest-first) with configurable **1s–10s Server Wait Timeout** and manual `S1/N` switching.
- **10-Second Sequential Zap Cursor & Automatic Failover**: Pressing **Left / Right** quickly steps cleanly (`A → B → C`) using a 10-second zap cursor even if intermediate channels are still loading or offline. If all running servers for a channel fail or stall repeatedly, the player skips directly to the next working channel with **no interrupting Retry popup**.
- **Global Buffer & Network Profiles + Balanced Audio Leveling**: Pick **Fast** (`900ms / 12s`), **Balanced** (`1200ms / 18s`), **Smooth** (`2000ms / 30s`), or **Custom** (`800ms–4000ms` start buffer, **`8s–40s` max buffer** with no fixed 14/18 MB RAM cap) plus **Auto-expand on stalls** and **Balanced TV Auto Audio Leveling** (default On) in **Settings → Player & Remote**.
- **Smooth Left-Center Strip Scrolling & Two Browse Modes**: Switch between **Way 1 (Auto-load on Left/Right)** and **Way 2 (Move highlight, press OK to load)** in **Settings → Player & Remote**. Channels glide smoothly around the left-center slot.
- **Dual-Screen Multi-View (Customizable `50/50`–`90/10` Split, Default `70/30`)** in both **Main** and **Private** profiles:
  - Clean **spotless video tiles** — no `1` / `2` numbers or `Audio` badges blocking the picture.
  - Each screen displays its own full details **directly below its video**: channel logo, name, category (inline `· Audio` on the active screen, `· Paused` when paused), live show, and progress bar — no duplicate roster list.
  - **Active stays big on its own side**: Left active = `N% / (100-N)%`, Right active = `(100-N)% / N%` (default `70/30`, customizable from **`50%` to `90%`** in `1%` steps via `-5%`, `-1%`, `+1%`, `+5%`, and `Reset 70/30` in **Settings → Player & Remote**). Pressing **Left / Right** flips sizes and switches live audio **with zero buffering**.
  - **Short `OK` toggles Play / Pause** on the active screen (with a quiet centered pause icon on the paused frame).
  - **Down** opens the **exact same floating transparent 4-step menu** over the bottom of the screen as single-screen mode (Play/Pause, direct 1↔2 Screen toggle, Audio Sync, Resolution, Favorite, Hide, Exit).
  - **Global Remote Hints Control**: Show or hide remote button hints across the player, Dual-Screen bar, channel strips, and audio sync panel, with adjustable opacity (default **On at 45%**; `25%`, `50%`, `75%`, `100%` chips in **Settings → Player & Remote**).
  - Click the **1-Screen icon** to expand full screen with **zero re-buffering on your active channel** while **stopping the other channel in the background** (saving RAM). Press **Back** (or click **2-Screen** again) to return seamlessly keeping any new channel you switched to (`a, b` → expand `a` → switch to `f` → Back → **`f, b`**); press **Back** again to exit the player.
  - Separate saved screen pairs for Main and Private profiles, tuned for 2 GB TV boxes (`720p` / `6 MB` per Dual-Screen tile).
- **Seamless Channel Switching & Clean Buffering**: Preloads the next channel in the background before switching (zero black flash). Same-channel buffering shows a quiet top-left spinner (no arrow), while switching shows the next channel logo inside a spinning ring.
- **Private Profile (Profile 2)**: Optional separate PIN-locked workspace with its own playlists, favorites, history, Multi-View slots, and optional auto-delete timer.
- **100% In-App Backup & Restore**: Saves to a fixed **`iptv-data-backup.json`** file in public **Downloads** (overwrites the previous backup to save space) without needing an external file manager app. Restore still detects older dated `iptv-data-backup-*.json` files and USB drives.
- **In-App Updates**: Check, download, and install newer APK builds directly inside **Settings → Profile & Data** using consistent `com.sirony.iptv` signing so updates install cleanly in place.
- **Google TV-Style Web Preview**: Interactive browser preview in `/src/` mirroring the TV layout, circular Step 1 controls, Multi-View grid, Backup dialogs, and App Updates card.

## GitHub Pages Setup (One-Time Setting)
1. Open **Settings → Pages** in `sironybd/iptv`.
2. Under **Build and deployment**, set **Source** to **Deploy from a branch** → Branch: **`main`** → Folder: **`/docs`** (or set Source to **GitHub Actions** to use `.github/workflows/deploy-pages.yml`).
3. Save and wait ~30–60 seconds — `https://sironybd.github.io/iptv/` will load the static preview & APK download page.

## Automated Android TV APK Build
The full Kotlin + Jetpack Compose for TV + Media3 ExoPlayer Android Studio project lives inside **`/android/`** (`applicationId = "com.sirony.iptv"`).  
Every push to `main` triggers **`.github/workflows/build-apk.yml`**, which builds a release-signed **`IPTV-AndroidTV.apk`** (using the fixed PKCS#12 keystore `android/app/iptv-release.p12` so future updates install smoothly over old builds), increments the version code, and publishes both **`IPTV-AndroidTV.apk`** and **`version.json`** to **Releases (`latest`)** and workflow **Artifacts**.

## Backup & Restore Tip
Use **Settings → Profile & Data → Export Data** anytime to save **`iptv-data-backup.json`** in your TV's public **Downloads** folder (or a chosen USB/custom folder). Backups survive app uninstalls. If you ever switch devices or reinstall manually, just open **Restore Backup** to pick **`iptv-data-backup.json`** (or any older dated backup file).

## Install on Xiaomi TV Box / Google TV
```bash
adb connect <TV_BOX_IP>:5555
adb install -r IPTV-AndroidTV.apk
```
Or download `IPTV-AndroidTV.apk` from the static page and install it from USB / Send Files to TV. After installing once, future updates can be installed directly inside the app under **Settings → Profile & Data → App Updates**.
