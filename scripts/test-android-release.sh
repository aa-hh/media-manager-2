#!/usr/bin/env bash
# Tests that `scripts/android-tv.sh release` refuses, with exit 2 and before Gradle runs, when either release keystore
# variable is unset, so an unsigned APK can never come out of it, and that `release-unsigned` builds with neither set.
# Runs the real script against a stand-in SDK folder, a stand-in gradlew that records any call, and a stand-in FFmpeg
# decoder build with an empty decoder cache.
#
# Usage: scripts/test-android-release.sh

set -uo pipefail   # deliberately NOT -e: a case failing must not stop the rest

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

FAILURES=0
fail() { echo "FAIL: $1" >&2; FAILURES=$((FAILURES + 1)); }
ok()   { echo "  ok — $1"; }

repo="$TMP_DIR/repo"
mkdir -p "$repo/scripts" "$repo/android-tv" "$TMP_DIR/sdk/platforms/android-37"
cp "$SCRIPT_DIR/android-tv.sh" "$repo/scripts/android-tv.sh"
printf '#!/bin/sh\necho "$@" >> "%s/gradle-ran"\n' "$TMP_DIR" > "$repo/android-tv/gradlew"

# name, then the env for the run; every case expects exit 2, the refusal message and no Gradle call.
refuses() {
    local name=$1 got
    shift
    rm -f "$TMP_DIR/gradle-ran"
    env -u ANDROID_TV_KEYSTORE_PATH -u ANDROID_TV_KEYSTORE_PASSWORD ANDROID_HOME="$TMP_DIR/sdk" ANDROID_TV_LOCK="$TMP_DIR/lock" "$@" \
        sh "$repo/scripts/android-tv.sh" release > "$TMP_DIR/out" 2>&1
    got=$?
    if [ "$got" = 2 ] && grep -q 'release needs ANDROID_TV_KEYSTORE_PATH' "$TMP_DIR/out" && [ ! -f "$TMP_DIR/gradle-ran" ]; then
        ok "$name"
    else
        fail "$name: expected exit 2, the refusal and no Gradle call; got exit $got"; cat "$TMP_DIR/out" >&2
    fi
}

refuses "neither variable set refuses"
refuses "only the keystore path set refuses" ANDROID_TV_KEYSTORE_PATH=/tmp/release.p12
refuses "only the password set refuses" ANDROID_TV_KEYSTORE_PASSWORD=secret

# Turns red if release-unsigned gains a keystore check or stops calling assembleRelease.
mkdir -p "$repo/android-tv/ffmpeg" "$repo/android-tv/gradle" "$TMP_DIR/sdk/ndk/26.1.10909125" "$TMP_DIR/ffmpeg-cache"
printf '#!/bin/bash\ncd "$(dirname "$0")"\nmkdir -p out\necho aar > out/lib-decoder-ffmpeg-release.aar\n' > "$repo/android-tv/ffmpeg/build.sh"
echo 'media3 = "1.0.0"' > "$repo/android-tv/gradle/libs.versions.toml"
rm -f "$TMP_DIR/gradle-ran"
env -u ANDROID_TV_KEYSTORE_PATH -u ANDROID_TV_KEYSTORE_PASSWORD ANDROID_HOME="$TMP_DIR/sdk" ANDROID_TV_LOCK="$TMP_DIR/lock" \
    ANDROID_TV_FFMPEG_CACHE="$TMP_DIR/ffmpeg-cache" sh "$repo/scripts/android-tv.sh" release-unsigned > "$TMP_DIR/out" 2>&1
got=$?
if [ "$got" = 0 ] && grep -q assembleRelease "$TMP_DIR/gradle-ran" 2>/dev/null; then
    ok "release-unsigned builds with neither variable set"
else
    fail "release-unsigned: expected exit 0 and an assembleRelease call; got exit $got"; cat "$TMP_DIR/out" >&2
fi

[ "$FAILURES" -eq 0 ] || { echo "$FAILURES failure(s)" >&2; exit 1; }
