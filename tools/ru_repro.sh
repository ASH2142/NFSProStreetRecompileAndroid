#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
export LC_ALL=C TZ=UTC SOURCE_DATE_EPOCH=1704067200
rm -f build/module-{1,2}.sha256
module=private/711A72AA/modules/libprostreet_ru.so
for run in 1 2; do
  if [[ "${1:-}" != --reuse-guest ]]; then
    RU_OPT=-O2 bash tools/ru_android.sh all
  fi
  bash tools/ru_link.sh
  if [[ -d build/boot/CMakeFiles/ru_boot.dir ]]; then
    find build/boot/CMakeFiles/ru_boot.dir -name "*.o" -type f -delete
  fi
  bash tools/ru_module.sh
  shasum -a 256 "$module" | tee "build/module-$run.sha256"
done
cmp build/module-{1,2}.sha256
