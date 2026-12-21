#!/bin/bash
# Only for address corrections with unchanged compiler, flags and SDK.
set -eu
cd "$(dirname "$0")/.."
g=private/711A72AA/generated/ru
stamp=$(mktemp)
trap 'rm -f "$stamp"' EXIT
bash tools/ru_codegen.sh
if [ "$g/nfspsru_pch.h" -nt "$stamp" ]; then
  bash tools/ru_android.sh all
else
  files=("$g/nfspsru_init.cpp" src/android/nfspsru_register.cpp)
  for f in "$g"/nfspsru_recomp.*.cpp; do
    obj=build/ru-android/$(basename "$f" .cpp).o
    header=${f/nfspsru_recomp/nfspsru_funcs}
    if [ "$f" -nt "$obj" ] || [ "${header%.cpp}.h" -nt "$obj" ]; then files+=("$f"); fi
  done
  bash tools/ru_android.sh "${files[@]}"
fi
bash tools/ru_link.sh
python3 tools/ru_report.py >build/ru-report.json
cp build/ru-report.json docs/ru-arm64.json
