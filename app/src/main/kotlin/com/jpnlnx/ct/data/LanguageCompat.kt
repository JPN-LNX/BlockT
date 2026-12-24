package com.jpnlnx.ct.data

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import java.util.Locale

/**
 * Langue de l'appli avant Android 13, qui n'a pas de réglage de langue par appli (LocaleManager) :
 * la langue choisie est gardée dans les préférences et appliquée à chaque écran, au service et à l'application.
 * À partir d'Android 13, rien n'est fait ici : c'est Android qui applique la langue.
 */
object LanguageCompat {
    const val KEY = "appLanguageTag"

    val legacy: Boolean get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU

    /** Langue choisie dans l'appli (anciens Android), ou null pour suivre le téléphone. */
    fun storedTag(context: Context): String? =
        context.getSharedPreferences("ct", Context.MODE_PRIVATE).getString(KEY, null)

    /** Contexte dans la langue choisie (anciens Android) ; le contexte tel quel sinon. */
    fun wrap(base: Context): Context {
        if (!legacy) return base
        val tag = storedTag(base) ?: return base
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }
}
