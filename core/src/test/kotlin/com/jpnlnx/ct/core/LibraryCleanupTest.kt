package com.jpnlnx.ct.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

class LibraryCleanupTest {

    private val board: List<Exercise> = ExerciseImporter.parseBoardJson(File("../app/src/main/assets/exercise_board.json").readText())

    /** Table exercises et sessions de la base v7, remplie avec la bibliothèque d'avant le nettoyage et quelques ajouts. */
    private fun withDb(block: (Connection) -> Unit) = DriverManager.getConnection("jdbc:sqlite::memory:").use { c ->
        c.createStatement().use { st ->
            st.execute(
                "CREATE TABLE exercises (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, category TEXT NOT NULL, " +
                    "zone INTEGER NOT NULL, level INTEGER NOT NULL, cues TEXT NOT NULL, unilateral INTEGER NOT NULL, " +
                    "halfway INTEGER NOT NULL DEFAULT 1, lastDone INTEGER, favorite INTEGER NOT NULL DEFAULT 0, " +
                    "block TEXT NOT NULL DEFAULT 'circuit', tooHard INTEGER NOT NULL DEFAULT 0, " +
                    "pattern TEXT NOT NULL DEFAULT 'none', pattern2 TEXT NOT NULL DEFAULT 'none')"
            )
            st.execute(
                "CREATE TABLE sessions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, startedAt INTEGER NOT NULL, endedAt INTEGER NOT NULL, " +
                    "activeSec INTEGER NOT NULL, completed INTEGER NOT NULL, planJson TEXT NOT NULL, doneJson TEXT NOT NULL, rpe INTEGER, rounds TEXT)"
            )
        }
        block(c)
    }

    private fun insert(c: Connection, id: Long, name: String, pattern: String, pattern2: String = "none", lastDone: Long? = null, favorite: Int = 0) {
        c.prepareStatement("INSERT INTO exercises (id, name, category, zone, level, cues, unilateral, lastDone, favorite, pattern, pattern2) VALUES (?, ?, 'pdc', 4, 2, '', 0, ?, ?, ?, ?)").use { ps ->
            ps.setLong(1, id); ps.setString(2, name); ps.setObject(3, lastDone); ps.setInt(4, favorite); ps.setString(5, pattern); ps.setString(6, pattern2)
            ps.executeUpdate()
        }
    }

    private fun rows(c: Connection): List<LibraryCleanup.Row> = buildList {
        c.createStatement().use { st ->
            st.executeQuery("SELECT id, name, pattern, pattern2 FROM exercises").use { r ->
                while (r.next()) add(LibraryCleanup.Row(r.getLong(1), r.getString(2), r.getString(3), r.getString(4)))
            }
        }
    }

    private fun run(c: Connection): LibraryCleanup.Result {
        val result = LibraryCleanup.plan(rows(c))
        result.statements.forEach { (sql, args) ->
            c.prepareStatement(sql).use { ps -> args.forEachIndexed { i, a -> ps.setObject(i + 1, a) }; ps.executeUpdate() }
        }
        return result
    }

    @Test
    fun `apres le nettoyage - listes 1 et 2 sans schema, liste 3 absente, historique et lastDone gardes`() = withDb { c ->
        var id = 1L
        // Noms des listes, avec les anciens schémas mal attribués, en casse et espaces variés.
        LibraryCleanup.NO_PATTERN.forEachIndexed { i, n ->
            insert(c, id++, if (i % 2 == 0) "  ${n.uppercase()} " else n, "rotation", "push_v", lastDone = 1700000000000L + i)
        }
        insert(c, id++, "Suspensions Forward and Backward Lunges", "lunge", "pull_h", lastDone = 42L)
        LibraryCleanup.DELETED.forEach { insert(c, id++, it, "pull_h", favorite = 1) }
        // Exercices non concernés.
        insert(c, 900, "Kettlebell Swing", "hinge", lastDone = 7L, favorite = 1)
        insert(c, 901, "Dead Bug", "rotation")
        insert(c, 902, "Dumbbell Curl Something", "pull_h")
        c.createStatement().use { it.execute("INSERT INTO sessions VALUES (1, 10, 20, 600, 1, '{\"plan\":1}', '[{\"id\":${id - 1}}]', 7, NULL)") }

        val result = run(c)
        val after = rows(c)
        val byKey = after.associateBy { LibraryCleanup.key(it.name) }

        // Liste 1 (et Dumbbell Sit-up to Press) : aucun schéma.
        LibraryCleanup.NO_PATTERN.forEach { n ->
            val r = byKey.getValue(LibraryCleanup.key(n))
            assertEquals(n, "none" to "none", r.pattern to r.pattern2)
        }
        // Liste 2 : pattern2 seul remis à none, le schéma principal reste lunge.
        assertEquals("lunge" to "none", byKey.getValue(LibraryCleanup.key("Suspensions Forward and Backward Lunges")).let { it.pattern to it.pattern2 })
        // Liste 3 : plus aucune ligne.
        LibraryCleanup.DELETED.forEach { n -> assertFalse(n, after.any { LibraryCleanup.key(it.name) == LibraryCleanup.key(n) }) }
        // Rien d'autre ne change.
        assertEquals("hinge", byKey.getValue("kettlebell swing").pattern)
        assertEquals("rotation", byKey.getValue("dead bug").pattern)
        assertEquals("pull_h", byKey.getValue("dumbbell curl something").pattern)
        c.createStatement().use { st ->
            st.executeQuery("SELECT lastDone FROM exercises WHERE name = 'Suspensions Forward and Backward Lunges'").use { r -> r.next(); assertEquals(42L, r.getLong(1)) }
            st.executeQuery("SELECT lastDone, favorite FROM exercises WHERE id = 900").use { r -> r.next(); assertEquals(7L, r.getLong(1)); assertEquals(1, r.getInt(2)) }
            st.executeQuery("SELECT COUNT(*) FROM exercises WHERE lastDone >= 1700000000000").use { r -> r.next(); assertEquals(LibraryCleanup.NO_PATTERN.size, r.getInt(1)) }
            st.executeQuery("SELECT planJson, doneJson FROM sessions").use { r ->
                r.next(); assertEquals("{\"plan\":1}", r.getString(1)); assertEquals("[{\"id\":${id - 1}}]", r.getString(2))
            }
        }
        // Rapport.
        assertEquals(LibraryCleanup.NO_PATTERN.size + 1, result.updated.size)
        assertEquals(LibraryCleanup.DELETED.size, result.deleted.size)
        assertEquals(listOf("Kettlebell Fast Backward Running"), result.notFound)
        val report = LibraryCleanup.report(result, "Download/BlockT/x.json")
        assertTrue(report.contains("Exercices supprimés : ${LibraryCleanup.DELETED.size}"))
        assertTrue(report.contains("CORE : 1"))
        assertTrue(report.contains("HINGE : 1"))
    }

    @Test
    fun `noms introuvables listes, deuxieme passage sans effet`() = withDb { c ->
        insert(c, 1, "Fire Hydrants", "hinge")
        insert(c, 2, "Band Curl", "pull_h")
        val first = run(c)
        assertEquals(1, first.updated.size)
        assertEquals(1, first.deleted.size)
        assertTrue("Kettlebell Fast Backward Running" in first.notFound)
        assertFalse("Fire Hydrants" in first.notFound)
        assertTrue(LibraryCleanup.report(first, null).contains("  - Suspensions Forward and Backward Lunges"))
        val second = run(c)
        assertTrue(second.updated.isEmpty())
        assertTrue(second.deleted.isEmpty())
    }

    @Test
    fun `exercices ajoutes a la main trouves par leur nom, Kettlebell Fast Backward Running en carry`() = withDb { c ->
        insert(c, 13, "Fast Backward Running", "carry")
        insert(c, 700, "Kettlebell Fast Backward Running", "none", lastDone = 5L)
        insert(c, 701, "Suspensions Forward and Backward Lunges", "lunge", "lunge")
        val result = run(c)
        val byId = rows(c).associateBy { it.id }
        assertEquals(5L, c.createStatement().use { st -> st.executeQuery("SELECT lastDone FROM exercises WHERE id = 700").use { it.next(); it.getLong(1) } })
        assertEquals(Patterns(Pattern.CARRY), PatternRules.of("Kettlebell Fast Backward Running"))
        assertEquals("carry" to "none", byId.getValue(700).let { it.pattern to it.pattern2 })
        assertEquals("lunge" to "none", byId.getValue(701).let { it.pattern to it.pattern2 })
        assertEquals("carry" to "none", byId.getValue(13).let { it.pattern to it.pattern2 })
        assertFalse("Kettlebell Fast Backward Running" in result.notFound)
        assertFalse("Suspensions Forward and Backward Lunges" in result.notFound)
    }

    @Test
    fun `bibliotheque integree deja nettoyee`() {
        val keys = board.map { LibraryCleanup.key(it.name) }.toSet()
        LibraryCleanup.DELETED.forEach { assertFalse(it, LibraryCleanup.key(it) in keys) }
        board.filter { LibraryCleanup.key(it.name) in LibraryCleanup.NO_PATTERN.map(LibraryCleanup::key) }.forEach {
            assertEquals(it.name, Pattern.NONE, it.pattern)
            assertEquals(it.name, Pattern.NONE, it.pattern2)
        }
        val result = LibraryCleanup.plan(board.map { LibraryCleanup.Row(it.id, it.name, it.pattern.code, it.pattern2.code) })
        assertTrue(result.updated.isEmpty())
        assertTrue(result.deleted.isEmpty())
    }

    @Test
    fun `regles d'attribution - les noms nettoyes restent sans schema`() {
        assertEquals(Patterns(Pattern.NONE, Pattern.NONE), PatternRules.of("Fire Hydrants"))
        // 31 décembre 2026 : déplacements à quatre pattes en MOTION, flexion du tronc en CORE.
        assertEquals(Patterns(Pattern.CARRY, Pattern.NONE), PatternRules.of("Bear Walk"))
        assertEquals(Patterns(Pattern.ROTATION, Pattern.NONE), PatternRules.of(" dumbbell sit-up to press "))
        assertEquals(Pattern.NONE, PatternRules.of("Suspensions Forward and Backward Lunges").pattern2)
        assertEquals(Pattern.LUNGE, PatternRules.of("Suspensions Forward and Backward Lunges").pattern)
        assertEquals(Pattern.ROTATION, PatternRules.of("Dead Bug").pattern)
    }

    @Test
    fun `libelle affiche du schema rotation`() {
        assertEquals("CORE", Pattern.ROTATION.displayName)
        assertEquals("CO", Pattern.ROTATION.badge)
        assertEquals("Core (rotation, anti-rotation, anti-extension)", Pattern.ROTATION.detailName)
        assertEquals(Pattern.ROTATION, Pattern.fromCode("rotation"))
        assertEquals("rotation", Pattern.ROTATION.code)
        assertEquals("SQUAT", Pattern.SQUAT.displayName)
    }
}
