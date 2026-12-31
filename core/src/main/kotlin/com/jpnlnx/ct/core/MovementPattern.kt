package com.jpnlnx.ct.core

import kotlin.random.Random

/**
 * Format « Movement Pattern » : après l'échauffement, des tours de 10 exercices dans l'ordre fixe SQUAT, PULL_V,
 * PUSH_H, HINGE, PULL_H, ROTATION, LUNGE, HANG, PUSH_V, CARRY, effort et transition enchaînés (pas de pause entre tours).
 * Sans la barre, la place HANG disparaît : tours de 9.
 */
object MovementPattern {
    /** Schémas d'un tour pour ces réglages (HANG seulement si la barre est cochée). */
    fun round(s: SessionSettings): List<Pattern> = Pattern.round(s.selected)

    /** Nombre d'exercices d'un tour complet : 10, ou 9 sans la barre. */
    fun roundSize(s: SessionSettings): Int = round(s).size

    /** Une place : effort et transition. */
    fun slotSeconds(s: SessionSettings): Int = s.effortSec + s.transitionSec

    /** Durée d'un tour = places du tour × (effort + transition). */
    fun roundSeconds(s: SessionSettings): Int = roundSize(s) * slotSeconds(s)

    /** Tours complets, nombre d'exercices du tour partiel (0 : pas de tour partiel) et taille d'un tour complet. */
    data class Layout(val fullRounds: Int, val partial: Int, val size: Int = Pattern.ROUND.size) {
        val rounds: Int get() = fullRounds + if (partial > 0) 1 else 0
        val exercises: Int get() = fullRounds * size + partial

        /** Nombre d'exercices du tour [r] (0…). */
        fun size(r: Int): Int = if (r < fullRounds) size else partial
    }

    /**
     * Tours = (durée totale − échauffement − retour au calme) ÷ durée d'un tour, arrondi à l'entier inférieur.
     * Le temps qui reste donne un tour partiel, arrêté après le dernier exercice complet. Au moins un exercice.
     */
    fun layout(s: SessionSettings, cooldownSec: Int = SessionGenerator.cooldownSeconds(s)): Layout {
        val size = roundSize(s)
        val available = s.totalMinutes * 60 - SessionGenerator.warmupSeconds(s) - cooldownSec
        val round = roundSeconds(s).coerceAtLeast(1)
        val full = (available / round).coerceAtLeast(0)
        val rest = available - full * round
        var partial = (rest / slotSeconds(s).coerceAtLeast(1)).coerceIn(0, size - 1)
        if (full == 0 && partial == 0) partial = 1
        return Layout(full, partial, size)
    }

    /**
     * Pyramide de niveaux, tour par tour : montée de 1 à 4, puis un dernier tour au niveau 2.
     * 3 tours : 1-2, 3-4, 2 ; 4 tours : 1-2, 3, 4, 2 ; 5 tours : 1, 2, 3, 4, 2 ; au-delà, la montée s'étale
     * (6 tours : 1, 2, 3, 3, 4, 2). 1 tour : 1-2 ; 2 tours : 1-2, 3.
     */
    fun roundLevels(n: Int): List<IntRange> = when {
        n <= 0 -> emptyList()
        n == 1 -> listOf(1..2)
        n == 2 -> listOf(1..2, 3..3)
        n == 3 -> listOf(1..2, 3..4, 2..2)
        n == 4 -> listOf(1..2, 3..3, 4..4, 2..2)
        else -> {
            val m = n - 1
            (0 until m).map { i -> (1 + (6 * i + (m - 1)) / (2 * (m - 1))).let { it..it } } + listOf(2..2)
        }
    }

    /** Distance d'un niveau aux niveaux visés (0 s'il en fait partie). */
    fun distance(level: Int, target: IntRange): Int = when {
        level < target.first -> target.first - level
        level > target.last -> level - target.last
        else -> 0
    }

    /** Écarté du dernier tour : niveau 4 ou exercice explosif (swing, jump, clean, snatch). */
    fun excludedFromLastRound(e: Exercise): Boolean = e.level >= 4 || PatternRules.isExplosive(e.name)
}

/** Tirage des exercices du format Movement Pattern. */
internal class MovementPatternGenerator(private val random: Random) {

    companion object {
        /** Exercices pris sur leur schéma secondaire, au plus, dans un tour. */
        const val MAX_SECONDARY_PER_ROUND = 1
    }

    private data class Place(val round: Int, val slot: Int, val pattern: Pattern, val levels: IntRange, val last: Boolean)

    /**
     * Tours de la séance. Chaque place prend un exercice de son schéma (principal, ou à défaut secondaire, matériel
     * par matériel), hors échauffements, au niveau du tour ou au plus proche. Les matériels sont répartis le plus
     * également possible sur la séance : les places qui n'ont qu'un matériel possible (CARRY : poids) sont tirées
     * d'abord, puis chaque place va au matériel le moins utilisé parmi ceux qui ont un exercice au meilleur niveau.
     * Tirage aléatoire, les exercices les moins récents d'abord, sans répéter un exercice tant que son schéma
     * a d'autres candidats.
     *
     * Secondaire limité (27 décembre 2026, choix de JPN) : au plus [MAX_SECONDARY_PER_ROUND] exercice par tour pris
     * sur son schéma secondaire, et jamais deux exercices du même schéma principal d'affilée (ex. une traction sur
     * la place PUSH_H juste après la place PULL_V). Ces deux limites sont levées seulement si la place n'a sinon
     * aucun candidat.
     */
    fun rounds(exercises: List<Exercise>, s: SessionSettings, rotation: Rotation, cooldownSec: Int): List<List<PlannedExercise>> {
        val layout = MovementPattern.layout(s, cooldownSec)
        val levels = s.program?.let { w -> Program.shiftRanges(MovementPattern.roundLevels(layout.rounds), w.levelShift, w.maxLevel) }
            ?: MovementPattern.roundLevels(layout.rounds)
        val order0 = MovementPattern.round(s)
        val places = (0 until layout.rounds).flatMap { r ->
            (0 until layout.size(r)).map { k -> Place(r, k, order0[k], levels[r], r == layout.rounds - 1) }
        }
        val pool = exercises.filter { !it.category.isRoutine }
        val equipment = s.selected.ifEmpty { listOf(Equipment.BODYWEIGHT) }
        val used = mutableSetOf<String>()
        val counts = equipment.associateWith { 0 }.toMutableMap()

        // Places les plus contraintes d'abord (moins de matériels possibles), le hasard départageant.
        val order = places.indices.shuffled(random).sortedBy { i -> options(pool, equipment, places[i], emptySet()).size }
        val result = arrayOfNulls<PlannedExercise>(places.size)
        val secondary = IntArray(layout.rounds)
        for (i in order) {
            val place = places[i]
            val limits = Limits(
                allowSecondary = secondary[place.round] < MAX_SECONDARY_PER_ROUND,
                blocked = blockedBy(listOfNotNull(result.getOrNull(i - 1), result.getOrNull(i + 1))),
            )
            val byEq = options(pool, equipment, place, used, limits)
                .ifEmpty { options(pool, equipment, place, used) }
                .ifEmpty { options(pool, equipment, place, null) }
            val planned = if (byEq.isNotEmpty()) {
                // Matériels qui ont un exercice au niveau le plus proche, puis le moins utilisé.
                val best = byEq.values.minOf { list -> list.minOf { MovementPattern.distance(it.level, place.levels) } }
                val eligible = byEq.filterValues { list -> list.any { MovementPattern.distance(it.level, place.levels) == best } }
                val min = eligible.keys.minOf { counts[it] ?: 0 }
                val eq = eligible.keys.filter { (counts[it] ?: 0) == min }.random(random)
                val candidates = eligible.getValue(eq).filter { MovementPattern.distance(it.level, place.levels) == best }
                planned(choose(candidates, rotation), eq, place)
            } else fallback(pool, equipment, place, used, rotation)
            result[i] = planned
            if (planned.exercise.pattern != place.pattern) secondary[place.round]++
            used += planned.exercise.key
            counts[planned.equipment] = (counts[planned.equipment] ?: 0) + 1
        }
        val list = result.map { it!! }
        return (0 until layout.rounds).map { r -> list.filter { it.round == r + 1 }.sortedBy { it.position } }
    }

    /**
     * Schémas principaux écartés à côté des exercices voisins déjà tirés : le leur, et, pour ménager la poigne
     * (31 décembre 2026, choix de JPN), pas de suspension (HANG) juste avant ou après une traction (PULL_V), ni l'inverse.
     */
    private fun blockedBy(neighbours: List<PlannedExercise>): Set<Pattern> = neighbours.flatMap { n ->
        when (n.exercise.pattern) {
            Pattern.HANG -> listOf(Pattern.HANG, Pattern.PULL_V)
            Pattern.PULL_V -> listOf(Pattern.PULL_V, Pattern.HANG)
            else -> listOf(n.exercise.pattern)
        }
    }.toSet()

    /**
     * Limites du secondaire : [allowSecondary] faux quand le tour a déjà son exercice pris sur le schéma secondaire ;
     * [blocked] : schémas principaux des places voisines déjà tirées, écartés.
     */
    private data class Limits(val allowSecondary: Boolean = true, val blocked: Set<Pattern> = emptySet())

    /**
     * Exercices possibles pour la place, par matériel : schéma principal, ou à défaut secondaire ; au dernier tour,
     * ni niveau 4 ni explosif. [used] : clés déjà prises dans la séance, écartées (null : toutes acceptées).
     */
    private fun options(
        pool: List<Exercise>, equipment: List<Equipment>, place: Place, used: Set<String>?, limits: Limits = Limits(),
    ): Map<Equipment, List<Exercise>> =
        equipment.associateWith { eq ->
            val ok = pool.filter {
                eq.accepts(it) && (used == null || it.key !in used) && !(place.last && MovementPattern.excludedFromLastRound(it)) &&
                    it.pattern !in limits.blocked
            }
            ok.filter { it.pattern == place.pattern }.ifEmpty {
                if (limits.allowSecondary) ok.filter { it.pattern2 == place.pattern } else emptyList()
            }
        }.filterValues { it.isNotEmpty() }

    /** Aucun exercice du schéma : un autre exercice du matériel le moins utilisé, au niveau le plus proche. */
    private fun fallback(pool: List<Exercise>, equipment: List<Equipment>, place: Place, used: Set<String>, rotation: Rotation): PlannedExercise {
        val safe = pool.filter { !(place.last && MovementPattern.excludedFromLastRound(it)) }
        val any = safe.filter { it.key !in used && equipment.any { eq -> eq.accepts(it) } }
            .ifEmpty { safe.filter { equipment.any { eq -> eq.accepts(it) } } }
            .ifEmpty { safe }
            .ifEmpty { pool }
        require(any.isNotEmpty()) { "Aucun exercice disponible" }
        val best = any.minOf { MovementPattern.distance(it.level, place.levels) }
        val e = choose(any.filter { MovementPattern.distance(it.level, place.levels) == best }, rotation)
        val eq = equipment.firstOrNull { it.accepts(e) } ?: Equipment.entries.first { it.accepts(e) }
        return planned(e, eq, place).copy(complement = eq !in equipment)
    }

    private fun planned(e: Exercise, eq: Equipment, place: Place) = PlannedExercise(
        exercise = e,
        equipment = eq,
        zone = e.zone,
        hardSlot = place.levels.first >= 3,
        section = Section.CIRCUIT,
        level = place.levels.first,
        levelTo = if (place.levels.last != place.levels.first) place.levels.last else 0,
        round = place.round + 1,
        position = place.slot + 1,
        pattern = place.pattern,
    )

    /**
     * Les exercices de la séance précédente (même format, hors favoris) écartés tant qu'il reste d'autres choix, puis le plus ancien (lastDone),
     * le hasard départageant ; un exercice marqué « Trop dur » ou « Trop facile » n'est gardé qu'une fois sur 4.
     */
    private fun choose(candidates: List<Exercise>, rotation: Rotation): Exercise {
        val fresh = candidates.filter { it.id !in rotation.recentIds }.ifEmpty { candidates }
        val pool = fresh.filter { !it.lessOften || random.nextInt(SessionGenerator.TOO_HARD_ODDS) == 0 }.ifEmpty { fresh }
        val oldest = pool.minOf { rotation.lastDone[it.id] ?: Long.MIN_VALUE }
        return pool.filter { (rotation.lastDone[it.id] ?: Long.MIN_VALUE) == oldest }.random(random)
    }

    /** Bouton « Changer » : un autre exercice du même schéma, au niveau du tour ou au plus proche, absent de la séance. */
    fun swap(plan: WorkoutPlan, block: Int, position: Int, library: List<Exercise>, rotation: Rotation): WorkoutPlan? {
        val current = plan.blocks.getOrNull(block)?.getOrNull(position) ?: return null
        val selected = plan.settings.selected.ifEmpty { listOf(Equipment.BODYWEIGHT) }
        val used = plan.blockExercises.map { it.exercise.key }.toSet()
        val last = block == plan.blocks.lastIndex
        val place = Place(block, position, current.pattern, current.targetLevels, last)
        val pool = library.filter { it.availableWith(selected) && !it.excluded && plan.settings.allows(it) && !it.category.isRoutine }
        // Mêmes limites que le tirage : un seul secondaire par tour (sans compter l'exercice remplacé), pas deux
        // schémas principaux identiques d'affilée.
        val round = plan.blocks[block]
        val limits = Limits(
            allowSecondary = round.withIndex().count { (p, x) -> p != position && x.exercise.pattern != x.pattern } < MAX_SECONDARY_PER_ROUND,
            blocked = blockedBy(listOfNotNull(round.getOrNull(position - 1), round.getOrNull(position + 1))),
        )
        val byEq = options(pool, selected, place, used, limits).ifEmpty { options(pool, selected, place, used) }
        if (byEq.isEmpty()) return null
        val all = byEq.flatMap { (eq, list) -> list.map { it to eq } }
        val best = all.minOf { MovementPattern.distance(it.first.level, place.levels) }
        val near = all.filter { MovementPattern.distance(it.first.level, place.levels) == best }
        // Le même matériel d'abord, pour garder l'équilibre de la séance.
        val sameEq = near.filter { it.second == current.equipment }.ifEmpty { near }
        val fresh = sameEq.filter { it.first.id !in rotation.recentIds }.ifEmpty { sameEq }
        val (e, eq) = fresh.random(random)
        val replaced = current.copy(exercise = e, equipment = eq, zone = e.zone, complement = false)
        return plan.copy(blocks = plan.blocks.mapIndexed { b, list ->
            if (b != block) list else list.mapIndexed { p, x -> if (p == position) replaced else x }
        })
    }
}
