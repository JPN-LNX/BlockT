package com.jpnlnx.ct

import android.content.Intent
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.jpnlnx.ct.core.AppLanguage
import com.jpnlnx.ct.core.DoneExercise
import com.jpnlnx.ct.core.Section
import com.jpnlnx.ct.core.SessionGenerator
import com.jpnlnx.ct.core.SessionSettings
import com.jpnlnx.ct.ui.MainActivity
import com.jpnlnx.ct.workout.WorkoutService
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

/**
 * Usage malmené dans l'émulateur (workflow « Usage malmené », script tools/malmene.sh). Ce ne sont pas des
 * tests de non-régression : le script lit le journal d'Android pour y chercher plantages et blocages.
 */
@RunWith(AndroidJUnit4::class)
class Malmene {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext
    private val device = UiDevice.getInstance(instr)
    private val app get() = ctx.applicationContext as CtApp

    private val args = InstrumentationRegistry.getArguments()

    private fun s(id: Int) = ctx.applicationContext.getString(id)

    private fun launch() {
        ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        device.wait(Until.hasObject(By.pkg(ctx.packageName)), 15000)
    }

    /** Fenêtre « … isn't responding » d'une autre appli de l'émulateur (lent sur GitHub Actions) : Attendre. */
    private fun dismissAnr() {
        if (device.hasObject(By.textContains("isn't responding"))) device.findObject(By.text("Wait"))?.click()
    }

    /**
     * Appuis au hasard sur les éléments de l'appli (-e seed 1 -e actions 600) : boutons, curseurs, cases,
     * glissements, retour, appuis longs, rotation. Une appli sortie (partage, choix de fichier…) est relancée.
     * Chaque action est écrite dans le journal (étiquette Hasard), pour retrouver ce qui précède un plantage.
     */
    @Test
    fun auHasard() {
        val seed = args.getString("seed")?.toLongOrNull() ?: 1L
        val actions = args.getString("actions")?.toIntOrNull() ?: 600
        val rnd = Random(seed)
        val pkg = ctx.packageName
        launch()
        repeat(actions) { i ->
            dismissAnr()
            if (device.currentPackageName != pkg) {
                device.pressBack()
                Thread.sleep(500)
                if (device.currentPackageName != pkg) { Log.i("Hasard", "$i relance"); launch() }
            }
            val w = device.displayWidth
            val h = device.displayHeight
            val r = rnd.nextInt(100)
            runCatching {
                when {
                    r < 68 -> {
                        val items = device.findObjects(By.clickable(true).pkg(pkg))
                        if (items.isNotEmpty()) {
                            val o = items[rnd.nextInt(items.size)]
                            Log.i("Hasard", "$i appui ${o.text ?: o.contentDescription ?: o.className}")
                            o.click()
                        }
                    }
                    r < 74 -> {
                        val items = device.findObjects(By.clickable(true).pkg(pkg))
                        if (items.isNotEmpty()) {
                            val o = items[rnd.nextInt(items.size)]
                            Log.i("Hasard", "$i appui long ${o.text ?: o.contentDescription ?: o.className}")
                            o.longClick()
                        }
                    }
                    r < 84 -> {
                        val up = rnd.nextBoolean()
                        Log.i("Hasard", "$i glissement ${if (up) "haut" else "bas"}")
                        device.swipe(w / 2, if (up) h * 3 / 4 else h / 4, w / 2, if (up) h / 4 else h * 3 / 4, 10)
                    }
                    r < 90 -> {
                        val y = rnd.nextInt(h / 5, h * 4 / 5)
                        Log.i("Hasard", "$i glissement horizontal")
                        device.swipe(rnd.nextInt(w), y, rnd.nextInt(w), y, 8)
                    }
                    r < 96 -> { Log.i("Hasard", "$i retour"); device.pressBack() }
                    r < 98 -> { Log.i("Hasard", "$i rotation"); if (device.isNaturalOrientation) device.setOrientationLeft() else device.setOrientationNatural() }
                    else -> { val x = rnd.nextInt(w); val y = rnd.nextInt(h); Log.i("Hasard", "$i appui à $x,$y"); device.click(x, y) }
                }
            }.onFailure { Log.i("Hasard", "$i action impossible : $it") }
            Thread.sleep(rnd.nextLong(50, 400))
        }
        device.setOrientationNatural()
    }

    /** Langue et tuto réglés, quelques séances dans le Suivi : les appuis au hasard partent de l'accueil. */
    @Test
    fun preparer() {
        app.prefs.setLanguage(AppLanguage.FR)
        app.prefs.tutorialSeen = true
        runBlocking {
            val repo = app.repository
            repo.seedIfEmpty()
            val library = repo.allExercises()
            val now = System.currentTimeMillis()
            repeat(4) { i ->
                val plan = SessionGenerator().generate(library, SessionSettings(totalMinutes = 20 + 10 * i))
                repo.saveSession(plan, now - i * 86_400_000L - 3_600_000, now - i * 86_400_000L, 1800, i != 1,
                    plan.blockExercises.take(8).map { DoneExercise(it.exercise, Section.CIRCUIT) })
            }
        }
    }

    /**
     * Stockage plein (rempli par le script avant) : lancement, aperçu, séance démarrée puis arrêtée (enregistrement
     * de la séance). Les appuis au hasard qui suivent font le reste.
     */
    @Test
    fun stockagePlein() {
        ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        Thread.sleep(6000)
        device.findObject(By.text(s(R.string.done)))?.click()
        device.wait(Until.findObject(By.textStartsWith(s(R.string.generate))), 15000)?.click()
        device.wait(Until.findObject(By.text(s(R.string.start))), 15000)?.click()
        Thread.sleep(8000)
        WorkoutService.send(ctx, WorkoutService.ACTION_STOP)
        Thread.sleep(8000)
    }
}
