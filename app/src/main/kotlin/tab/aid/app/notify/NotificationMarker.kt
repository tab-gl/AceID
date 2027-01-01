package tab.aid.app.notify

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.notificationStore: DataStore<Preferences> by preferencesDataStore(
    name = "ace_id_notifications",
)

/**
 * How far the sign-in check has read the activity log.
 *
 * A separate store from the preferences: this is a cursor, not a setting. It is read and
 * written from [ActivityCheckWorker]'s coroutine, so both calls suspend rather than block
 * the worker thread (DataStore does its I/O off the caller's thread; `runBlocking` here
 * would park a WorkManager thread for the duration of the disk read).
 */
class NotificationMarker(private val context: Context) {

    /** Epoch seconds of the newest entry already announced, or 0 before the first run. */
    suspend fun lastSeen(): Long =
        context.notificationStore.data.first()[SEEN] ?: 0L

    suspend fun markSeen(epochSeconds: Long) {
        context.notificationStore.edit { it[SEEN] = epochSeconds }
    }

    private companion object {
        val SEEN = longPreferencesKey("activity_seen_epoch_seconds")
    }
}
