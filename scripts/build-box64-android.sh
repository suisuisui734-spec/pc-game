#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
WORK_DIR="${RUNNER_TEMP:-$ROOT_DIR/.runtime-build}/box64-android"
NDK_DIR="$WORK_DIR/android-ndk-r26b"
NDK_ZIP="$WORK_DIR/android-ndk-r26b-linux.zip"
NDK_URL="https://dl.google.com/android/repository/android-ndk-r26b-linux.zip"
BOX64_TAG="v0.3.0"
CMAKE_BIN="${CMAKE_BIN:-cmake}"

case "$WORK_DIR" in
  *'${'*)
    echo "WORK_DIR contains an unexpanded shell variable: $WORK_DIR" >&2
    exit 1
    ;;
esac

mkdir -p "$WORK_DIR" "$ROOT_DIR/app/src/main/assets/runtime/payload/arm64-v8a"
cd "$WORK_DIR"

if [[ ! -d "$NDK_DIR" ]]; then
  curl --fail --location --retry 3 "$NDK_URL" -o "$NDK_ZIP"
  unzip -q "$NDK_ZIP" -d "$WORK_DIR"
fi

if [[ ! -d box64/.git ]]; then
  git clone --depth 1 --branch "$BOX64_TAG" https://github.com/ptitSeb/box64.git
fi

if [[ ! -d termux-docker/.git ]]; then
  git clone https://github.com/termux/termux-docker.git
  git -C termux-docker checkout 148b93d989cbc572719e050135b3e13f115f2a8e~1
fi

sudo mkdir -p /system
sudo cp -a termux-docker/system/arm/. /system/
sudo chown -R "$(id -u):$(id -g)" /system
sudo chmod 755 -R /system

TOOLCHAIN="$NDK_DIR/toolchains/llvm/prebuilt/linux-x86_64/bin"
CC="$TOOLCHAIN/aarch64-linux-android31-clang"
CXX="$TOOLCHAIN/aarch64-linux-android31-clang++"

if [[ ! -x "$CC" || ! -x "$CXX" ]]; then
  echo "Android NDK compiler not found under $TOOLCHAIN" >&2
  exit 1
fi

cd "$WORK_DIR/box64"
rm -rf build-android
mkdir -p build-android
cd build-android

"$CMAKE_BIN" .. \
  -DCMAKE_BUILD_TYPE=Release \
  -DCMAKE_C_COMPILER="$CC" \
  -DCMAKE_CXX_COMPILER="$CXX" \
  -DANDROID=1 \
  -DARM_DYNAREC=ON \
  -DBAD_SIGNAL=ON

"$CMAKE_BIN" --build . --parallel "${BOX64_BUILD_JOBS:-2}"

BOX64_BIN="$(find . -type f -name box64 -perm -u+x -print -quit)"
if [[ -z "$BOX64_BIN" ]]; then
  echo "Box64 executable not found after build" >&2
  exit 1
fi

DEST="$ROOT_DIR/app/src/main/assets/runtime/payload/arm64-v8a/box64"
install -m 0755 "$BOX64_BIN" "$DEST"
file "$DEST"
sha256sum "$DEST" > "$ROOT_DIR/app/src/main/assets/runtime/payload/arm64-v8a/box64.sha256"
