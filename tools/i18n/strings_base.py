# Textes de l'interface : clé -> (anglais, français, espagnol, chinois simplifié, hindi, arabe).
# Les noms d'exercices restent en anglais. Générer les fichiers res/values*/strings.xml avec :
#   python3 tools/i18n/generate.py
S = {}
def t(key, en, fr, es, zh, hi, ar):
    assert key not in S, key
    S[key] = (en, fr, es, zh, hi, ar)

t("app_name", "PY (Workout)", "PY (Workout)", "PY (Workout)", "PY (Workout)", "PY (Workout)", "PY (Workout)")
# Phases
t("phase_get_ready", "Get ready", "Préparation", "Preparación", "准备", "तैयारी", "استعد")
t("phase_warmup", "Warm-up", "Échauffement", "Calentamiento", "热身", "वार्म-अप", "الإحماء")
t("phase_effort", "Effort", "Effort", "Esfuerzo", "运动", "मेहनत", "جهد")
t("phase_transition", "Transition", "Transition", "Transición", "过渡", "बदलाव", "انتقال")
t("phase_pause", "Break", "Pause", "Pausa", "暂停", "ब्रेक", "استراحة")
t("phase_rest", "Rest", "Repos", "Descanso", "休息", "आराम", "راحة")
t("phase_amrap", "AMRAP", "AMRAP", "AMRAP", "AMRAP", "AMRAP", "AMRAP")
t("phase_cooldown", "Cool-down", "Retour au calme", "Vuelta a la calma", "放松整理", "कूल डाउन", "التهدئة")
# Zones, matériel, catégories
t("zone_upper", "Upper body", "Haut", "Tren superior", "上肢", "ऊपरी शरीर", "الجزء العلوي")
t("zone_lower", "Lower body", "Bas", "Tren inferior", "下肢", "निचला शरीर", "الجزء السفلي")
t("zone_core", "Core", "Core", "Core", "核心", "कोर", "الجذع")
t("zone_full", "Full body", "Full body", "Cuerpo completo", "全身", "पूरा शरीर", "الجسم كاملًا")
t("eq_bodyweight", "Bodyweight", "Poids du corps", "Peso corporal", "自重", "बॉडीवेट", "وزن الجسم")
t("eq_weights", "Weights", "Poids", "Pesas", "哑铃/壶铃", "वज़न", "الأثقال")
t("eq_bar", "Bar", "Bar", "Barra", "单杠", "बार", "العقلة")
t("eq_straps", "Straps", "Sangles", "Correas", "悬挂带", "स्ट्रैप्स", "أحزمة التعليق")
t("eq_band", "Band", "Élastique", "Banda elástica", "弹力带", "बैंड", "الحبل المطاطي")
t("cat_warmup", "Warm-up", "Échauffement", "Calentamiento", "热身", "वार्म-अप", "الإحماء")
t("cat_cooldown", "Cool-down", "Retour au calme", "Vuelta a la calma", "放松整理", "कूल डाउन", "التهدئة")
# Formats
t("format_circuit", "Circuit", "Circuit", "Circuito", "循环", "सर्किट", "دائري")
t("format_tabata", "Tabata", "Tabata", "Tabata", "Tabata", "टबाटा", "تاباتا")
t("format_emom", "EMOM", "EMOM", "EMOM", "EMOM", "EMOM", "EMOM")
t("format_amrap", "AMRAP", "AMRAP", "AMRAP", "AMRAP", "AMRAP", "AMRAP")
t("format_pyramid", "Time pyramid", "Pyramide de temps", "Pirámide de tiempo", "时间金字塔", "टाइम पिरामिड", "هرم زمني")
t("mode_pyramid", "Level pyramid", "En pyramide", "En pirámide", "难度金字塔", "लेवल पिरामिड", "هرم المستويات")
t("mode_alternate", "Easy / hard alternating", "En alternance facile / difficile", "Alternando fácil / difícil", "易难交替", "आसान / कठिन बारी-बारी", "تناوب سهل / صعب")
t("mode_light", "Light Training", "Light Training", "Light Training", "轻松训练", "लाइट ट्रेनिंग", "تمرين خفيف")
# Niveaux et durées
t("level_easy_n", "Easy %1$d", "Facile %1$d", "Fácil %1$d", "简单 %1$d", "आसान %1$d", "سهل %1$d")
t("level_hard_n", "Hard %1$d", "Difficile %1$d", "Difícil %1$d", "困难 %1$d", "कठिन %1$d", "صعب %1$d")
t("dur_h_min", "%1$d h %2$02d", "%1$d h %2$02d", "%1$d h %2$02d", "%1$d小时%2$02d分", "%1$d घं %2$02d मि", "%1$d س %2$02d")
t("dur_min", "%1$d min", "%1$d min", "%1$d min", "%1$d分钟", "%1$d मिनट", "%1$d د")
t("dur_s", "%1$d s", "%1$d s", "%1$d s", "%1$d秒", "%1$d सेकंड", "%1$d ث")
t("dur_min_s", "%1$d min %2$02d", "%1$d min %2$02d", "%1$d min %2$02d", "%1$d分%2$02d秒", "%1$d मि %2$02d से", "%1$d د %2$02d")
# Service et notification
t("notif_channel", "Workout in progress", "Séance en cours", "Entrenamiento en curso", "训练进行中", "वर्कआउट जारी है", "تمرين جارٍ")
t("paused_lower", "paused", "en pause", "en pausa", "已暂停", "रुका हुआ", "متوقف مؤقتًا")
t("next_name", "Next: %1$s", "Suivant : %1$s", "Siguiente: %1$s", "下一个：%1$s", "अगला: %1$s", "التالي: %1$s")
t("resume", "Resume", "Reprendre", "Reanudar", "继续", "फिर शुरू करें", "استئناف")
t("pause", "Pause", "Pause", "Pausa", "暂停", "रोकें", "إيقاف مؤقت")
t("skip", "Skip", "Passer", "Saltar", "跳过", "छोड़ें", "تخطٍّ")
t("backup_write_failed", "Could not write the file", "Impossible d'écrire le fichier", "No se pudo escribir el archivo", "无法写入文件", "फ़ाइल नहीं लिखी जा सकी", "تعذّرت كتابة الملف")
t("backup_not_blockt", "This file is not a Prepare Yourself backup", "Ce fichier n'est pas une sauvegarde Prepare Yourself", "Este archivo no es una copia de seguridad de Prepare Yourself", "此文件不是 Prepare Yourself 备份", "यह फ़ाइल Prepare Yourself बैकअप नहीं है", "هذا الملف ليس نسخة احتياطية من Prepare Yourself")
