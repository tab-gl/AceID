package tab.aid.core

/** How the app chooses between the light and dark Ace ID palettes. */
enum class ThemeChoice {
    /** Follow the device setting. */
    System,
    Light,
    Dark;

    companion object {
        fun fromStorage(raw: String?): ThemeChoice =
            entries.firstOrNull { it.name == raw } ?: System
    }
}

/**
 * Browser-local preferences. Ace ID documents theme, language and haptics as
 * per-device settings, so these are stored on the device and never synced.
 */
data class AppPreferences(
    val theme: ThemeChoice = ThemeChoice.System,
    val hapticsEnabled: Boolean = true,
    val biometricLockEnabled: Boolean = false,
    /** Off by default: diagnostics, identifiers and developer pages stay hidden. */
    val developerMode: Boolean = false,
    /**
     * Periodic sign-in alerts. Off until the person turns them on in Settings, because a
     * notification channel nobody asked for is the fastest way to be muted.
     */
    val notificationsEnabled: Boolean = false,
)
