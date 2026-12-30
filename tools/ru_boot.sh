#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
u=${UNITY_ANDROID:-/Applications/Unity/Hub/Editor/6000.5.1f1/PlaybackEngines/AndroidPlayer}
export PATH="$PWD/build/cmakepy/cmake/data/bin:$u/SDK/cmake/3.22.1/bin:$PATH"
sdk=build/mw-android/nativo/sdk
# PS_ONLY_RU=1 leaves out the English version of the game.
us=OFF
targets=ru_boot
if [ "${RU_APK:-OFF}" = ON ] && [ -z "${PS_ONLY_RU:-}" ]; then
  us=ON
  targets="ru_boot us_boot"
fi
if [ ! -e "$sdk/thirdparty/sdl3/CMakeLists.txt" ]; then
  rsync -a --ignore-existing --exclude=.git build/upstream/thirdparty/ "$sdk/thirdparty/"
fi
if grep -q "set(SDL_DUMMYAUDIO OFF CACHE" "$sdk/thirdparty/CMakeLists.txt"; then
  sed -i.bak "s/set(SDL_DUMMYAUDIO OFF CACHE/set(SDL_DUMMYAUDIO ON CACHE/" "$sdk/thirdparty/CMakeLists.txt"
fi
if [ "${RU_APK:-OFF}" = ON ]; then
  python3 tools/ru_renderer.py
  python3 tools/ru_sound.py
  test -f build/adreno/CMakeLists.txt
  if [ ! -e "$sdk/thirdparty/libadrenotools" ]; then
    ln -s "$PWD/build/adreno" "$sdk/thirdparty/libadrenotools"
  fi
fi
cmake -DRU_APK=${RU_APK:-OFF} -DPS_US=$us -S tests/boot -B build/boot -G Ninja -DCMAKE_TOOLCHAIN_FILE="$u/NDK/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-29 -DCMAKE_BUILD_TYPE=Release -DREXGLUE_ENABLE_TRACY=OFF -DREXGLUE_ENABLE_PERF_COUNTERS=OFF -DCMAKE_CXX_FLAGS_RELEASE="-O1 -DNDEBUG" -DCMAKE_C_FLAGS_RELEASE="-O1 -DNDEBUG"
ninja -C build/boot -j${JOBS:-6} $targets
