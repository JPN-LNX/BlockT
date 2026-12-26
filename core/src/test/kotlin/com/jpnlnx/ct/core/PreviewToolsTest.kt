package com.jpnlnx.ct.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** Finisher, « Refaire ce bloc » et exercices verrouillés dans l'aperçu. */
class PreviewToolsTest {
    private val board: List<Exercise> = ExerciseImporter.parseBoardJson(File("../app/src/main/assets/exercise_board.json").readText())
    private val all = Equipment.entries.associateWith { 20 }
    private val base = SessionSettings(split = all, totalMinutes = 45, cooldown = CooldownMode.ON)

    @Test
    fun `finisher - option decochee par defaut, Circuit seulement`() {
        assertFalse(SessionSettings().finisher)
        assertNull(SessionGenerator(Random(1)).generate(board, base).finisher)
        for (key in FormatKey.entries.filter { it != FormatKey.CIRCUIT }) {
            val s = base.copy(finisher = true).withFormatKey(key)
            assertNull("$key", SessionGenerator(Random(1)).generate(board, s).finisher)
        }
    }

    @Test
    fun `finisher - un Tabata de 4 min sur un exercice inedit, pris sur le temps du circuit`() {
        val with = base.copy(finisher = true)
        assertTrue(SessionGenerator.blockCount(with) < SessionGenerator.blockCount(base))
        for (seed in 0 until 40) {
            val plan = SessionGenerator(Random(seed)).generate(board, with)
            val f = assertNotNullAndGet(plan.finisher)
            assertEquals(Zone.FULL, f.exercise.zone)
            assertFalse(f.exercise.unilateral)
            assertTrue(f.exercise.level in 2..3)
            assertTrue((plan.force + plan.blockExercises).none { it.exercise.key == f.exercise.key })
            assertTrue(plan.estimatedSeconds() <= 45 * 60 + SessionGenerator.NO_PAUSE_MARGIN_SEC)
            val phases = Timeline.build(plan)
            val fin = phases.filter { it.finisher }
            assertEquals(Formats.TABATA_ROUNDS, fin.count { it.type == PhaseType.EFFORT })
            assertEquals(Finisher.seconds(with), fin.sumOf { it.durationSec })
            // Juste avant le retour au calme, et le dernier exercice du circuit annonce le finisher.
            val firstCool = phases.indexOfFirst { it.section == Section.COOLDOWN }
            assertTrue(phases.indexOfLast { it.finisher } < firstCool)
            val lastBlockEffort = phases.indexOfLast { it.type == PhaseType.EFFORT && !it.finisher }
            assertEquals(f.exercise, phases[lastBlockEffort].next)
            // Voix : « Finisher » à l'approche, « Last exercise » reste sur le dernier exercice du circuit.
            val leadIn = phases.indexOfFirst { it.finisher }
            assertTrue(Timeline.script(phases, leadIn).values.any { "Finisher." in it })
            assertEquals(Landmark.LAST_EXERCISE, Landmarks.of(phases, lastBlockEffort))
            assertTrue(fin.indices.none { Landmarks.of(phases, phases.indexOf(fin[it])) == Landmark.LAST_EXERCISE })
            // Compté dans le bilan et dans le matériel.
            assertEquals(plan.mainExercises.map { it.exercise.id }.distinct().size, SessionReview.of(plan, emptyList()).planned)
        }
        // Light Training : un exercice facile ; mode appartement : sans saut ; deload : pas de finisher.
        repeat(20) { seed ->
            val light = SessionGenerator(Random(seed)).generate(board, with.copy(circuitMode = CircuitMode.LIGHT, quiet = true))
            assertTrue(light.finisher!!.exercise.level <= 2 && !light.finisher!!.exercise.impact)
        }
        val deload = Program.apply(with, ProgramWeek(week = 5, weeks = 5))
        assertFalse(deload.finisherActive)
    }

    @Test
    fun `finisher - Changer propose un autre exercice`() {
        val plan = SessionGenerator(Random(2)).generate(board, base.copy(finisher = true))
        val swapped = SessionGenerator(Random(3)).swapFinisher(plan, board)
        assertNotNull(swapped)
        assertNotEquals(plan.finisher!!.exercise.key, swapped!!.finisher!!.exercise.key)
        assertTrue(swapped.blockExercises.none { it.exercise.key == swapped.finisher!!.exercise.key })
    }

    @Test
    fun `refaire un bloc - les autres blocs et les places gardees ne bougent pas`() {
        for (seed in 0 until 20) {
            val gen = SessionGenerator(Random(seed))
            val plan = gen.generate(board, base.copy(forceEnabled = true))
            val redone = gen.regenerateBlock(plan, 1, keep = setOf(2), library = board)
            plan.blocks.forEachIndexed { b, list -> if (b != 1) assertEquals(list, redone.blocks[b]) }
            assertEquals(plan.blocks[1][2], redone.blocks[1][2])
            val changed = (0 until 4).filter { it != 2 }.count { plan.blocks[1][it].exercise.key != redone.blocks[1][it].exercise.key }
            assertTrue("seed $seed", changed >= 2)
            redone.blocks[1].forEachIndexed { pos, pe -> assertEquals(plan.blocks[1][pos].zone, pe.zone) }
            val keys = redone.mainExercises.map { it.exercise.key }
            assertEquals(keys.size, keys.toSet().size)
            if (plan.force.isNotEmpty()) {
                val f = gen.regenerateForce(plan, keep = setOf(0), library = board)
                assertEquals(plan.force[0], f.force[0])
                assertEquals(plan.blocks, f.blocks)
            }
        }
        // Movement Pattern : les schémas des places restent.
        val mp = SessionGenerator(Random(4)).generate(board, base.withFormatKey(FormatKey.MOVEMENT_PATTERN))
        val redone = SessionGenerator(Random(5)).regenerateBlock(mp, 0, emptySet(), board)
        assertEquals(mp.blocks[0].map { it.pattern }, redone.blocks[0].map { it.pattern })
    }

    @Test
    fun `regenerer garde les exercices verrouilles a leur place, sans doublon`() {
        for (seed in 0 until 30) {
            val s = base.copy(totalMinutes = 60, forceEnabled = true, finisher = true)
            val old = SessionGenerator(Random(seed)).generate(board, s)
            val locks = Locks(force = setOf(1), blocks = setOf(0 to 0, 2 to 3), finisher = true)
            val gen = SessionGenerator(Random(seed + 100))
            val fresh = gen.generate(board, s)
            val kept = gen.keepLocked(fresh, old, locks, board)
            if (old.force.size > 1 && fresh.force.size > 1) assertEquals(old.force[1], kept.force[1])
            assertEquals(old.blocks[0][0], kept.blocks[0][0])
            assertEquals(old.blocks[2][3], kept.blocks[2][3])
            assertEquals(old.finisher, kept.finisher)
            val keys = kept.mainExercises.map { it.exercise.key }
            assertEquals("seed $seed", keys.size, keys.toSet().size)
        }
        // Sans verrou, la nouvelle séance est gardée telle quelle.
        val a = SessionGenerator(Random(1)).generate(board, base)
        val b = SessionGenerator(Random(2)).generate(board, base)
        assertEquals(b, SessionGenerator(Random(3)).keepLocked(b, a, Locks(), board))
    }

    private fun <T> assertNotNullAndGet(v: T?): T {
        assertNotNull(v)
        return v!!
    }
}

/** « Pas le matériel sous la main », « Pas en ce moment », durée d'échauffement. */
class ChangeOptionsTest {
    private val board: List<Exercise> = ExerciseImporter.parseBoardJson(File("../app/src/main/assets/exercise_board.json").readText())
    private val weights = SessionSettings(split = mapOf(Equipment.WEIGHTS to 50, Equipment.STRAPS to 50), totalMinutes = 45, forceEnabled = true)

    @Test
    fun `pas le materiel - un exercice au poids du corps de la meme zone et du niveau le plus proche`() {
        var done = 0
        for (seed in 0 until 20) {
            val gen = SessionGenerator(Random(seed))
            val plan = gen.generate(board, weights)
            plan.blocks.forEachIndexed { b, list ->
                list.forEachIndexed { pos, pe ->
                    val place = SessionGenerator.Place.InBlock(b, pos)
                    val out = gen.bodyweightAt(plan, place, board) ?: return@forEachIndexed
                    val n = out.blocks[b][pos]
                    assertEquals(Category.BODYWEIGHT, n.exercise.category)
                    assertEquals(Equipment.BODYWEIGHT, n.equipment)
                    assertEquals(pe.zone, n.zone)
                    assertTrue(kotlin.math.abs(n.exercise.level - pe.targetLevel) <= 1)
                    assertTrue(out.mainExercises.count { it.exercise.key == n.exercise.key } == 1)
                    done++
                }
            }
            plan.force.indices.forEach { i ->
                gen.bodyweightAt(plan, SessionGenerator.Place.Force(i), board)?.let { assertEquals(Category.BODYWEIGHT, it.force[i].exercise.category) }
            }
        }
        assertTrue(done > 100)
        // Déjà au poids du corps : rien à faire.
        val bw = SessionGenerator(Random(1)).generate(board, SessionSettings(totalMinutes = 30))
        assertNull(SessionGenerator(Random(1)).bodyweightAt(bw, SessionGenerator.Place.InBlock(0, 0), board))
        // Movement Pattern : le schéma de la place est gardé.
        val mp = SessionGenerator(Random(2)).generate(board, weights.withFormatKey(FormatKey.MOVEMENT_PATTERN))
        mp.blocks[0].forEachIndexed { pos, pe ->
            SessionGenerator(Random(3)).bodyweightAt(mp, SessionGenerator.Place.InBlock(0, pos), board)?.let {
                assertTrue(it.blocks[0][pos].exercise.hasPattern(pe.pattern))
            }
        }
    }

    @Test
    fun `pas en ce moment - ecarte jusqu'a la date, puis revient`() {
        val e = board.first { it.name == "Kettlebell Swing" }
        assertTrue(e.copy(pausedUntil = System.currentTimeMillis() + 86_400_000L).excluded)
        assertFalse(e.copy(pausedUntil = System.currentTimeMillis() - 1).excluded)
        assertFalse(e.copy(pausedUntil = System.currentTimeMillis() + 86_400_000L).markedExcluded)
        val paused = board.map { if (it.category == Category.WEIGHTS) it.copy(pausedUntil = System.currentTimeMillis() + 86_400_000L) else it }
        repeat(10) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(paused, weights)
            assertTrue(plan.mainExercises.none { it.exercise.category == Category.WEIGHTS })
        }
    }

    @Test
    fun `duree d'echauffement 3, 5 ou 8 min`() {
        for ((minutes, count) in listOf(3 to 6, 5 to 10, 8 to 16)) {
            val s = SessionSettings(totalMinutes = 45, warmupMinutes = minutes)
            assertEquals(count, s.warmupCount)
            val plan = SessionGenerator(Random(minutes)).generate(board, s)
            assertEquals(count, plan.warmup.size)
            assertEquals(count, plan.warmup.distinctBy { it.id }.size)
            assertTrue(plan.estimatedSeconds() <= 45 * 60 + SessionGenerator.NO_PAUSE_MARGIN_SEC)
        }
        // Plus d'échauffement, moins de circuit.
        assertTrue(SessionGenerator.blockCount(SessionSettings(totalMinutes = 45, warmupMinutes = 8)) <
            SessionGenerator.blockCount(SessionSettings(totalMinutes = 45, warmupMinutes = 3)))
    }
}
