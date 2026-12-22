#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
export RU_KEYSTORE="${RU_KEYSTORE:-$PWD/private/release/launcher.p12}"
export RU_PASSWORD_FILE="${RU_PASSWORD_FILE:-$PWD/private/release/password}"
test -s "$RU_KEYSTORE" && test -s "$RU_PASSWORD_FILE" || exit 1
bash tools/ru_module.sh
bash tools/ru_apk.sh --personal
cd build
shasum -a 256 ProStreet-RU-TU2-0.5.0-arm64.apk > ProStreet-RU-TU2-0.5.0-arm64.apk.sha256
