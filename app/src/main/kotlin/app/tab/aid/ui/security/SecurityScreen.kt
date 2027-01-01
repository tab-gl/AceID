package app.tab.aid.ui.security

import app.tab.aid.ui.LocalDeveloperMode
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tab.aid.R
import app.tab.aid.ui.failureMessage
import tab.aid.core.AccountDevice
import tab.aid.core.ServiceHealth
import tab.aid.core.SessionStatus
import tab.aid.design.AceActionTile
import tab.aid.design.AceCard
import tab.aid.design.AceDivider
import tab.aid.design.AceIcon
import tab.aid.design.AceListSkeleton
import tab.aid.design.AceNotice
import tab.aid.design.AceNoticeTone
import tab.aid.design.AcePageHeading
import tab.aid.design.AceSecondaryButton
import tab.aid.design.AceSectionLabel
import tab.aid.design.AceSpinner
import tab.aid.design.AceCircleShape
import tab.aid.design.AceStatusChip
import tab.aid.design.AceSymbols
import tab.aid.design.AceTheme
import tab.aid.design.AceTypeScale

/**
 * Security.
 *
 * Two honest groups: what this client can read (the verified OIDC session, account device
 * records, and service health) and what must be managed on the identity service (passkeys,
 * authenticators, recovery). The public API has no factor-management endpoints, so this
 * screen links to the service rather than pretending to offer local toggles.
 */
@Composable
fun SecurityScreen(
    state: SecurityViewModel.UiState,
    issuer: String,
    onRefresh: () -> Unit,
    onOpenIdentityWeb: () -> Unit,
    onReauthenticate: () -> Unit,
    modifier: Modifier = Modifier,
    /** Converts a device's timestamp into an age in minutes; supplied by the view model. */
    lastSeenAgeMinutes: (String?) -> Long? = { null },
    reauthenticating: Boolean = false,
) {
    val palette = AceTheme.palette
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AceTheme.spacing.screenGutter),
    ) {
        Spacer(Modifier.height(AceTheme.spacing.tight))
        AcePageHeading(
            eyebrow = stringResource(R.string.security_eyebrow),
            title = stringResource(R.string.security_title),
            supporting = stringResource(R.string.security_supporting),
        )
        Spacer(Modifier.height(AceTheme.spacing.card))

        if (state.loading) {
            AceListSkeleton(rows = 3)
        } else {
            SessionCard(state, issuer)
            Spacer(Modifier.height(AceTheme.spacing.card))
            // A recheck updates in place; only a first load is allowed to blank the card.
            if (LocalDeveloperMode.current || state.status !is SessionStatus.SignedIn) {
                SignalsCard(state, onRefresh, onReauthenticate, reauthenticating)
                Spacer(Modifier.height(AceTheme.spacing.card))
            }
            DevicesCard(state, lastSeenAgeMinutes)
            Spacer(Modifier.height(AceTheme.spacing.card))
            ManageCard(onOpenIdentityWeb)
            if (state.errorKind != null) {
                Spacer(Modifier.height(AceTheme.spacing.tight))
                AceNotice(
                    text = failureMessage(kind = state.errorKind, detail = state.errorDetail),
                    tone = AceNoticeTone.Warning,
                )
            }
        }
        Spacer(Modifier.height(AceTheme.spacing.display))
    }
}

@Composable
private fun SessionCard(state: SecurityViewModel.UiState, issuer: String) {
    val palette = AceTheme.palette
    val signedIn = state.status is SessionStatus.SignedIn
    AceCard(modifier = Modifier.fillMaxWidth(), strong = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(AceCircleShape)
                    .background(if (signedIn) palette.successBackground else palette.soft),
                contentAlignment = Alignment.Center,
            ) {
                AceIcon(
                    symbol = if (signedIn) AceSymbols.Shield else AceSymbols.Alert,
                    size = 22.dp,
                    tint = if (signedIn) palette.success else palette.ink,
                )
            }
            Spacer(Modifier.width(AceTheme.spacing.tight))
            Column(Modifier.weight(1f)) {
                Text(
                    text = when (state.status) {
                        is SessionStatus.SignedIn -> stringResource(R.string.security_state_active)
                        SessionStatus.NeedsRefresh -> stringResource(R.string.security_state_needs_refresh)
                        is SessionStatus.RefreshFailed -> stringResource(R.string.security_state_refresh_failed)
                        SessionStatus.SignedOut, SessionStatus.Loading -> stringResource(R.string.security_state_signed_out)
                    },
                    style = AceTypeScale.BodyStrong.copy(fontSize = 16.sp),
                    color = palette.ink,
                )
                Text(
                    text = stringResource(R.string.security_transport),
                    style = AceTypeScale.Small,
                    color = palette.muted,
                )
            }
            AceStatusChip(
                label = stringResource(
                    if (signedIn) R.string.security_verified else R.string.security_attention,
                ),
                tone = if (signedIn) palette.success else palette.ink,
            )
        }
        Spacer(Modifier.height(AceTheme.spacing.tight))
        AceDivider()
        Spacer(Modifier.height(AceTheme.spacing.tight))
        if (LocalDeveloperMode.current) {
            InfoRow(stringResource(R.string.security_issuer), issuer)
            Spacer(Modifier.height(AceTheme.spacing.step))
        }
        InfoRow(stringResource(R.string.security_email), state.email ?: "—")
        Spacer(Modifier.height(AceTheme.spacing.step))
        InfoRow(
            stringResource(R.string.security_email_verified),
            when (state.emailVerified) {
                true -> stringResource(R.string.security_verified_yes)
                false -> stringResource(R.string.security_verified_no)
                null -> stringResource(R.string.security_verified_unknown)
            },
        )
    }
}

/**
 * The devices with a session on this account (`GET /api/me/devices`).
 *
 * The guide documents the envelope but not the entry fields, so this card only ever says
 * what the server sent: a label, a platform, when it was last seen, and the server's own
 * current/trusted/revoked flags. It does not offer revocation — that is a step-up
 * operation the app cannot complete yet — and it says where revocation lives instead.
 */
@Composable
private fun DevicesCard(
    state: SecurityViewModel.UiState,
    lastSeenAgeMinutes: (String?) -> Long?,
) {
    val palette = AceTheme.palette
    AceCard(modifier = Modifier.fillMaxWidth()) {
        AceSectionLabel(stringResource(R.string.security_devices))
        Spacer(Modifier.height(AceTheme.spacing.tight))
        val devices = state.devices
        when {
            devices == null -> {
                // Unknown is not none. Saying "no devices" here would be a claim the app
                // cannot support, so it says it could not read the list.
                Text(
                    text = stringResource(R.string.security_devices_unavailable),
                    style = AceTypeScale.Small,
                    color = palette.muted,
                )
            }

            devices.isEmpty() -> Text(
                text = stringResource(R.string.security_devices_empty),
                style = AceTypeScale.Small,
                color = palette.muted,
            )
            else -> devices.forEachIndexed { index, device ->
                if (index > 0) {
                    Spacer(Modifier.height(AceTheme.spacing.step))
                    AceDivider()
                    Spacer(Modifier.height(AceTheme.spacing.step))
                }
                DeviceRow(device = device, lastSeenAgeMinutes = lastSeenAgeMinutes)
            }
        }
        if (devices.isNullOrEmpty()) return@AceCard
        Spacer(Modifier.height(AceTheme.spacing.tight))
        Text(
            text = stringResource(R.string.security_devices_revoke_note),
            style = AceTypeScale.Chip.copy(fontSize = 10.sp),
            color = palette.muted,
        )
    }
}

@Composable
private fun DeviceRow(device: AccountDevice, lastSeenAgeMinutes: (String?) -> Long?) {
    val palette = AceTheme.palette
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = device.displayName,
                    style = AceTypeScale.BodyStrong.copy(fontSize = 14.sp),
                    color = if (device.revoked) palette.muted else palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (device.current) {
                    Spacer(Modifier.width(8.dp))
                    AceStatusChip(label = stringResource(R.string.security_device_current), tone = palette.ink)
                }
            }
            // Each line is conditional: an absent field says nothing rather than "Unknown".
            val supporting = listOfNotNull(
                device.platform,
                lastSeenLabel(lastSeenAgeMinutes(device.lastSeenAt)),
                when {
                    device.revoked -> stringResource(R.string.security_device_revoked)
                    device.trusted == true -> stringResource(R.string.security_device_trusted)
                    device.trusted == false -> stringResource(R.string.security_device_untrusted)
                    else -> null
                },
            ).joinToString(" · ")
            if (supporting.isNotEmpty()) {
                Text(text = supporting, style = AceTypeScale.Small, color = palette.muted)
            }
        }
    }
}

/**
 * "Active now" / "Last seen 12 minutes ago" from an age in minutes.
 *
 * The plural resources carry the counted noun; nothing here concatenates a number onto an
 * English unit. An unreadable timestamp arrives as null and produces nothing at all, which
 * is the honest answer when the server did not send one this device can parse.
 */
@Composable
private fun lastSeenLabel(ageMinutes: Long?): String? {
    if (ageMinutes == null) return null
    return when {
        ageMinutes < 2 -> stringResource(R.string.security_device_active_now)
        ageMinutes < 60 -> pluralStringResource(
            R.plurals.security_device_last_seen_minutes,
            ageMinutes.toInt(),
            ageMinutes.toInt(),
        )
        ageMinutes < 60 * 24 -> pluralStringResource(
            R.plurals.security_device_last_seen_hours,
            (ageMinutes / 60).toInt(),
            (ageMinutes / 60).toInt(),
        )
        else -> pluralStringResource(
            R.plurals.security_device_last_seen_days,
            (ageMinutes / (60 * 24)).toInt(),
            (ageMinutes / (60 * 24)).toInt(),
        )
    }
}

@Composable
private fun SignalsCard(
    state: SecurityViewModel.UiState,
    onRefresh: () -> Unit,
    onReauthenticate: () -> Unit,
    reauthenticating: Boolean,
) {
    val palette = AceTheme.palette
    AceCard(modifier = Modifier.fillMaxWidth()) {
        AceSectionLabel(stringResource(R.string.security_signals))
        Spacer(Modifier.height(AceTheme.spacing.tight))
        val signals = listOf(
            Triple(
                stringResource(R.string.security_signal_liveness),
                state.serviceStatus?.live,
                stringResource(R.string.security_signal_liveness_body),
            ),
            Triple(
                stringResource(R.string.security_signal_readiness),
                state.serviceStatus?.ready,
                stringResource(R.string.security_signal_readiness_body),
            ),
            Triple(
                stringResource(R.string.security_signal_application),
                when (state.serviceStatus?.health) {
                    ServiceHealth.Operational -> true
                    ServiceHealth.Degraded, ServiceHealth.Unavailable -> false
                    else -> null
                },
                stringResource(R.string.security_signal_application_body),
            ),
        )
        signals.forEach { (label, ok, description) ->
            SignalRow(label = label, ok = ok, description = description)
            Spacer(Modifier.height(AceTheme.spacing.step))
        }
        Spacer(Modifier.height(AceTheme.spacing.half))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = AceTheme.spacing.step),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(24.dp)
                    .clip(AceCircleShape)
                    .border(AceTheme.spacing.hairline, palette.line, AceCircleShape),
                contentAlignment = Alignment.Center,
            ) {
                AceIcon(AceSymbols.Refresh, size = 14.dp, tint = palette.muted)
            }
            Spacer(Modifier.width(8.dp))
            AceSecondaryButton(
                text = stringResource(if (state.refreshing) R.string.security_rechecking else R.string.security_recheck),
                onClick = onRefresh,
                // A recheck that can be tapped twice queues a second pass and makes the
                // card's own busy state lie about what is in flight.
                enabled = !state.refreshing,
                modifier = Modifier.width(150.dp),
            )
        }
        if (state.status is SessionStatus.SignedIn) {
            Spacer(Modifier.height(AceTheme.spacing.step))
            if (reauthenticating) {
                // The product's `.ace-loading` mark, above the tile it belongs to.
                AceSpinner(color = palette.ink, size = 20.dp)
                Spacer(Modifier.height(AceTheme.spacing.step))
            }
            AceActionTile(
                title = stringResource(
                    if (reauthenticating) R.string.security_reauthenticate_waiting else R.string.security_reauthenticate,
                ),
                supporting = stringResource(R.string.security_reauthenticate_supporting),
                symbol = AceSymbols.LogIn,
                onClick = onReauthenticate,
                enabled = !reauthenticating,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SignalRow(label: String, ok: Boolean?, description: String) {
    val palette = AceTheme.palette
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(8.dp)
                .background(
                    when (ok) {
                        true -> palette.success
                        false -> palette.danger
                        null -> palette.muted
                    },
                ),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(text = label, style = AceTypeScale.BodyStrong.copy(fontSize = 14.sp), color = palette.ink)
            Text(text = description, style = AceTypeScale.Small, color = palette.muted)
        }
        Text(
            text = when (ok) {
                true -> stringResource(R.string.security_signal_ok)
                false -> stringResource(R.string.security_signal_failing)
                null -> stringResource(R.string.security_signal_unknown)
            },
            style = AceTypeScale.Chip,
            color = when (ok) {
                true -> palette.success
                false -> palette.danger
                null -> palette.muted
            },
        )
    }
}

@Composable
private fun ManageCard(onOpenIdentityWeb: () -> Unit) {
    val palette = AceTheme.palette
    AceCard(modifier = Modifier.fillMaxWidth()) {
        AceSectionLabel(stringResource(R.string.security_managed))
        Spacer(Modifier.height(AceTheme.spacing.tight))
        Text(
            text = stringResource(R.string.security_managed_body),
            style = AceTypeScale.Body.copy(fontSize = 14.sp, lineHeight = 21.sp),
            color = palette.muted,
        )
        Spacer(Modifier.height(AceTheme.spacing.tight))
        AceActionTile(
            title = stringResource(R.string.security_manage),
            supporting = stringResource(R.string.security_manage_supporting),
            symbol = AceSymbols.External,
            onClick = onOpenIdentityWeb,
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val palette = AceTheme.palette
    Row(verticalAlignment = Alignment.Top) {
        Text(
            text = label.uppercase(),
            style = AceTypeScale.Chip.copy(fontSize = 9.sp),
            color = palette.muted,
            modifier = Modifier.width(104.dp),
        )
        Text(
            text = value,
            style = AceTypeScale.Body.copy(fontSize = 14.sp),
            color = palette.ink,
            modifier = Modifier.weight(1f),
        )
    }
}
