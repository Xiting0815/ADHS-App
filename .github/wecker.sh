#!/bin/bash
# Prüft den ganzen Weg der Erinnerung: gesperrtes Handy im Tiefschlaf, App nicht im Speicher, dann klingelt der Wecker.
set -euo pipefail
APP=de.stressapp

fail() {
  echo "::error::$1"
  adb shell dumpsys alarm | grep -A6 "$APP" | head -60 || true
  adb logcat -d -t 400 | grep -iE "stressapp|AndroidRuntime" | tail -60 || true
  exit 1
}

# Nur, was jetzt in der Leiste steht. „dumpsys notification“ enthält auch den Verlauf.
steht_da() { adb shell cmd notification list | tr -d '\r' | grep "|$APP|1|" > /dev/null; }

# Aufruf: klingelt <Uhrzeit HHMM.SS kurz vor der Frage> <Stunde der Frage>
klingelt() {
  adb shell date "$TAG$1" ; sleep 8
  # Der Zeitsprung löst Wecker aus, die dabei in der Vergangenheit landen. Deren Frage wegräumen.
  adb shell am broadcast -n $APP/.reminder.AlarmReceiver -a $APP.SKIP > /dev/null ; sleep 2
  adb shell input keyevent KEYCODE_HOME ; sleep 2
  adb shell input keyevent KEYCODE_SLEEP ; sleep 2
  adb shell am kill $APP ; sleep 1
  [ -z "$(adb shell pidof $APP || true)" ] || fail "Die App läuft noch, der Test wäre nichts wert"
  adb shell dumpsys alarm | grep "$APP.ASK" > /dev/null || fail "Es steht kein Wecker"
  adb shell dumpsys battery unplug
  adb shell dumpsys deviceidle force-idle
  steht_da && fail "Die Frage steht schon vor der Zeit da"
  for _ in $(seq 1 40); do
    if steht_da; then
      echo "Gekommen: $(adb shell date)"
      [ "$(adb shell date +%H | tr -d '\r')" = "$2" ] || fail "Zur falschen Zeit"
      adb shell dumpsys deviceidle unforce > /dev/null
      return
    fi
    sleep 5
  done
  fail "Keine Benachrichtigung nach $1, jetzt ist $(adb shell date)"
}

./gradlew :app:installDebug :app:installDebugAndroidTest
adb root ; adb wait-for-device ; sleep 3
adb shell settings put global auto_time 0
adb shell pm grant $APP android.permission.POST_NOTIFICATIONS
adb shell am instrument -w -e einrichten ja -e class "$APP.SetupTest" $APP.test/androidx.test.runner.AndroidJUnitRunner | tee einrichten.txt
grep -q "^OK" einrichten.txt || fail "Einrichten ging nicht"
adb shell am start -W -n $APP/.MainActivity ; sleep 5
adb shell locksettings set-pin 1111
TAG=$(adb shell 'date -d "@$(($(date +%s) + 86400))" +%m%d' | tr -d '\r')

klingelt 0759.00 08
echo "Und nach einem Update der App:"
adb install -r app/build/outputs/apk/debug/app-debug.apk ; sleep 5
klingelt 0959.00 10
