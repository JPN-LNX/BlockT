package com.jpnlnx.ct.workout

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.jpnlnx.ct.data.LanguageCompat
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.jpnlnx.ct.CtApp
import com.jpnlnx.ct.R
import com.jpnlnx.ct.core.AppLanguage
import com.jpnlnx.ct.core.Phrases
import com.jpnlnx.ct.core.RunningSession
import com.jpnlnx.ct.core.Spoken
import com.jpnlnx.ct.data.DuckingMode
import com.jpnlnx.ct.ui.MainActivity
import com.jpnlnx.ct.ui.phaseLabel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Service au premier plan : garde le chrono et la voix actifs écran éteint, avec une notification proposant
 * Pause et Passer. La voix parle la langue de l'appli (conseils techniques en anglais) et baisse la musique
 * pendant qu'elle parle ; bips des 3 dernières secondes et vibrations, chacun en option.
 */
class WorkoutService : Service(), TextToSpeech.OnInitListener {

    companion object {
        const val ACTION_START = "com.jpnlnx.ct.START"
        const val ACTION_PAUSE = "com.jpnlnx.ct.PAUSE"
        const val ACTION_SKIP = "com.jpnlnx.ct.SKIP"
        const val ACTION_STOP = "com.jpnlnx.ct.STOP"
        const val ACTION_SKIP_COOLDOWN = "com.jpnlnx.ct.SKIP_COOLDOWN"

        fun localeOf(language: AppLanguage): Locale = when (language) {
            AppLanguage.EN -> Locale.US
            AppLanguage.FR -> Locale.FRANCE
            AppLanguage.ES -> Locale("es", "ES")
            AppLanguage.ZH -> Locale.SIMPLIFIED_CHINESE
            AppLanguage.HI -> Locale("hi", "IN")
            AppLanguage.AR -> Locale("ar")
        }
        /** Étiquette du journal de la voix (adb logcat -s PYVoice). */
        const val VOICE_LOG = "PYVoice"
        /** Une phrase en attente depuis plus longtemps est dépassée. */
        private const val STALE_MS = 1500L
        private const val CHANNEL = "workout"
        private const val NOTIF_ID = 1

        /** Reprise d'une séance mise de côté (appli tuée en pleine séance). */
        const val ACTION_RESTORE = "com.jpnlnx.ct.RESTORE"

        fun send(context: Context, action: String) {
            val intent = Intent(context, WorkoutService::class.java).setAction(action)
            if (action == ACTION_START || action == ACTION_RESTORE) context.startForegroundService(intent) else context.startService(intent)
        }

        /** Fichier de la séance en cours, réécrit pendant qu'elle tourne et effacé à la fin. */
        fun savedFile(context: Context) = java.io.File(context.filesDir, "running-session.json")

        fun loadSaved(context: Context): RunningSession? =
            savedFile(context).takeIf { it.exists() }?.let { f -> runCatching { RunningSession.decode(f.readText()) }.getOrNull() }

        /**
         * À l'ouverture de l'appli : une séance coupée net (appli tuée) est reprise là où elle en était, en pause.
         * Trop ancienne, elle est enregistrée comme interrompue.
         */
        fun resumeIfInterrupted(context: Context) {
            if (WorkoutEngine.state.value.running || !savedFile(context).exists()) return
            val saved = loadSaved(context)
            if (saved == null) { savedFile(context).delete(); return }
            if (System.currentTimeMillis() - saved.savedAt > RunningSession.MAX_AGE_MS) {
                val app = context.applicationContext as CtApp
                savedFile(context).delete()
                app.appScope.launch { saveInterrupted(app, saved) }
                return
            }
            runCatching { send(context, ACTION_RESTORE) }
        }

        private suspend fun saveInterrupted(app: CtApp, s: RunningSession) {
            app.repository.saveSession(
                plan = s.plan, startedAt = s.startedAt, endedAt = s.savedAt, activeSec = (s.activeMs / 1000).toInt(), completed = false,
                done = s.done, rounds = s.rounds.toSortedMap().values.toList(), forTimes = s.forTimes.toSortedMap().values.toList(),
            )
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    /** Phrases demandées avant que la synthèse vocale soit prête, avec l'heure de la demande. */
    private val pending = mutableListOf<Pair<Spoken, Long>>()
    private var utterance = 0
    /** Phrases envoyées à la synthèse vocale et pas encore commencées, avec l'heure de l'envoi. */
    private val unstarted = mutableMapOf<String, Long>()
    /** Les phrases numérotées en dessous ont été coupées par [silence] : leurs fins tardives sont ignorées. */
    private var silencedBefore = 0
    private val prefs by lazy { (application as CtApp).prefs }

    /** Langue de la voix ; l'anglais si la voix de la langue de l'appli n'est pas installée. */
    private var voiceLocale: Locale = Locale.US
    private var currentEnglish: Boolean? = null

    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val handler = Handler(Looper.getMainLooper())
    private var focus: AudioFocusRequest? = null
    private var speaking = 0
    private val releaseFocus = Runnable { abandonFocus() }
    private var tones: ToneGenerator? = null

    private val speechAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    /** Garde le processeur actif écran éteint, pour que le chrono et la voix restent à l'heure. */
    private var wakeLock: PowerManager.WakeLock? = null

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PrepareYourself:workout")
            .apply { acquire(4 * 60 * 60 * 1000L) }
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /** Notification dans la langue choisie, avant Android 13. */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageCompat.wrap(newBase))
    }

    /** Vibreur du téléphone : VibratorManager à partir d'Android 12, Vibrator avant. */
    private fun vibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) getSystemService(VibratorManager::class.java)?.defaultVibrator
        else getSystemService(Vibrator::class.java)

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW)
        )
        WorkoutEngine.phrases = Phrases.of(prefs.language)
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        val t = tts ?: return
        if (status != TextToSpeech.SUCCESS) return
        t.setAudioAttributes(speechAttributes)
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                Log.i(VOICE_LOG, "start $utteranceId")
                handler.post { unstarted.remove(utteranceId) }
            }
            override fun onDone(utteranceId: String?) {
                Log.i(VOICE_LOG, "done $utteranceId")
                handler.post { unstarted.remove(utteranceId) }
                if (utteranceId?.startsWith("ct-") != true) return
                handler.post { if (!isSilenced(utteranceId)) utteranceEnded() }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                handler.post { unstarted.remove(utteranceId) }
                if (utteranceId?.startsWith("ct-") != true) return
                handler.post { if (!isSilenced(utteranceId)) utteranceEnded() }
            }
        })
        val language = prefs.language
        val wanted = localeOf(language)
        val ok = t.isLanguageAvailable(wanted) >= TextToSpeech.LANG_AVAILABLE
        voiceLocale = if (ok) wanted else Locale.US
        if (!ok && language != AppLanguage.EN) WorkoutEngine.setLanguagePhrases(Phrases.EN)
        useVoice(t, english = voiceLocale.language == "en")
        t.setSpeechRate(prefs.voiceRate)
        // Court silence joué tout de suite : le moteur charge sa voix sans attendre la première annonce.
        t.playSilentUtterance(50, TextToSpeech.QUEUE_ADD, "warmup")
        ttsReady = true
        flushPending()
    }

    /** Voix de la langue de l'appli (celle choisie si elle parle cette langue), ou voix anglaise pour un conseil. */
    private fun useVoice(t: TextToSpeech, english: Boolean) {
        if (currentEnglish == english) return
        currentEnglish = english
        val locale = if (english) Locale.US else voiceLocale
        if (t.setLanguage(locale) < TextToSpeech.LANG_AVAILABLE && english) t.setLanguage(Locale.UK)
        prefs.voiceName?.let { name ->
            t.voices?.firstOrNull { it.name == name && it.locale.language == locale.language }?.let { t.voice = it }
        }
    }

    private fun speak(line: Spoken) {
        if (!prefs.voiceEnabled) return
        val t = tts
        if (t == null || !ttsReady) {
            pending += line to android.os.SystemClock.elapsedRealtime()
            return
        }
        useVoice(t, english = line.english || voiceLocale.language == "en")
        requestFocus()
        speaking++
        val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, prefs.voiceVolume) }
        val now = android.os.SystemClock.elapsedRealtime()
        // Voix à la traîne de plus de 1,5 s (moteur encore en train de charger, phrases longues) : un chiffre du
        // compte à rebours, « Halfway » ou « Switch in 3 » dits en retard tromperaient plus qu'ils n'aident, ils
        // sont sautés ; une autre annonce (exercice, repos…) remplace les phrases en retard.
        if (unstarted.values.any { now - it > STALE_MS }) {
            val ph = WorkoutEngine.phrases
            if (line.text.length <= 2 || line.text == ph.halfway || line.text == ph.switchIn3 || line.text == ph.keepItUp) {
                Log.i(VOICE_LOG, "skip ${line.text}")
                return
            }
            silence()
        }
        val id = "ct-${utterance++}"
        unstarted[id] = now
        // Journal de la voix (phrase demandée, début et fin réels) : lu par le test des séances complètes en émulateur.
        Log.i(VOICE_LOG, "queue $id ${line.text}")
        if (t.speak(line.text, TextToSpeech.QUEUE_ADD, params, id) != TextToSpeech.SUCCESS) utteranceEnded()
    }

    /**
     * Synthèse vocale prête (quelques secondes après le départ sur un téléphone lent) : les phrases en attente
     * dont le moment est passé ne sont pas dites en rafale avec du retard. Restent les phrases récentes, précédées
     * de la dernière annonce dépassée (hors chiffres du compte à rebours), pour savoir où on en est.
     */
    private fun flushPending() {
        val now = android.os.SystemClock.elapsedRealtime()
        val fresh = pending.filter { now - it.second <= STALE_MS }.map { it.first }
        val lastStale = pending.filter { now - it.second > STALE_MS && it.first.text.length > 2 }.lastOrNull()?.first
        pending.clear()
        (listOfNotNull(lastStale) + fresh).forEach(::speak)
    }

    /** Coupe la phrase en cours et oublie celles en attente ; la musique remonte si rien ne suit. */
    private fun silence() {
        pending.clear()
        if (speaking == 0) return
        tts?.stop()
        unstarted.keys.forEach { Log.i(VOICE_LOG, "drop $it") }
        unstarted.clear()
        silencedBefore = utterance
        speaking = 0
        handler.removeCallbacks(releaseFocus)
        handler.postDelayed(releaseFocus, 400)
    }

    private fun isSilenced(id: String?): Boolean =
        (id?.removePrefix("ct-")?.toIntOrNull() ?: Int.MAX_VALUE) < silencedBefore

    // ── Musique baissée (ou en pause) pendant la voix ──────────────────────

    private fun requestFocus() {
        handler.removeCallbacks(releaseFocus)
        if (focus != null) return
        val gain = if (prefs.ducking == DuckingMode.PAUSE) AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
        else AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
        val request = AudioFocusRequest.Builder(gain)
            .setAudioAttributes(speechAttributes)
            .setOnAudioFocusChangeListener { }
            .build()
        if (audio.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) focus = request
    }

    private fun utteranceEnded() {
        speaking = (speaking - 1).coerceAtLeast(0)
        if (speaking == 0) {
            handler.removeCallbacks(releaseFocus)
            handler.postDelayed(releaseFocus, 400)
        }
    }

    private fun abandonFocus() {
        focus?.let { audio.abandonAudioFocusRequest(it) }
        focus = null
    }

    // ── Bips et vibrations ────────────────────────────────────────────────

    private fun signal(signal: WorkoutEngine.Signal) {
        // Tempo guidé du bloc force : bips brefs et discrets, joués même si les bips de fin de phase sont coupés.
        if (signal == WorkoutEngine.Signal.TEMPO_DOWN || signal == WorkoutEngine.Signal.TEMPO_UP) {
            val g = tones ?: runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 80) }.getOrNull()?.also { tones = it }
            if (signal == WorkoutEngine.Signal.TEMPO_DOWN) g?.startTone(ToneGenerator.TONE_PROP_BEEP, 60)
            else g?.startTone(ToneGenerator.TONE_PROP_BEEP2, 60)
            return
        }
        if (prefs.beeps) {
            val tone = when (signal) {
                WorkoutEngine.Signal.COUNTDOWN -> ToneGenerator.TONE_PROP_BEEP to 120
                WorkoutEngine.Signal.EFFORT_START -> ToneGenerator.TONE_PROP_BEEP2 to 400
                WorkoutEngine.Signal.FINISH -> ToneGenerator.TONE_PROP_ACK to 600
                else -> null
            }
            if (tone != null) {
                val g = tones ?: runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 80) }.getOrNull()?.also { tones = it }
                g?.startTone(tone.first, tone.second)
            }
        }
        if (prefs.vibrations) {
            val effect = when (signal) {
                WorkoutEngine.Signal.EFFORT_START -> VibrationEffect.createOneShot(400, VibrationEffect.DEFAULT_AMPLITUDE)
                WorkoutEngine.Signal.EFFORT_END -> VibrationEffect.createWaveform(longArrayOf(0, 150, 120, 150), -1)
                WorkoutEngine.Signal.FINISH -> VibrationEffect.createWaveform(longArrayOf(0, 500, 200, 500), -1)
                else -> null
            }
            if (effect != null) vibrator()?.vibrate(effect)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val plan = WorkoutEngine.pendingPlan
                goForeground()
                if (plan == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                WorkoutEngine.pendingPlan = null
                begin()
                WorkoutEngine.start(plan, scope)
            }
            // Reprise demandée à l'ouverture de l'appli, ou service relancé par Android après l'avoir tué (intent null).
            ACTION_RESTORE, null -> {
                if (WorkoutEngine.state.value.running) return START_STICKY
                val saved = loadSaved(this)
                if (saved == null || runCatching { goForeground() }.isFailure) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                begin()
                WorkoutEngine.restore(saved, scope)
            }
            ACTION_PAUSE -> WorkoutEngine.togglePause()
            ACTION_SKIP -> WorkoutEngine.skip()
            ACTION_STOP -> WorkoutEngine.stop()
            ACTION_SKIP_COOLDOWN -> WorkoutEngine.skipCooldown()
        }
        // Tant qu'une séance tourne, Android relance le service s'il le tue : la séance mise de côté est reprise.
        return if (WorkoutEngine.state.value.running) START_STICKY else START_NOT_STICKY
    }

    private fun goForeground() {
        // Type « usage spécial » déclaré à partir d'Android 14 ; avant, Android prend le type du manifeste.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification())
        }
    }

    private var watching = false
    private var noisyRegistered = false
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) WorkoutEngine.pause()
        }
    }
    private var modeListener: Any? = null

    private fun isCallMode(mode: Int) =
        mode == AudioManager.MODE_RINGTONE || mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION

    /** Branche le chrono sur la voix et les signaux, puis suit la séance : notification, mise de côté, appels. */
    private fun begin() {
        acquireWakeLock()
        WorkoutEngine.speak = ::speak
        WorkoutEngine.silence = ::silence
        WorkoutEngine.signal = ::signal
        WorkoutEngine.onEnd = ::onEnd
        WorkoutEngine.tempo = prefs.forceTempo
        if (watching) return
        watching = true
        // Casque ou enceinte Bluetooth débranché : Android prévient que le son va sortir du haut-parleur ; la séance
        // se met en pause, comme pour un appel.
        ContextCompat.registerReceiver(this, noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
        noisyRegistered = true
        scope.launch {
            WorkoutEngine.state
                .map { Triple(it.index, it.remainingSec, it.paused) }
                .distinctUntilChanged()
                .collect {
                    if (WorkoutEngine.state.value.running) {
                        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification())
                    }
                }
        }
        // Séance mise de côté toutes les 5 s, et à chaque changement de phase ou de pause.
        scope.launch {
            var last = Triple(-1, false, 0L)
            while (isActive) {
                val st = WorkoutEngine.state.value
                val key = Triple(st.index, st.paused, System.currentTimeMillis() / 5000)
                if (st.running && key != last) {
                    last = key
                    WorkoutEngine.snapshot()?.let { snap ->
                        val text = RunningSession.encode(snap)
                        withContext(Dispatchers.IO) { runCatching { writeSaved(text) } }
                    }
                }
                delay(250)
            }
        }
        // Appel entrant (sonnerie, appel téléphonique ou VoIP) : la séance se met en pause, relancée d'un appui.
        // À partir d'Android 12, Android prévient dès la sonnerie ; avant, le mode audio est relu 4 fois par seconde.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val listener = AudioManager.OnModeChangedListener { mode -> if (isCallMode(mode)) WorkoutEngine.pause() }
            audio.addOnModeChangedListener(mainExecutor, listener)
            modeListener = listener
        }
        scope.launch {
            var wasInCall = false
            while (isActive) {
                val inCall = isCallMode(audio.mode)
                if (inCall && !wasInCall) WorkoutEngine.pause()
                wasInCall = inCall
                delay(250)
            }
        }
    }

    /** Écriture atomique : un fichier à moitié écrit ne remplace jamais le précédent. */
    @Synchronized
    private fun writeSaved(text: String) {
        if (!WorkoutEngine.state.value.running) return
        val f = savedFile(this)
        val tmp = java.io.File(f.parentFile, f.name + ".tmp")
        tmp.writeText(text)
        tmp.renameTo(f)
    }

    private fun onEnd(state: WorkoutEngine.State) {
        synchronized(this) { savedFile(this).delete() }
        val app = application as CtApp
        val plan = state.plan
        if (plan != null) {
            app.appScope.launch {
                app.repository.saveSession(
                    plan = plan,
                    startedAt = state.startedAt,
                    endedAt = System.currentTimeMillis(),
                    activeSec = (state.activeMs / 1000).toInt(),
                    completed = state.completed,
                    done = state.done,
                    rounds = state.roundList,
                    forTimes = state.forTimeList,
                )
            }
        }
        scope.launch {
            // Laisse le temps à « Workout complete » d'être prononcé (et aux phrases encore en file), 12 s au plus.
            delay(1500)
            var waited = 1500
            while ((speaking > 0 || pending.isNotEmpty()) && waited < 12_000) { delay(250); waited += 250 }
            delay(500)
            releaseWakeLock()
            ServiceCompat.stopForeground(this@WorkoutService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun action(action: String, title: String): Notification.Action {
        val pi = PendingIntent.getService(
            this, action.hashCode(),
            Intent(this, WorkoutService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Action.Builder(null, title, pi).build()
    }

    private fun notification(): Notification {
        val s = WorkoutEngine.state.value
        val phase = s.phase
        val title = buildString {
            append(phaseLabel(this@WorkoutService, phase))
            phase?.exercise?.let { append(" · ").append(it.name) }
        }
        val text = buildString {
            append("%d:%02d".format(s.remainingSec / 60, s.remainingSec % 60))
            if (s.paused) append(" · ").append(getString(R.string.paused_lower))
            phase?.next?.let { append(" · ").append(getString(R.string.next_name, it.name)) }
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title.ifEmpty { "Prepare Yourself" })
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STOPWATCH)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(action(ACTION_PAUSE, getString(if (s.paused) R.string.resume else R.string.pause)))
            .addAction(action(ACTION_SKIP, getString(R.string.skip)))
            .build()
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (modeListener as? AudioManager.OnModeChangedListener)?.let { audio.removeOnModeChangedListener(it) }
        }
        if (noisyRegistered) runCatching { unregisterReceiver(noisy) }
        noisyRegistered = false
        handler.removeCallbacks(releaseFocus)
        abandonFocus()
        tones?.release()
        tones = null
        releaseWakeLock()
        scope.cancel()
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }
}
