package tab.aid.app.ui.applications

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import tab.aid.app.R
import tab.aid.app.ui.failureMessage
import tab.aid.core.ConnectedApp
import tab.aid.design.AceCard
import tab.aid.design.AceCopyableValue
import tab.aid.design.AceDivider
import tab.aid.design.AceEmptyState
import tab.aid.design.AceErrorState
import tab.aid.design.AceIcon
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
import tab.aid.design.AceTextField
import tab.aid.design.AceTheme
import tab.aid.design.AceTypeScale

/**
 * Applications connected to this Ace ID (`GET /api/me/connected-apps`).
 *
 * The list is the whole contract this app has: the grant, the client, where the client
 * lives, the scopes that were allowed, and when the grant expires. Search filters
 * locally over those fields — the endpoint takes no query parameter, so no server
 * search is invented.
 */
@Composable
fun ApplicationsScreen(
    state: ApplicationsViewModel.UiState,
    onQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AceTheme.palette
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = AceTheme.spacing.screenGutter),
    ) {
        Spacer(Modifier.height(AceTheme.spacing.tight))
        AcePageHeading(
            eyebrow = stringResource(R.string.apps_eyebrow),
            title = stringResource(R.string.apps_title),
            supporting = stringResource(R.string.apps_supporting),
        )
        Spacer(Modifier.height(AceTheme.spacing.tight))

        if (state.offline) {
            AceOfflineBanner(
                        message = stringResource(R.string.failure_offline),
                        onRetry = onRefresh,
                        retryLabel = stringResource(R.string.action_retry_short),
                    )
            Spacer(Modifier.height(AceTheme.spacing.step))
        }
        if (state.sessionEnded) {
            AceNotice(
                text = stringResource(R.string.apps_session_ended),
                tone = AceNoticeTone.Warning,
            )
            Spacer(Modifier.height(AceTheme.spacing.step))
        }

        // Filtering an empty or unreachable list offers nothing, and the bar taking
        // focus first would hide the banner that explains why there is nothing.
        if (!state.isEmpty) {
            AceTextField(
                value = state.query,
                onValueChange = onQueryChange,
                label = stringResource(R.string.apps_search_label),
                placeholder = stringResource(R.string.apps_search_placeholder),
            )
        }
        Spacer(Modifier.height(AceTheme.spacing.step))
        Row(verticalAlignment = Alignment.CenterVertically) {
            AceSectionLabel(
                when {
                    state.loading -> stringResource(R.string.apps_loading)
                    state.query.isBlank() -> pluralStringResource(
                        R.plurals.apps_count,
                        state.applications.size,
                        state.applications.size,
                    )
                    else -> stringResource(
                        R.string.apps_count_filtered,
                        state.visible.size,
                        state.applications.size,
                    )
                },
            )
            Spacer(Modifier.weight(1f))
            // Refresh stays reachable when the list is healthy, not only when a call
            // failed, and it shows the stepped spinner while it runs.
            if (state.refreshing) {
                AceSpinner(size = 16.dp, color = palette.muted)
            } else {
                AceTextButton(text = stringResource(R.string.apps_refresh), onClick = onRefresh, bordered = true)
            }
        }
        Spacer(Modifier.height(AceTheme.spacing.step))

        // A failed refresh keeps the grants already listed.
        if (state.errorKind != null && state.applications.isNotEmpty()) {
            AceNotice(
                text = failureMessage(kind = state.errorKind, detail = state.errorDetail),
                tone = AceNoticeTone.Error,
            )
            Spacer(Modifier.height(AceTheme.spacing.step))
        }

        when {
            // AceListSkeleton already renders its own card, so it is not nested here.
            state.loading -> AceListSkeleton(rows = 5)

            state.errorKind != null && state.applications.isEmpty() -> AceErrorState(
                title = stringResource(R.string.apps_error_title),
                body = failureMessage(kind = state.errorKind, detail = state.errorDetail),
                onRetry = onRefresh,
            )

            state.isEmpty -> AceCard(Modifier.fillMaxWidth()) {
                AceEmptyState(
                    title = stringResource(R.string.apps_empty_title),
                    body = stringResource(R.string.apps_empty_body),
                    symbol = AceSymbols.Grid,
                )
            }

            state.visible.isEmpty() && state.query.isNotBlank() -> AceCard(Modifier.fillMaxWidth()) {
                AceEmptyState(
                    title = stringResource(R.string.apps_no_match_title, state.query),
                    body = stringResource(R.string.apps_no_match_body),
                    symbol = AceSymbols.Link,
                )
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(AceTheme.spacing.step),
            ) {
                items(items = state.visible, key = { it.grantId }) { application ->
                    ApplicationRow(application)
                }
                item { Spacer(Modifier.height(AceTheme.spacing.display)) }
            }
        }
        if (state.loading || state.isEmpty || state.visible.isEmpty()) {
            Spacer(Modifier.height(AceTheme.spacing.display))
        }
    }
}

@Composable
private fun ApplicationRow(application: ConnectedApp) {
    val palette = AceTheme.palette
    AceCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = AceTheme.spacing.tight,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(AceCircleShape)
                    .background(palette.ink),
                contentAlignment = Alignment.Center,
            ) {
                AceIcon(AceSymbols.Grid, size = 21.dp, tint = palette.background)
            }
            Spacer(Modifier.width(AceTheme.spacing.tight))
            Column(Modifier.weight(1f)) {
                Text(
                    text = application.displayName,
                    style = AceTypeScale.BodyStrong.copy(fontSize = 15.sp),
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // The client URI is the application's own address, when it has one. It is
                // shown because it is what tells two similarly named clients apart.
                // A local copy: a public property from another module cannot be smart
                // cast, so the null check would not narrow it.
                val clientUri = application.clientUri
                if (!clientUri.isNullOrBlank()) {
                    Text(
                        text = clientUri,
                        style = AceTypeScale.Small,
                        color = palette.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(AceTheme.spacing.step))
        AceDivider()
        Spacer(Modifier.height(AceTheme.spacing.step))
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Scopes are what the account actually allowed, so they lead. A grant with no
            // scopes is described rather than left blank.
            if (application.scopes.isEmpty()) {
                AceStatusChip(label = stringResource(R.string.apps_no_scopes), tone = palette.muted)
            } else {
                application.scopes.take(3).forEachIndexed { index, scope ->
                    if (index > 0) Spacer(Modifier.width(6.dp))
                    AceStatusChip(label = scope, tone = palette.muted)
                }
                if (application.scopes.size > 3) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.apps_more_scopes, application.scopes.size - 3),
                        style = AceTypeScale.Chip.copy(fontSize = 10.sp),
                        color = palette.muted,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            // "Access expires …" and "does not expire" are different claims; neither can be
            // said when the server sent no expiry, so that case says nothing at all.
            application.expiresAt?.let { expiry ->
                Text(
                    text = stringResource(R.string.apps_expires, formatDate(expiry)),
                    style = AceTypeScale.Chip.copy(fontSize = 10.sp),
                    color = palette.muted,
                )
            }
        }
        // The client id identifies the application to AIDC; the grant id identifies this
        // account's permission to it. Both are copied, and the label says which is which.
        AceCopyableValue(
            label = stringResource(R.string.apps_client_id),
            value = application.clientId,
            copyDescription = stringResource(R.string.apps_copy_client, application.displayName),
            modifier = Modifier.padding(top = AceTheme.spacing.step),
        )
        AceCopyableValue(
            label = stringResource(R.string.apps_grant_id),
            value = application.grantId,
            copyDescription = stringResource(R.string.apps_copy_grant, application.displayName),
            modifier = Modifier.padding(top = AceTheme.spacing.step),
        )
    }
}

/**
 * Formats the RFC 3339 `created_at` the API sends as "12 Nov 2026".
 * Unparseable values are shown verbatim rather than as an epoch number.
 */
internal fun formatDate(iso: String): String {
    val instant = runCatching { java.time.Instant.parse(iso) }.getOrNull() ?: return iso
    // Built per call because the pattern is locale-sensitive and the locale can change
    // while the process lives; the cost is one small object per row, not per frame.
    val formatter = java.time.format.DateTimeFormatter.ofPattern(
        "d MMM yyyy",
        java.util.Locale.getDefault(),
    )
    return formatter.format(instant.atZone(java.time.ZoneId.systemDefault()))
}
