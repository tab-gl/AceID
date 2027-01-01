package tab.aid.data

import android.content.Context
import androidx.core.net.toUri
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tab.aid.core.Account
import tab.aid.core.AceFailure
import tab.aid.core.AceIdConfig
import tab.aid.core.ClaimCache
import tab.aid.core.ProfileProjector
import tab.aid.core.SessionRepository
import tab.aid.core.DeviceApprovalState
import tab.aid.core.DeviceAuthorization
import tab.aid.core.SessionStatus
import tab.aid.core.SignInOptions
import tab.aid.data.api.ApiFactory
import tab.aid.data.api.AceIdApi
import tab.aid.sdk.AceID
import tab.aid.sdk.AidAuthorizationOptions
import tab.aid.sdk.AidDeviceAuthorization
import tab.aid.sdk.AidDevicePollStatus
import tab.aid.sdk.AidSession
import tab.aid.sdk.AidSessionState
import tab.aid.sdk.AidUser

/**
 * [SessionRepository] backed by the official Ace ID Android SDK.
 *
 * The SDK owns PKCE, state/nonce, the token exchange, ID-token verification,
 * refresh serialisation and Keystore-backed token storage. This class only:
 * - exposes the SDK's session state as a [Flow] in domain terms;
 * - starts the browser handoff from the current Activity (the SDK needs one to
 *   present a Custom Tab);
 * - performs a best-effort RFC 7009 revocation on sign-out when the issuer
 *   advertises a revocation endpoint.
 *
 * Tokens never leave this class: [accessToken] is the single accessor and it
 * returns a value, never a persisted copy.
 */
class AceIdSdkSessionRepository(
    private val appContext: Context,
    /**
     * Supplies the Activity used for the browser handoff. The Activity registry
     * attaches/detaches it, so the repository never retains an Activity.
     */
    private val activityProvider: () -> FragmentActivity?,
    override val config: AceIdConfig,
    private val api: AceIdApi,
    private val sdkFactory: (AceIdConfig) -> AceID = ::defaultSdk,
    private val claims: ClaimCache? = null,
) : SessionRepository {

    private val sdk: AceID by lazy { sdkFactory(config) }

    private val status = MutableStateFlow<SessionStatus>(SessionStatus.Loading)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        // Mirror SDK state changes that happen outside our own calls (silent refresh
        // during an API request, a rejected refresh token).
        //
        // `sdk` is touched inside the launch, not outside it: the SDK is built lazily and
        // its constructor validates the redirect URI and client id, so an unconfigured or
        // misconfigured build must fail where a screen can report it — not in the
        // constructor of the session repository, which the whole graph depends on.
        scope.launch {
            try {
                sdk.sessionState.collect { state ->
                    val mapped = state.toStatus()
                    if (mapped != null) status.value = mapped
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                // The status flow cannot report *why*: it carries session state, not failure
                // kinds. SignedOut is the honest state — the session is unusable — and the
                // screens word the consequence. Nothing English is created here.
                status.value = SessionStatus.SignedOut
            }
        }
    }

    override val sessionStatus: Flow<SessionStatus> = status.asStateFlow()

    override suspend fun restore(): SessionStatus = withContext(Dispatchers.IO) {
        val restored = try {
            sdk.restoreSession(appContext).toStatus() ?: SessionStatus.SignedOut
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            // Restoring is an optimisation, not a promise: an unreadable stored session is
            // simply a signed-out one, and the sign-in screen is the affordance. Throwing
            // here would fail the launch for a user who can recover in one tap.
            SessionStatus.SignedOut
        }
        // restoreSession() reports Authenticated from the user the SDK already stores
        // locally. That object *is* the session's claim set, so it seeds the cache and
        // the launch does not spend a round trip before the first frame. Only a session
        // whose claims are empty needs UserInfo here.
        if (restored is SessionStatus.SignedIn) {
            // The stored account is what the SDK persisted, which can be older than a
            // refresh that already landed. Seeding only fills a gap.
            claims?.putIfAbsentAsync(restored.account)
        }
        val resolved = if (restored is SessionStatus.SignedIn && restored.account.subject.isBlank()) {
            try {
                loadProfile()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                restored
            }
        } else {
            restored
        }
        status.value = resolved
        resolved
    }

    override suspend fun signIn(options: SignInOptions): SessionStatus {
        val activity = activityProvider()
            ?: throw AceFailure.Configuration("Open Ace ID from the app to sign in.")
        val authorization = AidAuthorizationOptions(
            loginHint = options.loginHint,
            prompt = options.prompt,
        )
        val deferred = CompletableDeferred<SessionStatus>()
        pendingSignIn.set(deferred)
        return try {
            // SDK 0.2.8 workaround: its pushed-authorization URL carries `request_uri`
            // without `client_id`, which oidc-provider refuses with invalid_request ("the
            // request is missing something Ace ID requires, such as PKCE"). Starting the
            // same authorization request with PAR switched off sends every parameter in
            // the URL, which the provider accepts. Remove this block — go back to
            // `sdk.login(activity, authorization)` — when the pinned SDK carries the fix.
            val configuration = sdk.discover(appContext).copy(pushedAuthorizationRequestEndpoint = null)
            sdk.startAuthorization(activity, configuration, authorization)
            // The redirect arrives through handleRedirect() (MainActivity's onNewIntent),
            // which completes this deferred with the signed-in session.
            deferred.await()
        } catch (cancellation: CancellationException) {
            pendingSignIn.compareAndSet(deferred, null)
            throw cancellation
        } catch (error: Throwable) {
            pendingSignIn.compareAndSet(deferred, null)
            throw SdkFailureMapper.map(error)
        }
    }

    /**
     * The sign-in started by [signIn] and waiting for its redirect, if any.
     *
     * The SDK's own login() suspends until the callback; [signIn] starts the
     * authorization directly (see the PAR workaround there), so the wait is this
     * deferred, completed by [handleRedirect].
     */
    private val pendingSignIn =
        java.util.concurrent.atomic.AtomicReference<CompletableDeferred<SessionStatus>?>(null)

    override fun hasPendingAuthorization(): Boolean =
        runCatching { sdk.hasPendingAuthorization(appContext) }.getOrDefault(false)

    override suspend fun handleRedirect(uri: String): SessionStatus = withContext(Dispatchers.IO) {
        // String.toUri() is the KTX spelling of Uri.parse() with the same null contract, and
        // it moves the platform call behind the KTX androidx.core dependency the module
        // already ships (so lint stops asking, and the call site reads as Kotlin).
        val parsed = runCatching { uri.toUri() }.getOrNull()
            ?: throw AceFailure.Unknown("That sign-in response couldn't be read.")
        try {
            val session: AidSession = sdk.handleCallbackAsync(appContext, parsed)
            val signedIn = SessionStatus.SignedIn(ProfileProjector.project(session.user.claims))
            // Same ordering as signIn(): the callback may belong to a different person
            // than the one the cache holds, so the cache is replaced atomically.
            claims?.replace(signedIn.account)
            status.value = signedIn
            pendingSignIn.getAndSet(null)?.complete(signedIn)
            signedIn
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            val failure = SdkFailureMapper.map(error)
            if (failure is AceFailure.SessionExpired) {
                status.value = SessionStatus.SignedOut
            }
            pendingSignIn.getAndSet(null)?.completeExceptionally(failure)
            throw failure
        }
    }

    override suspend fun refreshProfile(): Account = withContext(Dispatchers.IO) {
        try {
            // Coalesced: the profile screen's refresh and any concurrent screen mounting
            // share one UserInfo call rather than stacking.
            val account = claims?.get(force = true) { fetchProfile() } ?: fetchProfile()
            status.value = SessionStatus.SignedIn(account)
            account
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            throw SdkFailureMapper.map(error)
        }
    }

    private suspend fun fetchProfile(): Account {
        val user = sdk.getProfile(appContext, cache = false)
            ?: throw AceFailure.SessionExpired()
        return ProfileProjector.project(user.claims)
    }

    override suspend fun signOut() {
        // Revoke the refresh token first: after signOut() the token is gone.
        runCatching {
            val endpoint = sdk.discover(appContext).revocationEndpoint
            val session = sdk.getSession(appContext)
            val refreshToken = session?.tokens?.refreshToken
            if (!endpoint.isNullOrBlank() && !refreshToken.isNullOrBlank()) {
                withContext(Dispatchers.IO) {
                    api.revoke(endpoint, refreshToken, "refresh_token", config.clientId)
                }
            }
        }
        withContext(Dispatchers.IO) { sdk.signOut(appContext) }
        status.value = SessionStatus.SignedOut
    }

    override fun cancelSignIn() {
        runCatching { sdk.cancelLogin() }
        // The wait in signIn() is ours, not the SDK's: release it so the caller stops
        // waiting on a browser the person walked away from.
        pendingSignIn.getAndSet(null)?.completeExceptionally(AceFailure.SignInCancelled())
    }

    /**
     * The device authorization currently being polled.
     *
     * The SDK's poll takes the object its own request returned, while the screens only
     * hold the domain [DeviceAuthorization]; this is the bridge between the two. One
     * device flow at a time, which is what the sign-in screen offers anyway.
     */
    private val pendingDevice = java.util.concurrent.atomic.AtomicReference<AidDeviceAuthorization?>(null)

    /** The same authorization on disk, so a process death does not lose it. */
    private val deviceStore = DeviceAuthorizationStore(appContext)

    override suspend fun requestDeviceAuthorization(): DeviceAuthorization = withContext(Dispatchers.IO) {
        try {
            val authorization = sdk.requestDeviceAuthorization(appContext)
            pendingDevice.set(authorization)
            deviceStore.save(authorization.toPending())
            DeviceAuthorization(
                userCode = authorization.userCode,
                formattedUserCode = authorization.formattedUserCode,
                verificationUri = authorization.verificationUri,
                verificationUriComplete = authorization.verificationUriComplete,
                expiresAtEpochSeconds = authorization.expiresAt,
                intervalSeconds = authorization.intervalSeconds,
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            throw SdkFailureMapper.map(error)
        }
    }

    override suspend fun awaitDeviceAuthorization(
        authorization: DeviceAuthorization,
        onState: (DeviceApprovalState) -> Unit,
    ): SessionStatus = withContext(Dispatchers.IO) {
        // After a process death the in-memory copy is gone; the stored one is the same
        // authorization, so the poll carries on from it.
        val pending = pendingDevice.get()?.takeIf { it.userCode == authorization.userCode }
            ?: deviceStore.read()?.takeIf { it.userCode == authorization.userCode }?.toSdk()
            ?: throw AceFailure.Configuration("Request a new code to sign in.")
        pendingDevice.set(pending)
        try {
            val session: AidSession = sdk.pollDeviceToken(
                context = appContext,
                authorization = pending,
                onPoll = { update ->
                    onState(
                        when (update.status) {
                            AidDevicePollStatus.PENDING -> DeviceApprovalState.Pending
                            AidDevicePollStatus.SLOW_DOWN -> DeviceApprovalState.SlowDown
                            AidDevicePollStatus.APPROVED_ON_PHONE -> DeviceApprovalState.Approved
                        },
                    )
                },
            )
            val signedIn = SessionStatus.SignedIn(ProfileProjector.project(session.user.claims))
            // Same ordering as the browser flow: a device approval can be for a different
            // person than the cache holds, so the cache is replaced, not filled.
            claims?.replace(signedIn.account)
            status.value = signedIn
            pendingDevice.set(null)
            deviceStore.clear()
            signedIn
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            // The code is done with — approved elsewhere, denied, or expired. Asking again
            // would offer a code the provider no longer honours.
            runCatching { deviceStore.clear() }
            throw SdkFailureMapper.map(error)
        }
    }

    override fun cancelDeviceAuthorization() {
        runCatching { sdk.cancelDeviceAuthorization() }
        pendingDevice.set(null)
        scope.launch { runCatching { deviceStore.clear() } }
    }

    override suspend fun pendingDeviceAuthorization(): DeviceAuthorization? {
        val stored = deviceStore.read() ?: return null
        if (stored.expiresAtEpochSeconds <= System.currentTimeMillis() / 1000L) {
            deviceStore.clear()
            return null
        }
        return stored.toDomain()
    }

    override suspend fun accessToken(): String = try {
        sdk.getValidAccessTokenAsync(appContext) ?: throw AceFailure.SessionExpired()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Throwable) {
        throw SdkFailureMapper.map(error)
    }

    private suspend fun loadProfile(): SessionStatus {
        val user: AidUser = sdk.getAccount(appContext) ?: return SessionStatus.SignedOut
        val account = ProfileProjector.project(user.claims)
        // Await the write: this is called right after a refresh, and an async put could
        // lose a race with the screen that the refresh was requested for.
        claims?.put(account)
        return SessionStatus.SignedIn(account)
    }

    private fun AidSessionState.toStatus(): SessionStatus? = when (this) {
        AidSessionState.Unauthenticated -> SessionStatus.SignedOut
        is AidSessionState.Authenticated -> SessionStatus.SignedIn(ProfileProjector.project(account.claims))
        AidSessionState.Expired -> SessionStatus.NeedsRefresh
        is AidSessionState.RefreshFailed -> SessionStatus.RefreshFailed(
            AceFailure.Unknown("We couldn't renew your session.").message,
        )
    }

    companion object {
        /** Builds the SDK client for an environment. Kept as a function for test injection. */
        fun defaultSdk(config: AceIdConfig): AceID = AceID(
            issuer = config.issuer,
            clientId = config.clientId,
            redirectUri = config.redirectUri,
            scope = config.scopes,
        )
    }
}

/** Convenience for the composition root: build the repository from build configuration. */
fun createSessionRepository(
    context: Context,
    config: AceIdConfig,
    activityProvider: () -> FragmentActivity?,
    debug: Boolean = false,
): AceIdSdkSessionRepository = AceIdSdkSessionRepository(
    appContext = context.applicationContext,
    activityProvider = activityProvider,
    config = config,
    api = ApiFactory.create(config.issuer, ApiFactory.okHttpClient(debug)),
)


/** The SDK's device authorization as the store keeps it. */
private fun AidDeviceAuthorization.toPending(): DeviceAuthorizationStore.Pending =
    DeviceAuthorizationStore.Pending(
        deviceCode = deviceCode,
        userCode = userCode,
        formattedUserCode = formattedUserCode,
        verificationUri = verificationUri,
        verificationUriComplete = verificationUriComplete,
        expiresInSeconds = expiresInSeconds,
        expiresAtEpochSeconds = expiresAt,
        intervalSeconds = intervalSeconds,
    )

/** The stored authorization back in the shape the SDK polls with. */
private fun DeviceAuthorizationStore.Pending.toSdk(): AidDeviceAuthorization =
    AidDeviceAuthorization(
        deviceCode = deviceCode,
        userCode = userCode,
        formattedUserCode = formattedUserCode,
        verificationUri = verificationUri,
        verificationUriComplete = verificationUriComplete,
        expiresInSeconds = expiresInSeconds,
        expiresAt = expiresAtEpochSeconds,
        intervalSeconds = intervalSeconds,
    )
