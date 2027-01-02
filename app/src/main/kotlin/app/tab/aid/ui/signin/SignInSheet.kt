package app.tab.aid.ui.signin

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.tab.aid.R
import tab.aid.design.AceDivider
import tab.aid.design.AceListRow
import tab.aid.design.AcePrimaryButton
import tab.aid.design.AceSheet
import tab.aid.design.AceSymbols
import tab.aid.design.AceTextButton
import tab.aid.design.AceTheme
import tab.aid.design.AceTypeScale

/**
 * The ways to sign in, as one sheet — the Credential Manager shape.
 *
 * The app first tries to sign in by itself, in the background, from the Ace ID session
 * the browser already holds (see `AppViewModel.signInSilently`). When that does not land
 * — no session there, no browser, or the attempt is held back — this sheet is offered
 * instead of dropping the person on a wall of text: three plain choices, each a row,
 * with the full sign-in screen still underneath for everything else.
 */
@Composable
fun SignInSheet(
    onBrowser: () -> Unit,
    onCode: () -> Unit,
    onCreate: () -> Unit,
    onMore: () -> Unit,
    onDismiss: () -> Unit,
) {
    AceSheet(onDismissRequest = onDismiss) {
        SignInSheetContent(
            onBrowser = onBrowser,
            onCode = onCode,
            onCreate = onCreate,
            onMore = onMore,
            onDismiss = onDismiss,
        )
    }
}

/**
 * The sheet's body, without the modal container, so a JVM screen test can render it
 * without a window for the bottom sheet.
 */
@Composable
internal fun SignInSheetContent(
    onBrowser: () -> Unit,
    onCode: () -> Unit,
    onCreate: () -> Unit,
    onMore: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AceTheme.palette
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AceTheme.spacing.card)
            .padding(bottom = AceTheme.spacing.card),
    ) {
        Text(
            text = stringResource(R.string.sign_in_sheet_title),
            modifier = Modifier.semantics { heading() },
            style = AceTypeScale.Title,
            color = palette.ink,
        )
        Spacer(Modifier.height(AceTheme.spacing.tight))
        Text(
            text = stringResource(R.string.sign_in_sheet_body),
            style = AceTypeScale.Small,
            color = palette.muted,
        )
        Spacer(Modifier.height(AceTheme.spacing.step))

        AceListRow(
            title = stringResource(R.string.sign_in_continue),
            supporting = stringResource(R.string.sign_in_sheet_browser_body),
            leading = AceSymbols.Fingerprint,
            onClick = onBrowser,
        )
        AceDivider()
        AceListRow(
            title = stringResource(R.string.sign_in_with_code),
            supporting = stringResource(R.string.sign_in_sheet_code_body),
            leading = AceSymbols.Key,
            onClick = onCode,
        )
        AceDivider()
        AceListRow(
            title = stringResource(R.string.sign_in_create),
            supporting = stringResource(R.string.sign_in_sheet_create_body),
            leading = AceSymbols.User,
            onClick = onCreate,
        )

        Spacer(Modifier.height(AceTheme.spacing.step))
        AcePrimaryButton(
            text = stringResource(R.string.sign_in_sheet_more),
            onClick = onMore,
            symbol = AceSymbols.LogIn,
        )
        Spacer(Modifier.height(AceTheme.spacing.tight))
        AceTextButton(
            text = stringResource(R.string.sign_in_sheet_not_now),
            onClick = onDismiss,
        )
    }
}
