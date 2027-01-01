package tab.aid.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import tab.aid.core.DeviceAuthorization

private val Context.deviceAuthorizationStore: DataStore<Preferences> by preferencesDataStore(
    name = "ace_id_device_authorization",
)

/**
 * The device authorization waiting for approval, kept across process death.
 *
 * A device sign-in sends the person to a browser; on a phone with little memory the app
 * is killed while they are there, and the poll that would have collected the tokens dies
 * with it — the provider has approved the code, the app has forgotten it and shows the
 * sign-in screen again. The pending authorization is therefore written here when it is
 * requested and cleared when the poll ends, so the next launch can resume the poll.
 *
 * [deviceCode] is a secret (it is only ever sent to the token endpoint); DataStore keeps
 * it in the app's private storage like the rest of the session data.
 */
internal class DeviceAuthorizationStore(private val context: Context) {

    /** Every field the SDK needs to keep polling, including the secret device code. */
    data class Pending(
        val deviceCode: String,
        val userCode: String,
        val formattedUserCode: String,
        val verificationUri: String,
        val verificationUriComplete: String,
        val expiresInSeconds: Long,
        val expiresAtEpochSeconds: Long,
        val intervalSeconds: Long,
    ) {
        /** The part the screens show. */
        fun toDomain(): DeviceAuthorization = DeviceAuthorization(
            userCode = userCode,
            formattedUserCode = formattedUserCode,
            verificationUri = verificationUri,
            verificationUriComplete = verificationUriComplete,
            expiresAtEpochSeconds = expiresAtEpochSeconds,
            intervalSeconds = intervalSeconds,
        )
    }

    suspend fun read(): Pending? {
        val raw = context.deviceAuthorizationStore.data.first()[PENDING] ?: return null
        val fields = raw.split(SEPARATOR)
        if (fields.size != FIELD_COUNT) return null
        val expiresIn = fields[5].toLongOrNull() ?: return null
        val expiresAt = fields[6].toLongOrNull() ?: return null
        val interval = fields[7].toLongOrNull() ?: return null
        if (fields[0].isBlank() || fields[1].isBlank()) return null
        return Pending(
            deviceCode = fields[0],
            userCode = fields[1],
            formattedUserCode = fields[2],
            verificationUri = fields[3],
            verificationUriComplete = fields[4],
            expiresInSeconds = expiresIn,
            expiresAtEpochSeconds = expiresAt,
            intervalSeconds = interval,
        )
    }

    suspend fun save(pending: Pending) {
        val encoded = listOf(
            pending.deviceCode,
            pending.userCode,
            pending.formattedUserCode,
            pending.verificationUri,
            pending.verificationUriComplete,
            pending.expiresInSeconds.toString(),
            pending.expiresAtEpochSeconds.toString(),
            pending.intervalSeconds.toString(),
        ).joinToString(SEPARATOR)
        context.deviceAuthorizationStore.edit { it[PENDING] = encoded }
    }

    suspend fun clear() {
        context.deviceAuthorizationStore.edit { it.remove(PENDING) }
    }

    private companion object {
        val PENDING = stringPreferencesKey("pending_device_authorization")
        const val SEPARATOR = "\n"
        const val FIELD_COUNT = 8
    }
}
