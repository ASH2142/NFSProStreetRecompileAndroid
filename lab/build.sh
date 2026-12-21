#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
u=${UNITY_ANDROID:-/Applications/Unity/Hub/Editor/6000.5.1f1/PlaybackEngines/AndroidPlayer}
n=${ANDROID_NDK_HOME:-$u/NDK}
sdk=${ANDROID_HOME:-$u/SDK}
export JAVA_HOME=${JAVA_HOME:-$u/OpenJDK}
export PATH="$JAVA_HOME/bin:$sdk/build-tools/36.0.0:$PATH"
jar="$sdk/platforms/android-34/android.jar"
target=lab
source=../../lab
apk=Horizon
if [ "${FRAME:-0}" = 1 ]; then
 target=frame
 source=../../src/android
 apk=ProStreetFrame
fi
mkdir -p build/$target/{classes,lib/arm64-v8a} private
cd build/$target
for stage in vert frag; do
 input=../../lab/sky.$stage
 if [ "$target" = frame ] && [ "$stage" = vert ]; then input=$source/frame.vert; fi
 "$n/shader-tools/darwin-x86_64/glslc" -O --target-env=vulkan1.1 "$input" -o "$stage.spv"
 xxd -i "$stage.spv" | sed 's/^unsigned char/alignas(4) static const unsigned char/' > "$stage.inc"
done
"$n/shader-tools/darwin-x86_64/glslc" -O --target-env=vulkan1.1 ../../lab/empty.frag -o empty.spv
xxd -i empty.spv | sed 's/^unsigned char/alignas(4) static const unsigned char/' > empty.inc
if [ "$target" = frame ]; then
 for stage in vert frag; do
  "$n/shader-tools/darwin-x86_64/glslc" -O --target-env=vulkan1.2 "$source/car.$stage" -o "car_$stage.spv"
  "$n/shader-tools/darwin-x86_64/spirv-val" --target-env vulkan1.2 "car_$stage.spv"
  xxd -i "car_$stage.spv" | sed 's/^unsigned char/alignas(4) static const unsigned char/' > "car_$stage.inc"
 done
fi
TARGET=$target bash ../../lab/deps.sh
export PATH="$sdk/cmake/3.22.1/bin:$PATH"
cmake -S ../../lab -B native -DFRAME=${FRAME:-0} -G Ninja -DCMAKE_TOOLCHAIN_FILE="$n/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-29 -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON -DCMAKE_BUILD_TYPE=Release
cmake --build native
javac --release 11 -cp "$jar" -d classes $source/*.java
d8 --min-api 29 --lib "$jar" --output . classes/dev/ash/rp5lab/*.class
opts=()
if [ "${LAB_PROBE:-0}" = 1 ]; then opts+=(--debug-mode); fi
aapt2 link ${opts[@]+"${opts[@]}"} -I "$jar" --manifest $source/AndroidManifest.xml -o raw.apk
mkdir -p assets/licenses
cp ../adreno/LICENSE assets/licenses/adrenotools.txt
cp ../adreno/lib/linkernsbypass/LICENSE assets/licenses/linkernsbypass.txt
cp ../volk/LICENSE.md assets/licenses/volk.txt
unzip -p ../turnip.zip meta.json > assets/licenses/turnip.json
zip -q raw.apk classes.dex lib/arm64-v8a/*.so assets/licenses/*
zipalign -f 4 raw.apk aligned.apk
key=../../private/lab-debug.jks
if [ ! -e "$key" ]; then
 keytool -genkeypair -keystore "$key" -alias lab -keyalg RSA -validity 3650 -storepass android -keypass android -dname CN=RP5Lab
fi
apksigner sign --ks "$key" --ks-pass pass:android --out ../$apk.apk aligned.apk
apksigner verify ../$apk.apk
