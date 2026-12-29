package com.jpnlnx.ct

import android.content.Intent
import android.media.AudioManager
import android.os.Process
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import com.jpnlnx.ct.core.AppLanguage
import com.jpnlnx.ct.core.Equipment
import com.jpnlnx.ct.core.ForTime
import com.jpnlnx.ct.core.FormatKey
import com.jpnlnx.ct.core.PhaseType
import com.jpnlnx.ct.core.Phrases
import com.jpnlnx.ct.core.SessionGenerator
import com.jpnlnx.ct.core.SessionSettings
import com.jpnlnx.ct.core.Timeline
import com.jpnlnx.ct.core.WorkoutPlan
import com.jpnlnx.ct.ui.MainActivity
import com.jpnlnx.ct.workout.WorkoutEngine
import com.jpnlnx.ct.workout.WorkoutService
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * Séance entière en temps réel dans l'émulateur (workflow « Séances complètes ») : vrai service, vraie voix,
 * appli au premier plan puis écran éteint. Le script provoque un appel entrant pendant la séance
 * (adb emu gsm call). Relevés : durée du chrono face à l'horloge, début de chaque phase, annonces demandées
 * (toutes, dans l'ordre, à la bonne seconde), annonces réellement dites par la synthèse vocale et leur retard,
 * comportement pendant l'appel, enregistrement de la séance. Rapport dans files/seances/<format>/report.txt.
 *
 * [full] : -e format CIRCUIT -e minutes 20. [startThenDie] puis [afterKill] : séance coupée net (processus tué).
 */
@RunWith(AndroidJUnit4::class)
class SessionRun {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val args = InstrumentationRegistry.getArguments()
    private val ctx = instr.targetContext
    private val app get() = ctx.applicationContext as CtApp
    private val device = UiDevice.getInstance(instr)
    private val key = FormatKey.valueOf(args.getString("format") ?: "CIRCUIT")
    private val minutes = args.getString("minutes")?.toInt() ?: 20
    private val out = File(ctx.getExternalFilesDir(null), "seances/${args.getString("tag") ?: key.name}").apply { mkdirs() }
    private val report = StringBuilder()
    private val problems = mutableListOf<String>()

    private fun log(line: String) {
        android.util.Log.i("SessionRun", line)
        report.append(line).append('\n')
        File(out, "report.txt").appendText(line + "\n")
    }

    private fun problem(text: String) {
        problems += text
        log("ÉCART  $text")
    }

    private fun shot(name: String) {
        runCatching { device.takeScreenshot(File(out, "$name.png")) }
    }

    private fun shell(cmd: String): String =
        instr.uiAutomation.executeShellCommand(cmd).let { pfd ->
            android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().readText()
        }

    private fun mmss(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)

    private fun prepare() {
        File(out, "report.txt").delete()
        app.prefs.setLanguage(AppLanguage.FR)
        app.prefs.tutorialSeen = true
        runBlocking { app.repository.seedIfEmpty() }
    }

    private fun plan(k: FormatKey, min: Int): WorkoutPlan {
        val split = Equipment.entries.associateWith { 20 }
        val s = SessionSettings(split = split, formatDefaults = SessionSettings.FORMAT_DEFAULTS, forceDefaults = 2)
            .withFormatKey(k).withBaseTiming().copy(totalMinutes = min)
        return runBlocking { SessionGenerator().generate(app.repository.allExercises(), s, app.repository.rotation(s.formatKey)) }
    }

    private fun startSession(plan: WorkoutPlan) {
        ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        Thread.sleep(5000)
        device.findObject(By.text(app.getString(R.string.done)))?.click()
        WorkoutEngine.pendingPlan = plan
        WorkoutService.send(ctx, WorkoutService.ACTION_START)
        val deadline = System.currentTimeMillis() + 15000
        while (!WorkoutEngine.state.value.running && System.currentTimeMillis() < deadline) Thread.sleep(50)
        check(WorkoutEngine.state.value.running) { "le chrono n'a pas démarré" }
    }

    private data class Said(val wall: Long, val text: String, val paused: Boolean, val mode: Int)

    @Test
    fun full() {
        prepare()
        val audio = ctx.getSystemService(AudioManager::class.java)
        val plan = plan(key, minutes)
        val phases = Timeline.build(plan)
        val planned = Timeline.totalSeconds(phases) * 1000L
        log("$key, $minutes min réglées : ${phases.size} phases, prévu ${mmss(planned)} (Android ${android.os.Build.VERSION.RELEASE})")
        val sessionsBefore = runBlocking { app.repository.db.sessions().all().size }
        shell("logcat -c")

        startSession(plan)
        val t0 = System.currentTimeMillis()
        // Annonces demandées par le chrono, avec l'heure, l'état de pause et le mode audio (appel ou non).
        val said = java.util.Collections.synchronizedList(mutableListOf<Said>())
        val speak = WorkoutEngine.speak
        WorkoutEngine.speak = { said += Said(System.currentTimeMillis(), it.text, WorkoutEngine.state.value.paused, audio.mode); speak(it) }
        val phrases = WorkoutEngine.phrases
        shot("01_debut")

        val starts = mutableListOf<Long>()
        var lastIndex = -1
        var pausedMs = 0L
        var pauseSince = 0L
        var callStart = 0L
        var callEnd = 0L
        var progressAtCallStart = 0L
        var progressAtCallEnd = 0L
        var pausedByCall = false
        var screenOff = false
        var resumeSent = 0L
        var normalSince = 0L
        fun progressMs(): Long {
            val st = WorkoutEngine.state.value
            return st.phases.take(st.index).sumOf { it.durationSec * 1000L } + (st.phase?.let { it.durationSec * 1000L - st.remainingMs } ?: 0)
        }
        while (WorkoutEngine.state.value.running && System.currentTimeMillis() - t0 < planned + 15 * 60_000L) {
            val st = WorkoutEngine.state.value
            val now = System.currentTimeMillis()
            if (st.index != lastIndex) {
                starts += now - st.phaseElapsedMs
                lastIndex = st.index
                if (st.index == 3) shot("02_phase_3")
            }
            // Appel entrant (provoqué par le script) : mode audio sonnerie ou communication.
            val inCall = audio.mode == AudioManager.MODE_RINGTONE || audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION
            if (inCall && callStart == 0L) { callStart = now; progressAtCallStart = progressMs(); shot("03_appel") }
            // Fin d'appel : mode normal depuis 2 s (le mode repasse brièvement en normal entre sonnerie et décroché).
            if (inCall) normalSince = 0L else if (normalSince == 0L) normalSince = now
            if (!inCall && callStart != 0L && callEnd == 0L && now - normalSince >= 2000) { callEnd = normalSince; progressAtCallEnd = progressMs() }
            if (st.paused && pauseSince == 0L) { pauseSince = now; if (inCall) pausedByCall = true }
            // L'annonce de reprise « Resume, Get ready, Go » (3 s, chrono arrêté) compte avec la pause : sans elle, toutes les annonces
            // après l'appel semblaient demandées 3 s trop tard.
            if (!st.paused && st.resumeMs == 0L && pauseSince != 0L) { pausedMs += now - pauseSince; pauseSince = 0L }
            // Après l'appel, l'utilisateur relance la séance si elle s'est mise en pause.
            if (st.paused && callEnd != 0L && now - callEnd > 3000 && now - resumeSent > 3000) {
                resumeSent = now
                WorkoutService.send(ctx, WorkoutService.ACTION_PAUSE)
            }
            // For Time : « Fait » toutes les 20 s (un gainage passe tout seul) ; AMRAP : un tour par minute.
            val p = st.phase
            if (p?.type == PhaseType.FOR_TIME && !st.paused && st.stepExercise?.let { ForTime.target(it).timed } == false &&
                st.phaseElapsedMs - st.stepStartMs >= 20_000) WorkoutEngine.stepDone()
            // Écran éteint à partir du premier tiers, comme un téléphone posé.
            if (!screenOff && now - t0 > planned / 3) { device.sleep(); screenOff = true }
            Thread.sleep(50)
        }
        device.wakeUp()
        val st = WorkoutEngine.state.value
        val end = System.currentTimeMillis()
        val wall = end - t0
        shot("04_fin")
        log("Séance ${if (st.completed) "terminée" else "PAS terminée"} en ${mmss(wall)} d'horloge, dont ${pausedMs / 1000} s de pause")
        if (!st.completed) problem("séance pas terminée")

        // Appel.
        if (callStart == 0L) log("Appel : aucun appel détecté (mode audio inchangé)")
        else {
            val callMs = (if (callEnd != 0L) callEnd else end) - callStart
            val moved = (if (callEnd != 0L) progressAtCallEnd else progressMs()) - progressAtCallStart
            val voice = said.filter { it.mode != AudioManager.MODE_NORMAL }
            log("Appel : ${callMs / 1000} s à ${mmss(callStart - t0)} ; chrono avancé de ${moved / 1000} s pendant l'appel ; " +
                "${if (pausedByCall) "séance mise en pause" else "pas de pause"} ; ${voice.size} annonces demandées pendant l'appel")
            voice.take(5).forEach { log("   pendant l'appel : « ${it.text} »") }
            if (moved > 3000) problem("le chrono a continué pendant l'appel (${moved / 1000} s)")
            if (voice.any { !it.paused }) problem("la voix a parlé pendant l'appel (${voice.size} annonces)")
        }

        // Durée du chrono face à l'horloge : pauses retirées, For Time fini plus tôt au bouton « Fait ».
        val forTime = phases.any { it.type == PhaseType.FOR_TIME }
        val active = wall - pausedMs
        // Temps compté par le chrono lui-même (hors pause), et temps d'horloge moins les pauses vues par le test.
        log("Chrono : ${mmss(st.activeMs)} comptées hors pause pour ${mmss(planned)} prévues (écart ${(st.activeMs - planned) / 1000.0} s) ; " +
            "horloge moins pauses vues ${mmss(active)} (écart ${(active - planned) / 1000.0} s)")
        if (!forTime && abs(st.activeMs - planned) > 2000) problem("durée réelle ${mmss(st.activeMs)} pour ${mmss(planned)} prévues")
        if (starts.size != phases.size) problem("${starts.size} phases vues sur ${phases.size}")

        // Annonces demandées : celles du script, dans l'ordre, à la bonne seconde.
        if (!forTime) {
            // Chiffres du compte à rebours mis de côté : quand le fil principal cale (émulateur), le chrono rattrape
            // et saute les secondes passées, avec leurs chiffres, sans rien décaler. La toute première annonce
            // (« Préparez-vous ») est souvent demandée au lancement, avant que le test l'écoute.
            fun digit(t: String) = t.length <= 2
            val gotAll = said.filter { it.text != phrases.complete }
            val got = gotAll.filter { !digit(it.text) }
            val all = phases.indices.flatMap { i -> Timeline.lines(phases, i, phrases).flatMap { (sec, l) -> l.map { Triple(i, sec, it.text) } } }
            val allWords = all.filter { !digit(it.third) }
            val expected = if (got.size == allWords.size) allWords else allWords.drop(1)
            val digitsMissing = all.count { digit(it.third) } - gotAll.count { digit(it.text) }
            if (got.map { it.text } != expected.map { it.third }) {
                val k = got.indices.firstOrNull { got[it].text != expected.getOrNull(it)?.third } ?: minOf(got.size, expected.size)
                problem("annonces différentes du script à partir de la n° $k : « ${got.getOrNull(k)?.text} » au lieu de « ${expected.getOrNull(k)?.third} » (${got.size}/${expected.size})")
            } else if (starts.size == phases.size) {
                // Chaque annonce à sa seconde (une pause dans la phase décale les suivantes).
                var worst = 0L
                var worstText = ""
                expected.forEachIndexed { n, (i, sec, text) ->
                    val want = starts[i] + sec * 1000L
                    val late = got[n].wall - want
                    val pauseShift = if (pausedMs > 0 && late > pausedMs - 2000) pausedMs else 0
                    if (abs(late - pauseShift) > abs(worst)) { worst = late - pauseShift; worstText = text }
                }
                log("Annonces demandées : ${expected.size} (hors chiffres), toutes dans l'ordre ; écart max à leur seconde ${worst} ms (« $worstText ») ; " +
                    "chiffres du compte à rebours sautés par un rattrapage : $digitsMissing")
                // Émulateur sans accélération graphique : le fil principal peut caler 1 à 2 s ; le chrono, lui, rattrape (voir la durée).
                if (abs(worst) > 2500) problem("annonce demandée avec $worst ms d'écart (« $worstText »)")
                if (digitsMissing > 6) problem("$digitsMissing chiffres du compte à rebours sautés")
            }
        } else log("For Time : ${said.size} annonces ; " + said.filter { it.text.startsWith("For time") || it.text.startsWith("Terminé") || it.text.startsWith("Temps") }.joinToString(" | ") { "${mmss(it.wall - t0)} ${it.text}" })

        // Ce que la synthèse vocale a réellement dit : journal du service (queue / start / done), une fois la
        // dernière phrase finie.
        Thread.sleep(8000)
        voiceReport(t0)

        // Début de chaque phase face au cumul prévu (dérive), hors For Time.
        if (!forTime && starts.size == phases.size) {
            var cum = 0L
            var drift = 0L
            phases.forEachIndexed { i, ph ->
                val d = starts[i] - starts[0] - cum
                val shift = if (pausedMs > 0 && d > pausedMs - 2000) pausedMs else 0
                drift = maxOf(drift, abs(d - shift))
                cum += ph.durationSec * 1000L
            }
            log("Dérive max du début des phases : $drift ms")
            // Indicatif : mesuré avec les pauses vues par le test, moins précis que le temps compté par le chrono (contrôlé plus haut).
        }

        // Enregistrement.
        val sessions = runBlocking { app.repository.db.sessions().all() }
        val saved = sessions.maxByOrNull { it.startedAt }
        if (sessions.size != sessionsBefore + 1 || saved == null) problem("séance non enregistrée ($sessionsBefore → ${sessions.size})")
        else {
            log("Enregistrée : ${if (saved.completed) "complète" else "incomplète"}, ${saved.activeSec} s actives")
            if (!saved.completed) problem("séance enregistrée comme incomplète")
        }
        shot("05_apres")
        log(if (problems.isEmpty()) "RÉSULTAT OK" else "RÉSULTAT ${problems.size} ÉCART(S)")
        check(problems.isEmpty()) { report.toString() }
    }

    /** Retard entre la demande et le début réel de chaque phrase, phrases jamais dites, voix qui chevauche. */
    private fun voiceReport(t0: Long) {
        val lines = shell("logcat -d -v epoch -s ${WorkoutService.VOICE_LOG}:I").lines()
        val re = Regex("""^\s*(\d+)\.(\d+)\s.*?BlockTVoice:\s+(queue|start|done|drop)\s+(ct-\d+)\s?(.*)$""")
        val queued = mutableMapOf<String, Pair<Long, String>>()
        val started = mutableMapOf<String, Long>()
        val done = mutableMapOf<String, Long>()
        val dropped = mutableSetOf<String>()
        for (l in lines) {
            val m = re.find(l) ?: continue
            val t = m.groupValues[1].toLong() * 1000 + m.groupValues[2].padEnd(3, '0').take(3).toLong()
            if (t < t0 - 2000) continue
            val id = m.groupValues[4]
            when (m.groupValues[3]) {
                "queue" -> queued[id] = t to m.groupValues[5]
                "start" -> started[id] = t
                "done" -> done[id] = t
                "drop" -> dropped += id
            }
        }
        if (queued.isEmpty()) { log("Voix : aucun journal (voix coupée ou absente)"); return }
        val delays = queued.mapNotNull { (id, q) -> started[id]?.let { id to it - q.first } }
        // Phrases jamais dites : hors celles écartées au démarrage parce que dépassées (voir flushPending).
        val never = queued.filter { (id, q) -> id !in started && id !in dropped && q.first - t0 > 30_000 }.keys
        val skipped = lines.count { it.contains("BlockTVoice: skip") }
        log("   remplacées car en retard : ${dropped.size}, chiffres ou rappels sautés : $skipped")
        val worst = delays.sortedByDescending { it.second }.take(5)
        val spoken = done.mapNotNull { (id, d) -> started[id]?.let { d - it } }
        log("Voix : ${queued.size} phrases demandées, ${started.size} commencées, ${done.size} finies ; " +
            "retard moyen ${delays.map { it.second }.average().toLong()} ms, max ${worst.firstOrNull()?.second ?: 0} ms ; " +
            "durée moyenne d'une phrase ${spoken.average().toLong()} ms")
        worst.forEach { (id, d) -> log("   retard $d ms : « ${queued[id]?.second} » à ${mmss(queued[id]!!.first - t0)}") }
        if (never.isNotEmpty()) log("   jamais commencées : ${never.size} (ex. ${never.take(3).map { queued[it]?.second }})")
        // Démarrage de la synthèse vocale : compté à part (moteur lent à charger dans l'émulateur).
        val firstStart = started.values.minOrNull()
        log("   première phrase dite ${firstStart?.let { it - t0 } ?: -1} ms après le lancement")
        val late = delays.count { it.second > 2500 && queued[it.first]!!.first - t0 > 30_000 }
        if (late > 0) problem("$late phrases dites avec plus de 2,5 s de retard (hors démarrage)")
        if (never.isNotEmpty()) problem("${never.size} phrases jamais dites sur ${queued.size}")
        File(out, "voix.txt").writeText(lines.joinToString("\n"))
    }

    /** Lance une séance, la laisse tourner 90 s écran éteint, puis tue le processus de l'appli (coupure nette). */
    @Test
    fun startThenDie() {
        prepare()
        val plan = plan(key, minutes)
        File(out, "avant.txt").writeText(runBlocking { app.repository.db.sessions().all().size }.toString())
        startSession(plan)
        device.sleep()
        Thread.sleep(90_000)
        val st = WorkoutEngine.state.value
        log("Avant la coupure : phase ${st.index + 1}/${st.phases.size}, ${st.done.size} exercices faits")
        File(out, "phase.txt").writeText("${st.index}")
        Process.killProcess(Process.myPid())
    }

    /** Après [startThenDie] : réouverture de l'appli ; la séance coupée est-elle reprise, ou au moins enregistrée ? */
    @Test
    fun afterKill() {
        val before = File(out, "avant.txt").takeIf { it.exists() }?.readText()?.trim()?.toInt() ?: 0
        val phase = File(out, "phase.txt").takeIf { it.exists() }?.readText()?.trim()?.toInt() ?: -1
        val restartedAlone = WorkoutEngine.state.value.running
        log("Après la coupure : service ${if (restartedAlone) "relancé par Android" else "pas relancé"}")
        device.wakeUp()
        ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        Thread.sleep(8000)
        shot("06_reouverture")
        // L'appli peut proposer de reprendre : bouton « Reprendre la séance ».
        val resumeId = app.resources.getIdentifier("resume_session", "string", app.packageName)
        if (resumeId != 0) device.findObject(By.text(app.getString(resumeId)))?.let { it.click(); Thread.sleep(3000); shot("07_reprise") }
        val st = WorkoutEngine.state.value
        val sessions = runBlocking { app.repository.db.sessions().all().size }
        log("Réouverture : séance ${if (st.running) "reprise à la phase ${st.index + 1} (coupée à la phase ${phase + 1})${if (st.paused) ", en pause" else ""}" else "perdue"} ; " +
            "séances enregistrées $before → $sessions")
        if (!st.running && sessions == before) problem("séance coupée perdue : ni reprise ni enregistrée")
        if (st.running && phase >= 0 && st.index < phase) problem("séance reprise plus tôt qu'à la coupure (phase ${st.index + 1} au lieu de ${phase + 1})")
        if (st.running) WorkoutService.send(ctx, WorkoutService.ACTION_STOP)
        Thread.sleep(3000)
        log(if (problems.isEmpty()) "RÉSULTAT OK" else "RÉSULTAT ${problems.size} ÉCART(S)")
        check(problems.isEmpty()) { report.toString() }
    }
}
