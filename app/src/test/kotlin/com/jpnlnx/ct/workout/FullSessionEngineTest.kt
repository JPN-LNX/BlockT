package com.jpnlnx.ct.workout

import com.jpnlnx.ct.core.CooldownMode
import com.jpnlnx.ct.core.Equipment
import com.jpnlnx.ct.core.ExerciseImporter
import com.jpnlnx.ct.core.ForTime
import com.jpnlnx.ct.core.FormatKey
import com.jpnlnx.ct.core.PhaseType
import com.jpnlnx.ct.core.Phrases
import com.jpnlnx.ct.core.RunningSession
import com.jpnlnx.ct.core.SessionGenerator
import com.jpnlnx.ct.core.SessionSettings
import com.jpnlnx.ct.core.Timeline
import com.jpnlnx.ct.core.WorkoutPlan
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.random.Random
import kotlin.time.Duration.Companion.minutes

/**
 * Séances complètes déroulées par le vrai chrono (WorkoutEngine), en accéléré, dans chaque format : durée réelle du
 * chrono face aux phases prévues, annonces vocales (toutes dites, une seule fois, dans l'ordre, à la bonne seconde),
 * bips du compte à rebours, fin de séance. Une pause de 2 min (appel entrant) au milieu ne doit rien décaler ni
 * faire parler la voix. Rapport complet dans app/build/full-sessions.txt.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FullSessionEngineTest {

    private val board = ExerciseImporter.parseBoardJson(File("src/main/assets/exercise_board.json").readText())
    private val allEquipment = Equipment.entries.associateWith { 100 / Equipment.entries.size }
        .let { m -> m + (Equipment.entries.first() to 100 - m.values.sum() + m.getValue(Equipment.entries.first())) }

    private data class Said(val ms: Long, val text: String)

    private class Run(
        val name: String,
        val plan: WorkoutPlan,
        val said: List<Said>,
        val countdowns: List<Long>,
        val phaseStarts: List<Long>,
        val endMs: Long?,
        val ends: Int,
        val completed: Boolean,
        val pauseMs: Long,
        val pauseAtMs: Long,
    )

    /** Déroule [plan] jusqu'à la fin (ou 4 h), avec une pause de [pauseMs] à [pauseAtMs] si demandé. */
    private fun TestScope.play(name: String, plan: WorkoutPlan, pauseAtMs: Long = -1, pauseMs: Long = 0): Run {
        val e = WorkoutEngine
        val said = mutableListOf<Said>()
        val countdowns = mutableListOf<Long>()
        val starts = mutableListOf<Long>()
        var ends = 0
        var endMs: Long? = null
        var completed = false
        val t0 = testScheduler.currentTime
        fun now() = testScheduler.currentTime - t0
        e.phrases = Phrases.EN
        e.clock = { testScheduler.currentTime }
        e.speak = { if (!e.state.value.paused) said += Said(now(), it.text) else said += Said(now(), "[EN PAUSE] " + it.text) }
        e.silence = {}
        e.signal = { if (it == WorkoutEngine.Signal.COUNTDOWN && e.state.value.resumeMs == 0L) countdowns += now() }
        e.onEnd = { ends++; endMs = now(); completed = it.completed }
        e.start(plan, backgroundScope)
        var lastIndex = -1
        var paused = false
        var lastRound = 0L
        while (e.state.value.running && now() < 4 * 3600_000L) {
            val st = e.state.value
            if (st.index != lastIndex) { starts += now() - (st.phase!!.durationSec * 1000L - st.remainingMs); lastIndex = st.index }
            if (pauseAtMs >= 0 && !paused && now() >= pauseAtMs) {
                e.togglePause(); paused = true
                val frozen = e.state.value.remainingMs
                testScheduler.advanceTimeBy(pauseMs); testScheduler.runCurrent()
                check(e.state.value.remainingMs == frozen) { "$name : le chrono a bougé pendant la pause" }
                // Reprise : « Resume, Get ready » dit pendant que le chrono reste arrêté, puis « Go » et la séance repart.
                val before = said.size
                e.togglePause()
                testScheduler.advanceTimeBy(WorkoutEngine.RESUME_MS - 100); testScheduler.runCurrent()
                check(e.state.value.remainingMs == frozen) { "$name : le chrono a bougé pendant l'annonce de reprise" }
                check(said.drop(before).map { it.text } == listOf("Welcome back.", "Get ready.")) { "$name : reprise sans « Resume, Get ready » : ${said.drop(before)}" }
                testScheduler.advanceTimeBy(100); testScheduler.runCurrent()
                check(said.drop(before).map { it.text } == listOf("Welcome back.", "Get ready.", "Go!")) { "$name : reprise sans « Go » : ${said.drop(before)}" }
                repeat(3) { said.removeAt(said.lastIndex) }
            }
            val p = st.phase!!
            // For Time : « Fait » toutes les 25 s (un gainage passe tout seul) ; AMRAP : un tour par minute.
            if (p.type == PhaseType.FOR_TIME && st.stepExercise?.let { ForTime.target(it).timed } == false &&
                st.phaseElapsedMs - st.stepStartMs >= 25_000) e.stepDone()
            if (p.type == PhaseType.AMRAP && now() - lastRound >= 60_000) { e.addRound(1); lastRound = now() }
            testScheduler.advanceTimeBy(100); testScheduler.runCurrent()
        }
        e.reset()
        return Run(name, plan, said, countdowns, starts, endMs, ends, completed, if (pauseAtMs >= 0) pauseMs + WorkoutEngine.RESUME_MS else 0, pauseAtMs)
    }

    /** Écarts relevés sur une séance ; vide si tout est conforme. */
    private fun check(r: Run, out: StringBuilder): List<String> {
        val problems = mutableListOf<String>()
        val phases = Timeline.build(r.plan)
        val planned = Timeline.totalSeconds(phases) * 1000L
        val forTime = phases.any { it.type == PhaseType.FOR_TIME }
        val end = r.endMs
        out.appendLine("== ${r.name} : ${r.plan.settings.totalMinutes} min réglées, ${phases.size} phases, prévu %s, chrono %s%s".format(
            mmss(planned), end?.let { mmss(it - r.pauseMs) } ?: "pas fini", if (r.pauseMs > 0) " (+ pause ${r.pauseMs / 1000} s)" else ""))
        if (end == null || !r.completed) problems += "séance pas terminée"
        if (r.ends != 1) problems += "fin de séance signalée ${r.ends} fois"
        // Durée : For Time finit chaque bloc plus tôt (bouton « Fait »), les autres formats tombent juste.
        if (end != null && !forTime && abs(end - r.pauseMs - planned) > 1000) problems += "durée du chrono ${mmss(end - r.pauseMs)} pour ${mmss(planned)} prévues"
        // Début de chaque phase face au cumul des durées prévues (dérive du chrono).
        fun shift(ms: Long) = if (r.pauseMs > 0 && ms > r.pauseAtMs) r.pauseMs else 0L
        var cum = 0L
        var drift = 0L
        if (!forTime) phases.forEachIndexed { i, p ->
            val start = r.phaseStarts.getOrNull(i) ?: return@forEachIndexed
            drift = maxOf(drift, abs(start - shift(start) - cum))
            cum += p.durationSec * 1000L
        }
        out.appendLine("   dérive max du début des phases : $drift ms")
        if (drift > 300) problems += "dérive du chrono de $drift ms"
        if (r.phaseStarts.size != phases.size) problems += "${r.phaseStarts.size} phases jouées sur ${phases.size}"
        // Annonces : celles du script de chaque phase, toutes, dans l'ordre, une seule fois.
        val inPause = r.said.filter { it.text.startsWith("[EN PAUSE]") }
        if (inPause.isNotEmpty()) problems += "voix pendant la pause : ${inPause.take(3).map { it.text }}"
        if (!forTime) {
            val expected = phases.indices.flatMap { i -> Timeline.lines(phases, i, Phrases.EN).flatMap { (s, l) -> l.map { s to it.text } }.map { i to it } }
            val got = r.said.dropLast(1).map { it.text }
            if (got != expected.map { it.second.second }) {
                val k = got.indices.firstOrNull { got[it] != expected.getOrNull(it)?.second?.second } ?: minOf(got.size, expected.size)
                problems += "annonces différentes du script à partir de la n° $k : dit « ${got.getOrNull(k)} », prévu « ${expected.getOrNull(k)?.second?.second} »"
            } else {
                // Chaque annonce à sa seconde, à 200 ms près (pause comprise).
                var late = 0L
                expected.forEachIndexed { n, (i, sl) ->
                    var want = r.phaseStarts[i] + sl.first * 1000L
                    // Pause tombée dans cette phase : ses annonces suivantes sont décalées d'autant.
                    if (r.pauseMs > 0 && r.phaseStarts[i] <= r.pauseAtMs && want > r.pauseAtMs) want += r.pauseMs
                    late = maxOf(late, abs(r.said[n].ms - want))
                }
                out.appendLine("   ${expected.size} annonces, écart max à leur seconde : $late ms")
                if (late > 200) problems += "annonce décalée de $late ms"
            }
            val beeps = phases.count { p -> p.durationSec > 4 && p.type != PhaseType.COOLDOWN } * 3
            if (r.countdowns.size != beeps) problems += "${r.countdowns.size} bips de compte à rebours pour $beeps attendus"
        } else {
            out.appendLine("   ${r.said.size} annonces : " + r.said.filter { it.text.startsWith("For time") || it.text.startsWith("Done") || it.text.startsWith("Time cap") }.joinToString(" | ") { "${mmss(it.ms)} ${it.text}" })
        }
        if (r.said.lastOrNull()?.text != Timeline.WORKOUT_COMPLETE) problems += "dernière annonce « ${r.said.lastOrNull()?.text} »"
        problems.forEach { out.appendLine("   ÉCART : $it") }
        return problems
    }

    private fun mmss(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)

    private fun settings(key: FormatKey, minutes: Int, tweak: (SessionSettings) -> SessionSettings = { it }): SessionSettings =
        tweak(
            SessionSettings(split = allEquipment, formatDefaults = SessionSettings.FORMAT_DEFAULTS, forceDefaults = 2)
                .withFormatKey(key).withBaseTiming().copy(totalMinutes = minutes)
        )

    @Test
    fun `seances completes dans chaque format`() = runTest(timeout = 10.minutes) {
        val out = StringBuilder()
        val problems = mutableListOf<String>()
        val cases = mutableListOf<Pair<String, SessionSettings>>()
        for (key in FormatKey.entries) for (min in listOf(20, 45)) {
            cases += "$key $min min" to settings(key, min)
            cases += "$key $min min, retour au calme" to settings(key, min) { it.copy(cooldown = CooldownMode.ON) }
        }
        // Les réglages de la sauvegarde de l'utilisateur : circuit de 60 min, 50/15 s sans pause, et bloc force.
        cases += "CIRCUIT 60 min 50/15/0" to settings(FormatKey.CIRCUIT, 60) { it.copy(effortSec = 50, transitionSec = 15, pauseSec = 0) }
        cases += "CIRCUIT 60 min, bloc force" to settings(FormatKey.CIRCUIT, 60) { it.copy(forceEnabled = true) }
        cases += "CIRCUIT 30 min sans échauffement ni transition" to settings(FormatKey.CIRCUIT, 30) { it.copy(warmup = false, transitionSec = 0) }
        cases.forEachIndexed { n, (name, s) ->
            val plan = SessionGenerator(Random(n)).generate(board, s)
            problems += check(play(name, plan), out).map { "$name : $it" }
            // La même séance avec un appel de 1 min 30 en plein milieu (pause, puis reprise au temps restant).
            val half = Timeline.totalSeconds(Timeline.build(plan)) * 500L
            problems += check(play("$name, appel au milieu", plan, pauseAtMs = half + 333, pauseMs = 90_000), out).map { "$name, appel : $it" }
        }
        File("build/full-sessions.txt").apply { parentFile?.mkdirs() }.writeText(out.toString())
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** Appli tuée en pleine séance : la séance mise de côté est reprise en pause, puis va au bout sans rien redire. */
    @Test
    fun `seance coupee net puis reprise`() = runTest(timeout = 10.minutes) {
        val problems = mutableListOf<String>()
        for ((n, key) in listOf(FormatKey.CIRCUIT, FormatKey.TABATA, FormatKey.AMRAP, FormatKey.FOR_TIME, FormatKey.MOVEMENT_PATTERN).withIndex()) {
            val plan = SessionGenerator(Random(100 + n)).generate(board, settings(key, 30))
            val phases = Timeline.build(plan)
            val e = WorkoutEngine
            val said = mutableListOf<String>()
            var completed = false
            e.phrases = Phrases.EN
            e.clock = { testScheduler.currentTime }
            e.speak = { said += it.text }
            e.silence = {}
            e.signal = {}
            e.onEnd = { completed = it.completed }
            e.start(plan, backgroundScope)
            val cut = Timeline.totalSeconds(phases) * 400L + 777
            testScheduler.advanceTimeBy(cut); testScheduler.runCurrent()
            if (key == FormatKey.FOR_TIME) repeat(3) { e.stepDone() }
            val before = e.state.value
            val text = RunningSession.encode(e.snapshot()!!)
            // Coupure : le chrono s'arrête net ; à la réouverture, la séance est relue depuis le fichier.
            val saved = RunningSession.decode(text)
            if (saved == null) { problems += "$key : séance mise de côté illisible"; continue }
            said.clear()
            e.restore(saved, backgroundScope)
            val st = e.state.value
            if (!st.paused || !st.running) problems += "$key : reprise pas en pause"
            if (st.index != before.index || st.remainingMs != before.remainingMs || st.done != before.done ||
                st.activeMs != before.activeMs || st.step != before.step || st.forTimes != before.forTimes) problems += "$key : état repris différent"
            testScheduler.advanceTimeBy(30_000); testScheduler.runCurrent()
            if (said.isNotEmpty() || e.state.value.remainingMs != before.remainingMs) problems += "$key : le chrono ou la voix a repris tout seul"
            e.togglePause()
            testScheduler.advanceTimeBy(WorkoutEngine.RESUME_MS); testScheduler.runCurrent()
            if (said.take(2) != listOf("Welcome back.", "Get ready.")) problems += "$key : reprise sans « Resume, Get ready » ($said)"
            said.clear()
            while (e.state.value.running) {
                val s = e.state.value
                if (s.phase?.type == PhaseType.FOR_TIME && s.stepExercise?.let { ForTime.target(it).timed } == false &&
                    s.phaseElapsedMs - s.stepStartMs >= 25_000) e.stepDone()
                testScheduler.advanceTimeBy(100); testScheduler.runCurrent()
            }
            if (!completed) problems += "$key : séance pas terminée après reprise"
            if (key != FormatKey.FOR_TIME) {
                // Annonces après la reprise : la suite exacte du script, à partir de la seconde où la séance a été coupée.
                val elapsed = ((phases[before.index].durationSec * 1000L - before.remainingMs) / 1000).toInt()
                val expected = phases.indices.drop(before.index).flatMap { i ->
                    Timeline.lines(phases, i, Phrases.EN).filterKeys { i > before.index || it > elapsed }.values.flatten().map { it.text }
                } + Timeline.WORKOUT_COMPLETE
                if (said != expected) problems += "$key : annonces après reprise différentes du script (${said.size} dites, ${expected.size} prévues ; " +
                    "1re dite « ${said.firstOrNull()} », 1re prévue « ${expected.firstOrNull()} »)"
                val active = e.state.value.activeMs
                if (abs(active - Timeline.totalSeconds(phases) * 1000L) > 1000) problems += "$key : temps actif ${active / 1000} s pour ${Timeline.totalSeconds(phases)} s"
            }
            e.reset()
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** Pause de plus de 2 min en plein effort : après « Resume, Get ready », l'exercice repart de son début, avec son annonce. */
    @Test
    fun `longue pause - l'exercice reprend au debut`() = runTest {
        val plan = SessionGenerator(Random(7)).generate(board, settings(FormatKey.CIRCUIT, 20) { it.copy(warmup = false) })
        val e = WorkoutEngine
        val said = mutableListOf<String>()
        e.phrases = Phrases.EN
        e.clock = { testScheduler.currentTime }
        e.speak = { said += it.text }
        e.silence = {}
        e.signal = {}
        e.onEnd = {}
        e.start(plan, backgroundScope)
        // Jusqu'au milieu du premier effort.
        while (e.state.value.phase!!.type != PhaseType.EFFORT) { testScheduler.advanceTimeBy(100); testScheduler.runCurrent() }
        testScheduler.advanceTimeBy(20_000); testScheduler.runCurrent()
        val full = e.state.value.phase!!.durationSec * 1000L
        val index = e.state.value.index
        assertTrue(e.state.value.remainingMs < full - 15_000)
        // Pause courte : reprise au temps restant.
        e.togglePause()
        val frozen = e.state.value.remainingMs
        testScheduler.advanceTimeBy(60_000); testScheduler.runCurrent()
        e.togglePause()
        testScheduler.advanceTimeBy(WorkoutEngine.RESUME_MS); testScheduler.runCurrent()
        assertTrue(e.state.value.remainingMs in frozen - 200..frozen)
        // Pause longue : l'exercice repart à son début et son départ est redit.
        e.togglePause()
        testScheduler.advanceTimeBy(WorkoutEngine.LONG_PAUSE_MS + 1_000); testScheduler.runCurrent()
        said.clear()
        e.togglePause()
        testScheduler.advanceTimeBy(WorkoutEngine.RESUME_MS); testScheduler.runCurrent()
        testScheduler.advanceTimeBy(500); testScheduler.runCurrent()
        assertEquals(index, e.state.value.index)
        assertTrue(e.state.value.remainingMs > full - 1_000)
        assertTrue(said.toString(), said.any { it.endsWith("go!") })
        assertEquals(said.toString(), listOf("Welcome back.", "Get ready."), said.take(2))
        assertTrue("« Go » doublé avec l'annonce de l'exercice : $said", "Go!" !in said)
        e.stop()
        e.reset()
    }

    /** Appel entrant : pause() coupe la voix et fige le chrono ; une seconde pause() ne relance pas la séance. */
    @Test
    fun `pause pendant un appel`() = runTest {
        val plan = SessionGenerator(Random(7)).generate(board, settings(FormatKey.CIRCUIT, 20))
        val e = WorkoutEngine
        var silenced = 0
        e.clock = { testScheduler.currentTime }
        e.speak = {}
        e.silence = { silenced++ }
        e.signal = {}
        e.onEnd = {}
        e.start(plan, backgroundScope)
        testScheduler.advanceTimeBy(65_000); testScheduler.runCurrent()
        e.pause()
        val frozen = e.state.value.remainingMs
        e.pause()
        testScheduler.advanceTimeBy(60_000); testScheduler.runCurrent()
        assertTrue(e.state.value.paused && e.state.value.remainingMs == frozen && silenced == 1)
        e.stop()
        e.reset()
    }
}
