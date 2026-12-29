#!/bin/bash
# Installs the finished app on the virtual phone and starts the walk.
adb install app/build/outputs/apk/release/app-release.apk || exit 1
adb shell settings put global hide_error_dialogs 1; adb shell settings put system screen_off_timeout 1800000; adb shell svc power stayon true; adb logcat -c
python3 .github/walk.py; R=$?
adb logcat -d -v brief '*:E' AndroidRuntime:E > shots/errors.txt; grep -A30 "FATAL EXCEPTION" shots/errors.txt | head -60
exit $R
