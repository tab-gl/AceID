package app.tab.aid.ui.identity

import androidx.compose.ui.text.style.TextOverflow
import tab.aid.design.aceHeading
import tab.aid.design.AceCopyId
import app.tab.aid.ui.LocalDeveloperMode
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import app.tab.aid.R
import app.tab.aid.ui.failureMessage
import tab.aid.core.Account
import tab.aid.core.ProfileChange
import tab.aid.design.AceAvatar
import tab.aid.design.AceMotion
import tab.aid.design.AceCard
import tab.aid.design.AceCopyableValue
import tab.aid.design.AceDivider
import tab.aid.design.AceErrorState
import tab.aid.design.AceIcon
import tab.aid.design.AceListSkeleton
import tab.aid.design.AceNotice
import tab.aid.design.AceNoticeTone
import tab.aid.design.AcePageHeading
import tab.aid.design.AceSectionLabel
import tab.aid.design.AceKeyValue
import tab.aid.design.AceStatusChip
import tab.aid.design.AceSymbols
import tab.aid.design.AceTextButton
import tab.aid.design.AceTheme
import tab.aid.design.AceTypeScale

/**
 * Profile.
 *
 * Shows the OIDC claim set the session was issued for. Labels use Ace ID's own
 * vocabulary (Subject, Username, Email, Picture) rather than raw claim keys, and
 * unknown claims fall through under "Additional claims" so the app never hides
 * something the identity service chose to return.
 */
@Composable
fun IdentityScreen(
    state: IdentityViewModel.UiState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenEditor: () -> Unit = {},
    onCloseEditor: () -> Unit = {},
    onSave: (ProfileChange) -> Unit = {},
) {
    val palette = AceTheme.palette
    // A save closes the sheet; the confirmation sits on the screen it came from and
    // clears itself, so the next visit does not show a stale "updated".
    var showSaved by remember { mutableStateOf(false) }
    LaunchedEffect(state.savedAt) {
        if (state.savedAt > 0) {
            showSaved = true
            delay(2_500)
            showSaved = false
        }
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AceTheme.spacing.screenGutter),
    ) {
        Spacer(Modifier.height(AceTheme.spacing.tight))
        AcePageHeading(
            eyebrow = stringResource(R.string.identity_eyebrow),
            title = stringResource(R.string.identity_title),
            supporting = stringResource(R.string.identity_supporting),
        )
        Spacer(Modifier.height(AceTheme.spacing.card))

        when {
            state.loading -> AceListSkeleton(rows = 4)

            state.account == null -> AceErrorState(
                title = stringResource(R.string.identity_unavailable),
                body = if (state.errorKind != null) {
                    failureMessage(kind = state.errorKind, detail = state.errorDetail)
                } else {
                    stringResource(R.string.identity_unavailable_body)
                },
                onRetry = onRefresh,
            )

            else -> {
                if (state.refreshing) {
                    AceNotice(text = stringResource(R.string.identity_refreshing), tone = AceNoticeTone.Info)
                    Spacer(Modifier.height(AceTheme.spacing.tight))
                }
                if (showSaved) {
                    AceNotice(
                        text = stringResource(R.string.identity_edit_saved),
                        tone = AceNoticeTone.Success,
                    )
                    Spacer(Modifier.height(AceTheme.spacing.tight))
                }
                ProfileHeader(account = state.account, emailVerified = state.emailVerified)
                Spacer(Modifier.height(AceTheme.spacing.card))
                ProfileDetailsCard(account = state.account, onEdit = onOpenEditor)
                Spacer(Modifier.height(AceTheme.spacing.card))
                if (LocalDeveloperMode.current) {
                    ClaimsCard(account = state.account)
                    Spacer(Modifier.height(AceTheme.spacing.card))
                }
                ManageNotice()
            }
        }
        Spacer(Modifier.height(AceTheme.spacing.display))
    }

    // The Edit profile sheet lives outside the scrolling column: it is its own window.
    val account = state.account
    if (state.editorOpen && account != null) {
        EditProfileSheet(
            details = account.details,
            saving = state.saving,
            errorKind = state.saveErrorKind,
            errorDetail = state.saveErrorDetail,
            onSave = onSave,
            onDismiss = onCloseEditor,
        )
    }
}

/**
 * The identity service's own profile fields — the ones the account page edits. A field
 * the document did not carry reads "Not set" rather than a blank line, so a missing value
 * is visibly missing.
 */
@Composable
private fun ProfileDetailsCard(account: Account, onEdit: () -> Unit) {
    val palette = AceTheme.palette
    val details = account.details
    val notSet = stringResource(R.string.identity_not_set)
    val rows = listOf(
        stringResource(R.string.identity_field_display_name) to details.displayName,
        stringResource(R.string.identity_field_username) to details.username,
        stringResource(R.string.identity_field_email) to details.email,
        stringResource(R.string.identity_field_birth_date) to details.birthDate,
        stringResource(R.string.identity_field_birth_year) to details.birthYear?.toString(),
        stringResource(R.string.identity_field_gender) to details.gender,
        stringResource(R.string.identity_field_timezone) to details.timezone,
    )

    // The card resizes with the expressive spring when a save changes a value, so the
    // edited row settles instead of jumping.
    AceCard(modifier = Modifier.fillMaxWidth().animateContentSize(animationSpec = AceMotion.spatial())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AceSectionLabel(stringResource(R.string.identity_details_label))
            Spacer(Modifier.weight(1f))
            AceTextButton(
                text = stringResource(R.string.identity_edit_profile),
                onClick = onEdit,
            )
        }
        Spacer(Modifier.height(AceTheme.spacing.tight))
        rows.forEachIndexed { index, (label, value) ->
            if (index > 0) Spacer(Modifier.height(AceTheme.spacing.tight))
            AceKeyValue(
                label = label,
                value = value?.takeIf { it.isNotBlank() } ?: notSet,
            )
        }
    }
}

@Composable
private fun ProfileHeader(account: Account, emailVerified: Boolean?) {
    val palette = AceTheme.palette
    AceCard(modifier = Modifier.fillMaxWidth(), strong = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AceAvatar(
                initials = account.initials,
                size = 64.dp,
                background = palette.ink,
                foreground = palette.background,
                imageUrl = account.pictureUrl,
            )
            Spacer(Modifier.width(AceTheme.spacing.tight))
            Column(Modifier.weight(1f)) {
                Text(
                    text = aceHeading(account.handle),
                    style = AceTypeScale.Section.copy(fontSize = 22.sp, lineHeight = 26.sp),
                    color = palette.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val name = account.displayName
                if (name != null && name != account.handle) {
                    Text(text = name, style = AceTypeScale.Small, color = palette.muted)
                }
                if (account.subject.isNotBlank()) {
                    AceCopyId(
                        value = account.subject,
                        copyDescription = stringResource(R.string.identity_copy_id),
                        copiedDescription = stringResource(R.string.identity_id_copied),
                    )
                }
                val email = account.email
                if (email != null) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = email,
                            style = AceTypeScale.Small,
                            color = palette.muted,
                        )
                        if (emailVerified == true) {
                            Spacer(Modifier.width(6.dp))
                            AceIcon(AceSymbols.Check, size = 14.dp, tint = palette.success)
                        }
                    }
                }
            }
        }
        if (emailVerified != null) {
            Spacer(Modifier.height(AceTheme.spacing.tight))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AceStatusChip(
                    label = stringResource(
                        if (emailVerified) R.string.identity_email_verified else R.string.identity_email_unverified,
                    ),
                    tone = if (emailVerified) palette.success else palette.ink,
                )
                Spacer(Modifier.width(8.dp))
                if (LocalDeveloperMode.current) {
                    AceStatusChip(label = stringResource(R.string.identity_oidc_chip), tone = palette.ink)
                }
            }
        }
    }
}

@Composable
private fun ClaimsCard(account: Account) {
    val palette = AceTheme.palette
    val known = buildList {
        add(stringResource(R.string.identity_claim_subject) to account.subject)
        account.username?.let { add(stringResource(R.string.identity_claim_username) to it) }
        account.displayName?.let { add(stringResource(R.string.identity_claim_display_name) to it) }
        account.email?.let { add(stringResource(R.string.identity_claim_email) to it) }
        account.pictureUrl?.let { add(stringResource(R.string.identity_claim_picture) to it) }
    }.filter { it.second.isNotBlank() }

    AceCard(modifier = Modifier.fillMaxWidth(), contentPadding = 0.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AceTheme.spacing.tight, vertical = AceTheme.spacing.tight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AceSectionLabel(stringResource(R.string.identity_claims_label))
            Spacer(Modifier.weight(1f))
            AceStatusChip(
                label = pluralStringResource(
                    R.plurals.identity_claim_count,
                    known.size + account.claims.size,
                    known.size + account.claims.size,
                ),
                tone = palette.muted,
            )
        }
        AceDivider()
        known.forEach { (label, value) ->
            ClaimRow(label = label, value = value)
            AceDivider(Modifier.padding(start = AceTheme.spacing.tight))
        }
        if (account.claims.isNotEmpty()) {
            Row(
                modifier = Modifier.padding(
                    horizontal = AceTheme.spacing.tight,
                    vertical = AceTheme.spacing.tight,
                ),
            ) {
                AceSectionLabel(stringResource(R.string.identity_extra_claims))
            }
            account.claims.toSortedMap().forEach { (key, value) ->
                ClaimRow(label = key, value = value)
                AceDivider(Modifier.padding(start = AceTheme.spacing.tight))
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun ClaimRow(label: String, value: String) {
    AceCopyableValue(
        label = label,
        value = value,
        copyDescription = stringResource(R.string.identity_copy_claim, label),
        modifier = Modifier.padding(horizontal = AceTheme.spacing.tight, vertical = 10.dp),
    )
}

@Composable
private fun ManageNotice() {
    // Was a hand-built soft box with its own border, padding and icon — a second
    // rendering of a notice that the design system already defines. AceNotice also
    // carries the live-region semantics this copy needs.
    AceNotice(
        text = stringResource(R.string.identity_manage_note),
        tone = AceNoticeTone.Info,
    )
}
