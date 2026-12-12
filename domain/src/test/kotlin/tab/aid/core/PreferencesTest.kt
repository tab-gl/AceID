package tab.aid.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PreferencesTest {

    @Test
    fun unknownOrMissingStorageValuesFallBackToFollowingTheSystem() {
        assertEquals(ThemeChoice.System, ThemeChoice.fromStorage(null))
        assertEquals(ThemeChoice.System, ThemeChoice.fromStorage("Sepia"))
        assertEquals(ThemeChoice.Dark, ThemeChoice.fromStorage("Dark"))
        assertEquals(ThemeChoice.Light, ThemeChoice.fromStorage("Light"))
    }

    @Test
    fun defaultsMatchTheDocumentedPerDevicePreferences() {
        val defaults = AppPreferences()
        assertEquals(ThemeChoice.System, defaults.theme)
        assertEquals(true, defaults.hapticsEnabled)
        assertEquals(false, defaults.biometricLockEnabled)
    }
}
