package com.jpnlnx.ct.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** Préparation de la séance : mode appartement, matériel à préparer, échauffement accordé. */
class PrepTest {
    private val board: List<Exercise> = ExerciseImporter.parseBoardJson(File("../app/src/main/assets/exercise_board.json").readText())
    private val all = Equipment.entries.associateWith { 20 }

    @Test
    fun `mode appartement - aucun saut dans aucun format, echauffement compris`() {
        val impacts = board.filter { it.impact }.map { it.name }
        assertTrue(impacts.containsAll(listOf("Skater", "Sprawl", "Butt Kicks", "Suspensions Jump Squat", "Bar Burpee Pull-ups", "Lateral Single-Leg Hop")))
        assertTrue(impacts.none { it in setOf("Band Assisted Skater Squat", "Bar Hanging Running Legs", "Lateral Shuffle Push-Up", "Kettlebell Swing") })
        for (key in FormatKey.entries) for (seed in 0 until 15) {
            val s = SessionSettings(split = all, totalMinutes = 60, cooldown = CooldownMode.ON, quiet = true).withFormatKey(key)
            val plan = SessionGenerator(Random(seed)).generate(board, s)
            val names = (plan.warmup + plan.force.map { it.exercise } + plan.blockExercises.map { it.exercise } + plan.cooldown).filter { it.impact }.map { it.name }
            assertTrue("$key/$seed : $names", names.isEmpty())
        }
        // Sans le mode appartement, les sauts restent possibles.
        val loud = (0 until 30).flatMap { SessionGenerator(Random(it)).generate(board, SessionSettings(split = all, totalMinutes = 60)).blockExercises }
        assertTrue(loud.any { it.exercise.impact })
    }

    @Test
    fun `materiel a preparer`() {
        fun ex(name: String, cat: Category) = board.first { it.name == name && it.category == cat }
        assertEquals(setOf(GearItem.KETTLEBELL), Gear.of(ex("Kettlebell Swing", Category.WEIGHTS)))
        assertEquals(setOf(GearItem.PULLUP_BAR, GearItem.BAND), Gear.of(board.first { it.name.startsWith("Bar Band Assisted") }))
        assertEquals(emptySet<GearItem>(), Gear.of(ex("Air Squat", Category.BODYWEIGHT)))
        val s = SessionSettings(split = mapOf(Equipment.WEIGHTS to 50, Equipment.STRAPS to 50), totalMinutes = 45)
        val plan = SessionGenerator(Random(3)).generate(board, s)
        val gear = Gear.of(plan)
        assertTrue(GearItem.STRAPS in gear.items)
        assertTrue(gear.firstStraps != StrapHeight.NONE)
        val order = plan.warmup + plan.force.map { it.exercise } + plan.blockExercises.map { it.exercise }
        assertEquals(order.first { it.category == Category.STRAPS }.height, gear.firstStraps)
        // Séance au poids du corps : rien à préparer.
        val bw = SessionGenerator(Random(3)).generate(board, SessionSettings(totalMinutes = 30, warmup = false))
        assertTrue(Gear.of(bw).items.isEmpty())
    }

    @Test
    fun `echauffement accorde - une seance du haut du corps prepare surtout les epaules`() {
        val upper = SessionSettings(split = mapOf(Equipment.PULLUP_BAR to 50, Equipment.BODYWEIGHT to 50), zones = setOf(Zone.UPPER), totalMinutes = 45)
        val lower = SessionSettings(zones = setOf(Zone.LOWER), totalMinutes = 45)
        var upperShoulder = 0
        var lowerShoulder = 0
        for (seed in 0 until 20) {
            val up = SessionGenerator(Random(seed)).generate(board, upper)
            val low = SessionGenerator(Random(seed)).generate(board, lower)
            assertEquals(SessionGenerator.WARMUP_COUNT, up.warmup.size)
            // Toujours au moins un échauffement par zone.
            assertEquals(Zone.entries.toSet(), up.warmup.map { it.zone }.toSet())
            assertTrue(WarmupFocus.main(up.blockExercises.map { it.exercise }).contains(Joint.SHOULDER))
            upperShoulder += up.warmup.count { Joint.SHOULDER in WarmupFocus.prepares(it) }
            lowerShoulder += low.warmup.count { Joint.SHOULDER in WarmupFocus.prepares(it) }
        }
        assertTrue("épaules : haut $upperShoulder, bas $lowerShoulder", upperShoulder > lowerShoulder + 20)
    }
}

class HistoryCsvTest {
    @Test
    fun `une ligne par seance, dans l'ordre, champs proteges`() {
        val zone = java.time.ZoneOffset.UTC
        val t = java.time.LocalDateTime.of(2026, 12, 20, 7, 30).toInstant(zone).toEpochMilli()
        val csv = HistoryCsv.encode(
            listOf(
                CsvSession(t + 86_400_000, 1500, false, "Tabata", 30, null, "", listOf("Air Squat")),
                CsvSession(t, 2730, true, "For Time", 45, 8, "3/5", listOf("Kettlebell Swing", "Push-Up; wide"), forTimes = listOf(402, -9)),
            ),
            zone,
        )
        val lines = csv.removePrefix("\uFEFF").trimEnd().split("\r\n")
        assertEquals(3, lines.size)
        assertEquals(HistoryCsv.HEADER.joinToString(";"), lines[0])
        assertEquals("2026-12-20;07:30;For Time;45;45.5;oui;8;3/5;2;\"Kettlebell Swing | Push-Up; wide\";;6:42 | plafond (9 ex.)", lines[1])
        assertTrue(lines[2].startsWith("2026-12-21;07:30;Tabata;30;25.0;non;;;1;Air Squat"))
    }
}

class EnduranceTest {
    private val board: List<Exercise> = ExerciseImporter.parseBoardJson(File("../app/src/main/assets/exercise_board.json").readText())

    @Test
    fun `endurance douce - 45 min, efforts de 90 s, niveaux 1-2, sans pause`() {
        val s = SessionSettings(split = mapOf(Equipment.BODYWEIGHT to 50, Equipment.WEIGHTS to 50), cooldown = CooldownMode.ON)
            .withFormatKey(FormatKey.ENDURANCE)
        assertEquals(90, s.effortSec)
        assertEquals(0, s.pauseSec)
        for (seed in 0 until 20) {
            val plan = SessionGenerator(Random(seed)).generate(board, s.copy(circuitMode = CircuitMode.PYRAMID, pauseSec = 60, forceEnabled = true))
            assertEquals(CircuitMode.LIGHT, plan.settings.circuitMode)
            assertTrue(plan.force.isEmpty())
            assertTrue(plan.blockExercises.all { it.exercise.level <= 2 })
            assertTrue(plan.blocks.all { it.size == 4 })
            val phases = Timeline.build(plan)
            assertTrue(phases.none { it.type == PhaseType.PAUSE })
            assertTrue(phases.filter { it.type == PhaseType.EFFORT }.all { it.durationSec == 90 })
            val total = Timeline.totalSeconds(phases)
            assertTrue("$seed : $total s", total in 40 * 60..47 * 60)
        }
        // Effort borné entre 60 et 120 s.
        assertEquals(120, s.copy(effortSec = 200).withEnduranceLocks().effortSec)
        assertEquals(60, s.copy(effortSec = 30).withEnduranceLocks().effortSec)
    }
}
