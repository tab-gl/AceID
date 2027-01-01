package app.tab.aid.ui

import app.tab.aid.notify.PendingNavigation
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import tab.aid.core.AccountPage
import app.tab.aid.ui.account.AccountPageViewModel
import app.tab.aid.ui.account.AccountPageScreen
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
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
import app.tab.aid.R
import app.tab.aid.CrashGuard
import app.tab.aid.DataExport
import app.tab.aid.di.AppContainer
import app.tab.aid.ui.activity.ActivityScreen
import app.tab.aid.ui.activity.ActivityViewModel
import app.tab.aid.ui.applications.ApplicationsScreen
import app.tab.aid.ui.applications.ApplicationsViewModel
import app.tab.aid.ui.home.HomeScreen
import app.tab.aid.ui.home.HomeViewModel
import app.tab.aid.ui.identity.IdentityScreen
import app.tab.aid.ui.identity.IdentityViewModel
import app.tab.aid.ui.scan.ScanScreen
import app.tab.aid.ui.scan.ScanViewModel
import app.tab.aid.ui.security.SecurityScreen
import app.tab.aid.ui.security.SecurityViewModel
import app.tab.aid.ui.settings.SettingsScreen
import app.tab.aid.ui.settings.SettingsViewModel
import tab.aid.design.AceBackdrop
import tab.aid.design.AceBottomBar
import tab.aid.design.AceCircleShape
import tab.aid.design.AceGlassSurface
import tab.aid.design.AceIconButton
import tab.aid.design.AceMark
import tab.aid.design.AceNavItem
import tab.aid.design.AceScanFab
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
    const val SCAN = "scan"
}

private val PRIMARY_ROUTES = setOf(Routes.HOME, Routes.IDENTITY, Routes.SECURITY, Routes.APPLICATIONS)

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

    // A tapped sign-in alert lands on Activity, where the event it announced is.
    val openActivity by PendingNavigation.activity.collectAsStateWithLifecycle()
    LaunchedEffect(openActivity) {
        if (openActivity) {
            PendingNavigation.activity.value = false
            navController.navigate(Routes.ACTIVITY) { launchSingleTop = true }
        }
    }

    // The recording the liquid-glass surfaces above the content refract (AceGlass.kt).
    // Only the NavHost is recorded: if the floating bar were inside the source it would
    // refract itself.
    val glassBackdrop = rememberAceGlassBackdrop()
    val haptics = LocalHaptics.current
    // The transition lambdas are not composable, so the specs are read here and captured
    // by them. Snappy, not showy: the page moves 14dp and swells from 96% on a stiff
    // spring (520), so the whole switch settles in about 250 ms instead of drifting in
    // over half a second, and the fade is short enough not to blur the arrival. The
    // scale keeps a little under-damping (0.68) — the hair of overshoot is what reads as
    // soft rather than as a slide, without the wobble a looser spring gives.
    val pageEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val pageFade = tween<Float>(durationMillis = 160, easing = pageEasing)
    val pageSlide = spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.82f, stiffness = 520f)
    val pageScale = spring<Float>(dampingRatio = 0.68f, stiffness = 560f)
    val riseIn = with(LocalDensity.current) { 14.dp.roundToPx() }
    val liftOut = with(LocalDensity.current) { 10.dp.roundToPx() }

    // The scan FAB shows its label until the page is scrolled down, then collapses.
    var fabExpanded by remember { mutableStateOf(true) }
    LaunchedEffect(currentRoute) { fabExpanded = true }
    val fabScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -2f) fabExpanded = false else if (available.y > 2f) fabExpanded = true
                return Offset.Zero
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        // What the glass surfaces refract. The recording covers the *paper as well as the
        // page*: with only the NavHost recorded, the graph paper was not in the layer and
        // the lens had nothing but flat white cards to bend, which is why the capsules
        // read as opaque white pills. Recording the backdrop puts the grid lines behind
        // the glass, and they visibly bend through the rim.
        Box(Modifier.fillMaxSize().aceGlassSource(glassBackdrop)) {
            AceBackdrop(modifier = Modifier.fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = Routes.HOME,
                    modifier = Modifier.fillMaxSize().nestedScroll(fabScroll),
                // Material 3 Expressive motion: the incoming screen fades in on the effects
                // spec while it scales up on the spatial spring, so a tab switch reads as
                // one object arriving rather than a crossfade.
                enterTransition = {
                    fadeIn(animationSpec = pageFade) +
                        slideInVertically(animationSpec = pageSlide) { riseIn } +
                        scaleIn(initialScale = 0.96f, animationSpec = pageScale)
                },
                exitTransition = {
                    fadeOut(animationSpec = pageFade) +
                        slideOutVertically(animationSpec = pageSlide) { -liftOut } +
                        scaleOut(targetScale = 1.02f, animationSpec = pageScale)
                },
                popEnterTransition = {
                    fadeIn(animationSpec = pageFade) +
                        slideInVertically(animationSpec = pageSlide) { riseIn } +
                        scaleIn(initialScale = 0.96f, animationSpec = pageScale)
                },
                popExitTransition = {
                    fadeOut(animationSpec = pageFade) +
                        slideOutVertically(animationSpec = pageSlide) { -liftOut } +
                        scaleOut(targetScale = 1.02f, animationSpec = pageScale)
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
                    ScreenScaffold(refreshing = state.refreshing, onRefresh = viewModel::refresh) {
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
                    ScreenScaffold(refreshing = state.refreshing, onRefresh = viewModel::refresh) {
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
                    ScreenScaffold(refreshing = state.refreshing, onRefresh = viewModel::refresh) {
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
                    ScreenScaffold(refreshing = state.refreshing, onRefresh = viewModel::refresh) {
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
                    ScreenScaffold(showBar = false, refreshing = state.refreshing, onRefresh = viewModel::refresh) {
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

                composable(Routes.SCAN) {
                    val viewModel: ScanViewModel = viewModel(
                        factory = AppViewModel.screenFactory {
                            ScanViewModel(container.accountRepository, container.environment.issuer)
                        },
                    )
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    // Full screen: the camera is the page, and the approval sheet floats
                    // over it. No ScreenScaffold, so the preview runs edge to edge.
                    ScanScreen(
                        state = state,
                        onClose = { navController.popBackStack() },
                        onScanned = viewModel::onScanned,
                        onCodeChange = viewModel::onCodeChange,
                        onApprove = viewModel::approve,
                        onDeny = viewModel::deny,
                        onScanAgain = viewModel::scanAgain,
                        onReauthenticate = appViewModel::reauthenticate,
                        reauthenticating = appState.signingIn,
                    )
                }

                AccountPage.entries.forEach { page ->
                    composable(page.path) {
                        val viewModel: AccountPageViewModel = viewModel(
                            factory = AppViewModel.screenFactory {
                                AccountPageViewModel(container.accountRepository, page)
                            },
                        )
                        val state by viewModel.state.collectAsStateWithLifecycle()
                        LaunchedEffect(state.sessionEnded) {
                            if (state.sessionEnded) appViewModel.signOutLocally()
                        }
                        ScreenScaffold(showBar = false) {
                            val uriHandler = LocalUriHandler.current
                            AccountPageScreen(
                                page = page,
                                state = state,
                                onBack = { navController.popBackStack() },
                                onRetry = viewModel::load,
                                onManage = { uriHandler.openUri(ACCOUNT_URL) },
                            )
                        }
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
                    val context = LocalContext.current
                    val scope = rememberCoroutineScope()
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
                            onSetDeveloperMode = viewModel::setDeveloperMode,
                            onSetNotifications = viewModel::setNotifications,
                            onOpenPage = { navController.navigate(it.path) { launchSingleTop = true } },
                            onSignOut = {
                                navController.popBackStack(Routes.HOME, inclusive = false)
                                appViewModel.signOut()
                            },
                            onExportData = {
                                scope.launch {
                                    runCatching { DataExport.build(container.accountRepository) }
                                        .onSuccess { json ->
                                            shareText(
                                                context,
                                                context.getString(R.string.export_chooser_title),
                                                json,
                                            )
                                        }
                                }
                            },
                            onShareDiagnostics = {
                                shareText(
                                    context,
                                    context.getString(R.string.diagnostics_chooser_title),
                                    CrashGuard.diagnostics(context),
                                )
                            },
                            onOpenPrivacy = { uriHandler.openUri(PRIVACY_URL) },
                            onOpenTerms = { uriHandler.openUri(TERMS_URL) },
                            onOpenIdentityWeb = { uriHandler.openUri(ACCOUNT_URL) },
                            onOpenDeleteId = { uriHandler.openUri(DELETE_ID_URL) },
                        )
                    }
                }
                }
            }
        }

        // Everything below floats over the recorded page, outside the recording: a glass
        // surface inside the layer it refracts would draw itself into its own backdrop.

        // Settings entry point, top-right of the primary screens: a floating glass disc.
        if (currentRoute in PRIMARY_ROUTES) {
            AceGlassSurface(
                backdrop = glassBackdrop,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .systemBarsPadding()
                    .padding(top = AceTheme.spacing.step, end = AceTheme.spacing.step),
                shape = AceCircleShape,
            ) {
                SettingsAffordance(
                    onClick = { navController.navigateSingleTop(Routes.SETTINGS) },
                )
            }
        }

        // The navigation strip: a floating glass capsule, inset from the edges so the page
        // is visible all round it and the capsule reads as a pane over the content rather
        // than a bar welded to the bottom. Hidden on sub-screens.
        if (currentRoute in PRIMARY_ROUTES) {
            AceBottomBar(
                items = navItems(),
                currentRoute = currentRoute,
                onNavigate = { item ->
                    // A light tick as the destination lands: the tactile half of the
                    // icon's pop, and only when it is actually a change.
                    if (item.route != currentRoute) haptics.tick()
                    navController.navigateSingleTop(item.route)
                },
                backdrop = glassBackdrop,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = AceTheme.spacing.card, vertical = AceTheme.spacing.step),
            )
        }

        // The scan button, above the navigation strip: the same glass, so the page bends
        // through its rim too.
        if (currentRoute in PRIMARY_ROUTES) {
            AceScanFab(
                contentDescription = stringResource(R.string.scan_fab),
                onClick = { navController.navigate(Routes.SCAN) { launchSingleTop = true } },
                backdrop = glassBackdrop,
                label = stringResource(R.string.scan_fab_label),
                expanded = fabExpanded,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(end = AceTheme.spacing.card, bottom = 96.dp),
            )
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
@OptIn(ExperimentalMaterial3Api::class)
private fun ScreenScaffold(
    showBar: Boolean = true,
    refreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    // The navigation items (64dp) plus the scan button above them (56dp) and the gaps
    // around both: content on a primary screen ends above the button, not under it.
    val bottomReserve = if (showBar) 132.dp else 24.dp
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
            if (onRefresh == null) {
                content()
            } else {
                PullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = onRefresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    content()
                }
            }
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
