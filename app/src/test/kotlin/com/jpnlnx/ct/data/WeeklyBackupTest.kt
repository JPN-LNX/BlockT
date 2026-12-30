package com.jpnlnx.ct.data

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

class WeeklyBackupRulesTest {
    private val day = 24L * 60 * 60 * 1000

    @Test
    fun `due apres 7 jours, sans sauvegarde ou si l'horloge recule`() {
        assertTrue(WeeklyBackup.isDue(null, 1000))
        assertFalse(WeeklyBackup.isDue(10 * day, 16 * day))
        assertTrue(WeeklyBackup.isDue(10 * day, 17 * day))
        assertTrue(WeeklyBackup.isDue(10 * day, 9 * day))
    }

    @Test
    fun `garde les 4 plus recentes, ne touche qu'aux sauvegardes hebdomadaires`() {
        val weekly = (1..6).map { "PrepareYourself-auto-hebdo-2026120${it}-080000.json" }
        val others = listOf("PrepareYourself-20261201-0800.json", "PrepareYourself-auto-avant-nettoyage-20261220-120000.json", "PrepareYourself-auto-hebdo-notes.txt")
        assertEquals(
            listOf("PrepareYourself-auto-hebdo-20261202-080000.json", "PrepareYourself-auto-hebdo-20261201-080000.json"),
            WeeklyBackup.toDelete((weekly + others).shuffled()),
        )
        assertEquals(emptyList<String>(), WeeklyBackup.toDelete(weekly.take(4)))
    }

    @Test
    fun `les copies des anciens noms (BlockT, Vivax) comptent, triees par date`() {
        val blockt = (1..2).map { "BlockT-auto-hebdo-2026120${it}-080000.json" }
        val vivax = (3..4).map { "Vivax-auto-hebdo-2026120${it}-080000.json" }
        val new = (5..6).map { "PrepareYourself-auto-hebdo-2026120${it}-080000.json" }
        val others = listOf("BlockT-20261201-0800.json", "Vivax-20261203-0800.json", "BlockT-auto-avant-nettoyage-20261220-120000.json")
        assertEquals(
            listOf("BlockT-auto-hebdo-20261202-080000.json", "BlockT-auto-hebdo-20261201-080000.json"),
            WeeklyBackup.toDelete((blockt + vivax + new + others).shuffled()),
        )
        for (p in listOf("BlockT", "Vivax", "PrepareYourself")) {
            assertTrue(WeeklyBackup.isWeekly("$p-auto-hebdo-20261201-080000.json"))
            assertEquals("20261201-080000", WeeklyBackup.stamp("$p-auto-hebdo-20261201-080000.json"))
        }
        assertEquals(WeeklyBackup.PREFIXES.size, WeeklyBackup.FOLDERS.size)
    }
}

/** Sauvegarde hebdomadaire écrite par le dépôt (Android 8 : dossier de l'appli ; Android 14 : Téléchargements ou, à défaut, dossier de l'appli). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 34], application = Application::class)
class WeeklyBackupTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val day = 24L * 60 * 60 * 1000
    private val start = 1_798_000_000_000L
    private lateinit var repo: Repository

    @After
    fun close() = repo.db.close()

    private fun weeklyFiles(): List<String> =
        (context.getExternalFilesDir(null) ?: context.filesDir).list()?.filter { it.startsWith(WeeklyBackup.PREFIX) }.orEmpty()

    @Test
    fun `une copie par semaine apres la premiere seance, 4 gardees`() = runBlocking {
        repo = Repository(context)
        repo.seedIfEmpty()
        // Aucune séance : rien à sauvegarder.
        assertNull(repo.weeklyBackupIfDue(start))
        repo.db.sessions().insert(SessionEntity(startedAt = 10, endedAt = 20, activeSec = 600, completed = true, planJson = "{}", doneJson = "[]"))

        val first = repo.weeklyBackupIfDue(start)
        assertNotNull(first)
        assertEquals(start, Prefs(context).lastWeeklyBackup)
        // Moins de 7 jours plus tard : pas de nouvelle copie.
        assertNull(repo.weeklyBackupIfDue(start + 6 * day))

        for (week in 1..5) assertNotNull(repo.weeklyBackupIfDue(start + week * 7 * day))
        assertEquals(start + 35 * day, Prefs(context).lastWeeklyBackup)
        val files = weeklyFiles()
        // Sur Android 14, les copies vont dans Téléchargements si MediaStore l'accepte : alors rien ici.
        if (files.isNotEmpty()) {
            assertEquals(WeeklyBackup.KEEP, files.size)
            val text = File(context.getExternalFilesDir(null) ?: context.filesDir, files.max()).readText()
            assertTrue(text.contains("\"sessions\""))
        }
    }

    @Test
    fun `desactivee, aucune copie`() = runBlocking {
        repo = Repository(context)
        repo.seedIfEmpty()
        repo.db.sessions().insert(SessionEntity(startedAt = 10, endedAt = 20, activeSec = 600, completed = true, planJson = "{}", doneJson = "[]"))
        Prefs(context).weeklyBackup = false
        assertNull(repo.weeklyBackupIfDue(start))
        assertTrue(weeklyFiles().isEmpty())
    }
}
