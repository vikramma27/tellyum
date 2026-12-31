#!/bin/bash
# The old Android comes up with too little memory for each process; see phone.sh.
. <(sed -n '/^memory() {/,/^  for i/p;/^  for i/,/esac; }$/p' .github/phone.sh | awk '!s[$0]++')
memory; adb root; adb wait-for-device; sleep 3
adb shell settings put global hide_error_dialogs 1; adb shell settings put system screen_off_timeout 1800000; adb shell svc power stayon true; adb shell settings put global verifier_verify_adb_installs 0; adb shell am force-stop com.google.android.apps.nexuslauncher; adb logcat -c; sleep 15
python3 .github/selfupdate.py; R=$?; adb logcat -d -v brief '*:E' > shots/errors.txt; grep -A30 "FATAL EXCEPTION" shots/errors.txt | head -60; exit $R
