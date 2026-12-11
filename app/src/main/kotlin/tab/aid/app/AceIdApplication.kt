package tab.aid.app

import android.app.Application
import tab.aid.app.di.AppContainer
import tab.aid.app.di.DefaultAppContainer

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
        container = DefaultAppContainer(this)
    }
}
