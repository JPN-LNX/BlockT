package com.jpnlnx.ct.data

import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.jpnlnx.ct.CtApp
import com.jpnlnx.ct.core.DoneExercise
import com.jpnlnx.ct.core.ForTime
import com.jpnlnx.ct.core.Phrases
import com.jpnlnx.ct.core.ProgramConfig
import com.jpnlnx.ct.core.Section
import com.jpnlnx.ct.core.SessionGenerator
import com.jpnlnx.ct.core.SessionReview
import com.jpnlnx.ct.core.SessionSettings
import com.jpnlnx.ct.core.StatsPeriod
import com.jpnlnx.ct.core.Timeline
import com.jpnlnx.ct.core.WorkoutFormat
import com.jpnlnx.ct.ui.MainViewModel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.Collections

/**
 * Usage malmené : des sauvegardes abîmées, tronquées, d'une autre appli ou remplies de valeurs absurdes sont
 * restaurées par le vrai ViewModel. L'appli peut refuser le fichier (message), jamais planter, ni pendant la
 * restauration ni ensuite : statistiques, Suivi, programme, aperçu et chrono d'une séance sont recalculés sur
 * les données restaurées, comme au lancement suivant.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = CtApp::class)
class MistreatedBackupTest {
    private val app: CtApp = ApplicationProvider.getApplicationContext()
    private val crashes: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private var current = ""
    private val dir = File(app.cacheDir, "malmene").apply { mkdirs() }

    @Before
    fun recordCrashes() {
        // Le rapport de plantage de l'appli arrêterait la JVM : les erreurs non rattrapées sont notées.
        Thread.setDefaultUncaughtExceptionHandler { _, e -> crashes += "$current : ${e.stackTraceToString().lines().take(6).joinToString(" | ")}" }
    }

    @After
    fun close() {
        app.repository.db.close()
    }

    private fun idleUntil(timeoutMs: Long = 20_000, done: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done()) return true
            Thread.sleep(5)
        }
        return false
    }

    /** Sauvegarde de départ, au format actuel : bibliothèque, séances de chaque format, jours, programme. */
    private fun baseline(): String = runBlocking {
        val repo = app.repository
        repo.seedIfEmpty()
        val library = repo.allExercises()
        val now = System.currentTimeMillis()
        WorkoutFormat.entries.forEachIndexed { i, f ->
            val plan = SessionGenerator().generate(library, SessionSettings(format = f, totalMinutes = 30))
            val done = (plan.force + plan.blockExercises).take(6).map { DoneExercise(it.exercise, Section.CIRCUIT) }
            repo.saveSession(plan, now - (i + 1) * 86_400_000L, now - (i + 1) * 86_400_000L + 1_800_000, 1700, i % 2 == 0, done,
                rounds = listOf(3, 4), forTimes = listOf(300, -120))
        }
        repo.addFavorite("Fav", SessionGenerator().generate(library, SessionSettings()))
        app.prefs.dayPresets = mapOf(1 to SessionSettings(format = WorkoutFormat.AMRAP))
        app.prefs.program = ProgramConfig(enabled = true)
        val f = File(dir, "base.json")
        repo.exportBackup(Uri.fromFile(f), app.prefs.settings, app.prefs.snapshot())
        f.readText()
    }

    private val odd: List<JsonElement?> = listOf(
        null, JsonNull, JsonPrimitive(""), JsonPrimitive("x"), JsonPrimitive(-1), JsonPrimitive(0),
        JsonPrimitive(Int.MAX_VALUE), JsonPrimitive(Long.MAX_VALUE), JsonPrimitive(Long.MIN_VALUE), JsonPrimitive(1e300),
        JsonPrimitive(true), JsonArray(emptyList()), JsonObject(emptyMap()),
    )

    /** Remplace (ou retire si [v] est null) la valeur au chemin [path]. */
    private fun JsonElement.with(path: List<Any>, v: JsonElement?): JsonElement {
        if (path.isEmpty()) return v ?: JsonNull
        val head = path.first()
        return when {
            this is JsonObject && head is String -> JsonObject(toMutableMap().apply {
                val child = this[head] ?: return@apply
                if (path.size == 1 && v == null) remove(head) else put(head, child.with(path.drop(1), v))
            })
            this is JsonArray && head is Int -> JsonArray(toMutableList().apply {
                if (head >= size) return@apply
                if (path.size == 1 && v == null) removeAt(head) else set(head, this[head].with(path.drop(1), v))
            })
            else -> this
        }
    }

    /** Chemins à abîmer : chaque clé, le premier élément de chaque liste (et les JSON imbriqués des séances). */
    private fun paths(e: JsonElement, prefix: List<Any> = emptyList()): List<List<Any>> = when (e) {
        is JsonObject -> e.flatMap { (k, v) -> listOf(prefix + k) + paths(v, prefix + k) }
        is JsonArray -> if (e.isEmpty()) emptyList() else listOf(prefix + 0) + paths(e[0], prefix + 0)
        else -> emptyList()
    }

    /** Cas produits un à un (chacun est une sauvegarde entière : les garder tous en mémoire serait trop lourd). */
    private fun cases(base: String): Sequence<Pair<String, String>> = sequence {
        val root = Json.parseToJsonElement(base)
        yield("vide" to "")
        yield("null" to "null")
        yield("liste" to "[]")
        yield("objet vide" to "{}")
        yield("binaire" to String(ByteArray(2000) { (it * 37 % 256).toByte() }, Charsets.ISO_8859_1))
        yield("BOM" to "\uFEFF" + base)
        yield("autre appli" to """{"app":"Other","version":1,"exportedAt":1,"exercises":[],"sessions":[],"favorites":[]}""")
        yield("listes vides" to """{"app":"BlockT","version":5,"exportedAt":1,"exercises":[],"sessions":[],"favorites":[]}""")
        listOf(0.1, 0.5, 0.9, 0.999).forEach { yield("tronquee $it" to base.take((base.length * it).toInt())) }
        for (p in paths(root)) for (v in odd) yield("$p = ${v ?: "absent"}" to root.with(p, v).toString())
        // JSON imbriqués d'une séance (plan, exercices faits) : abîmés de la même façon.
        for (key in listOf("planJson", "doneJson")) {
            val inner = Json.parseToJsonElement(((root as JsonObject)["sessions"] as JsonArray)[0].let { (it as JsonObject)[key] as JsonPrimitive }.content)
            for (p in paths(inner).filter { it.size <= 3 }) for (v in odd.take(9)) {
                yield("sessions[0].$key$p = ${v ?: "absent"}" to root.with(listOf("sessions", 0, key), JsonPrimitive(inner.with(p, v).toString())).toString())
            }
        }
    }

    /** Ce que l'appli recalcule sur les données restaurées (Suivi, statistiques, aperçu, chrono de la séance). */
    private fun useRestoredData(vm: MainViewModel) {
        val repo = app.repository
        val sessions = runBlocking { repo.db.sessions().all() }
        for (s in sessions) {
            val plan = runCatching { s.plan() }.getOrNull()
            SessionReview.of(plan, s.done())
            ForTime.decode(s.forTimes)
            plan?.let { Timeline.build(it) }
        }
        StatsPeriod.entries.forEach { vm.setPeriod(it); idleUntil(2000) { vm.insights.value != null } }
        val days = listOf(0) + vm.dayPresets.value.keys
        for (d in days) {
            if (d == 0) vm.selectFree() else vm.loadDay(d)
            var ready = false
            vm.generate { ready = true }
            idleUntil { ready || crashes.isNotEmpty() }
            vm.plan.value?.let { p ->
                val phases = Timeline.build(p)
                phases.indices.forEach { Timeline.lines(phases, it, Phrases.FR) }
            }
        }
        app.prefs.snapshot()
    }

    @Test
    fun `sauvegardes abimees - jamais de plantage`() {
        val base = baseline()
        var count = 0
        val failures = mutableListOf<String>()
        val vm = MainViewModel(app)
        // Build de chaque commit : un cas sur 4 (2 min) ; workflow « Usage malmené » (MALMENE_FULL=1) : tous.
        val step = if (System.getenv("MALMENE_FULL") == "1") 1 else 4
        for ((index, case) in cases(base).withIndex()) {
            if (index % step != 0 && index >= 20) continue
            val (name, text) = case
            count++
            current = name
            crashes.clear()
            val f = File(dir, "case.json").apply { writeText(text, Charsets.ISO_8859_1.takeIf { name == "binaire" } ?: Charsets.UTF_8) }
            vm.consumeMessage()
            try {
                vm.importBackup(Uri.fromFile(f))
                if (!idleUntil { vm.message.value != null || crashes.isNotEmpty() }) failures += "$name : restauration sans fin"
                useRestoredData(vm)
            } catch (e: Throwable) {
                failures += "$name : ${e.stackTraceToString().lines().take(6).joinToString(" | ")}"
            }
            failures += crashes
        }
        println("Sauvegardes abîmées : $count cas, ${failures.size} problèmes")
        assertTrue("${failures.size} plantages sur $count cas :\n" + failures.distinct().take(60).joinToString("\n"), failures.isEmpty())
    }
}
