package com.jpnlnx.ct.core

import kotlin.random.Random

/**
 * Bloc force, joué entre l'échauffement et le circuit, en tri-set : les exercices marqués Force vont par groupes
 * de 3 (un tirage, une poussée, un exercice de jambes) enchaînés en rotation. Chaque exercice est suivi d'un
 * repos de forceRestSec, et le groupe est répété forceSets fois (tours) avant le groupe suivant.
 * Avec 3 exercices, 4 tours, 40 s d'effort et 40 s de repos : 12 séries en 16 min, chaque exercice
 * récupérant environ 3 min avant sa série suivante. Au plus un exercice unilatéral par tri-set.
 */
object ForceBlock {

    /** Exercices par tri-set. */
    const val GROUP_SIZE = 3

    /** Format retenu : nombre d'exercices et de tours. */
    data class Format(val count: Int, val sets: Int)

    /** Transition entre le bloc force et le circuit (comme après l'échauffement). */
    fun transitionSec(s: SessionSettings): Int = maxOf(s.transitionSec, Timeline.GET_READY_SEC)

    /**
     * Durée du bloc force : un effort et un repos par série, le dernier repos étant remplacé par la transition
     * vers le circuit.
     */
    fun seconds(count: Int, sets: Int, s: SessionSettings): Int {
        if (count <= 0 || sets <= 0) return 0
        return count * sets * (s.forceEffortSec + s.forceRestSec) - s.forceRestSec + transitionSec(s)
    }

    /**
     * Format qui tient dans le temps réservé (forceMinutes, borné par [availableSec]) pour au plus [maxCount]
     * exercices : d'abord le format demandé, puis moins de tours (pour garder tirage, poussée et jambes),
     * puis moins d'exercices. Null s'il n'y a pas de bloc force (désactivé, aucun exercice, ou pas le temps).
     */
    fun format(s: SessionSettings, maxCount: Int, availableSec: Int): Format? {
        if (!s.forceActive || s.forceMinutes <= 0) return null
        val count = minOf(s.forceExercises, maxCount)
        if (count <= 0 || s.forceSets <= 0) return null
        val budget = minOf(s.forceMinutes * 60, availableSec)
        for (n in count downTo 1) {
            for (sets in s.forceSets downTo 1) {
                if (seconds(n, sets, s) <= budget) return Format(n, sets)
            }
        }
        return null
    }

    /** Mouvements voulus, dans l'ordre : un tirage, une poussée, un exercice de jambes, puis on recommence. */
    fun movements(count: Int): List<Movement> {
        val cycle = listOf(Movement.PULL, Movement.PUSH, Movement.LEGS)
        return List(count) { cycle[it % cycle.size] }
    }

    /**
     * Choisit [count] exercices Force de niveau 3-4 parmi [pool] (déjà limité au matériel coché) : la part de chaque matériel
     * suit le split de la séance, et les mouvements visent un tirage, une poussée et un exercice de jambes.
     * Un matériel sans exercice Force cède sa place à un autre matériel coché, puis au Poids du corps.
     * Au plus un exercice unilatéral par tri-set (il double le temps de travail).
     * Rotation : les exercices de la séance précédente (même format, hors favoris) sont écartés s'il reste d'autres choix, puis les
     * moins récents passent d'abord.
     */
    internal fun pick(
        pool: List<Exercise>,
        settings: SessionSettings,
        count: Int,
        rotation: Rotation,
        random: Random,
    ): List<PlannedExercise> {
        val selected = settings.selected
        val forcePool = pool.filter { it.forForceBlock }
        if (forcePool.isEmpty() || count <= 0) return emptyList()
        val wanted = movements(count)

        // Matériel de chaque place, selon le split ; on cherche l'ordre qui donne le plus de bons mouvements,
        // puis le plus de places tenues sans exercice unilatéral (un seul unilatéral par tri-set).
        val equipments = Split.allocate(settings.split, count).flatMap { (eq, n) -> List(n) { eq } }.shuffled(random)
        fun has(eq: Equipment, m: Movement) = forcePool.any { eq.accepts(it) && Movement.of(it) == m }
        fun hasTwoSided(eq: Equipment, m: Movement) = forcePool.any { eq.accepts(it) && Movement.of(it) == m && !it.unilateral }
        val order = permutations(equipments).maxByOrNull { perm ->
            perm.indices.sumOf { (if (has(perm[it], wanted[it])) 10 else 0) + (if (hasTwoSided(perm[it], wanted[it])) 1 else 0) }
        } ?: equipments
        /** Place qui n'a que des exercices unilatéraux pour son matériel et son mouvement. */
        fun onlyUnilateral(j: Int) = order.getOrNull(j)?.let { has(it, wanted[j]) && !hasTwoSided(it, wanted[j]) } ?: false

        val used = mutableSetOf<String>()
        val result = mutableListOf<PlannedExercise>()
        for (i in 0 until count) {
            val own = order.getOrNull(i) ?: selected.first()
            val groupStart = i / GROUP_SIZE * GROUP_SIZE
            val unilateralTaken = result.drop(groupStart).any { it.exercise.unilateral }
            // Une place suivante du tri-set n'a que des unilatéraux : on lui garde la place d'unilatéral.
            val keepForLater = (i + 1 until minOf(groupStart + GROUP_SIZE, count)).any { onlyUnilateral(it) }
            val eqOrder = listOf(own) + selected.filter { it != own } + listOf(Equipment.BODYWEIGHT).filter { it !in selected }
            var placed: PlannedExercise? = null
            search@ for (movement in listOf(wanted[i], null)) {
                for (eq in eqOrder) {
                    val c = forcePool.filter {
                        eq.accepts(it) && it.key !in used && (movement == null || Movement.of(it) == movement) &&
                            !(unilateralTaken && it.unilateral)
                    }
                    if (c.isEmpty()) continue
                    val c2 = if (keepForLater) c.filter { !it.unilateral }.ifEmpty { c } else c
                    val fresh = c2.filter { it.id !in rotation.recentIds }.ifEmpty { c2 }
                    val oldest = fresh.minOf { rotation.lastDone[it.id] ?: Long.MIN_VALUE }
                    val e = fresh.filter { (rotation.lastDone[it.id] ?: Long.MIN_VALUE) == oldest }.random(random)
                    placed = PlannedExercise(
                        exercise = e,
                        equipment = eq,
                        zone = e.zone,
                        hardSlot = e.isHard,
                        complement = eq !in selected,
                        section = Section.FORCE,
                    )
                    break@search
                }
            }
            val p = placed ?: break
            used += p.exercise.key
            result += p
        }
        return result
    }

    private fun <T> permutations(list: List<T>): List<List<T>> {
        if (list.size <= 1) return listOf(list)
        if (list.size > 6) return listOf(list)
        return list.indices.flatMap { i ->
            permutations(list.filterIndexed { j, _ -> j != i }).map { listOf(list[i]) + it }
        }.distinct()
    }

    /** Ordre de passage : les tri-sets, chacun joué en rotation pendant forceSets tours. */
    fun groups(plan: WorkoutPlan): List<List<PlannedExercise>> = plan.force.chunked(GROUP_SIZE)

    /** Le tri-set de l'exercice [index] contient-il déjà un autre exercice unilatéral ? */
    fun unilateralTakenAround(force: List<PlannedExercise>, index: Int): Boolean {
        val start = index / GROUP_SIZE * GROUP_SIZE
        return force.withIndex().any { (i, p) -> i != index && i in start until start + GROUP_SIZE && p.exercise.unilateral }
    }
}
