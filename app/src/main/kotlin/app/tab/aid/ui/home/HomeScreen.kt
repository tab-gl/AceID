package app.tab.aid.ui.home

import tab.aid.design.aceHeading
import tab.aid.design.AceCopyId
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
import tab.aid.core.Account
import tab.aid.core.ConnectedApp
import tab.aid.core.FailureKind
import tab.aid.core.ServiceHealth
import tab.aid.core.ServiceStatus
import tab.aid.design.AceAvatar
import tab.aid.design.AceCard
import tab.aid.design.AceDivider
import tab.aid.design.AceEmptyState
import tab.aid.design.AceIcon
import tab.aid.design.AceKeyValue
import tab.aid.design.AceListRow
import tab.aid.design.AceListSkeleton
import tab.aid.design.AceNotice
import tab.aid.design.AceNoticeTone
import tab.aid.design.AceOfflineBanner
import tab.aid.design.AcePageHeading
import tab.aid.design.AceSectionLabel
import tab.aid.design.AceSpinner
import tab.aid.design.AceCircleShape
import tab.aid.design.AceStatusChip
import tab.aid.design.AceSymbols
import tab.aid.design.AceTextButton
import tab.aid.design.AceTheme
import tab.aid.design.AceMorph
import tab.aid.design.aceStagger
import tab.aid.design.AceTypeScale

/** The four things the Home body can be: loading, ended, loaded, or nothing yet. */
private enum class HomePhase { Loading, Ended, Content, Empty }

/**
 * Overview.
 *
 * The dashboard Ace ID's own product would show first: who you are, whether the
 * identity service is healthy, and which applications use your ID. It is built
 * from the same editorial rhythm as the console — kicker, serif heading, hairline
 * cards, uppercase section labels — not a generic card grid.
 */
@Composable
fun HomeScreen(
    state: HomeViewModel.UiState,
    onOpenIdentity: () -> Unit,
    onOpenApplications: () -> Unit,
    onOpenSecurity: () -> Unit,
    onOpenActivity: () -> Unit,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AceTheme.palette
    val developer = LocalDeveloperMode.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AceTheme.spacing.screenGutter),
    ) {
        Spacer(Modifier.height(AceTheme.spacing.step))
        // The shell overlays its Settings affordance here; keep the heading clear of it.
        Spacer(Modifier.height(AceTheme.spacing.minTouchTarget))
        AcePageHeading(
            eyebrow = stringResource(R.string.home_eyebrow),
            title = stringResource(R.string.home_title),
            supporting = stringResource(R.string.home_supporting),
        )
        Spacer(Modifier.height(AceTheme.spacing.step))
        if (developer) {
            // Refresh is always reachable here, not only from the offline banner, and it
            // reports its own progress instead of looking inert while it runs.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = lastCheckedLabel(
                        status = state.serviceStatus,
                        refreshing = state.refreshing,
                        checkingLabel = stringResource(R.string.home_checking),
                        notCheckedLabel = stringResource(R.string.home_not_checked_yet),
                        checkedLabel = stringResource(R.string.home_service_not_checked),
                        justNowLabel = stringResource(R.string.home_checked_just_now),
                        // The plural resource carries its own singular, so one call covers both;
                        // the count is passed separately so languages with more than two forms
                        // get the right one.
                        minutesLabel = { value ->
                            pluralStringResource(R.plurals.home_checked_minutes, value.toInt(), value.toInt())
                        },
                        hoursLabel = { value -> stringResource(R.string.home_checked_hours, value.toInt()) },
                    ),
                    style = AceTypeScale.Small,
                    color = palette.muted,
                    modifier = Modifier.weight(1f),
                )
                if (state.refreshing) {
                    AceSpinner(size = 16.dp, color = palette.muted)
                } else {
                    AceTextButton(text = stringResource(R.string.home_refresh), onClick = onRefresh, bordered = true)
                }
            }
            Spacer(Modifier.height(AceTheme.spacing.card))
        }

        // The skeleton and the loaded page are one element (AceMorph): the skeleton card
        // resizes into the real cards instead of being swapped out for them.
        val phase = when {
            state.loading -> HomePhase.Loading
            state.account == null && state.sessionEnded -> HomePhase.Ended
            state.account != null -> HomePhase.Content
            else -> HomePhase.Empty
        }
        AceMorph(targetState = phase) { current ->
        when (current) {
            HomePhase.Loading -> AceListSkeleton(rows = 3)

            HomePhase.Ended -> {
                AceNotice(
                    text = stringResource(R.string.home_session_ended),
                    tone = AceNoticeTone.Warning,
                )
            }

            HomePhase.Empty -> Unit

            HomePhase.Content -> {
                val account = state.account ?: return@AceMorph
                if (state.offline) {
                    AceOfflineBanner(
                        message = stringResource(R.string.failure_offline),
                        onRetry = onRefresh,
                        retryLabel = stringResource(R.string.action_retry_short),
                    )
                    Spacer(Modifier.height(AceTheme.spacing.tight))
                }
                // Each block settles in a beat after the one above it (aceStagger), so the
                // page assembles instead of appearing all at once. The modifier is on the
                // wrapper, not the card, so the card itself keeps its own surface.
                Box(Modifier.aceStagger(0)) {
                    AccountCard(account = account, onOpen = onOpenIdentity)
                }
                Spacer(Modifier.height(AceTheme.spacing.card))
                // Status is noise while everything works; it returns when something does not.
                if (developer || state.serviceStatus?.health.let { it == ServiceHealth.Degraded || it == ServiceHealth.Unavailable }) {
                    Box(Modifier.aceStagger(1)) {
                        ServiceCard(
                            status = state.serviceStatus,
                            errorKind = state.serviceErrorKind,
                            errorDetail = state.serviceErrorDetail,
                            onOpen = onOpenSecurity,
                        )
                    }
                    Spacer(Modifier.height(AceTheme.spacing.card))
                }
                Box(Modifier.aceStagger(2)) {
                    ActivityCard(onOpen = onOpenActivity)
                }
                Spacer(Modifier.height(AceTheme.spacing.section))
                Box(Modifier.aceStagger(3)) {
                    ApplicationsSection(
                        applications = state.applications,
                        errorKind = state.applicationsErrorKind,
                        errorDetail = state.applicationsErrorDetail,
                        onOpen = onOpenApplications,
                        onRetry = onRetry,
                    )
                }
            }
        }
        }
        Spacer(Modifier.height(AceTheme.spacing.display))
    }
}

@Composable
private fun AccountCard(account: Account, onOpen: () -> Unit) {
    val palette = AceTheme.palette
    AceCard(modifier = Modifier.fillMaxWidth(), strong = true, contentPadding = AceTheme.spacing.card) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AceAvatar(
                initials = account.initials,
                size = 52.dp,
                background = palette.ink,
                foreground = palette.background,
                imageUrl = account.pictureUrl,
            )
            Spacer(Modifier.width(AceTheme.spacing.tight))
            Column(Modifier.weight(1f)) {
                Text(
                    text = aceHeading(account.handle),
                    style = AceTypeScale.Section.copy(fontSize = 20.sp, lineHeight = 24.sp),
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val secondary = account.displayName?.takeIf { it != account.handle }
                    ?: account.email?.takeIf { it != account.handle }
                if (secondary != null) {
                    Text(
                        text = secondary,
                        style = AceTypeScale.Small,
                        color = palette.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (account.subject.isNotBlank()) {
                    AceCopyId(
                        value = account.subject,
                        copyDescription = stringResource(R.string.identity_copy_id),
                        copiedDescription = stringResource(R.string.identity_id_copied),
                    )
                }
            }
            AceStatusChip(
                label = stringResource(R.string.home_signed_in),
                tone = palette.success,
            )
        }
        Spacer(Modifier.height(AceTheme.spacing.tight))
        AceDivider()
        Spacer(Modifier.height(AceTheme.spacing.half))
        AceListRow(
            title = stringResource(R.string.home_view_profile),
            supporting = stringResource(R.string.home_view_profile_supporting),
            leading = AceSymbols.User,
            onClick = onOpen,
        )
    }
}

@Composable
private fun ServiceCard(
    status: ServiceStatus?,
    errorKind: FailureKind?,
    errorDetail: String?,
    onOpen: () -> Unit,
) {
    val palette = AceTheme.palette
    val (label, tone) = when (status?.health) {
        // Resolved here rather than as literals inside the `when`, so a translation pass
        // sees them.
        ServiceHealth.Operational -> stringResource(R.string.home_service_operational) to palette.success
        ServiceHealth.Degraded -> stringResource(R.string.home_service_degraded) to palette.ink
        ServiceHealth.Unavailable -> stringResource(R.string.home_service_unreachable) to palette.danger
        ServiceHealth.Unknown, null -> stringResource(R.string.home_service_not_checked) to palette.muted
    }
    AceCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AceSectionLabel(stringResource(R.string.home_service_label))
            Spacer(Modifier.weight(1f))
            AceStatusChip(label = label, tone = tone)
        }
        Spacer(Modifier.height(AceTheme.spacing.tight))
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                AceKeyValue(
                    label = stringResource(R.string.home_service_probe),
                    value = when {
                        status == null -> stringResource(R.string.home_service_not_checked)
                        status.live == true && status.ready == true -> stringResource(R.string.home_service_live_ready)
                        status.live == true -> stringResource(R.string.home_service_live)
                        else -> stringResource(R.string.home_service_no_answer)
                    },
                )
            }
            Box(
                modifier = Modifier
                    .size(AceTheme.spacing.minTouchTarget)
                    .clip(AceCircleShape)
                    .border(AceTheme.spacing.hairline, palette.line, AceCircleShape),
                contentAlignment = Alignment.Center,
            ) {
                AceIcon(AceSymbols.Shield, size = 20.dp, tint = palette.muted)
            }
        }
        if (errorKind != null && status == null) {
            Spacer(Modifier.height(AceTheme.spacing.half))
            Text(
                text = failureMessage(kind = errorKind, detail = errorDetail),
                style = AceTypeScale.Small,
                color = palette.muted,
            )
        }
        Spacer(Modifier.height(AceTheme.spacing.step))
        AceListRow(
            title = stringResource(R.string.home_security_row),
            supporting = stringResource(R.string.home_security_row_supporting),
            leading = AceSymbols.Shield,
            onClick = onOpen,
        )
    }
}

/**
 * "Checked just now" / "Checked 4 min ago", from the probe's own timestamp. When there
 * has never been a probe the row says so rather than inventing a time.
 *
 * @Composable because the minute/hour labels are resolved here, where the count is known;
 * a counted noun needs a plural resource, and that needs the composition.
 */
@Composable
private fun lastCheckedLabel(
    status: ServiceStatus?,
    refreshing: Boolean,
    /** Resolved by the caller, which is where the Compose resource context lives. */
    checkingLabel: String,
    notCheckedLabel: String,
    checkedLabel: String,
    justNowLabel: String,
    // Composable lambdas, not plain ones: a counted label needs a plural resource, and a
    // plural resource can only be read in a @Composable context. The count is not known
    // until this function runs, so the caller cannot pre-resolve it.
    minutesLabel: @Composable (Long) -> String,
    hoursLabel: @Composable (Long) -> String,
): String {
    if (refreshing) return checkingLabel
    val checkedAt = status?.checkedAtEpochMillis ?: return notCheckedLabel
    // A zero or future timestamp is not a thing that happened "49 years ago" or "in an
    // hour": both mean the probe time was not recorded, so say nothing rather than lie.
    val now = System.currentTimeMillis()
    if (checkedAt <= 0L || checkedAt > now) return checkedLabel
    val minutes = (now - checkedAt) / 60_000
    return when {
        minutes < 1 -> justNowLabel
        // The count goes through a plural resource rather than being glued onto "min":
        // a counted noun's form depends on the count, and only English is happy with one
        // suffix for every number.
        minutes < 60 -> minutesLabel(minutes)
        else -> hoursLabel(minutes / 60)
    }
}

@Composable
private fun ActivityCard(onOpen: () -> Unit) {
    AceCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AceSectionLabel(stringResource(R.string.home_activity_label))
            Spacer(Modifier.weight(1f))
            AceTextButton(text = stringResource(R.string.home_see_all), onClick = onOpen, bordered = true)
        }
        Spacer(Modifier.height(AceTheme.spacing.half))
        Text(
            text = stringResource(R.string.home_activity_body),
            style = AceTypeScale.Small,
            color = AceTheme.palette.muted,
        )
        Spacer(Modifier.height(AceTheme.spacing.step))
        AceListRow(
            title = stringResource(R.string.home_activity_row),
            supporting = stringResource(R.string.home_activity_row_supporting),
            leading = AceSymbols.Clock,
            onClick = onOpen,
        )
    }
}

@Composable
private fun ApplicationsSection(
    applications: List<ConnectedApp>,
    errorKind: FailureKind?,
    errorDetail: String?,
    onOpen: () -> Unit,
    onRetry: () -> Unit,
) {
    val palette = AceTheme.palette
    Row(verticalAlignment = Alignment.CenterVertically) {
        AceSectionLabel(stringResource(R.string.home_apps_label))
        Spacer(Modifier.weight(1f))
        AceTextButton(text = stringResource(R.string.home_see_all), onClick = onOpen, bordered = true)
    }
    Spacer(Modifier.height(AceTheme.spacing.step))

    when {
        errorKind != null -> AceNotice(
            text = failureMessage(kind = errorKind, detail = errorDetail),
            tone = AceNoticeTone.Error,
            action = { SimpleRetry(onRetry) },
        )
        applications.isEmpty() -> AceCard(modifier = Modifier.fillMaxWidth()) {
            AceEmptyState(
                title = stringResource(R.string.home_apps_empty_title),
                // Grants, not registrations: this section lists what the account has
                // allowed, so the empty state must not promise a registration list.
                body = stringResource(R.string.home_apps_empty_body),
                symbol = AceSymbols.Grid,
            )
        }
        else -> AceCard(modifier = Modifier.fillMaxWidth(), contentPadding = 0.dp) {
            applications.take(3).forEachIndexed { index, app ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AceTheme.spacing.tight, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(AceCircleShape)
                            .background(palette.soft),
                        contentAlignment = Alignment.Center,
                    ) {
                        AceIcon(AceSymbols.Grid, size = 18.dp, tint = palette.muted)
                    }
                    Spacer(Modifier.width(AceTheme.spacing.step))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = app.displayName,
                            style = AceTypeScale.BodyStrong,
                            color = palette.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        // The grant has no description; the client URI is the useful
                        // second line, and the scopes say what was actually allowed.
                        Text(
                            text = app.clientUri ?: app.scopes.joinToString(" ").ifBlank {
                                stringResource(R.string.home_apps_no_scopes)
                            },
                            style = AceTypeScale.Small,
                            color = palette.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    AceIcon(AceSymbols.Chevron, size = 16.dp, tint = palette.muted)
                }
                if (index < minOf(applications.size, 3) - 1) {
                    AceDivider(Modifier.padding(start = 62.dp))
                }
            }
            AceDivider()
            AceListRow(
                title = if (applications.size > 3) {
                    // A counted noun goes through the plural table, not a %1$d string: the
                    // wording of "1 application" is language-specific, not string-specific.
                    pluralStringResource(
                        R.plurals.home_apps_all,
                        applications.size,
                        applications.size,
                    )
                } else {
                    stringResource(R.string.home_apps_manage)
                },
                leading = AceSymbols.Grid,
                showChevron = true,
                onClick = onOpen,
            )
        }
    }
}

@Composable
private fun SimpleRetry(onRetry: () -> Unit) = AceTextButton(text = stringResource(R.string.home_try_again), onClick = onRetry)
