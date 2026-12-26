package com.jpnlnx.ct.core

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/**
 * Annonces de la même seconde (départ, hauteur des sangles, moitié de la séance) réunies en une phrase : en file
 * d'attente, la deuxième partait plusieurs secondes après sa seconde (contrôle des séances complètes, 26 décembre 2026).
 */
class MergedAnnouncementsTest {

    private val board: List<Exercise> = ExerciseImporter.parseBoardJson(File("../app/src/main/assets/exercise_board.json").readText())

    @Test
    fun `une seule phrase par seconde et par langue, hauteur des sangles et moitie de seance comprises`() {
        val s = SessionSettings(split = mapOf(Equipment.STRAPS to 100), totalMinutes = 30, formatDefaults = SessionSettings.FORMAT_DEFAULTS)
        var straps = 0
        var halfway = 0
        repeat(5) { seed ->
            val phases = Timeline.build(SessionGenerator(Random(seed)).generate(board, s))
            phases.indices.forEach { i ->
                val lines = Timeline.lines(phases, i, Phrases.EN)
                lines.forEach { (sec, l) ->
                    assertTrue("phase $i, seconde $sec : $l", l.groupBy { it.english }.values.all { it.size == 1 })
                }
                val first = lines[0]?.joinToString(" ") { it.text } ?: ""
                if (phases[i].straps != StrapHeight.NONE) {
                    straps++
                    assertTrue(first, first.contains(Phrases.EN.straps(phases[i].straps)))
                }
                if (Landmarks.of(phases, i) == Landmark.HALFWAY) {
                    halfway++
                    assertTrue(first, first.contains(Phrases.EN.workoutHalfway))
                }
            }
        }
        assertTrue("aucune annonce de sangles", straps > 0)
        assertTrue("aucune moitié de séance", halfway > 0)
    }
}
