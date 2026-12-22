package com.jpnlnx.ct.core

import org.junit.Assert.assertTrue

/**
 * Un exercice ne revient dans la séance qu'une fois épuisés tous les exercices de sa zone ([eligible] :
 * difficulté admise sur la place) dans le matériel coché ; deux noms quasi identiques ne sortent jamais ensemble.
 */
fun assertRepeatsOnlyWhenExhausted(plan: WorkoutPlan, library: List<Exercise>, eligible: (PlannedExercise, Exercise) -> Boolean = { _, _ -> true }) {
    val selected = plan.settings.selected
    val list = plan.blockExercises
    list.groupBy { it.exercise.key }.forEach { (key, ps) ->
        assertTrue("Noms quasi identiques : $key", ps.map { it.exercise.id }.toSet().size == 1)
    }
    val seen = mutableSetOf<String>()
    for (p in list) {
        val key = p.exercise.key
        if (key in seen) {
            val pool = library.filter { e ->
                !e.excluded && !e.category.isRoutine && e.availableWith(selected) && e.zone == p.exercise.zone &&
                    eligible(p, e) && selected.any { it.accepts(e) }
            }
            val missing = pool.map { it.key }.filter { it !in seen }
            assertTrue("${p.exercise.name} répété alors qu'il reste $missing", missing.isEmpty())
        }
        seen += key
    }
}
