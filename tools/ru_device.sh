#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
u=${UNITY_ANDROID:-/Applications/Unity/Hub/Editor/6000.5.1f1/PlaybackEngines/AndroidPlayer}
export PATH="$u/SDK/platform-tools:$u/NDK/toolchains/llvm/prebuilt/darwin-x86_64/bin:$PATH"
: "${ANDROID_SERIAL:?Select RP5 via ANDROID_SERIAL}"
export ANDROID_SERIAL
out=build/boot
libs=build/mw-android/nativo/sdk/out/android-arm64
llvm-strip -o "$out/probe" "$out/ru_boot"
r=$(adb shell mktemp -d /data/local/tmp/nfspsru.XXXXXX | tr -d '\r')
[[ "$r" =~ ^/data/local/tmp/nfspsru\.[a-zA-Z0-9]+$ ]]
trap 'adb shell "rm -rf $r"' EXIT
adb shell "cd $r && mkdir game user cache"
adb push "$out/probe" "$libs/librexruntime.so" "$libs/libSDL3.so" "$r/"
adb push private/711A72AA/update "$r/"
if [ "${1:-}" = full ]; then
  adb push private/711A72AA/game_root/. "$r/game/"
else
  adb push private/711A72AA/game_root/default.xex "$r/game/"
  adb shell "mkdir $r/game/NFS"
  adb push private/711A72AA/game_root/NFS/{ZDIR,00GLOBAL,21SOUND}.BIN "$r/game/NFS/"
fi
video_env=""
if [ "${RU_VBLANK:-0}" = 1 ]; then video_env="RU_VBLANK=1"; fi
adb shell "cd $r && chmod 700 probe && export LD_LIBRARY_PATH=$r $video_env && echo pid=\$\$ && exec ./probe" >"$out/device.log" 2>&1 || status=$?
pid=$(sed -n 's/^pid=\([0-9]*\)$/\1/p' "$out/device.log" | head -1)
if [ -n "$pid" ]; then adb logcat --pid="$pid" -d -t 1500 >"$out/logcat.log"; fi
echo "RU process status ${status:-0}" >>"$out/device.log"
tail -15 "$out/device.log"
exit "${status:-0}"
