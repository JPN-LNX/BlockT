#!/bin/bash
# Visite de l'appli dans l'émulateur, dans plusieurs configurations (workflow « Contrôle de l'affichage »).
# Chaque ligne de CONFIGS : nom, langue, taille d'écran (px), densité, taille du texte.
# Les captures et arbres d'accessibilité arrivent dans ui-tour/<nom>/.
set -u
APK=app/build/outputs/apk/debug/app-debug.apk
TEST_APK=app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
OUT=ui-tour
API=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
mkdir -p "$OUT"

CONFIGS="
normal_en en 1080x2400 420 1.0
normal_fr fr 1080x2400 420 1.0
normal_es es 1080x2400 420 1.0
normal_hi hi 1080x2400 420 1.0
normal_zh zh-CN 1080x2400 420 1.0
grand_texte_fr fr 1080x2400 420 1.3
petit_fr fr 720x1280 320 1.0
petit_grand_texte_fr fr 720x1280 320 1.3
petit_grand_texte_hi hi 720x1280 320 1.3
"
# Android 14 et plus : texte jusqu'à 200 %.
if [ "$API" -ge 34 ]; then
  CONFIGS="$CONFIGS
texte_200_fr fr 1080x2400 420 2.0
petit_texte_200_en en 720x1280 320 2.0
"
fi
# Contrôle de compatibilité (classe CompatCheck) : seulement si « only » le désigne (only = compat).
COMPAT=false
if [ -n "${ONLY:-}" ] && echo compat | grep -qE "$ONLY"; then COMPAT=true; fi
if [ -n "${ONLY:-}" ]; then CONFIGS=$(echo "$CONFIGS" | grep -E "$ONLY"); fi

adb install -r -g "$APK" || exit 1
adb install -r -g "$TEST_APK" || exit 1
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0

# Récupère un dossier des fichiers externes de l'appli. À partir d'Android 11, adb n'a plus accès à
# Android/data : on passe alors par run-as (appli de debug), qui lit le dossier avec les droits de l'appli.
pull_files() {
  local dir="/sdcard/Android/data/com.jpnlnx.ct/files/$1"
  adb pull "$dir" "$OUT/" > /dev/null 2>&1 && return 0
  adb exec-out run-as com.jpnlnx.ct tar -c -C "$(dirname "$dir")" "$(basename "$dir")" | tar -x -C "$OUT" && [ -d "$OUT/$(basename "$dir")" ]
}

# Les commandes adb lisent l'entrée standard : la liste passe par le descripteur 3.
while read -r name lang size density font <&3; do
  [ -z "$name" ] && continue
  echo "== $name"
  adb shell wm size "$size"
  adb shell wm density "$density"
  adb shell settings put system font_scale "$font"
  adb shell am force-stop com.jpnlnx.ct
  sleep 2
  adb shell am instrument -w -e lang "$lang" -e tag "$name" -e class com.jpnlnx.ct.UiTour \
    com.jpnlnx.ct.test/androidx.test.runner.AndroidJUnitRunner > "$OUT/$name.log" 2>&1
  tail -3 "$OUT/$name.log"
  pull_files "tour/$name" || echo "pas de captures pour $name"
done 3<<< "$CONFIGS"
if $COMPAT; then
  echo "== compat"
  adb shell am force-stop com.jpnlnx.ct
  adb shell am instrument -w -e class com.jpnlnx.ct.CompatCheck \
    com.jpnlnx.ct.test/androidx.test.runner.AndroidJUnitRunner > "$OUT/compat.log" 2>&1
  tail -3 "$OUT/compat.log"
  pull_files compat || echo "pas de rapport compat"
  cat "$OUT/compat/report.txt" 2>/dev/null
fi
adb shell wm size reset
adb shell wm density reset
adb shell settings put system font_scale 1.0
adb logcat -d -t 3000 > "$OUT/logcat.txt" 2>&1 || true
exit 0
