#!/usr/bin/env bash
# Lama by Its2Pawan - prepack runtime components into the APK at build time.
#
# Downloads prebuilt open-source runtime binaries (mobile OpenJDK, GL4ES
# renderer, LWJGL) from upstream releases/CI artifacts and packs them into
# app/src/main/assets/components/ (JRE zips, extracted on first run) and
# app/src/main/jniLibs/<abi>/ (renderer .so files).
# No PojavLauncher code is copied; only public runtime binaries are used,
# credited in LICENSES.md / About screen.
#
# Configure download URLs as GitHub repo variables (Settings > Secrets and
# variables > Actions > Variables) or environment variables:
#   LAMA_JRE8_URL     mobile OpenJDK 8  archive (.tar.xz/.tar.gz/.zip), arm64
#   LAMA_JRE17_URL    mobile OpenJDK 17 archive, arm64
#   LAMA_JRE21_URL    mobile OpenJDK 21 archive, arm64
#   LAMA_GL4ES_URL    GL4ES renderer archive or direct libgl4es*.so URL
#   LAMA_LWJGL_URL    LWJGL archive (jars + natives)
# Optional SHA-256 checks: LAMA_JRE8_SHA256, LAMA_JRE17_SHA256,
#   LAMA_JRE21_SHA256, LAMA_GL4ES_SHA256, LAMA_LWJGL_SHA256
# Where to get them (upstream, open source):
#   OpenJDK mobile builds: PojavLauncherTeam/android-openjdk-build-multiarch
#     CI artifacts (jre8-pojav / jre17 / jre21 per-arch) or Amethyst-Android CI.
#     Use a nightly.link artifact URL or upload the archive to a Lama release
#     and point the variable at that asset for a stable URL.
#   GL4ES: PojavLauncherTeam/gl4es-114-extra (MIT) CI build.
#   LWJGL: LWJGL3 (BSD-3) release / PojavLauncherTeam/lwjgl3 CI build.
#
# Behaviour: runs automatically from Gradle (fetchRuntime task, wired to
# preBuild) on every assemble - no workflow edit needed. Cached zips are
# reused. If a URL is set but the download fails, the build FAILS loudly.
# If URLs are unset, a clear warning is printed and a lite APK is built
# (REQUIRE_PREPACK=1 makes unset URLs fail the build instead).
set -euo pipefail
cd "$(dirname "$0")/.."
ASSETS="app/src/main/assets/components"
mkdir -p "$ASSETS" app/src/main/jniLibs/arm64-v8a
WORK="$(mktemp -d)"; trap 'rm -rf "$WORK"' EXIT
STATUS=""

fetch() { # name url sha256
  local name="$1" url="$2" sha="${3:-}"
  if [ -z "$url" ]; then
    echo "::warning::Lama prepack: $name URL not set - component will NOT be in the APK."
    STATUS="$STATUS \"$name\": \"missing\","
    if [ "${REQUIRE_PREPACK:-0}" = "1" ]; then
      echo "::error::REQUIRE_PREPACK=1 but $name URL is empty. Set the repo variable and re-run."
      exit 1
    fi
    return 1
  fi
  echo "Lama prepack: downloading $name from $url"
  curl -fL --retry 5 --retry-all-errors --retry-delay 3 --connect-timeout 20 -o "$WORK/$name.archive" "$url" || {
    echo "::error::Lama prepack: download failed for $name ($url)"; exit 1; }
  if [ -n "$sha" ]; then echo "$sha  $WORK/$name.archive" | sha256sum -c -; fi
  STATUS="$STATUS \"$name\": \"bundled\","
}

# W^X fix (Boss log 1.3.4, Android 14): targetSdk 29+ cannot exec ANY
# file in a writable dir (filesDir AND codeCacheDir both error=13, and
# linker64 gets Permission denied too). The only executable location is
# nativeLibraryDir, where Android extracts jniLibs .so files. So each
# JRE's bin/java launcher is ALSO packed as liblama_java<major>.so in
# jniLibs (same trick class as other mobile launchers, own naming/code).
# The rest of the JRE (libjli/libjvm/classes) stays in the asset zip and
# is found via JAVA_HOME + LD_LIBRARY_PATH at runtime.
install_java_launcher() { # major zipfile
  local major="$1" zip="$2"
  local out="app/src/main/jniLibs/arm64-v8a/liblama_java$major.so"
  mkdir -p app/src/main/jniLibs/arm64-v8a
  if ! unzip -p "$zip" bin/java > "$out.tmp" 2>/dev/null || [ ! -s "$out.tmp" ]; then
    echo "::error::jre$major zip has no bin/java to pack as $out"; exit 1
  fi
  # Sanity: must be an ELF binary, not a script/error page.
  if [ "$(head -c 4 "$out.tmp" | od -An -tx1 | tr -d ' \n')" != "7f454c46" ]; then
    echo "::error::jre$major bin/java is not ELF - refusing to pack launcher"; exit 1
  fi
  mv "$out.tmp" "$out"; chmod 755 "$out"
  echo "Lama prepack: Java $major launcher -> $out ($(du -h "$out" | cut -f1), execs from nativeLibraryDir)"
}

pack_jre() { # major url sha
  local major="$1"
  # Cache: already packed (e.g. previous local/CI run) -> skip download.
  if [ -s "$ASSETS/jre$major-arm64.zip" ] && [ "$(stat -c%s "$ASSETS/jre$major-arm64.zip" 2>/dev/null || echo 0)" -gt 1048576 ] && [ "${FORCE_PREPACK:-0}" != "1" ]; then
    echo "Lama prepack: jre$major already packed ($(du -h "$ASSETS/jre$major-arm64.zip" | cut -f1)) - cache hit, download skipped."
    install_java_launcher "$major" "$ASSETS/jre$major-arm64.zip"
    STATUS="$STATUS \"jre$major\": \"bundled\","
    return 0
  fi
  fetch "jre$major" "$2" "${3:-}" || return 0
  rm -rf "$WORK/jre$major"; mkdir -p "$WORK/jre$major"
  case "$2" in
    *.zip) unzip -q "$WORK/jre$major.archive" -d "$WORK/jre$major" ;;
    *) tar -xf "$WORK/jre$major.archive" -C "$WORK/jre$major" ;;
  esac
  # Normalise: find the folder containing bin/java and zip its contents so
  # the app extractor can unzip straight into files/runtimes/jre<major>/.
  local root
  root="$(dirname "$(find "$WORK/jre$major" -path '*/bin/java' -type f | head -1)")"
  root="$(dirname "$root")"
  [ -n "$root" ] && [ -d "$root" ] || { echo "::error::jre$major archive has no bin/java"; exit 1; }
  (cd "$root" && zip -qr "$OLDPWD/$ASSETS/jre$major-arm64.zip" .)
  install_java_launcher "$major" "$ASSETS/jre$major-arm64.zip"
  echo "Lama prepack: packed $ASSETS/jre$major-arm64.zip ($(du -h "$ASSETS/jre$major-arm64.zip" | cut -f1))"
}

# Verified public defaults (2026-12-20, curl -I 200): AngelAuraMC
# angelauramc-openjdk-build releases, OpenJDK GPLv2+Classpath Exception.
# Override any of them with repo variables / env vars.
DEF_JRE8="https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases/download/download_jre8/jre8-android-arm64.tar.xz"
DEF_JRE17="https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases/download/download_jre17/jre17-android-arm64.tar.xz"
DEF_JRE21="https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases/download/download_jre21/jre21-android-arm64.tar.xz"
pack_jre 8  "${LAMA_JRE8_URL:-$DEF_JRE8}"  "${LAMA_JRE8_SHA256:-}"
pack_jre 17 "${LAMA_JRE17_URL:-$DEF_JRE17}" "${LAMA_JRE17_SHA256:-}"
pack_jre 21 "${LAMA_JRE21_URL:-$DEF_JRE21}" "${LAMA_JRE21_SHA256:-}"

# Native renderer + LWJGL: verified public prebuilt binaries from
# AngelAuraMC Amethyst-Android 1.1.7 release APK (LGPL-3.0 project;
# GL4ES MIT, LWJGL BSD-3, Mesa/OpenAL LGPL - credited in LICENSES.md).
# Only component binaries are extracted, no launcher code is copied.
DEF_NATIVE_APK="https://github.com/AngelAuraMC/Amethyst-Android/releases/download/1.1.7/Amethyst.apk"
if [ -s app/src/main/jniLibs/arm64-v8a/libng_gl4es.so ] && [ -s app/src/main/jniLibs/arm64-v8a/libpojavexec.so ] && [ -s "$ASSETS/lwjgl-natives.zip" ] && unzip -l "$ASSETS/lwjgl-natives.zip" 2>/dev/null | grep -q lwjgl-lwjglx && [ "${FORCE_PREPACK:-0}" != "1" ]; then
  echo "Lama prepack: GL4ES+LWJGL+pojavexec already packed - cache hit."
  STATUS="$STATUS \"gl4es\": \"bundled\", \"lwjgl\": \"bundled\", \"pojavexec\": \"bundled\","
else
  echo "Lama prepack: downloading native components (GL4ES/LWJGL/OpenAL/pojavexec)..."
  curl -fL --retry 5 --retry-all-errors --retry-delay 3 -o "$WORK/native.apk" "${LAMA_NATIVE_APK_URL:-$DEF_NATIVE_APK}"
  mkdir -p "$WORK/native" app/src/main/jniLibs/arm64-v8a
  (cd "$WORK/native" && unzip -q -o "$WORK/native.apk" \
    "lib/arm64-v8a/libng_gl4es.so" "lib/arm64-v8a/libmobileglues.so" \
    "lib/arm64-v8a/libopenal.so" "lib/arm64-v8a/libEGL_mesa.so" \
    "lib/arm64-v8a/libglapi.so" "lib/arm64-v8a/libglxshim.so" \
    "lib/arm64-v8a/libzink_dri.so" "lib/arm64-v8a/libspirv-cross-c-shared.so" \
    "lib/arm64-v8a/libc++_shared.so" "lib/arm64-v8a/libSDL2.so" \
    "lib/arm64-v8a/libpojavexec.so" "lib/arm64-v8a/libpojavexec_awt.so" \
    "assets/components/lwjgl-3.3.3-natives/arm64-v8a/*" \
    "assets/components/caciocavallo/*" "assets/components/caciocavallo17/*" \
    "assets/components/lwjgl3/3.3.3/*" "assets/components/methods_injector_agent/*" || true)
  cp "$WORK"/native/lib/arm64-v8a/*.so app/src/main/jniLibs/arm64-v8a/
  # lwjglx GLFW clinit does System.loadLibrary("pojavexec") (Boss log
  # 1.4.2: UnsatisfiedLinkError no pojavexec in java.library.path).
  # java.library.path already includes nativeLibraryDir, so the .so just
  # has to be in jniLibs. Fail loudly if the upstream APK drops it.
  if [ ! -s app/src/main/jniLibs/arm64-v8a/libpojavexec.so ]; then
    echo "::error::libpojavexec.so missing from native components APK - lwjglx GLFW will fail"; exit 1
  fi
  echo "Lama prepack: libpojavexec.so -> jniLibs ($(du -h app/src/main/jniLibs/arm64-v8a/libpojavexec.so | cut -f1))"
  # LWJGL natives + caciocavallo jars -> one zip the app extracts on launch
  (cd "$WORK/native/assets/components" && zip -qr "$OLDPWD/$ASSETS/lwjgl-natives.zip" .)
  ls -la app/src/main/jniLibs/arm64-v8a/ "$ASSETS/lwjgl-natives.zip"
  STATUS="$STATUS \"gl4es\": \"bundled\", \"lwjgl\": \"bundled\", \"pojavexec\": \"bundled\","
fi

printf '{ "launcher": "Lama by Its2Pawan", %s, "note": "bundled = prepacked in APK at build time" }\n' \
  "${STATUS%,}" > "$ASSETS/components.json"
cat "$ASSETS/components.json"
echo "Lama prepack done. APK size will grow by the bundled components."
