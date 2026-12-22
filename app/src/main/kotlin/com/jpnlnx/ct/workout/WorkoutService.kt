package com.jpnlnx.ct.workout

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.jpnlnx.ct.CtApp
import com.jpnlnx.ct.R
import com.jpnlnx.ct.core.AppLanguage
import com.jpnlnx.ct.core.Phrases
import com.jpnlnx.ct.core.Spoken
import com.jpnlnx.ct.data.DuckingMode
import com.jpnlnx.ct.ui.MainActivity
import com.jpnlnx.ct.ui.phaseLabel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
        }
        private const val CHANNEL = "workout"
        private const val NOTIF_ID = 1

        fun send(context: Context, action: String) {
            val intent = Intent(context, WorkoutService::class.java).setAction(action)
            if (action == ACTION_START) context.startForegroundService(intent) else context.startService(intent)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val pending = mutableListOf<Spoken>()
    private var utterance = 0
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
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BlockT:workout")
            .apply { acquire(4 * 60 * 60 * 1000L) }
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    override fun onBind(intent: Intent?): IBinder? = null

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
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                handler.post { if (!isSilenced(utteranceId)) utteranceEnded() }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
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
        ttsReady = true
        pending.forEach(::speak)
        pending.clear()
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
            pending += line
            return
        }
        useVoice(t, english = line.english || voiceLocale.language == "en")
        requestFocus()
        speaking++
        val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, prefs.voiceVolume) }
        if (t.speak(line.text, TextToSpeech.QUEUE_ADD, params, "ct-${utterance++}") != TextToSpeech.SUCCESS) utteranceEnded()
    }

    /** Coupe la phrase en cours et oublie celles en attente ; la musique remonte si rien ne suit. */
    private fun silence() {
        pending.clear()
        if (speaking == 0) return
        tts?.stop()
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
            if (effect != null) getSystemService(VibratorManager::class.java)?.defaultVibrator?.vibrate(effect)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val plan = WorkoutEngine.pendingPlan
                startForeground(NOTIF_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                if (plan == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                WorkoutEngine.pendingPlan = null
                acquireWakeLock()
                WorkoutEngine.speak = ::speak
                WorkoutEngine.silence = ::silence
                WorkoutEngine.signal = ::signal
                WorkoutEngine.onEnd = ::onEnd
                WorkoutEngine.start(plan, scope)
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
            }
            ACTION_PAUSE -> WorkoutEngine.togglePause()
            ACTION_SKIP -> WorkoutEngine.skip()
            ACTION_STOP -> WorkoutEngine.stop()
            ACTION_SKIP_COOLDOWN -> WorkoutEngine.skipCooldown()
        }
        return START_NOT_STICKY
    }

    private fun onEnd(state: WorkoutEngine.State) {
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
                )
            }
        }
        scope.launch {
            // Laisse le temps à « Workout complete » d'être prononcé.
            delay(4000)
            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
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
            .setContentTitle(title.ifEmpty { "BlockT" })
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
