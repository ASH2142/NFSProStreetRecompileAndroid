"""Refuse to replace generated calls unless the mapping table is equivalent."""

import re
import sys
from pathlib import Path

g = Path(sys.argv[1] if len(sys.argv) > 1 else "private/711A72AA/generated/ru")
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
    raise ValueError("Registration and PPCFuncMappings differ")
print("Verified registration order:", len(rows))
