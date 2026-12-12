package tab.aid.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import tab.aid.app.ui.settings.SettingsViewModel
import tab.aid.core.ThemeChoice

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun preferencesRoundTripThroughTheRepository() = runTest(dispatcher) {
        val preferences = FakePreferencesRepository()
        val viewModel = SettingsViewModel(
            preferences = preferences,
            config = FakeSessionRepository().config,
            biometricAvailable = true,
            onSignOut = {},
        )
        advanceUntilIdle()

        viewModel.setTheme(ThemeChoice.Dark)
        viewModel.setHaptics(false)
        viewModel.setBiometricLock(true)
        advanceUntilIdle()

        assertEquals(ThemeChoice.Dark, viewModel.state.value.theme)
        assertEquals(false, viewModel.state.value.hapticsEnabled)
        assertTrue(viewModel.state.value.biometricLockEnabled)
    }

    @Test
    fun signOutDelegatesToTheAppViewModel() = runTest(dispatcher) {
        var signedOut = false
        val viewModel = SettingsViewModel(
            preferences = FakePreferencesRepository(),
            config = FakeSessionRepository().config,
            biometricAvailable = false,
            onSignOut = { signedOut = true },
        )
        viewModel.signOut()
        assertTrue(signedOut)
    }
}
