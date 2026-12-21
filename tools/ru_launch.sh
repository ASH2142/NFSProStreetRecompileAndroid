#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
u=${UNITY_ANDROID:-/Applications/Unity/Hub/Editor/6000.5.1f1/PlaybackEngines/AndroidPlayer}
export PATH="$u/SDK/platform-tools:$PATH"
: "${ANDROID_SERIAL:?Select device}"
pkg=dev.ash.ruboot
seconds=${RU_DURATION:-120}
adb install --no-incremental -r build/ProStreetRU.apk
adb shell run-as "$pkg" mkdir -p files/game/NFS files/game/Movies files/update files/user files/cache files/shaders
put() {
  local bytes=$(wc -c <"$1" | tr -d ' ')
  if [ "$(adb shell run-as "$pkg" stat -c %s "files/$2" 2>/dev/null || true)" != "$bytes" ]; then
    adb shell -T run-as "$pkg" dd of="files/$2" bs=65536 <"$1"
  fi
  test "$(adb shell run-as "$pkg" stat -c %s "files/$2")" = "$bytes"
}
base=private/711A72AA
put "$base/game_root/default.xex" game/default.xex
for f in "$base"/update/* "$base"/game_root/{NFS,Movies}/*; do
  rel=${f#"$base"/}; put "$f" "${rel/game_root/game}"
done
put "$base/shaders/ru-compact.nfsp" shaders/nfsps_shaders.nfsp
adb shell run-as "$pkg" rm -f files/device.log
adb shell am start -S -n "$pkg/.Boot" --ei duration "$seconds"
for i in {1..30}; do
  pid=$(adb shell pidof "$pkg" || true)
  [ -z "$pid" ] || break
  sleep 0.1
done
test -n "$pid"
for ((i=1; i<=seconds*2; i++)); do
  sleep .5
  adb shell pidof "$pkg" >/dev/null || break
  if [ "$i" = 8 ] || [ "$i" = 14 ] || [ "$i" = 22 ] || [ "$i" = 50 ] || [ "$i" = 66 ] || [ "$i" = 106 ] || [ "$i" = 166 ]; then
    adb exec-out screencap -p >"private/rp5-$i.png"
  fi
done
adb shell run-as "$pkg" cat files/device.log >build/boot/device.log
adb logcat --pid="$pid" -d -t 8000 >build/boot/logcat.log
tail -5 build/boot/device.log
grep -q 'RU end of observation entered=1' build/boot/device.log
