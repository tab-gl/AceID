package tab.aid.app.notify

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

private val Context.notificationStore: DataStore<Preferences> by preferencesDataStore(
    name = "ace_id_notifications",
)

/**
 * How far the sign-in check has read the activity log.
 *
 * A separate store from the preferences: this is a cursor, not a setting, and it is read
 * and written from a worker on a background thread. [lastSeen] and [markSeen] block on
 * the first read — the worker already runs on its own thread, and the value is one number.
 */
class NotificationMarker(private val context: Context) {

    /** Epoch seconds of the newest entry already announced, or 0 before the first run. */
    fun lastSeen(): Long = runBlocking {
        context.notificationStore.data.first()[SEEN] ?: 0L
    }

    fun markSeen(epochSeconds: Long) {
        runBlocking {
            context.notificationStore.edit { it[SEEN] = epochSeconds }
        }
    }

    private companion object {
        val SEEN = longPreferencesKey("activity_seen_epoch_seconds")
    }
}
