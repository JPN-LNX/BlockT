package com.jpnlnx.ct.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExerciseInfoTest {
    private val sample = ExerciseInfo.parse(
        """{"Kettlebell Swing": {"en": "Hinge and swing.", "fr": "Basculer et balancer.", "es": " "},
            "Plank": {"fr": "Gainage."}}"""
    )
    private val swing = Exercise(1, "Kettlebell Swing", Category.WEIGHTS, Zone.FULL, 2)

    @Test
    fun `langue demandee, puis anglais, puis francais`() {
        assertEquals("Basculer et balancer.", sample.builtin("Kettlebell Swing", AppLanguage.FR))
        assertEquals("Hinge and swing.", sample.builtin("kettlebell swing", AppLanguage.ES))
        assertEquals("Hinge and swing.", sample.builtin("Kettlebell Swing", AppLanguage.ZH))
        assertEquals("Gainage.", sample.builtin("Plank", AppLanguage.AR))
        assertNull(sample.builtin("Bird Dog", AppLanguage.FR))
    }

    @Test
    fun `le texte de l'utilisateur passe avant la description integree`() {
        assertEquals("Basculer et balancer.", sample.text(swing, AppLanguage.FR))
        assertEquals("Mon texte", sample.text(swing.copy(info = "  Mon texte "), AppLanguage.FR))
        assertEquals("", sample.text(swing.copy(name = "Unknown"), AppLanguage.FR))
    }

    @Test
    fun `codes de langue du fichier`() {
        assertEquals(listOf("en", "fr", "es", "zh", "hi", "ar"), AppLanguage.entries.map(ExerciseInfo::code))
    }

    @Test
    fun `import txt et html - champ info`() {
        val txt = ExerciseImporter.parseTxt("Goblet Squat;poids;bas;3;Chest up;Info: Tenir la kettlebell contre la poitrine.")
        val e = txt.exercises.single()
        assertEquals(listOf("Chest up"), e.cues)
        assertEquals("Tenir la kettlebell contre la poitrine.", e.info)
        val html = ExerciseImporter.parseBoardHtml(
            "@@DATA_START [{\"name\":\"Plank Jacks\",\"cat\":\"pdc\",\"col\":3,\"diff\":2,\"info\":\"Planche, pieds qui s'écartent.\"}] @@DATA_END"
        )
        assertEquals("Planche, pieds qui s'écartent.", html.exercises.single().info)
    }

    @Test
    fun `toute la bibliotheque integree a sa description dans les 6 langues`() {
        val board = ExerciseImporter.parseBoardJson(File("../app/src/main/assets/exercise_board.json").readText())
        val info = ExerciseInfo.parse(File("../app/src/main/assets/exercise_info.json").readText())
        val missing = board.filter { !info.complete(it.name) }.map { it.name }
        assertTrue("Descriptions manquantes ou incomplètes : $missing", missing.isEmpty())
    }
}
