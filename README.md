# IPTV — Smart Android TV App

Live static preview & APK download page: **https://sironybd.github.io/iptv/**  
Direct APK release link (built by GitHub Actions): **https://github.com/sironybd/iptv/releases/download/latest/IPTV-AndroidTV.apk**  
Remix / AI rebuild guide (Easy non-tech + Full technical): **[`rimix this app with ai.md`](./rimix%20this%20app%20with%20ai.md)**

## Highlights
- **Smart 4-Step Remote Controller**: Press **Down** or **OK** while watching for Play/Pause, per-channel Audio Sync, Favorite, Hide, and **Multi-View** (Step 1), plus customizable quick channel strips in Steps 2–4.
- **Smooth Left-Center Strip Scrolling & Two Browse Modes**: Switch between **Way 1 (Auto-load on Left/Right)** and **Way 2 (Move highlight, press OK to load)** in **Settings → Player & Remote**. Channels glide smoothly around the left-center slot.
- **Dual-Screen Multi-View (1 Screen & 2 Screens)** in both **Main** and **Private** profiles:
  - Clean **spotless video tiles** — no `1` / `2` numbers or `Audio` badges blocking the picture.
  - Each screen displays its own full details **directly below its video**: channel logo, name, category (with inline `· Audio` on the active screen), live show, and progress bar — no duplicate roster list.
  - **Short `OK`** toggles **zero-buffer Spotlight** (`~72%` active left / `~28%` passive right) with **no reload or buffering** because both live players stay mounted continuously.
  - **`Hold OK`** (or **double-click** in the Web Preview) opens true single-channel **Full Screen**; press **Back** to return keeping the channel you switched to (e.g., watching `a, b` → zoom `a` → switch to `f` → Back → **`f, b`**).
  - **Left / Right** switches the active screen & audio · **Down** opens the 4-step menu in the fixed lower zone without moving or shrinking the videos.
  - Separate saved screen pairs for Main and Private profiles, tuned for 2 GB TV boxes (`720p` / `6 MB` buffer per stream).
- **Seamless Channel Switching & Clean Buffering**: Preloads the next channel in the background before switching (zero black flash) with a light **6s/18s** buffer profile. Same-channel buffering shows a quiet top-left spinner (no arrow), while switching shows the next channel logo inside a spinning ring.
- **Private Profile (Profile 2)**: Optional separate PIN-locked workspace with its own playlists, favorites, history, Multi-View slots, and optional auto-delete timer.
- **100% In-App Backup & Restore**: Saves to a fixed **`iptv-data-backup.json`** file in public **Downloads** (overwrites the previous backup to save space) without needing an external file manager app. Restore still detects older dated `iptv-data-backup-*.json` files and USB drives.
- **In-App Updates**: Check, download, and install newer APK builds directly inside **Settings → Profile & Data** using consistent `com.sirony.iptv` signing so updates install cleanly in place.
- **Google TV-Style Web Preview**: Interactive browser preview in `/src/` mirroring the TV layout, stadium-pill controls, Multi-View grid, Backup dialogs, and App Updates card.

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
