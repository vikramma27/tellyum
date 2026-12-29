#!/bin/bash
# Runs a part of the journeys on the virtual phone and brings the pictures home.
set -x; PKG=io.github.vikramma27.tellyum; mkdir -p shots
# The old Android comes up with 16 MB for each process, its own system included, and dies of that. Real phones have 192 MB and more.
G=$(adb shell getprop dalvik.vm.heapgrowthlimit); echo "memory limit: '$G'"
case "$G" in ""|?m|??m) adb root; adb wait-for-device; adb shell "setprop dalvik.vm.heapgrowthlimit 192m; setprop dalvik.vm.heapsize 512m; setprop sys.boot_completed 0; stop; sleep 3; start"
  for i in $(seq 90); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 2; done; sleep 15; adb shell getprop dalvik.vm.heapgrowthlimit; adb shell input keyevent 82;; esac
adb install -r -g $(ls app/build/outputs/apk/debug/*.apk) && adb install -r $(ls app/build/outputs/apk/androidTest/debug/*.apk)
adb shell settings put global hide_error_dialogs 1; adb shell settings put system screen_off_timeout 1800000; adb shell svc power stayon true
# A slow launcher's "isn't responding" box would stand in every picture.
adb shell am force-stop com.google.android.apps.nexuslauncher; adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null
adb logcat -c; F=""; [ -n "$FONT" ] && adb shell settings put system font_scale $FONT; [ -n "$NIGHT" ] && adb shell cmd uimode night yes; [ -n "$SIZE" ] && adb shell wm size $SIZE && adb shell wm density $DENSITY
run() { adb shell am instrument -w -r -e class "$1" $PKG.test/androidx.test.runner.AndroidJUnitRunner | tee -a result.txt; }
if [ -n "$LOST" ]; then # the phone is lost: the app and all its data are gone, only the paper stays
  run "$CLASS#before"; grep -q "^OK (" result.txt || { adb logcat -d -v brief '*:E' | tail -40; exit 1; }
  adb uninstall $PKG; adb shell ls /sdcard/Android/data/$PKG && exit 1; rm result.txt
  adb install -r -g $(ls app/build/outputs/apk/debug/*.apk); run "$CLASS#after"
else run "$CLASS"; fi
adb pull /sdcard/Android/data/$PKG/files/shots . || true; adb logcat -d -v brief '*:E' AndroidRuntime:E > shots/errors.txt; grep "E/Journey" shots/errors.txt | head -60; grep -A30 "FATAL EXCEPTION" shots/errors.txt | head -80
grep -E "^INSTRUMENTATION_STATUS: (test|stack)=|^OK|FAILURES|shortMsg" result.txt | sort | uniq -c | head -40
# The app may never write what somebody ate, or who they are, into the phone's log.
P=$(adb shell pm list packages -U $PKG | sed -n 's/.*uid://p' | head -1); adb logcat -d --uid=$P 2>/dev/null | grep -iE "meena|sambar|idli|a long password" | grep -v TestRunner | head -5 > leak.txt; [ -s leak.txt ] && { echo "::error::private words in the log"; cat leak.txt; exit 1; }
grep -q "^OK (" result.txt
