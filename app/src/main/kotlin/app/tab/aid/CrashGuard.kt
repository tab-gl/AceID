package app.tab.aid

import android.content.Context

/**
 * The app's error boundary (production checklist 39).
 *
 * Android has no framework-level "error boundary": an uncaught exception ends the
 * process. What the app can do is make the next launch honest about it — the handler
 * below records that the previous run died and of what class, and the first screen shows
 * one line saying so instead of pretending nothing happened. It never swallows the
 * exception: the previous handler (Android's own, which writes the crash report and ends
 * the process) still runs afterwards.
 *
 * The record stays on the device. Nothing is uploaded, sent or shared unless the person
 * taps "Share diagnostics" in Settings — the app has no analytics by design.
 */
object CrashGuard {

    private const val STORE = "ace_diagnostics"
    private const val KEY_CRASH_AT = "crash_at"
    private const val KEY_CRASH_KIND = "crash_kind"
    private const val KEY_START_MS = "start_ms"

    /** A crash the previous run did not survive. */
    data class Crash(val atMillis: Long, val kind: String)

    /**
     * Installs the handler. Called once from [AceIdApplication.onCreate]; calling it
     * twice would wrap the previous handler in itself.
     */
    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                app.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit()
                    .putLong(KEY_CRASH_AT, System.currentTimeMillis())
                    .putString(KEY_CRASH_KIND, error::class.java.simpleName.take(64))
                    .commit()
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** The crash recorded by the previous run, or null when the last run was clean. */
    fun lastCrash(context: Context): Crash? {
        val prefs = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        val at = prefs.getLong(KEY_CRASH_AT, 0L)
        if (at <= 0L) return null
        return Crash(at, prefs.getString(KEY_CRASH_KIND, "").orEmpty())
    }

    /** Forget the crash once the notice has been shown. */
    fun clearCrash(context: Context) {
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit()
            .remove(KEY_CRASH_AT)
            .remove(KEY_CRASH_KIND)
            .apply()
    }

    /** How long the last cold start took to reach the first frame, in milliseconds. */
    fun recordStart(context: Context, millis: Long) {
        runCatching {
            context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit()
                .putLong(KEY_START_MS, millis)
                .apply()
        }
    }

    /** The last recorded start time, or null when none was recorded yet. */
    fun lastStartMillis(context: Context): Long? =
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
            .getLong(KEY_START_MS, 0L)
            .takeIf { it > 0L }

    /**
     * The diagnostics block Settings can share: the crash record and the last start time,
     * and nothing that identifies the person or the account.
     */
    fun diagnostics(context: Context): String {
        val crash = lastCrash(context)
        val start = lastStartMillis(context)
        return buildString {
            appendLine(context.getString(R.string.diagnostics_header))
            appendLine("last_crash: " + (crash?.let { "${it.kind} at ${it.atMillis}" } ?: "none"))
            appendLine("last_start_ms: " + (start?.toString() ?: "not measured"))
        }
    }
}
