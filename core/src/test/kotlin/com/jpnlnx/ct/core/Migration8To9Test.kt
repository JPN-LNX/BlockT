package com.jpnlnx.ct.core

import java.sql.Connection
import java.sql.DriverManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Réparation v8 → v9 : base v8 du build 95 (sans « forTimes ») et base v8 complète (builds 96 à 99). */
class Migration8To9Test {
    private fun cols(c: Connection, table: String): Set<String> = buildSet {
        c.createStatement().use { st -> st.executeQuery("PRAGMA table_info(`$table`)").use { r -> while (r.next()) add(r.getString("name")) } }
    }

    private fun base(c: Connection, withForTimes: Boolean) {
        c.createStatement().use { st ->
            st.execute("CREATE TABLE exercises (id INTEGER PRIMARY KEY NOT NULL, name TEXT NOT NULL, mob INTEGER NOT NULL DEFAULT 0)")
            st.execute(
                "CREATE TABLE sessions (id INTEGER PRIMARY KEY NOT NULL, startedAt INTEGER NOT NULL, rpe INTEGER, rounds TEXT" +
                    (if (withForTimes) ", forTimes TEXT" else "") + ")"
            )
            st.execute("INSERT INTO sessions (id, startedAt, rpe, rounds) VALUES (1, 10, 7, '5,6')")
        }
    }

    private fun migrate(c: Connection) {
        c.createStatement().use { st -> Migrations.sql8To9(cols(c, "exercises"), cols(c, "sessions")).forEach(st::execute) }
    }

    @Test
    fun `base du build 95 - forTimes ajoutee, seances gardees`() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { c ->
            base(c, withForTimes = false)
            assertEquals(listOf("ALTER TABLE sessions ADD COLUMN forTimes TEXT"), Migrations.sql8To9(cols(c, "exercises"), cols(c, "sessions")))
            migrate(c)
            assertTrue("forTimes" in cols(c, "sessions"))
            c.createStatement().use { st ->
                st.executeQuery("SELECT rpe, rounds, forTimes FROM sessions WHERE id = 1").use { r ->
                    assertTrue(r.next()); assertEquals(7, r.getInt(1)); assertEquals("5,6", r.getString(2)); assertEquals(null, r.getString(3))
                }
            }
        }
    }

    @Test
    fun `base v8 complete - rien a faire`() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { c ->
            base(c, withForTimes = true)
            assertTrue(Migrations.sql8To9(cols(c, "exercises"), cols(c, "sessions")).isEmpty())
        }
    }

    @Test
    fun `colonne mob absente - ajoutee aussi`() {
        assertEquals(Migrations.SQL_7_8, Migrations.sql8To9(setOf("id", "name"), setOf("id", "startedAt")))
    }
}
