package com.jpnlnx.ct.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** Réglages de base de chaque format (45 min), mémoire des réglages format par format, format HIIT. */
class FormatPresetsTest {
    private val board: List<Exercise> = ExerciseImporter.parseBoardJson(File("../app/src/main/assets/exercise_board.json").readText())

    /** Séance de base : échauffement et retour au calme (5 + 4 min), tout le matériel courant. */
    private fun base(key: FormatKey): SessionSettings =
        SessionSettings(split = mapOf(Equipment.BODYWEIGHT to 50, Equipment.WEIGHTS to 50), cooldown = CooldownMode.OFFER)
            .withFormatKey(key).withBaseTiming()

    @Test
    fun `reglages de base - nombre de blocs prevu pour 45 min`() {
        assertEquals(7, SessionGenerator.blockCount(base(FormatKey.CIRCUIT)))
        assertEquals(7, SessionGenerator.exerciseCount(base(FormatKey.TABATA)))
        assertEquals(3, SessionGenerator.blockCount(base(FormatKey.EMOM)))
        assertEquals(3, SessionGenerator.blockCount(base(FormatKey.AMRAP)))
        assertEquals(10, SessionGenerator.blockCount(base(FormatKey.PYRAMID)))
        assertEquals(4, SessionGenerator.blockCount(base(FormatKey.HIIT)))
        assertEquals(MovementPattern.Layout(3, 3, 10), MovementPattern.layout(base(FormatKey.MOVEMENT_PATTERN)))
    }

    @Test
    fun `reglages de base - chaque format tient dans 45 min et en remplit l'essentiel`() {
        for (key in FormatKey.entries - FormatKey.MOBILITY) {
            val s = base(key)
            assertEquals(45, s.totalMinutes)
            assertFalse(s.forceActive)
            val plan = SessionGenerator(Random(key.ordinal)).generate(board, s)
            val sec = plan.estimatedSeconds()
            assertTrue("$key : $sec s", sec <= 45 * 60)
            // Au moins 42 min (Tabata : 7 exercices, environ 42 min échauffement et retour au calme compris).
            assertTrue("$key : $sec s", sec >= 41 * 60)
        }
    }

    @Test
    fun `chaque format garde ses reglages, repris quand on y revient`() {
        val circuit = base(FormatKey.CIRCUIT).copy(effortSec = 30, totalMinutes = 60)
        val hiit = circuit.withFormatKey(FormatKey.HIIT)
        assertEquals(WorkoutFormat.HIIT, hiit.format)
        assertEquals(FormatPresets.base(FormatKey.HIIT), hiit.timing)
        val back = hiit.copy(pauseSec = 90).withFormatKey(FormatKey.CIRCUIT)
        assertEquals(30, back.effortSec)
        assertEquals(60, back.totalMinutes)
        assertEquals(90, back.withFormatKey(FormatKey.HIIT).pauseSec)
        // Bouton « Réglages de base ».
        assertTrue(back.withBaseTiming().hasBaseTiming)
        assertEquals(50, back.withBaseTiming().effortSec)
        assertEquals(15, back.withBaseTiming().transitionSec)
    }

    @Test
    fun `movement pattern - passe par la memoire et rend le materiel en le quittant`() {
        val s = base(FormatKey.CIRCUIT).copy(zones = setOf(Zone.UPPER), effortSec = 30)
        val mp = s.withFormatKey(FormatKey.MOVEMENT_PATTERN)
        assertTrue(mp.movementPattern)
        assertEquals(50, mp.effortSec)
        assertEquals(Zone.entries.toSet(), mp.zones)
        val back = mp.withFormatKey(FormatKey.CIRCUIT)
        assertFalse(back.movementPattern)
        assertEquals(setOf(Zone.UPPER), back.zones)
        assertEquals(30, back.effortSec)
    }

    @Test
    fun `anciens reglages - le format en cours recoit une fois ses reglages de base`() {
        val old = SessionSettings(totalMinutes = 60, forceEnabled = true, format = WorkoutFormat.AMRAP)
        val s = old.withCurrentFormatDefaults()
        assertEquals(FormatPresets.base(FormatKey.AMRAP), s.timing)
        assertEquals(SessionSettings.FORMAT_DEFAULTS, s.formatDefaults)
        val edited = s.copy(totalMinutes = 30)
        assertEquals(30, edited.withCurrentFormatDefaults().totalMinutes)
    }

    @Test
    fun `hiit - 4 exercices 2 fois par bloc, effort puis recuperation, pause entre blocs`() {
        val plan = SessionGenerator(Random(4)).generate(board, base(FormatKey.HIIT))
        val phases = Timeline.build(plan).filter { it.format == WorkoutFormat.HIIT }
        val efforts = phases.filter { it.type == PhaseType.EFFORT }
        assertEquals(plan.blocks.size * 8, efforts.size)
        assertTrue(efforts.all { it.durationSec == 30 })
        assertEquals(plan.blocks.size * 7, phases.count { it.type == PhaseType.REST && it.durationSec == 30 })
        assertEquals(plan.blocks.size - 1, phases.count { it.type == PhaseType.PAUSE && it.durationSec == 60 })
        // Même exercice au 1er et au 5e effort du bloc (2e tour), tour annoncé.
        assertEquals(efforts[0].exercise, efforts[4].exercise)
        assertEquals(2, efforts[4].round)
        val all = Timeline.build(plan)
        assertTrue(Timeline.script(all, all.indexOf(efforts[4]))[0]!!.startsWith("Round 2. "))
    }

    @Test
    fun `regle de base 50 s - 15 s, reglages de base de la version 1 restes tels quels mis a jour`() {
        assertEquals(FormatTiming(45, 50, 15, 60, forceEnabled = false, amrapMinutes = 10), FormatPresets.base(FormatKey.CIRCUIT))
        val v1 = SessionSettings(formatDefaults = 1).withTiming(FormatPresets.baseV1(FormatKey.CIRCUIT))
            .copy(formatMemory = mapOf(FormatKey.PYRAMID to FormatPresets.baseV1(FormatKey.PYRAMID), FormatKey.AMRAP to FormatTiming(30, 45, 15, 60, false, 8)))
        val s = v1.withCurrentFormatDefaults()
        assertEquals(FormatPresets.base(FormatKey.CIRCUIT), s.timing)
        assertEquals(setOf(FormatKey.AMRAP), s.formatMemory.keys)
        assertEquals(FormatPresets.base(FormatKey.PYRAMID), s.withFormatKey(FormatKey.PYRAMID).timing)
        // Réglages modifiés à la main : gardés.
        val edited = SessionSettings(formatDefaults = 1).withTiming(FormatTiming(30, 40, 10, 45, false, 10))
        assertEquals(30, edited.withCurrentFormatDefaults().totalMinutes)
        assertEquals(40, edited.withCurrentFormatDefaults().effortSec)
    }
}
