"""Classify source declarations separately from runtime behaviour."""

import json
import subprocess
import re
from pathlib import Path

sdk = Path("build/mw-android/nativo/sdk")
imports = set(json.loads(Path("docs/ru-arm64.json").read_text())["xbox_imports"])
groups = {}
for path in sorted((sdk / "src/kernel").rglob("*.cpp")):
    source = re.sub(r"//[^\n]*|/\*.*?\*/", "", path.read_text(), flags=re.S)
    for macro, symbol in re.findall(r"\b(REX_\w+)\(\s*(__imp__\w+)", source):
        if symbol in imports:
            groups.setdefault(macro, {})[symbol] = str(path.relative_to(sdk))
missing = sorted(imports.difference(*groups.values()))
library = sdk / "out/android-arm64/librexruntime.so"
exports = set(
    line.split()[-1]
    for line in subprocess.check_output(
        ["llvm-nm", "-D", "--defined-only", str(library)], text=True
    ).splitlines()
    if line.strip()
)
if missing or imports - exports:
    raise RuntimeError((missing, sorted(imports - exports)))
print(
    json.dumps(
        dict(
            counts={k: len(v) for k, v in groups.items()},
            missing=missing,
            declarations=groups,
            linked=len(imports & exports),
        ),
        indent=2,
        sort_keys=True,
    )
)
