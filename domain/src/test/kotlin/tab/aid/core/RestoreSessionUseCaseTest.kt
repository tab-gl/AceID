package tab.aid.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RestoreSessionUseCaseTest {

    private class FakeSessions(
        override val config: AceIdConfig,
        private val pending: Boolean,
        private val restored: SessionStatus,
    ) : SessionRepository {
        private val state = MutableStateFlow<SessionStatus>(SessionStatus.Loading)
        override val sessionStatus: StateFlow<SessionStatus> = state

        override suspend fun restore(): SessionStatus = restored.also { state.value = it }
        override suspend fun signIn(options: SignInOptions): SessionStatus = restored
        override fun hasPendingAuthorization(): Boolean = pending
        override suspend fun handleRedirect(uri: String): SessionStatus = restored
        override suspend fun refreshProfile(): Account = error("not used")
        override suspend fun signOut() = Unit
        override fun cancelSignIn() = Unit
        override suspend fun accessToken(): String = "token"
        override suspend fun requestDeviceAuthorization(): DeviceAuthorization = error("not used")
        override suspend fun awaitDeviceAuthorization(
            authorization: DeviceAuthorization,
            onState: (DeviceApprovalState) -> Unit,
        ): SessionStatus = restored
        override fun cancelDeviceAuthorization() = Unit
        override suspend fun pendingDeviceAuthorization(): DeviceAuthorization? = null
    }

    private val configured = AceIdConfig(
        issuer = "https://identity.ace-base.cc",
        clientId = "public-client",
        redirectUri = "app.tab.aid:/oauth/callback",
        scopes = "openid profile email",
    )

    @Test
    fun missingClientIdIsReportedAsMisconfigurationBeforeAnyNetworkCall() = runTest {
        val useCase = RestoreSessionUseCase(
            FakeSessions(configured.copy(clientId = ""), pending = false, restored = SessionStatus.SignedOut),
        )
        assertEquals(LaunchState.Misconfigured, useCase())
    }

    @Test
    fun anUnfinishedAuthorizationWinsOverRestoringTheSession() = runTest {
        val useCase = RestoreSessionUseCase(
            FakeSessions(configured, pending = true, restored = SessionStatus.SignedOut),
        )
        assertEquals(LaunchState.AwaitingRedirect, useCase())
    }

    @Test
    fun otherwiseThePersistedSessionIsRestored() = runTest {
        val signedIn = SessionStatus.SignedIn(Account("sub", "Yash", "y@example.test", "yash", null))
        val useCase = RestoreSessionUseCase(FakeSessions(configured, pending = false, restored = signedIn))
        val state = useCase()
        assertTrue(state is LaunchState.Ready)
        assertEquals(signedIn, (state as LaunchState.Ready).status)
    }

    @Test
    fun signOutSwallowsTransportFailures() = runTest {
        val failing = object : SessionRepository by FakeSessions(configured, false, SessionStatus.SignedOut) {
            override suspend fun signOut() = throw AceFailure.Timeout()
        }
        SignOutUseCase(failing)() // must not throw
    }
}
