package com.jpnlnx.ct.core

/**
 * Nettoyage ponctuel de la bibliothèque (20 décembre 2026) : schémas de mouvement mal attribués remis à « none »,
 * exercices jugés peu utiles supprimés. Les noms sont comparés tels quels, sans casse ni espaces de début et de fin.
 * L'historique des séances (planJson, doneJson) et la date lastDone des exercices gardés ne sont pas touchés.
 * Le nettoyage n'est appliqué qu'une fois : une ancienne sauvegarde importée ensuite garde ses exercices.
 */
object LibraryCleanup {
    /**
     * Partie 1 : pattern et pattern2 à « none » (exercices gardés, plus proposés en Movement Pattern).
     * 27 décembre 2026 (choix de JPN) : Bar Hanging Hollow Hold, Tuck Hold, Knee Raise et Leg Raise retirés de la
     * liste et remis en CORE, pour que la barre ait des exercices de gainage à elle sur la place CORE.
     * 31 décembre 2026 (choix de JPN) : les suspensions de barre (Single Knee Raise, Hip Twist, Windshield Wipers,
     * Controlled Leg Swing, Running Legs, Band Assisted Hanging Knee Raise) retirées de la liste : schéma HANG.
     */
    val NO_PATTERN: List<String> = listOf(
        "Mountain Walk", "Bear Walk", "Lateral Bear Walk",
        "Spiderman Walk", "Dumbbell Hammer Curl", "Band Hammer Curl", "Dumbbell Reverse Curl",
        "Suspensions Triceps Extensions", "Band Overhead Tricep Extension", "Dumbbell V Raise", "Bear to Rear Kicks",
        "Side Lower Leg Circles", "Fire Hydrants", "Fire Hydrants To Side Leg Kick", "Table Diagonal Legs",
        "Triangle Leg Lift", "Kettlebell Side Legs", "Kettlebell Side Leg Circles", "Clamshell", "Dumbbell Calf Raise",
        "Front Kicks", "Front to Side Kicks", "Crow Pose", "McKenzie Push-Ups",
        "DownDog to Plank",
        "Rotate and Get Ups", "Reverse Rolls and Get Ups", "Forward Rolls", "Breakdancer", "Bear to Breakdancer",
        "Side Plank Kicks to Crab Kicks", "One Leg Downdog to Spiderman Plank", "Dynamic Plank to Wild Thing",
        "Down Dog Leg Raises", "Side Leg Raises", "Table Windshield Leg", "Hot Potatoe", "Forearm Plank to Dolphin",
        "V Rocker", "2 Legs Circles", "Windshield Wipers", "Y W Superman", "Low Boat to Leg Extensions",
        "Low Boat Pose Hold", "3 Steps Boat Pose", "Side Plank Roll-Ups", "L-Sit Hold", "Kettlebell Halo",
        "Kettlebell Lying Circles", "Band External Rotation", "Band Lateral Walk",
        "Bar Band Assisted Toes-to-Bar",
        "Suspensions Knee Tuck", "Suspensions Oblique Knee Tuck", "Suspensions Mountain Climber", "Suspensions Pike",
        "Suspensions Standing Oblique Crunch", "Suspensions Bicycle Crunch", "Suspensions Windshield Wipers",
        "Band Kneeling Crunches", "Band Kneeling Oblique Crunch", "Band Kneeling Side Bend",
        "Kettlebell Russian Twist", "Dumbbell V-Up", "Dumbbell Hollow Body Pullover",
        // Partie 2.
        "Dumbbell Sit-up to Press",
    )

    /** Partie 2 : pattern2 seul à « none », le schéma principal reste. */
    val NO_PATTERN2: List<String> = listOf("Suspensions Forward and Backward Lunges")

    /** Schémas imposés (demande de JPN) : exercice ajouté à la main, en CARRY. */
    val SET_PATTERNS: Map<String, Patterns> = mapOf("Kettlebell Fast Backward Running" to Patterns(Pattern.CARRY, Pattern.NONE))

    /** Partie 3 : exercices supprimés de la bibliothèque. */
    val DELETED: List<String> = listOf(
        "Dumbbell Bicep Curl", "Kettlebell Curl", "Kettlebell Curls and Raises", "Suspensions Bicep Curl", "Band Curl",
        "Dumbbell Lateral Raise", "Dumbbell Skull Crusher", "Suspensions Kneeling Triceps Extensions",
        "Kettlebell Sumo Grab Curl and Raises", "Dumbbell Side Bend", "Kettlebell Weighted Crunch",
        "Kettlebell Sit-up", "Straight Sit-Ups", "Butterfly Sit-Ups", "Candlestick Crunches",
        "Roll Over with Straight Legs", "V Ups to Straight Leg Crunches", "Kettlebell Floor Split Cissor with Twists",
    )

    /** Clé de comparaison : nom exact, sans casse ni espaces de début et de fin. */
    fun key(name: String): String = name.trim().lowercase()

    private val noPattern = NO_PATTERN.map(::key).toSet()
    private val noPattern2 = NO_PATTERN2.map(::key).toSet()
    private val deleted = DELETED.map(::key).toSet()
    private val setPatterns = SET_PATTERNS.mapKeys { key(it.key) }

    /** Schémas imposés par le nettoyage pour ce nom (null s'il n'est pas concerné). */
    fun patternsFor(name: String, current: Patterns): Patterns? = when (val k = key(name)) {
        in setPatterns -> setPatterns.getValue(k)
        in noPattern -> Patterns(Pattern.NONE, Pattern.NONE)
        in noPattern2 -> current.copy(pattern2 = Pattern.NONE)
        else -> null
    }

    fun isDeleted(name: String): Boolean = key(name) in deleted

    /** Exercice de la table : identifiant, nom et codes de schémas tels qu'enregistrés. */
    data class Row(val id: Long, val name: String, val pattern: String, val pattern2: String)

    data class Result(
        /** Exercices dont les schémas changent : (ligne d'avant, nouveaux schémas). */
        val updated: List<Pair<Row, Patterns>>,
        val deleted: List<Row>,
        /** Noms des listes absents de la table. */
        val notFound: List<String>,
        /** Exercices restants, schémas à jour. */
        val remaining: List<Row>,
    ) {
        /** Requêtes SQL à exécuter (mises à jour puis suppressions), avec leurs arguments. */
        val statements: List<Pair<String, Array<Any>>>
            get() = updated.map { (r, p) ->
                "UPDATE exercises SET pattern = ?, pattern2 = ? WHERE id = ?" to arrayOf<Any>(p.pattern.code, p.pattern2.code, r.id)
            } + deleted.map { "DELETE FROM exercises WHERE id = ?" to arrayOf<Any>(it.id) }
    }

    fun plan(rows: List<Row>): Result {
        val updated = mutableListOf<Pair<Row, Patterns>>()
        val removed = mutableListOf<Row>()
        val remaining = mutableListOf<Row>()
        for (r in rows) {
            if (isDeleted(r.name)) { removed += r; continue }
            val current = Patterns(Pattern.fromCode(r.pattern) ?: Pattern.NONE, Pattern.fromCode(r.pattern2) ?: Pattern.NONE)
            val next = patternsFor(r.name, current)
            if (next != null && (next.pattern.code != r.pattern || next.pattern2.code != r.pattern2)) {
                updated += r to next
                remaining += r.copy(pattern = next.pattern.code, pattern2 = next.pattern2.code)
            } else remaining += r
        }
        val present = rows.map { key(it.name) }.toSet()
        val notFound = (NO_PATTERN + NO_PATTERN2 + SET_PATTERNS.keys + DELETED).filter { key(it) !in present }
        return Result(updated, removed, notFound, remaining)
    }

    /** Rapport affiché à la fin : modifiés, supprimés, noms introuvables, exercices par schéma. */
    fun report(result: Result, backup: String?): String = buildString {
        backup?.let { appendLine("Sauvegarde : $it") }
        appendLine("Exercices modifiés : ${result.updated.size}")
        appendLine("Exercices supprimés : ${result.deleted.size}")
        appendLine("Noms introuvables : ${result.notFound.size}")
        result.notFound.forEach { appendLine("  - $it") }
        appendLine("Exercices par schéma :")
        Pattern.entries.forEach { p ->
            val n = result.remaining.count { (Pattern.fromCode(it.pattern) ?: Pattern.NONE) == p }
            appendLine("  ${p.displayName} : $n")
        }
    }.trimEnd()
}
