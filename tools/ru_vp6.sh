#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
u=${UNITY_ANDROID:-/Applications/Unity/Hub/Editor/6000.5.1f1/PlaybackEngines/AndroidPlayer}
bin=$u/NDK/toolchains/llvm/prebuilt/darwin-x86_64/bin
export PATH="$bin:$PATH"
mkdir -p build/vp6
cd build/vp6
if [ ! -f ffbuild/config.mak ]; then
  rsync -a --exclude=.git --exclude=config.h ../upstream/thirdparty/FFmpeg/ ./
  ./configure --target-os=android --arch=aarch64 --enable-cross-compile --cc=aarch64-linux-android29-clang --ar=llvm-ar --nm=llvm-nm --strip=llvm-strip --ranlib=llvm-ranlib --disable-autodetect --disable-everything --disable-programs --disable-doc --disable-network --disable-avformat --disable-avdevice --disable-swresample --disable-swscale --disable-avfilter --enable-decoder=vp6 --enable-pic --disable-debug
fi
make -j6 libavcodec/libavcodec.a libavutil/libavutil.a
