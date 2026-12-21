"""Cross-check emitted RU functions, registrations and the Android link."""

from collections import Counter
import json, re
from pathlib import Path

base = Path("private/711A72AA")
g = base / "generated/ru"
log = (base / "codegen.log").read_text()
if "Done in" not in log or "unresolved" in log.lower():
    raise ValueError("incomplete codegen")
files = sorted(g.glob("nfspsru_recomp.*.cpp"))
definitions = set()
for file in files:
    text = file.read_text()
    if "// ERROR:" in text:
        raise ValueError(file)
    definitions.update(re.findall(r"^DEFINE_REX_FUNC\((\w+)\)", text, re.M))
rows = re.findall(
    r"SetFunction\((0x\w+), (\w+)\);", (g / "nfspsru_register.cpp").read_text()
)
assert len(dict(rows)) == len(rows) and dict(rows)["0x82A8A470"] == "xstart"
imports = Counter(name for _, name in rows if name.startswith("__imp__"))
unknown = set(name for _, name in rows) - definitions - set(imports)
symbols = [
    line.strip().split(maxsplit=1)[1]
    for line in Path("build/ru-android/undefined.txt").read_text().splitlines()
    if line.strip()
]
report = dict(
    guest="711A72AA",
    entry="0x82A8A470",
    functions=len(definitions),
    translation_units=len(files),
    registered=len(rows),
    import_slots=sum(imports.values()),
    distinct_imports=len(imports),
    generated_missing=sorted(unknown),
    duplicate_imports={k: v for k, v in imports.items() if v > 1},
    external_symbols=len(symbols),
    external_imports=len(set(symbols) & set(imports)),
    other_external=sorted(set(symbols) - set(imports)),
)
report["xbox_imports"] = sorted(imports)
print(json.dumps(report, indent=2))
