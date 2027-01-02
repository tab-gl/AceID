package app.tab.aid.di

import android.content.Context
import androidx.fragment.app.FragmentActivity
import app.tab.aid.BuildConfig
import app.tab.aid.ui.DataStoreSilentSignInGate
import app.tab.aid.ui.onboarding.OnboardingStore
import app.tab.aid.ui.SilentSignInGate
import tab.aid.core.AccountRepository
import tab.aid.core.AceIdConfig
import tab.aid.core.ClaimCache
import tab.aid.core.PreferencesRepository
import tab.aid.core.SessionRepository
import tab.aid.data.AceAccountRepository
import tab.aid.data.AceIdSdkSessionRepository
import tab.aid.data.AceIdSdkSessionRepository.Companion.defaultSdk
import tab.aid.data.Environment
import tab.aid.data.api.ApiFactory
import tab.aid.data.preferences.DataStorePreferencesRepository
import java.util.concurrent.atomic.AtomicReference

/**
 * The dependency graph.
 *
 * Chosen over an annotation processor because the graph is small and the wiring
 * is easier to read in one file than to infer from generated code. Every
 * dependency is constructor-injected; this object is only the composition root.
 */
interface AppContainer {
    val environment: Environment
    val sessionRepository: SessionRepository
    val accountRepository: AccountRepository
    val preferencesRepository: PreferencesRepository

    /**
     * One claim cache for the process. Every screen reads the account through it, so
     * walking the shell costs one fetch instead of one per screen.
     */
    val claims: ClaimCache

    /** The SDK needs an Activity to present the Custom Tab for sign-in. */
    val activityProvider: ActivityProvider

    /** Rate-limits the launch-time silent sign-in that reuses the browser's session. */
    val silentSignInGate: SilentSignInGate

    /** Whether the welcome tour has been seen once. */
    val onboardingStore: OnboardingStore
}

/**
 * Tracks the current Activity without leaking it: the Activity registers on
 * start and clears itself on stop.
 */
class ActivityProvider {
    private val current = AtomicReference<FragmentActivity?>(null)

    fun attach(activity: FragmentActivity) = current.set(activity)
    fun detach(activity: FragmentActivity) = current.compareAndSet(activity, null)
    fun current(): FragmentActivity? = current.get()
}

class DefaultAppContainer(context: Context) : AppContainer {

    private val appContext = context.applicationContext

    override val environment: Environment = Environment(
        issuer = BuildConfig.ACE_ID_ISSUER,
        clientId = BuildConfig.ACE_ID_CLIENT_ID,
        redirectUri = BuildConfig.ACE_ID_REDIRECT_URI,
    )

    override val activityProvider = ActivityProvider()

    override val silentSignInGate: SilentSignInGate by lazy {
        DataStoreSilentSignInGate(appContext)
    }

    override val onboardingStore: OnboardingStore by lazy { OnboardingStore(appContext) }

    override val claims = ClaimCache()

    private val httpClient by lazy { ApiFactory.okHttpClient(debug = BuildConfig.DEBUG) }

    private val api by lazy { ApiFactory.create(environment.issuer, httpClient) }

    override val sessionRepository: SessionRepository by lazy {
        AceIdSdkSessionRepository(
            appContext = appContext,
            activityProvider = { activityProvider.current() },
            // The redirect URI is the single source of truth held by `environment` (sourced
            // from BuildConfig.ACE_ID_REDIRECT_URI), so no per-build derivation is needed here.
            config = environment.config,
            api = api,
            sdkFactory = ::defaultSdk,
            claims = claims,
        )
    }

    override val accountRepository: AccountRepository by lazy {
        AceAccountRepository(
            api = api,
            tokenProvider = { sessionRepository.accessToken() },
            claims = claims,
        )
    }

    override val preferencesRepository: PreferencesRepository by lazy {
        DataStorePreferencesRepository(appContext)
    }
}

/** The configuration is exposed for diagnostics screens and error messages. */
val AppContainer.config: AceIdConfig get() = environment.config
