package io.github.axis75.prowlcat

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Tiny on-device log of service lifecycle events and crashes, shown in the app, so stops can be diagnosed without adb. */
object CrashLog {
    private const val FILE = "prowlcat_log.txt"
    private const val MAX_LINES = 60
    private var installed = false

    fun install(ctx: Context) {
        if (installed) return
        installed = true
        val app = ctx.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { event(app, "CRASH: " + e.stackTraceToString().lines().take(8).joinToString("\n    ")) }
            prev?.uncaughtException(t, e)
        }
    }

    @Synchronized
    fun event(ctx: Context, msg: String) {
        val f = File(ctx.filesDir, FILE)
        val stamp = SimpleDateFormat("MMM d HH:mm:ss", Locale.getDefault()).format(Date())
        val lines = (if (f.exists()) f.readLines() else emptyList()) + "$stamp  $msg"
        f.writeText(lines.takeLast(MAX_LINES).joinToString("\n") + "\n")
    }

    fun read(ctx: Context): String {
        val f = File(ctx.filesDir, FILE)
        return if (f.exists()) f.readLines().takeLast(15).reversed().joinToString("\n") else "(nothing logged yet)"
    }
}
