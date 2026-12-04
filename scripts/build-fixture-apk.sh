#!/usr/bin/env bash
set -euo pipefail
if [[ $# -ne 4 ]]; then
  echo "usage: $0 VERSION_CODE VERSION_NAME KEYSTORE OUTPUT_APK" >&2
  exit 2
fi
root="$(cd -- "$(dirname -- "$0")/.." && pwd)"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$(sed -n 's/^sdk.dir=//p' "$root/local.properties" 2>/dev/null)}}"
if [[ -z "$sdk" || ! -d "$sdk" ]]; then
  echo "Android SDK not found. Set ANDROID_HOME or create local.properties." >&2
  exit 1
fi
build_tools="$(python3 - "$sdk/build-tools" <<'PY'
import pathlib, re, sys
root = pathlib.Path(sys.argv[1])
versions = [p for p in root.iterdir() if p.is_dir()] if root.is_dir() else []
if not versions:
    raise SystemExit(f"No Android build-tools installed under {root}")
print(max(versions, key=lambda p: tuple(int(x) for x in re.findall(r"\d+", p.name))))
PY
)"
android_jar="$sdk/platforms/android-36/android.jar"
if [[ ! -f "$android_jar" ]]; then
  echo "Android platform 36 is required at $android_jar" >&2
  exit 1
fi
for tool in javac zip; do
  command -v "$tool" >/dev/null || { echo "Install $tool first." >&2; exit 1; }
done
version_code="$1"
version_name="$2"
keystore="$3"
output="$4"
[[ "$version_code" =~ ^[1-9][0-9]*$ ]] || { echo "VERSION_CODE must be a positive integer" >&2; exit 2; }
work="$(mktemp -d)"
trap 'rm -rf -- "$work"' EXIT
mkdir -p "$work/classes" "$work/dex" "$work/res" "$work/manifest"
"$build_tools/aapt2" compile --dir "$root/fixture/src/main/res" -o "$work/res/resources.zip"
sed 's#<manifest xmlns:android="http://schemas.android.com/apk/res/android">#<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.agentshelf.fixture">#' \
  "$root/fixture/src/main/AndroidManifest.xml" > "$work/manifest/AndroidManifest.xml"
"$build_tools/aapt2" link \
  -I "$android_jar" \
  --manifest "$work/manifest/AndroidManifest.xml" \
  --min-sdk-version 26 --target-sdk-version 36 \
  --version-code "$version_code" --version-name "$version_name" \
  -o "$work/unsigned.apk" "$work/res/resources.zip"
java_sources=()
while IFS= read -r -d '' source; do java_sources+=("$source"); done < <(
  find "$root/fixture/src/main/java" -name '*.java' -print0
)
class_files=()
javac -source 17 -target 17 -cp "$android_jar" -d "$work/classes" "${java_sources[@]}"
while IFS= read -r -d '' compiled; do class_files+=("$compiled"); done < <(
  find "$work/classes" -name '*.class' -print0
)
"$build_tools/d8" --lib "$android_jar" --min-api 26 --output "$work/dex" "${class_files[@]}"
cp "$work/unsigned.apk" "$work/unaligned.apk"
(cd "$work/dex" && zip -q "$work/unaligned.apk" classes.dex)
"$build_tools/zipalign" -f 4 "$work/unaligned.apk" "$work/aligned.apk"
mkdir -p "$(dirname -- "$output")"
"$build_tools/apksigner" sign \
  --ks "$keystore" --ks-pass pass:agentshelf-local-fixture \
  --key-pass pass:agentshelf-local-fixture --ks-key-alias fixture \
  --out "$output" "$work/aligned.apk"
"$build_tools/apksigner" verify --verbose "$output"
