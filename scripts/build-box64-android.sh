#!/usr/bin/env bash
set -euo pipefail
ROOT_DIR="$(cd "$(dirname "\${BASH_SOURCE[0]}")/.." && pwd)"
WORK_DIR="\${RUNNER_TEMP:-$ROOT_DIR/.runtime-build}/box64-android"
NDK_ZIP="android-ndk-r26b-linux.zip"
NDK_URL="https://dl.google.com/android/repository/$NDK_ZIP"
BOX64_TAG="v0.3.0"
mkdir -p "$WORK_DIR" "$ROOT_DIR/app/src/main/assets/runtime/arm64-v8a"
cd "$WORK_DIR"
if [[ ! -d android-ndk-r26b ]]; then
  curl --fail --location --retry 3 "$NDK_URL" -o "$NDK_ZIP"
  unzip -q "$NDK_ZIP"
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
TOOLCHAIN="$WORK_DIR/android-ndk-r26b/toolchains/llvm/prebuilt/linux-x86_64/bin"
mkdir -p box64/build-android
cd box64/build-android
cmake .. -DCMAKE_BUILD_TYPE=Release -DCMAKE_C_COMPILER="$TOOLCHAIN/aarch64-linux-android31-clang" -DCMAKE_CXX_COMPILER="$TOOLCHAIN/aarch64-linux-android31-clang++" -DANDROID=1 -DARM_DYNAREC=ON -DBAD_SIGNAL=ON
cmake --build . --parallel 2
BOX64_BIN="$(find . -type f -name box64 -perm -u+x -print -quit)"
if [[ -z "$BOX64_BIN" ]]; then
  echo "Box64 executable not found after build" >&2
  exit 1
fi
DEST="$ROOT_DIR/app/src/main/assets/runtime/arm64-v8a/box64"
install -m 0755 "$BOX64_BIN" "$DEST"
file "$DEST"
sha256sum "$DEST" > "$ROOT_DIR/app/src/main/assets/runtime/arm64-v8a/box64.sha256"
