package com.jpnlnx.ct

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.jpnlnx.ct.core.AppLanguage
import com.jpnlnx.ct.core.DoneExercise
import com.jpnlnx.ct.core.FormatKey
import com.jpnlnx.ct.core.Section
import com.jpnlnx.ct.core.SessionGenerator
import com.jpnlnx.ct.core.SessionSettings
import com.jpnlnx.ct.ui.MainActivity
import com.jpnlnx.ct.workout.WorkoutService
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Visite de l'appli pour la vérification de l'affichage (workflow « Contrôle de l'affichage ») : chaque écran est
 * photographié et son arbre d'accessibilité enregistré, dans la langue passée en argument (-e lang fr) et sous le
 * nom de configuration donné (-e tag petit_fr). Taille d'écran et taille du texte sont réglées par le script.
 * Ce n'est pas un test de non-régression : une étape qui échoue est notée dans errors.txt et la visite continue.
 */
@RunWith(AndroidJUnit4::class)
class UiTour {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val args = InstrumentationRegistry.getArguments()
    private val ctx = instr.targetContext
    private val device = UiDevice.getInstance(instr)
    private val tag = args.getString("tag") ?: "default"
    private val out = File(ctx.getExternalFilesDir(null), "tour/$tag").apply { deleteRecursively(); mkdirs() }
    private val errors = StringBuilder()

    // Textes dans la langue de l'appli (avant Android 13, seule l'application la connaît).
    private fun s(id: Int) = ctx.applicationContext.getString(id)

    /** Fenêtre « System UI isn't responding » de l'émulateur (lent sur GitHub Actions) : Attendre. */
    private fun dismissAnr() {
        device.findObject(By.text("Wait"))?.takeIf { device.hasObject(By.textContains("isn't responding")) }?.click()
    }

    private fun shot(name: String) {
        dismissAnr()
        device.waitForIdle()
        Thread.sleep(700)
        device.takeScreenshot(File(out, "$name.png"))
        runCatching { device.dumpWindowHierarchy(File(out, "$name.xml")) }
    }

    private fun step(name: String, block: () -> Unit) {
        dismissAnr()
        runCatching(block).onFailure { errors.append("$name : $it\n") }
    }

    private fun find(sel: BySelector, timeout: Long = 5000) =
        device.wait(Until.findObject(sel), timeout) ?: error("introuvable : $sel")

    /** Onglet du bas ; le clic est refait tant que l'accueil (bouton Paramètres) reste affiché. */
    private fun tab(id: Int) {
        val sel = By.text(s(id))
        repeat(3) {
            device.waitForIdle()
            Thread.sleep(800)
            (device.wait(Until.findObject(sel), 5000) ?: run { device.pressBack(); find(sel, 8000) }).click()
            Thread.sleep(1200)
            if (id == R.string.tab_home || !device.hasObject(By.desc(s(R.string.settings)))) return
        }
    }

    /** Fait défiler l'écran jusqu'à trouver [sel] (au plus 6 glissements). */
    private fun scrollTo(sel: BySelector) = run {
        repeat(6) { device.findObject(sel)?.let { return@run it }; scrollDown(); device.waitForIdle() }
        find(sel, 2000)
    }

    private fun scrollDown() {
        device.swipe(device.displayWidth / 2, device.displayHeight * 2 / 3, device.displayWidth / 2, device.displayHeight / 4, 20)
    }

    @Test
    fun tour() {
        val app = ctx.applicationContext as CtApp
        app.prefs.setLanguage(AppLanguage.fromTag(args.getString("lang")))
        app.prefs.tutorialSeen = true
        // Séance laissée en cours par la configuration précédente (écran de séance en dernier) : sans ce fichier,
        // l'appli ne la reprend pas à l'ouverture et la visite part bien de l'accueil.
        WorkoutService.savedFile(ctx).delete()
        runBlocking { seed(app) }

        launch()
        Thread.sleep(3000)
        shot("00_lancement")
        // Compte rendu de bibliothèque affiché au premier lancement : refermé.
        device.findObject(By.text(s(R.string.done)))?.click()
        step("accueil") { find(By.text(s(R.string.tab_home)), 10000) }
        shot("01_accueil")
        step("accueil bas") { scrollDown(); shot("02_accueil_bas") }
        // Carte « Votre séance » entière dès l'ouverture, dans chaque format (réglages posés, appli relancée).
        val saved = app.prefs.settings
        FormatKey.entries.forEach { key ->
            step("carte ${key.name}") {
                app.prefs.settings = saved.withFormatKey(key)
                launch()
                shot("01_accueil_${key.name.lowercase()}")
                find(By.text(s(R.string.tab_home)), 10000)
                checkSessionCard(key.name)
            }
        }
        app.prefs.settings = saved
        launch()
        step("retour accueil") { find(By.text(s(R.string.tab_home)), 10000) }
        step("personnaliser") {
            scrollTo(By.textStartsWith(s(R.string.customize))).click()
            shot("03_personnaliser")
            scrollDown(); shot("04_personnaliser_bas")
            device.pressBack()
        }
        step("apercu") {
            Thread.sleep(1000)
            find(By.textStartsWith(s(R.string.generate))).click()
            find(By.text(s(R.string.regenerate)), 10000)
            shot("05_apercu")
            device.pressBack()
        }
        step("parametres") {
            find(By.desc(s(R.string.settings)), 10000).click()
            shot("06_parametres")
            scrollDown(); shot("07_parametres_bas")
            // Page Données (sauvegarde, copies hebdomadaires, export CSV).
            scrollTo(By.text(s(R.string.open))).click()
            find(By.text(s(R.string.backup)), 10000)
            shot("07b_donnees")
            device.pressBack()
            device.pressBack()
        }
        step("suivi") {
            tab(R.string.tab_tracking)
            shot("08_suivi")
            scrollTo(By.text(s(R.string.show_exercises)))
            shot("09_suivi_seances")
            // Séance arrêtée (la plus récente, en premier) : exercices faits et passés.
            find(By.text(s(R.string.show_exercises))).click()
            shot("10_suivi_exercices")
            scrollDown(); shot("11_suivi_exercices_bas")
        }
        step("exercices") { tab(R.string.tab_exercises); shot("12_exercices") }
        step("sources") { tab(R.string.tab_sources); shot("13_sources") }
        // Écran de séance en dernier : le chrono tourne jusqu'à l'arrêt de l'appli par le script.
        step("seance") {
            tab(R.string.tab_home)
            find(By.textStartsWith(s(R.string.generate))).click()
            find(By.text(s(R.string.start)), 10000).click()
            Thread.sleep(3000)
            shot("14_seance")
        }
        File(out, "errors.txt").writeText(errors.toString())
    }

    private fun launch() {
        ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        Thread.sleep(3000)
        device.waitForIdle()
    }

    /**
     * Carte de séance entière à l'écran, sans défiler : libellé « Votre séance » visible en entier sous la barre
     * du haut, et « Personnaliser › » (bas de la carte) au-dessus du bouton Générer. Écart noté dans errors.txt.
     */
    private fun checkSessionCard(name: String) {
        val label = find(By.text(s(R.string.session_summary).uppercase())).visibleBounds
        val custom = find(By.text(s(R.string.customize) + " ›")).visibleBounds
        // Zone qui défile de l'accueil : un élément rogné s'arrête pile sur son bord.
        val area = find(By.scrollable(true)).visibleBounds
        if (label.top <= area.top) error("carte $name : haut coupé ($label dans $area)")
        if (custom.bottom >= area.bottom) error("carte $name : bas coupé ($custom dans $area)")
    }

    /** Deux séances d'aujourd'hui dans le Suivi : une complète, une arrêtée avec des exercices passés. */
    private suspend fun seed(app: CtApp) {
        val repo = app.repository
        repo.seedIfEmpty()
        if (repo.rotation(FormatKey.CIRCUIT).recentIds.isNotEmpty()) return
        val library = repo.allExercises()
        val now = System.currentTimeMillis()
        val full = SessionGenerator().generate(library, SessionSettings(totalMinutes = 30))
        repo.saveSession(full, now - 7_200_000, now - 5_400_000, 1800, true, (full.force + full.blockExercises).map { DoneExercise(it.exercise, Section.CIRCUIT) })
        val stopped = SessionGenerator().generate(library, SessionSettings(totalMinutes = 45))
        val ex = stopped.blockExercises.map { it.exercise }.distinctBy { it.id }
        val done = ex.dropLast(5).filterIndexed { i, _ -> i != 3 }
        repo.saveSession(stopped, now - 3_600_000, now - 1_800_000, 1500, false, done.map { DoneExercise(it, Section.CIRCUIT) })
    }
}
