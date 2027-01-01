package tab.aid.app.ui.signin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tab.aid.app.R
import tab.aid.design.AceBackdrop
import tab.aid.design.AceBrandLockup
import tab.aid.design.AceCard
import tab.aid.design.AceDivider
import tab.aid.design.AceEyebrow
import tab.aid.design.AceIcon
import tab.aid.design.AceNotice
import tab.aid.design.AceNoticeTone
import tab.aid.design.AcePrimaryButton
import tab.aid.design.AceProvider
import tab.aid.design.AceProviderButton
import tab.aid.design.AceSecondaryButton
import tab.aid.design.AcePillShape
import tab.aid.design.AceStatusChip
import tab.aid.design.AceSymbols
import tab.aid.design.AceTextField
import tab.aid.design.AceTheme
import tab.aid.design.AceTypeScale

/**
 * The sign-in surface.
 *
 * Composition follows the real page at `identity.ace-base.cc/login`, in the same
 * order: brand row → eyebrow → CS Asena Pixel display heading → subtitle → a card
 * with the primary action → the alternative-method divider → the sign-up line → the
 * security footnote.
 *
 * Two things are deliberately different from a naive port:
 *
 * 1. **There is no password form.** Ace ID authenticates with a server-side browser
 *    session (HTTP-only cookies, passkeys, TOTP, device approval, social OAuth
 *    callbacks). A native field set would either collect a password and post it
 *    somewhere that is not the browser's own origin — a credential path the product
 *    does not have — or script the web form in a hidden WebView. Instead the card
 *    hands off to the identity service in a Custom Tab: same session, same MFA, same
 *    passkey prompts.
 *
 * 2. **The alternative methods are described, not faked.** Passkey, authenticator
 *    code, QR and the social providers are all chosen *on the Ace ID page*, because
 *    that is where the flows live. They are listed as what the next screen offers,
 *    with a link to the page, rather than as buttons that would do nothing.
 */
@Composable
fun SignInScreen(
    signingIn: Boolean,
    misconfigured: Boolean,
    issuer: String,
    message: String?,
    onSignIn: (loginHint: String?) -> Unit,
    onDismissMessage: () -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSignInWithCode: () -> Unit = {},
) {
    val palette = AceTheme.palette
    var showHint by rememberSaveable { mutableStateOf(false) }
    var hint by rememberSaveable { mutableStateOf("") }
    val base = issuer.trimEnd('/')

    AceBackdrop(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AceTheme.spacing.screenGutter, vertical = AceTheme.spacing.section),
        ) {
            Spacer(Modifier.height(AceTheme.spacing.step))

            // `.brand { gap:10px; margin-bottom:30px }`
            AceBrandLockup()
            Spacer(Modifier.height(AceTheme.spacing.display))

            AceEyebrow(stringResource(R.string.sign_in_eyebrow))
            Spacer(Modifier.height(AceTheme.spacing.tight))
            Text(
                text = stringResource(R.string.sign_in_title),
                modifier = Modifier.semantics { heading() },
                style = AceTypeScale.Display,
                color = palette.ink,
            )
            Spacer(Modifier.height(AceTheme.spacing.step))
            Text(
                text = stringResource(R.string.sign_in_subtitle),
                style = AceTypeScale.Subtitle,
                color = palette.muted,
            )
            Spacer(Modifier.height(AceTheme.spacing.display))

            // `.card` — the ink-bordered surface, no radius.
            AceCard(strong = true) {
                if (misconfigured) {
                    AceNotice(
                        text = stringResource(R.string.sign_in_misconfigured),
                        tone = AceNoticeTone.Error,
                        title = stringResource(R.string.sign_in_misconfigured_title),
                    )
                    Spacer(Modifier.height(AceTheme.spacing.field))
                }

                if (message != null) {
                    AceNotice(
                        text = message,
                        tone = AceNoticeTone.Warning,
                        action = { AceSecondaryButton(text = stringResource(R.string.sign_in_dismiss), onClick = onDismissMessage) },
                    )
                    Spacer(Modifier.height(AceTheme.spacing.field))
                }

                if (showHint) {
                    AceTextField(
                        value = hint,
                        onValueChange = { hint = it },
                        label = stringResource(R.string.sign_in_email_label),
                        placeholder = stringResource(R.string.sign_in_email_placeholder),
                        enabled = !signingIn,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Go,
                        ),
                        keyboardActions = KeyboardActions(
                            onGo = { onSignIn(hint.takeIf { it.isNotBlank() }) },
                        ),
                    )
                    Spacer(Modifier.height(AceTheme.spacing.field))
                }

                AcePrimaryButton(
                    text = stringResource(if (signingIn) R.string.sign_in_waiting else R.string.sign_in_continue),
                    onClick = { onSignIn(hint.takeIf { it.isNotBlank() }) },
                    enabled = !misconfigured,
                    loading = signingIn,
                    symbol = AceSymbols.Fingerprint,
                )
                Spacer(Modifier.height(AceTheme.spacing.step))
                // The device grant (RFC 8628): a code typed on any device, no browser
                // handoff on this one. Same visual weight as the primary action, a step
                // quieter — it is an alternative, not the default.
                AceSecondaryButton(
                    text = stringResource(R.string.sign_in_with_code),
                    onClick = onSignInWithCode,
                    enabled = !signingIn,
                    symbol = AceSymbols.Key,
                )
                Spacer(Modifier.height(AceTheme.spacing.step))
                Text(
                    text = stringResource(R.string.sign_in_methods),
                    style = AceTypeScale.Small,
                    color = palette.muted,
                )

                if (!showHint) {
                    Spacer(Modifier.height(AceTheme.spacing.tight))
                    HintToggle(onClick = { showHint = true })
                }

                Spacer(Modifier.height(AceTheme.spacing.field))
                MethodDivider(stringResource(R.string.sign_in_next_screen))
                Spacer(Modifier.height(AceTheme.spacing.tight))

                // The three social providers are the product's own buttons (`.social-button`).
                // They start the same authorization as the primary button, so the person picks
                // the provider on the identity page and is returned to the app. Opening the
                // bare /login page signed in the browser only.
                listOf(
                    AceProvider.GitHub to R.string.provider_github,
                    AceProvider.Microsoft to R.string.provider_microsoft,
                    AceProvider.Discord to R.string.provider_discord,
                ).forEach { (provider, name) ->
                    AceProviderButton(
                        label = stringResource(R.string.sign_in_provider, stringResource(name)),
                        provider = provider,
                        onClick = { onSignIn(hint.takeIf { it.isNotBlank() }) },
                        enabled = !signingIn,
                    )
                    Spacer(Modifier.height(AceTheme.spacing.step))
                }
                Spacer(Modifier.height(AceTheme.spacing.half))
                Row(horizontalArrangement = Arrangement.spacedBy(AceTheme.spacing.tight)) {
                    MethodPill(stringResource(R.string.sign_in_passkey), AceSymbols.Key, Modifier.weight(1f))
                    MethodPill(stringResource(R.string.sign_in_code), AceSymbols.Clock, Modifier.weight(1f))
                }
                Spacer(Modifier.height(AceTheme.spacing.step))
                Row(horizontalArrangement = Arrangement.spacedBy(AceTheme.spacing.tight)) {
                    MethodPill(stringResource(R.string.sign_in_magic_link), AceSymbols.Mail, Modifier.weight(1f))
                    MethodPill(stringResource(R.string.sign_in_qr), AceSymbols.Qr, Modifier.weight(1f))
                }
                Spacer(Modifier.height(AceTheme.spacing.tight))
                Text(
                    text = stringResource(R.string.sign_in_browser_return),
                    style = AceTypeScale.Small,
                    color = palette.muted,
                )

                Spacer(Modifier.height(AceTheme.spacing.field))
                AceDivider()
                Spacer(Modifier.height(AceTheme.spacing.card))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.sign_in_new_to_ace),
                        style = AceTypeScale.Small,
                        color = palette.muted,
                    )
                    Spacer(Modifier.width(6.dp))
                    TextLink(
                        text = stringResource(R.string.sign_in_create),
                        onClick = { onOpenUrl("$base/register") },
                        label = stringResource(R.string.sign_in_create_label),
                    )
                }
            }

            Spacer(Modifier.height(AceTheme.spacing.section))
            SecurityFootnote(onOpenUrl = onOpenUrl, base = base)
        }
    }
}

/** `.auth-method-divider` — a centred label between two hairlines. */
@Composable
private fun MethodDivider(label: String) {
    val palette = AceTheme.palette
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Hairline(Modifier.weight(1f))
        Text(
            text = label,
            style = AceTypeScale.Small,
            color = palette.muted,
            modifier = Modifier.padding(horizontal = AceTheme.spacing.tight),
        )
        Hairline(Modifier.weight(1f))
    }
}

@Composable
private fun Hairline(modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(AceTheme.spacing.hairline)
            .fillMaxWidth()
            .background(AceTheme.palette.lineSoft),
    )
}

/**
 * A method the identity page offers. Static, and marked as such: this is a description
 * of the next screen, not a control.
 */
@Composable
private fun MethodPill(label: String, symbol: AceSymbols, modifier: Modifier = Modifier) {
    val palette = AceTheme.palette
    Row(
        modifier = modifier
            .height(40.dp)
            .border(AceTheme.spacing.hairline, palette.lineSoft, AcePillShape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AceIcon(symbol = symbol, size = 16.dp, tint = palette.muted)
        Text(
            text = label,
            style = AceTypeScale.Small.copy(fontWeight = FontWeight.SemiBold),
            color = palette.muted,
            maxLines = 1,
        )
    }
}

/** An inline link in the product's idiom: ink text, no colour accent, 48dp target. */
@Composable
private fun TextLink(
    text: String,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = AceTypeScale.Small.copy(fontWeight = FontWeight.SemiBold),
        color = AceTheme.palette.ink,
        modifier = modifier
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(vertical = 12.dp),
    )
}

@Composable
private fun HintToggle(onClick: () -> Unit) {
    val palette = AceTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.sign_in_hint_action), onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.sign_in_hint_prompt),
            style = AceTypeScale.Small,
            color = palette.muted,
            modifier = Modifier.weight(1f),
        )
        AceStatusChip(label = stringResource(R.string.sign_in_hint_chip), tone = palette.muted)
    }
}

/**
 * `.security` — the footnote under the form: a hairline rule, then small muted copy
 * with a padlock glyph, plus the two legal pages the product links here.
 */
@Composable
private fun SecurityFootnote(onOpenUrl: (String) -> Unit, base: String) {
    val palette = AceTheme.palette
    Column {
        AceDivider()
        Spacer(Modifier.height(AceTheme.spacing.card))
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AceIcon(symbol = AceSymbols.Lock, size = 14.dp, tint = palette.muted)
            Text(
                text = stringResource(R.string.sign_in_security_note),
                style = AceTypeScale.Small.copy(fontSize = 11.sp, lineHeight = 16.sp),
                color = palette.muted,
            )
        }
        Spacer(Modifier.height(AceTheme.spacing.tight))
        Row(horizontalArrangement = Arrangement.spacedBy(AceTheme.spacing.card)) {
            TextLink(
                text = stringResource(R.string.sign_in_privacy),
                onClick = { onOpenUrl("$base/privacy") },
                label = stringResource(R.string.sign_in_privacy_label),
            )
            TextLink(
                text = stringResource(R.string.sign_in_terms),
                onClick = { onOpenUrl("$base/terms") },
                label = stringResource(R.string.sign_in_terms_label),
            )
        }
    }
}
