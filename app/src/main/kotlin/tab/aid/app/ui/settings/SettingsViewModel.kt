package tab.aid.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import tab.aid.core.AppPreferences
import tab.aid.core.AceIdConfig
import tab.aid.core.PreferencesRepository
import tab.aid.core.ThemeChoice

/**
 * Settings state. Appearance, haptics and the local app lock are per-device
 * preferences, as Ace ID documents; they are never written to the server.
 */
class SettingsViewModel(
    private val preferences: PreferencesRepository,
    val config: AceIdConfig,
    val biometricAvailable: Boolean,
    private val onSignOut: () -> Unit,
) : ViewModel() {

    private val _preferences = MutableStateFlow(AppPreferences())
    val state: StateFlow<AppPreferences> = _preferences.asStateFlow()

    init {
        viewModelScope.launch {
            preferences.preferences.collect { _preferences.value = it }
        }
    }

    fun setTheme(choice: ThemeChoice) {
        viewModelScope.launch { preferences.setTheme(choice) }
    }

    fun setHaptics(enabled: Boolean) {
        viewModelScope.launch { preferences.setHapticsEnabled(enabled) }
    }

    fun setBiometricLock(enabled: Boolean) {
        viewModelScope.launch { preferences.setBiometricLockEnabled(enabled) }
    }

    fun setDeveloperMode(enabled: Boolean) {
        viewModelScope.launch { preferences.setDeveloperMode(enabled) }
    }

    fun setNotifications(enabled: Boolean) {
        viewModelScope.launch { preferences.setNotificationsEnabled(enabled) }
    }

    fun signOut() = onSignOut()
}
