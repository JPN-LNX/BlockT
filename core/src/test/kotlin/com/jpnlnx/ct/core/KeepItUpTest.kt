package com.jpnlnx.ct.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** « Keep it up! » : aux trois quarts du dernier effort de chaque bloc, sans chevaucher les autres annonces. */
class KeepItUpTest {
    private fun ex(id: Long, name: String, zone: Zone, cues: List<String> = emptyList()) = Exercise(id, name, Category.BODYWEIGHT, zone, 2, cues, false)
    private fun block(b: Int) = Zone.entries.mapIndexed { i, z -> PlannedExercise(ex(b * 10L + i + 1, "B${b}E$i", z, listOf("Tight core")), Equipment.BODYWEIGHT, z, false) }

    private fun keepIndexes(phases: List<Phase>) =
        phases.indices.filter { i -> Timeline.script(phases, i).values.any { it.contains(Phrases.EN.keepItUp) } }

    @Test
    fun `circuit - une fois par bloc, au dernier exercice, aux trois quarts`() {
        val plan = WorkoutPlan(SessionSettings(effortSec = 40, transitionSec = 15, pauseSec = 60), emptyList(), (0 until 3).map(::block))
        val phases = Timeline.build(plan)
        val idx = keepIndexes(phases)
        assertEquals(listOf("B0E3", "B1E3", "B2E3"), idx.map { phases[it].exercise?.name })
        val script = Timeline.script(phases, idx.first())
        assertEquals("Keep it up!", script[30])
        assertEquals("Halfway!", script[20])
        assertEquals("3", script[37])
    }

    @Test
    fun `effort trop court - pas d'encouragement`() {
        val plan = WorkoutPlan(SessionSettings(effortSec = 15, transitionSec = 10, pauseSec = 30), emptyList(), listOf(block(0), block(1)))
        assertTrue(keepIndexes(Timeline.build(plan)).isEmpty())
    }

    @Test
    fun `20 s - encore dit, juste avant le 3, 2, 1`() {
        val plan = WorkoutPlan(SessionSettings(effortSec = 20, transitionSec = 10, pauseSec = 30), emptyList(), listOf(block(0)))
        val phases = Timeline.build(plan)
        val i = keepIndexes(phases).single()
        assertEquals("Keep it up!", Timeline.script(phases, i)[15])
    }

    @Test
    fun `traduit dans les 6 langues`() {
        for (l in AppLanguage.entries) assertTrue(l.name, Phrases.of(l).keepItUp.isNotBlank())
    }
}
