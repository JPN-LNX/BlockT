package com.jpnlnx.ct.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jpnlnx.ct.CtApp
import com.jpnlnx.ct.R
import com.jpnlnx.ct.core.Locks
import com.jpnlnx.ct.core.Rotation
import java.util.Date
import java.text.DateFormat
import com.jpnlnx.ct.core.AppLanguage
import com.jpnlnx.ct.core.Equipment
import com.jpnlnx.ct.core.Exercise
import com.jpnlnx.ct.core.Insights
import com.jpnlnx.ct.core.StatsPeriod
import com.jpnlnx.ct.core.ExerciseImporter
import com.jpnlnx.ct.core.ExerciseInfo
import com.jpnlnx.ct.core.ImportResult
import com.jpnlnx.ct.core.Program
import com.jpnlnx.ct.core.ProgramAdvance
import com.jpnlnx.ct.core.ProgramConfig
import com.jpnlnx.ct.core.ProgramWeek
import com.jpnlnx.ct.core.SessionGenerator
import com.jpnlnx.ct.core.FormatKey
import com.jpnlnx.ct.core.SessionSettings
import com.jpnlnx.ct.core.WorkoutFormat
import com.jpnlnx.ct.core.Split
import com.jpnlnx.ct.core.Stats
import com.jpnlnx.ct.core.WorkoutPlan
import com.jpnlnx.ct.core.Zone
import com.jpnlnx.ct.data.AppPrefs
import com.jpnlnx.ct.data.AutoBackupFile
import com.jpnlnx.ct.data.DuckingMode
import com.jpnlnx.ct.data.ExerciseEntity
import com.jpnlnx.ct.data.SessionEntity
import com.jpnlnx.ct.data.ThemeMode
import com.jpnlnx.ct.data.counted
import com.jpnlnx.ct.workout.WorkoutEngine
import com.jpnlnx.ct.workout.WorkoutService
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** « Pas en ce moment » : nombre de jours où l'exercice est écarté. */
const val PAUSE_DAYS = 14

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val ctApp = app as CtApp
    private val repo = ctApp.repository
    private val prefs = ctApp.prefs
    private val generator = SessionGenerator()

    private fun str(id: Int, vararg args: Any): String = getApplication<Application>().getString(id, *args)

    /**
     * Travail sur la base : une erreur de stockage (téléphone plein, base illisible) est signalée par un message
     * au lieu de faire planter l'appli ; les autres erreurs restent des plantages.
     */
    private val backgroundErrors = CoroutineExceptionHandler { _, e -> ctApp.onBackgroundError(e) }

    private fun launchDb(block: suspend CoroutineScope.() -> Unit) = viewModelScope.launch(backgroundErrors, block = block)

    /** Liste observée dans la base, vide si la base est inaccessible (stockage plein). */
    private fun <T> Flow<T>.orOnStorageError(empty: T): Flow<T> = catch { e ->
        if (!CtApp.isStorageError(e)) throw e
        ctApp.onBackgroundError(e)
        emit(empty)
    }

    private val sessionsFlow = repo.db.sessions().observe().orOnStorageError(emptyList())

    private val _app = MutableStateFlow(prefs.snapshot())
    /** Paramètres de l'appli (voix, thème, bips, vibrations, musique, objectif). */
    val app: StateFlow<AppPrefs> = _app.asStateFlow()

    private val _languageChosen = MutableStateFlow(prefs.languageChosen)
    val languageChosen: StateFlow<Boolean> = _languageChosen.asStateFlow()

    val language: AppLanguage get() = prefs.language

    /** Descriptions intégrées du bouton Info. */
    val exerciseInfo: ExerciseInfo get() = repo.exerciseInfo

    /** Langue choisie pour les infos d'exercice, null pour suivre celle de l'appli. */
    val infoLanguageChoice: AppLanguage? get() = _app.value.infoLanguage?.let(AppLanguage::fromTag)

    /** Langue des infos d'exercice : celle choisie dans les paramètres, sinon celle de l'appli. */
    val infoLanguage: AppLanguage get() = infoLanguageChoice ?: language

    /** Texte du bouton Info : celui écrit dans la bibliothèque, sinon la description intégrée dans la langue des infos. */
    fun infoText(e: Exercise): String {
        // L'exercice d'une séance est figé au lancement : l'info modifiée depuis dans la bibliothèque est relue.
        val own = exerciseEntities.value.firstOrNull { it.id == e.id }?.info ?: e.info
        return repo.exerciseInfo.text(e.copy(info = own), infoLanguage)
    }

    fun setInfoLanguage(lang: AppLanguage?) {
        prefs.infoLanguage = lang?.tag
        _app.value = prefs.snapshot()
    }

    /** Tuto affiché après le choix de la langue, tant qu'il n'a été ni terminé ni passé. */
    private val _tutorialSeen = MutableStateFlow(prefs.tutorialSeen)
    val tutorialSeen: StateFlow<Boolean> = _tutorialSeen.asStateFlow()

    fun finishTutorial() {
        prefs.tutorialSeen = true
        _tutorialSeen.value = true
        // Premier lancement : le tuto présente déjà tout, la carte « Nouveautés » n'a pas lieu d'être.
        dismissWhatsNew()
    }

    /** Carte « Nouveautés » de l'accueil, après une mise à jour (tuto déjà vu), jusqu'à ce qu'elle soit fermée. */
    private val _whatsNew = MutableStateFlow(prefs.tutorialSeen && prefs.whatsNewSeen < WHATS_NEW)
    val whatsNew: StateFlow<Boolean> = _whatsNew.asStateFlow()

    fun dismissWhatsNew() {
        prefs.whatsNewSeen = WHATS_NEW
        _whatsNew.value = false
    }

    /** « Revoir le tuto » depuis les paramètres. */
    fun replayTutorial() {
        prefs.tutorialSeen = false
        _tutorialSeen.value = false
    }

    private val _settings = MutableStateFlow(prefs.settings)
    val settings: StateFlow<SessionSettings> = _settings.asStateFlow()

    val exerciseEntities: StateFlow<List<ExerciseEntity>> = repo.db.exercises().observe().orOnStorageError(emptyList())
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val sessions: StateFlow<List<SessionEntity>> = sessionsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val stats: StateFlow<Stats?> = combine(sessionsFlow, _app) { list, a ->
        Stats.compute(repo.summaries(list.counted()), Instant.now(), goal = a.weeklyGoal)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _period = MutableStateFlow(StatsPeriod.WEEKS_4)
    val period: StateFlow<StatsPeriod> = _period.asStateFlow()

    val insights: StateFlow<Insights?> = combine(sessionsFlow, exerciseEntities, _period) { list, lib, p ->
        Insights.compute(repo.records(list.counted()), lib.map { it.toModel() }, p, Instant.now())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setPeriod(p: StatsPeriod) {
        _period.value = p
    }

    /** « Mes exclusions » des paramètres : exercices marqués Trop dur ou Trop facile, ou écartés « Pas en ce moment ». */
    val tooHard: StateFlow<List<ExerciseEntity>> = repo.db.exercises().observeTooHard()
        .map { list -> System.currentTimeMillis().let { now -> list.filter { it.tooHard != 0 || it.pausedUntil > now } } }
        .orOnStorageError(emptyList())
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _plan = MutableStateFlow<WorkoutPlan?>(null)
    val plan: StateFlow<WorkoutPlan?> = _plan.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        // Base inaccessible (stockage plein, le plus souvent), ici ou dans l'enregistrement d'une séance : message.
        viewModelScope.launch {
            ctApp.storageError.collect { if (it) _message.value = str(R.string.msg_storage_error) }
        }
    }

    private val _importPreview = MutableStateFlow<ImportResult?>(null)
    val importPreview: StateFlow<ImportResult?> = _importPreview.asStateFlow()

    private val _voice = MutableStateFlow(VoiceSettings(prefs.voiceEnabled, prefs.voiceVolume, prefs.voiceRate, prefs.voiceName))
    val voice: StateFlow<VoiceSettings> = _voice.asStateFlow()

    data class VoiceSettings(val enabled: Boolean, val volume: Float, val rate: Float, val name: String? = null)

    fun consumeMessage() {
        _message.value = null
    }

    fun toast(text: String) {
        _message.value = text
    }

    // ── Accueil ────────────────────────────────────────────────────────────

    fun toggleEquipment(eq: Equipment) {
        val s = _settings.value
        // Movement Pattern : seul Poids du corps se coche ou se décoche, les autres matériels restent imposés.
        if (s.movementPattern) {
            if (eq == Equipment.BODYWEIGHT) updateSettings(s.copy(movementBodyweight = !s.movementBodyweight))
            return
        }
        val selected = s.selected.toMutableSet()
        if (eq in selected) {
            if (selected.size == 1) return
            selected -= eq
        } else {
            selected += eq
        }
        updateSettings(s.copy(split = Split.equal(selected)))
    }

    fun setPercent(eq: Equipment, value: Int) {
        val s = _settings.value
        updateSettings(s.copy(split = Split.adjust(s.split, eq, value)))
    }

    /** Zones du corps : au moins une reste cochée. */
    fun toggleZone(z: Zone) {
        val s = _settings.value
        val zones = s.activeZones.toMutableSet()
        if (z in zones) {
            if (zones.size == 1) return
            zones -= z
        } else zones += z
        updateSettings(s.copy(zones = zones))
    }

    private val _dayPresets = MutableStateFlow(prefs.dayPresets)
    /** Préférences par jour (1 = lundi … 7 = dimanche). */
    val dayPresets: StateFlow<Map<Int, SessionSettings>> = _dayPresets.asStateFlow()

    private val _dayMode = MutableStateFlow<Int?>(prefs.dayMode)
    /** Bouton choisi : 0 = Libre, 1 à 7 = lundi à dimanche. */
    val dayMode: StateFlow<Int?> = _dayMode.asStateFlow()

    /**
     * Bouton du jour : choisit ce jour et charge ses préférences sur l'accueil (vrai s'il en a). En quittant Libre,
     * les réglages de la séance libre sont mis de côté pour que Libre les retrouve.
     */
    fun loadDay(day: Int): Boolean {
        if (_dayMode.value == 0) prefs.freeSettings = _settings.value
        setDayMode(day)
        val s = _dayPresets.value[day] ?: return false
        updateSettings(s)
        return true
    }

    /** Bouton Libre : reprend les réglages de la séance libre, qui ne s'enregistrent pour aucun jour. */
    fun selectFree() {
        if (_dayMode.value == 0) return
        setDayMode(0)
        prefs.freeSettings?.let { updateSettings(it) }
    }

    private fun setDayMode(mode: Int) {
        _dayMode.value = mode
        prefs.dayMode = mode
    }

    private val _openSections = MutableStateFlow(prefs.openSections)
    /** Parties de l'accueil ouvertes (les autres montrent un résumé). */
    val openSections: StateFlow<Set<String>> = _openSections.asStateFlow()

    fun toggleSection(key: String) {
        val v = _openSections.value.let { if (key in it) it - key else it + key }
        _openSections.value = v
        prefs.openSections = v
    }

    /** Enregistre les réglages actuels de l'accueil comme préférences du jour. */
    fun saveDay(day: Int) {
        setDayPresets(_dayPresets.value + (day to _settings.value))
    }

    /** Copie les préférences enregistrées de [from] vers les jours [to] (celles qu'ils avaient sont remplacées). */
    fun copyDay(from: Int, to: Set<Int>) {
        val source = _dayPresets.value[from] ?: return
        setDayPresets(_dayPresets.value + (to - from).associateWith { source })
    }

    fun deleteDay(day: Int) {
        setDayPresets(_dayPresets.value - day)
    }

    private fun setDayPresets(map: Map<Int, SessionSettings>) {
        prefs.dayPresets = map
        _dayPresets.value = map
        _app.value = prefs.snapshot()
    }

    // ── Programme (cycle de semaines, progression des niveaux, deload) ─────

    private val _program = MutableStateFlow(prefs.program)
    val program: StateFlow<ProgramConfig> = _program.asStateFlow()

    private val _today = MutableStateFlow(LocalDate.now())

    /** Date du jour relue (retour sur l'accueil) : la semaine du programme change le lundi. */
    fun refreshToday() {
        _today.value = LocalDate.now()
    }

    /** Séances prévues par semaine : les jours enregistrés, à défaut l'objectif hebdomadaire. */
    private fun plannedPerWeek(): Int = _dayPresets.value.size.takeIf { it > 0 } ?: _app.value.weeklyGoal

    /** Semaine en cours du programme, null s'il est désactivé. */
    val programWeek: StateFlow<ProgramWeek?> = combine(_program, sessionsFlow, _today, _dayPresets, _app) { c, list, today, _, _ ->
        Program.week(c, today, sessionDays(list), plannedPerWeek())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Program.week(prefs.program, LocalDate.now()))

    private fun sessionDays(list: List<SessionEntity>): List<Long> = list.counted()
        .map { Instant.ofEpochMilli(it.startedAt).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay() }

    /** Réglages de la séance pour la semaine du programme (deload : plus court, sans bloc force). */
    fun effective(s: SessionSettings): SessionSettings = Program.apply(s, programWeek.value)

    private fun setProgram(c: ProgramConfig) {
        prefs.program = c
        _program.value = c
        _app.value = prefs.snapshot()
    }

    /** Lundi de la semaine 1 tel que la semaine [week] soit celle en cours. */
    private fun startFor(week: Int): Long = Program.monday(LocalDate.now()).minusWeeks((week - 1).toLong()).toEpochDay()

    /** Active le programme (semaine 1 cette semaine) ou le désactive. */
    fun setProgramEnabled(on: Boolean) {
        val c = _program.value
        setProgram(if (on) Program.start(c, LocalDate.now()).copy(enabled = true) else c.copy(enabled = false))
    }

    /** Durée du cycle (4 à 6 semaines) : la semaine en cours est gardée si elle existe encore. */
    fun setProgramWeeks(n: Int) {
        val c = _program.value
        val w = (programWeek.value?.week ?: 1).coerceAtMost(n)
        setProgram(c.copy(weeks = n, startDay = startFor(w), manualWeek = w))
    }

    /** Mode d'avancement ; la semaine en cours reste la même. */
    fun setProgramAdvance(a: ProgramAdvance) {
        val w = programWeek.value?.week ?: 1
        setProgram(_program.value.copy(advance = a, startDay = startFor(w), manualWeek = w))
    }

    /** Progression des niveaux (facultative) : désactivée, le cycle garde seulement sa semaine de deload. */
    fun setProgramProgression(on: Boolean) {
        setProgram(_program.value.copy(progression = on))
    }

    /** Séances prévues par semaine, pour la bande de l'accueil. */
    fun plannedSessions(): Int = plannedPerWeek()

    /** Recommence le cycle à la semaine 1, cette semaine. */
    fun restartProgram() {
        setProgram(Program.start(_program.value, LocalDate.now()))
    }

    /** Mode « à la main » : semaine suivante (après la dernière, le cycle recommence). */
    fun nextProgramWeek() {
        val c = _program.value
        setProgram(c.copy(manualWeek = c.manualWeek.coerceIn(1, c.cycleWeeks) % c.cycleWeeks + 1))
    }

    fun updateSettings(settings: SessionSettings) {
        // Movement Pattern coché : matériel, zones, bloc force, niveaux, choix, effort et transition restent imposés.
        val s = settings.withMovementPatternLocks()
        _settings.value = s
        prefs.settings = s
    }

    /**
     * Puce de format (Movement Pattern compris) : les réglages de temps du format quitté sont mémorisés, ceux du
     * format choisi repris (ses réglages de base la première fois).
     */
    fun selectFormat(key: FormatKey) {
        updateSettings(_settings.value.withFormatKey(key))
    }

    /** Bouton « Réglages de base » du format en cours. */
    fun resetFormatTiming() {
        updateSettings(_settings.value.withBaseTiming())
    }

    // ── Bilan de l'attribution automatique des schémas (après la mise à jour de la base) ──

    /** Bilan à montrer une fois : attribution des schémas, ou nettoyage de la bibliothèque ([cleanup]). */
    data class LibraryReport(val text: String, val cleanup: Boolean)

    private val _patternReport = MutableStateFlow<LibraryReport?>(null)
    val patternReport: StateFlow<LibraryReport?> = _patternReport.asStateFlow()

    private fun pendingReport(): LibraryReport? =
        repo.pendingPatternReport()?.let { LibraryReport(it, cleanup = false) }
            ?: repo.pendingCleanupReport()?.let { LibraryReport(it, cleanup = true) }

    fun loadPatternReport() {
        launchDb {
            repo.seedIfEmpty()
            _patternReport.value = pendingReport()
        }
    }

    fun dismissPatternReport() {
        if (_patternReport.value?.cleanup == true) repo.clearCleanupReport() else repo.clearPatternReport()
        _patternReport.value = pendingReport()
    }

    fun generate(onReady: () -> Unit = {}) {
        _locks.value = Locks()
        launchDb {
            repo.seedIfEmpty()
            val all = repo.allExercises()
            val settings = effective(_settings.value)
            _plan.value = generator.generate(all, settings, repo.rotation(settings.formatKey))
            onReady()
        }
    }

    // ── Aperçu : exercices verrouillés, « Refaire ce bloc » ────────────────

    private val _locks = MutableStateFlow(Locks())
    /** Places verrouillées (cadenas) de l'aperçu, gardées par Régénérer et « Refaire ce bloc ». */
    val locks: StateFlow<Locks> = _locks.asStateFlow()

    fun toggleLockForce(i: Int) = _locks.update { it.copy(force = it.force.toggle(i)) }
    fun toggleLockBlock(block: Int, position: Int) = _locks.update { it.copy(blocks = it.blocks.toggle(block to position)) }
    fun toggleLockFinisher() = _locks.update { it.copy(finisher = !it.finisher) }
    private fun <T> Set<T>.toggle(x: T): Set<T> = if (x in this) this - x else this + x

    /** Régénérer depuis l'aperçu : nouvelle séance, les exercices verrouillés gardés à leur place. */
    fun regenerate() {
        val old = _plan.value
        val locks = _locks.value
        launchDb {
            val all = repo.allExercises()
            val settings = effective(_settings.value)
            val rotation = repo.rotation(settings.formatKey)
            val fresh = generator.generate(all, settings, rotation)
            _plan.value = if (old == null) fresh else generator.keepLocked(fresh, old, locks, all, rotation)
        }
    }

    /** « Refaire ce bloc » : les exercices non verrouillés du bloc sont changés. */
    fun regenerateBlock(block: Int) {
        val p = _plan.value ?: return
        val keep = _locks.value.blocks.filter { it.first == block }.map { it.second }.toSet()
        launchDb { _plan.value = generator.regenerateBlock(p, block, keep, repo.allExercises(), repo.rotation(p.settings.formatKey)) }
    }

    fun regenerateForce() {
        val p = _plan.value ?: return
        val keep = _locks.value.force
        launchDb { _plan.value = generator.regenerateForce(p, keep, repo.allExercises(), repo.rotation(p.settings.formatKey)) }
    }

    fun swapFinisher() {
        val p = _plan.value ?: return
        launchDb {
            val replaced = generator.swapFinisher(p, repo.allExercises(), repo.rotation(p.settings.formatKey))
            if (replaced == null) _message.value = str(R.string.msg_no_swap) else _plan.value = replaced
        }
    }

    // ── Aperçu ─────────────────────────────────────────────────────────────

    fun swap(block: Int, position: Int) {
        val p = _plan.value ?: return
        launchDb {
            val replaced = generator.swap(p, block, position, repo.allExercises(), repo.rotation(p.settings.formatKey))
            if (replaced == null) _message.value = str(R.string.msg_no_swap)
            else _plan.value = replaced
        }
    }

    fun swapForce(index: Int) {
        val p = _plan.value ?: return
        launchDb {
            val replaced = generator.swapForce(p, index, repo.allExercises(), repo.rotation(p.settings.formatKey))
            if (replaced == null) _message.value = str(R.string.msg_no_swap_force)
            else _plan.value = replaced
        }
    }

    /** Relance une séance de l'historique, à l'identique. */
    fun loadPlan(plan: WorkoutPlan) {
        _locks.value = Locks()
        _plan.value = plan
    }

    fun start() {
        val p = _plan.value ?: return
        WorkoutEngine.pendingPlan = p
        WorkoutService.send(getApplication(), WorkoutService.ACTION_START)
    }

    // ── Séance en cours ────────────────────────────────────────────────────

    /**
     * Bouton « Changer » pendant la séance : remplace l'exercice qui commence (ou qui suit pendant une transition)
     * par un autre de la même zone et du même niveau, avec un matériel coché.
     */
    fun swapDuringSession(target: Exercise? = null) = changeDuringSession(R.string.msg_no_swap, target) { plan, place, library, rotation ->
        generator.swapAt(plan, place, library, rotation)
    }

    /** « Pas le matériel sous la main » : l'exercice visé est remplacé par un exercice au poids du corps. */
    fun bodyweightDuringSession(target: Exercise? = null) = changeDuringSession(R.string.msg_no_bodyweight, target) { plan, place, library, rotation ->
        generator.bodyweightAt(plan, place, library, rotation)
    }

    /** « Pas en ce moment » : l'exercice visé est écarté deux semaines, puis changé. */
    fun pauseDuringSession(chosen: Exercise? = null) {
        val target = chosen ?: WorkoutEngine.state.value.swapTarget ?: return
        launchDb {
            pauseExercise(target)
            changeDuringSession(R.string.msg_no_swap, target) { plan, place, library, rotation -> generator.swapAt(plan, place, library, rotation) }
        }
    }

    private suspend fun pauseExercise(e: Exercise) {
        val until = System.currentTimeMillis() + PAUSE_DAYS * 86_400_000L
        repo.db.exercises().setPausedUntil(e.id, until)
        _message.value = str(R.string.msg_paused_exercise, e.name, DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(until)))
    }

    /** Fiche de l'exercice : « Pas en ce moment » annulé, l'exercice revient au tirage. */
    fun resumeExercise(id: Long) {
        launchDb { repo.db.exercises().setPausedUntil(id, 0) }
    }

    /**
     * Changement de l'exercice visé pendant la séance (celui en cours, ou le suivant pendant une transition) ; la séance
     * a pu avancer pendant le calcul : on ne remplace que si l'exercice visé est toujours le même.
     */
    private fun changeDuringSession(
        failMessage: Int,
        chosen: Exercise?,
        change: (WorkoutPlan, SessionGenerator.Place, List<Exercise>, Rotation) -> WorkoutPlan?,
    ) {
        val st = WorkoutEngine.state.value
        val plan = st.plan ?: return
        val target = chosen ?: st.swapTarget ?: return
        val place = generator.placeOf(plan, target) ?: return
        launchDb {
            val replaced = change(plan, place, repo.allExercises(), repo.rotation(plan.settings.formatKey))
            if (replaced == null) {
                _message.value = str(failMessage)
                return@launchDb
            }
            val now = WorkoutEngine.state.value.phase
            if (now?.exercise?.id != target.id && now?.next?.id != target.id) return@launchDb
            WorkoutEngine.replacePlan(replaced, generator.at(replaced, place)!!.exercise)
        }
    }

    // ── Aperçu : « Pas le matériel », « Pas en ce moment » ─────────────────

    fun bodyweightInPreview(place: SessionGenerator.Place) {
        val p = _plan.value ?: return
        launchDb {
            val replaced = generator.bodyweightAt(p, place, repo.allExercises(), repo.rotation(p.settings.formatKey))
            if (replaced == null) _message.value = str(R.string.msg_no_bodyweight) else _plan.value = replaced
        }
    }

    fun pauseInPreview(place: SessionGenerator.Place) {
        val p = _plan.value ?: return
        val e = generator.at(p, place)?.exercise ?: return
        launchDb {
            pauseExercise(e)
            val replaced = generator.swapAt(p, place, repo.allExercises(), repo.rotation(p.settings.formatKey))
            if (replaced != null) _plan.value = replaced
        }
    }

    /** Bouton « Trop dur » : premier appui, tiré moins souvent ; second appui, exclu. */
    fun markTooHard(e: Exercise) = markDifficulty(e, Exercise::afterTooHard)

    /** Bouton « Trop facile » : premier appui, tiré moins souvent ; second appui, exclu. */
    fun markTooEasy(e: Exercise) = markDifficulty(e, Exercise::afterTooEasy)

    private fun markDifficulty(e: Exercise, next: (Int) -> Int) {
        launchDb {
            val current = repo.db.exercises().all().firstOrNull { it.id == e.id }?.tooHard ?: 0
            val value = next(current)
            repo.setTooHard(e.id, value)
            val excluded = e.copy(tooHard = value).markedExcluded
            _message.value = str(if (excluded) R.string.msg_too_hard_excluded else R.string.msg_too_hard_less, e.name)
        }
    }

    /** « Mes exclusions » > Rétablir : l'exercice revient au tirage normal (marque et « Pas en ce moment » effacées). */
    fun resetTooHard(id: Long) {
        launchDb {
            repo.setTooHard(id, 0)
            repo.db.exercises().setPausedUntil(id, 0)
        }
    }

    /** Effort ressenti de la séance qui vient de finir (null : passé). */
    fun setRpe(rpe: Int?) {
        val startedAt = WorkoutEngine.state.value.startedAt
        if (startedAt == 0L) return
        ctApp.appScope.launch { repo.setRpe(startedAt, rpe) }
    }

    // ── Exercices ──────────────────────────────────────────────────────────

    fun saveExercise(e: ExerciseEntity) {
        launchDb { repo.db.exercises().upsert(e) }
    }

    fun toggleExerciseFavorite(id: Long) {
        launchDb { repo.db.exercises().toggleFavorite(id) }
    }

    fun deleteExercise(e: ExerciseEntity) {
        launchDb { repo.db.exercises().delete(e) }
    }

    fun previewImport(uri: Uri, fileName: String?) {
        launchDb {
            try {
                val text = repo.readText(uri)
                val names = exerciseEntities.value.map { it.name }
                _importPreview.value = ExerciseImporter.parse(text, names, fileName)
            } catch (e: Exception) {
                _message.value = str(R.string.msg_read_failed, e.message ?: "")
            }
        }
    }

    fun confirmImport() {
        val r = _importPreview.value ?: return
        _importPreview.value = null
        launchDb {
            repo.db.exercises().insertAll(r.exercises.map { ExerciseEntity.from(it.copy(id = 0)) })
            _message.value = str(R.string.msg_imported, r.exercises.size)
        }
    }

    fun cancelImport() {
        _importPreview.value = null
    }

    fun gaps(r: ImportResult): List<String> = r.gaps(exerciseEntities.value.map(ExerciseEntity::toModel))

    // ── Paramètres ─────────────────────────────────────────────────────────

    fun setVoice(v: VoiceSettings) {
        _voice.value = v
        prefs.voiceEnabled = v.enabled
        prefs.voiceVolume = v.volume
        prefs.voiceRate = v.rate
        prefs.voiceName = v.name
        _app.value = prefs.snapshot()
    }

    fun setTheme(mode: ThemeMode) {
        prefs.theme = mode
        _app.value = prefs.snapshot()
    }

    /** Sauvegarde automatique hebdomadaire : activée, date et emplacement de la dernière. */
    data class WeeklyBackupState(
        val enabled: Boolean,
        val last: Long?,
        val place: String?,
        /** Dossier choisi (nom lisible), null pour Téléchargements/PrepareYourself. */
        val folder: String? = null,
    )

    private fun weeklyBackupState() = WeeklyBackupState(
        prefs.weeklyBackup, prefs.lastWeeklyBackup, prefs.lastWeeklyBackupPlace,
        prefs.backupFolder?.let { runCatching { repo.folderLabel(Uri.parse(it)) }.getOrNull() },
    )

    /** Sauvegardes hebdomadaires trouvées sur le téléphone, les plus récentes d'abord (restauration en un appui). */
    private val _autoBackups = MutableStateFlow<List<AutoBackupFile>>(emptyList())
    val autoBackups: StateFlow<List<AutoBackupFile>> = _autoBackups.asStateFlow()

    /**
     * Dossier de la sauvegarde hebdomadaire choisi avec le sélecteur d'Android (null : Téléchargements/PrepareYourself). La
     * permission d'écrire y est gardée ; une copie y est faite tout de suite.
     */
    fun setBackupFolder(tree: Uri?) {
        val resolver = getApplication<Application>().contentResolver
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        prefs.backupFolder?.let { old -> runCatching { resolver.releasePersistableUriPermission(Uri.parse(old), flags) } }
        if (tree != null) runCatching { resolver.takePersistableUriPermission(tree, flags) }
        prefs.backupFolder = tree?.toString()
        // Nouvelle copie dans le nouvel emplacement.
        prefs.lastWeeklyBackup = null
        refreshWeeklyBackup()
        launchDb {
            repo.weeklyBackupIfDue()
            refreshWeeklyBackup()
        }
    }

    /** Export de l'historique en CSV dans le fichier choisi. */
    fun exportCsv(uri: Uri) {
        launchDb {
            _message.value = try {
                val n = repo.exportCsv(uri) { plan ->
                    if (plan.movementPattern) str(R.string.format_movement_pattern) else str(formatRes(plan.format))
                }
                str(R.string.msg_csv_exported, n)
            } catch (e: Exception) {
                str(R.string.msg_export_failed, e.message ?: "")
            }
        }
    }

    fun csvFileName(): String = repo.backupFileName().removeSuffix(".json") + "-historique.csv"

    private val _weeklyBackup = MutableStateFlow(weeklyBackupState())
    val weeklyBackup: StateFlow<WeeklyBackupState> = _weeklyBackup.asStateFlow()

    /** Relit l'état (une sauvegarde a pu être écrite au lancement ou après une séance). */
    fun refreshWeeklyBackup() {
        _weeklyBackup.value = weeklyBackupState()
        viewModelScope.launch { _autoBackups.value = runCatching { repo.weeklyBackups() }.getOrDefault(emptyList()) }
    }

    fun setWeeklyBackup(on: Boolean) {
        prefs.weeklyBackup = on
        refreshWeeklyBackup()
        if (on) launchDb {
            repo.weeklyBackupIfDue()
            refreshWeeklyBackup()
        }
    }

    fun setBeeps(on: Boolean) {
        prefs.beeps = on
        _app.value = prefs.snapshot()
    }

    fun setVibrations(on: Boolean) {
        prefs.vibrations = on
        _app.value = prefs.snapshot()
    }

    fun setBigDisplay(on: Boolean) {
        prefs.bigDisplay = on
        _app.value = prefs.snapshot()
    }

    fun setForceTempo(on: Boolean) {
        prefs.forceTempo = on
        com.jpnlnx.ct.workout.WorkoutEngine.tempo = on
        _app.value = prefs.snapshot()
    }

    fun setDucking(mode: DuckingMode) {
        prefs.ducking = mode
        _app.value = prefs.snapshot()
    }

    fun setWeeklyGoal(goal: Int) {
        prefs.weeklyGoal = goal
        _app.value = prefs.snapshot()
    }

    /** Langue choisie au premier lancement ou dans les paramètres ; l'écran est recréé dans la nouvelle langue. */
    fun setLanguage(language: AppLanguage) {
        prefs.voiceName = null
        prefs.setLanguage(language)
        _voice.value = _voice.value.copy(name = null)
        _app.value = prefs.snapshot()
        _languageChosen.value = true
    }

    fun backupFileName(): String = repo.backupFileName()

    /** Exporte toutes les données dans le fichier choisi (exercices, historique, favoris, réglages, paramètres). */
    fun exportBackup(uri: Uri) {
        launchDb {
            _message.value = try {
                val b = repo.exportBackup(uri, _settings.value, prefs.snapshot())
                str(R.string.msg_exported, b.exercises.size, b.sessions.size)
            } catch (e: Exception) {
                str(R.string.msg_export_failed, e.message ?: "")
            }
        }
    }

    fun importBackup(uri: Uri) {
        launchDb {
            _message.value = try {
                val b = repo.importBackup(uri)
                b.settings?.let { updateSettings(it.withCurrentForceDefaults()) }
                b.prefs?.let { p ->
                    prefs.restore(p)
                    // Langue d'abord : avant Android 13, l'écran se recrée en la voyant changer dans _app.
                    p.language?.let { tag -> if (AppLanguage.fromTag(tag) != prefs.language) prefs.setLanguage(AppLanguage.fromTag(tag)) }
                    _voice.value = VoiceSettings(p.voiceEnabled, p.voiceVolume, p.voiceRate, p.voiceName)
                    _app.value = prefs.snapshot()
                    _dayPresets.value = prefs.dayPresets
                    _program.value = prefs.program
                }
                str(R.string.msg_restored, b.exercises.size, b.sessions.size)
            } catch (e: Exception) {
                str(R.string.msg_restore_failed, e.message ?: "")
            }
        }
    }

    fun planName(plan: WorkoutPlan): String {
        val app = getApplication<Application>()
        return app.getString(formatRes(plan.format)) + " · " +
            plan.settings.selected.joinToString(" · ") { app.getString(equipmentRes(it)) } + " · " +
            app.getString(R.string.dur_min, plan.settings.totalMinutes) +
            (plan.settings.program?.let { w -> " · S${w.week}/${w.weeks}" + if (w.deload) " Deload" else "" } ?: "")
    }
}

/** Numéro de la carte « Nouveautés » en cours (1 : version 1.3) ; à augmenter avec un nouveau texte whats_new_body. */
const val WHATS_NEW = 1
