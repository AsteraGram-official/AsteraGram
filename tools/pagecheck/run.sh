#!/bin/bash
# run.sh <app.apk> <theme> <page>...: goes through the pages on the emulator that is on, one process for each
set -u
APK=$1; THEME=$2; shift 2
HERE=$(cd "$(dirname "$0")" && pwd)
OUT=${OUT:-/tmp/pagecheck}; mkdir -p "$OUT/shots"
TOOLS=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
PLATFORM=$(ls -d "$ANDROID_HOME"/platforms/android-3[3-6] | sort -V | tail -1)
W=$(mktemp -d)
mkdir -p "$W/cls" "$W/dex"
javac -nowarn -source 11 -target 11 -cp "$PLATFORM/android.jar" -d "$W/cls" "$HERE"/src/astera/check/*.java || exit 1
"$TOOLS/d8" --min-api 24 --lib "$PLATFORM/android.jar" --output "$W/dex" $(find "$W/cls" -name '*.class') || exit 1
"$TOOLS/aapt2" link -o "$W/check.apk" --manifest "$HERE/AndroidManifest.xml" -I "$PLATFORM/android.jar" || exit 1
(cd "$W/dex" && zip -q "$W/check.apk" classes.dex)
"$TOOLS/zipalign" -f 4 "$W/check.apk" "$W/aligned.apk"
keytool -genkeypair -keystore "$W/key.jks" -storepass android -keypass android -alias k -keyalg RSA -validity 30 -dname CN=check >/dev/null 2>&1
"$TOOLS/apksigner" sign --ks "$W/key.jks" --ks-pass pass:android "$W/aligned.apk"
adb root >/dev/null; sleep 3; adb wait-for-device
# no network: the made up account must not reach a server
adb shell svc wifi disable; adb shell svc data disable; adb shell cmd connectivity airplane-mode enable
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put global window_animation_scale 1; adb shell settings put global animator_duration_scale 1
adb logcat -G 16M
adb install -r -g "$APK" | tail -1
adb install -r -g "$W/aligned.apk" | tail -1
adb shell getprop ro.build.version.release; adb shell wm size; adb shell wm density
FAILED=0
for PAGE in "$@"; do
  echo "##### $PAGE $THEME"
  adb shell am force-stop com.asteragram.messenger
  adb logcat -c
  timeout 420 adb shell am instrument -w -e page "$PAGE" -e theme "$THEME" -e press "${PRESS:-1}" astera.check/.Check > "$W/out.txt" 2>&1
  tail -c 600 "$W/out.txt"
  adb logcat -d -v time > "$OUT/$PAGE-$THEME.log"
  grep -E " I/CHECK|E/CHECK" "$OUT/$PAGE-$THEME.log" | sed -E 's/^[0-9-]+ //; s/\( *[0-9]+\)//' | grep -vE "press |back at|came to" | tail -45
  if grep -qE "FATAL EXCEPTION|Fatal signal|ANR in com.asteragram|JNI DETECTED|lowmemorykiller.*asteragram" "$OUT/$PAGE-$THEME.log"; then
    FAILED=1
    echo "!!!!! $PAGE $THEME CRASHED, the last steps:"
    grep -E "I/CHECK" "$OUT/$PAGE-$THEME.log" | tail -6
    grep -nE "FATAL EXCEPTION|Fatal signal|ANR in com.asteragram|JNI DETECTED" "$OUT/$PAGE-$THEME.log" | head -5
    grep -A45 -m1 -E "FATAL EXCEPTION|JNI DETECTED" "$OUT/$PAGE-$THEME.log" | cut -c1-240
    grep -A70 -m1 -E "Fatal signal" "$OUT/$PAGE-$THEME.log" | grep -E "DEBUG|libc" | cut -c1-240 | head -60
  fi
  # what was caught by the app itself
  grep -E "tmessages|FileLog|System.err" "$OUT/$PAGE-$THEME.log" | grep -iE "exception|error" | sort | uniq -c | sort -rn | head -5 | cut -c1-220
done
adb pull /sdcard/Android/data/com.asteragram.messenger/files/shots "$OUT/" >/dev/null 2>&1
ls "$OUT/shots" | wc -l
exit $FAILED
