#!/bin/bash
# Contrôle de mise à jour dans l'émulateur (workflow « Contrôle de mise à jour ») : pour chaque ancien APK publié,
# installation, premier lancement, données fictives (tools/upgrade/fictive_backup.py) mises dans sa base et ses
# paramètres, relevé ; puis installation de l'APK cible par-dessus, lancement, nouveau relevé et comparaison.
# Entrées : apks/<tag>.apk pour chaque tag de OLD_BUILDS et pour TARGET. Résultats dans upgrade-check/.
set -u
PKG=com.jpnlnx.ct
DATA=/data/data/$PKG
OUT=upgrade-check
BACKUP=app/src/test/resources/upgrade/fictive-backup.json
TOOL="python3 tools/upgrade/device_data.py"
mkdir -p "$OUT"
adb root > /dev/null; sleep 3; adb wait-for-device
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0

# Fenêtres de l'interface système (« ne répond pas ») fermées si elles apparaissent.
dismiss() { adb shell input keyevent KEYCODE_ESCAPE > /dev/null 2>&1; }

launch() {
  adb logcat -c
  adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1
  sleep "${1:-20}"
  dismiss
  local pid; pid=$(adb shell pidof $PKG | tr -d '\r')
  local crash; crash=$(adb logcat -d -b crash 2>/dev/null; adb logcat -d 2>/dev/null | grep -E "FATAL EXCEPTION|AndroidRuntime: Process: $PKG")
  adb shell am force-stop $PKG
  if [ -z "$pid" ] || echo "$crash" | grep -q "$PKG"; then echo "$crash" | head -40; return 1; fi
  return 0
}

pull_data() {  # $1 : dossier local
  rm -rf "$1"; mkdir -p "$1"
  adb shell "cd $DATA && tar -cf - databases shared_prefs 2>/dev/null" | tar -xf - -C "$1"
}

push_data() {  # $1 : dossier local
  # Contenu réécrit dans les fichiers existants (cat) : propriétaire et étiquette SELinux de l'appli gardés.
  local owner ctx
  owner=$(adb shell stat -c %u:%g $DATA/databases/ct.db | tr -d '\r')
  ctx=$(adb shell ls -Zd $DATA/databases/ct.db | tr -d '\r' | awk '{print $1}')
  adb shell rm -f $DATA/databases/ct.db-wal $DATA/databases/ct.db-shm $DATA/databases/ct.db-journal
  adb push "$1/databases/ct.db" /data/local/tmp/ct.db > /dev/null
  adb push "$1/shared_prefs/ct.xml" /data/local/tmp/ct.xml > /dev/null
  adb shell "cat /data/local/tmp/ct.db > $DATA/databases/ct.db"
  adb shell "mkdir -p $DATA/shared_prefs && cat /data/local/tmp/ct.xml > $DATA/shared_prefs/ct.xml"
  adb shell "rm -f $DATA/shared_prefs/ct.xml.bak; chown $owner $DATA/shared_prefs $DATA/shared_prefs/ct.xml; chcon $ctx $DATA/shared_prefs $DATA/shared_prefs/ct.xml"
  adb shell rm -f /data/local/tmp/ct.db /data/local/tmp/ct.xml
  adb shell ls -laZ $DATA/databases $DATA/shared_prefs
}

FAILED=0
SUMMARY="$OUT/SUMMARY.txt"
echo "Cible : $TARGET" > "$SUMMARY"
check_one() {  # $1 : tag de l'ancien APK, $2 : dossier des résultats
  local old=$1 dir=$2 crashed backups
  echo "== $old → $TARGET"
  adb uninstall $PKG > /dev/null 2>&1
  adb shell rm -rf /sdcard/Download/PrepareYourself
  if ! adb install "apks/$old.apk" > /dev/null; then echo "  installation de $old impossible"; echo "$old : ÉCHEC (installation)" >> "$SUMMARY"; FAILED=1; return; fi
  launch 25 || echo "  $old plante au premier lancement (sans données)"
  pull_data "$dir/old"
  if [ ! -f "$dir/old/databases/ct.db" ]; then echo "  pas de base créée par $old"; echo "$old : ÉCHEC (pas de base)" >> "$SUMMARY"; FAILED=1; return; fi
  $TOOL inject "$dir/old" "$BACKUP"
  push_data "$dir/old"
  launch 20 || echo "  avertissement : $old plante avec les données fictives (relevé pris quand même)"
  adb exec-out screencap -p > "$dir/avant.png"
  pull_data "$dir/before"; $TOOL dump "$dir/before" "$dir/before.json"
  if ! adb install -r "apks/$TARGET.apk" > "$dir/install.txt" 2>&1; then
    cat "$dir/install.txt"; echo "$old : ÉCHEC (mise à jour refusée)" >> "$SUMMARY"; FAILED=1; return
  fi
  if launch 30; then crashed=0; else crashed=1; echo "  PLANTAGE de $TARGET au premier lancement après la mise à jour"; fi
  adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1; sleep 8
  adb exec-out screencap -p > "$dir/apres.png"
  adb shell am force-stop $PKG
  pull_data "$dir/after"; $TOOL dump "$dir/after" "$dir/after.json"
  backups=$(adb shell ls /sdcard/Download/PrepareYourself 2>/dev/null | tr -d '\r' | tr '\n' ' ')
  [ -n "$backups" ] && echo "  sauvegarde automatique faite avant le nettoyage : $backups"
  if $TOOL compare "$dir/before.json" "$dir/after.json" app/src/main/assets/exercise_board.json core/src/main/kotlin/com/jpnlnx/ct/core/LibraryCleanup.kt && [ $crashed = 0 ]; then
    echo "$old : OK" >> "$SUMMARY"
  else
    echo "$old : ÉCHEC" >> "$SUMMARY"; FAILED=1
  fi
  rm -rf "$dir/old" "$dir/before" "$dir/after"
}

for old in $OLD_BUILDS; do
  dir="$OUT/$old"; mkdir -p "$dir"
  check_one "$old" "$dir" 2>&1 | tee "$dir/log.txt"
  grep -q "^$old : OK" "$SUMMARY" || FAILED=1
done
adb logcat -d -t 3000 > "$OUT/logcat.txt" 2>&1 || true
cat "$SUMMARY"
exit $FAILED
