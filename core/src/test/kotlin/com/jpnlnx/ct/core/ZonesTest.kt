package com.jpnlnx.ct.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** Choix d'une ou plusieurs zones : blocs de 4, zones cochées en boucle. */
class ZonesTest {
    private val board: List<Exercise> = ExerciseImporter.parseBoardJson(File("../app/src/main/assets/exercise_board.json").readText())

    private fun settings(zones: Set<Zone>, mode: CircuitMode, format: WorkoutFormat = WorkoutFormat.CIRCUIT) = SessionSettings(
        split = mapOf(Equipment.BODYWEIGHT to 50, Equipment.WEIGHTS to 50), totalMinutes = 45,
        zones = zones, circuitMode = mode, format = format, cooldown = CooldownMode.ON,
    )

    @Test
    fun `seules les zones cochees sortent, en boucle dans l'ordre haut bas core full body`() {
        val choices = listOf(setOf(Zone.UPPER), setOf(Zone.CORE, Zone.UPPER), setOf(Zone.LOWER, Zone.CORE, Zone.FULL))
        for (zones in choices) for (mode in CircuitMode.entries) for (format in WorkoutFormat.entries - WorkoutFormat.MOBILITY) for (seed in 1..3) {
            val s = settings(zones, mode, format)
            val plan = SessionGenerator(Random(seed)).generate(board, s)
            val order = s.activeZones
            assertTrue(plan.blockExercises.isNotEmpty())
            plan.blockExercises.forEachIndexed { i, pe ->
                assertEquals("$zones $mode $format $i", order[i % order.size], pe.zone)
                // Light : plus aucun facile de la zone, un facile d'une autre zone cochée plutôt qu'un difficile.
                if (mode == CircuitMode.LIGHT && pe.exercise.zone != pe.zone) {
                    assertTrue("$zones $mode $format $i ${pe.exercise.name}", pe.exercise.zone in zones && !pe.exercise.isHard)
                } else assertEquals("$zones $mode $format $i ${pe.exercise.name}", pe.zone, pe.exercise.zone)
            }
            plan.force.forEach { assertTrue("force ${it.exercise.name}", it.exercise.zone in zones) }
            assertTrue(plan.blocks.dropLast(1).all { it.size == SessionGenerator.BLOCK_SIZE } || format == WorkoutFormat.TABATA)
            assertTrue(plan.estimatedSeconds() <= 45 * 60)
        }
    }

    @Test
    fun `alternance facile difficile gardee avec deux zones`() {
        val plan = SessionGenerator(Random(4)).generate(board, settings(setOf(Zone.UPPER, Zone.CORE), CircuitMode.ALTERNATE))
        plan.blocks.forEachIndexed { b, block ->
            block.forEachIndexed { p, pe -> assertEquals(SessionGenerator.isHardSlot(b, p), pe.exercise.isHard) }
        }
    }

    @Test
    fun `toutes les zones par defaut, aucune zone vaut toutes`() {
        assertEquals(Zone.entries, SessionSettings().activeZones)
        assertEquals(Zone.entries, SessionSettings(zones = emptySet()).activeZones)
    }

    @Test
    fun `changer garde la zone`() {
        val gen = SessionGenerator(Random(5))
        val plan = gen.generate(board, settings(setOf(Zone.LOWER), CircuitMode.PYRAMID))
        val swapped = gen.swap(plan, 0, 1, board)!!
        assertEquals(Zone.LOWER, swapped.blocks[0][1].exercise.zone)
    }
}
