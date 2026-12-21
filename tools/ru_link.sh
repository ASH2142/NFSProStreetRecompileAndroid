#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
export LC_ALL=C TZ=UTC SOURCE_DATE_EPOCH=1704067200
u=${UNITY_ANDROID:-/Applications/Unity/Hub/Editor/6000.5.1f1/PlaybackEngines/AndroidPlayer}
bin=${ANDROID_NDK_HOME:-$u/NDK}/toolchains/llvm/prebuilt/darwin-x86_64/bin
out=build/ru-android
objects=()
for f in private/711A72AA/generated/ru/*.cpp; do
 obj="$out/$(basename "$f" .cpp).o"
 if [ ! -f "$obj" ] || [ "$f" -nt "$obj" ]; then echo "Missing or stale object: $obj" >&2; exit 1; fi
 objects+=("$obj")
done
"$bin/ld.lld" -r "${objects[@]}" -o "$out/ru-game.o"
"$bin/llvm-nm" -uC "$out/ru-game.o" >"$out/undefined.txt"
"$bin/aarch64-linux-android29-clang++" -static-libstdc++ -Wl,--gc-sections "$out/ru_leaf.o" "$out/nfspsru_recomp.0.o" -o build/ru-smoke
file "$out/ru-game.o" build/ru-smoke
wc -l "$out/undefined.txt"
