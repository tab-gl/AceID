package app.tab.aid.ui.onboarding

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.onboardingStore: DataStore<Preferences> by preferencesDataStore(
    name = "ace_id_onboarding",
)

/**
 * Whether the welcome tour has been seen.
 *
 * The web account shows the tour once and never again; the app keeps the same promise
 * with one boolean, written when the tour is finished or skipped. Kept apart from the
 * preferences because it is a one-time marker, not a setting anyone changes.
 */
class OnboardingStore(private val context: Context) {

    suspend fun completed(): Boolean = context.onboardingStore.data.first()[SEEN] == true

    suspend fun markCompleted() {
        context.onboardingStore.edit { it[SEEN] = true }
    }

    private companion object {
        val SEEN = booleanPreferencesKey("welcome_tour_seen")
    }
}
