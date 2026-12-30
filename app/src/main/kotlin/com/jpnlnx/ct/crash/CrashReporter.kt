package com.jpnlnx.ct.crash

import androidx.core.content.pm.PackageInfoCompat
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import java.io.File
import kotlin.system.exitProcess

/**
 * Rapport de plantage, sans Internet : une erreur non rattrapée est écrite dans last_crash.txt, puis l'écran
 * [CrashActivity] (processus « :crash », à part de l'appli plantée) l'affiche avec Copier et Partager.
 */
object CrashReporter {
    const val PROCESS_SUFFIX = ":crash"
    const val EXTRA_REPORT = "report"

    fun file(context: Context) = File(context.filesDir, "last_crash.txt")

    fun isCrashProcess(): Boolean = processName().endsWith(PROCESS_SUFFIX)

    /** Nom du processus : Application.getProcessName à partir d'Android 9, /proc/self/cmdline avant. */
    private fun processName(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) Application.getProcessName()
        else runCatching { File("/proc/self/cmdline").readText().trimEnd('\u0000') }.getOrDefault("")

    fun install(app: Application) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val report = report(app, thread, error)
                runCatching { file(app).writeText(report) }
                app.startActivity(
                    Intent(app, CrashActivity::class.java)
                        .putExtra(EXTRA_REPORT, report)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                )
                Process.killProcess(Process.myPid())
                exitProcess(10)
            } catch (_: Throwable) {
                previous?.uncaughtException(thread, error)
            }
        }
    }

    private fun report(context: Context, thread: Thread, error: Throwable): String {
        val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
        return buildString {
            appendLine("Prepare Yourself ${info?.versionName} (${info?.let(PackageInfoCompat::getLongVersionCode)})")
            appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Thread : ${thread.name}")
            appendLine()
            append(error.stackTraceToString())
        }
    }
}
