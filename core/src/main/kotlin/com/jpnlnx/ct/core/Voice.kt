package com.jpnlnx.ct.core

/** Langues de l'interface et de la voix. Les noms d'exercices et les conseils techniques restent en anglais. */
enum class AppLanguage(val tag: String, val nativeName: String) {
    EN("en", "English"),
    FR("fr", "Français"),
    ES("es", "Español"),
    ZH("zh-CN", "简体中文"),
    HI("hi", "हिन्दी"),

    /** Arabe, avec les chiffres latins (comme au Maghreb) pour rester cohérent avec les chiffres écrits dans les textes. */
    AR("ar-u-nu-latn", "العربية");

    companion object {
        /** Langue d'un code BCP 47 (« fr-FR », « zh-Hans-CN »…), anglais par défaut. */
        fun fromTag(tag: String?): AppLanguage {
            val lang = tag?.substringBefore('-')?.substringBefore('_')?.lowercase() ?: return EN
            return entries.firstOrNull { it.tag.substringBefore('-') == lang } ?: EN
        }
    }
}

/** Une annonce : le texte et s'il doit être dit par une voix anglaise (conseil technique). */
data class Spoken(val text: String, val english: Boolean = false)

/** Phrases dites par la voix, dans la langue de l'interface. */
data class Phrases(
    val getReady: String,
    val next: (String) -> String,
    val go: (String) -> String,
    val rest: String,
    val restBack: (Int) -> String,
    val breakBack: (Int) -> String,
    val nextRound: (String, Int) -> String,
    val round: (Int) -> String,
    val strengthBlock: String,
    val circuitBlock: String,
    val halfway: String,
    val switchIn3: String,
    val complete: String,
    val minute: (Int) -> String,
    val amrap: (Int) -> String,
    val oneMinuteLeft: String,
    val coolDown: String,
    val switchSides: String,
    /** For Time : annonce du départ (tours, plafond en minutes). */
    val forTime: (Int, Int) -> String,
    /** For Time : exercice et répétitions visées (par côté si unilatéral). */
    val reps: (String, Int, Boolean) -> String,
    /** For Time : gainage ou porté chronométré. */
    val hold: (String, Int) -> String,
    val timeCap: String,
    /** For Time terminé : minutes et secondes. */
    val forTimeDone: (Int, Int) -> String,
    /** Hauteur des sangles à régler avant l'exercice suivant. */
    val straps: (StrapHeight) -> String,
    /** Repères de séance : moitié de la séance passée, dernier bloc, dernier tour (Movement Pattern), dernier exercice. */
    val workoutHalfway: String,
    val lastBlock: String,
    val lastRound: String,
    val lastExercise: String,
    /** Finisher : annoncé avant le Tabata de fin de circuit. */
    val finisher: String,
    /** Reprise après une pause : « Resume », puis getReady, puis ce « Go » quand le chrono repart. */
    val resume: String,
    val resumeGo: String,
    /** Encouragement aux trois quarts du dernier effort de chaque bloc (ou tour), entre « Halfway! » et le 3, 2, 1. */
    val keepItUp: String,
) {
    companion object {
        val EN = Phrases(
            getReady = "Get ready.",
            next = { "Next: $it" },
            go = { "$it, go!" },
            rest = "Rest.",
            restBack = { "Rest. Back in $it seconds" },
            breakBack = { "Rest. Break, back in $it seconds" },
            nextRound = { n, r -> "Next: $n, round $r" },
            round = { "Round $it. " },
            strengthBlock = "Strength block. ",
            circuitBlock = "Circuit block. ",
            halfway = "Halfway!",
            switchIn3 = "Switch in 3",
            complete = Timeline.WORKOUT_COMPLETE,
            minute = { "Minute $it. " },
            amrap = { "AMRAP, $it minutes. As many rounds as possible. Go!" },
            oneMinuteLeft = "One minute left",
            coolDown = "Cool down. ",
            switchSides = "Switch sides",
            forTime = { r, c -> "For time. $r rounds, $c minute cap. Go!" },
            reps = { n, r, side -> "$n, $r reps" + if (side) " each side" else "" },
            hold = { n, s -> "$n, $s seconds" },
            timeCap = "Time cap",
            forTimeDone = { m, s -> "Done in $m minutes $s" },
            straps = { mapOf(StrapHeight.LOW to "Straps low.", StrapHeight.MID to "Straps mid-height.", StrapHeight.HIGH to "Straps high.")[it].orEmpty() },
            workoutHalfway = "Halfway through the workout.",
            lastBlock = "Last block. ",
            lastRound = "Last round. ",
            lastExercise = "Last exercise. ",
            finisher = "Finisher. ",
            resume = "Welcome back.",
            resumeGo = "Go!",
            keepItUp = "Keep it up!",
        )

        val FR = Phrases(
            getReady = "Préparez-vous.",
            next = { "Suivant : $it" },
            go = { "$it, c'est parti !" },
            rest = "Repos.",
            restBack = { "Repos. Reprise dans $it secondes" },
            breakBack = { "Repos. Pause, reprise dans $it secondes" },
            nextRound = { n, r -> "Suivant : $n, tour $r" },
            round = { "Tour $it. " },
            strengthBlock = "Bloc force. ",
            circuitBlock = "Bloc circuit. ",
            halfway = "À mi-parcours !",
            switchIn3 = "Changement dans 3",
            complete = "Séance terminée",
            minute = { "Minute $it. " },
            amrap = { "AMRAP de $it minutes. Le plus de tours possible. C'est parti !" },
            oneMinuteLeft = "Plus qu'une minute",
            coolDown = "Retour au calme. ",
            switchSides = "Changez de côté",
            forTime = { r, c -> "For time. $r tours, $c minutes maximum. C'est parti !" },
            reps = { n, r, side -> "$n, $r répétitions" + if (side) " de chaque côté" else "" },
            hold = { n, s -> "$n, $s secondes" },
            timeCap = "Temps écoulé",
            forTimeDone = { m, s -> "Terminé en $m minutes $s" },
            straps = { mapOf(StrapHeight.LOW to "Sangles en bas.", StrapHeight.MID to "Sangles à mi-hauteur.", StrapHeight.HIGH to "Sangles en haut.")[it].orEmpty() },
            workoutHalfway = "Moitié de la séance.",
            lastBlock = "Dernier bloc. ",
            lastRound = "Dernier tour. ",
            lastExercise = "Dernier exercice. ",
            finisher = "Finisher. ",
            resume = "Reprise.",
            resumeGo = "C'est parti !",
            keepItUp = "Continuez comme ça !",
        )

        val ES = Phrases(
            getReady = "Prepárate.",
            next = { "Siguiente: $it" },
            go = { "$it, ¡vamos!" },
            rest = "Descanso.",
            restBack = { "Descanso. Volvemos en $it segundos" },
            breakBack = { "Descanso. Pausa, volvemos en $it segundos" },
            nextRound = { n, r -> "Siguiente: $n, ronda $r" },
            round = { "Ronda $it. " },
            strengthBlock = "Bloque de fuerza. ",
            circuitBlock = "Bloque de circuito. ",
            halfway = "¡Mitad!",
            switchIn3 = "Cambio en 3",
            complete = "Entrenamiento terminado",
            minute = { "Minuto $it. " },
            amrap = { "AMRAP de $it minutos. Todas las rondas que puedas. ¡Vamos!" },
            oneMinuteLeft = "Queda un minuto",
            coolDown = "Vuelta a la calma. ",
            switchSides = "Cambia de lado",
            forTime = { r, c -> "For time. $r rondas, máximo $c minutos. ¡Vamos!" },
            reps = { n, r, side -> "$n, $r repeticiones" + if (side) " por lado" else "" },
            hold = { n, s -> "$n, $s segundos" },
            timeCap = "Tiempo agotado",
            forTimeDone = { m, s -> "Terminado en $m minutos $s" },
            straps = { mapOf(StrapHeight.LOW to "Correas abajo.", StrapHeight.MID to "Correas a media altura.", StrapHeight.HIGH to "Correas arriba.")[it].orEmpty() },
            workoutHalfway = "Mitad del entrenamiento.",
            lastBlock = "Último bloque. ",
            lastRound = "Última ronda. ",
            lastExercise = "Último ejercicio. ",
            finisher = "Finisher. ",
            resume = "Reanudamos.",
            resumeGo = "¡Vamos!",
            keepItUp = "¡Sigue así!",
        )

        val ZH = Phrases(
            getReady = "准备。",
            next = { "下一个：$it" },
            go = { "$it，开始！" },
            rest = "休息。",
            restBack = { "休息。${it}秒后继续" },
            breakBack = { "休息。暂停，${it}秒后继续" },
            nextRound = { n, r -> "下一个：$n，第${r}轮" },
            round = { "第${it}轮。" },
            strengthBlock = "力量训练。",
            circuitBlock = "循环训练。",
            halfway = "已过一半！",
            switchIn3 = "3秒后换边",
            complete = "训练完成",
            minute = { "第${it}分钟。" },
            amrap = { "AMRAP，${it}分钟，尽可能多做几轮。开始！" },
            oneMinuteLeft = "还剩一分钟",
            coolDown = "放松整理。",
            switchSides = "换边",
            forTime = { r, c -> "计时完成：${r}轮，最多${c}分钟。开始！" },
            reps = { n, r, side -> "$n，${r}次" + if (side) "，每侧" else "" },
            hold = { n, s -> "$n，${s}秒" },
            timeCap = "时间到",
            forTimeDone = { m, s -> "用时${m}分${s}秒" },
            straps = { mapOf(StrapHeight.LOW to "悬挂带调低。", StrapHeight.MID to "悬挂带调到中间。", StrapHeight.HIGH to "悬挂带调高。")[it].orEmpty() },
            workoutHalfway = "训练已过半。",
            lastBlock = "最后一组。",
            lastRound = "最后一轮。",
            lastExercise = "最后一个动作。",
            finisher = "终极冲刺。",
            resume = "继续。",
            resumeGo = "开始！",
            keepItUp = "坚持住！",
        )

        val HI = Phrases(
            getReady = "तैयार हो जाइए।",
            next = { "अगला: $it" },
            go = { "$it, शुरू!" },
            rest = "आराम।",
            restBack = { "आराम। $it सेकंड में फिर शुरू" },
            breakBack = { "आराम। ब्रेक, $it सेकंड में फिर शुरू" },
            nextRound = { n, r -> "अगला: $n, राउंड $r" },
            round = { "राउंड $it। " },
            strengthBlock = "स्ट्रेंथ ब्लॉक। ",
            circuitBlock = "सर्किट ब्लॉक। ",
            halfway = "आधा हो गया!",
            switchIn3 = "3 में साइड बदलें",
            complete = "वर्कआउट पूरा",
            minute = { "मिनट $it। " },
            amrap = { "AMRAP, $it मिनट। जितने हो सकें उतने राउंड। शुरू!" },
            oneMinuteLeft = "एक मिनट बाकी",
            coolDown = "कूल डाउन। ",
            switchSides = "साइड बदलें",
            forTime = { r, c -> "फ़ॉर टाइम। $r राउंड, ज़्यादा से ज़्यादा $c मिनट। शुरू!" },
            reps = { n, r, side -> "$n, $r रेप्स" + if (side) " हर तरफ़" else "" },
            hold = { n, s -> "$n, $s सेकंड" },
            timeCap = "समय समाप्त",
            forTimeDone = { m, s -> "$m मिनट $s सेकंड में पूरा" },
            straps = { mapOf(StrapHeight.LOW to "स्ट्रैप्स नीचे करें।", StrapHeight.MID to "स्ट्रैप्स बीच की ऊँचाई पर करें।", StrapHeight.HIGH to "स्ट्रैप्स ऊपर करें।")[it].orEmpty() },
            workoutHalfway = "आधा वर्कआउट पूरा।",
            lastBlock = "आख़िरी ब्लॉक। ",
            lastRound = "आख़िरी राउंड। ",
            lastExercise = "आख़िरी एक्सरसाइज़। ",
            finisher = "फ़िनिशर। ",
            resume = "फिर से शुरू।",
            resumeGo = "शुरू!",
            keepItUp = "ऐसे ही जारी रखें!",
        )

        val AR = Phrases(
            getReady = "استعد.",
            next = { "التالي: $it" },
            go = { "$it، انطلق!" },
            rest = "راحة.",
            restBack = { "راحة. نعود بعد $it ثانية" },
            breakBack = { "راحة. استراحة، نعود بعد $it ثانية" },
            nextRound = { n, r -> "التالي: $n، الجولة $r" },
            round = { "الجولة $it. " },
            strengthBlock = "مجموعة القوة. ",
            circuitBlock = "التمرين الدائري. ",
            halfway = "المنتصف!",
            switchIn3 = "بدّل الجانب بعد 3",
            complete = "انتهت الحصة",
            minute = { "الدقيقة $it. " },
            amrap = { "AMRAP، $it دقيقة. أكبر عدد ممكن من الجولات. انطلق!" },
            oneMinuteLeft = "بقيت دقيقة واحدة",
            coolDown = "التهدئة. ",
            switchSides = "بدّل الجانب",
            forTime = { r, c -> "For Time. $r جولات، بحد أقصى $c دقيقة. انطلق!" },
            reps = { n, r, side -> "$n، $r تكرارًا" + if (side) " لكل جانب" else "" },
            hold = { n, s -> "$n، $s ثانية" },
            timeCap = "انتهى الوقت",
            forTimeDone = { m, s -> "أُنجز في $m دقيقة و$s ثانية" },
            straps = { mapOf(StrapHeight.LOW to "اخفض الأحزمة.", StrapHeight.MID to "اضبط الأحزمة على ارتفاع متوسط.", StrapHeight.HIGH to "ارفع الأحزمة.")[it].orEmpty() },
            workoutHalfway = "انتصف التمرين.",
            lastBlock = "الكتلة الأخيرة. ",
            lastRound = "الجولة الأخيرة. ",
            lastExercise = "التمرين الأخير. ",
            finisher = "التمرين الختامي. ",
            resume = "استئناف.",
            resumeGo = "انطلق!",
            keepItUp = "واصل هكذا!",
        )

        fun of(language: AppLanguage): Phrases = when (language) {
            AppLanguage.EN -> EN
            AppLanguage.FR -> FR
            AppLanguage.ES -> ES
            AppLanguage.ZH -> ZH
            AppLanguage.HI -> HI
            AppLanguage.AR -> AR
        }
    }
}
