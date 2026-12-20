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

## Prepacked runtime (Pojav-style) - automatic, no workflow edit
Every `assemble` build runs the Gradle `fetchRuntime` task (wired to
`preBuild`) BEFORE packaging, so even the existing GitHub workflow produces
a prepacked APK - nothing to paste or configure. It downloads mobile
OpenJDK 8/17/21 arm64 from AngelAuraMC public releases (verified URLs in
`scripts/fetch-runtime.sh`, GPLv2+Classpath Exception, credited in
LICENSES.md), packs them into `assets/components/jre<major>-arm64.zip`
(39+44+47 MB), and the APK grows from ~4 MB lite to roughly 130-140 MB,
like Pojav. Downloads retry (curl x5, task x2), are cached (existing zips
are reused), and a failed download fails the build loudly instead of
shipping a lite APK. Offline UI-only build: `-PlamaSkipPrepack=true`.
On first launch the prepacked Java 8/17/21 unpacks automatically (progress on the Play screen) - no manual step.
Pressing PLAY opens a full launch progress screen (Pojav-style): steps
checklist (Java, version verify, libraries, assets, natives/renderer, JVM
start), animated % progress bar, live log tail and a Cancel button. Real
pipeline stages run where possible; the native game bridge status is
reported honestly in the log instead of faking a launch.
GL4ES/LWJGL have no verified stable prebuilt URL yet - optional
`LAMA_GL4ES_URL` / `LAMA_LWJGL_URL` env vars pack them when set.
Minecraft versions download in-app (Instances > Download) from Mojang
with progress, resume and SHA-1 verification.


Native components (GL4ES, LWJGL natives, Mesa, OpenAL, caciocavallo) are prebuilt open-source binaries from AngelAuraMC Amethyst-Android 1.1.7 (LGPL-3.0), GL4ES (MIT), LWJGL (BSD-3-Clause). Source: github.com/AngelAuraMC/Amethyst-Android, github.com/ptitSeb/gl4es, github.com/LWJGL/lwjgl3. No Pojav/Amethyst launcher code is copied in Lama.

## Signed release APK (always)
The release APK (`Lama-by-Its2Pawan-release.apk` in Actions artifacts)
is always signed and directly installable - never unsigned. By default it
is signed with the Android debug key (fine for direct install/sharing).
For your own permanent key, set GitHub Actions secrets
`LAMA_KEYSTORE_PATH` (path to keystore file in the runner),
`LAMA_KEYSTORE_PASSWORD`, `LAMA_KEY_ALIAS`, `LAMA_KEY_PASSWORD` and the
build will sign with that key instead. Use a private keystore before any
Play Store upload, and keep it backed up - updates must use the same key.
