#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
source tools/edition.sh
export LC_ALL=C TZ=UTC SOURCE_DATE_EPOCH=1704067200
u=${UNITY_ANDROID:-/Applications/Unity/Hub/Editor/6000.5.1f1/PlaybackEngines/AndroidPlayer}
ndk=${ANDROID_NDK_HOME:-$u/NDK}
bin=$ndk/toolchains/llvm/prebuilt/darwin-x86_64/bin
cxx=$bin/aarch64-linux-android29-clang++
sdk=${REX_HEADERS:-build/rex/mac-arm64/include}
g=$generated
out=$objects_dir
export out
mkdir -p "$out"/include/rex/{string,chrono}
# Use the SDK's portable libc++ branches for NDK r27. Preserve SDK files.
sed 's/^#if REX_PLATFORM_MAC$/#if REX_PLATFORM_MAC || defined(__ANDROID__)/' "$sdk/rex/string/numeric.h" >"$out/include/rex/string/numeric.h"
sed 's/^#ifdef __APPLE__$/#if defined(__APPLE__) || defined(__ANDROID__)/' "$sdk/rex/chrono/chrono.h" >"$out/include/rex/chrono/chrono.h"
python3 tools/check_registration.py "$g"
flags=(-ffile-prefix-map="$PWD"=. -std=c++23 -DSPDLOG_FMT_EXTERNAL -I"$out/include" -I"$sdk" -I"$g" "${RU_OPT:--O2}" -fPIC -ffunction-sections -fdata-sections)
"$cxx" "${flags[@]}" -x c++-header "$g/nfspsru_pch.h" -o "$out/ru.pch"
if [ "${1:-}" = all ]; then
  shift
  set -- "$g"/nfspsru_recomp.*.cpp "$g"/nfspsru_init.cpp src/android/nfspsru_register.cpp tests/ru_leaf.cpp
elif [ "$#" = 0 ]; then
  set -- "$g/nfspsru_recomp.0.cpp" tests/ru_leaf.cpp
fi
printf '%s\n' "$@" | xargs -P "${JOBS:-4}" -n 1 bash -c '
  src="${!#}"
  args=("${@:1:$#-1}")
  name=$(basename "$src" .cpp)
  if grep -Eq "^loc_(8225D(3F4|530)|8288D(D64|A84)):" "$src"; then
    python3 tools/ru_waits.py "$src" "$out/$name.cpp" || exit 1
    src="$out/$name.cpp"
  fi
  "${args[@]}" -c "$src" -o "$out/$name.o" >"$out/$name.log" 2>&1 || { head -12 "$out/$name.log";exit 1; }
' _ "$cxx" "${flags[@]}" -include-pch "$out/ru.pch"
