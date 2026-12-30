package tab.aid.app.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import tab.aid.app.R
import tab.aid.app.di.AppContainer
import tab.aid.app.ui.activity.ActivityScreen
import tab.aid.app.ui.activity.ActivityViewModel
import tab.aid.app.ui.applications.ApplicationsScreen
import tab.aid.app.ui.applications.ApplicationsViewModel
import tab.aid.app.ui.home.HomeScreen
import tab.aid.app.ui.home.HomeViewModel
import tab.aid.app.ui.identity.IdentityScreen
import tab.aid.app.ui.identity.IdentityViewModel
import tab.aid.app.ui.security.SecurityScreen
import tab.aid.app.ui.security.SecurityViewModel
import tab.aid.app.ui.settings.SettingsScreen
import tab.aid.app.ui.settings.SettingsViewModel
import tab.aid.design.AceBackdrop
import tab.aid.design.AceBottomBar
import tab.aid.design.AceCircleShape
import tab.aid.design.AceGlassSurface
import tab.aid.design.AceIconButton
import tab.aid.design.AceMark
import tab.aid.design.AceNavItem
import tab.aid.design.AceSymbols
import tab.aid.design.AceTheme
import tab.aid.design.aceGlassSource
import tab.aid.design.rememberAceGlassBackdrop

/** The four primary destinations, mirroring the Ace ID product's own areas. */
object Routes {
    const val HOME = "home"
    const val IDENTITY = "identity"
    const val SECURITY = "security"
    const val APPLICATIONS = "applications"
    const val ACTIVITY = "activity"
    const val SETTINGS = "settings"
}

/**
 * The navigation labels, built inside a composable so they come from resources. A top-level
 * `val` cannot call `stringResource`, which is how four English words ended up living in the
 * shell after the screen pass had declared the extraction finished.
 */
@Composable
private fun navItems(): List<AceNavItem> = listOf(
    AceNavItem(Routes.HOME, stringResource(R.string.nav_home), AceSymbols.Home),
    AceNavItem(Routes.IDENTITY, stringResource(R.string.nav_identity), AceSymbols.User),
    AceNavItem(Routes.SECURITY, stringResource(R.string.nav_security), AceSymbols.Shield),
    AceNavItem(Routes.APPLICATIONS, stringResource(R.string.nav_applications), AceSymbols.Grid),
)

@Composable
fun LaunchScreen() {
    AceBackdrop(modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AceMark(size = 56.dp, tint = AceTheme.palette.ink)
        }
    }
}

/**
 * Signed-in shell.
 *
 * A docked navigation strip over an edge-to-edge paper backdrop, with Settings
 * reached from the header action rather than the bar: Settings is a device-level
 * sub-screen, not one of the product's identity surfaces, so it stays off the bar.
 */
@Composable
fun SignedInShell(
    container: AppContainer,
    appViewModel: AppViewModel,
    appState: AppViewModel.UiState,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    // One dashboard ViewModel for the shell, so a quiet re-check can be triggered from
    // navigation itself and Home's state survives the tab switches that caused it.
    val homeViewModel: HomeViewModel = viewModel(
        factory = AppViewModel.screenFactory { HomeViewModel(container.accountRepository, container.sessionRepository) },
    )
    // Coming back to Overview is the moment a change made in the browser would be
    // noticed; without this the screen kept a stale name until a pull-to-refresh.
    LaunchedEffect(currentRoute) {
        if (currentRoute == Routes.HOME) homeViewModel.refreshQuietly()
    }

    // The recording the liquid-glass surfaces above the content refract (AceGlass.kt).
    // Only the NavHost is recorded: if the floating bar were inside the source it would
    // refract itself.
    val glassBackdrop = rememberAceGlassBackdrop()
    // The transition lambdas are not composable, so the two specs are read here and
    // captured by them.
    // The web's page transition, token for token: 220 ms on cubic-bezier(.22, 1, .36, 1),
    // the new page rising 8dp and fading in, the old one lifting 6dp and fading out
    // (tokens.css @view-transition). A tab switch therefore moves the way the site does.
    val pageEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val pageFade = tween<Float>(durationMillis = 220, easing = pageEasing)
    val pageSlide = tween<androidx.compose.ui.unit.IntOffset>(durationMillis = 220, easing = pageEasing)
    val riseIn = with(LocalDensity.current) { 8.dp.roundToPx() }
    val liftOut = with(LocalDensity.current) { 6.dp.roundToPx() }

    AceBackdrop(modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                modifier = Modifier
                    .fillMaxSize()
                    .aceGlassSource(glassBackdrop),
                // Material 3 Expressive motion: the incoming screen fades in on the effects
                // spec while it scales up on the spatial spring, so a tab switch reads as
                // one object arriving rather than a crossfade.
                enterTransition = {
                    fadeIn(animationSpec = pageFade) +
                        slideInVertically(animationSpec = pageSlide) { riseIn }
                },
                exitTransition = {
                    fadeOut(animationSpec = pageFade) +
                        slideOutVertically(animationSpec = pageSlide) { -liftOut }
                },
                popEnterTransition = {
                    fadeIn(animationSpec = pageFade) +
                        slideInVertically(animationSpec = pageSlide) { riseIn }
                },
                popExitTransition = {
                    fadeOut(animationSpec = pageFade) +
                        slideOutVertically(animationSpec = pageSlide) { -liftOut }
                },
            ) {
                composable(Routes.HOME) {
                    val viewModel = homeViewModel
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    // A rejected token means the session is over; return to sign-in
                    // instead of showing an error the user cannot act on here.
                    LaunchedEffect(state.sessionEnded) {
                        if (state.sessionEnded) {
                            appViewModel.notifySessionEnded()
                            appViewModel.signOutLocally()
                        }
                    }
                    ScreenScaffold {
                        HomeScreen(
                            state = state,
                            onOpenIdentity = { navController.navigateSingleTop(Routes.IDENTITY) },
                            onOpenApplications = { navController.navigateSingleTop(Routes.APPLICATIONS) },
                            onOpenSecurity = { navController.navigateSingleTop(Routes.SECURITY) },
                            onOpenActivity = { navController.navigateSingleTop(Routes.ACTIVITY) },
                            onRetry = viewModel::load,
                            onRefresh = viewModel::refresh,
                        )
                    }
                }

                composable(Routes.IDENTITY) {
                    val viewModel: IdentityViewModel = viewModel(
                        factory = AppViewModel.screenFactory { IdentityViewModel(container.sessionRepository, container.accountRepository) },
                    )
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    ScreenScaffold {
                        IdentityScreen(
                            state = state,
                            onRefresh = viewModel::refresh,
                            onOpenEditor = viewModel::openEditor,
                            onCloseEditor = viewModel::closeEditor,
                            onSave = viewModel::save,
                        )
                    }
                }

                composable(Routes.SECURITY) {
                    val uriHandler = LocalUriHandler.current
                    val viewModel: SecurityViewModel = viewModel(
                        factory = AppViewModel.screenFactory { SecurityViewModel(container.sessionRepository, container.accountRepository) },
                    )
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    ScreenScaffold {
                        SecurityScreen(
                            state = state,
                            issuer = viewModel.issuer,
                            lastSeenAgeMinutes = viewModel::lastSeenAgeMinutes,
                            onRefresh = viewModel::refresh,
                            onOpenIdentityWeb = { uriHandler.openUri(ACCOUNT_URL) },
                            onReauthenticate = appViewModel::reauthenticate,
                            reauthenticating = appState.signingIn,
                        )
                    }
                }

                composable(Routes.APPLICATIONS) {
                    val viewModel: ApplicationsViewModel = viewModel(
                        factory = AppViewModel.screenFactory { ApplicationsViewModel(container.accountRepository) },
                    )
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    LaunchedEffect(state.sessionEnded) {
                        if (state.sessionEnded) appViewModel.signOutLocally()
                    }
                    ScreenScaffold {
                        ApplicationsScreen(
                            state = state,
                            onQueryChange = viewModel::onQueryChange,
                            onRefresh = viewModel::refresh,
                        )
                    }
                }

                composable(Routes.ACTIVITY) {
                    val viewModel: ActivityViewModel = viewModel(
                        factory = AppViewModel.screenFactory { ActivityViewModel(container.accountRepository) },
                    )
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    LaunchedEffect(state.sessionEnded) {
                        if (state.sessionEnded) appViewModel.signOutLocally()
                    }
                    ScreenScaffold(showBar = false) {
                        val uriHandler = LocalUriHandler.current
                        ActivityScreen(
                            state = state,
                            onBack = { navController.popBackStack() },
                            onRefresh = viewModel::refresh,
                            onLoadMore = viewModel::loadMore,
                            onOpenWeb = { uriHandler.openUri(ACTIVITY_URL) },
                        )
                    }
                }

                composable(Routes.SETTINGS) {
                    // isSupported() queries the keyguard and hardware; the composable
                    // body runs on every recomposition, so the answer is remembered. The
                    // factory below captures it once for the ViewModel too.
                    // LocalActivity hands back the Activity that hosts this composition
                    // (null in a preview or a test that never attached one). Casting
                    // LocalContext instead compiles, but the Context in a Compose tree is
                    // often a ContextWrapper around the Activity, and the cast then fails
                    // silently - which here would mean "biometrics unavailable" on a device
                    // that has them.
                    val fragmentActivity = LocalActivity.current as? FragmentActivity
                    val biometricAvailable = remember(fragmentActivity) {
                        fragmentActivity?.let {
                            runCatching { tab.aid.sdk.AidBiometricUnlock.isSupported(it) }
                                .getOrDefault(false)
                        } ?: false
                    }
                    val viewModel: SettingsViewModel = viewModel(
                        factory = AppViewModel.screenFactory {
                            SettingsViewModel(
                                preferences = container.preferencesRepository,
                                config = container.environment.config,
                                biometricAvailable = biometricAvailable,
                                onSignOut = appViewModel::signOut,
                            )
                        },
                    )
                    val preferences by viewModel.state.collectAsStateWithLifecycle()
                    ScreenScaffold(showBar = false) {
                        val uriHandler = LocalUriHandler.current
                        SettingsScreen(
                            onBack = { navController.popBackStack() },
                            preferences = preferences,
                            config = viewModel.config,
                            biometricAvailable = biometricAvailable,
                            onSetTheme = viewModel::setTheme,
                            onSetHaptics = viewModel::setHaptics,
                            onSetBiometricLock = viewModel::setBiometricLock,
                            onSignOut = {
                                navController.popBackStack(Routes.HOME, inclusive = false)
                                appViewModel.signOut()
                            },
                            onOpenPrivacy = { uriHandler.openUri(PRIVACY_URL) },
                            onOpenTerms = { uriHandler.openUri(TERMS_URL) },
                            onOpenIdentityWeb = { uriHandler.openUri(ACCOUNT_URL) },
                            onOpenDeleteId = { uriHandler.openUri(DELETE_ID_URL) },
                        )
                    }
                }
            }

            // Settings entry point, top-right of the primary screens. It floats over the
            // page, so it is a glass circle: the gear sits on a surface that refracts the
            // content scrolling under it.
            if (currentRoute != Routes.SETTINGS && currentRoute != Routes.ACTIVITY) {
                AceGlassSurface(
                    backdrop = glassBackdrop,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .systemBarsPadding()
                        .padding(top = 8.dp, end = AceTheme.spacing.screenGutter),
                    shape = AceCircleShape,
                ) {
                    SettingsAffordance(
                        onClick = { navController.navigateSingleTop(Routes.SETTINGS) },
                    )
                }
            }

            // The floating bar. Hidden on sub-screens, which is where Settings and
            // Activity live.
            if (currentRoute != Routes.SETTINGS && currentRoute != Routes.ACTIVITY) {
                AceBottomBar(
                    items = navItems(),
                    currentRoute = currentRoute,
                    onNavigate = { item -> navController.navigateSingleTop(item.route) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = AceTheme.spacing.card, vertical = AceTheme.spacing.step),
                    backdrop = glassBackdrop,
                )
            }
        }
    }
}

/**
 * Shared screen padding.
 *
 * The bar is docked to the bottom edge (as the product's own navigation strip is),
 * drawn with a 1dp top border, and padded by the navigation inset; content therefore
 * reserves its height (56dp) plus breathing room. Screens that draw their own
 * headings still start below the system bars.
 */
@Composable
private fun ScreenScaffold(
    showBar: Boolean = true,
    content: @Composable () -> Unit,
) {
    val bottomReserve = if (showBar) 72.dp else 24.dp
    // Sub-screens draw their own back row and heading, so they do not need to clear the
    // top-right Settings button the primary screens carry.
    val topReserve = if (showBar) 56.dp else 8.dp
    Box(
        Modifier
            .fillMaxSize()
            .systemBarsPadding(),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(top = topReserve, bottom = bottomReserve),
        ) {
            content()
        }
    }
}

/**
 * Settings is not a primary destination (matching the product's phone shell,
 * where it lives behind the profile affordance). It is a 48dp hairline button.
 */
@Composable
private fun SettingsAffordance(onClick: () -> Unit, modifier: Modifier = Modifier) {
    AceIconButton(
        symbol = AceSymbols.Gear,
        contentDescription = stringResource(R.string.shell_open_settings),
        onClick = onClick,
        modifier = modifier,
    )
}

/**
 * Navigates only when the destination is not already the current one, and never while a
 * transition is in flight.
 *
 * Without the second guard, tapping two destinations quickly calls navigate() twice.
 * Each call pops back to the start destination, so the first tap's screen is popped
 * mid-animation and the bar's selection can end up disagreeing with the visible screen.
 * The current entry is only RESUMED between transitions, which makes it the correct
 * gate for "may I start another navigation".
 */
private fun NavHostController.navigateSingleTop(route: String) {
    if (currentDestination?.route == route) return
    val settled = currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED
    if (!settled) return
    navigate(route) {
        popUpTo(graph.startDestinationId) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}


/*
 * Only pages the product documents are linked. `/privacy` and `/terms` are listed at
 * identity.ace-base.cc/llms.txt; `/me/activity` is the documented Activity page. There
 * is no documented per-factor management page, so the app links to the account's own
 * landing surface (`/me`) rather than inventing a `/id/security` path.
 */
private const val PRIVACY_URL = "https://identity.ace-base.cc/privacy"
private const val TERMS_URL = "https://identity.ace-base.cc/terms"
private const val DELETE_ID_URL = "https://identity.ace-base.cc/delete-my-id"
private const val ACCOUNT_URL = "https://identity.ace-base.cc/me"
private const val ACTIVITY_URL = "https://identity.ace-base.cc/me/activity"
