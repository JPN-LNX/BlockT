package com.jpnlnx.ct.workout

import android.os.SystemClock
import com.jpnlnx.ct.core.DoneExercise
import com.jpnlnx.ct.core.Pattern
import com.jpnlnx.ct.core.Exercise
import com.jpnlnx.ct.core.ForTime
import com.jpnlnx.ct.core.Phase
import com.jpnlnx.ct.core.PhaseType
import com.jpnlnx.ct.core.Phrases
import com.jpnlnx.ct.core.RunningSession
import com.jpnlnx.ct.core.Section
import com.jpnlnx.ct.core.Spoken
import com.jpnlnx.ct.core.Timeline
import com.jpnlnx.ct.core.WorkoutPlan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Chrono de la séance en cours : enchaîne les phases et déclenche les annonces vocales, bips et vibrations. */
object WorkoutEngine {

    /** Le bouton « Changer » reste proposé pendant les premières secondes d'un effort. */
    const val SWAP_WINDOW_SEC = 10

    data class State(
        val plan: WorkoutPlan? = null,
        val phases: List<Phase> = emptyList(),
        val index: Int = 0,
        val remainingMs: Long = 0,
        val paused: Boolean = false,
        val running: Boolean = false,
        /** Séance terminée ou arrêtée : l'écran de fin peut s'afficher. */
        val finished: Boolean = false,
        val completed: Boolean = false,
        val startedAt: Long = 0,
        val activeMs: Long = 0,
        /** Exercices réalisés (une fois chacun), avec leur partie (échauffement, force, circuit, retour au calme). */
        val done: List<DoneExercise> = emptyList(),
        /** AMRAP : tours comptés par bloc. */
        val rounds: Map<Int, Int> = emptyMap(),
        /** For Time : étape en cours du bloc (exercice × tour) et moment (ms écoulées dans la phase) où elle a commencé. */
        val step: Int = 0,
        val stepStartMs: Long = 0,
        /** For Time : résultat par bloc, temps en secondes si fini, nombre d'étapes faites en négatif au plafond. */
        val forTimes: Map<Int, Int> = emptyMap(),
        /** Reprise après une pause : millisecondes restantes de « Resume, Get ready, Go » avant que le chrono reparte (0 = aucun). */
        val resumeMs: Long = 0,
    ) {
        /** Secondes restantes de la reprise, affichées pendant « Resume, Get ready, Go », 0 hors reprise. */
        val resumeSec: Int get() = if (resumeMs > 0) ((resumeMs + 999) / 1000).toInt() else 0

        val phase: Phase? get() = phases.getOrNull(index)
        val remainingSec: Int get() = ((remainingMs + 999) / 1000).toInt()
        val elapsedSec: Int get() = phase?.let { ((it.durationSec * 1000L - remainingMs) / 1000).toInt() } ?: 0
        /** Temps restant avant la fin de la séance : phase en cours + phases suivantes. */
        val totalRemainingSec: Int get() =
            ((remainingMs + 999) / 1000).toInt() + phases.drop(index + 1).sumOf { it.durationSec }
        val progress: Float get() = phase?.let { (remainingMs / (it.durationSec * 1000f)).coerceIn(0f, 1f) } ?: 0f

        /** Exercice que « Changer » remplacerait : le suivant pendant une transition, l'exercice au début d'un effort. */
        val swapTarget: Exercise?
            get() {
                val p = phase ?: return null
                return when (p.type) {
                    PhaseType.EFFORT -> p.exercise.takeIf { elapsedSec < SWAP_WINDOW_SEC && p.round <= 1 }
                    PhaseType.TRANSITION, PhaseType.PAUSE, PhaseType.REST, PhaseType.GET_READY ->
                        p.next?.takeIf { p.section != Section.COOLDOWN && it.category.let { c -> !c.isRoutine } }
                    else -> null
                }
            }

        /** Tours d'AMRAP de chaque bloc, dans l'ordre. */
        val roundList: List<Int> get() = rounds.toSortedMap().values.toList()

        /** Résultats For Time de chaque bloc, dans l'ordre. */
        val forTimeList: List<Int> get() = forTimes.toSortedMap().values.toList()

        /** Millisecondes écoulées dans la phase en cours. */
        val phaseElapsedMs: Long get() = phase?.let { it.durationSec * 1000L - remainingMs } ?: 0

        /** For Time : étapes du bloc en cours (ses exercices, 3 fois). */
        val forTimeSteps: List<Exercise> get() = phase?.takeIf { it.type == PhaseType.FOR_TIME }?.let { ForTime.steps(it.group) }.orEmpty()

        /** For Time : exercice à faire. */
        val stepExercise: Exercise? get() = forTimeSteps.getOrNull(step)

        /** For Time : secondes restantes d'un gainage ou porté en cours, null pour des répétitions. */
        val holdRemainingSec: Int?
            get() {
                val e = stepExercise ?: return null
                val t = ForTime.target(e)
                if (!t.timed) return null
                val left = t.seconds * 1000L - (phaseElapsedMs - stepStartMs)
                return ((left + 999) / 1000).toInt().coerceAtLeast(0)
            }
    }

    /** Signal sonore ou vibration. */
    enum class Signal { COUNTDOWN, PHASE_START, EFFORT_START, EFFORT_END, FINISH, TEMPO_DOWN, TEMPO_UP }

    /** Durée de « Resume, Get ready, Go » dit avant que le chrono reparte après une pause. */
    const val RESUME_MS = 3000L
    /** Pause plus longue : l'exercice en cours reprend à son début (effort, échauffement, étirement). */
    const val LONG_PAUSE_MS = 2 * 60_000L

    /** Tempo guidé du bloc force : 3 s de descente, 1 s de montée, après le départ et avant le décompte final. */
    const val TEMPO_DOWN_SEC = 3
    const val TEMPO_UP_SEC = 1
    private const val TEMPO_START_SEC = 3

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** Séance à lancer par le service. */
    var pendingPlan: WorkoutPlan? = null

    var phrases: Phrases = Phrases.EN
    var speak: (Spoken) -> Unit = {}
    /** Coupe la voix en cours et vide sa file (changement de phase demandé par l'utilisateur). */
    var silence: () -> Unit = {}
    var signal: (Signal) -> Unit = {}
    var onEnd: (State) -> Unit = {}
    /** Tempo guidé au bloc force (réglage des Paramètres, désactivé par défaut). */
    var tempo: Boolean = false

    /** Horloge monotone du chrono (millisecondes) ; remplacée dans les tests pour dérouler une séance en accéléré. */
    internal var clock: () -> Long = { SystemClock.elapsedRealtime() }

    private var job: Job? = null
    private var scripts: List<Map<Int, List<Spoken>>> = emptyList()
    private var spokenUpTo = -1
    /** Moment (horloge du chrono) de la dernière mise en pause. */
    private var pausedAt = 0L

    /** La reprise en cours repart du début de l'exercice (longue pause) : son annonce remplace le « Go ». */
    private var resumeRestart = false
    private var lastBeep = -1
    private var lastTempo = -1

    fun start(plan: WorkoutPlan, scope: CoroutineScope) {
        job?.cancel()
        val phases = Timeline.build(plan)
        scripts = phases.indices.map { Timeline.lines(phases, it, phrases) }
        _state.value = State(
            plan = plan,
            phases = phases,
            remainingMs = phases.first().durationSec * 1000L,
            running = true,
            startedAt = System.currentTimeMillis(),
        )
        spokenUpTo = -1
        lastBeep = -1
        announce()
        launchLoop(scope)
    }

    /**
     * Reprend une séance mise de côté avant que l'appli soit tuée : même phase, même temps restant, en pause.
     * Les annonces déjà passées de la phase ne sont pas redites.
     */
    fun restore(saved: RunningSession, scope: CoroutineScope) {
        job?.cancel()
        val phases = Timeline.build(saved.plan)
        scripts = phases.indices.map { Timeline.lines(phases, it, phrases) }
        val phase = phases[saved.index]
        _state.value = State(
            plan = saved.plan,
            phases = phases,
            index = saved.index,
            remainingMs = saved.remainingMs,
            paused = true,
            running = true,
            startedAt = saved.startedAt,
            activeMs = saved.activeMs,
            done = saved.done,
            rounds = saved.rounds,
            step = saved.step,
            stepStartMs = saved.stepStartMs,
            forTimes = saved.forTimes,
        )
        spokenUpTo = ((phase.durationSec * 1000L - saved.remainingMs) / 1000).toInt()
        pausedAt = clock()
        lastBeep = -1
        holdSwitchSaid = false
        launchLoop(scope)
    }

    /** Séance en cours, à mettre de côté ; null s'il n'y en a pas. */
    fun snapshot(): RunningSession? {
        val s = _state.value
        val plan = s.plan ?: return null
        if (!s.running) return null
        return RunningSession(plan, s.index, s.remainingMs, s.startedAt, s.activeMs, s.done, s.rounds, s.step, s.stepStartMs,
            s.forTimes, System.currentTimeMillis())
    }

    private fun launchLoop(scope: CoroutineScope) {
        job = scope.launch {
            var last = clock()
            while (isActive) {
                delay(100)
                val now = clock()
                tick(now - last)
                last = now
            }
        }
    }

    private fun State.withDone(p: Phase?): State {
        if (p == null) return this
        val list = p.group.ifEmpty { listOfNotNull(p.exercise) }
        // Movement Pattern : tour, place dans le tour et schéma de la place enregistrés avec l'exercice.
        val added = list.filter { e -> done.none { it.exercise.id == e.id } }.map {
            if (p.pattern != Pattern.NONE && p.block >= 0) DoneExercise(it, p.section, round = p.block + 1, position = p.position + 1, pattern = p.pattern)
            else DoneExercise(it, p.section)
        }
        return if (added.isEmpty()) this else copy(done = done + added)
    }

    private fun tick(dt: Long) {
        val s = _state.value
        if (!s.running || s.paused) return
        if (s.resumeMs > 0) {
            resumeTick(s, dt)
            return
        }
        val remaining = s.remainingMs - dt
        if (remaining <= 0) {
            val p = s.phase
            if (p?.type == PhaseType.EFFORT || p?.type == PhaseType.AMRAP || p?.type == PhaseType.FOR_TIME) signal(Signal.EFFORT_END)
            var next = s.copy(activeMs = s.activeMs + dt).withDone(p)
            if (p?.type == PhaseType.FOR_TIME) {
                // Plafond atteint : on note le nombre d'étapes faites.
                speak(Spoken(phrases.timeCap))
                next = next.copy(forTimes = next.forTimes + (p.block to -s.step))
            }
            goTo(s.index + 1, next)
            // Le dépassement du tick est pris sur la phase suivante : sans ça, chaque changement de phase perdait
            // jusqu'à 100 ms et le chrono prenait du retard sur l'horloge (environ 5 s par heure).
            carryOver(-remaining)
        } else {
            _state.value = s.copy(remainingMs = remaining, activeMs = s.activeMs + dt)
            announce()
            if (s.phase?.type == PhaseType.FOR_TIME) tickHold(_state.value)
            val sec = ((remaining + 999) / 1000).toInt()
            val p = s.phase
            if (sec in 1..3 && sec != lastBeep && p != null && p.durationSec > 4 && p.type != PhaseType.COOLDOWN) {
                lastBeep = sec
                signal(Signal.COUNTDOWN)
            }
            if (tempo && p != null) tempoTick(p, remaining)
        }
    }

    /**
     * Reprise après une pause : « Resume » (dit à l'appui), « Get ready » à mi-parcours, puis « Go » quand le chrono
     * repart. Pas de « 3, 2, 1 », qu'on confondrait avec le décompte de fin d'exercice.
     */
    private fun resumeTick(s: State, dt: Long) {
        val left = s.resumeMs - dt
        if (left <= 0) {
            _state.value = s.copy(resumeMs = 0)
            // Exercice repris depuis son début : son annonce (« …, go! ») suit, inutile de doubler le « Go ».
            if (!resumeRestart) speak(Spoken(phrases.resumeGo))
            signal(Signal.PHASE_START)
            return
        }
        _state.value = s.copy(resumeMs = left)
        if (s.resumeMs > RESUME_MS / 2 && left <= RESUME_MS / 2) {
            speak(Spoken(phrases.getReady))
            signal(Signal.COUNTDOWN)
        }
    }

    /**
     * Tempo guidé pendant un effort du bloc force : un bip grave au début de chaque descente (3 s), un bip aigu au
     * début de chaque montée (1 s), à partir de la 3e seconde (après « go ») et jusqu'au décompte final.
     */
    private fun tempoTick(p: Phase, remainingMs: Long) {
        if (p.type != PhaseType.EFFORT || p.section != Section.FORCE) return
        val elapsed = ((p.durationSec * 1000L - remainingMs) / 1000).toInt()
        val left = ((remainingMs + 999) / 1000).toInt()
        if (elapsed < TEMPO_START_SEC || left <= 4 || elapsed == lastTempo) return
        lastTempo = elapsed
        when ((elapsed - TEMPO_START_SEC) % (TEMPO_DOWN_SEC + TEMPO_UP_SEC)) {
            0 -> signal(Signal.TEMPO_DOWN)
            TEMPO_DOWN_SEC -> signal(Signal.TEMPO_UP)
        }
    }

    /** Retire [ms] déjà écoulées au début de la phase qui vient de commencer (sans sauter ses annonces). */
    private fun carryOver(ms: Long) {
        val s = _state.value
        if (ms <= 0 || !s.running || s.finished) return
        _state.value = s.copy(remainingMs = (s.remainingMs - ms).coerceAtLeast(1))
    }

    /** For Time : un gainage ou un porté passe tout seul à la suite une fois tenu ; « Switch sides » à mi-temps. */
    private var holdSwitchSaid = false

    private fun tickHold(s: State) {
        val e = s.stepExercise ?: return
        val t = ForTime.target(e)
        if (!t.timed) return
        val held = s.phaseElapsedMs - s.stepStartMs
        if (t.perSide && !holdSwitchSaid && held >= t.seconds * 500L) {
            holdSwitchSaid = true
            speak(Spoken(phrases.switchSides))
        }
        if (held >= t.seconds * 1000L) stepDone()
    }

    /**
     * For Time : bouton « Fait ». Passe à l'étape suivante et l'annonce ; après la dernière, le temps du bloc est
     * noté et la séance passe à la pause.
     */
    fun stepDone() {
        val s = _state.value
        val p = s.phase ?: return
        if (!s.running || p.type != PhaseType.FOR_TIME) return
        val steps = s.forTimeSteps
        val n = s.step + 1
        holdSwitchSaid = false
        silence()
        if (n >= steps.size) {
            val sec = (s.phaseElapsedMs / 1000).toInt().coerceAtLeast(1)
            signal(Signal.EFFORT_END)
            speak(Spoken(phrases.forTimeDone(sec / 60, sec % 60)))
            goTo(s.index + 1, s.copy(forTimes = s.forTimes + (p.block to sec)).withDone(p), quiet = true)
            return
        }
        _state.value = s.copy(step = n, stepStartMs = s.phaseElapsedMs)
        signal(Signal.PHASE_START)
        val e = steps[n]
        val size = p.group.size.coerceAtLeast(1)
        val roundText = if (n % size == 0) phrases.round(n / size + 1) + ". " else ""
        speak(Spoken(roundText + ForTime.announce(e, phrases)))
    }

    /** For Time : revient à l'étape précédente (appui par erreur sur « Fait »). */
    private fun stepBack(s: State): Boolean {
        if (s.phase?.type != PhaseType.FOR_TIME || s.step == 0) return false
        val n = s.step - 1
        holdSwitchSaid = false
        _state.value = s.copy(step = n, stepStartMs = s.phaseElapsedMs)
        s.forTimeSteps.getOrNull(n)?.let { speak(Spoken(ForTime.announce(it, phrases))) }
        return true
    }

    /** Prononce les annonces des secondes écoulées depuis le début de la phase. */
    private fun announce() {
        val s = _state.value
        val phase = s.phase ?: return
        val elapsed = ((phase.durationSec * 1000L - s.remainingMs) / 1000).toInt()
        val script = scripts.getOrNull(s.index) ?: return
        while (spokenUpTo < elapsed) {
            spokenUpTo++
            script[spokenUpTo]?.forEach(speak)
        }
    }

    private fun goTo(index: Int, from: State = _state.value, quiet: Boolean = false) {
        if (index >= from.phases.size) {
            finish(from, completed = true)
            return
        }
        val target = index.coerceAtLeast(0)
        _state.value = from.copy(index = target, remainingMs = from.phases[target].durationSec * 1000L, step = 0, stepStartMs = 0, resumeMs = 0)
        spokenUpTo = -1
        lastBeep = -1
        lastTempo = -1
        holdSwitchSaid = false
        val type = from.phases[target].type
        if (!quiet) signal(if (type == PhaseType.EFFORT || type == PhaseType.AMRAP || type == PhaseType.FOR_TIME) Signal.EFFORT_START else Signal.PHASE_START)
        announce()
    }

    /**
     * Pause ou reprise. La reprise passe par « Resume, Get ready, Go » (3 s) avant que le chrono reparte ; un appui
     * pendant cette annonce remet en pause.
     */
    fun togglePause() {
        val s = _state.value
        if (!s.running) return
        when {
            s.paused -> {
                silence()
                val p = s.phase
                // Après une longue pause, l'exercice repart de son début (annonces comprises) plutôt que du temps restant.
                val restart = p != null && clock() - pausedAt >= LONG_PAUSE_MS &&
                    (p.type == PhaseType.EFFORT || p.type == PhaseType.WARMUP || p.type == PhaseType.COOLDOWN) &&
                    s.remainingMs < p.durationSec * 1000L
                if (restart) {
                    spokenUpTo = -1
                    lastBeep = -1
                    holdSwitchSaid = false
                }
                resumeRestart = restart
                _state.value = s.copy(paused = false, resumeMs = RESUME_MS,
                    remainingMs = if (restart) p!!.durationSec * 1000L else s.remainingMs)
                speak(Spoken(phrases.resume))
                signal(Signal.COUNTDOWN)
            }
            else -> {
                pausedAt = clock()
                _state.value = s.copy(paused = true, resumeMs = 0)
            }
        }
    }

    /** Met en pause (appel entrant) ; sans effet si la séance est déjà en pause. */
    fun pause() {
        val s = _state.value
        if (s.running && !s.paused) {
            silence()
            pausedAt = clock()
            _state.value = s.copy(paused = true, resumeMs = 0)
        }
    }

    fun skip() {
        val s = _state.value
        if (!s.running) return
        // Passage rapide : les annonces des phases quittées ne s'empilent pas, seule la nouvelle est dite.
        silence()
        val p = s.phase
        // For Time passé : noté comme un plafond, avec les étapes faites.
        if (p?.type == PhaseType.FOR_TIME) goTo(s.index + 1, s.copy(forTimes = s.forTimes + (p.block to -s.step)))
        else goTo(s.index + 1)
    }

    /** Revient au début de la phase, ou à la précédente si elle vient de commencer. */
    fun back() {
        val s = _state.value
        if (!s.running) return
        val phase = s.phase ?: return
        silence()
        if (stepBack(s)) return
        val elapsedMs = phase.durationSec * 1000L - s.remainingMs
        goTo(if (elapsedMs > 2000 || s.index == 0) s.index else s.index - 1)
    }

    /** AMRAP : ajoute (ou retire) un tour au bloc en cours. */
    fun addRound(delta: Int) {
        val s = _state.value
        val p = s.phase ?: return
        if (!s.running || p.type != PhaseType.AMRAP) return
        val n = ((s.rounds[p.block] ?: 0) + delta).coerceAtLeast(0)
        _state.value = s.copy(rounds = s.rounds + (p.block to n))
    }

    /** Retour au calme proposé : « Passer » termine la séance, comptée comme complète. */
    fun skipCooldown() {
        val s = _state.value
        if (s.running && s.phase?.section == Section.COOLDOWN) {
            silence()
            finish(s, completed = true)
        }
    }

    /**
     * Bouton « Changer » : la séance continue avec [plan], où un exercice a été remplacé. La phase en cours et le
     * temps restant sont gardés ; le nouvel exercice est annoncé.
     */
    fun replacePlan(plan: WorkoutPlan, replaced: Exercise) {
        val s = _state.value
        if (!s.running) return
        val phases = Timeline.build(plan)
        if (phases.size != s.phases.size) return
        scripts = phases.indices.map { Timeline.lines(phases, it, phrases) }
        _state.value = s.copy(plan = plan, phases = phases)
        val p = phases[s.index]
        val text = if (p.type == PhaseType.EFFORT) phrases.go(replaced.name) else phrases.next(replaced.name)
        silence()
        speak(Spoken(text))
    }

    fun stop() {
        val s = _state.value
        if (s.running) {
            silence()
            // Un effort arrêté après sa moitié compte comme réalisé.
            val p = s.phase
            val half = p != null && p.exercise != null && s.remainingMs <= p.durationSec * 500L
            finish(if (half) s.withDone(p) else s, completed = false)
        }
    }

    private fun finish(s: State, completed: Boolean) {
        job?.cancel()
        job = null
        val end = s.copy(running = false, paused = false, finished = true, completed = completed, remainingMs = 0)
        _state.value = end
        if (completed) {
            signal(Signal.FINISH)
            speak(Spoken(phrases.complete))
        }
        onEnd(end)
    }

    /** Langue de la voix changée en cours de route (voix de la langue absente du téléphone : anglais). */
    fun setLanguagePhrases(p: Phrases) {
        phrases = p
        val s = _state.value
        if (s.phases.isNotEmpty()) scripts = s.phases.indices.map { Timeline.lines(s.phases, it, p) }
    }

    /** Après l'écran de fin. */
    fun reset() {
        if (!_state.value.running) _state.value = State()
    }
}
