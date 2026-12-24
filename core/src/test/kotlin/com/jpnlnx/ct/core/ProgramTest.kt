package com.jpnlnx.ct.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import kotlin.random.Random

/** Programme : cycle de semaines avec progression par les niveaux et deload la dernière semaine. */
class ProgramTest {

    private val board: List<Exercise> = ExerciseImporter.parseBoardJson(
        File("../app/src/main/assets/exercise_board.json").readText()
    )

    /** Lundi 7 décembre 2026. */
    private val monday = LocalDate.of(2026, 12, 7)
    private val config = ProgramConfig(enabled = true, weeks = 5, startDay = monday.toEpochDay(), advance = ProgramAdvance.CALENDAR)

    @Test
    fun `desactive, pas de semaine`() {
        assertNull(Program.week(config.copy(enabled = false), monday))
    }

    @Test
    fun `au calendrier, la semaine change chaque lundi et le cycle recommence`() {
        assertEquals(1, Program.week(config, monday)!!.week)
        assertEquals(1, Program.week(config, monday.plusDays(6))!!.week)
        assertEquals(2, Program.week(config, monday.plusDays(7))!!.week)
        assertEquals(5, Program.week(config, monday.plusWeeks(4))!!.week)
        assertTrue(Program.week(config, monday.plusWeeks(4))!!.deload)
        assertEquals(1, Program.week(config, monday.plusWeeks(5))!!.week)
    }

    @Test
    fun `semaine ratee repetee`() {
        val c = config.copy(advance = ProgramAdvance.CALENDAR_REPEAT)
        val d = monday.toEpochDay()
        // Objectif 3 : il faut 2 séances. Semaine 1 : 2 séances ; semaine 2 : 1 seule ; semaine 3 : 2.
        val days = listOf(d, d + 2, d + 8, d + 14, d + 16)
        assertEquals(2, Program.week(c, monday.plusWeeks(1), days, 3)!!.week)
        assertEquals(2, Program.week(c, monday.plusWeeks(2), days, 3)!!.week)
        assertEquals(3, Program.week(c, monday.plusWeeks(3), days, 3)!!.week)
    }

    @Test
    fun `progression facultative, deload garde`() {
        val c = config.copy(progression = false)
        val w4 = Program.week(c, monday.plusWeeks(3))!!
        assertEquals(0.0, w4.levelShift, 0.0)
        assertEquals(4, w4.maxLevel)
        val base = SessionGenerator.blockLevels(6)
        assertEquals(base, Program.shiftLevels(base, w4.levelShift))
        assertTrue(Program.week(c, monday.plusWeeks(4))!!.deload)
    }

    @Test
    fun `a la main`() {
        val c = config.copy(advance = ProgramAdvance.MANUAL, manualWeek = 4)
        assertEquals(4, Program.week(c, monday.plusWeeks(10))!!.week)
    }

    @Test
    fun `les temps ne changent pas, le deload raccourcit et retire le bloc force`() {
        val s = SessionSettings(totalMinutes = 60, effortSec = 50, transitionSec = 15, forceEnabled = true)
        val w3 = Program.apply(s, ProgramWeek(3, 5))
        assertEquals(60, w3.totalMinutes)
        assertTrue(w3.forceEnabled)
        val deload = Program.apply(s, ProgramWeek(5, 5))
        assertEquals(40, deload.totalMinutes)
        assertEquals(false, deload.forceEnabled)
        assertEquals(50, deload.effortSec)
        assertEquals(15, deload.transitionSec)
        assertEquals(s.pauseSec, deload.pauseSec)
    }

    @Test
    fun `la pyramide monte de semaine en semaine`() {
        val base = SessionGenerator.blockLevels(6)
        val weeks = (1..4).map { Program.shiftLevels(base, ProgramWeek(it, 5).levelShift) }
        assertEquals(base, weeks[0])
        assertEquals(base.map { (it + 1).coerceAtMost(4) }, weeks[3])
        // Chaque semaine a au moins autant de niveaux 3-4 que la précédente, et la somme des niveaux monte.
        weeks.zipWithNext().forEach { (a, b) ->
            assertTrue(b.count { it >= 3 } >= a.count { it >= 3 })
            assertTrue(b.sum() > a.sum())
        }
    }

    @Test
    fun `seances generees, deload sans niveau 4`() {
        val split = mapOf(Equipment.BODYWEIGHT to 50, Equipment.WEIGHTS to 50)
        for (mp in listOf(false, true)) for (seed in 0 until 20) {
            val s = SessionSettings(split = split, totalMinutes = 60, effortSec = 50, transitionSec = 15)
                .withMovementPattern(mp)
            val deload = SessionGenerator(Random(seed)).generate(board, Program.apply(s, ProgramWeek(5, 5)))
            assertTrue(deload.force.isEmpty())
            assertTrue("MP=$mp graine $seed", deload.blockExercises.none { it.exercise.level >= 4 })
            val w1 = SessionGenerator(Random(seed)).generate(board, Program.apply(s, ProgramWeek(1, 5)))
            val w4 = SessionGenerator(Random(seed)).generate(board, Program.apply(s, ProgramWeek(4, 5)))
            assertTrue(deload.blockExercises.size < w1.blockExercises.size || mp && deload.blockExercises.size <= w1.blockExercises.size)
            assertTrue(
                "MP=$mp graine $seed",
                w4.blockExercises.sumOf { it.targetLevel } > w1.blockExercises.sumOf { it.targetLevel },
            )
        }
    }
}
