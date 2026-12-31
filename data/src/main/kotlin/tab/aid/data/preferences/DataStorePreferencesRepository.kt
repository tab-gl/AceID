package tab.aid.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import tab.aid.core.AppPreferences
import tab.aid.core.PreferencesRepository
import tab.aid.core.ThemeChoice
import java.io.IOException

private val Context.preferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ace_id_preferences",
)

/**
 * Per-device preferences in DataStore.
 *
 * Nothing sensitive is stored here: tokens live in the SDK's Keystore-backed
 * store, and this file holds appearance and behaviour switches only. A corrupt
 * file degrades to defaults instead of crashing the app.
 */
class DataStorePreferencesRepository(
    private val context: Context,
) : PreferencesRepository {

    override val preferences: Flow<AppPreferences> = context.preferencesDataStore.data
        .catch { error -> if (error is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw error }
        .map { stored ->
            AppPreferences(
                theme = ThemeChoice.fromStorage(stored[THEME]),
                hapticsEnabled = stored[HAPTICS] ?: true,
                biometricLockEnabled = stored[BIOMETRIC_LOCK] ?: false,
                developerMode = stored[DEVELOPER] ?: false,
                notificationsEnabled = stored[NOTIFICATIONS] ?: false,
            )
        }

    override suspend fun setTheme(choice: ThemeChoice) {
        context.preferencesDataStore.edit { it[THEME] = choice.name }
    }

    override suspend fun setHapticsEnabled(enabled: Boolean) {
        context.preferencesDataStore.edit { it[HAPTICS] = enabled }
    }

    override suspend fun setBiometricLockEnabled(enabled: Boolean) {
        context.preferencesDataStore.edit { it[BIOMETRIC_LOCK] = enabled }
    }

    override suspend fun setDeveloperMode(enabled: Boolean) {
        context.preferencesDataStore.edit { it[DEVELOPER] = enabled }
    }

    override suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.preferencesDataStore.edit { it[NOTIFICATIONS] = enabled }
    }

    private companion object {
        val DEVELOPER = booleanPreferencesKey("developer_mode")
        val THEME = stringPreferencesKey("theme")
        val HAPTICS = booleanPreferencesKey("haptics")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        val NOTIFICATIONS = booleanPreferencesKey("notifications")
    }
}
