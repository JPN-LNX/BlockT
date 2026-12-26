package com.jpnlnx.ct.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.text.Normalizer

/**
 * Bloc d'un exercice. Force : proposé dans le bloc force (en séries, au niveau 3-4) et aussi dans le circuit,
 * les deux marques se cumulant. Circuit : proposé dans le circuit seulement.
 */
@Serializable
enum class Block(val code: String, val label: String, val badge: String) {
    @SerialName("force") FORCE("force", "Force + circuit", "F"),
    @SerialName("circuit") CIRCUIT("circuit", "Circuit seul", "C");

    companion object {
        /** Valeur absente ou inconnue (sauvegarde v2, ancienne base) : circuit. */
        fun fromCode(code: String?): Block = entries.firstOrNull { it.code == code?.trim()?.lowercase() } ?: CIRCUIT
    }
}

/** Organisation des niveaux du circuit. */
@Serializable
enum class CircuitMode(val label: String) {
    /** Blocs de niveau 1, 2, 3, 4 jusqu'au milieu, puis 4, 3, 2, 1. */
    PYRAMID("Pyramide"),
    /** Facile et difficile alternent dans chaque bloc, l'ordre s'inversant au bloc suivant. */
    ALTERNATE("Alternance facile / difficile"),
    /** Light Training : uniquement des exercices de niveau 1 et 2. */
    LIGHT("Light Training"),
}

/** Format de séance choisi sur l'accueil. */
@Serializable
enum class WorkoutFormat {
    /** Blocs de 4 exercices (haut, bas, core, full body), effort / transition, pause entre blocs. */
    CIRCUIT,
    /** 8 tours de 20 s d'effort et 10 s de repos par exercice, 1 min de repos entre exercices. */
    TABATA,
    /** Chaque minute, un exercice : 4 exercices enchaînés 3 fois (12 min) par bloc. */
    EMOM,
    /** Le plus de tours possible d'un bloc de 4 exercices dans le temps imparti, tours comptés à la main. */
    AMRAP,
    /** Efforts de 20, 30, 40, 50, 50, 40, 30, 20 s, un nouvel exercice à chaque effort. */
    PYRAMID,
    /** HIIT : blocs de 4 exercices faits 2 fois, effort puis récupération (30 s / 30 s de base), pause entre blocs. */
    HIIT,
    /** Mobilité : exercices tagués « mob », mobilité articulaire puis étirements, sans effort intense. */
    MOBILITY,
    /** For Time : chaque bloc de 4 exercices fait 3 fois le plus vite possible, plafond de 10 min, « Fait » à chaque exercice. */
    FOR_TIME,
    /**
     * Endurance douce : efforts longs (60 à 120 s, 90 s de base) d'exercices faciles (niveaux 1-2), enchaînés par la
     * transition sans pause, en blocs de 4 (haut, bas, core, full body) ; une récupération active.
     */
    ENDURANCE,
}

/** Format tel que l'utilisateur le choisit : un [WorkoutFormat], ou Movement Pattern (qui joue au format circuit). */
@Serializable
enum class FormatKey(val format: WorkoutFormat) {
    CIRCUIT(WorkoutFormat.CIRCUIT),
    TABATA(WorkoutFormat.TABATA),
    EMOM(WorkoutFormat.EMOM),
    AMRAP(WorkoutFormat.AMRAP),
    PYRAMID(WorkoutFormat.PYRAMID),
    HIIT(WorkoutFormat.HIIT),
    MOBILITY(WorkoutFormat.MOBILITY),
    FOR_TIME(WorkoutFormat.FOR_TIME),
    MOVEMENT_PATTERN(WorkoutFormat.CIRCUIT),
    ENDURANCE(WorkoutFormat.ENDURANCE);

    companion object {
        fun of(format: WorkoutFormat): FormatKey = entries.first { it != MOVEMENT_PATTERN && it.format == format }
    }
}

/** Réglages de temps propres à chaque format, mémorisés format par format. */
@Serializable
data class FormatTiming(
    val totalMinutes: Int,
    val effortSec: Int,
    val transitionSec: Int,
    val pauseSec: Int,
    val forceEnabled: Boolean,
    val amrapMinutes: Int,
)

/**
 * Réglages de base de chaque format, calés sur une séance de 45 min : 5 min d'échauffement, 4 min de retour au
 * calme, 36 min de partie principale.
 */
object FormatPresets {
    /** Réglages de base de la version 1 (21 décembre 2026, 45 s d'effort), pour passer ceux restés tels quels à la version 2. */
    fun baseV1(key: FormatKey): FormatTiming = when (key) {
        FormatKey.CIRCUIT -> FormatTiming(45, 45, 15, 75, forceEnabled = false, amrapMinutes = 10)
        FormatKey.HIIT, FormatKey.MOBILITY, FormatKey.ENDURANCE -> base(key)
        else -> base(key).copy(effortSec = 45)
    }

    fun base(key: FormatKey): FormatTiming = when (key) {
        // Règle de base : 50 s d'effort, 15 s de transition. 7 blocs (4 × 50 s, 3 × 15 s, 1 min de pause).
        FormatKey.CIRCUIT -> FormatTiming(45, 50, 15, 60, forceEnabled = false, amrapMinutes = 10)
        // 8 × 20 s / 10 s et 1 min entre exercices, imposés : 7 exercices.
        FormatKey.TABATA -> FormatTiming(45, 50, 15, 60, forceEnabled = false, amrapMinutes = 10)
        // Chaque minute 40 s d'effort et 20 s de récupération ; 3 blocs de 12 min sans pause en plus.
        FormatKey.EMOM -> FormatTiming(45, 50, 15, 0, forceEnabled = false, amrapMinutes = 10)
        // 3 AMRAP de 11 min, 1 min 30 de pause.
        FormatKey.AMRAP -> FormatTiming(45, 50, 15, 90, forceEnabled = false, amrapMinutes = 11)
        // 5 pyramides : 15 s de transition, 45 s de pause.
        FormatKey.PYRAMID -> FormatTiming(45, 50, 15, 45, forceEnabled = false, amrapMinutes = 10)
        // 30 s d'effort, 30 s de récupération, blocs de 4 exercices × 2 tours, 1 min de pause : 4 blocs.
        FormatKey.HIIT -> FormatTiming(45, 30, 30, 60, forceEnabled = false, amrapMinutes = 10)
        // 20 min : mobilité articulaire 40 s puis étirements 45 s, 10 s de transition, pas de pause.
        FormatKey.MOBILITY -> FormatTiming(20, 40, 10, 0, forceEnabled = false, amrapMinutes = 10)
        // 3 For Time de 4 exercices × 3 tours, plafond de 10 min, 2 min de repos entre deux.
        FormatKey.FOR_TIME -> FormatTiming(45, 50, 15, 120, forceEnabled = false, amrapMinutes = 10)
        // 45 s / 15 s, pas de pause : 4 tours complets de 9 exercices.
        FormatKey.MOVEMENT_PATTERN -> FormatTiming(45, SessionSettings.MOVEMENT_EFFORT_SEC, SessionSettings.MOVEMENT_TRANSITION_SEC, 0,
            forceEnabled = false, amrapMinutes = 10)
        // 90 s d'effort, 15 s de transition, pas de pause : 5 blocs de 4 exercices faciles (20 exercices).
        FormatKey.ENDURANCE -> FormatTiming(45, SessionSettings.ENDURANCE_EFFORT_SEC, 15, 0, forceEnabled = false, amrapMinutes = 10)
    }
}

/** Retour au calme en fin de séance. */
@Serializable
enum class CooldownMode {
    OFF,
    ON,
    /** Proposé : un bouton « Passer » permet de terminer la séance tout de suite. */
    OFFER,
}

/** Choix des exercices du circuit. */
@Serializable
enum class ExerciseChoice(val label: String) {
    /** Les favoris du matériel coché sont proposés à chaque séance, le reste est tiré au sort. */
    FAVORITES("Favoris"),
    /** Tirage au sort de tous les exercices, favoris compris, sans priorité. */
    RANDOM("Aléatoire"),
}

/** Partie de la séance : échauffement, bloc force, bloc circuit. */
@Serializable
enum class Section(val code: String) {
    @SerialName("warmup") WARMUP("warmup"),
    @SerialName("force") FORCE("force"),
    @SerialName("circuit") CIRCUIT("circuit"),
    @SerialName("cooldown") COOLDOWN("cooldown"),
}

/** Mouvement d'un exercice de force, déduit de la zone et du nom : un tirage, une poussée, un exercice de jambes. */
enum class Movement {
    PULL, PUSH, LEGS, OTHER;

    companion object {
        private val PULL_WORDS = Regex("\\b(row|rows|rowing|pull-?ups?|chin-?ups?|pulldown|pull)\\b", RegexOption.IGNORE_CASE)
        private val PUSH_WORDS = Regex("\\b(push-?ups?|press|dips?)\\b", RegexOption.IGNORE_CASE)
        private val LEG_WORDS = Regex("\\b(squats?|lunges?|deadlifts?|step-?ups?|split)\\b", RegexOption.IGNORE_CASE)

        fun of(e: Exercise): Movement = when {
            e.zone == Zone.LOWER -> LEGS
            PULL_WORDS.containsMatchIn(e.name) -> PULL
            PUSH_WORDS.containsMatchIn(e.name) -> PUSH
            LEG_WORDS.containsMatchIn(e.name) -> LEGS
            else -> OTHER
        }
    }
}

/** Catégorie d'un exercice, telle qu'elle figure dans l'Exercise Board (champ `cat`). */
@Serializable
enum class Category(val code: String, val label: String) {
    BODYWEIGHT("pdc", "Poids du corps"),
    /** Exercices à la barre de traction, au poids du corps ou assistés à l'élastique. */
    BAR("bar", "Bar"),
    WEIGHTS("poids", "Poids"),
    STRAPS("sangles", "Sangles"),
    BAND("elastique", "Élastique"),
    WARMUP("echauffement", "Échauffement"),
    /** Étirements du retour au calme, en fin de séance. */
    COOLDOWN("calme", "Retour au calme");

    /** Échauffement ou retour au calme : hors des blocs de la séance. */
    val isRoutine: Boolean get() = this == WARMUP || this == COOLDOWN

    companion object {
        fun fromCode(code: String): Category? = entries.firstOrNull { it.code == code.trim().lowercase() }

        private val BAR_PREFIX = Regex("^Bar\\b", RegexOption.IGNORE_CASE)

        /**
         * Les anciennes données (Exercise Board, sauvegardes, bases avant la catégorie Bar) rangent les
         * exercices de barre en Poids du corps ou en Élastique, reconnus à leur nom qui commence par « Bar ».
         */
        fun resolve(category: Category, name: String): Category =
            if ((category == BODYWEIGHT || category == BAND) && BAR_PREFIX.containsMatchIn(name.trim())) BAR else category

        /** Accepte le libellé français (avec ou sans accents) ou le code. */
        fun parse(text: String): Category? {
            val key = normalize(text)
            return entries.firstOrNull { normalize(it.label) == key || it.code == key }
                ?: when (key) {
                    "halteres", "kettlebell", "halteres et kettlebell" -> WEIGHTS
                    "trx", "sangles de suspension", "suspensions", "suspension" -> STRAPS
                    "band", "elastiques" -> BAND
                    "warmup", "warm-up" -> WARMUP
                    "cooldown", "cool-down", "etirements", "stretching", "stretch" -> COOLDOWN
                    "barre", "barre de traction", "pull-up bar", "pullup bar" -> BAR
                    "bodyweight" -> BODYWEIGHT
                    else -> null
                }
        }
    }
}

/** Zone travaillée, dans l'ordre d'un bloc (colonne `col` de l'Exercise Board). */
@Serializable
enum class Zone(val number: Int, val label: String) {
    UPPER(1, "Haut"),
    LOWER(2, "Bas"),
    CORE(3, "Core"),
    FULL(4, "Full body");

    companion object {
        fun fromNumber(n: Int): Zone? = entries.firstOrNull { it.number == n }

        fun parse(text: String): Zone? {
            val key = normalize(text)
            key.toIntOrNull()?.let { return fromNumber(it) }
            return when (key) {
                "haut", "haut du corps", "upper" -> UPPER
                "bas", "bas du corps", "lower" -> LOWER
                "core", "gainage" -> CORE
                "full body", "fullbody", "full" -> FULL
                else -> null
            }
        }
    }
}

/** Les 5 cases à cocher de l'accueil. */
@Serializable
enum class Equipment(val label: String) {
    BODYWEIGHT("Poids du corps"),
    WEIGHTS("Poids"),
    /** Case « Bar » : exercices de la catégorie Bar (nom d'enum gardé pour les réglages et sauvegardes existants). */
    PULLUP_BAR("Bar"),
    STRAPS("Sangles"),
    BAND("Élastique");

    fun accepts(e: Exercise): Boolean = when (this) {
        BODYWEIGHT -> e.category == Category.BODYWEIGHT
        PULLUP_BAR -> e.category == Category.BAR
        WEIGHTS -> e.category == Category.WEIGHTS
        STRAPS -> e.category == Category.STRAPS
        BAND -> e.category == Category.BAND
    }
}

@Serializable
data class Exercise(
    val id: Long,
    val name: String,
    val category: Category,
    val zone: Zone,
    val level: Int,
    val cues: List<String> = emptyList(),
    val unilateral: Boolean = false,
    /** Annonce « Halfway! » à la mi-exercice. Désactivée par défaut pour un exercice unilatéral. */
    val halfway: Boolean = !unilateral,
    /** Favori : proposé à chaque séance dont le matériel est coché. */
    val favorite: Boolean = false,
    /** Bloc force ou circuit. Un échauffement reste toujours en circuit (il n'entre dans aucun des deux blocs). */
    val block: Block = Block.CIRCUIT,
    /**
     * Boutons « Trop dur » et « Trop facile », dans une même colonne (un exercice ne peut pas être les deux) :
     * 0 normal ; Trop dur 1 tiré moins souvent, 2 exclu ; Trop facile -1 tiré moins souvent, -2 exclu.
     */
    val tooHard: Int = 0,
    /** Schéma de mouvement principal (NONE pour un échauffement, un étirement ou un exercice d'isolation). */
    val pattern: Pattern = Pattern.NONE,
    /** Schéma secondaire d'un exercice combiné (« Squat to Row » : SQUAT puis PULL_H), NONE sinon. */
    val pattern2: Pattern = Pattern.NONE,
    /** Tag « mob » : exercice de mobilité ou étirement proposé par le format Mobilité. */
    val mob: Boolean = false,
    /**
     * Info écrite par l'utilisateur (bouton Info de la séance), vide sinon : c'est alors la description intégrée
     * à l'APK, dans la langue des infos, qui s'affiche (voir [ExerciseInfo]). Distincte des consignes dites à l'oral.
     */
    val info: String = "",
    /**
     * Hauteur des sangles (exercices aux sangles seulement, NONE ailleurs) : proposée d'après le nom, modifiable
     * dans la fiche de l'exercice. Sert à regrouper les hauteurs dans un bloc et à prévenir des changements.
     */
    val height: StrapHeight = StrapHeight.guess(name, category),
    /** « Pas en ce moment » : écarté du tirage jusqu'à cette date (ms), puis il revient seul ; 0 sinon. */
    val pausedUntil: Long = 0,
) {
    /** Écarté pour quelques jours par « Pas en ce moment ». */
    val pausedNow: Boolean get() = pausedUntil > System.currentTimeMillis()

    /** L'exercice relève du schéma [p], en principal ou en secondaire. */
    fun hasPattern(p: Pattern): Boolean = p != Pattern.NONE && (pattern == p || pattern2 == p)

    /** Schémas attribués automatiquement d'après le nom (règles de [PatternRules]). */
    fun withAutoPatterns(): Exercise = PatternRules.of(name, category).let { copy(pattern = it.pattern, pattern2 = it.pattern2) }

    val isForce: Boolean get() = block == Block.FORCE && !category.isRoutine

    /** Exclu par un second appui sur « Trop dur » ou sur « Trop facile ». */
    val excluded: Boolean get() = markedExcluded || pausedNow

    /** Exclu par « Trop dur » ou « Trop facile » (second appui), hors « Pas en ce moment ». */
    val markedExcluded: Boolean get() = tooHard >= TOO_HARD_EXCLUDED || tooHard <= TOO_EASY_EXCLUDED

    /** Marqué « Trop dur » ou « Trop facile » au premier appui : gardé une fois sur 4 au tirage. */
    val lessOften: Boolean get() = tooHard != 0 && !markedExcluded

    val markedTooEasy: Boolean get() = tooHard < 0

    /** Exercice proposé dans le bloc force : marqué Force et difficile (niveau 3-4). */
    val forForceBlock: Boolean get() = isForce && isHard

    val isHard: Boolean get() = level >= 3

    /**
     * Saut ou impact au sol, écarté en mode appartement : jump, hop, burpee, sprawl, squat thrust, skater (hors
     * Skater Squat), course sur place (hors suspendu à la barre), butt kicks, shuffle (hors Lateral Shuffle Push-Up), sprinter start.
     */
    val impact: Boolean get() = IMPACT.containsMatchIn(name) && !NOT_IMPACT.containsMatchIn(name)

    /** Clé de comparaison des noms : « Spiderman Push-Ups » et « Spider-Man Push-Ups » sont le même exercice. */
    val key: String get() = nameKey(name)
    val isBar: Boolean get() = category == Category.BAR

    /**
     * Matériel demandé en plus de celui de sa catégorie, lu dans le nom : un échauffement « Band … » ou
     * « Bar … » demande l'élastique ou la barre. Les exercices Bar (« Bar Band Assisted … » compris)
     * sortent dès que Bar est cochée.
     */
    val extraEquipment: Set<Equipment>
        get() = buildSet {
            val n = name.trim()
            if (category != Category.BAND && !isBar && BAND_PREFIX.containsMatchIn(n)) add(Equipment.BAND)
            if (!isBar && BAR_PREFIX.containsMatchIn(n)) add(Equipment.PULLUP_BAR)
            if (category != Category.STRAPS && TRX_PREFIX.containsMatchIn(n)) add(Equipment.STRAPS)
            if (category != Category.WEIGHTS && WEIGHT_PREFIX.containsMatchIn(n)) add(Equipment.WEIGHTS)
        }

    /** Tout le matériel demandé par l'exercice est coché. */
    fun availableWith(selected: Collection<Equipment>): Boolean = extraEquipment.all { it in selected }

    companion object {
        const val TOO_HARD_LESS = 1
        const val TOO_HARD_EXCLUDED = 2

        /** Mots d'un exercice à saut ou impact (mode appartement). */
        val IMPACT = Regex("jump|\\bhops?\\b|burpee|sprawl|squat thrust|skater|running|butt kicks|shuffle|sprinter start", RegexOption.IGNORE_CASE)
        val NOT_IMPACT = Regex("skater squat|hanging running|shuffle push", RegexOption.IGNORE_CASE)
        const val TOO_EASY_LESS = -1
        const val TOO_EASY_EXCLUDED = -2

        /** Valeur après un appui sur « Trop dur » : un exercice marqué « Trop facile » repart de 1. */
        fun afterTooHard(current: Int): Int = if (current < 0) TOO_HARD_LESS else (current + 1).coerceAtMost(TOO_HARD_EXCLUDED)

        /** Valeur après un appui sur « Trop facile » : un exercice marqué « Trop dur » repart de -1. */
        fun afterTooEasy(current: Int): Int = if (current > 0) TOO_EASY_LESS else (current - 1).coerceAtLeast(TOO_EASY_EXCLUDED)

        fun nameKey(name: String): String = name.lowercase().filter { it.isLetterOrDigit() }

        private val BAR_PREFIX = Regex("^Bar\\b", RegexOption.IGNORE_CASE)
        private val BAND_PREFIX = Regex("^Band\\b", RegexOption.IGNORE_CASE)
        /** Sangles : « Suspensions … » (anciennement « TRX … »). */
        private val TRX_PREFIX = Regex("^(TRX|Suspensions?)\\b", RegexOption.IGNORE_CASE)
        private val WEIGHT_PREFIX = Regex("^(Dumbbell|Kettlebell)\\b", RegexOption.IGNORE_CASE)
    }
}

/**
 * Réglages choisis sur l'accueil. `split` : pourcentage par matériel coché (total 100).
 * Durée totale = échauffement + bloc force + circuit ; le circuit prend le temps qui reste.
 */
@Serializable
data class SessionSettings(
    val split: Map<Equipment, Int> = mapOf(Equipment.BODYWEIGHT to 100),
    val totalMinutes: Int = 60,
    val effortSec: Int = 50,
    val transitionSec: Int = 15,
    val pauseSec: Int = 90,
    val warmup: Boolean = true,
    /** Niveaux du circuit : pyramide, alternance facile / difficile ou Light Training (niveaux 1-2). */
    val circuitMode: CircuitMode = CircuitMode.PYRAMID,
    /** Favoris proposés en priorité, ou tirage entièrement aléatoire (la rotation reste appliquée). */
    val exerciseChoice: ExerciseChoice = ExerciseChoice.FAVORITES,
    /** Bloc force avant le circuit. */
    val forceEnabled: Boolean = true,
    /** Temps réservé au bloc force (le bloc réel peut être un peu plus court). */
    val forceMinutes: Int = 20,
    val forceExercises: Int = 3,
    /** Tours du tri-set. */
    val forceSets: Int = 4,
    val forceEffortSec: Int = 40,
    /** Repos après chaque exercice du tri-set. */
    val forceRestSec: Int = 40,
    /**
     * Version des valeurs par défaut du bloc force déjà appliquées : 1 (ou absente, réglages enregistrés avant)
     * = séries classiques, 2 = tri-set 3 exercices × 4 tours, 40 s / 40 s.
     */
    val forceDefaults: Int = 1,
    /** Format de la séance ; le bloc force ne s'applique qu'au circuit. */
    val format: WorkoutFormat = WorkoutFormat.CIRCUIT,
    /** Durée d'un AMRAP (bloc de 4 exercices à répéter). */
    val amrapMinutes: Int = 10,
    /**
     * Retour au calme : étirements de 30 s selon les zones travaillées. Désactivé par défaut ici (réglages des tests
     * et anciennes sauvegardes) ; l'appli le propose par défaut (voir Prefs).
     */
    val cooldown: CooldownMode = CooldownMode.OFF,
    /**
     * Zones travaillées dans la partie principale et le bloc force (au moins une). Les blocs gardent 4 exercices :
     * les zones cochées s'y suivent en boucle, dans l'ordre haut, bas, core, full body (Haut + Core : haut, core,
     * haut, core). L'échauffement reste complet ; le retour au calme suit les zones travaillées.
     */
    val zones: Set<Zone> = Zone.entries.toSet(),
    /**
     * Option « Movement Pattern » de l'écran Format : tours de 9 exercices dans l'ordre SQUAT, PULL_V, PUSH_H, HINGE,
     * PULL_H, ROTATION, LUNGE, PUSH_V, CARRY. Cochée, elle impose et verrouille matériel, zones, bloc force, niveaux,
     * choix des exercices, effort et transition (voir [withMovementPattern]).
     */
    val movementPattern: Boolean = false,
    /**
     * Movement Pattern : Poids du corps fait partie des matériels imposés. Décoché, sa part revient aux 4 autres
     * matériels, toujours à parts égales (un exercice Poids du corps ne sort plus qu'en dernier recours).
     */
    val movementBodyweight: Boolean = true,
    /** Réglages remplacés en cochant « Movement Pattern », restaurés en la décochant. */
    val beforeMovementPattern: PatternRestore? = null,
    /** Semaine du programme appliquée à la séance (null hors programme) : niveaux décalés, deload. */
    val program: ProgramWeek? = null,
    /** Réglages de temps laissés par l'utilisateur dans chaque format, repris quand il y revient. */
    val formatMemory: Map<FormatKey, FormatTiming> = emptyMap(),
    /** Version des réglages de base par format déjà appliquée (0 : réglages enregistrés avant). */
    val formatDefaults: Int = 0,
    /** Mode appartement : sauts et impacts écartés de la séance (voir [Exercise.impact]). */
    val quiet: Boolean = false,
    /** Finisher : 4 min de Tabata sur un seul exercice à la fin du circuit (format Circuit seulement, voir [Finisher]). */
    val finisher: Boolean = false,
    /** Durée de l'échauffement : 3, 5 (par défaut) ou 8 min, en exercices de 30 s (6, 10 ou 16). */
    val warmupMinutes: Int = DEFAULT_WARMUP_MINUTES,
) {
    /** Format choisi, Movement Pattern compris. */
    val formatKey: FormatKey get() = if (movementPattern) FormatKey.MOVEMENT_PATTERN else FormatKey.of(format)

    /** Réglages de temps du format en cours. */
    val timing: FormatTiming get() = FormatTiming(totalMinutes, effortSec, transitionSec, pauseSec, forceEnabled, amrapMinutes)

    fun withTiming(t: FormatTiming): SessionSettings = copy(
        totalMinutes = t.totalMinutes, effortSec = t.effortSec, transitionSec = t.transitionSec, pauseSec = t.pauseSec,
        forceEnabled = t.forceEnabled, amrapMinutes = t.amrapMinutes,
    ).withMovementPatternLocks()

    /**
     * Choix d'un format : les réglages de temps du format quitté sont mémorisés, puis ceux du format choisi sont
     * repris (ses réglages de base la première fois). Matériel, zones, niveaux, échauffement… ne changent pas.
     */
    fun withFormatKey(key: FormatKey): SessionSettings {
        if (key == formatKey) return this
        val memory = formatMemory + (formatKey to timing)
        val switched = if (key == FormatKey.MOVEMENT_PATTERN) withMovementPattern(true)
        else withMovementPattern(false).copy(format = key.format)
        return switched.copy(formatMemory = memory).withTiming(memory[key] ?: FormatPresets.base(key))
    }

    /** Bouton « Réglages de base » : le format en cours revient à ses réglages de base. */
    fun withBaseTiming(): SessionSettings =
        copy(formatMemory = formatMemory - formatKey).withTiming(FormatPresets.base(formatKey))

    /** Le format en cours a ses réglages de base. */
    val hasBaseTiming: Boolean get() = timing == FormatPresets.base(formatKey)

    /**
     * Réglages enregistrés avant les réglages de base par format : le format en cours les reçoit une fois.
     * Réglages de base de la version 1 (45 s / 15 s) : ceux restés tels quels passent à la règle 50 s / 15 s.
     */
    fun withCurrentFormatDefaults(): SessionSettings = when {
        formatDefaults >= FORMAT_DEFAULTS -> this
        formatDefaults == 0 -> copy(formatDefaults = FORMAT_DEFAULTS).withBaseTiming()
        else -> {
            val key = formatKey
            val memory = formatMemory.filterNot { (k, t) -> t == FormatPresets.baseV1(k) }
            val s = copy(formatDefaults = FORMAT_DEFAULTS, formatMemory = memory)
            if (timing == FormatPresets.baseV1(key)) s.withTiming(FormatPresets.base(key)) else s
        }
    }

    /**
     * Exercice permis par la séance : niveau autorisé par la semaine du programme (deload : pas de niveau 4 hors
     * échauffement), et sans saut ni impact en mode appartement (échauffement compris).
     */
    fun allows(e: Exercise): Boolean =
        (e.category.isRoutine || e.level <= (program?.maxLevel ?: 4)) && !(quiet && e.impact)

    /** Pyramide de la semaine du programme : niveaux décalés vers le haut, plafonnés en deload. */
    fun programLevels(levels: List<Int>): List<Int> =
        if (circuitMode != CircuitMode.PYRAMID) levels.map { it.coerceAtMost(program?.maxLevel ?: 4) }
        else program?.let { Program.shiftLevels(levels, it.levelShift, it.maxLevel) } ?: levels

    /**
     * Coche ou décoche « Movement Pattern ». Cochée : tous les matériels à parts égales (Poids du corps facultatif,
     * voir [movementBodyweight]), toutes les zones, bloc
     * force désactivé, pyramide de niveaux, tirage entièrement aléatoire, 50 s d'effort, 15 s de transition, format
     * circuit ; les réglages d'avant sont gardés. Décochée : ces réglages reviennent tels qu'ils étaient.
     */
    fun withMovementPattern(on: Boolean): SessionSettings = when {
        on == movementPattern -> this
        on -> copy(
            movementPattern = true,
            beforeMovementPattern = PatternRestore(split, zones, forceEnabled, circuitMode, exerciseChoice, effortSec, transitionSec, format),
        ).withMovementPatternLocks()
        else -> {
            val b = beforeMovementPattern
            if (b == null) copy(movementPattern = false) else copy(
                movementPattern = false, beforeMovementPattern = null,
                split = b.split, zones = b.zones, forceEnabled = b.forceEnabled, circuitMode = b.circuitMode,
                exerciseChoice = b.exerciseChoice, effortSec = b.effortSec, transitionSec = b.transitionSec, format = b.format,
            )
        }
    }

    /** Matériels imposés par « Movement Pattern » : tous, ou tous sauf Poids du corps. */
    val movementEquipment: List<Equipment>
        get() = if (movementBodyweight) Equipment.entries else Equipment.entries - Equipment.BODYWEIGHT

    /** Réglages verrouillés par « Movement Pattern » (rien ne change si l'option est décochée). */
    fun withMovementPatternLocks(): SessionSettings = if (!movementPattern) this else copy(
        split = Split.equal(movementEquipment),
        zones = Zone.entries.toSet(),
        forceEnabled = false,
        circuitMode = CircuitMode.PYRAMID,
        exerciseChoice = ExerciseChoice.RANDOM,
        effortSec = MOVEMENT_EFFORT_SEC,
        transitionSec = MOVEMENT_TRANSITION_SEC,
        format = WorkoutFormat.CIRCUIT,
    )

    /** Zones cochées, dans l'ordre d'un bloc ; toutes si aucune ne l'est. */
    val activeZones: List<Zone> get() = Zone.entries.filter { it in zones }.ifEmpty { Zone.entries }

    /** Toutes les zones sont cochées : séance complète. */
    val allZones: Boolean get() = activeZones.size == Zone.entries.size

    /** Format Mobilité : ni échauffement ni retour au calme en plus, ni bloc force. */
    val mobility: Boolean get() = format == WorkoutFormat.MOBILITY && !movementPattern

    /** Format Endurance douce. */
    val endurance: Boolean get() = format == WorkoutFormat.ENDURANCE && !movementPattern

    /**
     * Endurance douce : niveaux 1-2 seulement (comme Light Training), pas de pause entre blocs, pas de bloc force,
     * effort entre 60 et 120 s.
     */
    fun withEnduranceLocks(): SessionSettings = if (!endurance) this else copy(
        circuitMode = CircuitMode.LIGHT,
        pauseSec = 0,
        forceEnabled = false,
        effortSec = effortSec.coerceIn(ENDURANCE_EFFORT_MIN, ENDURANCE_EFFORT_MAX),
    )

    /** Bloc force réellement joué : seulement en format circuit. */
    val forceActive: Boolean get() = forceEnabled && format == WorkoutFormat.CIRCUIT

    /** Nombre d'exercices de 30 s de l'échauffement. */
    val warmupCount: Int get() = (warmupMinutes.coerceIn(WARMUP_MINUTES.first(), WARMUP_MINUTES.last()) * 60) / SessionGenerator.WARMUP_SEC

    /** Finisher demandé et possible : format Circuit, hors Movement Pattern. */
    val finisherActive: Boolean get() = finisher && format == WorkoutFormat.CIRCUIT && !movementPattern

    val selected: List<Equipment> get() = Equipment.entries.filter { (split[it] ?: 0) > 0 }

    /** Détails du bloc force (exercices, tours, effort, repos) aux valeurs par défaut : rien à signaler sous « Plus d'options ». */
    val hasDefaultForceDetails: Boolean get() =
        forceExercises == 3 && forceSets == 4 && forceEffortSec == 40 && forceRestSec == 40

    /** Réglages enregistrés avant le tri-set (séries classiques) : passage aux valeurs du tri-set, le reste gardé. */
    fun withCurrentForceDefaults(): SessionSettings = if (forceDefaults >= FORCE_DEFAULTS) this else copy(
        forceExercises = 3, forceSets = 4, forceEffortSec = 40, forceRestSec = 40, forceDefaults = FORCE_DEFAULTS,
    )

    companion object {
        const val FORCE_DEFAULTS = 2
        const val FORMAT_DEFAULTS = 2
        const val DEFAULT_WARMUP_MINUTES = 5
        const val MOVEMENT_EFFORT_SEC = 50
        const val MOVEMENT_TRANSITION_SEC = 15
        /** Endurance douce : effort de base, et plage du curseur (pas de 15 s). */
        const val ENDURANCE_EFFORT_SEC = 90
        const val ENDURANCE_EFFORT_MIN = 60
        const val ENDURANCE_EFFORT_MAX = 120
    }
}

/** Réglages d'avant « Movement Pattern », pour les restaurer quand l'option est décochée. */
@Serializable
data class PatternRestore(
    val split: Map<Equipment, Int>,
    val zones: Set<Zone>,
    val forceEnabled: Boolean,
    val circuitMode: CircuitMode,
    val exerciseChoice: ExerciseChoice,
    val effortSec: Int,
    val transitionSec: Int,
    val format: WorkoutFormat,
)

@Serializable
data class PlannedExercise(
    val exercise: Exercise,
    val equipment: Equipment,
    val zone: Zone,
    /** Emplacement difficile (niveau 3-4). */
    val hardSlot: Boolean,
    /** Exercice Poids du corps ajouté en dernier recours alors que Poids du corps n'est pas coché. */
    val complement: Boolean = false,
    /** Partie de la séance : force ou circuit. */
    val section: Section = Section.CIRCUIT,
    /** Niveau du bloc du circuit (pyramide 1 → 4 → 1) ; 0 dans une séance enregistrée avant la pyramide. */
    val level: Int = 0,
    /** Movement Pattern : niveau le plus haut du tour quand il en vise deux (tour « 1-2 ») ; 0 sinon. */
    val levelTo: Int = 0,
    /** Movement Pattern : tour (1…), 0 dans les autres formats. */
    val round: Int = 0,
    /** Movement Pattern : place dans le tour (1 à 9), 0 dans les autres formats. */
    val position: Int = 0,
    /** Movement Pattern : schéma de la place (SQUAT, PULL_V…), NONE dans les autres formats. */
    val pattern: Pattern = Pattern.NONE,
) {
    /** Niveaux visés par la place (Movement Pattern : ceux du tour). */
    val targetLevels: IntRange get() = if (level in 1..4) level..maxOf(level, levelTo) else exercise.level..exercise.level

    /** Niveau visé : celui du bloc, ou à défaut celui de l'exercice. */
    val targetLevel: Int get() = if (level in 1..4) level else exercise.level
}

/** Durées d'échauffement proposées, en minutes. */
val WARMUP_MINUTES = listOf(3, 5, 8)

@Serializable
data class WorkoutPlan(
    val settings: SessionSettings,
    val warmup: List<Exercise>,
    /** Blocs du circuit, de 4 exercices. */
    val blocks: List<List<PlannedExercise>>,
    /** Bloc force, dans l'ordre : des tri-sets de 3 exercices (tirage, poussée, jambes) enchaînés en rotation. */
    val force: List<PlannedExercise> = emptyList(),
    /** Nombre de tours réellement prévu (une série de chaque exercice par tour). */
    val forceSets: Int = 0,
    /** Bloc force demandé, mais aucun exercice Force pour le matériel coché : circuit seul. */
    val forceSkipped: Boolean = false,
    /** Étirements du retour au calme, joués après le dernier bloc. */
    val cooldown: List<Exercise> = emptyList(),
    /** Finisher : l'exercice du Tabata de 4 min joué après le dernier bloc du circuit (null sans finisher). */
    val finisher: PlannedExercise? = null,
) {
    val format: WorkoutFormat get() = settings.format

    /** Séance au format Movement Pattern : [blocks] sont les tours de 9 exercices (le dernier peut être partiel). */
    val movementPattern: Boolean get() = settings.movementPattern

    val blockExercises: List<PlannedExercise> get() = blocks.flatten()

    /** Exercices de la partie principale : bloc force, blocs et finisher. */
    val mainExercises: List<PlannedExercise> get() = force + blockExercises + listOfNotNull(finisher)

    /** Durée du bloc force, transition vers le circuit comprise (0 sans bloc force). */
    fun forceSeconds(): Int = ForceBlock.seconds(force.size, forceSets, settings)

    /** Répartition réelle, en pourcentage arrondi, par matériel effectivement utilisé. */
    fun actualSplit(): Map<Equipment, Int> {
        val all = blockExercises
        if (all.isEmpty()) return emptyMap()
        return Equipment.entries.mapNotNull { eq ->
            val n = all.count { it.equipment == eq }
            if (n == 0) null else eq to Math.round(n * 100f / all.size)
        }.toMap()
    }

    /** Durée prévue : toutes les phases, sans la préparation ni la transition qui suit l'échauffement. */
    fun estimatedSeconds(): Int {
        val afterWarmup = if (warmup.isNotEmpty() && (force.isNotEmpty() || blocks.isNotEmpty())) {
            maxOf(settings.transitionSec, Timeline.GET_READY_SEC)
        } else 0
        return Timeline.totalSeconds(Timeline.build(this)) - Timeline.GET_READY_SEC - afterWarmup
    }
}

internal fun normalize(text: String): String =
    Normalizer.normalize(text.trim().lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .replace(Regex("\\s+"), " ")
