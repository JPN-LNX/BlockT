package com.jpnlnx.ct.workout

import android.os.SystemClock
import com.jpnlnx.ct.core.DoneExercise
import com.jpnlnx.ct.core.Pattern
import com.jpnlnx.ct.core.Exercise
import com.jpnlnx.ct.core.Phase
import com.jpnlnx.ct.core.PhaseType
import com.jpnlnx.ct.core.Phrases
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
    ) {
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
    }

    /** Signal sonore ou vibration. */
    enum class Signal { COUNTDOWN, PHASE_START, EFFORT_START, EFFORT_END, FINISH }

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

    private var job: Job? = null
    private var scripts: List<Map<Int, List<Spoken>>> = emptyList()
    private var spokenUpTo = -1
    private var lastBeep = -1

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
        job = scope.launch {
            var last = SystemClock.elapsedRealtime()
            while (isActive) {
                delay(100)
                val now = SystemClock.elapsedRealtime()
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
        val remaining = s.remainingMs - dt
        if (remaining <= 0) {
            val p = s.phase
            if (p?.type == PhaseType.EFFORT || p?.type == PhaseType.AMRAP) signal(Signal.EFFORT_END)
            goTo(s.index + 1, s.copy(activeMs = s.activeMs + dt).withDone(p))
        } else {
            _state.value = s.copy(remainingMs = remaining, activeMs = s.activeMs + dt)
            announce()
            val sec = ((remaining + 999) / 1000).toInt()
            val p = s.phase
            if (sec in 1..3 && sec != lastBeep && p != null && p.durationSec > 4 && p.type != PhaseType.COOLDOWN) {
                lastBeep = sec
                signal(Signal.COUNTDOWN)
            }
        }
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

    private fun goTo(index: Int, from: State = _state.value) {
        if (index >= from.phases.size) {
            finish(from, completed = true)
            return
        }
        val target = index.coerceAtLeast(0)
        _state.value = from.copy(index = target, remainingMs = from.phases[target].durationSec * 1000L)
        spokenUpTo = -1
        lastBeep = -1
        val type = from.phases[target].type
        signal(if (type == PhaseType.EFFORT || type == PhaseType.AMRAP) Signal.EFFORT_START else Signal.PHASE_START)
        announce()
    }

    fun togglePause() {
        val s = _state.value
        if (s.running) _state.value = s.copy(paused = !s.paused)
    }

    fun skip() {
        val s = _state.value
        if (!s.running) return
        // Passage rapide : les annonces des phases quittées ne s'empilent pas, seule la nouvelle est dite.
        silence()
        goTo(s.index + 1)
    }

    /** Revient au début de la phase, ou à la précédente si elle vient de commencer. */
    fun back() {
        val s = _state.value
        if (!s.running) return
        val phase = s.phase ?: return
        val elapsedMs = phase.durationSec * 1000L - s.remainingMs
        silence()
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
