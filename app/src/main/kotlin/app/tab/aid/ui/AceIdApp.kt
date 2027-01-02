package app.tab.aid.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import android.os.Process
import android.os.SystemClock
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.tab.aid.CrashGuard
import app.tab.aid.R
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tab.aid.ui.onboarding.OnboardingGate
import app.tab.aid.ui.signin.DeviceCodeSheet
import app.tab.aid.ui.signin.DeviceCodeViewModel
import app.tab.aid.di.AppContainer
import app.tab.aid.ui.AppViewModel.AppEvent
import tab.aid.core.AppPreferences
import tab.aid.core.SessionStatus
import tab.aid.core.ThemeChoice
import tab.aid.design.AceIdTheme
import tab.aid.design.AceShapeMedium
import tab.aid.design.AceTheme
import tab.aid.design.AceTypeScale

/**
 * Root composable: theme selection, the session gate, and the signed-in shell.
 *
 * The gate is intentionally binary and explicit — launch splash, sign-in, or the
 * app — because the Ace ID SDK's four session states need different surfaces and
 * silently treating "expired" as "signed out" hides a recoverable situation.
 */
@Composable
fun AceIdApp(
    container: AppContainer,
    appViewModel: AppViewModel,
    appState: AppViewModel.UiState,
) {
    val preferences by container.preferencesRepository.preferences.collectAsStateWithLifecycle(
        initialValue = AppPreferences(),
    )
    val dark = when (preferences.theme) {
        ThemeChoice.Dark -> true
        ThemeChoice.Light -> false
        ThemeChoice.System -> androidx.compose.foundation.isSystemInDarkTheme()
    }

    AceIdTheme(darkTheme = dark) {
        // The haptics preference is honoured through one provider, so a screen cannot
        // vibrate with the switch off and no screen has to remember to ask.
        CompositionLocalProvider(LocalDeveloperMode provides preferences.developerMode) {
        ProvideHaptics(enabled = preferences.hapticsEnabled) {
            val haptics = LocalHaptics.current
            // A completed sign-in is the one moment worth a confirmation beat. It is
            // driven by the session state rather than the button, so it also fires when
            // the session arrives from a restored redirect.
            var wasSignedIn by remember { mutableStateOf(false) }
            LaunchedEffect(appState.status) {
                val signedIn = appState.status is SessionStatus.SignedIn
                if (signedIn && !wasSignedIn) haptics.confirm()
                wasSignedIn = signedIn
            }
            val snackbarHostState = remember { SnackbarHostState() }
            val context = LocalContext.current
            // Read in composition, not inside the effect: LocalContext.current is not
            // configuration-aware, so a string read from it there can go stale (lint).
            val crashRecovered = stringResource(R.string.crash_recovered)
            // Error boundary (production checklist 39): the last run died, so say so once
            // instead of pretending nothing happened. The crash record is local only.
            LaunchedEffect(Unit) {
                runCatching {
                    val elapsed = SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()
                    CrashGuard.recordStart(context, elapsed)
                }
                val crash = CrashGuard.lastCrash(context)
                if (crash != null) {
                    CrashGuard.clearCrash(context)
                    snackbarHostState.showSnackbar(
                        message = crashRecovered,
                        duration = SnackbarDuration.Long,
                    )
                }
            }
            // One collector, routed by surface. Before this, the sign-in screen also
            // collected the same flow, so a rejected sign-in appeared twice: once inline
            // and once as a snackbar. Messages now land where the user is looking.
            val signedIn = appState.status is SessionStatus.SignedIn && !appState.misconfigured
            var signInMessage by remember { mutableStateOf<String?>(null) }
            // A notice from an earlier signed-out state must not reappear after signing out
            // later (for example a stale "finish in browser" prompt after a cold-start
            // callback).
            LaunchedEffect(signedIn) {
                if (signedIn) signInMessage = null
            }
            // The identity the shell's screens are allowed to show. Empty while signed out,
            // so the key changes on both sign-out and a switch to someone else.
            val signedInSubject = (appState.status as? SessionStatus.SignedIn)?.account?.subject.orEmpty()
            // The collector outlives individual states, so it must read the current one
            // rather than the value captured when it started. Keying the effect on
            // signedIn instead would cancel the collection mid-message and lose it.
            val signedInNow by rememberUpdatedState(signedIn)
            // Resolved here, where the resources are: the view model emits kinds, not
            // sentences, so the wording follows the device language.
            val failureCopy = FailureCopy.fromResources()
            val eventCopy = EventCopy.fromResources()
            LaunchedEffect(failureCopy, eventCopy) {
                appViewModel.messages.collect { event ->
                    val message = when (event) {
                        is AppEvent.Done -> eventCopy.done(event)
                        AppEvent.SignInAbandoned -> eventCopy.signInAbandoned
                        // The sign-in did not complete, but the user is now signed out and
                        // looking at the sign-in screen, so this belongs where they are.
                        AppEvent.RedirectRejected -> eventCopy.redirectRejected
                        // Configuration and Unknown carry their producer's own text; the
                        // rest are worded here, where the resources are.
                        is AppEvent.Failed -> failureCopy.messageFor(event.kind)
                            ?: event.detail
                            ?: failureCopy.unknown
                        is AppEvent.Message -> event.text
                    }
                    val completionEvent = event is AppEvent.Done &&
                        event != AppEvent.Done.FinishSignInInBrowser
                    if (signedInNow || completionEvent) {
                        // Completion events can arrive just before Compose observes the
                        // StateFlow update. Their semantic destination is the snackbar,
                        // not an inline notice that could reappear on the next sign-out.
                        signInMessage = null
                        snackbarHostState.showSnackbar(message = message, duration = SnackbarDuration.Short)
                        appViewModel.clearMessage()
                    } else {
                        signInMessage = message
                    }
                }
            }

            Box(Modifier.fillMaxSize()) {
                when {
                    appState.launching -> LaunchScreen()

                    appState.status is SessionStatus.SignedIn && !appState.misconfigured ->
                        BiometricGate(container = container) {
                            // Keyed to the signed-in subject. ViewModels inside the shell
                            // belong to the NavHost's ViewModelStore, which outlives a
                            // sign-out that never leaves this composition (a rejected token,
                            // say). Without this key, signing in as a different person could
                            // reuse the previous account's HomeViewModel — its entries and
                            // its cached name — until the next refresh. Changing the key
                            // clears that store, so a switch starts every screen empty.
                            key(signedInSubject) {
                                OnboardingGate(store = container.onboardingStore) {
                                    SignedInShell(
                                        container = container,
                                        appViewModel = appViewModel,
                                        appState = appState,
                                    )
                                }
                            }
                        }

                    else -> SignInRoute(
                        container = container,
                        appViewModel = appViewModel,
                        appState = appState,
                        message = signInMessage,
                        onMessageChange = { signInMessage = it },
                    )
                }

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 96.dp),
                    snackbar = { data ->
                        Snackbar(
                            containerColor = AceTheme.palette.ink,
                            contentColor = AceTheme.palette.background,
                            shape = AceShapeMedium,
                        ) {
                            Text(text = data.visuals.message, style = AceTypeScale.Small)
                        }
                    },
                )
            }
        }
        }
    }
}

@Composable
private fun SignInRoute(
    container: AppContainer,
    appViewModel: AppViewModel,
    appState: AppViewModel.UiState,
    message: String?,
    onMessageChange: (String?) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val haptics = LocalHaptics.current
    // The device-code flow: one ViewModel for the sheet, a future full-screen surface and
    // a background continuation alike. Dismissing the sheet leaves the poll running.
    val deviceViewModel: DeviceCodeViewModel = viewModel(
        factory = AppViewModel.screenFactory { DeviceCodeViewModel(container.sessionRepository) },
    )
    val deviceState by deviceViewModel.state.collectAsStateWithLifecycle()
    var showDeviceSheet by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(deviceState.done) {
        if (deviceState.done) showDeviceSheet = false
    }
    // The message was replayed into this screen and is now state the user can dismiss,
    // so the flow's replay slot is released rather than held for the next visit.
    LaunchedEffect(message) {
        if (message != null) appViewModel.clearMessage()
    }
    app.tab.aid.ui.signin.SignInScreen(
        signingIn = appState.signingIn,
        misconfigured = appState.misconfigured,
        issuer = appViewModel.config.issuer,
        message = message,
        onSignIn = { hint ->
            onMessageChange(null)
            haptics.tick()
            appViewModel.signIn(hint)
        },
        onDismissMessage = { onMessageChange(null) },
        onOpenUrl = { url -> runCatching { uriHandler.openUri(url) } },
        onSignInWithCode = {
            onMessageChange(null)
            haptics.tick()
            showDeviceSheet = true
            deviceViewModel.start()
        },
    )

    if (appState.offerSignInSheet && !appState.signingIn && !showDeviceSheet) {
        val base = appViewModel.config.issuer.trimEnd('/')
        app.tab.aid.ui.signin.SignInSheet(
            onBrowser = {
                onMessageChange(null)
                haptics.tick()
                appViewModel.dismissSignInSheet()
                appViewModel.signIn(null)
            },
            onCode = {
                onMessageChange(null)
                haptics.tick()
                appViewModel.dismissSignInSheet()
                showDeviceSheet = true
                deviceViewModel.start()
            },
            onCreate = {
                appViewModel.dismissSignInSheet()
                runCatching { uriHandler.openUri("$base/register") }
            },
            onMore = { appViewModel.dismissSignInSheet() },
            onDismiss = { appViewModel.dismissSignInSheet() },
        )
    }

    if (showDeviceSheet) {
        DeviceCodeSheet(
            state = deviceState,
            onCopy = { haptics.tick() },
            onOpenBrowser = { url -> runCatching { uriHandler.openUri(url) } },
            onNewCode = { deviceViewModel.restart() },
            onCancel = {
                deviceViewModel.cancel()
                showDeviceSheet = false
            },
            onDismiss = { showDeviceSheet = false },
        )
    }
}
