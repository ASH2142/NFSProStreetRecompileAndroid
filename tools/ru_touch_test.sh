#!/bin/bash
# Run only the test class alongside the installed APK, without touching live game input.
set -euo pipefail
cd "$(dirname "$0")/.."
u=${UNITY_ANDROID:-/Applications/Unity/Hub/Editor/6000.5.1f1/PlaybackEngines/AndroidPlayer}
export JAVA_HOME="$u/OpenJDK"
export PATH="$JAVA_HOME/bin:$u/SDK/build-tools/36.0.0:$u/SDK/platform-tools:$PATH"
serial=${1:?Usage: bash tools/ru_touch_test.sh DEVICE_SERIAL}
device() { adb -s "$serial" "$@"; }
apk=$(device shell pm path dev.ash.prostreet.personal | sed -n 's/^package://p' | tr -d '\r')
test -n "$apk"
tmp=$(mktemp -d)
remote=""
cleanup() {
  rm -rf "$tmp"
  if [[ "$remote" == /data/local/tmp/padtest.* ]]; then
    device shell "rm -f '$remote/test.jar' && rmdir '$remote'"
  fi
}
trap cleanup EXIT
javac --release 11 -d "$tmp" tests/boot/TouchKeys.java tests/TouchKeysTest.java
java -cp "$tmp" dev.ash.ruboot.TouchKeysTest
d8 --min-api 29 --lib "$u/SDK/platforms/android-34/android.jar" --output "$tmp/test.jar" "$tmp/dev/ash/ruboot/TouchKeysTest.class"
remote=$(device shell mktemp -d /data/local/tmp/padtest.XXXXXX | tr -d '\r')
device push "$tmp/test.jar" "$remote/test.jar"
device shell "chmod 444 '$remote/test.jar' && CLASSPATH='$remote/test.jar:$apk' app_process /system/bin dev.ash.ruboot.TouchKeysTest"
