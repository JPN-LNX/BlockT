package com.jpnlnx.ct.data

import com.jpnlnx.ct.core.Block
import com.jpnlnx.ct.core.Pattern
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {

    private val v2 = """{"app":"CT","version":2,"exportedAt":1,
        "exercises":[
          {"id":7,"name":"Kettlebell Goblet Squat","category":"poids","zone":2,"level":3,"cues":"","unilateral":false,"halfway":true,"lastDone":1700000000000,"favorite":true},
          {"id":8,"name":"Arm Circles","category":"echauffement","zone":1,"level":1,"cues":"","unilateral":false,"halfway":true,"lastDone":null,"favorite":false}
        ],
        "sessions":[{"id":1,"startedAt":10,"endedAt":20,"activeSec":600,"completed":true,"planJson":"{}","doneJson":"[]"}],
        "favorites":[],"settings":{"split":{"BODYWEIGHT":100},"totalMinutes":45,"effortSec":45,"transitionSec":15,"pauseSec":90,"warmup":true}}"""

    @Test
    fun `import v2 - sans block, tout en circuit, le reste garde`() {
        val b = CtJson.decodeFromString<Backup>(v2)
        assertEquals(2, b.version)
        val ex = b.exercises.map { it.withValidBlock() }
        assertEquals(listOf("circuit", "circuit"), ex.map { it.block })
        assertEquals(1700000000000L, ex[0].lastDone)
        assertEquals(true, ex[0].favorite)
        assertEquals(1, b.sessions.size)
        // Réglages d'avant le bloc force : valeurs par défaut du bloc force, durée gardée.
        assertEquals(45, b.settings!!.totalMinutes)
        assertEquals(true, b.settings!!.forceEnabled)
        assertEquals(20, b.settings!!.forceMinutes)
    }

    @Test
    fun `export v3 - block sur chaque exercice, relu a l'identique`() {
        val b = CtJson.decodeFromString<Backup>(v2)
        val v3 = b.copy(version = BACKUP_VERSION, exercises = listOf(b.exercises[0].copy(block = "force"), b.exercises[1]))
        val text = CtJson.encodeToString(v3)
        val obj = Json.parseToJsonElement(text).jsonObject
        assertEquals(BACKUP_VERSION, obj["version"]!!.jsonPrimitive.content.toInt())
        assertEquals(listOf("force", "circuit"), obj["exercises"]!!.jsonArray.map { it.jsonObject["block"]!!.jsonPrimitive.content })
        val back = CtJson.decodeFromString<Backup>(text)
        assertEquals(listOf(Block.FORCE, Block.CIRCUIT), back.exercises.map { it.withValidBlock().toModel().block })
    }

    @Test
    fun `import v3 - un echauffement ou une valeur inconnue repasse en circuit`() {
        val e = CtJson.decodeFromString<Backup>(v2).exercises
        assertEquals("circuit", e[1].copy(block = "force").withValidBlock().block)
        assertEquals("circuit", e[0].copy(block = "lourd").withValidBlock().block)
        assertEquals("force", e[0].copy(block = "force").withValidBlock().block)
    }

    @Test
    fun `import v4 - schemas absents attribues d'apres le nom`() {
        val b = CtJson.decodeFromString<Backup>(v2)
        // Champs absents : « none » à la lecture, puis règles d'attribution (sauvegarde antérieure à la version 5).
        assertEquals(listOf("none", "none"), b.exercises.map { it.pattern })
        val ex = b.exercises.map { it.withAutoPatterns() }
        assertEquals(listOf("squat", "none"), ex.map { it.pattern })
        assertEquals(Pattern.SQUAT, ex[0].toModel().pattern)
        assertEquals(false, b.settings!!.movementPattern)
    }

    @Test
    fun `export v5 - pattern et pattern2 en minuscules, option Movement Pattern relue`() {
        val b = CtJson.decodeFromString<Backup>(v2)
        val e = b.exercises[0].copy(pattern = "squat", pattern2 = "pull_h")
        val v5 = b.copy(version = BACKUP_VERSION, exercises = listOf(e), settings = b.settings!!.withMovementPattern(true))
        assertEquals(5, BACKUP_VERSION)
        val text = CtJson.encodeToString(v5)
        val obj = Json.parseToJsonElement(text).jsonObject
        val ex = obj["exercises"]!!.jsonArray[0].jsonObject
        assertEquals("squat", ex["pattern"]!!.jsonPrimitive.content)
        assertEquals("pull_h", ex["pattern2"]!!.jsonPrimitive.content)
        assertEquals("true", obj["settings"]!!.jsonObject["movementPattern"]!!.jsonPrimitive.content)
        val back = CtJson.decodeFromString<Backup>(text)
        assertEquals(Pattern.PULL_H, back.exercises[0].toModel().pattern2)
        assertEquals(true, back.settings!!.movementPattern)
        assertEquals(45, back.settings!!.withMovementPattern(false).effortSec)
    }

    @Test
    fun `import d'une ancienne sauvegarde - les exercices supprimes par le nettoyage reviennent`() {
        val old = """{"app":"BlockT","version":5,"exportedAt":1,
            "exercises":[
              {"id":171,"name":"Dumbbell Bicep Curl","category":"poids","zone":1,"level":1,"cues":"","lastDone":1700000000000,"favorite":true,"pattern":"pull_h","pattern2":"none"},
              {"id":124,"name":"Straight Sit-Ups","category":"pdc","zone":3,"level":2,"cues":"","pattern":"rotation","pattern2":"none"},
              {"id":7,"name":"Kettlebell Goblet Squat","category":"poids","zone":2,"level":3,"cues":"","pattern":"squat","pattern2":"none"}
            ],
            "sessions":[{"id":1,"startedAt":10,"endedAt":20,"activeSec":600,"completed":true,"planJson":"{}","doneJson":"[]"}],
            "favorites":[]}"""
        val b = CtJson.decodeFromString<Backup>(old)
        val ex = b.importedExercises()
        assertEquals(listOf("Dumbbell Bicep Curl", "Straight Sit-Ups", "Kettlebell Goblet Squat"), ex.map { it.name })
        assertTrue(ex.all { com.jpnlnx.ct.core.LibraryCleanup.isDeleted(it.name) || it.name == "Kettlebell Goblet Squat" })
        // Repris tels quels : schémas, favori et lastDone de la sauvegarde.
        assertEquals("pull_h", ex[0].pattern)
        assertEquals(true, ex[0].favorite)
        assertEquals(1700000000000L, ex[0].lastDone)
        // Sauvegarde 4 (schémas absents) : attribués d'après le nom, l'exercice supprimé revient aussi.
        val v4 = CtJson.decodeFromString<Backup>(old.replace("\"version\":5", "\"version\":4")).importedExercises()
        assertEquals(3, v4.size)
    }

    @Test
    fun `apres le renommage en Swayo, les sauvegardes PushOn, Vivax, PrepUrself, Prepare Yourself, BlockT et CT restent importables`() {
        assertEquals("Swayo", Backup(exportedAt = 1, exercises = emptyList(), sessions = emptyList(), favorites = emptyList()).app)
        assertTrue(listOf("Swayo", "PushOn", "Vivax", "PrepUrself", "PrepareYourself", "BlockT", "CT").all { it in BACKUP_APP_NAMES })
        assertTrue("Other" !in BACKUP_APP_NAMES)
    }
}
