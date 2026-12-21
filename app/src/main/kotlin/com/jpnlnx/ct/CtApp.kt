package com.jpnlnx.ct

import android.app.Application
import com.jpnlnx.ct.data.Prefs
import com.jpnlnx.ct.data.Repository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CtApp : Application() {
    lateinit var repository: Repository
        private set
    lateinit var prefs: Prefs
        private set

    /** Portée des écritures qui doivent survivre à un écran (enregistrement d'une séance). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        repository = Repository(this)
        prefs = Prefs(this)
        appScope.launch { repository.seedIfEmpty() }
    }
}
