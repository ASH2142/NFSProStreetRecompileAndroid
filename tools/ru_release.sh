#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
export RU_KEYSTORE="$PWD/private/release/launcher.p12"
export RU_PASSWORD_FILE="$PWD/private/release/password"
test -s "$RU_KEYSTORE" && test -s "$RU_PASSWORD_FILE" || exit 1
cmp build/module-{1,2}.sha256
shasum -a 256 -c build/module-2.sha256
python3 tools/ru_data.py | cmp - build/ru-index/GameFiles.java
bash tools/ru_apk.sh --launcher-only
shasum -a 256 build/ProStreetRU-release.apk >build/ProStreetRU-release.apk.sha256
