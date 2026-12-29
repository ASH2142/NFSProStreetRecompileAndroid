#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
export LC_ALL=C TZ=UTC SOURCE_DATE_EPOCH=1704067200
u=${UNITY_ANDROID:-/Applications/Unity/Hub/Editor/6000.5.1f1/PlaybackEngines/AndroidPlayer}
export JAVA_HOME="$u/OpenJDK"
export PATH="$JAVA_HOME/bin:$u/SDK/build-tools/36.0.0:$u/SDK/platform-tools:$u/NDK/toolchains/llvm/prebuilt/darwin-x86_64/bin:$PATH"
if [ ! -f build/vp6/libavcodec/libavcodec.a ]; then bash tools/ru_vp6.sh; fi
RU_APK=ON bash tools/ru_boot.sh
mkdir -p private/711A72AA/modules build/ru-index
llvm-strip -o private/711A72AA/modules/libprostreet_ru.so build/boot/libru_boot.so
if [ -z "${PS_ONLY_RU:-}" ]; then
  mkdir -p private/23801945/modules
  llvm-strip -o private/23801945/modules/libprostreet_us.so build/boot/libus_boot.so
fi
python3 tools/ru_data.py >build/ru-index/GameFiles.java.tmp
mv build/ru-index/GameFiles.java{.tmp,}
