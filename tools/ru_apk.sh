#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
u=${UNITY_ANDROID:-/Applications/Unity/Hub/Editor/6000.5.1f1/PlaybackEngines/AndroidPlayer}
export JAVA_HOME="$u/OpenJDK"
export PATH="$JAVA_HOME/bin:$u/SDK/build-tools/36.0.0:$u/SDK/platform-tools:$u/NDK/toolchains/llvm/prebuilt/darwin-x86_64/bin:$PATH"
jar="$u/SDK/platforms/android-34/android.jar"
if [ ! -f build/vp6/libavcodec/libavcodec.a ]; then bash tools/ru_vp6.sh; fi
RU_APK=ON bash tools/ru_boot.sh
mkdir -p build/ru-apk/{classes,lib/arm64-v8a}
python3 tools/ru_data.py >build/ru-apk/GameFiles.java
cd build/ru-apk
src=../../tests/boot
lib=lib/arm64-v8a
for so in ../boot/libru_boot.so ../mw-android/nativo/sdk/out/android-arm64/{librexruntime,libSDL3}.so; do
  llvm-strip -o "$lib/$(basename "$so")" "$so"
done
cp ../frame/lib/arm64-v8a/{libturnip,libfile_redirect_hook,libgsl_alloc_hook,libhook_impl,libmain_hook}.so "$lib/"
javac --release 11 -cp "$jar" -d classes "$src/Boot.java" "$src/GameData.java" GameFiles.java ../mw-android/nativo/sdk/thirdparty/sdl3/android-project/app/src/main/java/org/libsdl/app/*.java
d8 --min-api 29 --lib "$jar" --output . classes/dev/ash/ruboot/*.class classes/org/libsdl/app/*.class
aapt2 link --debug-mode -I "$jar" --manifest "$src/AndroidManifest.xml" -o raw.apk
zip -q -0 raw.apk classes.dex "$lib"/*.so
zipalign -f 4 raw.apk aligned.apk
apksigner sign --ks ../../private/lab-debug.jks --ks-pass pass:android --out ../ProStreetRU.apk aligned.apk
apksigner verify ../ProStreetRU.apk
