package com.jpnlnx.ct

import android.app.Application
import android.content.Context
import android.content.res.Resources
import android.database.sqlite.SQLiteException
import android.util.Log
import com.jpnlnx.ct.crash.CrashReporter
import com.jpnlnx.ct.data.LanguageCompat
import com.jpnlnx.ct.data.Prefs
import com.jpnlnx.ct.data.Repository
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.IOException

class CtApp : Application() {
    lateinit var repository: Repository
        private set
    lateinit var prefs: Prefs
        private set

    /**
     * Base de données illisible ou impossible à écrire, le plus souvent parce que le stockage du téléphone est
     * plein : l'écran principal le signale au lieu de planter (vrai jusqu'au prochain lancement).
     */
    val storageError = MutableStateFlow(false)

    /** Erreur de stockage notée dans [storageError] ; toute autre erreur reste un plantage (rapport de plantage). */
    fun onBackgroundError(e: Throwable) {
        if (isStorageError(e)) {
            Log.w("PrepareYourself", "Stockage inaccessible", e)
            storageError.value = true
        } else {
            Thread.getDefaultUncaughtExceptionHandler()?.uncaughtException(Thread.currentThread(), e)
        }
    }

    /** Portée des écritures qui doivent survivre à un écran (enregistrement d'une séance). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e -> onBackgroundError(e) })

    /** Textes dans la langue choisie, avant Android 13 (messages du ViewModel, notification…). */
    private var localized: Resources? = null

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LanguageCompat.wrap(base))
    }

    override fun getResources(): Resources {
        if (!LanguageCompat.legacy) return super.getResources()
        return localized ?: LanguageCompat.wrap(baseContext).resources.also { localized = it }
    }

    /** Langue changée dans l'appli (avant Android 13) : les textes suivants la suivent. */
    fun languageChanged() {
        localized = null
    }

    override fun onCreate() {
        super.onCreate()
        // Processus de l'écran de plantage : rien d'autre à lancer (ni base, ni bibliothèque).
        if (CrashReporter.isCrashProcess()) return
        CrashReporter.install(this)
        repository = Repository(this)
        prefs = Prefs(this)
        appScope.launch {
            repository.seedIfEmpty()
            repository.weeklyBackupIfDue()
        }
    }

    companion object {
        /** Erreur de la base ou du stockage (stockage plein, base illisible), cause comprise. */
        fun isStorageError(e: Throwable): Boolean =
            generateSequence(e) { it.cause }.take(10).any { it is SQLiteException || it is IOException }
    }
}
