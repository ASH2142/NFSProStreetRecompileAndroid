"""Reject unexpected APK entries and exported guest symbols before distribution."""
import os
import re
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

libs = {"lib/arm64-v8a/lib" + name + ".so" for name in (
    "SDL3", "rexruntime", "turnip", "file_redirect_hook",
    "gsl_alloc_hook", "hook_impl", "main_hook")}
notices = {"assets/licenses/" + name for name in (
    "adrenotools.txt", "linkernsbypass.txt", "turnip.json",
    "volk.txt", "rexglue.txt", "sdl3.txt", "fmt.txt", "spdlog.txt",
    "xxHash.txt", "utfcpp.txt", "aes_128.txt", "o1heap.txt", "libmspack.txt",
    "ffmpeg.txt", "ffmpeg.md", "vma.txt", "Apache-2.0.txt", "MIT.txt", "mw-gpl.txt")}
required = libs | notices | {"res/drawable/launcher.xml", "AndroidManifest.xml", "classes.dex", "resources.arsc"}
integrated = sys.argv[2:] == ["--integrated"]
if integrated:
    required |= {"assets/mobile.nfsp", "lib/arm64-v8a/libru_boot.so"}
    if not os.environ.get("PS_ONLY_RU"):
        required |= {"assets/mobile-us.nfsp", "lib/arm64-v8a/libus_boot.so"}
with zipfile.ZipFile(sys.argv[1]) as apk, tempfile.TemporaryDirectory() as tmp:
    names = set(apk.namelist())
    extra = {n for n in names - required if not re.fullmatch(r"META-INF/(MANIFEST\.MF|[A-Z0-9_-]{1,8}\.(RSA|SF|EC|DSA))", n)}
    if extra or required - names or len(names) != len(apk.namelist()):
        raise SystemExit(f"Unexpected APK layout: extra={extra}, missing={required - names}")
    if integrated:
        for name in names:
            if re.search(rb"/(?:Users|Applications|Volumes|home|opt/homebrew|private/var)/", apk.read(name)):
                raise SystemExit(f"Local build path in {name}")
    for name in libs:
        path = Path(tmp) / Path(name).name
        path.write_bytes(apk.read(name))
        symbols = subprocess.check_output(["llvm-nm", "-D", str(path)])
        if re.search(rb"sub_82[0-9A-Fa-f]{6}|PPCFuncMappings|Java_dev_ash_ruboot_Boot_|nfspsru", symbols):
            raise SystemExit(f"Game symbols in {name}")
print("APK layout and dynamic symbols OK")
