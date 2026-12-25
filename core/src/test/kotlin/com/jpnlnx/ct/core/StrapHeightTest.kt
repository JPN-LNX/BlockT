package com.jpnlnx.ct.core

import java.io.File
import kotlin.random.Random
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class StrapHeightTest {
    private val board: List<Exercise> = ExerciseImporter.parseBoardJson(File("../app/src/main/assets/exercise_board.json").readText())

    private fun straps(name: String) = StrapHeight.guess(name, Category.STRAPS)

    @Test
    fun heightGuessedFromName() {
        assertEquals(StrapHeight.HIGH, straps("Suspensions Row"))
        assertEquals(StrapHeight.HIGH, straps("Suspensions Y Fly"))
        assertEquals(StrapHeight.HIGH, straps("Suspensions Squat to Row"))
        assertEquals(StrapHeight.HIGH, straps("Suspensions External Rotation Rows"))
        assertEquals(StrapHeight.LOW, straps("Suspensions Knee Tuck"))
        assertEquals(StrapHeight.LOW, straps("Suspensions Hamstring Curl"))
        assertEquals(StrapHeight.LOW, straps("Suspensions Push-up"))
        assertEquals(StrapHeight.LOW, straps("Suspensions Sprinter Plank"))
        assertEquals(StrapHeight.LOW, straps("Suspensions Bulgarian Split Squat"))
        assertEquals(StrapHeight.LOW, straps("Suspensions L-Pull"))
        assertEquals(StrapHeight.LOW, straps("Suspensions Hamstring Runner"))
        assertEquals(StrapHeight.HIGH, straps("Suspensions Kneeling Pull-Up"))
        assertEquals(StrapHeight.MID, straps("Suspensions Standing Push-up"))
        assertEquals(StrapHeight.MID, straps("Suspensions Standing Plank"))
        assertEquals(StrapHeight.MID, straps("Suspensions Split Squat to Chest Press"))
        assertEquals(StrapHeight.MID, straps("Suspensions Pallof Press"))
        assertEquals(StrapHeight.MID, straps("Suspensions Something New"))
        assertEquals(StrapHeight.NONE, StrapHeight.guess("Kettlebell Swing", Category.WEIGHTS))
    }

    @Test
    fun everyStrapsExerciseOfTheLibraryHasAHeight() {
        val s = board.filter { it.category == Category.STRAPS }
        assertTrue(s.isNotEmpty())
        assertTrue(s.all { it.height != StrapHeight.NONE })
        assertTrue(board.filter { it.category != Category.STRAPS }.all { it.height == StrapHeight.NONE })
        // Les trois hauteurs sont représentées.
        assertEquals(StrapHeight.entries.toSet() - StrapHeight.NONE, s.map { it.height }.toSet())
    }

    @Test
    fun storedHeightWinsOverTheGuess() {
        assertEquals(StrapHeight.LOW, StrapHeight.resolve("low", "Suspensions Row", Category.STRAPS))
        assertEquals(StrapHeight.HIGH, StrapHeight.resolve("", "Suspensions Row", Category.STRAPS))
        assertEquals(StrapHeight.NONE, StrapHeight.resolve("low", "Push-Ups", Category.BODYWEIGHT))
    }

    private fun changesInBlocks(plan: WorkoutPlan): Int = plan.blocks.sumOf { b ->
        val h = b.map { it.exercise.height }.filter { it != StrapHeight.NONE }
        h.zipWithNext().count { (a, c) -> a != c }
    }

    @Test
    fun strapsOnlyCircuitKeepsOneHeightPerBlockMostOfTheTime() {
        val settings = SessionSettings(split = mapOf(Equipment.STRAPS to 100), totalMinutes = 45, circuitMode = CircuitMode.ALTERNATE,
            forceEnabled = false, warmup = false)
        var changes = 0
        var blocks = 0
        repeat(40) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(board, settings)
            changes += changesInBlocks(plan)
            blocks += plan.blocks.size
            // Les règles existantes passent avant : zones dans l'ordre haut, bas, core, full body.
            plan.blocks.forEach { b -> assertEquals(Zone.entries.take(b.size), b.map { it.zone }) }
        }
        // Sans regroupement, un bloc de 4 exercices aux sangles change de hauteur environ 2 fois.
        assertTrue("changements par bloc : $changes / $blocks", changes.toDouble() / blocks < 1.1)
    }

    @Test
    fun transitionLengthenedAndAnnouncedWhenHeightChanges() {
        fun ex(id: Long, name: String, zone: Zone) = Exercise(id, name, Category.STRAPS, zone, 2)
        val row = ex(1, "Suspensions Row", Zone.UPPER)
        val squat = ex(2, "Suspensions Squat", Zone.LOWER)
        val tuck = ex(3, "Suspensions Knee Tuck", Zone.CORE)
        val press = ex(4, "Suspensions Split Squat to Chest Press", Zone.FULL)
        val settings = SessionSettings(split = mapOf(Equipment.STRAPS to 100), effortSec = 50, transitionSec = 15, pauseSec = 60,
            warmup = false, forceEnabled = false)
        val block = listOf(row, squat, tuck, press).map { PlannedExercise(it, Equipment.STRAPS, it.zone, false) }
        val plan = WorkoutPlan(settings, emptyList(), listOf(block))
        val phases = Timeline.build(plan)
        val transitions = phases.filter { it.type == PhaseType.TRANSITION }
        // Row → Squat : même hauteur, 15 s ; Squat → Tuck et Tuck → Press : changement, 30 s.
        assertEquals(listOf(15, 30, 30), transitions.map { it.durationSec })
        assertEquals(listOf(StrapHeight.NONE, StrapHeight.LOW, StrapHeight.MID), transitions.map { it.straps })
        // Préparation : hauteur du premier exercice annoncée, sans allonger.
        assertEquals(StrapHeight.HIGH, phases.first().straps)
        assertEquals(Timeline.GET_READY_SEC, phases.first().durationSec)
        // Annonce dès le début de la transition, dans la langue de la voix.
        val k = phases.indexOf(transitions[1])
        assertTrue(Timeline.script(phases, k)[0]!!.contains("Straps low."))
        assertTrue(Timeline.script(phases, k, Phrases.FR)[0]!!.contains("Sangles en bas."))
        // Compté dans la durée totale.
        assertEquals(4 * 50 + 15 + 30 + 30, Timeline.totalSeconds(phases) - Timeline.GET_READY_SEC)
    }

    @Test
    fun imposedRhythmKeepsItsDurationButAnnouncesTheHeight() {
        val row = Exercise(1, "Suspensions Row", Category.STRAPS, Zone.UPPER, 2)
        val tuck = Exercise(3, "Suspensions Knee Tuck", Category.STRAPS, Zone.CORE, 2)
        val settings = SessionSettings(split = mapOf(Equipment.STRAPS to 100), format = WorkoutFormat.EMOM, warmup = false, forceEnabled = false)
        val block = listOf(row, tuck).map { PlannedExercise(it, Equipment.STRAPS, it.zone, false) }
        val phases = Timeline.build(WorkoutPlan(settings, emptyList(), listOf(block)))
        val rest = phases.first { it.type == PhaseType.REST && it.next == tuck }
        assertEquals(Formats.EMOM_REST, rest.durationSec)
        assertEquals(StrapHeight.LOW, rest.straps)
    }

    @Test
    fun heightGroupingHoldsWithAHistory() {
        // Avec un historique (dates de dernière réalisation par séance), la hauteur passe avant les moins récents.
        val settings = SessionSettings(split = mapOf(Equipment.STRAPS to 100), totalMinutes = 45, circuitMode = CircuitMode.ALTERNATE,
            forceEnabled = false, warmup = false)
        var changes = 0
        var blocks = 0
        repeat(5) { seed ->
            val gen = SessionGenerator(Random(seed))
            val last = mutableMapOf<Long, Long>()
            var prev: Rotation.Previous? = null
            for (k in 1..12) {
                val plan = gen.generate(board, settings, Rotation.from(prev, FormatKey.CIRCUIT, last))
                if (k > 4) { changes += changesInBlocks(plan); blocks += plan.blocks.size }
                plan.blockExercises.forEach { last[it.exercise.id] = k * 1000L }
                prev = Rotation.Previous(FormatKey.CIRCUIT, plan.blockExercises.map { it.exercise.id })
            }
        }
        assertTrue("changements par bloc : $changes / $blocks", changes.toDouble() / blocks < 1.7)
    }
}
