package com.jpnlnx.ct.data

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import com.jpnlnx.ct.core.AppLanguage
import com.jpnlnx.ct.core.CooldownMode
import com.jpnlnx.ct.core.ProgramConfig
import com.jpnlnx.ct.core.SessionSettings
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

/** Thème de l'interface. */
@Serializable
enum class ThemeMode { LIGHT, DARK, AUTO }

/** Musique d'une autre appli pendant la voix : baissée, ou mise en pause. */
@Serializable
enum class DuckingMode { DUCK, PAUSE }

/** Paramètres de l'appli, enregistrés aussi dans la sauvegarde JSON. */
@Serializable
data class AppPrefs(
    val voiceEnabled: Boolean = true,
    val voiceVolume: Float = 1f,
    val voiceRate: Float = 1f,
    val voiceName: String? = null,
    val theme: ThemeMode = ThemeMode.AUTO,
    val beeps: Boolean = true,
    val vibrations: Boolean = true,
    val ducking: DuckingMode = DuckingMode.DUCK,
    /** Séances par semaine pour la série. */
    val weeklyGoal: Int = 3,
    /** Langue choisie (code BCP 47), null = langue du téléphone. */
    val language: String? = null,
    /** Préférences par jour de la semaine (1 = lundi … 7 = dimanche) : réglages de séance chargés par le bouton du jour. */
    val dayPresets: Map<Int, SessionSettings> = emptyMap(),
    /** Programme : cycle de semaines avec progression des niveaux et deload (absent des anciennes sauvegardes). */
    val program: ProgramConfig? = null,
)

/** Réglages mémorisés d'une séance à l'autre et paramètres de l'appli. */
class Prefs(private val context: Context) {
    private val sp = context.getSharedPreferences("ct", Context.MODE_PRIVATE)

    /**
     * Première séance : 60 min, 45 s d'effort, 15 s de transition, 1 min 30 de pause, bloc force de 20 min
     * en tri-set (3 exercices, 4 tours, 40 s d'effort, 40 s de repos), retour au calme proposé. Des réglages
     * enregistrés avant le tri-set passent une fois à ces valeurs de bloc force, le reste étant gardé ; des
     * réglages d'avant le retour au calme le reçoivent en mode « proposé ».
     */
    var settings: SessionSettings
        get() {
            val text = sp.getString("settings", null)
            val stored = text?.let { runCatching { CtJson.decodeFromString<SessionSettings>(it) }.getOrNull() }
            val s = (stored ?: SessionSettings()).withCurrentForceDefaults()
            return if (text == null || "\"cooldown\"" !in text) s.copy(cooldown = CooldownMode.OFFER) else s
        }
        set(value) = sp.edit().putString("settings", CtJson.encodeToString(value)).apply()

    /** Préférences par jour (1 = lundi … 7 = dimanche). */
    var dayPresets: Map<Int, SessionSettings>
        get() = sp.getString("dayPresets", null)
            ?.let { runCatching { CtJson.decodeFromString<Map<Int, SessionSettings>>(it) }.getOrNull() }
            ?.filterKeys { it in 1..7 }
            ?.mapValues { it.value.withCurrentForceDefaults() }
            ?: emptyMap()
        set(value) = sp.edit().putString("dayPresets", CtJson.encodeToString(value)).apply()

    /** Programme : cycle de semaines, progression des niveaux, deload. */
    var program: ProgramConfig
        get() = sp.getString("program", null)
            ?.let { runCatching { CtJson.decodeFromString<ProgramConfig>(it) }.getOrNull() }
            ?: ProgramConfig()
        set(value) = sp.edit().putString("program", CtJson.encodeToString(value)).apply()

    /** Réglages de la séance libre, repris par le bouton Libre après un jour. */
    var freeSettings: SessionSettings?
        get() = sp.getString("freeSettings", null)
            ?.let { runCatching { CtJson.decodeFromString<SessionSettings>(it) }.getOrNull() }
            ?.withCurrentForceDefaults()
        set(value) = sp.edit().putString("freeSettings", value?.let { CtJson.encodeToString(it) }).apply()

    /** Bouton choisi : 0 = Libre, 1 à 7 = lundi à dimanche. */
    var dayMode: Int
        get() = sp.getInt("dayMode", 0).coerceIn(0, 7)
        set(value) = sp.edit().putInt("dayMode", value).apply()

    /** Parties de l'accueil ouvertes. */
    var openSections: Set<String>
        get() = sp.getStringSet("openSections", null)?.toSet() ?: emptySet()
        set(value) = sp.edit().putStringSet("openSections", value).apply()

    var voiceEnabled: Boolean
        get() = sp.getBoolean("voice", true)
        set(value) = sp.edit().putBoolean("voice", value).apply()

    /** Volume de la voix, de 0 à 1. */
    var voiceVolume: Float
        get() = sp.getFloat("volume", 1f)
        set(value) = sp.edit().putFloat("volume", value).apply()

    /** Vitesse de la voix (1 = normale). */
    var voiceRate: Float
        get() = sp.getFloat("rate", 1f)
        set(value) = sp.edit().putFloat("rate", value).apply()

    /** Nom de la voix choisie dans le moteur de synthèse d'Android (null = voix par défaut de la langue). */
    var voiceName: String?
        get() = sp.getString("voiceName", null)
        set(value) = sp.edit().putString("voiceName", value).apply()

    var theme: ThemeMode
        get() = sp.getString("theme", null)?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.AUTO
        set(value) = sp.edit().putString("theme", value.name).apply()

    /** Bips des 3 dernières secondes de chaque phase. */
    var beeps: Boolean
        get() = sp.getBoolean("beeps", true)
        set(value) = sp.edit().putBoolean("beeps", value).apply()

    /** Vibration au début et à la fin de chaque effort. */
    var vibrations: Boolean
        get() = sp.getBoolean("vibrations", true)
        set(value) = sp.edit().putBoolean("vibrations", value).apply()

    var ducking: DuckingMode
        get() = sp.getString("ducking", null)?.let { runCatching { DuckingMode.valueOf(it) }.getOrNull() } ?: DuckingMode.DUCK
        set(value) = sp.edit().putString("ducking", value.name).apply()

    var weeklyGoal: Int
        get() = sp.getInt("weeklyGoal", 3)
        set(value) = sp.edit().putInt("weeklyGoal", value.coerceIn(1, 7)).apply()

    /** Langue choisie au premier lancement (ou ensuite dans les paramètres). */
    var languageChosen: Boolean
        get() = sp.getBoolean("languageChosen", false)
        set(value) = sp.edit().putBoolean("languageChosen", value).apply()

    /** Langue de l'appli : celle choisie pour l'appli (réglage Android 13 compris), sinon celle du téléphone. */
    val language: AppLanguage
        get() {
            val app = context.getSystemService(LocaleManager::class.java)?.applicationLocales
            val tag = app?.takeIf { !it.isEmpty }?.get(0)?.toLanguageTag() ?: LocaleList.getDefault().get(0)?.toLanguageTag()
            return AppLanguage.fromTag(tag)
        }

    /** Change la langue de l'appli (Android recrée l'écran). */
    fun setLanguage(language: AppLanguage) {
        context.getSystemService(LocaleManager::class.java)?.applicationLocales = LocaleList.forLanguageTags(language.tag)
        languageChosen = true
    }

    fun snapshot() = AppPrefs(
        voiceEnabled, voiceVolume, voiceRate, voiceName, theme, beeps, vibrations, ducking, weeklyGoal,
        if (languageChosen) language.tag else null,
        dayPresets,
        program,
    )

    /** Paramètres d'une sauvegarde (la langue est appliquée par l'écran, qui sera recréé). */
    fun restore(p: AppPrefs) {
        voiceEnabled = p.voiceEnabled
        voiceVolume = p.voiceVolume
        voiceRate = p.voiceRate
        voiceName = p.voiceName
        theme = p.theme
        beeps = p.beeps
        vibrations = p.vibrations
        ducking = p.ducking
        weeklyGoal = p.weeklyGoal
        // Sauvegarde d'avant les préférences par jour : celles du téléphone sont gardées.
        if (p.dayPresets.isNotEmpty()) dayPresets = p.dayPresets
        p.program?.let { program = it }
    }
}
