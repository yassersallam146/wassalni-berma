#!/bin/bash
# طلب ييجي والشاشة مقفولة والتطبيق في الخلفية: لازم يرن ويظهر
P=com.wassalni.berma; mkdir -p shots
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant $P android.permission.POST_NOTIFICATIONS
adb logcat -c
adb shell am start -n $P/.MainActivity; sleep 25; adb exec-out screencap -p > shots/1-app.png
adb shell am start -n $P/.MainActivity --es phone 01000000001 --es pass 123456 --es vehicle tuktuk; sleep 15
adb shell input keyevent KEYCODE_HOME; sleep 2; adb exec-out screencap -p > shots/2-home.png
adb shell input keyevent KEYCODE_SLEEP; sleep 20
(cd test && node seed.mjs request); sleep 6
adb exec-out screencap -p > shots/3-ring-locked.png; adb shell dumpsys audio | grep -iE "RINGTONE.*started|state:started" | head -3 | tee shots/audio.txt
adb shell dumpsys power | grep -E "mWakefulness=" | tee shots/power.txt
adb shell am start -n $P/.MainActivity --es hash driver; sleep 4
echo "--- swipe app away / process death"; adb shell input keyevent KEYCODE_HOME; adb shell am kill $P; sleep 3
adb shell dumpsys deviceidle force-idle; sleep 25; (cd test && node seed.mjs request); sleep 20
adb exec-out screencap -p > shots/4-ring-doze.png; adb shell dumpsys deviceidle unforce >/dev/null
# النسخة النهائية نفسها: تفتح من غير أخطاء
adb uninstall $P; adb install app/build/outputs/apk/release/test-signed.apk; adb shell input keyevent KEYCODE_HOME; sleep 2
adb exec-out screencap -p > shots/5-icon.png
adb shell am start -n $P/.MainActivity; sleep 20; adb exec-out screencap -p > shots/6-release.png
adb shell pidof $P | tee shots/release-pid.txt
adb logcat -d -s WB:V AndroidRuntime:E | tee shots/log.txt
echo "RINGS: $(grep -c 'RING ' shots/log.txt)"; test "$(grep -c 'RING ' shots/log.txt)" -ge 1
