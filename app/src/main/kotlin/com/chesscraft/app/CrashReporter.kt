package com.chesscraft.app

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Captures fatal exceptions on any thread into a persistent log file, then delegates
 * to the previous handler. The process still dies — nothing is hidden and the crash is
 * not suppressed — but the complete stack trace survives on disk so it can be read,
 * copied and analysed on the next launch (no adb required).
 */
object CrashReporter {
    private const val TAG = "ChessCraftCrash"
    private const val CRASH_FILE = "chesscraft_crash.log"
    private const val MAX_BYTES = 256 * 1024L

    fun crashFile(context: Context): File = File(context.applicationContext.filesDir, CRASH_FILE)

    fun readLastCrash(context: Context): String? =
        try {
            val f = crashFile(context)
            if (f.isFile && f.length() > 0) f.readText() else null
        } catch (_: Exception) {
            null
        }

    fun clear(context: Context) {
        try {
            crashFile(context).delete()
        } catch (_: Exception) { /* best effort */ }
    }

    /**
     * Record a non-fatal failure that the app recovered from (e.g. a background bot
     * search that threw, an animation frame that blew up, a degraded move pipeline).
     * The full stack trace is appended to the same persistent log so it survives the
     * process and can be reviewed from the in-app diagnostic dialog on next launch.
     * Nothing is suppressed silently — the trace is always persisted.
     */
    fun recordRecovered(context: Context, section: String, error: Throwable) {
        try {
            val sw = StringWriter()
            val pw = PrintWriter(sw)
            error.printStackTrace(pw)
            pw.flush()
            val sb = StringBuilder(4096)
            sb.append("RECOVERED incident (app continued)\n")
            sb.append("time=").append(java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", java.util.Locale.US).format(java.util.Date())).append('\n')
            sb.append("section=").append(section).append('\n')
            sb.append("exception=").append(error.javaClass.name).append(": ").append(error.message).append('\n')
            sb.append("stack=\n").append(sw)
            val file = crashFile(context)
            if (file.length() > MAX_BYTES) file.writeText("")
            file.appendText("\n==== recovered @ ${System.currentTimeMillis()} ====\n" + sb)
            android.util.Log.e(TAG, "recovered failure in $section", error)
        } catch (_: Throwable) {
            // never interfere with recovery path
        }
    }

    /** Install the handler; safe to call from Application.onCreate. Returns the previous handler for chaining. */
    fun install(app: ChessCraftApplication): Thread.UncaughtExceptionHandler? {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val sw = StringWriter()
                val pw = PrintWriter(sw)
                error.printStackTrace(pw)
                pw.flush()

                val sb = StringBuilder(4096)
                sb.append("ChessCraft crash report\n")
                sb.append("time=").append(java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", java.util.Locale.US).format(java.util.Date())).append('\n')
                sb.append("thread=").append(thread.name).append('\n')
                sb.append("exception=").append(error.javaClass.name).append(": ").append(error.message).append('\n')
                sb.append("stack=\n").append(sw)
                sb.append("threads=\n")
                for ((t, stack) in Thread.getAllStackTraces()) {
                    sb.append("--- ").append(t.name).append(" (state=").append(t.state).append(")\n")
                    for (frame in stack.take(24)) {
                        sb.append("    at ").append(frame).append('\n')
                    }
                }

                val file = crashFile(app)
                if (file.length() > MAX_BYTES) file.writeText("")
                file.appendText("\n==== crash @ ${System.currentTimeMillis()} ====\n" + sb)
                android.util.Log.e(TAG, "fatal on ${thread.name}", error)
            } catch (_: Throwable) {
                // never mask the original failure — fall through to the default handler
            }
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                kotlin.system.exitProcess(10)
            }
        }
        return previous
    }
}
