# Licenses

Lama by Its2Pawan

- OpenJDK: GPLv2 with Classpath Exception. Source: https://openjdk.org
- FFmpeg: LGPL build only (no GPL components). Source offer: corresponding
  source is available from https://ffmpeg.org and from the author on request
  for the exact bundled build.
- LWJGL: BSD-3-Clause. Mesa 3D: MIT.
- Jetpack Compose, AndroidX, Kotlin, Coil: Apache-2.0.
- Lama application code: Copyright Its2Pawan.

- Fonts (all SIL Open Font License 1.1, renamed as OFL requires for
  modified versions; original copyright notices kept in font metadata):
  - Lama Pixel: derived from Press Start 2P (Copyright 2012 The Press
    Start 2P Project Authors), OFL 1.1.
  - Lama Display, Lama Body, Lama Mono: derived from Noto Sans Display,
    Noto Sans and Noto Sans Mono (Copyright Google / Noto Project
    Authors), OFL 1.1. Full OFL text: https://openfontlicense.org
- Lama logo: artwork provided by Its2Pawan.

## Prepacked runtime components (build-time, scripts/fetch-runtime.sh)
- Mobile OpenJDK 8/17/21 builds: PojavLauncherTeam/android-openjdk-build-multiarch
  (GPLv2 with Classpath Exception). No PojavLauncher application code is used.
- GL4ES renderer: PojavLauncherTeam/gl4es-114-extra (MIT).
- LWJGL3 (BSD-3-Clause), Mesa 3D (MIT).
- Minecraft version files are downloaded at runtime from Mojang's official
  piston-meta servers and SHA-1 verified; they are not redistributed in the APK.

## Prepacked runtime
- OpenJDK 8/17/21 mobile builds: AngelAuraMC/angelauramc-openjdk-build releases (GPLv2 + Classpath Exception), downloaded at build time by scripts/fetch-runtime.sh and packed into APK assets. No PojavLauncher/Amethyst launcher code is copied.
- GL4ES (MIT, PojavLauncherTeam/gl4es-114-extra) and LWJGL3 (BSD-3): no stable public prebuilt release URL verified; configurable via LAMA_GL4ES_URL / LAMA_LWJGL_URL repo variables.
- libpojavexec.so / libpojavexec_awt.so: prebuilt component binaries extracted at build time from the AngelAuraMC Amethyst-Android 1.1.7 release APK (LGPL-3.0 project, PojavLauncherTeam/AngelAuraMC). Required by the lwjglx LWJGL2-compatibility GLFW layer. Component binary only; no PojavLauncher/Amethyst launcher code is copied into Lama.
