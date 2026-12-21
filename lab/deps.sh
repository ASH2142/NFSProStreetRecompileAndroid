#!/bin/bash
set -eu
cd "$(dirname "$0")/../build"
fetch() {
 if [ ! -d "$1/.git" ]; then
  git init -q "$1"
  git -C "$1" fetch -q --depth=1 "$2" "$3"
  git -C "$1" checkout -q --detach FETCH_HEAD
 fi
 test "$(git -C "$1" rev-parse HEAD)" = "$3"
}
fetch adreno https://github.com/bylaws/libadrenotools 8fae8ce254dfc1344527e05301e43f37dea2df80
git -C adreno submodule update --init --recursive
fetch volk https://github.com/zeux/volk 466085407d5d2f50583fd663c1d65f93a7709d3e
if [ ! -f turnip.zip ]; then
 curl -fLSs https://github.com/K11MCH1/AdrenoToolsDrivers/releases/download/v26.0.0-rc08/Turnip_v26.0.0_R8.zip -o turnip.zip
fi
echo 'e634db0f929e2205e95511c769071817d0390180ec72c8e690bc76375e813715  turnip.zip' | shasum -a 256 -c -
unzip -p turnip.zip vulkan.ad07xx.so > "${TARGET:-lab}"/lib/arm64-v8a/libturnip.so
