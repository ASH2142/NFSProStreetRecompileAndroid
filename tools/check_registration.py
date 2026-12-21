"""Refuse to replace generated calls unless the mapping table is equivalent."""

import re
from pathlib import Path

g = Path("private/711A72AA/generated/ru")
raw = (g / "nfspsru_register.cpp").read_text()
init = (g / "nfspsru_init.cpp").read_text()
calls = re.findall(r"SetFunction\((0x\w+), (\w+)\);", raw)
rows = re.findall(r"\{ (0x\w+), (\w+) \}", init)
if (
    not calls
    or calls != rows
    or len(calls) != raw.count("SetFunction(")
    or "{ 0, nullptr }" not in init
):
    raise ValueError("RU registration and PPCFuncMappings differ")
print("Verified registration order:", len(rows))
