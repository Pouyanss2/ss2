#!/data/data/com.termux/files/usr/bin/bash
set -Eeuo pipefail

usage() {
  echo "Usage: bash tools/build-project.sh /path/to/configured-project.zip [output-directory]"
}

ZIP_PATH="${1:-}"
OUT_DIR="${2:-$PWD/SS2-APK-Output}"
if [[ -z "$ZIP_PATH" || ! -f "$ZIP_PATH" ]]; then
  usage
  echo "ERROR: ZIP project file not found."
  exit 2
fi

for tool in unzip find sed head; do
  command -v "$tool" >/dev/null 2>&1 || { echo "ERROR: required command missing: $tool"; exit 3; }
done

WORK_DIR="$(mktemp -d "${TMPDIR:-$HOME}/ss2-build.XXXXXX")"
cleanup() { rm -rf "$WORK_DIR"; }
trap cleanup EXIT

mkdir -p "$OUT_DIR"
OUT_DIR="$(cd "$OUT_DIR" && pwd)"
unzip -t "$ZIP_PATH" >/dev/null || { echo "ERROR: ZIP archive is damaged."; exit 4; }
unzip -q "$ZIP_PATH" -d "$WORK_DIR/project"

SETTINGS_FILE="$(find "$WORK_DIR/project" -type f \( -name settings.gradle -o -name settings.gradle.kts \) -print -quit)"
if [[ -n "$SETTINGS_FILE" ]]; then
  PROJECT_DIR="$(dirname "$SETTINGS_FILE")"
else
  PROJECT_DIR="$(find "$WORK_DIR/project" -type f \( -name build.gradle -o -name build.gradle.kts \) -print -quit | xargs -r dirname)"
fi
[[ -n "${PROJECT_DIR:-}" && -d "$PROJECT_DIR" ]] || { echo "ERROR: No Gradle project found inside ZIP."; exit 5; }

SDK_DIR="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
if [[ -d "$SDK_DIR" ]]; then
  export ANDROID_HOME="$SDK_DIR"
  export ANDROID_SDK_ROOT="$SDK_DIR"
  printf 'sdk.dir=%s\n' "$SDK_DIR" > "$PROJECT_DIR/local.properties"
else
  echo "ERROR: Android SDK directory not found. Set ANDROID_HOME to your installed SDK path."
  exit 6
fi

cd "$PROJECT_DIR"
if [[ -f ./gradlew ]]; then
  chmod +x ./gradlew || true
  ./gradlew --no-daemon assembleDebug
elif command -v gradle >/dev/null 2>&1; then
  gradle --no-daemon assembleDebug
else
  echo "ERROR: Gradle is unavailable. Install Gradle in Termux or include gradlew in the project ZIP."
  exit 7
fi

APK_PATH="$(find . -type f -path '*/build/outputs/apk/*/*.apk' -print | head -n 1)"
[[ -n "$APK_PATH" && -f "$APK_PATH" ]] || { echo "ERROR: Gradle finished but no APK was found under build/outputs/apk."; exit 8; }

APK_NAME="$(sed -n 's/^apkName=//p' .ss2-build-studio.properties 2>/dev/null | head -n 1 || true)"
APK_NAME="$(basename "${APK_NAME:-SS2-Built-App.apk}")"
[[ "$APK_NAME" == *.apk ]] || APK_NAME="${APK_NAME}.apk"
cp "$APK_PATH" "$OUT_DIR/$APK_NAME"
echo "SUCCESS: APK created at $OUT_DIR/$APK_NAME"
