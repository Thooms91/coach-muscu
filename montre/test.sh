#!/bin/bash
# Parcours réel sur une montre simulée : captures + vérification de la vibration écran éteint
set -x
P=fr.coachmuscu.montre; mkdir -p captures; cd captures
tap(){ for n in 1 2 3 4; do adb shell uiautomator dump /sdcard/u.xml >/dev/null; b=$(adb shell cat /sdcard/u.xml | tr '>' '\n' | grep -E "(text|content-desc)=\"$1" | head -1 | grep -oE 'bounds="[^"]+"' | grep -oE '[0-9]+'); [ -n "$b" ] && break; sleep 1; done; set -- $b; [ -z "$1" ] && { echo "ABSENT"; return 1; }; adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); sleep 1; }
cap(){ adb exec-out screencap -p > $1.png; }
adb install -r ../app/build/outputs/apk/release/app-release.apk
adb shell pm grant $P android.permission.POST_NOTIFICATIONS
adb logcat -c
for k in $(seq 1 20); do
  adb shell input keyevent KEYCODE_WAKEUP; adb shell am start -n $P/.MainActivity; sleep 6
  adb shell uiautomator dump /sdcard/u.xml; adb shell cat /sdcard/u.xml | grep -q "Démarrer la" && break
done
sleep 3; adb shell am start -n $P/.MainActivity; sleep 2; cap 1-accueil
tap "Démarrer"; sleep 2; cap 2-seance
tap "Repos plus long"; tap "Repos 1:45"; sleep 2; cap 3-repos
tap "Ajouter 15"; cap 4-repos-plus; tap "Passer"; sleep 1; cap 5-apres
tap "Superset"; T0=$(date +%s); adb shell input keyevent KEYCODE_SLEEP; sleep 4; adb shell dumpsys power | grep -E "mWakefulness=|coachmuscu"
sleep 19; adb shell dumpsys vibrator_manager > vibration.txt; grep -n "$P" vibration.txt | tail -3
adb shell input keyevent KEYCODE_WAKEUP; sleep 2; cap 6-retour
adb shell am force-stop com.android.nothing; adb shell am kill $P; adb shell am start -W -n $P/.MainActivity; sleep 2; cap 7-reprise
tap "Superset"; sleep 20; cap 8-reparti; sleep 4
tap "Terminer la"; cap 9-fin; tap 'Terminer"'; sleep 2; cap 10-termine
adb shell dumpsys activity services $P | grep -c ServiceRecord > services-restants.txt
adb logcat -d -s AndroidRuntime:E > plantages.txt; cat plantages.txt services-restants.txt
exit 0
