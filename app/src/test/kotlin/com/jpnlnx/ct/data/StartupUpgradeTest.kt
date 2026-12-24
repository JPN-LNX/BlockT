package com.jpnlnx.ct.data

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Démarrage de l'appli sur une base existante (mise à jour), avec le vrai SQLite d'Android :
 * ouverture de la base par Room (migrations et vérification du schéma), puis mise à jour de la bibliothèque.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 29, 34], application = Application::class)
class StartupUpgradeTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun freshInstall(): Repository = Repository(context).also { repo ->
        runBlocking { repo.seedIfEmpty() }
        assertTrue(runBlocking { repo.db.exercises().count() } > 0)
    }

    /** Remet la base en v8 telle que le build 95 l'a laissée : sessions sans « forTimes », autre empreinte. */
    private fun downgradeToBuild95() {
        val db = SQLiteDatabase.openDatabase(context.getDatabasePath("ct.db").path, null, SQLiteDatabase.OPEN_READWRITE)
        db.execSQL(
            "CREATE TABLE s95 (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, startedAt INTEGER NOT NULL, endedAt INTEGER NOT NULL, " +
                "activeSec INTEGER NOT NULL, completed INTEGER NOT NULL, planJson TEXT NOT NULL, doneJson TEXT NOT NULL, rpe INTEGER, rounds TEXT)"
        )
        db.execSQL("INSERT INTO s95 SELECT id, startedAt, endedAt, activeSec, completed, planJson, doneJson, rpe, rounds FROM sessions")
        db.execSQL("DROP TABLE sessions")
        db.execSQL("ALTER TABLE s95 RENAME TO sessions")
        db.execSQL("UPDATE room_master_table SET identity_hash = 'build95'")
        db.version = 8
        db.close()
    }

    /** Bibliothèque d'une version précédente : la mise à jour de la bibliothèque repasse au lancement. */
    private fun forgetBoardHash() {
        context.getSharedPreferences("ct-board", Context.MODE_PRIVATE).edit().remove("boardHash").commit()
    }

    @Test
    fun `premier lancement`() {
        freshInstall().db.close()
    }

    @Test
    fun `mise a jour depuis le build 95`() {
        val first = freshInstall()
        runBlocking {
            first.db.sessions().insert(SessionEntity(startedAt = 10, endedAt = 20, activeSec = 600, completed = true, planJson = "{}", doneJson = "[]", rpe = 7))
        }
        first.db.close()
        downgradeToBuild95()
        forgetBoardHash()

        val repo = Repository(context)
        runBlocking { repo.seedIfEmpty() }
        val sessions = runBlocking { repo.db.sessions().all() }
        assertEquals(1, sessions.size)
        assertEquals(7, sessions[0].rpe)
        repo.db.close()
    }

    @Test
    fun `mise a jour depuis une base v8 complete`() {
        freshInstall().db.close()
        val db = SQLiteDatabase.openDatabase(context.getDatabasePath("ct.db").path, null, SQLiteDatabase.OPEN_READWRITE)
        db.version = 8
        db.close()
        forgetBoardHash()
        val repo = Repository(context)
        runBlocking { repo.seedIfEmpty() }
        repo.db.close()
    }

    @Test
    fun `reglages enregistres par une version precedente`() {
        context.getSharedPreferences("ct", Context.MODE_PRIVATE).edit()
            .putString("settings", """{"totalMinutes":60,"effortSec":45,"format":"AMRAP","forceDefaults":2,"cooldown":"ON"}""").commit()
        val s = Prefs(context).settings
        assertEquals(com.jpnlnx.ct.core.WorkoutFormat.AMRAP, s.format)
    }

    /**
     * Plantage du build 103 (UNIQUE constraint failed: exercises.id) : un nouvel exercice de la bibliothèque dont
     * l'identifiant est pris reçoit un identifiant de SQLite, qui peut être celui d'un exercice inséré ensuite.
     */
    @Test
    fun `nouveaux exercices - identifiant attribue par SQLite deja reclame par la bibliotheque`() {
        val first = freshInstall()
        // B : plus grand identifiant de la bibliothèque ; A : traité avant B (premier dans l'ordre de la bibliothèque).
        val board = com.jpnlnx.ct.core.ExerciseImporter.parseBoardJson(
            context.assets.open("exercise_board.json").bufferedReader().use { it.readText() }
        )
        val b = board.maxBy { it.id }
        val a = board.first { it.id != b.id }
        assertEquals(b.id, runBlocking { first.db.exercises().all() }.maxOf { it.id })
        first.db.close()
        val db = SQLiteDatabase.openDatabase(context.getDatabasePath("ct.db").path, null, SQLiteDatabase.OPEN_READWRITE)
        // A : son identifiant est pris par un exercice ajouté à la main ; B : absent, et SQLite attribuera son identifiant.
        db.execSQL("DELETE FROM exercises WHERE id IN (${a.id}, ${b.id})")
        db.execSQL(
            "INSERT INTO exercises (id, name, category, zone, level, cues, unilateral, halfway, favorite, block, tooHard, pattern, pattern2, mob) " +
                "VALUES (${a.id}, 'Mon exercice maison', 'pdc', 1, 1, '', 0, 1, 0, 'circuit', 0, 'none', 'none', 0)"
        )
        db.execSQL("UPDATE sqlite_sequence SET seq = ${b.id - 1} WHERE name = 'exercises'")
        db.close()
        context.getSharedPreferences("ct-board", Context.MODE_PRIVATE).edit().remove("syncedBoardIds").remove("boardHash").commit()

        val repo = Repository(context)
        runBlocking { repo.seedIfEmpty() }
        val names = runBlocking { repo.db.exercises().all() }.map { it.name }
        assertTrue(a.name in names)
        assertTrue(b.name in names)
        assertTrue("Mon exercice maison" in names)
        repo.db.close()
    }

    /**
     * Les 3 exercices ajoutés à la main sur le téléphone (sauvegarde du 22 décembre 2026) entrent dans la bibliothèque
     * avec d'autres identifiants que ceux du téléphone, où leurs identifiants désignent d'autres exercices de la
     * bibliothèque. Rapprochement par nom : ni doublon ni plantage, identifiants, favori et rotation gardés.
     */
    @Test
    fun `exercices ajoutes a la main puis entres dans la bibliotheque sous un autre identifiant`() {
        val first = freshInstall()
        val board = com.jpnlnx.ct.core.ExerciseImporter.parseBoardJson(
            context.assets.open("exercise_board.json").bufferedReader().use { it.readText() }
        )
        val added = listOf("Kettlebell Fast Backward Running", "Band Assisted Curtsy Lunge to Kick", "Suspensions Forward and Backward Lunges")
        val boardIds = added.map { n -> board.single { it.name == n }.id }
        first.db.close()
        val db = SQLiteDatabase.openDatabase(context.getDatabasePath("ct.db").path, null, SQLiteDatabase.OPEN_READWRITE)
        // Le téléphone avant la mise à jour : les 3 exercices absents de la bibliothèque, et d'autres identifiants.
        db.execSQL("DELETE FROM exercises WHERE id IN (${boardIds.joinToString()})")
        db.execSQL("UPDATE exercises SET id = 901 WHERE name = 'Wrist Circles'")
        db.execSQL("UPDATE exercises SET id = 902 WHERE name = 'Shoulder CARs'")
        db.execSQL("UPDATE exercises SET id = 737 WHERE name = 'Fast Backward Running'")
        db.execSQL("UPDATE exercises SET id = 611 WHERE name = 'Band Assisted Curtsy Lunge to Knee Drive'")
        val cols = "(id, name, category, zone, level, cues, unilateral, halfway, favorite, block, tooHard, pattern, pattern2, mob, lastDone)"
        db.execSQL("INSERT INTO exercises $cols VALUES (13, 'Kettlebell Fast Backward Running', 'poids', 4, 2, 'Short steps, look back, clear space', 0, 1, 0, 'circuit', 0, 'none', 'none', 0, 1000)")
        db.execSQL("INSERT INTO exercises $cols VALUES (477, 'Band Assisted Curtsy Lunge to Kick', 'elastique', 2, 3, 'Cross back, level hips, knee aligned', 1, 0, 0, 'circuit', 0, 'lunge', 'none', 0, 2000)")
        db.execSQL("INSERT INTO exercises $cols VALUES (736, 'Suspensions Forward and Backward Lunges', 'sangles', 4, 3, '', 0, 1, 1, 'force', 0, 'lunge', 'none', 0, 3000)")
        val c = db.rawQuery("SELECT id, name FROM exercises", null)
        val phone = mutableMapOf<Long, String>()
        while (c.moveToNext()) phone[c.getLong(0)] = c.getString(1)
        c.close()
        db.close()
        val oldKeys = board.map { it.key }.toSet() - added.map { com.jpnlnx.ct.core.Exercise.nameKey(it) }.toSet()
        context.getSharedPreferences("ct-board", Context.MODE_PRIVATE).edit()
            .putStringSet("syncedBoardIds", phone.filterValues { com.jpnlnx.ct.core.Exercise.nameKey(it) in oldKeys }.keys.map { it.toString() }.toSet())
            .putStringSet("syncedBoardKeys", oldKeys)
            .remove("boardHash")
            .commit()

        val repo = Repository(context)
        runBlocking { repo.seedIfEmpty() }
        val rows = runBlocking { repo.db.exercises().all() }
        assertEquals(board.size, rows.size)
        assertEquals(rows.size, rows.map { com.jpnlnx.ct.core.Exercise.nameKey(it.name) to it.category }.toSet().size)
        val byName = rows.associateBy { it.name }
        assertEquals(13L, byName.getValue(added[0]).id)
        assertEquals(1000L, byName.getValue(added[0]).lastDone)
        assertEquals(477L, byName.getValue(added[1]).id)
        assertEquals(false, byName.getValue(added[1]).halfway)
        assertEquals(736L, byName.getValue(added[2]).id)
        assertTrue(byName.getValue(added[2]).favorite)
        assertEquals(3000L, byName.getValue(added[2]).lastDone)
        assertEquals("Long steps, chest up, straps taut", byName.getValue(added[2]).cues)
        assertEquals(737L, byName.getValue("Fast Backward Running").id)
        assertEquals(611L, byName.getValue("Band Assisted Curtsy Lunge to Knee Drive").id)
        assertTrue("Shoulder CARs" in byName && "Wrist Circles" in byName)
        repo.db.close()

        // Lancement suivant : rien ne bouge.
        val again = Repository(context)
        runBlocking { again.seedIfEmpty() }
        assertEquals(rows.sortedBy { it.id }, runBlocking { again.db.exercises().all() }.sortedBy { it.id })
        again.db.close()
    }
}
