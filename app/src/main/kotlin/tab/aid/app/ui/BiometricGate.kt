package tab.aid.app.ui

import tab.aid.design.aceHeading
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tab.aid.app.R
import tab.aid.app.di.AppContainer
import tab.aid.design.AceMark
import tab.aid.design.AceSectionLabel
import tab.aid.design.AcePrimaryButton
import tab.aid.design.AceSymbols
import tab.aid.design.AceTypeScale
import tab.aid.design.AceBackdrop
import tab.aid.design.AceTheme
import tab.aid.sdk.AidBiometricOptions
import tab.aid.sdk.AidBiometricResult
import tab.aid.sdk.AidBiometricUnlock

/**
 * Optional local app lock.
 *
 * This is a *convenience* gate over an already-valid Ace ID session: it does not
 * re-authenticate the user with the provider, and it never stands in for the
 * provider's own MFA. It uses the SDK's `AidBiometricUnlock` wrapper, which is the
 * supported way to reach `BiometricPrompt`.
 *
 * If the device cannot show a prompt (no enrolment, hardware absent) the gate
 * steps aside rather than locking the user out of their own session.
 */
@Composable
fun BiometricGate(container: AppContainer, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    // Null until DataStore has answered. A default here would read as "lock off", and the
    // gate would unlock itself on the first frame before the stored switch arrived.
    val stored by container.preferencesRepository.preferences.collectAsStateWithLifecycle(
        initialValue = null as tab.aid.core.AppPreferences?,
    )

    // Read in the composition, not through LocalContext inside the effect: a resource
    // read on LocalContext.current is not configuration-aware and returns a stale string
    // after a locale or configuration change (LocalContextGetResourceValueCall).
    val promptTitle = stringResource(R.string.biometric_prompt_title)
    val failedMessage = stringResource(R.string.biometric_failed)

    var unlocked by remember { mutableStateOf(false) }
    var cancelled by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }

    val preferences = stored
    if (preferences == null) {
        LaunchScreen()
        return
    }

    // isSupported is a hardware/keyguard query, not a cheap read, and it is asked on every
    // composition of the gate. Keyed on the preference so it runs when the answer can change.
    val supported = remember(preferences.biometricLockEnabled, activity) {
        activity != null &&
            runCatching { AidBiometricUnlock.isSupported(activity) }.getOrDefault(false)
    }
    val needed = preferences.biometricLockEnabled && supported

    LaunchedEffect(needed, attempt) {
        // needed implies a non-null activity, but the compiler cannot see that through a
        // val computed from two conditions, and a crash here would lock the user out.
        val host = activity
        if (!needed || host == null) {
            unlocked = true
            return@LaunchedEffect
        }
        if (unlocked) return@LaunchedEffect
        cancelled = false
        failure = null
        when (AidBiometricUnlock.unlock(host, AidBiometricOptions(title = promptTitle))) {
            AidBiometricResult.Succeeded, AidBiometricResult.Unavailable -> unlocked = true
            is AidBiometricResult.Failed -> failure = failedMessage
            AidBiometricResult.Cancelled -> cancelled = true
        }
    }

    if (unlocked || !needed) {
        content()
        return
    }

    AceBackdrop(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(AceTheme.spacing.screenGutter),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AceMark(size = 56.dp, tint = AceTheme.palette.ink)
            Spacer(Modifier.height(AceTheme.spacing.section))
            AceSectionLabel(stringResource(R.string.biometric_locked))
            Spacer(Modifier.height(AceTheme.spacing.step))
            Text(
                text = aceHeading(stringResource(R.string.biometric_title)),
                style = AceTypeScale.Title,
                color = AceTheme.palette.ink,
            )
            Spacer(Modifier.height(AceTheme.spacing.step))
            Text(
                text = failure
                    ?: stringResource(
                        if (cancelled) R.string.biometric_cancelled else R.string.biometric_body,
                    ),
                style = AceTypeScale.Body,
                color = AceTheme.palette.muted,
            )
            Spacer(Modifier.height(AceTheme.spacing.section))
            AcePrimaryButton(
                text = stringResource(R.string.biometric_unlock),
                symbol = AceSymbols.Fingerprint,
                onClick = { attempt += 1 },
            )
        }
    }
}
