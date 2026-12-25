package com.jpnlnx.ct.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class SplitTest {
    @Test
    fun `repartition egale par pas de 10`() {
        assertEquals(listOf(40, 30, 30), Split.equal(listOf(Equipment.WEIGHTS, Equipment.STRAPS, Equipment.BAND)).values.toList())
        assertEquals(listOf(50, 50), Split.equal(listOf(Equipment.BODYWEIGHT, Equipment.BAND)).values.toList())
        assertEquals(listOf(30, 30, 20, 20), Split.equal(Equipment.entries.take(4)).values.toList())
        assertEquals(List(5) { 20 }, Split.equal(Equipment.entries).values.toList())
    }

    @Test
    fun `ajuster un curseur garde un total de 100 et au moins 10 par materiel`() {
        val start = Split.equal(listOf(Equipment.WEIGHTS, Equipment.STRAPS, Equipment.BAND))
        val a = Split.adjust(start, Equipment.WEIGHTS, 80)
        assertEquals(100, a.values.sum())
        assertEquals(mapOf(Equipment.WEIGHTS to 80, Equipment.STRAPS to 10, Equipment.BAND to 10), a)
        val b = Split.adjust(a, Equipment.WEIGHTS, 100)
        assertEquals(80, b[Equipment.WEIGHTS])
        val c = Split.adjust(a, Equipment.WEIGHTS, 33)
        assertEquals(30, c[Equipment.WEIGHTS])
        assertEquals(100, c.values.sum())
        assertTrue(c.values.all { it >= 10 && it % 10 == 0 })
    }

    @Test
    fun `allocation au plus fort reste`() {
        val counts = Split.allocate(mapOf(Equipment.WEIGHTS to 40, Equipment.STRAPS to 30, Equipment.BAND to 30), 28)
        assertEquals(28, counts.values.sum())
        assertEquals(11, counts[Equipment.WEIGHTS])
        assertEquals(setOf(8, 9), setOf(counts[Equipment.STRAPS], counts[Equipment.BAND]))
        assertEquals(mapOf(Equipment.BODYWEIGHT to 4), Split.allocate(mapOf(Equipment.BODYWEIGHT to 100), 4))
    }
}

class TimelineTest {
    private fun ex(id: Long, name: String, zone: Zone, level: Int, cat: Category = Category.BODYWEIGHT, cues: List<String> = emptyList(), uni: Boolean = false) =
        Exercise(id, name, cat, zone, level, cues, uni)

    private val block = Zone.entries.mapIndexed { i, z -> PlannedExercise(ex(i.toLong() + 1, "Ex$i", z, 2), Equipment.BODYWEIGHT, z, false) }
    private val warm = (0 until 10).map { ex(100L + it, "W$it", Zone.entries[it % 4], 1, Category.WARMUP) }

    @Test
    fun `enchainement complet et duree`() {
        val s = SessionSettings(effortSec = 40, transitionSec = 20, pauseSec = 60)
        val plan = WorkoutPlan(s, warm, listOf(block, block))
        val phases = Timeline.build(plan)
        val types = phases.map { it.type }
        assertEquals(PhaseType.GET_READY, types.first())
        assertEquals(10, types.count { it == PhaseType.WARMUP })
        assertEquals(8, types.count { it == PhaseType.EFFORT })
        assertEquals(1, types.count { it == PhaseType.PAUSE })
        assertEquals(PhaseType.EFFORT, types.last())
        // Transitions : 1 après l'échauffement + 3 par bloc.
        assertEquals(7, types.count { it == PhaseType.TRANSITION })
        assertEquals(plan.estimatedSeconds() + Timeline.GET_READY_SEC + 20, Timeline.totalSeconds(phases))
    }

    @Test
    fun `sans transition les efforts s'enchainent`() {
        val plan = WorkoutPlan(SessionSettings(transitionSec = 0), emptyList(), listOf(block))
        val phases = Timeline.build(plan)
        assertEquals(listOf(PhaseType.GET_READY) + List(4) { PhaseType.EFFORT }, phases.map { it.type })
        assertEquals("Ex1, go!", Timeline.script(phases, 2)[0])
    }

    @Test
    fun `annonces vocales`() {
        val cued = block.toMutableList()
        cued[1] = cued[1].copy(exercise = cued[1].exercise.copy(name = "Kettlebell Swing", cues = listOf("Drive with your hips"), unilateral = false))
        cued[2] = cued[2].copy(exercise = cued[2].exercise.copy(cues = listOf("Steady hips, slow"), unilateral = true, halfway = false))
        val plan = WorkoutPlan(SessionSettings(effortSec = 40, transitionSec = 15, pauseSec = 60), emptyList(), listOf(cued, block))
        val phases = Timeline.build(plan)
        val transition = phases.indexOfFirst { it.type == PhaseType.TRANSITION }
        val t = Timeline.script(phases, transition)
        assertEquals("Rest. Next: Kettlebell Swing", t[0])
        assertEquals("3", t[12]); assertEquals("2", t[13]); assertEquals("1", t[14])

        val effort = Timeline.script(phases, transition + 1)
        assertEquals("Kettlebell Swing, go!", effort[0])
        assertEquals("Halfway!", effort[20])
        // Conseil technique entre le départ et la mi-exercice.
        assertEquals("Drive with your hips", effort[10])
        assertEquals(1, effort.values.count { it == "Drive with your hips" })
        // Décompte à la fin de l'exercice.
        assertEquals("3", effort[37]); assertEquals("2", effort[38]); assertEquals("1", effort[39])
        // Mi-parcours de la transition de 15 s.
        assertEquals("Halfway!", t[7])

        val uni = Timeline.script(phases, phases.indexOfFirst { it.exercise?.unilateral == true })
        // Exercice unilatéral : conseil, puis « Switch in 3, 2, 1 » pour changer de côté pile à la mi-exercice.
        assertEquals("Steady hips, slow", uni[8])
        assertEquals("Switch in 3", uni[17]); assertEquals("2", uni[18]); assertEquals("1", uni[19])
        // Pas d'annonce à la mi-exercice.
        assertNull(uni[20])
        assertTrue(uni.values.none { it.contains("Halfway") })

        val pause = Timeline.script(phases, phases.indexOfFirst { it.type == PhaseType.PAUSE })
        assertEquals("Rest. Break, back in 60 seconds", pause[0])
        assertEquals("Halfway!", pause[30])
        assertEquals("Next: Ex0", pause[50])
        assertEquals("1", pause[59])

        // Le dernier exercice de la séance est annoncé comme tel et a aussi son décompte ; « Workout complete » suit.
        val last = Timeline.script(phases, phases.lastIndex)
        assertEquals("Last exercise. Ex3, go!", last[0])
        assertEquals("1", last[39])
    }

    @Test
    fun `echauffement - nom, mi-parcours et decompte`() {
        val plan = WorkoutPlan(SessionSettings(), warm, listOf(block))
        val phases = Timeline.build(plan)
        val w = Timeline.script(phases, 1)
        assertEquals("W0", w[0])
        assertEquals("Halfway!", w[15])
        assertEquals("3", w[27]); assertEquals("1", w[29])
        // Préparation : pas de mi-parcours, mais le décompte.
        val ready = Timeline.script(phases, 0)
        assertTrue(ready.values.none { it.contains("Halfway") })
        assertEquals("1", ready[9])
    }

    @Test
    fun `pause a zero - une transition separe les blocs`() {
        val s = SessionSettings(effortSec = 30, transitionSec = 10, pauseSec = 0)
        val plan = WorkoutPlan(s, emptyList(), listOf(block, block))
        val phases = Timeline.build(plan)
        assertEquals(0, phases.count { it.type == PhaseType.PAUSE })
        assertEquals(7, phases.count { it.type == PhaseType.TRANSITION })
        assertEquals(plan.estimatedSeconds() + Timeline.GET_READY_SEC, Timeline.totalSeconds(phases))
        assertTrue(SessionGenerator.blockCount(s.copy(totalMinutes = 20)) >= 1)
    }

    @Test
    fun `conseil technique avant la mi-exercice, et seulement s'il a la place`() {
        fun effort(d: Int, uni: Boolean) = Phase(PhaseType.EFFORT, d, ex(1, "Ex", Zone.CORE, 2, cues = listOf("", "Tight core, slow"), uni = uni))
        assertEquals(11 to "Tight core, slow", Timeline.cue(effort(45, false)))
        assertEquals(9 to "Tight core, slow", Timeline.cue(effort(45, true)))
        assertEquals(7 to "Tight core, slow", Timeline.cue(effort(30, false)))
        assertEquals(6 to "Tight core, slow", Timeline.cue(effort(30, true)))
        // Trop court : le conseil empièterait sur la mi-exercice ou le changement de côté.
        assertNull(Timeline.cue(effort(8, false)))
        assertNull(Timeline.cue(effort(14, true)))
        // Un effort unilatéral de 10 s sans place pour « Switch in 3 » n'a aucune annonce à la mi-exercice.
        val phases = listOf(Phase(PhaseType.EFFORT, 10, ex(1, "Ex", Zone.CORE, 2, uni = true)))
        assertNull(Timeline.script(phases, 0)[5])
        // Annonce de mi-temps réglable par exercice.
        val on = listOf(Phase(PhaseType.EFFORT, 40, ex(1, "Ex", Zone.CORE, 2, uni = true).copy(halfway = true)))
        assertEquals("Switch in 3", Timeline.script(on, 0)[17]); assertEquals("Halfway!", Timeline.script(on, 0)[20])
        val off = listOf(Phase(PhaseType.EFFORT, 40, ex(1, "Ex", Zone.CORE, 2).copy(halfway = false)))
        assertTrue(Timeline.script(off, 0).values.none { it.contains("Halfway") })
        assertTrue(ex(1, "Ex", Zone.CORE, 2).halfway)
    }
}

class ImporterTest {
    @Test
    fun `import txt avec en-tete, erreurs et doublons`() {
        val txt = """
            Nom;Catégorie;Zone;Niveau;Consigne
            Diamond Push-ups;Poids du corps;Haut;4;Keep your body straight
            Kettlebell Swing;Poids;Full body;2;Drive with your hips|Squeeze your glutes
            TRX Row;Sangles;Haut;7
            Band Thing;Inconnu;Haut;2
            Kettlebell Swing;Poids;Full body;2
            Band Face Pull;Elastique;Haut du corps;2
        """.trimIndent()
        val r = ExerciseImporter.parse(txt, existingNames = listOf("band face pull"), fileName = "exos.txt")
        assertEquals(listOf("Diamond Push-ups", "Kettlebell Swing"), r.exercises.map { it.name })
        assertEquals(listOf("Drive with your hips", "Squeeze your glutes"), r.exercises[1].cues)
        assertEquals(Category.WEIGHTS, r.exercises[1].category)
        assertEquals(Zone.FULL, r.exercises[1].zone)
        assertEquals(2, r.errors.size)
        assertEquals(listOf("Kettlebell Swing", "Band Face Pull"), r.duplicates)
    }

    @Test
    fun `import html au format Exercise Board`() {
        val html = """
            <html><script>
            // @@DATA_START
              const EXERCISES = [
              { "id": 1, "name": "Bar Hold", "cat": "pdc", "col": 1, "diff": 1 },
              { "id": 2, "name": "TRX Row", "cat": "sangles", "col": 1, "diff": 1 },
              { "id": 3, "name": "Broken", "cat": "pdc", "col": 9, "diff": 1 }
            ];
              // @@DATA_END
            </script></html>
        """.trimIndent()
        val r = ExerciseImporter.parse(html, fileName = "board.html")
        assertEquals(2, r.exercises.size)
        assertTrue(r.exercises[0].isBar)
        assertEquals(1, r.errors.size)
        assertTrue(ExerciseImporter.parse("<html>rien</html>", fileName = "x.html").errors.isNotEmpty())
    }

    @Test
    fun `categorie Bar - anciens exercices Bar en poids du corps ou elastique`() {
        assertEquals(Category.BAR, Category.resolve(Category.BODYWEIGHT, "Bar Hold"))
        assertEquals(Category.BAR, Category.resolve(Category.BAND, " Bar Band Assisted Negative Pull-up"))
        assertEquals(Category.BAND, Category.resolve(Category.BAND, "Band Assisted Squat"))
        assertEquals(Category.BODYWEIGHT, Category.resolve(Category.BODYWEIGHT, "Barbell-free Squat"))
        assertEquals(Category.STRAPS, Category.resolve(Category.STRAPS, "Bar TRX Row"))
        assertEquals(Category.BAR, Category.fromCode("bar"))
        assertEquals(Category.BAR, Category.parse("Barre de traction"))

        val bandBar = Exercise(1, "Bar Band Assisted Pull-up", Category.BAR, Zone.UPPER, 3)
        assertTrue(Equipment.PULLUP_BAR.accepts(bandBar))
        assertFalse(Equipment.BAND.accepts(bandBar))
        assertFalse(Equipment.BODYWEIGHT.accepts(bandBar))
        assertEquals("Bar", Equipment.PULLUP_BAR.label)
    }
}

class StatsTest {
    @Test
    fun `temps, semaines consecutives et top`() {
        val zone = ZoneOffset.UTC
        fun at(d: LocalDate) = d.atTime(10, 0).toInstant(zone).toEpochMilli()
        val today = LocalDate.of(2026, 10, 28) // mercredi
        val sessions = listOf(
            SessionSummary(at(today), 1800, listOf("A", "B")),
            SessionSummary(at(today.minusDays(2)), 1200, listOf("A")),
            SessionSummary(at(today.minusWeeks(1)), 600, listOf("C")),
            SessionSummary(at(today.minusWeeks(2)), 600, listOf("A")),
            SessionSummary(at(today.minusWeeks(4)), 600, listOf("B")),
        )
        val s = Stats.compute(sessions, Instant.ofEpochMilli(at(today)), zone)
        assertEquals(3000, s.weekSec)
        assertEquals(4200, s.monthSec)
        assertEquals(3, s.streakWeeks)
        assertEquals(8, s.weeks.size)
        assertEquals(2, s.weeks.last().sessions)
        assertEquals("A" to 3, s.top.first())
    }
}
