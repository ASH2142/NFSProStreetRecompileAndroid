#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
u=${UNITY_ANDROID:-/Applications/Unity/Hub/Editor/6000.5.1f1/PlaybackEngines/AndroidPlayer}
export JAVA_HOME="$u/OpenJDK"
export PATH="$JAVA_HOME/bin:$u/SDK/build-tools/36.0.0:$u/SDK/platform-tools:$u/NDK/toolchains/llvm/prebuilt/darwin-x86_64/bin:$PATH"
jar="$u/SDK/platforms/android-34/android.jar"
case "${1:-}" in
  "") bash tools/ru_module.sh ;;
  --launcher-only|--personal) ;;
  *) exit 2 ;;
esac
stage=$(mktemp -d "$PWD/build/ru-package.XXXXXX")
trap 'rm -rf "$stage"' EXIT
cd "$stage"
mkdir -p classes lib/arm64-v8a
src=../../tests/boot
lib=lib/arm64-v8a
for so in ../mw-android/nativo/sdk/out/android-arm64/{librexruntime,libSDL3}.so; do
  llvm-strip -o "$lib/$(basename "$so")" "$so"
done
cp ../frame/lib/arm64-v8a/{libturnip,libfile_redirect_hook,libgsl_alloc_hook,libhook_impl,libmain_hook}.so "$lib/"
javac --release 11 -cp "$jar" -d classes "$src/Boot.java" "$src/CrashLog.java" "$src/TouchPad.java" "$src/TouchKeys.java" "$src/GameData.java" "$src/GameModule.java" "$src/DiscData.java" "$src/Settings.java" "$src/Drivers.java" "$src/Launcher.java" "$src/Edition.java" "$src/Stfs.java" "$src/Lang.java" ../ru-index/GameFiles.java ../mw-android/nativo/sdk/thirdparty/sdl3/android-project/app/src/main/java/org/libsdl/app/*.java
d8 --min-api 29 --lib "$jar" --output . classes/dev/ash/ruboot/*.class classes/org/libsdl/app/*.class
aapt2 compile --dir "$src/res" -o icons.zip
manifest="$src/AndroidManifest.xml"
if [ "${1:-}" = --personal ]; then
  for so in "$lib"/*hook*.so; do llvm-strip "$so"; done
  sed 's/package="dev.ash.prostreet.launcher"/package="dev.ash.prostreet.personal"/;s/android:label="ProStreet Launcher"/android:label="NFS ProStreet"/' "$manifest" >AndroidManifest.xml
  # Lab only: run-as access to debug.cfg and device.log. Never for a release key.
  if [ "${RU_DEBUGGABLE:-}" = 1 ]; then
    test -z "${RU_KEYSTORE:-}"
    sed -i.bak 's/<application /<application android:debuggable="true" /' AndroidManifest.xml
    grep -q 'android:debuggable="true"' AndroidManifest.xml
  fi
  manifest=AndroidManifest.xml
  cp ../../private/711A72AA/modules/libprostreet_ru.so "$lib/libru_boot.so"
  if [ -z "${PS_ONLY_RU:-}" ]; then
    cp ../../private/23801945/modules/libprostreet_us.so "$lib/libus_boot.so"
  fi
fi
aapt2 link icons.zip -I "$jar" --manifest "$manifest" -o raw.apk
mkdir -p assets/licenses
cp ../frame/assets/licenses/{adrenotools.txt,linkernsbypass.txt,turnip.json,volk.txt} assets/licenses/
cp ../mw-android/nativo/sdk/LICENSE assets/licenses/rexglue.txt
cp ../mw-android/nativo/sdk/thirdparty/sdl3/LICENSE.txt assets/licenses/sdl3.txt
deps=../mw-android/nativo/sdk/thirdparty
for dep in fmt spdlog xxHash utfcpp aes_128 o1heap; do
  cp "$deps/$dep/LICENSE" "assets/licenses/$dep.txt"
done
cp "$deps/libmspack/libmspack/COPYING.LIB" assets/licenses/libmspack.txt
cp "$deps/FFmpeg/COPYING.LGPLv2.1" assets/licenses/ffmpeg.txt
cp "$deps/FFmpeg/LICENSE.md" assets/licenses/ffmpeg.md
cp "$deps/vulkan-memory-allocator/LICENSE.txt" assets/licenses/vma.txt
cp "$deps/vulkan-headers/LICENSES/"{Apache-2.0,MIT}.txt assets/licenses/
cp ../mw-android/LICENSE assets/licenses/mw-gpl.txt
zip -q raw.apk assets/licenses/*
zip -q -0 raw.apk classes.dex "$lib"/*.so
if [ "${1:-}" = --personal ]; then
  cp ../../private/711A72AA/shaders/ru-compact.nfsp assets/mobile.nfsp
  if [ -z "${PS_ONLY_RU:-}" ]; then
    cp ../../private/23801945/shaders/us-compact.nfsp assets/mobile-us.nfsp
  fi
  zip -q -0 raw.apk assets/mobile*.nfsp
fi
zipalign -f 4 raw.apk aligned.apk
if [ -n "${RU_KEYSTORE:-}" ]; then
  apksigner sign --ks "$RU_KEYSTORE" --ks-pass "file:${RU_PASSWORD_FILE:?}" --out signed.apk aligned.apk
else
  apksigner sign --ks ../../private/lab-debug.jks --ks-pass pass:android --out signed.apk aligned.apk
fi
apksigner verify signed.apk
if [ "${1:-}" = --personal ]; then
  python3 ../../tools/ru_verify_apk.py signed.apk --integrated
  if [ -n "${RU_KEYSTORE:-}" ]; then
    mv signed.apk ../ProStreet-0.9.0-arm64.apk
  else
    mv signed.apk ../../private/ProStreetPersonal.apk
  fi
  exit 0
fi
python3 ../../tools/ru_verify_apk.py signed.apk
if [ -n "${RU_KEYSTORE:-}" ]; then
  mv signed.apk ../ProStreetRU-release.apk
else
  mv signed.apk ../ProStreetRU.apk
fi
