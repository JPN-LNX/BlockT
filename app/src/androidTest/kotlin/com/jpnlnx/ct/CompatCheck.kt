package com.jpnlnx.ct

import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.speech.tts.TextToSpeech
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.jpnlnx.ct.core.AppLanguage
import com.jpnlnx.ct.ui.MainActivity
import com.jpnlnx.ct.workout.WorkoutEngine
import com.jpnlnx.ct.workout.WorkoutService
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Contrôle de compatibilité sur une version d'Android donnée (workflow « Contrôle de l'affichage », -e class
 * com.jpnlnx.ct.CompatCheck) : démarrage dans la langue choisie, séance (notification, chrono écran verrouillé et
 * appli en arrière-plan, enregistrement), voix, sauvegarde et restauration, changement de langue.
 * Chaque étape écrit OK ou ÉCHEC dans compat/report.txt, avec des captures ; la suite continue après un échec.
 */
@RunWith(AndroidJUnit4::class)
class CompatCheck {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext
    private val app get() = ctx.applicationContext as CtApp
    private val device = UiDevice.getInstance(instr)
    private val out = File(ctx.getExternalFilesDir(null), "compat").apply { deleteRecursively(); mkdirs() }
    private val report = StringBuilder()

    // Textes de l'appli (langue choisie dans l'appli, y compris avant Android 13).
    private fun s(id: Int) = app.getString(id)
    private fun log(line: String) {
        android.util.Log.i("CompatCheck", line)
        report.append(line).append('\n')
        File(out, "report.txt").writeText(report.toString())
    }

    private fun shot(name: String) {
        device.waitForIdle()
        Thread.sleep(700)
        runCatching { device.takeScreenshot(File(out, "$name.png")) }
        runCatching { device.dumpWindowHierarchy(File(out, "$name.xml")) }
    }

    private fun step(name: String, block: () -> String) {
        runCatching(block)
            .onSuccess { log("OK     $name : $it") }
            .onFailure { log("ÉCHEC  $name : $it"); shot("echec_" + name.replace(' ', '_')) }
    }

    private fun find(sel: BySelector, timeout: Long = 8000) =
        device.wait(Until.findObject(sel), timeout) ?: error("introuvable : $sel")

    /** Temps de séance écoulé (ms), toutes phases confondues. */
    private fun progressMs(): Long {
        val st = WorkoutEngine.state.value
        val before = st.phases.take(st.index).sumOf { it.durationSec * 1000L }
        val current = st.phase?.let { it.durationSec * 1000L - st.remainingMs } ?: 0
        return before + current
    }

    /** Vérifie que le chrono avance d'au moins 80 % du temps réel pendant [seconds] secondes. */
    private fun advances(seconds: Int): String {
        val start = progressMs()
        Thread.sleep(seconds * 1000L)
        check(WorkoutEngine.state.value.running) { "séance plus en cours" }
        val moved = (progressMs() - start) / 1000.0
        check(moved >= seconds * 0.8) { "chrono avancé de %.1f s en %d s".format(moved, seconds) }
        return "chrono avancé de %.1f s en %d s".format(moved, seconds)
    }

    @Test
    fun compat() {
        log("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MODEL}")
        app.prefs.setLanguage(AppLanguage.FR)
        app.prefs.tutorialSeen = true
        runBlocking { app.repository.seedIfEmpty() }

        ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        Thread.sleep(6000)
        device.findObject(By.text(s(R.string.done)))?.click()
        step("démarrage en français") {
            find(By.text("Accueil"), 15000)
            shot("01_accueil_fr")
            "onglet « Accueil » affiché"
        }

        val sessionsBefore = runBlocking { app.repository.db.sessions().all().size }
        step("séance lancée") {
            find(By.textStartsWith("Générer")).click()
            find(By.text("Démarrer"), 15000).click()
            device.wait(Until.hasObject(By.text("Arrêter la séance")), 1000)
            val deadline = System.currentTimeMillis() + 10000
            while (!WorkoutEngine.state.value.running && System.currentTimeMillis() < deadline) Thread.sleep(200)
            check(WorkoutEngine.state.value.running) { "le chrono n'a pas démarré" }
            Thread.sleep(3000)
            shot("02_seance")
            "${WorkoutEngine.state.value.phases.size} phases"
        }
        step("notification du service") {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val n = nm.activeNotifications.firstOrNull { it.id == 1 } ?: error("aucune notification")
            check(n.isOngoing) { "notification non permanente" }
            val title = n.notification.extras.getCharSequence("android.title")
            "notification « $title »"
        }
        step("chrono au premier plan") { advances(8) }
        step("chrono écran verrouillé") {
            device.sleep()
            val r = advances(20)
            device.wakeUp()
            r
        }
        step("chrono avec une autre appli") {
            device.pressHome()
            val r = advances(15)
            r
        }
        step("retour dans l'appli") {
            ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            Thread.sleep(3000)
            shot("03_retour_seance")
            check(WorkoutEngine.state.value.running) { "séance plus en cours" }
            "séance toujours en cours"
        }
        step("arrêt et enregistrement") {
            WorkoutService.send(ctx, WorkoutService.ACTION_STOP)
            val deadline = System.currentTimeMillis() + 15000
            var count = sessionsBefore
            while (count == sessionsBefore && System.currentTimeMillis() < deadline) {
                Thread.sleep(500)
                count = runBlocking { app.repository.db.sessions().all().size }
            }
            check(count == sessionsBefore + 1) { "séance non enregistrée ($sessionsBefore → $count)" }
            Thread.sleep(6000)
            shot("04_fin")
            "séance enregistrée ($sessionsBefore → $count)"
        }
        step("service arrêté") {
            Thread.sleep(2000)
            val nm = ctx.getSystemService(NotificationManager::class.java)
            check(nm.activeNotifications.none { it.id == 1 }) { "notification encore là" }
            "notification retirée"
        }
        step("synthèse vocale") {
            val latch = CountDownLatch(1)
            var status = -99
            var tts: TextToSpeech? = null
            instr.runOnMainSync { tts = TextToSpeech(ctx) { status = it; latch.countDown() } }
            latch.await(20, TimeUnit.SECONDS)
            val t = tts ?: error("pas de TextToSpeech")
            check(status == TextToSpeech.SUCCESS) { "initialisation : $status, moteurs ${t.engines.map { it.name }}" }
            val fr = t.isLanguageAvailable(java.util.Locale.FRANCE)
            val en = t.isLanguageAvailable(java.util.Locale.US)
            val r = "moteur ${t.defaultEngine}, français $fr, anglais $en (≥ 0 = disponible)"
            t.shutdown()
            r
        }
        step("sauvegarde et restauration") {
            val file = File(out, "sauvegarde.json")
            val repo = app.repository
            val (ex, se) = runBlocking { repo.db.exercises().count() to repo.db.sessions().all().size }
            val b = runBlocking { repo.exportBackup(Uri.fromFile(file), app.prefs.settings, app.prefs.snapshot()) }
            check(file.length() > 1000) { "fichier trop petit (${file.length()} octets)" }
            val r = runBlocking { repo.importBackup(Uri.fromFile(file)) }
            val (ex2, se2) = runBlocking { repo.db.exercises().count() to repo.db.sessions().all().size }
            check(ex2 == ex && se2 == se) { "après restauration : $ex2 exercices / $se2 séances au lieu de $ex / $se" }
            "${file.length() / 1024} Ko, ${b.exercises.size} exercices et ${r.sessions.size} séances restaurés"
        }
        step("changement de langue") {
            ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            Thread.sleep(4000)
            find(By.desc(s(R.string.settings))).click()
            find(By.text(s(R.string.change))).click()
            find(By.text(AppLanguage.EN.nativeName)).click()
            find(By.text("Settings"), 10000)
            device.pressBack()
            find(By.text("Home"), 10000)
            shot("05_accueil_en")
            check(app.getString(R.string.tab_home) == "Home") { "textes de l'appli encore en « ${app.getString(R.string.tab_home)} »" }
            "écran recréé en anglais, textes de l'appli en anglais"
        }
        log("FIN")
        check(!report.contains("ÉCHEC")) { "étapes en échec :\n$report" }
    }
}
