package tab.aid.app.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * Haptics, as the Settings switch promises them.
 *
 * Ace ID documents haptics as a per-device preference, so the switch has to do
 * something: every meaningful completion (sign-in, refresh, unlock, copy) asks for a
 * light tick, and the switch's own [Enabled] flag means turning it off really is off.
 *
 * This is a thin, testable seam rather than a `LocalHapticFeedback` call sprinkled
 * through screens: the preference lives in one place, and the no-op implementation the
 * tests use cannot accidentally vibrate. Nothing here needs the `VIBRATE` permission —
 * `HapticFeedbackConstants` are view-driven effects, not the vibrator API.
 */
interface Haptics {
    fun tick()
    fun confirm()

    /** Used by tests and by previews; never does anything. */
    object None : Haptics {
        override fun tick() = Unit
        override fun confirm() = Unit
    }
}

/** A [Haptics] that respects the user's switch and never throws on a detached view. */
class ViewHaptics(private val view: View, private val enabled: () -> Boolean) : Haptics {

    override fun tick() = perform(HapticFeedbackConstants.KEYBOARD_TAP)

    override fun confirm() = perform(
        // CONFIRM arrived in API 30. It is an inlined int, so the call compiles and runs on
        // API 26-29, where the platform does not know that effect and silently does nothing:
        // a "saved" confirmation with no confirmation. Up to API 29 a virtual key press is
        // the closest effect the platform has.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
    )

    private fun perform(constant: Int) {
        if (!enabled()) return
        runCatching { view.performHapticFeedback(constant) }
    }
}

/** The active [Haptics] for this composition. Defaults to a no-op. */
val LocalHaptics = compositionLocalOf<Haptics> { Haptics.None }

/**
 * Provides haptics for the subtree, bound to the same preference flow the Settings
 * screen writes. Suppressed entirely when the platform is in a power-save-ish state
 * where view effects are ignored (the call simply does nothing there).
 */
@Composable
fun ProvideHaptics(enabled: Boolean, content: @Composable () -> Unit) {
    val view = LocalView.current
    val haptics = remember(view, enabled) { ViewHaptics(view, enabled = { enabled }) }
    androidx.compose.runtime.CompositionLocalProvider(LocalHaptics provides haptics, content = content)
}
