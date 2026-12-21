#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
base=private/711A72AA
rex=${REXGLUE_CLI:-build/rex/mac-arm64/bin/rexglue}
echo "c9bb23b0a26205321f2b060da59d051d657924373f7d4e9118708ca31a361e4b  $base/game_root/default.xex" | shasum -a 256 -c -
# Generate an independent RU baseline. No US addresses, switches or hooks.
cp tools/ru_functions.toml "$base/ru_functions.toml"
cat >"$base/ru_manifest.toml" <<'CONFIG'
[project]
name = "nfspsru"
sdk_version = "0.10.0"
game_root = "game_root"

[entrypoint]
file_path = "game_root/default.xex"
out_directory_path = "generated/ru"
includes = ["ru_functions.toml"]
CONFIG
"$rex" codegen "$base/ru_manifest.toml" >"$base/codegen.log" 2>&1 || { tail -15 "$base/codegen.log"; exit 1; }
tail -10 "$base/codegen.log"
