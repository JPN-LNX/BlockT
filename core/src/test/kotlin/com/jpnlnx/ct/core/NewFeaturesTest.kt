package com.jpnlnx.ct.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.sql.DriverManager
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/** Formats Tabata, EMOM, AMRAP et pyramide, retour au calme, « Trop dur », voix en 6 langues, statistiques. */
class NewFeaturesTest {
    private val board: List<Exercise> = ExerciseImporter.parseBoardJson(File("../app/src/main/assets/exercise_board.json").readText())

    private fun settings(format: WorkoutFormat = WorkoutFormat.CIRCUIT, minutes: Int = 45, cooldown: CooldownMode = CooldownMode.OFF) =
        SessionSettings(
            split = mapOf(Equipment.BODYWEIGHT to 50, Equipment.WEIGHTS to 50), totalMinutes = minutes,
            format = format, cooldown = cooldown, circuitMode = CircuitMode.ALTERNATE,
        )

    @Test
    fun `chaque format tient dans la duree totale et garde l'ordre des zones`() {
        // Mobilité : voir MobilityTest (zones en boucle, mais sans exercice de chaque zone garanti).
        for (format in WorkoutFormat.entries - WorkoutFormat.MOBILITY) {
            for (minutes in listOf(20, 30, 45, 60)) {
                val s = settings(format, minutes, CooldownMode.ON)
                val plan = SessionGenerator(Random(minutes)).generate(board, s)
                assertTrue("$format $minutes : ${plan.estimatedSeconds()}", plan.estimatedSeconds() <= minutes * 60)
                assertTrue("$format sans exercice", plan.blockExercises.isNotEmpty())
                plan.blockExercises.forEachIndexed { i, pe -> assertEquals("$format $i", Zone.entries[i % 4], pe.zone) }
                if (format != WorkoutFormat.CIRCUIT) assertTrue(plan.force.isEmpty())
                assertEquals(plan.blockExercises.size, plan.blockExercises.map { it.exercise.key }.toSet().size)
            }
        }
    }

    @Test
    fun `tabata - 8 tours de 20 s et 10 s de repos, 1 min entre exercices`() {
        val plan = SessionGenerator(Random(1)).generate(board, settings(WorkoutFormat.TABATA, 30).copy(warmup = false))
        val phases = Timeline.build(plan)
        val n = plan.blockExercises.size
        assertEquals(n * 8, phases.count { it.type == PhaseType.EFFORT && it.durationSec == 20 })
        assertEquals(n * 7, phases.count { it.type == PhaseType.REST && it.durationSec == 10 })
        assertEquals(n - 1, phases.count { it.type == PhaseType.PAUSE })
        val first = phases.indexOfFirst { it.type == PhaseType.EFFORT }
        assertTrue(Timeline.script(phases, first)[0]!!.startsWith("Round 1. "))
        // Repos de 10 s : seulement « Rest. » et le décompte.
        val rest = Timeline.script(phases, first + 1)
        assertEquals("Rest.", rest[0])
        assertTrue(rest.values.none { it.contains("Halfway") })
    }

    @Test
    fun `emom - une minute par exercice, 40 s d'effort et 20 s de recuperation, 4 exercices 3 fois par bloc`() {
        val plan = SessionGenerator(Random(2)).generate(board, settings(WorkoutFormat.EMOM, 30).copy(warmup = false))
        val all = Timeline.build(plan)
        val phases = all.filter { it.type == PhaseType.EFFORT }
        assertEquals(plan.blocks.size * 12, phases.size)
        assertTrue(phases.all { it.durationSec == 40 })
        // Une récupération de 20 s après chaque minute, sauf la dernière de la séance.
        assertEquals(phases.size - 1, all.count { it.type == PhaseType.REST && it.durationSec == 20 })
        assertEquals(plan.blocks[0][0].exercise, phases[4].exercise)
        assertEquals(5, phases[4].round)
        assertTrue(Timeline.script(Timeline.build(plan), 1)[0]!!.startsWith("Minute 1. "))
    }

    @Test
    fun `amrap - un bloc de 4 exercices par AMRAP, annonce de la derniere minute`() {
        val s = settings(WorkoutFormat.AMRAP, 45).copy(amrapMinutes = 12, warmup = false)
        val plan = SessionGenerator(Random(3)).generate(board, s)
        val phases = Timeline.build(plan)
        val amraps = phases.filter { it.type == PhaseType.AMRAP }
        assertEquals(plan.blocks.size, amraps.size)
        assertEquals(3, amraps.size)
        assertTrue(amraps.all { it.durationSec == 720 && it.group.size == 4 })
        val script = Timeline.script(phases, phases.indexOf(amraps[0]))
        assertTrue(script[0]!!.contains("AMRAP, 12 minutes"))
        assertEquals("One minute left", script[660])
    }

    @Test
    fun `pyramide - efforts de 20 a 50 s puis de 50 a 20 s`() {
        val plan = SessionGenerator(Random(4)).generate(board, settings(WorkoutFormat.PYRAMID, 30).copy(warmup = false))
        val efforts = Timeline.build(plan).filter { it.type == PhaseType.EFFORT }
        assertEquals(0, plan.blockExercises.size % 8)
        assertEquals(Formats.PYRAMID_STEPS, efforts.take(8).map { it.durationSec })
    }

    @Test
    fun `retour au calme - 4 a 6 etirements selon les zones travaillees, dans le temps reserve`() {
        for (minutes in listOf(20, 45)) {
            val s = settings(minutes = minutes, cooldown = CooldownMode.OFFER)
            val plan = SessionGenerator(Random(minutes)).generate(board, s)
            assertTrue(plan.cooldown.size in 4..6)
            assertTrue(plan.cooldown.all { it.category == Category.COOLDOWN })
            val sec = plan.cooldown.sumOf { Timeline.cooldownSeconds(it) } + Timeline.GET_READY_SEC
            assertTrue(sec <= SessionGenerator.cooldownSeconds(s))
            // Pas d'étirement à la barre sans la barre cochée.
            assertTrue(plan.cooldown.none { it.name.startsWith("Bar ") })
            val phases = Timeline.build(plan)
            assertEquals(PhaseType.COOLDOWN, phases.last().type)
            assertTrue(plan.estimatedSeconds() <= minutes * 60)
        }
        // Désactivé : aucun étirement, le circuit reprend le temps.
        val off = SessionGenerator(Random(1)).generate(board, settings())
        assertTrue(off.cooldown.isEmpty())
        // Séance du haut du corps : plus d'étirements du haut que du bas.
        val upper = List(12) { Zone.UPPER } + List(2) { Zone.LOWER }
        val picked = SessionGenerator(Random(5)).cooldown(board, upper, 240)
        assertTrue(picked.count { it.zone == Zone.UPPER } > picked.count { it.zone == Zone.LOWER })
    }

    @Test
    fun `etirement unilateral - changement de cote a la moitie, sans decompte`() {
        val e = board.first { it.category == Category.COOLDOWN && it.unilateral }
        val phases = listOf(Phase(PhaseType.COOLDOWN, Timeline.cooldownSeconds(e), e))
        val script = Timeline.script(phases, 0)
        assertEquals(e.name, script[0])
        assertEquals("Switch sides", script[30])
        assertNull(script[59])
    }

    @Test
    fun `trop dur - exclu au second appui, tire moins souvent au premier`() {
        val excluded = board.map { if (it.category == Category.BODYWEIGHT && it.zone == Zone.UPPER) it.copy(tooHard = 2) else it }
        repeat(5) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(excluded, settings())
            assertTrue(plan.blockExercises.none { it.exercise.excluded })
        }
        // Premier appui : sur 200 tirages, l'exercice marqué sort bien moins souvent qu'un autre.
        val pool = board.filter { it.category == Category.BODYWEIGHT && it.zone == Zone.CORE && !it.isHard }.take(4)
        val marked = pool.first().copy(tooHard = 1)
        val lib = listOf(marked) + pool.drop(1)
        var hits = 0
        val g = SessionGenerator(Random(7))
        val s = SessionSettings(split = mapOf(Equipment.BODYWEIGHT to 100), totalMinutes = 10, warmup = false, forceEnabled = false, circuitMode = CircuitMode.LIGHT)
        repeat(200) {
            val plan = g.generate(lib + board.filter { it.category == Category.BODYWEIGHT && it.zone != Zone.CORE }, s)
            if (plan.blockExercises.any { it.exercise.id == marked.id }) hits++
        }
        assertTrue("marqué tiré $hits fois sur 200", hits in 1..120)
        // Le bouton « Changer » ne propose pas d'exercice exclu.
        val plan = SessionGenerator(Random(1)).generate(board, settings())
        val swapped = SessionGenerator(Random(1)).swap(plan, 0, 0, excluded)
        assertNotNull(swapped)
        assertFalse(swapped!!.blocks[0][0].exercise.excluded)
    }

    @Test
    fun `trop facile - moins souvent au premier appui, exclu au second, et bascule avec trop dur`() {
        assertEquals(-1, Exercise.afterTooEasy(0))
        assertEquals(-2, Exercise.afterTooEasy(-1))
        assertEquals(-2, Exercise.afterTooEasy(-2))
        assertEquals(-1, Exercise.afterTooEasy(2))
        assertEquals(1, Exercise.afterTooHard(-2))
        assertEquals(2, Exercise.afterTooHard(1))
        val e = board.first()
        assertTrue(e.copy(tooHard = -1).lessOften && !e.copy(tooHard = -1).excluded)
        assertTrue(e.copy(tooHard = -2).excluded && !e.copy(tooHard = -2).lessOften)
        assertFalse(e.copy(tooHard = 0).lessOften || e.copy(tooHard = 0).excluded)

        val excluded = board.map { if (it.category == Category.BODYWEIGHT && it.zone == Zone.UPPER) it.copy(tooHard = -2) else it }
        repeat(5) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(excluded, settings())
            assertTrue(plan.blockExercises.none { it.exercise.excluded })
        }
        val pool = board.filter { it.category == Category.BODYWEIGHT && it.zone == Zone.CORE && !it.isHard }.take(4)
        val marked = pool.first().copy(tooHard = -1)
        val lib = listOf(marked) + pool.drop(1) + board.filter { it.category == Category.BODYWEIGHT && it.zone != Zone.CORE }
        val g = SessionGenerator(Random(7))
        val s = SessionSettings(split = mapOf(Equipment.BODYWEIGHT to 100), totalMinutes = 10, warmup = false, forceEnabled = false, circuitMode = CircuitMode.LIGHT)
        var hits = 0
        repeat(200) { if (g.generate(lib, s).blockExercises.any { it.exercise.id == marked.id }) hits++ }
        assertTrue("marqué Trop facile tiré $hits fois sur 200", hits in 1..120)
    }

    @Test
    fun `voix - phrases traduites, conseils techniques en anglais`() {
        val cue = board.first { it.cues.isNotEmpty() && !it.unilateral }
        val phases = listOf(Phase(PhaseType.TRANSITION, 15, next = cue), Phase(PhaseType.EFFORT, 40, cue))
        for (lang in AppLanguage.entries) {
            val p = Phrases.of(lang)
            val lines = Timeline.lines(phases, 1, p)
            assertEquals(p.go(cue.name), lines[0]!!.single().text)
            assertTrue(lines.values.flatten().any { it.english && it.text == cue.cues.first() })
            assertEquals(p.halfway, lines[20]!!.single().text)
        }
        assertEquals("Suivant : ${cue.name}", Timeline.script(phases, 0, Phrases.FR)[0])
        assertEquals(AppLanguage.ZH, AppLanguage.fromTag("zh-Hans-CN"))
        assertEquals(AppLanguage.FR, AppLanguage.fromTag("fr-FR"))
        assertEquals(AppLanguage.EN, AppLanguage.fromTag("de"))
        assertEquals(AppLanguage.AR, AppLanguage.fromTag("ar"))
        assertEquals(AppLanguage.AR, AppLanguage.fromTag("ar-u-nu-latn"))
        assertEquals(AppLanguage.AR, AppLanguage.fromTag("ar-MA"))
    }

    @Test
    fun `serie de semaines - objectif hebdomadaire`() {
        val zone = ZoneId.of("Europe/Paris")
        val monday = LocalDate.of(2026, 12, 14)
        fun at(d: LocalDate) = d.atTime(18, 0).atZone(zone).toInstant().toEpochMilli()
        // 2 séances cette semaine, 2 la précédente, 1 celle d'avant.
        val days = listOf(monday, monday.plusDays(2), monday.minusDays(7), monday.minusDays(5), monday.minusDays(14))
        val sessions = days.map { SessionSummary(at(it), 1800, emptyList()) }
        val now = Instant.ofEpochMilli(at(monday.plusDays(3)))
        assertEquals(3, Stats.compute(sessions, now, zone, goal = 1).streakWeeks)
        assertEquals(2, Stats.compute(sessions, now, zone, goal = 2).streakWeeks)
        assertEquals(0, Stats.compute(sessions, now, zone, goal = 3).streakWeeks)
    }

    @Test
    fun `statistiques - periode, zones, materiel, RPE, plus et moins tires`() {
        val zone = ZoneId.of("Europe/Paris")
        val today = LocalDate.of(2026, 12, 19)
        fun at(d: LocalDate) = d.atTime(18, 0).atZone(zone).toInstant().toEpochMilli()
        val a = board.first { it.category == Category.WEIGHTS && it.zone == Zone.LOWER }
        val b = board.first { it.category == Category.BODYWEIGHT && it.zone == Zone.CORE }
        val warm = board.first { it.category == Category.WARMUP }
        val records = listOf(
            SessionRecord(at(today), 1800, listOf(warm, a, b, a), rpe = 7),
            SessionRecord(at(today.minusDays(10)), 1200, listOf(a), rpe = 9),
            SessionRecord(at(today.minusDays(60)), 3600, listOf(b), rpe = null),
        )
        val now = Instant.ofEpochMilli(at(today))
        val w4 = Insights.compute(records, board, StatsPeriod.WEEKS_4, now, zone)
        assertEquals(2, w4.sessions)
        assertEquals(3000, w4.totalSec)
        assertEquals(4, w4.weeks.size)
        assertEquals(750, w4.weeklyAverageSec)
        assertEquals(8.0, w4.averageRpe!!, 0.001)
        assertEquals(a.name to 2, w4.most.first())
        assertEquals(2, w4.zones[Zone.LOWER])
        assertEquals(1, w4.zones[Zone.CORE])
        assertEquals(2, w4.equipment[Category.WEIGHTS])
        assertNull(w4.equipment[Category.WARMUP])
        assertTrue(w4.least.all { it.second == 0 })
        assertEquals(Pattern.NONE, w4.patterns.keys.last())
        assertTrue(w4.patterns.values.sum() >= 3)
        val all = Insights.compute(records, board, StatsPeriod.ALL, now, zone)
        assertEquals(3, all.sessions)
        assertEquals(3, all.months.size)
        assertEquals(listOf(1, 0, 2), all.months.map { it.sessions })
        val m3 = Insights.compute(records, board, StatsPeriod.MONTHS_3, now, zone)
        assertEquals(13, m3.weeks.size)
        assertEquals(3, m3.sessions)
    }

    @Test
    fun `migration 5 vers 6 - trop dur a 0, RPE et tours vides, donnees gardees`() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { c ->
            c.createStatement().use { st ->
                st.execute(
                    "CREATE TABLE exercises (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, category TEXT NOT NULL, " +
                        "zone INTEGER NOT NULL, level INTEGER NOT NULL, cues TEXT NOT NULL, unilateral INTEGER NOT NULL, " +
                        "halfway INTEGER NOT NULL DEFAULT 1, lastDone INTEGER, favorite INTEGER NOT NULL DEFAULT 0, block TEXT NOT NULL DEFAULT 'circuit')"
                )
                st.execute(
                    "CREATE TABLE sessions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, startedAt INTEGER NOT NULL, endedAt INTEGER NOT NULL, " +
                        "activeSec INTEGER NOT NULL, completed INTEGER NOT NULL, planJson TEXT NOT NULL, doneJson TEXT NOT NULL)"
                )
                st.execute("INSERT INTO exercises VALUES (7, 'Kettlebell Goblet Squat', 'poids', 2, 3, 'Chest up', 0, 1, 1700000000000, 1, 'force')")
                st.execute("INSERT INTO sessions VALUES (1, 10, 20, 600, 1, '{}', '[]')")
                Migrations.SQL_5_6.forEach(st::execute)
                st.executeQuery("SELECT tooHard, favorite, block FROM exercises").use { r ->
                    assertTrue(r.next()); assertEquals(0, r.getInt(1)); assertEquals(1, r.getInt(2)); assertEquals("force", r.getString(3))
                }
                st.executeQuery("SELECT rpe, rounds, activeSec FROM sessions").use { r ->
                    assertTrue(r.next()); assertNull(r.getObject(1)); assertNull(r.getObject(2)); assertEquals(600, r.getInt(3))
                }
                st.execute("UPDATE sessions SET rpe = 7 WHERE startedAt = 10")
                st.executeQuery("SELECT rpe FROM sessions").use { r -> r.next(); assertEquals(7, r.getInt(1)) }
            }
        }
    }
}
