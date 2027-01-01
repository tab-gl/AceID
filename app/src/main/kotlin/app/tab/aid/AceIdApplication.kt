package app.tab.aid

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.StrictMode
import app.tab.aid.BuildConfig
import app.tab.aid.di.AppContainer
import app.tab.aid.notify.AceForeground
import app.tab.aid.notify.ActivityCheckWorker
import app.tab.aid.di.DefaultAppContainer

/**
 * Application entry point. Owns the single dependency graph.
 *
 * Keeping the container here (rather than a service locator reached from
 * arbitrary code) means every ViewModel receives its dependencies through its
 * factory, which is what makes them unit-testable without Android.
 */
class AceIdApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            // Debug builds log (never crash) when the main thread does disk or network I/O,
            // or when a closable leaks: the cheapest way to find the hangs and leaks that
            // show up as ANRs and jank in release (checklist 65, 73).
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().build(),
            )
            StrictMode.setVmPolicy(
                StrictMode.VmPolicy.Builder()
                    .detectLeakedClosableObjects()
                    .detectLeakedSqlLiteObjects()
                    .penaltyLog()
                    .build(),
            )
        }
        container = DefaultAppContainer(this)
        // The error boundary: records a crash the previous run did not survive so the next
        // launch can say so (production checklist 39). It never swallows the exception.
        CrashGuard.install(this)
        // The periodic sign-in check is scheduled once; the worker itself does nothing
        // while the preference is off, so there is no need to schedule and cancel it as
        // the switch moves. Guarded: on a device WorkManager's initializer has already run
        // (it is an androidx.startup provider), but a unit test that instantiates the
        // Application has no initializer and getInstance() throws. Losing the schedule in
        // that case costs nothing; crashing the process would.
        runCatching { ActivityCheckWorker.schedule(this) }
        // "Is the app in front of the person right now": a device sign-in approved while
        // the app is in the background posts a notification, one approved in view does not.
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) = AceForeground.onActivityStarted()
            override fun onActivityStopped(activity: Activity) = AceForeground.onActivityStopped()
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}
