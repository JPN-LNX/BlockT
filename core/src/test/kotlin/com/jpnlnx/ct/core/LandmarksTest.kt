package com.jpnlnx.ct.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Repères de séance dits à la voix : moitié de la séance, dernier bloc, dernier tour, dernier exercice. */
class LandmarksTest {
    private fun ex(id: Long, name: String, zone: Zone) = Exercise(id, name, Category.BODYWEIGHT, zone, 2, emptyList(), false)
    private fun block(b: Int) = Zone.entries.mapIndexed { i, z -> PlannedExercise(ex(b * 10L + i + 1, "B${b}E$i", z), Equipment.BODYWEIGHT, z, false) }
    private val warm = (0 until 10).map { Exercise(100L + it, "W$it", Category.WARMUP, Zone.entries[it % 4], 1, emptyList(), false) }

    private fun marks(phases: List<Phase>) = phases.indices.associateWith { Landmarks.of(phases, it) }.filterValues { it != Landmark.NONE }

    @Test
    fun `circuit - moitie, dernier bloc puis dernier exercice, une fois chacun`() {
        val plan = WorkoutPlan(SessionSettings(effortSec = 50, transitionSec = 15, pauseSec = 60), warm, (0 until 4).map(::block))
        val phases = Timeline.build(plan)
        val m = marks(phases)
        assertEquals(listOf(Landmark.HALFWAY, Landmark.LAST_BLOCK, Landmark.LAST_EXERCISE), m.values.toList())
        val lastBlock = m.entries.first { it.value == Landmark.LAST_BLOCK }.key
        assertEquals("B3E0", phases[lastBlock].exercise?.name)
        assertEquals("Last block. B3E0, go!", Timeline.script(phases, lastBlock)[0])
        val lastEx = m.entries.first { it.value == Landmark.LAST_EXERCISE }.key
        assertEquals("B3E3", phases[lastEx].exercise?.name)
        val half = m.entries.first { it.value == Landmark.HALFWAY }.key
        val start = phases.take(half).sumOf { it.durationSec }
        assertTrue(start * 2 >= Timeline.totalSeconds(phases))
        assertTrue(Timeline.script(phases, half)[0]!!.endsWith("Halfway through the workout."))
    }

    @Test
    fun `tabata - dernier exercice annonce a son premier tour`() {
        val plan = WorkoutPlan(SessionSettings(format = WorkoutFormat.TABATA), emptyList(), listOf(block(0), block(1)))
        val phases = Timeline.build(plan)
        val lastEx = marks(phases).entries.first { it.value == Landmark.LAST_EXERCISE }.key
        assertEquals(1, phases[lastEx].round)
        assertEquals("B1E3", phases[lastEx].exercise?.name)
        // Pas de « dernier bloc » en Tabata (on y suit les exercices).
        assertTrue(marks(phases).values.none { it == Landmark.LAST_BLOCK })
    }

    @Test
    fun `un seul bloc - pas de dernier bloc`() {
        val phases = Timeline.build(WorkoutPlan(SessionSettings(), emptyList(), listOf(block(0))))
        assertTrue(marks(phases).values.none { it == Landmark.LAST_BLOCK })
        assertEquals(Landmark.LAST_EXERCISE, Landmarks.of(phases, phases.lastIndex))
    }

    @Test
    fun `repères traduits dans les 6 langues`() {
        for (l in AppLanguage.entries) {
            val p = Phrases.of(l)
            assertTrue(l.name, listOf(p.workoutHalfway, p.lastBlock, p.lastRound, p.lastExercise).all { it.isNotBlank() })
        }
    }
}
