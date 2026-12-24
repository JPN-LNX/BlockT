package com.jpnlnx.ct.data

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.jpnlnx.ct.R
import com.jpnlnx.ct.core.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Langue de l'appli avant Android 13 : choisie, gardée, et appliquée aux textes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 29, 32], application = Application::class)
class LanguageCompatTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun choisirUneLangueLaGardeEtTraduitLesTextes() {
        val prefs = Prefs(context)
        prefs.setLanguage(AppLanguage.FR)
        assertEquals(AppLanguage.FR, Prefs(context).language)
        assertEquals("Accueil", LanguageCompat.wrap(context).getString(R.string.tab_home))

        prefs.setLanguage(AppLanguage.EN)
        assertEquals(AppLanguage.EN, Prefs(context).language)
        assertEquals("Home", LanguageCompat.wrap(context).getString(R.string.tab_home))
    }

    @Test
    fun sansChoixLAppliSuitLeTelephone() {
        assertEquals(null, LanguageCompat.storedTag(context))
        assertEquals(context.getString(R.string.tab_home), LanguageCompat.wrap(context).getString(R.string.tab_home))
    }
}
