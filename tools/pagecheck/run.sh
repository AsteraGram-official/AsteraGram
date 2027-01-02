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
adb shell settings put secure immersive_mode_confirmations confirmed; adb shell settings put global hide_error_dialogs 1
adb shell settings put global window_animation_scale 1; adb shell settings put global animator_duration_scale 1
adb logcat -G 16M
alive() { [ "$(timeout 10 adb get-state 2>/dev/null)" = device ]; }
adb install -r -g "$W/aligned.apk" | tail -1
if [[ "$THEME" == UPDATE_* ]]; then
  # an older build with one of Telegram's themes, and the new one over it
  adb install -r -g "${OLD:?an older build is needed}" | tail -1
  timeout 300 adb shell am instrument -w -e page START -e theme "RAW_${THEME#UPDATE_}" astera.check/.Check | tail -3
  adb logcat -d -s CHECK | grep -E "THEME" | tail -3
  adb shell am force-stop com.asteragram.messenger
  THEME=KEEP
fi
adb install -r -g "$APK" | tail -1
adb shell getprop ro.build.version.release; adb shell wm size; adb shell wm density
FAILED=0
for PAGE in "$@"; do
  echo "##### $PAGE $THEME $(date +%T)"
  adb shell am force-stop com.asteragram.messenger
  # a page of its own account
  if [[ "$PAGE" == NEWS* ]]; then adb pull /sdcard/Android/data/com.asteragram.messenger/files/shots "$OUT/" >/dev/null 2>&1; adb shell pm clear com.asteragram.messenger; adb install -r -g "$APK" | tail -1; fi
  adb logcat -c
  # written as it goes: the emulator itself may fall
  timeout 900 adb logcat -v time > "$OUT/$PAGE-$THEME.log" 2>/dev/null &
  LOGGER=$!
  timeout ${LIMIT:-720} adb shell am instrument -w -e page "$PAGE" -e theme "$THEME" -e press "${PRESS:-1}" astera.check/.Check > "$W/out.txt" 2>&1
  tail -c 600 "$W/out.txt"
  sleep 2; kill $LOGGER 2>/dev/null
  grep -E " I/CHECK|E/CHECK" "$OUT/$PAGE-$THEME.log" | sed -E 's/^[0-9-]+ //; s/\( *[0-9]+\)//' | grep -vE "press |back at|came to" | tail -45
  if grep -qE "FATAL EXCEPTION|Fatal signal|ANR in com.asteragram|JNI DETECTED|AsteraCrash|lowmemorykiller.*asteragram" "$OUT/$PAGE-$THEME.log"; then
    FAILED=1
    echo "!!!!! $PAGE $THEME CRASHED, the last steps:"
    grep -E "I/CHECK" "$OUT/$PAGE-$THEME.log" | tail -6
    grep -nE "FATAL EXCEPTION|Fatal signal|ANR in com.asteragram|JNI DETECTED" "$OUT/$PAGE-$THEME.log" | head -5
    grep -A45 -m1 -E "FATAL EXCEPTION|JNI DETECTED|AsteraCrash" "$OUT/$PAGE-$THEME.log" | cut -c1-240
    grep -A70 -m1 -E "Fatal signal" "$OUT/$PAGE-$THEME.log" | grep -E "DEBUG|libc" | cut -c1-240 | head -60
  fi
  if alive && ! grep -q "result=ok" "$W/out.txt"; then
    FAILED=1
    echo "!!!!! $PAGE $THEME has not come to the end:"
    grep -A12 -E "E/CHECK" "$OUT/$PAGE-$THEME.log" | head -30 | cut -c1-240
  fi
  if ! alive; then
    FAILED=1
    echo "!!!!! the emulator has fallen on $PAGE $THEME, the last lines:"
    tail -60 "$OUT/$PAGE-$THEME.log" | cut -c1-220
    break
  fi
  # what was caught by the app itself
  grep -E "tmessages|FileLog|System.err" "$OUT/$PAGE-$THEME.log" | grep -iE "exception|error" | sort | uniq -c | sort -rn | head -5 | cut -c1-220
done
timeout 60 adb pull /sdcard/Android/data/com.asteragram.messenger/files/shots "$OUT/" >/dev/null 2>&1
ls "$OUT/shots" | wc -l
exit $FAILED
