#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
source tools/edition.sh
rex=${REXGLUE_CLI:-build/rex/mac-arm64/bin/rexglue}
echo "$xex  $base/game_root/default.xex" | shasum -a 256 -c -
functions=$PS_EDITION"_functions.toml"
if [ "$PS_EDITION" = us ]; then
  # ProStreet NX describes exactly this executable. Its hooks need the NX sources, so drop them.
  python3 - "$base/$functions" <<'PY'
import re, sys
from pathlib import Path
text = Path("build/prostreet-nx/sc/config/tu2.toml").read_text()
text, count = re.subn(r"\[\[midasm_hook\]\]\n(?:[^\[\n][^\n]*\n)+", "", text)
assert count == 2, count
# Registers in local variables rely on the recompiler bundled with NX. With the stock
# one the game waits for its first file forever.
text, count = re.subn(r"^\w+_as_local = true\n", "", text, flags=re.M)
assert count == 5, count
Path(sys.argv[1]).write_text(text)
PY
else
  # Generate an independent RU baseline. No US addresses, switches or hooks.
  cp tools/ru_functions.toml "$base/$functions"
fi
manifest=$base/$PS_EDITION"_manifest.toml"
# The project name is the same, so both versions share the native sources.
cat >"$manifest" <<CONFIG
[project]
name = "nfspsru"
sdk_version = "0.10.0"
game_root = "game_root"

[entrypoint]
file_path = "game_root/default.xex"
out_directory_path = "generated/$PS_EDITION"
includes = ["$functions"]
CONFIG
"$rex" codegen "$manifest" >"$base/codegen.log" 2>&1 || { tail -15 "$base/codegen.log"; exit 1; }
tail -10 "$base/codegen.log"
