package com.jpnlnx.ct.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** Tag « mob » et format Mobilité. */
class MobilityTest {
    private val board: List<Exercise> = ExerciseImporter.parseBoardJson(File("../app/src/main/assets/exercise_board.json").readText())

    private fun mobility(minutes: Int = 20): SessionSettings =
        SessionSettings(split = mapOf(Equipment.WEIGHTS to 100), cooldown = CooldownMode.OFFER)
            .withFormatKey(FormatKey.MOBILITY).copy(totalMinutes = minutes)

    @Test
    fun `tag mob - 34 exercices de mobilite et 27 etirements, sans materiel`() {
        val mob = board.filter { it.mob }
        assertEquals(34, mob.count { it.category == Category.WARMUP })
        assertEquals(27, mob.count { it.category == Category.COOLDOWN })
        assertTrue(mob.all { it.category.isRoutine && it.availableWith(emptyList()) })
        assertFalse(board.first { it.name == "Bar Passive Hang" }.mob)
        assertFalse(board.first { it.name == "Butt Kicks" }.mob)
        assertTrue(board.first { it.name == "90/90 Hip Switch" }.mob)
    }

    @Test
    fun `reglages de base - 20 min, 40 s et 10 s, sans pause`() {
        val s = mobility()
        assertEquals(FormatTiming(20, 40, 10, 0, forceEnabled = false, amrapMinutes = 10), s.timing)
        assertTrue(s.mobility)
        assertFalse(s.forceActive)
    }

    @Test
    fun `seance - mobilite puis etirements, ni echauffement ni retour au calme, tient dans la duree`() {
        for (minutes in listOf(10, 20, 30, 40)) {
            repeat(5) { seed ->
                val plan = SessionGenerator(Random(seed)).generate(board, mobility(minutes))
                assertTrue(plan.warmup.isEmpty())
                assertTrue(plan.cooldown.isEmpty())
                assertTrue(plan.force.isEmpty())
                assertEquals(2, plan.blocks.size)
                assertTrue(plan.blocks[0].all { it.exercise.mob && it.exercise.category == Category.WARMUP })
                assertTrue(plan.blocks[1].all { it.exercise.mob && it.exercise.category == Category.COOLDOWN })
                assertEquals(Mobility.FINAL_STRETCH, plan.blocks[1].last().exercise.name)
                val keys = plan.blockExercises.map { it.exercise.key }
                assertEquals(keys.size, keys.toSet().size)
                val sec = plan.estimatedSeconds()
                assertTrue("$minutes min : $sec s", sec <= minutes * 60)
                assertTrue("$minutes min : $sec s", sec >= minutes * 60 - 90)
            }
        }
    }

    @Test
    fun `seance de 20 min - environ 22 exercices, zones cochees en boucle`() {
        val plan = SessionGenerator(Random(1)).generate(board, mobility())
        assertTrue("${plan.blockExercises.size}", plan.blockExercises.size in 18..24)
        assertEquals(Zone.entries.take(4), plan.blocks[0].take(4).map { it.zone })
        val upper = SessionGenerator(Random(1)).generate(board, mobility().copy(zones = setOf(Zone.UPPER)))
        assertTrue(upper.blocks[0].take(4).all { it.zone == Zone.UPPER })
    }

    @Test
    fun `deroule - effort 40 s, etirement 45 s (90 s unilateral), transitions de 10 s, aucune pause`() {
        val plan = SessionGenerator(Random(2)).generate(board, mobility())
        val phases = Timeline.build(plan)
        assertEquals(0, phases.count { it.type == PhaseType.PAUSE || it.type == PhaseType.WARMUP || it.type == PhaseType.COOLDOWN })
        val efforts = phases.filter { it.type == PhaseType.EFFORT }
        assertEquals(plan.blockExercises.size, efforts.size)
        efforts.forEach { p ->
            val expected = if (p.exercise!!.category == Category.WARMUP) 40 else if (p.exercise.unilateral) 90 else 45
            assertEquals(p.exercise.name, expected, p.durationSec)
        }
        assertTrue(phases.filter { it.type == PhaseType.TRANSITION }.all { it.durationSec == 10 })
    }

    @Test
    fun `rotation - les exercices des 2 dernieres seances sont ecartes s'il reste d'autres choix`() {
        val first = SessionGenerator(Random(3)).generate(board, mobility())
        val recent = first.blockExercises.map { it.exercise.id }.toSet() - board.first { it.name == Mobility.FINAL_STRETCH }.id
        val second = SessionGenerator(Random(4)).generate(board, mobility(), Rotation(recentIds = recent))
        val dynamic = second.blocks[0].map { it.exercise.id }
        // 33 exercices de mobilité pour une douzaine de places : aucun ne revient.
        assertTrue(dynamic.none { it in recent })
    }

    @Test
    fun `changer - un autre exercice mob de la meme categorie`() {
        val plan = SessionGenerator(Random(5)).generate(board, mobility())
        val swapped = SessionGenerator(Random(6)).swap(plan, 1, 0, board)!!
        val e = swapped.blocks[1][0].exercise
        assertTrue(e.mob && e.category == Category.COOLDOWN)
        assertFalse(e.key in plan.blockExercises.map { it.exercise.key })
    }
}
