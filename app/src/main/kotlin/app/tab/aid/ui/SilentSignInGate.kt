package app.tab.aid.ui

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

/**
 * Decides whether a launch may try the silent sign-in: an authorization request with
 * `prompt=none`, which succeeds in one redirect when the browser already has an Ace ID
 * session — the "you are already signed in on the web" case — and otherwise comes back
 * with `login_required`.
 *
 * The attempt opens the browser for a moment, so it is not free: it is rate-limited, and
 * an explicit sign-out turns it off until the person signs in by hand again (otherwise
 * signing out would sign them straight back in from the web session).
 */
interface SilentSignInGate {
    /** Whether a launch at [nowMillis] may open the silent attempt. */
    suspend fun shouldAttempt(nowMillis: Long): Boolean

    /** Records that an attempt was started, so the next one waits out the cooldown. */
    suspend fun recordAttempt(nowMillis: Long)

    /** The person signed out on purpose: do not sign them back in on the next launch. */
    suspend fun onSignedOut()

    /** A sign-in happened: a later sign-out starts a fresh cycle. */
    suspend fun onSignedIn()

    /** A gate that never allows an attempt — the default, so tests stay offline. */
    object Never : SilentSignInGate {
        override suspend fun shouldAttempt(nowMillis: Long): Boolean = false
        override suspend fun recordAttempt(nowMillis: Long) = Unit
        override suspend fun onSignedOut() = Unit
        override suspend fun onSignedIn() = Unit
    }
}

private val Context.silentSignInStore: DataStore<Preferences> by preferencesDataStore(
    name = "ace_id_silent_sign_in",
)

/**
 * [SilentSignInGate] on DataStore.
 *
 * Two facts survive a restart: the time of the last attempt (the cooldown) and whether an
 * explicit sign-out suppressed the attempt.
 */
class DataStoreSilentSignInGate(
    private val context: Context,
    private val cooldownMillis: Long = DEFAULT_COOLDOWN_MILLIS,
) : SilentSignInGate {

    override suspend fun shouldAttempt(nowMillis: Long): Boolean {
        val preferences = context.silentSignInStore.data.first()
        if (preferences[SUPPRESSED] == true) return false
        val last = preferences[LAST_ATTEMPT] ?: return true
        // A clock that went backwards (or a corrupt value) must not lock the attempt out
        // forever: treat a negative gap as "long enough ago".
        val elapsed = nowMillis - last
        return elapsed < 0 || elapsed >= cooldownMillis
    }

    override suspend fun recordAttempt(nowMillis: Long) {
        context.silentSignInStore.edit { it[LAST_ATTEMPT] = nowMillis }
    }

    override suspend fun onSignedOut() {
        context.silentSignInStore.edit { it[SUPPRESSED] = true }
    }

    override suspend fun onSignedIn() {
        context.silentSignInStore.edit { it[SUPPRESSED] = false }
    }

    companion object {
        /**
         * Twelve hours between silent attempts. The attempt briefly opens a browser tab,
         * so a person with no web session should see it about once a day, not on every
         * launch.
         */
        const val DEFAULT_COOLDOWN_MILLIS: Long = 12 * 60 * 60 * 1000L

        private val LAST_ATTEMPT = longPreferencesKey("last_attempt_at_millis")
        private val SUPPRESSED = booleanPreferencesKey("suppressed_after_sign_out")
    }
}
