package app.tab.aid

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import tab.aid.core.Account
import tab.aid.core.AccountRepository
import tab.aid.core.ProfileChange
import tab.aid.core.ActivityEntry
import tab.aid.core.ActivityPage
import tab.aid.core.AccountDevice
import tab.aid.core.ConnectedApp
import tab.aid.core.DeviceApprovalState
import tab.aid.core.DeviceAuthorization
import tab.aid.core.LoginApprovalOutcome
import tab.aid.core.AceFailure
import tab.aid.core.AceIdConfig
import tab.aid.core.AppPreferences
import tab.aid.core.PreferencesRepository
import tab.aid.core.ServiceHealth
import tab.aid.core.ServiceStatus
import tab.aid.core.SessionRepository
import tab.aid.core.SessionStatus
import tab.aid.core.SignInOptions
import tab.aid.core.ThemeChoice

/** A configurable [SessionRepository] double with no Android or SDK dependency. */
class FakeSessionRepository(
    override val config: AceIdConfig = AceIdConfig(
        issuer = "https://identity.ace-base.cc",
        clientId = "test-public-client",
        redirectUri = "app.tab.aid:/oauth/callback",
        scopes = "openid profile email offline_access",
    ),
    initial: SessionStatus = SessionStatus.SignedOut,
    private val restoreResult: (() -> SessionStatus)? = null,
    /** Mutable because the foreground check has to observe a handoff that ended. */
    var pendingAuthorization: Boolean = false,
) : SessionRepository {

    private val status = MutableStateFlow(initial)
    override val sessionStatus: StateFlow<SessionStatus> = status

    var restoreGate: CompletableDeferred<Unit>? = null
    var restoreCalls = 0
    var signInResult: () -> SessionStatus = { SessionStatus.SignedIn(TestAccounts.yash) }
    /**
     * When set, [signIn] suspends on it after recording its options — the browser handoff
     * the real SDK waits on. Lets a test observe the app while a sign-in is outstanding.
     */
    var signInGate: CompletableDeferred<Unit>? = null
    var signInError: Throwable? = null
    var redirectResult: () -> SessionStatus = { SessionStatus.SignedIn(TestAccounts.yash) }
    var redirectError: Throwable? = null
    var refreshProfileResult: () -> Account = { TestAccounts.yash }
    var refreshProfileGate: CompletableDeferred<Unit>? = null
    var refreshProfileError: Throwable? = null
    var signOutCalls = 0
    var refreshProfileCalls = 0
    var cancelSignInCalls = 0
    var signInOptions: SignInOptions? = null
    var lastRedirectUri: String? = null

    override suspend fun restore(): SessionStatus {
        restoreCalls += 1
        restoreGate?.await()
        val result = restoreResult?.invoke() ?: status.value
        status.value = result
        return result
    }

    override suspend fun signIn(options: SignInOptions): SessionStatus {
        signInOptions = options
        signInGate?.await()
        signInError?.let { throw it }
        return signInResult().also { status.value = it }
    }

    override fun hasPendingAuthorization(): Boolean = pendingAuthorization

    override suspend fun handleRedirect(uri: String): SessionStatus {
        lastRedirectUri = uri
        redirectError?.let { throw it }
        return redirectResult().also { status.value = it }
    }

    override suspend fun refreshProfile(): Account {
        refreshProfileCalls += 1
        refreshProfileGate?.await()
        refreshProfileError?.let { throw it }
        val account = refreshProfileResult()
        status.value = SessionStatus.SignedIn(account)
        return account
    }

    override suspend fun signOut() {
        signOutCalls += 1
        status.value = SessionStatus.SignedOut
    }

    override fun cancelSignIn() {
        cancelSignInCalls += 1
    }

    override suspend fun accessToken(): String = "test-access-token"

    /** Device-flow knobs for the code sign-in tests. */
    var deviceAuthorization: DeviceAuthorization = DeviceAuthorization(
        userCode = "ABCD1234",
        formattedUserCode = "ABCD-1234",
        verificationUri = "https://identity.ace-base.cc/device",
        verificationUriComplete = "https://identity.ace-base.cc/device?user_code=ABCD-1234",
        expiresAtEpochSeconds = 4_000_000_000L,
        intervalSeconds = 5L,
    )
    var deviceRequestError: Throwable? = null
    var deviceAwaitError: Throwable? = null
    var deviceAwaitStates: List<DeviceApprovalState> = listOf(DeviceApprovalState.Pending)
    var deviceAwaitCalls = 0
    var cancelDeviceCalls = 0
    var deviceAwaitGate: CompletableDeferred<Unit>? = null

    override suspend fun requestDeviceAuthorization(): DeviceAuthorization {
        deviceRequestError?.let { throw it }
        return deviceAuthorization
    }

    override suspend fun awaitDeviceAuthorization(
        authorization: DeviceAuthorization,
        onState: (DeviceApprovalState) -> Unit,
    ): SessionStatus {
        deviceAwaitCalls += 1
        deviceAwaitStates.forEach { onState(it) }
        deviceAwaitGate?.await()
        deviceAwaitError?.let { throw it }
        return signInResult().also { status.value = it }
    }

    override fun cancelDeviceAuthorization() {
        cancelDeviceCalls += 1
    }

    var pendingDevice: DeviceAuthorization? = null

    override suspend fun pendingDeviceAuthorization(): DeviceAuthorization? = pendingDevice
}

/** A configurable [AccountRepository] double. */
class FakeAccountRepository : AccountRepository {
    var meResult: () -> Account = { TestAccounts.yash }
    var applicationsResult: () -> List<ConnectedApp> = { TestAccounts.applications }
    // The device read had a result hook in the tests but no property to hold it, so the
    // two device tests could not even compile, let alone run.
    var devicesResult: () -> List<AccountDevice> = { TestAccounts.devices }
    var serviceStatusResult: () -> ServiceStatus = {
        ServiceStatus(ServiceHealth.Operational, live = true, ready = true, checkedAtEpochMillis = 0L)
    }
    /** `(limit, cursor)` in, a page out — the same shape as the real repository. */
    var activityResult: (Int, Int, String?) -> ActivityPage = { limit, _, _ ->
        ActivityPage(entries = TestAccounts.activity.take(limit), nextCursor = null)
    }
    /**
     * When set, [activity] suspends on it — the in-flight page fetch a pull-to-refresh has
     * to be observed in the middle of. Suspending, not blocking: `runBlocking` inside a
     * fake called from a coroutine on the test dispatcher blocks the thread that would
     * resume the awaiter and hangs the build instead of failing it.
     */
    var activityGate: CompletableDeferred<Unit>? = null
    var meGate: CompletableDeferred<Unit>? = null
    var applicationsGate: CompletableDeferred<Unit>? = null
    var devicesCalls = 0
    var meCalls = 0
    var applicationsCalls = 0
    /** How many of the [meCalls] arrived with `fresh = true`. */
    var meFreshCalls = 0
    /** `(limit, page, cursor)` for every activity call, in order. */
    var activityCalls: MutableList<Triple<Int, Int, String?>> = mutableListOf()

    override suspend fun me(fresh: Boolean): Account {
        meCalls += 1
        if (fresh) meFreshCalls += 1
        meGate?.await()
        return meResult()
    }

    /** The change the last [updateProfile] carried, and what it answers with. */
    var updateProfileResult: (ProfileChange) -> Account = { TestAccounts.yash }
    var updateProfileCalls: MutableList<ProfileChange> = mutableListOf()

    override suspend fun updateProfile(change: ProfileChange): Account {
        updateProfileCalls += change
        return updateProfileResult(change)
    }

    override suspend fun connectedApps(): List<ConnectedApp> {
        applicationsCalls += 1
        applicationsGate?.await()
        return applicationsResult()
    }

    override suspend fun devices(): List<AccountDevice> {
        devicesCalls += 1
        return devicesResult()
    }

    override suspend fun serviceStatus(): ServiceStatus = serviceStatusResult()

    override suspend fun activity(limit: Int, page: Int, cursor: String?): ActivityPage {
        activityCalls += Triple(limit, page, cursor)
        activityGate?.await()
        return activityResult(limit, page, cursor)
    }

    /** What an approval answers with, and every call made, for the scan tests. */
    var approveResult: (String, String, String) -> LoginApprovalOutcome = { _, _, _ -> LoginApprovalOutcome.Approved }
    var denyResult: (String, String) -> LoginApprovalOutcome = { _, _ -> LoginApprovalOutcome.Denied }
    var approveCalls: MutableList<Triple<String, String, String>> = mutableListOf()
    var denyCalls: MutableList<Pair<String, String>> = mutableListOf()

    override suspend fun approveLoginApproval(request: String, secret: String, code: String): LoginApprovalOutcome {
        approveCalls += Triple(request, secret, code)
        return approveResult(request, secret, code)
    }

    override suspend fun denyLoginApproval(request: String, secret: String): LoginApprovalOutcome {
        denyCalls += request to secret
        return denyResult(request, secret)
    }
}

/** In-memory preferences. */
class FakePreferencesRepository(initial: AppPreferences = AppPreferences()) : PreferencesRepository {
    private val state = MutableStateFlow(initial)
    override val preferences: Flow<AppPreferences> = state

    override suspend fun setTheme(choice: ThemeChoice) {
        state.value = state.value.copy(theme = choice)
    }

    override suspend fun setHapticsEnabled(enabled: Boolean) {
        state.value = state.value.copy(hapticsEnabled = enabled)
    }

    override suspend fun setDeveloperMode(enabled: Boolean) {
        state.value = state.value.copy(developerMode = enabled)
    }

    override suspend fun setNotificationsEnabled(enabled: Boolean) {
        state.value = state.value.copy(notificationsEnabled = enabled)
    }

    override suspend fun setBiometricLockEnabled(enabled: Boolean) {
        state.value = state.value.copy(biometricLockEnabled = enabled)
    }
}

object TestAccounts {
    val yash = Account(
        subject = "user-1",
        displayName = "Yash Sharma",
        email = "yash@example.test",
        username = "yash",
        pictureUrl = null,
        claims = mapOf("zoneinfo" to "Asia/Kolkata", "email_verified" to "true"),
    )

    val applications = listOf(
        ConnectedApp(
            grantId = "grant-1",
            clientId = "northstar-client",
            clientName = "Northstar",
            clientUri = "https://northstar.example.test",
            scopes = listOf("openid", "profile"),
            expiresAt = "2027-11-01T09:00:00Z",
        ),
        // No display name and no scopes: both are legal, and the UI must cope.
        ConnectedApp(
            grantId = "grant-2",
            clientId = "field-kit-client",
            clientName = "field-kit-client",
            clientUri = null,
            scopes = emptyList(),
            expiresAt = null,
        ),
    )

    /**
     * One current device and one revoked one. The revoked entry is present on purpose: a
     * device list that only ever holds live sessions would not exercise the state the
     * security screen has to render.
     */
    val devices = listOf(
        AccountDevice(
            id = "dev-1",
            name = "Pixel 9",
            platform = "Android",
            lastSeenAt = "2026-12-07T09:58:00Z",
            createdAt = "2026-06-01T08:00:00Z",
            current = true,
            trusted = true,
            revoked = false,
        ),
        AccountDevice(
            id = "dev-2",
            name = null,
            platform = null,
            lastSeenAt = "2026-11-30T18:04:00Z",
            createdAt = null,
            current = false,
            trusted = false,
            revoked = true,
        ),
    )

    val activity = listOf(
        ActivityEntry(
            id = "log-1",
            occurredAtEpochSeconds = 1_798_000_000L,
            category = "auth",
            action = "Signed in",
            detail = "Passkey · Chrome on Android",
            securityRelevant = false,
        ),
        ActivityEntry(
            id = "log-2",
            occurredAtEpochSeconds = 1_797_900_000L,
            category = "security",
            action = "Added a passkey",
            detail = null,
            securityRelevant = true,
        ),
    )

    val offline = AceFailure.Offline()
    val expired = AceFailure.SessionExpired()
}
