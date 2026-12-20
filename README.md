# Lama by Its2Pawan

![Android APK](https://github.com/Its2Pawan/Lama/actions/workflows/android.yml/badge.svg)
![Tests](https://github.com/Its2Pawan/Lama/actions/workflows/test.yml/badge.svg)
![License](https://img.shields.io/badge/author-Its2Pawan-9B30FF)

<p align="center"><img src="logo.png" width="220" alt="Lama logo"></p>

A clean-room Minecraft: Java Edition launcher for Android. Landscape-first,
pure black AMOLED theme with violet accent, smooth Compose UI, customizable
controls, replay library, Theme Studio, custom Lama fonts.

Author and owner: **Its2Pawan**. Inspired by the open-source launcher
community; no code is reused from any existing launcher.

## Features
- Instances: version, loader, Java, renderer, RAM, JVM args (persisted)
- Mojang version manifest fetch with cache and offline fallback
- Local accounts + Microsoft device-code sign-in flow
- Drag-and-drop controls editor, JSON export/import
- Modrinth mod search
- Replay library, MediaProjection recording service, Render Studio presets
- Theme Studio: accent, background image + blur/dim, corner radius, presets,
  theme JSON export/import
- Custom fonts: Lama Pixel, Lama Display, Lama Body, Lama Mono
  (Settings > Theme Studio > Font, applies instantly, plus font import)
- Log viewer, credits and open-source licenses screens

## Honest status
The launcher UI and local features are working code. The native game runtime
(mobile OpenJDK, OpenGL translation renderer, LWJGL, bundled FFmpeg binaries)
is not compiled in this repository: import a runtime archive into
`files/runtimes/jre<major>` (Settings > Runtime shows health), and the launch
pipeline reports clearly when a runtime is missing instead of faking a launch.

## Build with GitHub Actions (easiest)
Push this repo to GitHub (see Termux steps below). The workflows in
`.github/workflows/` run automatically:
- `android.yml` builds debug + release APK, download from Actions > Artifacts
  (`lama-debug-apk`, `lama-release-apk`)
- `test.yml` runs unit tests + lint

## Build locally
Requirements: JDK 17, Android SDK 34, Gradle 8.9.

```
gradle :app:assembleDebug
gradle :app:testDebugUnitTest
```

## Push from Termux (phone)
1. Install Termux, then:
```
pkg update && pkg install git unzip
termux-setup-storage
```
2. Unzip and enter the project:
```
cd ~/storage/downloads
unzip lama-launcher.zip
cd lama-launcher
```
3. Create an empty repo named `Lama` on github.com first (no README), then:
```
git init
git config user.name "Its2Pawan"
git config user.email "your-github-email@example.com"
git add .
git commit -m "Lama by Its2Pawan - first commit"
git branch -M main
git remote add origin https://github.com/Its2Pawan/Lama.git
git push -u origin main
```
GitHub will ask for username + password: use a Personal Access Token
(github.com > Settings > Developer settings > Tokens) as the password,
never your account password in chat.
4. Open the repo > Actions tab: APK builds automatically. If any error
   comes, send the repo link / error log and it will be fixed.

## Screenshots
Add screenshots in `docs/screenshots/` and link them here.

## Credits
Lama by Its2Pawan. See CREDITS.md and LICENSES.md.
Minecraft is a trademark of Mojang AB; not affiliated with Mojang or
Microsoft. A legitimate Minecraft Java Edition account is required for
online play.

## Prepacked runtime (Pojav-style, 150MB+ APK)
Lama prepacks mobile OpenJDK 8/17/21, the GL4ES renderer and LWJGL into the
APK at build time, like PojavLauncher does - that is why Pojav APKs are
150-220MB while a UI-only build is ~4MB.

1. Get the upstream archives (see `scripts/fetch-runtime.sh` header for links).
2. In GitHub repo Settings > Secrets and variables > Actions > Variables, set
   `LAMA_JRE8_URL`, `LAMA_JRE17_URL`, `LAMA_JRE21_URL`, `LAMA_GL4ES_URL`,
   `LAMA_LWJGL_URL` (optional `*_SHA256` checks).
3. Push - the Android APK workflow downloads, verifies and packs them into
   `assets/components/` + `jniLibs/`. On first run, Settings > Runtime >
   Extract unpacks the JRE. Run the workflow manually with
   "require_prepack" to fail loudly if URLs are missing.
4. Minecraft versions themselves download in-app (Instances > Download)
   from Mojang with progress, resume and SHA-1 verification.

## Prepacked runtime (Pojav-style)
APK build prepacks OpenJDK 8 (26MB) + 17 (25MB) + 21 (27MB) arm64 from AngelAuraMC public releases by default (scripts/fetch-runtime.sh), so release APK grows from ~3.8MB to roughly 80-90MB. GL4ES/LWJGL have no verified stable prebuilt URL yet - set LAMA_GL4ES_URL/LAMA_LWJGL_URL variables. Workflow: copy docs/android-workflow.yml to .github/workflows/android.yml.
