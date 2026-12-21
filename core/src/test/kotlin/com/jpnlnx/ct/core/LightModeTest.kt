package com.jpnlnx.ct.core

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** Mode Light Training : uniquement des exercices de niveau 1 et 2 dans le circuit. */
class LightModeTest {

    private val board: List<Exercise> = ExerciseImporter.parseBoardJson(
        File("../app/src/main/assets/exercise_board.json").readText()
    )

    private fun settings(split: Map<Equipment, Int>, minutes: Int = 45) =
        SessionSettings(split = split, totalMinutes = minutes, forceEnabled = false, circuitMode = CircuitMode.LIGHT)

    private val splits = listOf(
        mapOf(Equipment.BODYWEIGHT to 100),
        mapOf(Equipment.WEIGHTS to 100),
        mapOf(Equipment.STRAPS to 50, Equipment.BAND to 50),
        mapOf(Equipment.BODYWEIGHT to 30, Equipment.PULLUP_BAR to 30, Equipment.WEIGHTS to 40),
        mapOf(Equipment.PULLUP_BAR to 100),
    )

    @Test
    fun `le circuit ne contient que des exercices de niveau 1 et 2`() {
        for (split in splits) for (minutes in listOf(20, 45, 90)) for (seed in 0 until 20) {
            val plan = SessionGenerator(Random(seed)).generate(board, settings(split, minutes))
            val hard = plan.blockExercises.filter { it.exercise.isHard }
            assertTrue("$split $minutes min, graine $seed : ${hard.map { it.exercise.name }}", hard.isEmpty())
            assertTrue(plan.blockExercises.none { it.hardSlot })
            // Ordre des zones conservé : haut, bas, core, full body.
            plan.blocks.forEach { b -> assertTrue(b.map { it.zone } == Zone.entries.toList() || b.any { it.complement }) }
            // Pas de doublon.
            assertTrue(plan.blockExercises.map { it.exercise.key }.toSet().size == plan.blockExercises.size)
        }
    }

    @Test
    fun `le bouton Changer reste en niveau 1 et 2`() {
        val split = mapOf(Equipment.BODYWEIGHT to 50, Equipment.WEIGHTS to 50)
        for (seed in 0 until 20) {
            val gen = SessionGenerator(Random(seed))
            var plan = gen.generate(board, settings(split))
            repeat(10) { k ->
                plan = gen.swap(plan, k % plan.blocks.size, k % 4, board) ?: plan
            }
            assertTrue(plan.blockExercises.none { it.exercise.isHard })
        }
    }
}
