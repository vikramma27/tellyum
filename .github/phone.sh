#!/bin/bash
# Runs a part of the journeys on the virtual phone and brings the pictures home.
set -x; PKG=io.github.vikramma27.tellyum; mkdir -p shots
. .github/memory.sh
memory
adb install -r -g $(ls app/build/outputs/apk/debug/*.apk) && adb install -r $(ls app/build/outputs/apk/androidTest/debug/*.apk)
adb shell settings put global hide_error_dialogs 1; adb shell settings put system screen_off_timeout 1800000; adb shell svc power stayon true
# A slow launcher's "isn't responding" box would stand in every picture.
adb shell am force-stop com.google.android.apps.nexuslauncher; adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null
adb logcat -c; F=""; [ -n "$FONT" ] && adb shell settings put system font_scale $FONT; [ -n "$NIGHT" ] && adb shell cmd uimode night yes; [ -n "$SIZE" ] && adb shell wm size $SIZE && adb shell wm density $DENSITY
# Four minutes without a word: write down what every thread does, then stop, instead of waiting for the end of the job.
silent() { while sleep 20; do [ -f result.txt ] || continue; [ $(( $(date +%s) - $(stat -c %Y result.txt) )) -lt 240 ] && continue; [ "$(tail -c 400 result.txt | grep -c INSTRUMENTATION_CODE)" = 0 ] || continue
  echo "::warning::nothing heard for four minutes"; timeout 20 adb shell echo "the phone answers" || echo "the phone itself is frozen"; timeout 20 adb exec-out screencap -p > shots/silent.png; P=$(timeout 20 adb shell pidof $PKG | tr -d '\r'); timeout 40 adb shell debuggerd -j $P > shots/silent.txt; grep -A28 '"main"' shots/silent.txt | head -40; timeout 20 adb shell top -b -n 1 -m 8 | tail -9; timeout 20 adb shell am force-stop $PKG; return; done; }
# As root from the start: becoming it later would end the test, and with it what is to be looked at.
[ "$CLASS" = tellyum.app.ClosedTest ] || { adb root; adb wait-for-device; sleep 3; }
silent & SILENT=$!; trap 'kill $SILENT 2>/dev/null' EXIT
run() { adb shell am instrument -w -r -e class "$1" $PKG.test/androidx.test.runner.AndroidJUnitRunner | tee -a result.txt; }
if [ -n "$LOST" ]; then # the phone is lost: the app and all its data are gone, only the paper stays
  run "$CLASS#before"; grep -q "^OK (" result.txt || { adb logcat -d -v brief '*:E' | tail -40; exit 1; }
  adb uninstall $PKG; adb shell ls /sdcard/Android/data/$PKG && exit 1; rm result.txt
  adb install -r -g $(ls app/build/outputs/apk/debug/*.apk); run "$CLASS#after"
elif [ "$CLASS" = tellyum.app.ClosedTest ]; then # nothing of the app is running: the alarm, the restart and the button have to wake it
  fail() { echo "::error::$1"; adb exec-out screencap -p > shots/closed-failed.png; adb shell dumpsys alarm | grep -B1 -A6 "$PKG" | head -60; adb logcat -d -v brief '*:E' | tail -40; exit 1; }
  step() { rm -f result.txt; run "$CLASS#$1"; grep -q "^OK (" result.txt || fail "$1"; }
  says() { adb shell dumpsys notification --noredact | grep "android.title" | grep -q "$1"; }
  wait_for() { for i in $(seq $2); do says "$1" && return 0; sleep 2; done; return 1; }
  close() { adb shell input keyevent 3; for i in $(seq 30); do adb shell am kill $PKG; sleep 1; [ -z "$(adb shell pidof $PKG)" ] && return 0; done; fail "the app does not close"; }
  # Before Android 13 nothing but the switch in the settings turns the messages of an app off.
  messages() { if [ "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" -ge 33 ]; then if [ "$1" = on ]; then adb shell appops set $PKG POST_NOTIFICATION allow; adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS; else adb shell appops set $PKG POST_NOTIFICATION ignore; fi; return 0; fi
    adb shell am start -W -a android.settings.APP_NOTIFICATION_SETTINGS --es android.provider.extra.APP_PACKAGE $PKG; sleep 4; adb shell uiautomator dump /sdcard/w.xml > /dev/null; P=$(adb shell cat /sdcard/w.xml | grep -o '<node[^>]*class="android.widget.Switch"[^>]*>' | head -1 | grep -o 'bounds="[^"]*"' | tr -c '0-9\n' ' '); [ -n "$P" ] || fail "no switch for messages"
    set -- $P; adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); sleep 3; adb exec-out screencap -p > shots/closed-messages-$(date +%s).png; adb shell input keyevent 3; sleep 2; }
  step before; adb shell appops set $PKG SCHEDULE_EXACT_ALARM allow; adb shell am start -W -n $PKG/tellyum.app.Main; sleep 12; close; says "BP tablet" && fail "too early"
  adb shell dumpsys battery unplug; adb shell settings put global low_power 1; adb shell cmd deviceidle force-idle deep; adb shell cmd deviceidle get deep
  wait_for "BP tablet" 210 || fail "a sleeping phone with a closed app does not remind"; date; adb shell cmd deviceidle unforce; adb shell dumpsys battery reset; adb shell settings put global low_power 0
  adb reboot; sleep 5; adb wait-for-device; for i in $(seq 90); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 2; done; memory; adb shell input keyevent 82; adb shell svc power stayon true
  wait_for "BP tablet" 120 || fail "after a restart the medicine is forgotten"; close
  adb shell cmd statusbar expand-notifications; sleep 3; adb exec-out screencap -p > shots/closed-message.png
  for i in $(seq 8); do adb shell uiautomator dump /sdcard/w.xml > /dev/null; P=$(adb shell cat /sdcard/w.xml | grep -o '<node[^>]*text="Taken"[^>]*>' | grep -o 'bounds="[^"]*"' | head -1 | tr -c '0-9\n' ' '); [ -n "$P" ] && break; T=$(adb shell cat /sdcard/w.xml | grep -o '<node[^>]*text="[^"]*BP tablet[^"]*"[^>]*>' | grep -o 'bounds="[^"]*"' | head -1 | tr -c '0-9\n' ' '); [ -n "$T" ] && { set -- $T; adb shell input swipe $((($1+$3)/2)) $((($2+$4)/2)) $((($1+$3)/2)) $((($2+$4)/2+400)) 400; }; sleep 2; done
  [ -n "$P" ] || fail "no button to touch"; [ -z "$(adb shell pidof $PKG)" ] && echo "E/Journey the app is closed when the button is touched"; set -- $P; adb shell input tap $((($1+$3)/2)) $((($2+$4)/2))
  wait_for "Noted, taken" 30 || fail "the touch was lost"; adb exec-out screencap -p > shots/closed-taken.png; adb shell cmd statusbar collapse; sleep 5; step after
  # Exact alarms are taken away: Android drops them and closes the app, the calm one has to stay.
  adb shell am start -W -n $PKG/tellyum.app.Main; sleep 10; adb shell appops set $PKG SCHEDULE_EXACT_ALARM deny; sleep 4; adb shell dumpsys alarm | grep -A2 "$PKG" | grep -q ":guard" || fail "no alarm is left"
  for p in POST_NOTIFICATIONS ACCESS_BACKGROUND_LOCATION ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION; do adb shell pm revoke $PKG android.permission.$p; done; messages off
  step refused
  # Said no, perhaps without meaning to: the first page says what is missing, and Android's own question or its settings are one touch away.
  spot() { for i in $(seq 12); do adb shell uiautomator dump /sdcard/w.xml > /dev/null; P=$(adb shell cat /sdcard/w.xml | grep -o '<node[^>]*text="'"$1"'"[^>]*>' | grep -o 'bounds="[^"]*"' | head -1 | tr -c '0-9\n' ' '); [ -n "$P" ] && return 0; sleep 2; done; fail "not on the screen: $1"; }
  press() { spot "$1"; set -- $P; adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); sleep 3; }
  front() { adb shell dumpsys activity activities | grep -m1 -E "topResumedActivity|mResumedActivity|ResumedActivity"; }
  adb shell am start -W -n $PKG/tellyum.app.Main; press "No, thanks"; spot "My messages are switched off"; adb exec-out screencap -p > shots/closed-bell-off.png; press "Allow messages"; adb exec-out screencap -p > shots/closed-bell-ask.png; front
  if [ "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" -ge 33 ]; then front | grep -qi "permission" || fail "Android does not ask"; press "Don[^"]*t allow"; front | grep -q "$PKG" || fail "a no opens the settings"; spot "My messages are switched off"
    press "Allow messages"; press "Don[^"]*t allow"; front | grep -q "$PKG" || fail "a second no opens the settings"; press "Allow messages"; adb exec-out screencap -p > shots/closed-bell-settings.png; fi
  front | grep -qi "settings" || fail "the way to the settings is missing"; adb shell input keyevent 3
  messages on; step allowed
else run "$CLASS"; fi
adb pull /sdcard/Android/data/$PKG/files/shots . || true; adb logcat -d -v brief '*:E' AndroidRuntime:E > shots/errors.txt; grep "E/Journey" shots/errors.txt | head -260; grep -A30 "FATAL EXCEPTION" shots/errors.txt | head -80
grep -E "^INSTRUMENTATION_STATUS: (test|stack)=|^OK|FAILURES|shortMsg" result.txt | sort | uniq -c | head -40
# The app may never write what somebody ate, or who they are, into the phone's log.
P=$(adb shell pm list packages -U $PKG | sed -n 's/.*uid://p' | head -1); adb logcat -d --uid=$P 2>/dev/null | grep -iE "meena|sambar|idli|a long password" | grep -v TestRunner | head -5 > leak.txt; [ -s leak.txt ] && { echo "::error::private words in the log"; cat leak.txt; exit 1; }
grep -q "^OK (" result.txt
