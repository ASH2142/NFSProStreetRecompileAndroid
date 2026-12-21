"""Install a local build and copy only the required game data to a selected RP5."""
import argparse
import hashlib
import zipfile
import os
from pathlib import Path
import subprocess

from ru_data import files, module_name, module

root = "/sdcard/Android/data/dev.ash.prostreet.launcher/files/ProStreet"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="validate local inputs only")
    parser.add_argument("--release", action="store_true", help="use the release-signed APK")
    args = parser.parse_args()
    apk = Path("build/ProStreetRU-release.apk" if args.release else "build/ProStreetRU.apk")
    os.chdir(Path(__file__).resolve().parents[1])
    items = list(files()) + [(module_name, module)]
    for path in [apk, *(source for _, source in items)]:
        if not path.is_file() or not path.stat().st_size:
            raise SystemExit(f"Missing or empty: {path}")
    with zipfile.ZipFile(apk) as package:
        # The launcher embeds the expected SHA-256 as an ASCII string in DEX.
        pin = hashlib.sha256(module.read_bytes()).hexdigest().encode("ascii")
        if pin not in package.read("classes.dex"):
            raise SystemExit("APK and module do not match. Rebuild them together.")
    print(f"{len(items)} files, {sum(p.stat().st_size for _, p in items):,} bytes")
    if args.check:
        return
    subprocess.run(["adb", "install", "-r", str(apk)], check=True)
    for folder in ("game/Movies", "game/NFS", "update", "shaders", "modules"):
        subprocess.run(["adb", "shell", "mkdir", "-p", f"{root}/{folder}"], check=True)
    # Copy the executable last so a new installation cannot start mid-transfer.
    for name, source in sorted(items, key=lambda pair: pair[0] == "game/default.xex"):
        subprocess.run(["adb", "push", str(source), f"{root}/{name}"], check=True)


if __name__ == "__main__":
    main()
