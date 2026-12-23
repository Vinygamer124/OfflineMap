#!/usr/bin/env bash
# Fetches the CoMaps native core (pinned commit, with submodules) into ./core and lays the
# Offline Map Android project on top of it. Result: ./core/android is ready to build.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
URL="$(cat "$ROOT/UPSTREAM_URL")"
REF="$(cat "$ROOT/UPSTREAM_REF")"
CORE="$ROOT/core"

if [ ! -d "$CORE/.git" ]; then
  mkdir -p "$CORE"
  git -C "$CORE" init -q
  git -C "$CORE" remote add origin "$URL"
fi

echo ">> Fetching CoMaps core @ $REF"
if ! git -C "$CORE" fetch -q --depth 1 origin "$REF"; then
  echo ">> Direct fetch of the commit failed, fetching full history (slower)"
  git -C "$CORE" fetch -q --filter=blob:none origin
fi
git -C "$CORE" checkout -q -f "$REF"
git -C "$CORE" submodule sync -q
git -C "$CORE" submodule update --init --recursive --depth 1 --jobs 8

echo ">> Applying Offline Map project"
rm -rf "$CORE/android/app" "$CORE/android/jndcrash"
cp -r "$ROOT/android/app" "$CORE/android/app"
for f in settings.gradle.kts build.gradle.kts gradle.properties; do
  cp "$ROOT/android/$f" "$CORE/android/$f"
done
echo ">> Adding offline tile export (JNI)"
CPP="$CORE/android/sdk/src/main/cpp"
cp "$ROOT/native/OfflineTiles.cpp" "$CPP/app/organicmaps/sdk/OfflineTiles.cpp"
# checkout -f ở trên đã trả CMakeLists về bản gốc nên chạy lại không bị thêm hai lần.
printf '\ntarget_sources(${PROJECT_NAME} PRIVATE app/organicmaps/sdk/OfflineTiles.cpp)\n' >> "$CPP/CMakeLists.txt"
echo ">> Applying Apple-like map colors"
python3 "$ROOT/style/apple_style.py" "$CORE"
(cd "$CORE" && bash tools/unix/generate_drules.sh)

# Faster, smaller native build: the core is only built for the ABIs we pass with -P (see CI).
echo ">> Ready: $CORE/android"
