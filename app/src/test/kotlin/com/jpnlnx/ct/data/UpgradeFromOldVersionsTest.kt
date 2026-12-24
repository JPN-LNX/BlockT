package com.jpnlnx.ct.data

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.jpnlnx.ct.core.Exercise
import com.jpnlnx.ct.core.LibraryCleanup
import com.jpnlnx.ct.core.SessionJson
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.int
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Mise à jour de l'appli depuis chaque ancienne version de la base, avec une sauvegarde complète :
 * la base est recréée telle que l'ancien APK la créait (tables et empreinte Room relevées dans les APK publiés,
 * resources/upgrade/schemas.json), remplie avec les données de la sauvegarde, avec les paramètres enregistrés
 * comme l'ancienne version les enregistrait ; puis l'appli actuelle l'ouvre (migrations Room, nettoyage et mise
 * à jour de la bibliothèque) et on vérifie que séances, séances favorites, étoiles, « Trop dur », rotation,
 * réglages et paramètres sont intacts.
 *
 * Données : sauvegarde fictive (resources/upgrade/fictive-backup.json, tools/upgrade/fictive_backup.py), ou une
 * vraie sauvegarde donnée par la variable d'environnement BLOCKT_BACKUP (jamais ajoutée au dépôt).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class UpgradeFromOldVersionsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val json = Json { ignoreUnknownKeys = true }

    private val backupText: String = System.getenv("BLOCKT_BACKUP")?.takeIf { it.isNotBlank() }?.let { File(it).readText() }
        ?: resource("upgrade/fictive-backup.json")
    private val backup: Backup = CtJson.decodeFromString(backupText)
    private val raw: JsonObject = json.parseToJsonElement(backupText).jsonObject

    private class Schema(val name: String, val version: Int, val from: String, val identityHash: String, val tables: List<String>)

    private val schemas: List<Schema> = json.parseToJsonElement(resource("upgrade/schemas.json")).jsonArray.map { el ->
        val o = el.jsonObject
        Schema(
            o["name"]!!.jsonPrimitive.content, o["version"]!!.jsonPrimitive.int, o["from"]!!.jsonPrimitive.content,
            o["identityHash"]!!.jsonPrimitive.content, o["tables"]!!.jsonArray.map { it.jsonPrimitive.content },
        )
    }

    private fun resource(path: String): String =
        javaClass.classLoader!!.getResourceAsStream(path)!!.bufferedReader().use { it.readText() }

    private var open: Repository? = null

    @After
    fun close() {
        open?.db?.close()
    }

    @Test
    fun `chaque seance de la sauvegarde se relit (plan et exercices faits)`() {
        val problems = mutableListOf<String>()
        backup.sessions.forEach { s ->
            runCatching { SessionJson.decodePlan(s.planJson) }.onFailure { problems += "séance ${s.id} : plan illisible (${it.message?.take(160)})" }
            val strict = runCatching { CtJson.decodeFromString<List<Exercise>>(s.doneJson) }
            strict.onFailure { problems += "séance ${s.id} : exercices faits illisibles (${it.message?.take(160)})" }
            if (strict.getOrNull()?.isEmpty() == true && s.doneJson.trim() != "[]") problems += "séance ${s.id} : exercices faits perdus"
        }
        backup.favorites.forEach { f ->
            runCatching { SessionJson.decodePlan(f.planJson) }.onFailure { problems += "favori « ${f.name} » : plan illisible (${it.message?.take(160)})" }
        }
        assertNoProblems("${backup.sessions.size} séances, ${backup.favorites.size} favoris", problems)
    }

    @Test
    fun `mise a jour depuis chaque ancienne version de la base - rien de perdu`() {
        val report = mutableListOf<String>()
        val problems = mutableListOf<String>()
        for (schema in schemas) {
            reset()
            val cleanupDeleted = writeOldDatabase(schema)
            writeOldPrefs(schema)
            val repo = Repository(context).also { open = it }
            val crash = runCatching { runBlocking { repo.seedIfEmpty() } }.exceptionOrNull()
            if (crash != null) {
                problems += "${schema.name} (${schema.from}) : plantage à l'ouverture : $crash"
                repo.db.close(); open = null
                continue
            }
            val found = compare(schema, repo, cleanupDeleted)
            problems += found.map { "${schema.name} (${schema.from}) : $it" }
            report += "${schema.name} (${schema.from}) : ${if (found.isEmpty()) "OK" else "${found.size} problème(s)"}" +
                (if (cleanupDeleted.isNotEmpty()) ", ${cleanupDeleted.size} exercice(s) retiré(s) par le nettoyage du 20 décembre (attendu)" else "")
            repo.db.close(); open = null
        }
        val source = if (System.getenv("BLOCKT_BACKUP").isNullOrBlank()) "fictive" else "BLOCKT_BACKUP"
        println("Sauvegarde $source : ${backup.exercises.size} exercices, ${backup.sessions.size} séances, ${backup.favorites.size} favoris")
        println("Mise à jour depuis les anciennes versions :\n" + report.joinToString("\n"))
        assertNoProblems(report.joinToString("\n"), problems)
    }

    @Test
    fun `import de la sauvegarde puis nouvelle bibliotheque - rien de perdu`() {
        reset()
        val first = Repository(context).also { open = it }
        runBlocking { first.seedIfEmpty() }
        val file = File(context.cacheDir, "sauvegarde.json").apply { writeText(backupText) }
        runBlocking { first.importBackup(Uri.fromFile(file)) }
        Prefs(context).apply {
            backup.settings?.let { settings = it }
            backup.prefs?.let { restore(it) }
        }
        first.db.close(); open = null
        // Mise à jour suivante de l'APK avec une bibliothèque modifiée : elle est réappliquée.
        context.getSharedPreferences("ct-board", Context.MODE_PRIVATE).edit().remove("boardHash").commit()
        val repo = Repository(context).also { open = it }
        runBlocking { repo.seedIfEmpty() }
        val problems = compare(schemas.last().let { Schema("v9", 9, "import", it.identityHash, it.tables) }, repo, emptySet())
        assertNoProblems("import", problems)
    }

    private fun assertNoProblems(context: String, problems: List<String>) {
        if (problems.isNotEmpty()) fail("$context\n" + problems.take(60).joinToString("\n") + if (problems.size > 60) "\n… ${problems.size - 60} de plus" else "")
    }

    private fun reset() {
        context.deleteDatabase("ct.db")
        listOf("ct", "ct-board").forEach { context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    /** Base de l'ancienne version, remplie avec la sauvegarde. Renvoie les identifiants que le nettoyage retirera. */
    private fun writeOldDatabase(schema: Schema): Set<Long> {
        val path = context.getDatabasePath("ct.db").apply { parentFile!!.mkdirs() }
        val db = SQLiteDatabase.openOrCreateDatabase(path, null)
        schema.tables.forEach(db::execSQL)
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '${schema.identityHash}')")
        val cols = listOf("exercises", "sessions", "favorites").associateWith { columns(db, it) }
        fun insert(table: String, values: Map<String, Any?>) {
            val cv = ContentValues()
            values.filterKeys { it in cols.getValue(table) }.forEach { (k, v) ->
                when (v) {
                    null -> cv.putNull(k)
                    is Boolean -> cv.put(k, if (v) 1 else 0)
                    is Int -> cv.put(k, v)
                    is Long -> cv.put(k, v)
                    else -> cv.put(k, v.toString())
                }
            }
            db.insertOrThrow(table, null, cv)
        }
        db.beginTransaction()
        backup.exercises.forEach { e ->
            // Avant la v3, les exercices « Bar … » étaient rangés en Poids du corps (la migration 2 → 3 les range en Bar).
            val category = if (schema.version < 3 && e.category == "bar") "pdc" else e.category
            insert("exercises", mapOf(
                "id" to e.id, "name" to e.name, "category" to category, "zone" to e.zone, "level" to e.level, "cues" to e.cues,
                "unilateral" to e.unilateral, "halfway" to e.halfway, "lastDone" to e.lastDone, "favorite" to e.favorite,
                "block" to e.block, "tooHard" to e.tooHard, "pattern" to e.pattern, "pattern2" to e.pattern2, "mob" to e.mob,
            ))
        }
        backup.sessions.forEach { s ->
            insert("sessions", mapOf(
                "id" to s.id, "startedAt" to s.startedAt, "endedAt" to s.endedAt, "activeSec" to s.activeSec, "completed" to s.completed,
                "planJson" to s.planJson, "doneJson" to s.doneJson, "rpe" to s.rpe, "rounds" to s.rounds, "forTimes" to s.forTimes,
            ))
        }
        backup.favorites.forEach { f ->
            insert("favorites", mapOf("id" to f.id, "name" to f.name, "createdAt" to f.createdAt, "planJson" to f.planJson))
        }
        db.setTransactionSuccessful()
        db.endTransaction()
        db.version = schema.version
        db.close()
        // Bibliothèque déjà synchronisée par l'ancienne version (exercices de la bibliothèque connus par identifiant).
        context.getSharedPreferences("ct-board", Context.MODE_PRIVATE).edit()
            .putStringSet("syncedBoardIds", backup.exercises.map { it.id.toString() }.toSet())
            .putString("boardHash", "ancienne")
            .commit()
        val rows = backup.exercises.map { LibraryCleanup.Row(it.id, it.name, if ("pattern" in cols.getValue("exercises")) it.pattern else "none", "none") }
        return LibraryCleanup.plan(rows).deleted.map { it.id }.toSet()
    }

    /** Paramètres tels que l'ancienne version les enregistrait (mêmes clés depuis la v1 : seules des clés ont été ajoutées). */
    private fun writeOldPrefs(schema: Schema) {
        val sp = context.getSharedPreferences("ct", Context.MODE_PRIVATE).edit()
        raw["settings"]?.let { sp.putString("settings", it.toString()) }
        backup.prefs?.let { p ->
            sp.putBoolean("voice", p.voiceEnabled).putFloat("volume", p.voiceVolume).putFloat("rate", p.voiceRate)
            p.voiceName?.let { sp.putString("voiceName", it) }
            if (schema.version >= 6) {
                sp.putString("theme", p.theme.name).putBoolean("beeps", p.beeps).putBoolean("vibrations", p.vibrations)
                    .putString("ducking", p.ducking.name).putInt("weeklyGoal", p.weeklyGoal).putBoolean("languageChosen", true)
                (raw["prefs"] as? JsonObject)?.get("dayPresets")?.let { sp.putString("dayPresets", it.toString()) }
                (raw["prefs"] as? JsonObject)?.get("program")?.takeIf { it is JsonObject }?.let { sp.putString("program", it.toString()) }
            }
        }
        sp.commit()
    }

    private fun columns(db: SQLiteDatabase, table: String): Set<String> = buildSet {
        db.rawQuery("PRAGMA table_info(`$table`)", null).use { c -> while (c.moveToNext()) add(c.getString(1)) }
    }

    private fun compare(schema: Schema, repo: Repository, cleanupDeleted: Set<Long>): List<String> {
        val problems = mutableListOf<String>()
        val sessions = runBlocking { repo.db.sessions().all() }.associateBy { it.id }
        for (s in backup.sessions) {
            val after = sessions[s.id]
            if (after == null) { problems += "séance ${s.id} perdue"; continue }
            val expected = when {
                schema.version < 6 -> s.copy(rpe = null, rounds = null, forTimes = null)
                schema.version < 8 || schema.name == "v8-build95" -> s.copy(forTimes = null)
                else -> s
            }
            if (after != expected) problems += "séance ${s.id} modifiée : $after"
            runCatching { after.plan() }.onFailure { problems += "séance ${s.id} : plan illisible après mise à jour ($it)" }
            if (after.done().isEmpty() && after.doneJson.trim() != "[]") problems += "séance ${s.id} : exercices faits illisibles après mise à jour"
        }
        if (sessions.size != backup.sessions.size) problems += "${sessions.size} séances au lieu de ${backup.sessions.size}"
        val favorites = runBlocking { repo.db.favorites().all() }.sortedBy { it.id }
        if (favorites != backup.favorites.sortedBy { it.id }) problems += "séances favorites modifiées : ${favorites.map { it.name }} au lieu de ${backup.favorites.map { it.name }}"

        val rows = runBlocking { repo.db.exercises().all() }
        val byId = rows.associateBy { it.id }
        val byKey = rows.groupBy { Exercise.nameKey(it.name) }
        var lostFlags = 0
        for (e in backup.exercises) {
            val after = byId[e.id]?.takeIf { Exercise.nameKey(it.name) == Exercise.nameKey(e.name) } ?: byKey[Exercise.nameKey(e.name)]?.firstOrNull() ?: byId[e.id]
            val hasData = e.favorite || e.tooHard > 0 || e.lastDone != null
            if (after == null) {
                if (hasData && e.id !in cleanupDeleted) { problems += "exercice « ${e.name} » (${e.id}) perdu avec ses données (favori ${e.favorite}, trop dur ${e.tooHard}, fait ${e.lastDone})"; lostFlags++ }
                continue
            }
            if (e.favorite && !after.favorite && schema.version >= 2) problems += "« ${e.name} » : étoile perdue"
            if (schema.version >= 6 && e.tooHard != after.tooHard) problems += "« ${e.name} » : Trop dur ${e.tooHard} → ${after.tooHard}"
            if (e.lastDone != after.lastDone) problems += "« ${e.name} » : date de rotation ${e.lastDone} → ${after.lastDone}"
        }

        val prefs = Prefs(context)
        backup.settings?.let { expected ->
            val settings = prefs.settings
            if (settings != expected.withCurrentForceDefaults().withCurrentFormatDefaults()) problems += "réglages de séance modifiés :\n  avant $expected\n  après $settings"
        }
        backup.prefs?.let { p ->
            val now = prefs.snapshot()
            val same = if (schema.version >= 6) p.copy(language = null) == now.copy(language = null)
            else p.voiceEnabled == now.voiceEnabled && p.voiceVolume == now.voiceVolume && p.voiceRate == now.voiceRate && p.voiceName == now.voiceName
            if (!same) problems += "paramètres modifiés :\n  avant $p\n  après $now"
        }
        return problems
    }
}
