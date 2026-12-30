package com.jpnlnx.ct.data

import android.app.LocaleManager
import android.content.Context
import android.os.Build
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
    /** Langue des infos d'exercice (bouton Info de la séance), code BCP 47 ; null = langue de l'appli. */
    val infoLanguage: String? = null,
    /** Écran de séance en grand format, lisible à 2 ou 3 m (téléphone posé au sol). */
    val bigDisplay: Boolean = false,
    /** Tempo guidé au bloc force : bip au début de chaque descente (3 s) et de chaque montée (1 s). */
    val forceTempo: Boolean = false,
)

/** Réglages mémorisés d'une séance à l'autre et paramètres de l'appli. */
class Prefs(private val context: Context) {
    private val sp = context.getSharedPreferences("ct", Context.MODE_PRIVATE)

    /**
     * Première séance : réglages de base du circuit (45 min, 45 s d'effort, 15 s de transition, 1 min 15 de pause,
     * sans bloc force ; bloc force en tri-set de 3 exercices, 4 tours, 40 s / 40 s s'il est activé), retour au
     * calme proposé. Des réglages d'avant les réglages de base par format reçoivent une fois ceux de leur format. Des réglages
     * enregistrés avant le tri-set passent une fois à ces valeurs de bloc force, le reste étant gardé ; des
     * réglages d'avant le retour au calme le reçoivent en mode « proposé ».
     */
    var settings: SessionSettings
        get() {
            val text = sp.getString("settings", null)
            val stored = text?.let { runCatching { CtJson.decodeFromString<SessionSettings>(it) }.getOrNull() }
            val s = (stored ?: SessionSettings()).withCurrentForceDefaults().withCurrentFormatDefaults()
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

    /** Sauvegarde automatique chaque semaine dans Téléchargements/PrepareYourself (propre au téléphone, hors sauvegarde JSON). */
    var weeklyBackup: Boolean
        get() = sp.getBoolean("weeklyBackup", true)
        set(value) = sp.edit().putBoolean("weeklyBackup", value).apply()

    /**
     * Dossier choisi pour la sauvegarde hebdomadaire (adresse d'arborescence du sélecteur d'Android, avec une
     * permission gardée), null pour Téléchargements/PrepareYourself. Propre au téléphone, hors sauvegarde JSON.
     */
    var backupFolder: String?
        get() = sp.getString("backupFolder", null)
        set(value) = sp.edit().putString("backupFolder", value).apply()

    /** Date de la dernière sauvegarde hebdomadaire (ms), null s'il n'y en a pas encore eu. */
    var lastWeeklyBackup: Long?
        get() = sp.getLong("lastWeeklyBackup", 0L).takeIf { it > 0 }
        set(value) = sp.edit().putLong("lastWeeklyBackup", value ?: 0L).apply()

    /** Emplacement du fichier de la dernière sauvegarde hebdomadaire. */
    var lastWeeklyBackupPlace: String?
        get() = sp.getString("lastWeeklyBackupPlace", null)
        set(value) = sp.edit().putString("lastWeeklyBackupPlace", value).apply()

    /** Écran de séance en grand format. */
    var bigDisplay: Boolean
        get() = sp.getBoolean("bigDisplay", false)
        set(value) = sp.edit().putBoolean("bigDisplay", value).apply()

    /** Tempo guidé au bloc force. */
    var forceTempo: Boolean
        get() = sp.getBoolean("forceTempo", false)
        set(value) = sp.edit().putBoolean("forceTempo", value).apply()

    /** Langue des infos d'exercice (code BCP 47), null pour suivre la langue de l'appli. */
    var infoLanguage: String?
        get() = sp.getString("infoLanguage", null)
        set(value) = sp.edit().putString("infoLanguage", value).apply()

    /** Langue choisie au premier lancement (ou ensuite dans les paramètres). */
    var languageChosen: Boolean
        get() = sp.getBoolean("languageChosen", false)
        set(value) = sp.edit().putBoolean("languageChosen", value).apply()

    /** Dernière carte « Nouveautés » fermée (0 : aucune) ; comparée à [WHATS_NEW]. */
    var whatsNewSeen: Int
        get() = sp.getInt("whatsNewSeen", 0)
        set(value) = sp.edit().putInt("whatsNewSeen", value).apply()

    /** Tuto de premier lancement vu (ou passé) ; remis à faux par « Revoir le tuto » dans les paramètres. */
    var tutorialSeen: Boolean
        get() = sp.getBoolean("tutorialSeen", false)
        set(value) = sp.edit().putBoolean("tutorialSeen", value).apply()

    /**
     * Langue de l'appli : celle choisie pour l'appli (réglage Android 13 compris), sinon celle du téléphone.
     * Avant Android 13, la langue choisie est gardée dans les préférences (voir [LanguageCompat]).
     */
    val language: AppLanguage
        get() {
            val chosen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.getSystemService(LocaleManager::class.java)?.applicationLocales
                    ?.takeIf { !it.isEmpty }?.get(0)?.toLanguageTag()
            } else {
                LanguageCompat.storedTag(context)
            }
            return AppLanguage.fromTag(chosen ?: LocaleList.getDefault().get(0)?.toLanguageTag())
        }

    /**
     * Change la langue de l'appli. À partir d'Android 13, Android recrée l'écran ; avant, la langue est gardée
     * dans les préférences et MainActivity se recrée elle-même en voyant la langue changer.
     */
    fun setLanguage(language: AppLanguage) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(LocaleManager::class.java)?.applicationLocales = LocaleList.forLanguageTags(language.tag)
        } else {
            sp.edit().putString(LanguageCompat.KEY, language.tag).commit()
            (context.applicationContext as? com.jpnlnx.ct.CtApp)?.languageChanged()
        }
        languageChosen = true
    }

    fun snapshot() = AppPrefs(
        voiceEnabled, voiceVolume, voiceRate, voiceName, theme, beeps, vibrations, ducking, weeklyGoal,
        if (languageChosen) language.tag else null,
        dayPresets,
        program,
        infoLanguage = infoLanguage,
        bigDisplay = bigDisplay,
        forceTempo = forceTempo,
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
        infoLanguage = p.infoLanguage
        bigDisplay = p.bigDisplay
        forceTempo = p.forceTempo
    }
}
