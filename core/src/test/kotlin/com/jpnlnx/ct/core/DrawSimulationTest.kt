package com.jpnlnx.ct.core

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Des milliers de séances tirées avec des réglages au hasard (formats, matériels et parts, zones, niveaux, durées,
 * bloc force, programme, favoris, « Trop dur ») : aucune ne doit enfreindre les règles du tirage.
 * Les lignes « Info » sont des limites connues ou des choix de règle, comptées sans faire échouer le test.
 * Pour simuler sur une sauvegarde de l'appli : CT_SIM_BACKUP=chemin/vers/sauvegarde.json (rapport dans
 * core/build/draw-simulation.txt, ou CT_SIM_OUT).
 */
class DrawSimulationTest {

    private val board: List<Exercise> = ExerciseImporter.parseBoardJson(File("../app/src/main/assets/exercise_board.json").readText())

    private fun failures(r: DrawSimulation.Report) = r.counts.keys.filterNot { it.startsWith("Info") }

    @Test
    fun `aucune regle du tirage enfreinte sur des milliers de seances`() {
        val reports = mutableListOf(
            "Bibliothèque de l'appli" to DrawSimulation.run(board, Rotation.NONE, 2000, 1),
            "Bibliothèque de l'appli, favoris et Trop dur" to DrawSimulation.run(board, Rotation.NONE, 2000, 2, marks = true),
        )
        System.getenv("CT_SIM_BACKUP")?.let { path ->
            val b = DrawSimulation.readBackup(File(path).readText())
            reports += "Sauvegarde (${b.exercises.size} exercices)" to DrawSimulation.run(b.exercises, b.rotation, 6000, 3)
        }
        val text = reports.joinToString("") { (name, r) -> "== $name ==\n$r" }
        File(System.getenv("CT_SIM_OUT") ?: "build/draw-simulation.txt").apply { parentFile?.mkdirs() }.writeText(text)
        assertTrue(text, reports.all { failures(it.second).isEmpty() })
    }
}
