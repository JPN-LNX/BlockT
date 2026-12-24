#!/bin/bash
# Séance entière dans l'émulateur (workflow « Séances complètes »), pour un format : appel entrant simulé pendant la
# séance. Avec FORMAT=COUPURE : séance coupée net (processus tué) puis appli rouverte.
# Rapport, captures et journal de la voix dans seances/<format>/.
set -u
FORMAT=${FORMAT:-CIRCUIT}
MINUTES=${MINUTES:-20}
CALL_AT=${CALL_AT:-150}
APK=app/build/outputs/apk/debug/app-debug.apk
TEST_APK=app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
OUT=seances
RUNNER=com.jpnlnx.ct.test/androidx.test.runner.AndroidJUnitRunner
mkdir -p "$OUT"

adb install -r -g "$APK" || exit 1
adb install -r -g "$TEST_APK" || exit 1
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
# Pas de mise en veille de l'émulateur pendant la séance (l'écran est éteint par le test).
adb shell settings put system screen_off_timeout 1800000

pull_files() {
  local dir="/sdcard/Android/data/com.jpnlnx.ct/files/seances/$1"
  adb pull "$dir" "$OUT/" > /dev/null 2>&1 && return 0
  adb exec-out run-as com.jpnlnx.ct tar -c -C "$(dirname "$dir")" "$(basename "$dir")" | tar -x -C "$OUT" && [ -d "$OUT/$1" ]
}

if [ "$FORMAT" = "COUPURE" ]; then
  adb shell am instrument -w -e class com.jpnlnx.ct.SessionRun#startThenDie -e format CIRCUIT -e minutes "$MINUTES" -e tag COUPURE \
    "$RUNNER" > "$OUT/coupure-1.log" 2>&1
  tail -3 "$OUT/coupure-1.log"
  sleep 20
  echo "== services de l'appli 20 s après la coupure"
  adb shell dumpsys activity services com.jpnlnx.ct | grep -E "ServiceRecord|startRequested|restartDelay|crashCount" | head -10
  adb shell am instrument -w -e class com.jpnlnx.ct.SessionRun#afterKill -e tag COUPURE "$RUNNER" > "$OUT/coupure-2.log" 2>&1
  tail -3 "$OUT/coupure-2.log"
else
  # Appel entrant CALL_AT secondes après le lancement : 10 s de sonnerie, décroché, 40 s de conversation, raccroché.
  (
    sleep "$CALL_AT"
    echo "== appel entrant à $(date +%T)"
    adb emu gsm call 0601020304
    sleep 10
    adb emu gsm accept 0601020304
    sleep 40
    adb emu gsm cancel 0601020304
    echo "== appel terminé à $(date +%T)"
  ) &
  adb shell am instrument -w -e class com.jpnlnx.ct.SessionRun#full -e format "$FORMAT" -e minutes "$MINUTES" \
    "$RUNNER" > "$OUT/$FORMAT.log" 2>&1
  tail -3 "$OUT/$FORMAT.log"
  wait
fi
pull_files "$FORMAT" || echo "pas de rapport pour $FORMAT"
echo "=================== RAPPORT $FORMAT"
cat "$OUT/$FORMAT/report.txt" 2>/dev/null
echo "==================="
adb logcat -d -t 4000 > "$OUT/logcat.txt" 2>&1 || true
grep -E "FATAL|AndroidRuntime: " "$OUT/logcat.txt" | head -20
exit 0
