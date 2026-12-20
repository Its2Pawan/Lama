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

pack_jre() { # major url sha
  local major="$1"
  # Cache: already packed (e.g. previous local/CI run) -> skip download.
  if [ -s "$ASSETS/jre$major-arm64.zip" ] && [ "$(stat -c%s "$ASSETS/jre$major-arm64.zip" 2>/dev/null || echo 0)" -gt 1048576 ] && [ "${FORCE_PREPACK:-0}" != "1" ]; then
    echo "Lama prepack: jre$major already packed ($(du -h "$ASSETS/jre$major-arm64.zip" | cut -f1)) - cache hit, download skipped."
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

if [ -n "${LAMA_GL4ES_URL:-}" ] && fetch "gl4es" "${LAMA_GL4ES_URL}" "${LAMA_GL4ES_SHA256:-}"; then
  case "${LAMA_GL4ES_URL}" in
    *.so) cp "$WORK/gl4es.archive" app/src/main/jniLibs/arm64-v8a/libgl4es_114.so ;;
    *) rm -rf "$WORK/gl4es"; mkdir -p "$WORK/gl4es"
       unzip -q "$WORK/gl4es.archive" -d "$WORK/gl4es" 2>/dev/null || tar -xf "$WORK/gl4es.archive" -C "$WORK/gl4es"
       find "$WORK/gl4es" -name 'libgl4es*.so' -exec cp {} app/src/main/jniLibs/arm64-v8a/ \;
       find "$WORK/gl4es" -name 'libOSMesa*.so' -exec cp {} app/src/main/jniLibs/arm64-v8a/ \; || true ;;
  esac
  ls -la app/src/main/jniLibs/arm64-v8a/
fi

if [ -n "${LAMA_LWJGL_URL:-}" ] && fetch "lwjgl" "${LAMA_LWJGL_URL}" "${LAMA_LWJGL_SHA256:-}"; then
  cp "$WORK/lwjgl.archive" "$ASSETS/lwjgl.zip"
fi

[ -n "${LAMA_GL4ES_URL:-}" ] || STATUS="$STATUS \"gl4es\": \"missing\","
[ -n "${LAMA_LWJGL_URL:-}" ] || STATUS="$STATUS \"lwjgl\": \"missing\","
printf '{ "launcher": "Lama by Its2Pawan", %s, "note": "bundled = prepacked in APK at build time" }\n' \
  "${STATUS%,}" > "$ASSETS/components.json"
cat "$ASSETS/components.json"
echo "Lama prepack done. APK size will grow by the bundled components."
