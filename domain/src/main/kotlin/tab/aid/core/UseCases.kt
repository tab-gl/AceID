package tab.aid.core

/**
 * Small, intention-revealing use cases.
 *
 * They exist where a rule needs a name (and a test), not to wrap every
 * repository call in a class. ViewModels call the repository directly for plain
 * reads; they call these for behaviour that has a decision in it.
 */

/**
 * Decide what the app should do on launch:
 *
 * - an unfinished authorization transaction wins, because the browser is about to
 *   come back with a code and starting a second flow would strand the first;
 * - otherwise restore the persisted session;
 * - otherwise show sign-in.
 */
class RestoreSessionUseCase(private val sessions: SessionRepository) {
    suspend operator fun invoke(): LaunchState {
        if (!sessions.config.isConfigured) return LaunchState.Misconfigured
        if (sessions.hasPendingAuthorization()) return LaunchState.AwaitingRedirect
        return LaunchState.Ready(sessions.restore())
    }
}

sealed interface LaunchState {
    /** The client id is missing; sign-in cannot start. */
    data object Misconfigured : LaunchState

    /** A redirect from the identity provider is expected; do not start a new flow. */
    data object AwaitingRedirect : LaunchState

    /** The restored session state. */
    data class Ready(val status: SessionStatus) : LaunchState
}

/**
 * Sign-out must clear the local session even when revocation fails, and must
 * never surface the transport error as a failure to sign out.
 */
class SignOutUseCase(private val sessions: SessionRepository) {
    suspend operator fun invoke() {
        runCatching { sessions.signOut() }
    }
}
