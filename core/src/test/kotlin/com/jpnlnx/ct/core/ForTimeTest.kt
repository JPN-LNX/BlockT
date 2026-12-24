package com.jpnlnx.ct.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** Format For Time : 3 tours d'un bloc de 4 exercices, plafond 10 min, reps standard par niveau. */
class ForTimeTest {
    private val board: List<Exercise> = ExerciseImporter.parseBoardJson(File("../app/src/main/assets/exercise_board.json").readText())

    private fun forTime(): SessionSettings =
        SessionSettings(split = mapOf(Equipment.BODYWEIGHT to 50, Equipment.WEIGHTS to 50))
            .withFormatKey(FormatKey.FOR_TIME)

    private fun ex(name: String) = board.first { it.name == name }

    @Test
    fun `reglages de base - 45 min et 2 min entre les For Time`() {
        val s = forTime()
        assertEquals(WorkoutFormat.FOR_TIME, s.format)
        assertEquals(45, s.totalMinutes)
        assertEquals(120, s.pauseSec)
    }

    @Test
    fun `objectifs - 12 reps facile, 8 difficile, 30 s pour un gainage ou un porte`() {
        val easy = board.first { !it.category.isRoutine && it.level in 1..2 && !ForTime.isHold(it) && !it.unilateral }
        val hard = board.first { !it.category.isRoutine && it.level in 3..4 && !ForTime.isHold(it) && !it.unilateral }
        assertEquals(ForTime.Target(reps = 12), ForTime.target(easy))
        assertEquals(ForTime.Target(reps = 8), ForTime.target(hard))
        val plank = board.first { !it.category.isRoutine && it.name.contains("Plank", true) && ForTime.isHold(it) && !it.unilateral }
        assertEquals(ForTime.Target(seconds = 30), ForTime.target(plank))
        assertTrue(board.filter { it.pattern == Pattern.CARRY }.all { ForTime.isHold(it) })
        assertFalse(ForTime.isHold(ex("Kettlebell Swing")))
        // Postures tenues sans « hold » dans le nom.
        assertTrue(ForTime.isHold(ex("Planche Lean")) && ForTime.isHold(ex("Crow Pose")))
        assertTrue(board.filter { it.name.contains("Plank Jack", true) || it.name.contains("Shoulder Tap", true) }.none { ForTime.isHold(it) })
    }

    @Test
    fun `seance - blocs de 4, une phase par bloc plafonnee a 10 min, tient dans 45 min`() {
        repeat(5) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(board, forTime())
            assertTrue(plan.blocks.isNotEmpty())
            assertTrue(plan.blocks.all { it.size == 4 })
            val phases = Timeline.build(plan)
            val ft = phases.filter { it.type == PhaseType.FOR_TIME }
            assertEquals(plan.blocks.size, ft.size)
            assertTrue(ft.all { it.durationSec == ForTime.CAP_SEC && it.group.size == 4 && it.rounds == ForTime.ROUNDS })
            assertEquals(12, ForTime.steps(ft.first().group).size)
            val sec = plan.estimatedSeconds()
            assertTrue("$sec s", sec <= 45 * 60)
            assertTrue("$sec s", sec >= 38 * 60)
        }
    }

    @Test
    fun `annonce - depart, objectif de la premiere etape et minute restante`() {
        val plan = SessionGenerator(Random(3)).generate(board, forTime())
        val phases = Timeline.build(plan)
        val i = phases.indexOfFirst { it.type == PhaseType.FOR_TIME }
        val lines = Timeline.lines(phases, i, Phrases.EN)
        val first = phases[i].group.first()
        assertTrue(lines[0]!!.joinToString { it.text }.contains("For time. 3 rounds, 10 minute cap"))
        assertTrue(lines[0]!!.joinToString { it.text }.contains(first.name))
        assertEquals("One minute left", lines[ForTime.CAP_SEC - 60]!!.single().text)
        assertTrue(lines.keys.none { it in 1 until ForTime.CAP_SEC - 60 })
    }

    @Test
    fun `resultats - encodage du temps et du plafond`() {
        assertEquals("312,-9", ForTime.encode(listOf(312, -9)))
        assertEquals(listOf(312, -9), ForTime.decode("312,-9"))
        assertEquals(emptyList<Int>(), ForTime.decode(null))
    }
}
