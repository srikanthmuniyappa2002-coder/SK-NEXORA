#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_NDK_HOME:?set ANDROID_NDK_HOME to Android NDK r27c}"
: "${LLAMA:?set LLAMA to the full path of the extracted llama.cpp b7150 source tree}"
OUTDIR="${OUTDIR:-$PWD/../lib}"
for abi in arm64-v8a x86_64; do
  dest="${OBJECTS:-$PWD/build}/$abi"
  cmake -S . -B "$dest" -G Ninja -DCMAKE_BUILD_TYPE=Release -DLLAMA="$LLAMA" -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" -DANDROID_ABI="$abi" -DANDROID_PLATFORM=android-28 -DANDROID_STL=c++_static -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON
  cmake --build "$dest" --target nexora -j"${JOBS:-4}"
  mkdir -p "$OUTDIR/$abi"
  "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" --strip-unneeded "$dest/libnexora.so" -o "$OUTDIR/$abi/libnexora.so"
done
