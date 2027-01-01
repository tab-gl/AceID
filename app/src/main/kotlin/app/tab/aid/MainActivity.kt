package app.tab.aid

import app.tab.aid.notify.PendingNavigation
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tab.aid.di.AppContainer
import app.tab.aid.notify.SignInApprovedNotifier
import app.tab.aid.ui.AceIdApp
import app.tab.aid.ui.AppViewModel

/**
 * The single Activity.
 *
 * Why `FragmentActivity`: the Ace ID SDK takes a `FragmentActivity` for both the
 * Custom Tab handoff and the biometric prompt (its `BiometricPrompt` and
 * `CustomTabsIntent` calls need one). Everything visual is Compose.
 *
 * The OIDC redirect arrives here through `onNewIntent` (the Activity is
 * `singleTask` with the custom scheme registered in the manifest) and is handed
 * to the ViewModel exactly once, so a recreated Activity cannot replay a code.
 */
class MainActivity : FragmentActivity() {

    private val container: AppContainer by lazy { (application as AceIdApplication).container }

    private val viewModel: AppViewModel by viewModels {
        AppViewModel.factory(container, SignInApprovedNotifier(applicationContext))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The splash screen (Theme.AceId.Starting) is installed before super.onCreate so
        // the launch window is the Ace ID mark, not a blank one.
        val splashScreen = installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Hold it while the stored session is read: the first frame the user sees is the
        // sign-in screen or the app, never an empty launch window in between.
        splashScreen.setKeepOnScreenCondition { viewModel.state.value.launching }
        container.activityProvider.attach(this)
        // A cold start can itself be the OIDC callback.
        consumeRedirect(intent)
        // Not on recreation: the same intent is delivered again and would re-navigate.
        if (savedInstanceState == null) consumeAlert(intent)
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            AceIdApp(
                container = container,
                appViewModel = viewModel,
                appState = state,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeRedirect(intent)
        consumeAlert(intent)
    }

    override fun onStart() {
        super.onStart()
        container.activityProvider.attach(this)
    }

    /**
     * The user may come back from the Custom Tab without finishing (Back, or a closed
     * tab). Refreshing pending sign-in state here is what stops the button from waiting
     * forever on an authorization nobody is completing.
     */
    override fun onResume() {
        super.onResume()
        viewModel.onReturnedToForeground()
    }

    override fun onStop() {
        container.activityProvider.detach(this)
        super.onStop()
    }

    private fun consumeAlert(intent: Intent?) {
        if (intent?.getBooleanExtra(PendingNavigation.EXTRA_OPEN_ACTIVITY, false) == true) {
            PendingNavigation.activity.value = true
        }
    }

    private fun consumeRedirect(intent: Intent?) {
        val data = intent?.data ?: return
        // Only the registered redirect is forwarded; anything else is ignored so a
        // crafted deep link cannot feed arbitrary URIs to the token exchange. The rule lives
        // in OAuthRedirect so the tests exercise the same code this Activity runs.
        if (!OAuthRedirect.matches(data, BuildConfig.ACE_ID_REDIRECT_URI)) return
        viewModel.handleRedirect(data.toString())
        // Consume it so a configuration change or process restore cannot re-run it.
        intent.data = null
    }
}
