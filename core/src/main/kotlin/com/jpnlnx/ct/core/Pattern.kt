package com.jpnlnx.ct.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Schéma de mouvement d'un exercice. Les échauffements et étirements restent en NONE, sauf modification manuelle ;
 * les exercices de la bibliothèque que les règles ne classent pas reçoivent un schéma forcé (voir PatternRules).
 */
@Serializable
enum class Pattern(val code: String, val badge: String, val label: String) {
    @SerialName("squat") SQUAT("squat", "SQ", "Squat"),
    @SerialName("hinge") HINGE("hinge", "HI", "Hinge"),
    @SerialName("lunge") LUNGE("lunge", "LU", "Lunge"),
    @SerialName("push_h") PUSH_H("push_h", "PH", "Poussée horizontale"),
    @SerialName("push_v") PUSH_V("push_v", "PV", "Poussée verticale"),
    @SerialName("pull_h") PULL_H("pull_h", "RH", "Tirage horizontal"),
    @SerialName("pull_v") PULL_V("pull_v", "RV", "Tirage vertical"),
    /**
     * Suspendu à la barre, bras tendus (31 décembre 2026) : tenir, gainer ou bouger les jambes, sans traction. Nommé
     * « Hang » dans toutes les langues à alphabet latin, pour ne pas le confondre avec les sangles (« Suspensions … »).
     */
    @SerialName("hang") HANG("hang", "HG", "Hang"),
    /**
     * Motion (31 décembre 2026, choix de JPN, un verbe comme les autres schémas) : porter une charge en marchant
     * (carry) et se déplacer au sol à quatre pattes (crawl). Valeur stockée « carry » gardée, pour les sauvegardes
     * et l'historique.
     */
    @SerialName("carry") CARRY("carry", "MO", "Motion"),
    @SerialName("rotation") ROTATION("rotation", "CO", "Core"),
    @SerialName("none") NONE("none", "", "Aucun");

    /**
     * Nom affiché dans l'interface : celui de l'enum (« SQUAT », « PULL_V »…), sauf ROTATION, affiché « CORE »
     * (22 décembre 2026 : le schéma regroupe surtout des gainages qui résistent au mouvement). La valeur stockée
     * reste [code] (« rotation »), pour garder les sauvegardes et l'historique compatibles.
     */
    val displayName: String get() = when (this) {
        ROTATION -> "CORE"
        CARRY -> "MOTION"
        else -> name
    }

    /** Nom détaillé, affiché seulement dans la fiche d'un exercice. */
    val detailName: String get() = if (this == ROTATION) "Core (rotation, anti-rotation, anti-extension)" else displayName

    companion object {
        /** Valeur lue en base ou dans un fichier (minuscules, ou nom de l'enum) ; inconnue ou absente : null. */
        fun fromCode(code: String?): Pattern? {
            val c = code?.trim()?.lowercase() ?: return null
            return entries.firstOrNull { it.code == c || it.name.lowercase() == c }
        }

        /**
         * Ordre fixe d'un tour du format Movement Pattern. HANG (31 décembre 2026) est loin de PULL_V, pour ménager la
         * poigne, et séparé de CARRY par PUSH_V.
         */
        val ROUND = listOf(SQUAT, PULL_V, PUSH_H, HINGE, PULL_H, ROTATION, LUNGE, HANG, PUSH_V, CARRY)

        /** Tour pour ces matériels : sans la barre, la place HANG est retirée (tour de 9, sans trou). */
        fun round(selected: List<Equipment>): List<Pattern> =
            if (Equipment.PULLUP_BAR in selected) ROUND else ROUND - HANG
    }
}

/** Schéma principal et secondaire (exercices combinés, ex. « Squat to Row » : SQUAT + PULL_H). */
data class Patterns(val pattern: Pattern, val pattern2: Pattern = Pattern.NONE)

/**
 * Attribution automatique du schéma de mouvement à partir du nom (insensible à la casse), utilisée à la migration
 * de la base et à l'import d'un fichier sans ces champs. Les règles sont essayées dans l'ordre, la première qui
 * correspond l'emporte. Un nom combiné « A to B » donne le schéma de A et, en secondaire, celui de B.
 */
object PatternRules {
    private class Rule(val pattern: Pattern, terms: List<String>) {
        val regex = Regex(terms.joinToString("|", "\\b(?:", ")") { termRegex(it) }, RegexOption.IGNORE_CASE)
    }

    /** Espace ou tiret interchangeables, pluriel et forme en -ing acceptés (« rows », « hanging », « flies »). */
    private fun termRegex(term: String): String {
        val words = term.split(' ', '-').filter { it.isNotEmpty() }
        val body = words.joinToString("[\\s-]?") { w -> if (w == "fly") "fl(?:y|ies)" else Regex.escape(w) }
        return "$body(?:s|es|ing)?\\b"
    }

    /** « Side plank with hip dips » : gainage, pas une poussée (« dips »). */
    private val HIP_DIPS = Regex("\\bhip[\\s-]+dips?\\b", RegexOption.IGNORE_CASE)
    /** « Hang clean », « hang snatch », « hang high pull » : départ suspendu d'un mouvement olympique, pas une suspension. */
    private val HANG_START = Regex("\\bhang[\\s-]+(?:power[\\s-]+)?(?:clean|snatch|high[\\s-]+pull)", RegexOption.IGNORE_CASE)
    private val HANG = Regex("\\bhang(?:s|ing)?\\b", RegexOption.IGNORE_CASE)

    private val CARRY = Rule(Pattern.CARRY, listOf("carry", "walk with load", "farmer", "around the world walk"))
    private val PULL_V = Rule(Pattern.PULL_V, listOf("pull-up", "pullup", "chin-up", "chinup", "pulldown", "pull down", "lock-off", "scapular pull"))
    private val PULL_H = Rule(Pattern.PULL_H, listOf("row", "face pull", "pull-apart", "reverse fly", "rear delt", "y fly", "t fly", "w fly", "high pull"))
    private val PUSH_V = Rule(Pattern.PUSH_V, listOf(
        "shoulder press", "overhead press", "strict press", "push press", "arnold press", "bottoms-up press", "wall walk",
        "handstand", "pike push", "clean and press", "thruster", "to press",
    ))
    private val PUSH_H = Rule(Pattern.PUSH_H, listOf("push-up", "push up", "pushup", "chest press", "floor press", "chest fly", "dips", "dip", "planche lean"))
    private val HINGE = Rule(Pattern.HINGE, listOf(
        "deadlift", "swing", "hip hinge", "good morning", "glute bridge", "hip press", "hip thrust", "hamstring curl", "clean", "snatch",
    ))
    private val LUNGE = Rule(Pattern.LUNGE, listOf("lunge", "split squat", "bulgarian", "step-up", "step up", "pistol", "shrimp", "skater", "curtsy", "cossack"))
    private val SQUAT = Rule(Pattern.SQUAT, listOf("squat"))
    private val ROTATION = Rule(Pattern.ROTATION, listOf(
        "pallof", "woodchop", "wood chop", "rotation", "twist", "side plank", "anti-rotation", "windmill", "get-up", "getup", "renegade",
        "plank", "dead bug", "bird dog", "hollow", "superman", "fallout", "body saw", "mountain climber", "knee tuck", "leg raise",
        "crunch", "sit-up", "situp", "v-up", "boat",
    ))

    /**
     * Schémas forcés (20 décembre 2026) : les exercices que les règles laissaient sans schéma reçoivent le plus
     * proche (curls : tirage horizontal, extensions triceps : poussée, élévations : poussée verticale, marches à
     * quatre pattes : carry, travail de hanche au sol : hinge, gainage : rotation…). Clé : nom sans casse ni ponctuation.
     */
    private val FORCED: Map<String, Patterns> = mapOf(
        "2legscircles" to Patterns(Pattern.ROTATION, Pattern.NONE), // 2 Legs Circles
        "4legshold" to Patterns(Pattern.ROTATION, Pattern.NONE), // 4 Legs Hold
        "bandcurl" to Patterns(Pattern.PULL_H, Pattern.NONE), // Band Curl
        "bandhammercurl" to Patterns(Pattern.PULL_H, Pattern.NONE), // Band Hammer Curl
        "bandkneelingsidebend" to Patterns(Pattern.ROTATION, Pattern.NONE), // Band Kneeling Side Bend
        "bandlateralwalk" to Patterns(Pattern.ROTATION, Pattern.NONE), // Band Lateral Walk
        "bandoverheadtricepextension" to Patterns(Pattern.PUSH_V, Pattern.NONE), // Band Overhead Tricep Extension
        "bandpendulum" to Patterns(Pattern.ROTATION, Pattern.NONE), // Band Pendulum
        "barbandassistedtoestobar" to Patterns(Pattern.ROTATION, Pattern.NONE), // Bar Band Assisted Toes-to-Bar
        "barbandassistedtoestoceiling" to Patterns(Pattern.ROTATION, Pattern.NONE), // Bar Band Assisted Toes-to-Ceiling
        "barhold" to Patterns(Pattern.HANG, Pattern.NONE), // Bar Hold
        "barscapularpullups" to Patterns(Pattern.HANG, Pattern.NONE), // Bar Scapular Pull-ups (bras tendus : suspension active)
        "bearwalk" to Patterns(Pattern.CARRY, Pattern.NONE), // Bear Walk
        "beartobreakdancer" to Patterns(Pattern.ROTATION, Pattern.NONE), // Bear to Breakdancer
        "beartorearkicks" to Patterns(Pattern.HINGE, Pattern.NONE), // Bear to Rear Kicks
        "breakdancer" to Patterns(Pattern.ROTATION, Pattern.NONE), // Breakdancer
        "butterflyflapsbridge" to Patterns(Pattern.HINGE, Pattern.NONE), // Butterfly Flaps Bridge
        "clamshell" to Patterns(Pattern.HINGE, Pattern.NONE), // Clamshell
        "crowpose" to Patterns(Pattern.PUSH_H, Pattern.NONE), // Crow Pose
        "dumbbellbicepcurl" to Patterns(Pattern.PULL_H, Pattern.NONE), // Dumbbell Bicep Curl
        "dumbbellcalfraise" to Patterns(Pattern.SQUAT, Pattern.NONE), // Dumbbell Calf Raise
        "dumbbellfloorpullover" to Patterns(Pattern.PULL_V, Pattern.NONE), // Dumbbell Floor Pullover
        "dumbbellhammercurl" to Patterns(Pattern.PULL_H, Pattern.NONE), // Dumbbell Hammer Curl
        "dumbbelllateralraise" to Patterns(Pattern.PUSH_V, Pattern.NONE), // Dumbbell Lateral Raise
        "dumbbellreversecurl" to Patterns(Pattern.PULL_H, Pattern.NONE), // Dumbbell Reverse Curl
        "dumbbellsidebend" to Patterns(Pattern.ROTATION, Pattern.NONE), // Dumbbell Side Bend
        "dumbbellskullcrusher" to Patterns(Pattern.PUSH_H, Pattern.NONE), // Dumbbell Skull Crusher
        "dumbbellvraise" to Patterns(Pattern.PUSH_V, Pattern.NONE), // Dumbbell V Raise
        "fastbackwardrunning" to Patterns(Pattern.CARRY, Pattern.NONE), // Fast Backward Running
        "firehydrants" to Patterns(Pattern.HINGE, Pattern.NONE), // Fire Hydrants
        "firehydrantstosidelegkick" to Patterns(Pattern.HINGE, Pattern.NONE), // Fire Hydrants To Side Leg Kick
        "forwardrolls" to Patterns(Pattern.ROTATION, Pattern.NONE), // Forward Rolls
        "frontkicks" to Patterns(Pattern.LUNGE, Pattern.NONE), // Front Kicks
        "fronttosidekicks" to Patterns(Pattern.LUNGE, Pattern.NONE), // Front to Side Kicks
        "giantwalk" to Patterns(Pattern.LUNGE, Pattern.NONE), // Giant Walk
        "hotpotatoe" to Patterns(Pattern.ROTATION, Pattern.NONE), // Hot Potatoe
        "kettlebellcirclebridge" to Patterns(Pattern.HINGE, Pattern.NONE), // Kettlebell Circle Bridge
        "kettlebellcurl" to Patterns(Pattern.PULL_H, Pattern.NONE), // Kettlebell Curl
        "kettlebellcurlsandraises" to Patterns(Pattern.PULL_H, Pattern.PUSH_V), // Kettlebell Curls and Raises
        "kettlebellhalo" to Patterns(Pattern.ROTATION, Pattern.NONE), // Kettlebell Halo
        "kettlebelllargebridge" to Patterns(Pattern.HINGE, Pattern.NONE), // Kettlebell Large Bridge
        "kettlebelllyingcircles" to Patterns(Pattern.ROTATION, Pattern.NONE), // Kettlebell Lying Circles
        "kettlebellsidelegcircles" to Patterns(Pattern.HINGE, Pattern.NONE), // Kettlebell Side Leg Circles
        "kettlebellsidelegs" to Patterns(Pattern.HINGE, Pattern.NONE), // Kettlebell Side Legs
        "kettlebellsumograbcurlandraises" to Patterns(Pattern.SQUAT, Pattern.PULL_H), // Kettlebell Sumo Grab Curl and Raises
        "lsithold" to Patterns(Pattern.ROTATION, Pattern.NONE), // L-Sit Hold
        "lateralbearwalk" to Patterns(Pattern.CARRY, Pattern.NONE), // Lateral Bear Walk
        "mountainwalk" to Patterns(Pattern.CARRY, Pattern.NONE), // Mountain Walk
        "rolloverwithstraightlegs" to Patterns(Pattern.ROTATION, Pattern.NONE), // Roll Over with Straight Legs
        "sidelowerlegcircles" to Patterns(Pattern.HINGE, Pattern.NONE), // Side Lower Leg Circles
        "spidermanwalk" to Patterns(Pattern.CARRY, Pattern.NONE), // Spiderman Walk
        "suspensionsbicepcurl" to Patterns(Pattern.PULL_H, Pattern.NONE), // Suspensions Bicep Curl
        "suspensionshighsplits" to Patterns(Pattern.LUNGE, Pattern.NONE), // Suspensions High Splits
        "suspensionskneelingtricepsextensions" to Patterns(Pattern.PUSH_H, Pattern.NONE), // Suspensions Kneeling Triceps Extensions
        "suspensionsonelegleanback" to Patterns(Pattern.HINGE, Pattern.NONE), // Suspensions One Leg Lean Back
        "suspensionspike" to Patterns(Pattern.ROTATION, Pattern.NONE), // Suspensions Pike
        "suspensionsslowburpee" to Patterns(Pattern.SQUAT, Pattern.PUSH_H), // Suspensions Slow Burpee
        "suspensionssplitfly" to Patterns(Pattern.PUSH_H, Pattern.NONE), // Suspensions Split Fly
        "suspensionssprinterstart" to Patterns(Pattern.LUNGE, Pattern.NONE), // Suspensions Sprinter Start
        "suspensionstricepsextensions" to Patterns(Pattern.PUSH_H, Pattern.NONE), // Suspensions Triceps Extensions
        "suspensionswindshieldwipers" to Patterns(Pattern.ROTATION, Pattern.NONE), // Suspensions Windshield Wipers
        "tablediagonallegs" to Patterns(Pattern.HINGE, Pattern.NONE), // Table Diagonal Legs
        "tablewindshieldleg" to Patterns(Pattern.ROTATION, Pattern.NONE), // Table Windshield Leg
        "triangleleglift" to Patterns(Pattern.HINGE, Pattern.NONE), // Triangle Leg Lift
        "vrocker" to Patterns(Pattern.ROTATION, Pattern.NONE), // V Rocker
        "windshieldwipers" to Patterns(Pattern.ROTATION, Pattern.NONE), // Windshield Wipers
        // 25 décembre 2026 : exercices tirés de Santana et Bruscia, schémas validés par JPN que les règles ne donnent pas.
        "tpushup" to Patterns(Pattern.PUSH_H, Pattern.ROTATION), // T Push-Up
        "onelegsquat" to Patterns(Pattern.LUNGE, Pattern.NONE), // One-Leg Squat
        "singlelegrotationalsquat" to Patterns(Pattern.LUNGE, Pattern.NONE), // Single-Leg Rotational Squat
        "standingbirddog" to Patterns(Pattern.HINGE, Pattern.NONE), // Standing Bird Dog
        "frogpump" to Patterns(Pattern.HINGE, Pattern.NONE), // Frog Pump
        "lungeandsquatsequence" to Patterns(Pattern.LUNGE, Pattern.SQUAT), // Lunge and Squat Sequence
        "sprawl" to Patterns(Pattern.SQUAT, Pattern.NONE), // Sprawl
        "slowmountainclimber" to Patterns(Pattern.NONE, Pattern.NONE), // Slow Mountain Climber
        "squatonelegkick" to Patterns(Pattern.NONE, Pattern.NONE), // Squat One Leg Kick
        "bandstaggeredstancesinglearmpress" to Patterns(Pattern.PUSH_H, Pattern.NONE), // Band Staggered-Stance Single-Arm Press
        "bandstaggeredstancealternatingpress" to Patterns(Pattern.PUSH_H, Pattern.NONE), // Band Staggered-Stance Alternating Press
        "banddeclinepress" to Patterns(Pattern.PUSH_H, Pattern.NONE), // Band Decline Press
        "suspensionslpull" to Patterns(Pattern.PULL_H, Pattern.NONE), // Suspensions L-Pull
        "dumbbellrotatingreachinglunge" to Patterns(Pattern.LUNGE, Pattern.ROTATION), // Dumbbell Rotating Reaching Lunge
        "dumbbelllungewithrotation" to Patterns(Pattern.LUNGE, Pattern.ROTATION), // Dumbbell Lunge with Rotation
        "kettlebellshoulderwalkinglunge" to Patterns(Pattern.CARRY, Pattern.NONE), // Kettlebell Shoulder Walking Lunge
        "dumbbellmusclesnatch" to Patterns(Pattern.HINGE, Pattern.PUSH_V), // Dumbbell Muscle Snatch
        "dumbbelloverheadypress" to Patterns(Pattern.PUSH_V, Pattern.NONE), // Dumbbell Overhead Y Press
        "kettlebellbentpress" to Patterns(Pattern.PUSH_V, Pattern.NONE), // Kettlebell Bent Press
        "dumbbellcrosspunch" to Patterns(Pattern.PUSH_H, Pattern.NONE), // Dumbbell Cross Punch
        "dumbbellcrossuppercut" to Patterns(Pattern.ROTATION, Pattern.NONE), // Dumbbell Cross Uppercut
        "dumbbelldiagonalchop" to Patterns(Pattern.ROTATION, Pattern.NONE), // Dumbbell Diagonal Chop
        // 25 décembre 2026 : sangles ajoutées, schémas validés par JPN que les règles ne donnent pas.
        "suspensionsclockpress" to Patterns(Pattern.PUSH_H, Pattern.NONE), // Suspensions Clock Press
        "suspensionssplitjump" to Patterns(Pattern.LUNGE, Pattern.NONE), // Suspensions Split Jump
        "suspensionshamstringrunner" to Patterns(Pattern.HINGE, Pattern.NONE), // Suspensions Hamstring Runner
        "suspensionssinglelegsquattorow" to Patterns(Pattern.LUNGE, Pattern.PULL_H), // Suspensions Single-Leg Squat to Row
        "suspensionsproneironcross" to Patterns(Pattern.PUSH_H, Pattern.NONE), // Suspensions Prone Iron Cross
        "suspensionssinglelegexcursion" to Patterns(Pattern.LUNGE, Pattern.NONE), // Suspensions Single-Leg Excursion
        // 27 décembre 2026 : poussées verticales ajoutées que les règles ne classent pas. (Les suspensions de barre,
        // mises en CORE ce jour-là, sont en HANG depuis le 31 décembre 2026 : la règle « hanging » s'en charge.)
        "dumbbellzpress" to Patterns(Pattern.PUSH_V, Pattern.NONE), // Dumbbell Z Press
        "dumbbellsinglearmpushjerk" to Patterns(Pattern.PUSH_V, Pattern.NONE), // Dumbbell Single-Arm Push Jerk
        // 28 décembre 2026 : sangles du lot Pinterest que les règles ne classent pas (ou sans le gainage du roll-out).
        "suspensionsswimmerpull" to Patterns(Pattern.PULL_V, Pattern.NONE), // Suspensions Swimmer Pull
        "suspensionssinglearmswimmerpull" to Patterns(Pattern.PULL_V, Pattern.NONE), // Suspensions Single-Arm Swimmer Pull
        "suspensionslyingfly" to Patterns(Pattern.PULL_H, Pattern.NONE), // Suspensions Lying Fly
        "suspensionsclockpull" to Patterns(Pattern.PULL_H, Pattern.NONE), // Suspensions Clock Pull
        "suspensionschestpresstostandingrollout" to Patterns(Pattern.PUSH_H, Pattern.ROTATION), // Suspensions Chest Press to Standing Roll-Out
        // 28 décembre 2026 : lot Pinterest tous matériels, noms que les règles ne classent pas.
        "kettlebellfigureeight" to Patterns(Pattern.ROTATION, Pattern.NONE), // Kettlebell Figure Eight
        "runningman" to Patterns(Pattern.LUNGE, Pattern.NONE), // Running Man
        "singlelegwallsit" to Patterns(Pattern.SQUAT, Pattern.NONE), // Single-Leg Wall Sit
        "bandhightolowfly" to Patterns(Pattern.PUSH_H, Pattern.NONE), // Band High-to-Low Fly
    )

    /**
     * 31 décembre 2026 (choix de JPN) : déplacements à quatre pattes et enchaînements au sol en MOTION (CARRY),
     * flexion, rotation et flexion latérale du tronc en CORE. Prioritaires sur [FORCED] et sur le nettoyage du
     * 20 décembre, qui les avait laissés sans schéma.
     */
    private val MOTION_CORE: Map<String, Patterns> = mapOf(
        "bearwalk" to Patterns(Pattern.CARRY, Pattern.NONE), // Bear Walk
        "lateralbearwalk" to Patterns(Pattern.CARRY, Pattern.NONE), // Lateral Bear Walk
        "spidermanwalk" to Patterns(Pattern.CARRY, Pattern.NONE), // Spiderman Walk
        "mountainwalk" to Patterns(Pattern.CARRY, Pattern.NONE), // Mountain Walk
        "beartobreakdancer" to Patterns(Pattern.CARRY, Pattern.NONE), // Bear to Breakdancer
        "breakdancer" to Patterns(Pattern.CARRY, Pattern.NONE), // Breakdancer
        "beartorearkicks" to Patterns(Pattern.CARRY, Pattern.NONE), // Bear to Rear Kicks
        "dynamicplanktowildthing" to Patterns(Pattern.CARRY, Pattern.NONE), // Dynamic Plank to Wild Thing
        "onelegdowndogtospidermanplank" to Patterns(Pattern.ROTATION, Pattern.NONE), // One Leg Downdog to Spiderman Plank (sur place : CORE)
        "downdogtoplank" to Patterns(Pattern.ROTATION, Pattern.NONE), // DownDog to Plank (sur place : CORE)
        "forearmplanktodolphin" to Patterns(Pattern.ROTATION, Pattern.NONE), // Forearm Plank to Dolphin (sur place : CORE)
        "sideplankkickstocrabkicks" to Patterns(Pattern.ROTATION, Pattern.NONE), // Side Plank Kicks to Crab Kicks (sur place : CORE)
        "bandkneelingcrunches" to Patterns(Pattern.ROTATION, Pattern.NONE), // Band Kneeling Crunches
        "bandkneelingobliquecrunch" to Patterns(Pattern.ROTATION, Pattern.NONE), // Band Kneeling Oblique Crunch
        "suspensionsbicyclecrunch" to Patterns(Pattern.ROTATION, Pattern.NONE), // Suspensions Bicycle Crunch
        "suspensionsstandingobliquecrunch" to Patterns(Pattern.ROTATION, Pattern.NONE), // Suspensions Standing Oblique Crunch
        "suspensionskneetuck" to Patterns(Pattern.ROTATION, Pattern.NONE), // Suspensions Knee Tuck
        "suspensionsobliquekneetuck" to Patterns(Pattern.ROTATION, Pattern.NONE), // Suspensions Oblique Knee Tuck
        "suspensionsmountainclimber" to Patterns(Pattern.ROTATION, Pattern.NONE), // Suspensions Mountain Climber
        "suspensionspike" to Patterns(Pattern.ROTATION, Pattern.NONE), // Suspensions Pike
        "dumbbellvup" to Patterns(Pattern.ROTATION, Pattern.NONE), // Dumbbell V-Up
        "dumbbellsituptopress" to Patterns(Pattern.ROTATION, Pattern.NONE), // Dumbbell Sit-up to Press
        "vrocker" to Patterns(Pattern.ROTATION, Pattern.NONE), // V Rocker
        "lowboattolegextensions" to Patterns(Pattern.ROTATION, Pattern.NONE), // Low Boat to Leg Extensions
        "lowboatposehold" to Patterns(Pattern.ROTATION, Pattern.NONE), // Low Boat Pose Hold
        "3stepsboatpose" to Patterns(Pattern.ROTATION, Pattern.NONE), // 3 Steps Boat Pose
        "lsithold" to Patterns(Pattern.ROTATION, Pattern.NONE), // L-Sit Hold
        "slowmountainclimber" to Patterns(Pattern.ROTATION, Pattern.NONE), // Slow Mountain Climber
        "kettlebellrussiantwist" to Patterns(Pattern.ROTATION, Pattern.NONE), // Kettlebell Russian Twist
        "windshieldwipers" to Patterns(Pattern.ROTATION, Pattern.NONE), // Windshield Wipers
        "suspensionswindshieldwipers" to Patterns(Pattern.ROTATION, Pattern.NONE), // Suspensions Windshield Wipers
        "2legscircles" to Patterns(Pattern.ROTATION, Pattern.NONE), // 2 Legs Circles
        "sideplankrollups" to Patterns(Pattern.ROTATION, Pattern.NONE), // Side Plank Roll-Ups
        "bandkneelingsidebend" to Patterns(Pattern.ROTATION, Pattern.NONE), // Band Kneeling Side Bend
        "tablewindshieldleg" to Patterns(Pattern.ROTATION, Pattern.NONE), // Table Windshield Leg
        "hotpotatoe" to Patterns(Pattern.ROTATION, Pattern.NONE), // Hot Potatoe
    )

    private val COMBO = Regex("\\s+to\\s+", RegexOption.IGNORE_CASE)

    /** Schéma d'un nom simple (sans découpe « to »). */
    fun single(name: String): Pattern {
        val n = name.trim()
        if (CARRY.regex.containsMatchIn(n)) return Pattern.CARRY
        if (PULL_V.regex.containsMatchIn(n)) return Pattern.PULL_V
        // « Hang », « hanging » sans traction (31 décembre 2026) : suspension, relevés de jambes suspendus compris.
        if (HANG.containsMatchIn(n) && !HANG_START.containsMatchIn(n)) return Pattern.HANG
        for (r in listOf(PULL_H, PUSH_V, PUSH_H, HINGE, LUNGE, SQUAT, ROTATION)) {
            if (r === PUSH_H && HIP_DIPS.containsMatchIn(n) && !PUSH_H.regex.containsMatchIn(HIP_DIPS.replace(n, ""))) continue
            if (r.regex.containsMatchIn(n)) return r.pattern
        }
        return Pattern.NONE
    }

    /**
     * Schémas d'un nom. « A to B » (exercice combiné) : schéma de A, et de B en secondaire. Si A seul ne donne
     * rien (« DownDog To Push-Ups », « Toes to Bar »), le nom entier est classé comme un nom simple.
     */
    fun of(name: String): Patterns {
        MOTION_CORE[Exercise.nameKey(name)]?.let { return it }
        LibraryCleanup.patternsFor(name, ofRules(name))?.let { return it }
        return ofRules(name)
    }

    private fun ofRules(name: String): Patterns {
        FORCED[Exercise.nameKey(name)]?.let { return it }
        val parts = COMBO.split(name.trim(), limit = 2)
        if (parts.size == 2) {
            val first = single(parts[0])
            if (first != Pattern.NONE) {
                // « Squat to Overhead Press » : la règle « to press » s'applique à la partie après « to ».
                val second = single(parts[1]).takeIf { it != Pattern.NONE }
                    ?: if (Regex("^press\\b", RegexOption.IGNORE_CASE).containsMatchIn(parts[1].trim())) Pattern.PUSH_V else Pattern.NONE
                return Patterns(first, if (second == first) Pattern.NONE else second)
            }
        }
        return Patterns(single(name))
    }

    /** Schémas d'un exercice : NONE pour un échauffement ou un étirement. */
    fun of(name: String, category: Category): Patterns = if (category.isRoutine) Patterns(Pattern.NONE) else of(name)

    /** Exercice explosif, écarté du dernier tour du format Movement Pattern. */
    private val EXPLOSIVE = Regex("\\b(?:swing|jump|clean|snatch)(?:s|es|ing)?\\b", RegexOption.IGNORE_CASE)

    fun isExplosive(name: String): Boolean = EXPLOSIVE.containsMatchIn(name)

    /** Bilan de vérification : nombre d'exercices par schéma et liste des NONE hors échauffements et étirements. */
    fun report(exercises: List<Exercise>): String {
        val counts = Pattern.entries.associateWith { p -> exercises.count { it.pattern == p } }
        val none = exercises.filter { it.pattern == Pattern.NONE && !it.category.isRoutine }.map { it.name }.sorted()
        return buildString {
            appendLine("Schémas de mouvement :")
            counts.forEach { (p, n) -> appendLine("  ${p.name} : $n") }
            appendLine("Sans schéma (hors échauffements) : ${none.size}")
            none.forEach { appendLine("  - $it") }
        }
    }
}
