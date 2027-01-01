package app.tab.aid.ui.signin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tab.aid.R
import app.tab.aid.ui.failureMessage
import tab.aid.design.AceIconButton
import tab.aid.design.AceNotice
import tab.aid.design.AceNoticeTone
import tab.aid.design.AcePrimaryButton
import tab.aid.design.AceSheet
import tab.aid.design.AceSymbols
import tab.aid.design.AceTextButton
import tab.aid.design.AceTheme
import tab.aid.design.AceTypeScale

/**
 * "Sign in with a code": the device authorization sheet (RFC 8628).
 *
 * The code is the one thing on screen that matters, so it is set in the heading face at
 * display size, grouped the way the provider's page shows it, with the copy action next
 * to it. Everything else — where to type it, how long it lasts, the waiting line — is
 * quiet supporting text. Dismissing the sheet does not cancel the poll; the ViewModel
 * owns that, so an approval that lands later still signs in.
 */
@Composable
fun DeviceCodeSheet(
    state: DeviceCodeViewModel.UiState,
    onCopy: () -> Unit,
    onOpenBrowser: (String) -> Unit,
    onNewCode: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    AceSheet(onDismissRequest = onDismiss) {
        DeviceCodeSheetContent(
            state = state,
            onCopy = onCopy,
            onOpenBrowser = onOpenBrowser,
            onNewCode = onNewCode,
            onCancel = onCancel,
        )
    }
}

/**
 * The sheet's body, without the modal container.
 *
 * Split out so a screen test can render it in the JVM (Robolectric) without a window
 * for the bottom sheet: the grouped code, the countdown and the copy button are what
 * the person meets, and they are asserted directly.
 */
@Composable
internal fun DeviceCodeSheetContent(
    state: DeviceCodeViewModel.UiState,
    onCopy: () -> Unit,
    onOpenBrowser: (String) -> Unit,
    onNewCode: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AceTheme.palette
    val clipboard = LocalClipboardManager.current
    val authorization = state.authorization

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AceTheme.spacing.card)
            .padding(bottom = AceTheme.spacing.card),
    ) {
        Text(
            text = stringResource(R.string.device_code_title),
            style = AceTypeScale.Title,
            color = palette.ink,
        )
        Spacer(Modifier.height(AceTheme.spacing.tight))
        Text(
            text = stringResource(R.string.device_code_body),
            style = AceTypeScale.Small,
            color = palette.muted,
        )
        Spacer(Modifier.height(AceTheme.spacing.card))

        if (authorization != null && !state.expired && state.failureKind == null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = authorization.formattedUserCode,
                    style = AceTypeScale.Display,
                    color = palette.ink,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.width(AceTheme.spacing.tight))
                AceIconButton(
                    symbol = AceSymbols.Copy,
                    contentDescription = stringResource(R.string.device_code_copy),
                    onClick = {
                        clipboard.setText(AnnotatedString(authorization.formattedUserCode))
                        onCopy()
                    },
                )
            }
            Spacer(Modifier.height(AceTheme.spacing.step))
            Text(
                text = stringResource(R.string.device_code_waiting),
                style = AceTypeScale.Small,
                color = palette.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(AceTheme.spacing.step))
            Text(
                text = stringResource(R.string.device_code_expires_in, countdown(state.remainingSeconds)),
                style = AceTypeScale.Small,
                color = palette.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(AceTheme.spacing.card))
            AcePrimaryButton(
                text = stringResource(R.string.device_code_open_browser),
                onClick = { onOpenBrowser(authorization.verificationUriComplete) },
                symbol = AceSymbols.External,
            )
            Spacer(Modifier.height(AceTheme.spacing.step))
            AceTextButton(
                text = stringResource(R.string.device_code_cancel),
                onClick = onCancel,
            )
        } else {
            val kind = state.failureKind
            if (kind != null) {
                AceNotice(
                    text = failureMessage(kind = kind, detail = state.failureDetail),
                    tone = AceNoticeTone.Error,
                )
                Spacer(Modifier.height(AceTheme.spacing.step))
            } else if (state.expired) {
                AceNotice(
                    text = stringResource(R.string.device_code_expired),
                    tone = AceNoticeTone.Info,
                )
                Spacer(Modifier.height(AceTheme.spacing.step))
            }
            AcePrimaryButton(
                text = stringResource(R.string.device_code_new_code),
                onClick = onNewCode,
                loading = state.starting,
                symbol = AceSymbols.Refresh,
            )
            Spacer(Modifier.height(AceTheme.spacing.step))
            AceTextButton(
                text = stringResource(R.string.device_code_cancel),
                onClick = onCancel,
            )
        }
    }
}

/** `m:ss` — a countdown that never runs long. */
private fun countdown(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val minutes = safe / 60
    val rest = safe % 60
    return "$minutes:${rest.toString().padStart(2, '0')}"
}
