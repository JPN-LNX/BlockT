#!/bin/bash
# Usage malmené dans l'émulateur (workflow « Usage malmené ») : appuis au hasard par milliers, puis stockage
# plein. Résultats dans malmene/ : sortie de chaque passage, journal d'Android, et BILAN.txt.
set -u
APK=app/build/outputs/apk/debug/app-debug.apk
TEST_APK=app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
PKG=com.jpnlnx.ct
OUT=malmene
ACTIONS=${ACTIONS:-700}
mkdir -p "$OUT"
BILAN="$OUT/BILAN.txt"
: > "$BILAN"

adb install -r -g "$APK" || exit 1
adb install -r -g "$TEST_APK" || exit 1
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
# Applis Google de l'image d'émulateur qui plantent ou se bloquent seules en arrière-plan.
for p in com.google.android.gm com.google.android.youtube com.google.android.apps.youtube.music com.android.chrome \
  com.google.android.apps.maps com.google.android.apps.photos com.google.android.apps.messaging com.google.android.googlequicksearchbox; do
  adb shell pm disable-user --user 0 "$p" > /dev/null 2>&1
done

# Instrumentation (dans le processus de l'appli : un plantage l'interrompt, « Process crashed »).
instrument() {
  local name=$1 method=$2; shift 2
  timeout "${LIMIT:-480}" adb shell am instrument -w "$@" -e class "$PKG.Malmene#$method" \
    $PKG.test/androidx.test.runner.AndroidJUnitRunner > "$OUT/$name.txt" 2>&1
  tail -2 "$OUT/$name.txt"
}

# Plantages de l'appli (y compris ceux que son rapport de plantage intercepte) et blocages, d'après le journal.
check() {
  local name=$1 log="$OUT/logcat_$1.txt"
  adb logcat -d > "$log" 2>&1
  local fatal anr crashed
  # Plantage : erreur fatale du processus de l'appli, ou écran de plantage de l'appli ouvert.
  fatal=$(( $(grep -A1 "FATAL EXCEPTION" "$log" | grep -c "Process: $PKG") + $(grep -c "START.*$PKG/.crash.CrashActivity" "$log") ))
  anr=$(grep -c "ANR in $PKG" "$log")
  crashed=$(grep -c "Process crashed" "$OUT/$name.txt" 2>/dev/null)
  echo "$name : plantages $fatal, blocages $anr, instrumentation interrompue ${crashed:-0}, $(grep -c 'Hasard' "$log") actions" | tee -a "$BILAN"
  if [ "$fatal" -gt 0 ]; then
    grep -B12 -A30 "FATAL EXCEPTION" "$log" | grep -E "Hasard|AndroidRuntime" | grep -vE "^--$" | head -60 >> "$BILAN"
    grep -E "Exception|Error" "$log" | grep -E " E (SQLiteDatabase|AndroidRuntime|PrepareYourself)" | sort -u -k6 | head -10 >> "$BILAN"
  fi
  if [ "$anr" -gt 0 ]; then grep -A10 "ANR in $PKG" "$log" | head -24 >> "$BILAN"; fi
}

run() {
  local name=$1; shift
  adb logcat -c
  "$@"
  check "$name"
  adb shell am force-stop $PKG
}

hasard() { instrument "hasard_$1" auHasard -e seed "$1" -e actions "$ACTIONS"; }

monkey() {
  # Appuis bruts du monkey d'Android, en complément (sans s'arrêter sur les plantages d'autres applis).
  timeout 420 adb shell monkey -p $PKG -s "$1" --throttle 60 --pct-syskeys 0 --pct-appswitch 0 \
    --ignore-crashes --ignore-timeouts --ignore-security-exceptions -v "$2" > "$OUT/monkey_$1.txt" 2>&1
  grep -E "Events injected|aborted|crashed" "$OUT/monkey_$1.txt" | tail -2
}

# PARTIE=stockage : seulement le stockage plein (après une correction, pour économiser les minutes).
if [ "${PARTIE:-}" != stockage ]; then
  echo "== Premier lancement (langue, tuto) au hasard"
  ACTIONS=300 run hasard_1 hasard 1
  adb shell pm clear $PKG > /dev/null
fi
instrument preparer preparer

echo "== Stockage plein"
adb shell am force-stop $PKG
adb shell "dd if=/dev/zero of=/data/local/tmp/plein bs=4M > /dev/null 2>&1"
adb shell "dd if=/dev/zero of=/data/local/tmp/plein2 bs=4k > /dev/null 2>&1"
adb shell df -h /data | tee -a "$BILAN"
run stockage_seance instrument stockage_seance stockagePlein
ACTIONS=300 run hasard_stockage hasard 6
relance() { adb shell am start -W -n $PKG/.ui.MainActivity > "$OUT/$1.txt" 2>&1; sleep 8; }
run relance_stockage_plein relance relance_stockage_plein
adb shell rm -f /data/local/tmp/plein /data/local/tmp/plein2
run relance_stockage_libere relance relance_stockage_libere

if [ "${PARTIE:-}" != stockage ]; then
  echo "== Accueil, aperçu, séance, Suivi au hasard"
  for seed in 2 3 4; do run "hasard_$seed" hasard "$seed"; done
  run monkey_5 monkey 5 3000
fi
cat "$BILAN"
exit 0
