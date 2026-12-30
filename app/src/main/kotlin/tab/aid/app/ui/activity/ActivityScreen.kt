package tab.aid.app.ui.activity

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import tab.aid.app.R
import tab.aid.app.ui.failureMessage
import tab.aid.core.ActivityEntry
import tab.aid.design.AceActionTile
import tab.aid.design.AceBackButton
import tab.aid.design.AceCard
import tab.aid.design.AceDivider
import tab.aid.design.AceEmptyState
import tab.aid.design.AceErrorState
import tab.aid.design.AceListSkeleton
import tab.aid.design.AceNotice
import tab.aid.design.AceNoticeTone
import tab.aid.design.AceOfflineBanner
import tab.aid.design.AcePageHeading
import tab.aid.design.AceSectionLabel
import tab.aid.design.AceStatusChip
import tab.aid.design.AceSymbols
import tab.aid.design.AceTextButton
import tab.aid.design.AceTheme
import tab.aid.design.AceTypeScale

/**
 * Activity (`GET /api/me/logs`).
 *
 * The product's `/me/activity` in list form. The service strips sensitive metadata
 * before the response is built, so this screen can only ever show what the service
 * chose to return; it says so once at the bottom rather than implying it is showing
 * the full record.
 */
@Composable
fun ActivityScreen(
    state: ActivityViewModel.UiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenWeb: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = AceTheme.spacing.screenGutter),
    ) {
        Spacer(Modifier.height(AceTheme.spacing.half))
        AceBackButton(onClick = onBack)
        Spacer(Modifier.height(AceTheme.spacing.tight))
        AcePageHeading(
            eyebrow = stringResource(R.string.activity_eyebrow),
            title = stringResource(R.string.activity_title),
            supporting = stringResource(R.string.activity_supporting),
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
                text = stringResource(R.string.activity_session_ended),
                tone = AceNoticeTone.Warning,
            )
            Spacer(Modifier.height(AceTheme.spacing.step))
        }

        // A failed refresh or older page keeps the rows already on screen.
        if (state.errorKind != null && state.entries.isNotEmpty()) {
            AceNotice(
                text = failureMessage(kind = state.errorKind, detail = state.errorDetail),
                tone = AceNoticeTone.Error,
            )
            Spacer(Modifier.height(AceTheme.spacing.step))
        }

        when {
            state.loading -> AceListSkeleton(rows = 6, showLeading = false)

            state.errorKind != null && state.entries.isEmpty() -> AceErrorState(
                title = stringResource(R.string.activity_error_title),
                body = failureMessage(kind = state.errorKind, detail = state.errorDetail),
                onRetry = onRefresh,
            )

            state.isEmpty -> AceCard(modifier = Modifier.fillMaxWidth()) {
                AceEmptyState(
                    title = stringResource(R.string.activity_empty_title),
                    body = stringResource(R.string.activity_empty_body),
                    symbol = AceSymbols.Clock,
                )
            }

            else -> ActivityList(
                entries = state.entries,
                hasMore = state.hasMore,
                total = state.total,
                depthLimited = state.depthLimited,
                loadingMore = state.loadingMore,
                loadMoreFailed = state.loadMoreFailed,
                onLoadMore = onLoadMore,
                onOpenWeb = onOpenWeb,
            )
        }
    }
}

@Composable
private fun ActivityList(
    entries: List<ActivityEntry>,
    hasMore: Boolean,
    total: Int?,
    depthLimited: Boolean,
    loadingMore: Boolean,
    loadMoreFailed: Boolean,
    onLoadMore: () -> Unit,
    onOpenWeb: () -> Unit,
) {
    val listState = rememberLazyListState()
    // Ask for the next page when the last few rows come into view. This used to call
    // onLoadMore() straight from composition, which re-fires on every recomposition and
    // reads a stale "already loading" flag; a keyed effect fires once per condition change.
    val nearEnd by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= listState.layoutInfo.totalItemsCount - 4
        }
    }
    LaunchedEffect(nearEnd, hasMore, loadingMore, entries.size) {
        if (nearEnd && hasMore && !loadingMore && !loadMoreFailed) onLoadMore()
    }

    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        if (total != null) {
            item {
                AceSectionLabel(stringResource(R.string.activity_count_of, entries.size, total))
            }
        }
        items(entries, key = { it.id }) { entry ->
            ActivityRow(entry)
            AceDivider()
        }
        if (hasMore) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = AceTheme.spacing.step),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                ) {
                    if (loadingMore) {
                        AceSectionLabel(stringResource(R.string.activity_loading_older))
                    } else {
                        AceTextButton(text = stringResource(R.string.activity_load_older), onClick = onLoadMore)
                    }
                }
            }
        }
        if (depthLimited) {
            item {
                Text(
                    text = stringResource(R.string.failure_activity_page_limit),
                    style = AceTypeScale.Small.copy(fontSize = 12.sp),
                    color = AceTheme.palette.muted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = AceTheme.spacing.step),
                )
            }
        }
        item {
            Text(
                text = stringResource(R.string.activity_removed_note),
                style = AceTypeScale.Small.copy(fontSize = 12.sp),
                color = AceTheme.palette.muted,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = AceTheme.spacing.card, bottom = AceTheme.spacing.step),
            )
            // Search, filters and export are browser features with no documented API
            // mapping, so the app points at the page that has them instead of faking
            // a filter UI.
            AceActionTile(
                title = stringResource(R.string.activity_web_title),
                supporting = stringResource(R.string.activity_web_supporting),
                symbol = AceSymbols.External,
                onClick = onOpenWeb,
                modifier = Modifier.padding(bottom = AceTheme.spacing.display),
            )
        }
    }
}

@Composable
private fun ActivityRow(entry: ActivityEntry) {
    val palette = AceTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AceTheme.spacing.tight),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = entry.title,
                style = AceTypeScale.BodyStrong,
                color = palette.ink,
                modifier = Modifier.semantics { heading() },
            )
            val supporting = listOfNotNull(entry.category, entry.detail)
                .distinct()
                .joinToString(" · ")
            if (supporting.isNotBlank()) {
                Text(text = supporting, style = AceTypeScale.Small, color = palette.muted)
            }
            Text(
                text = formatTimestamp(
                    epochSeconds = entry.occurredAtEpochSeconds,
                    fallback = stringResource(R.string.activity_time_unreported),
                ),
                style = AceTypeScale.Small.copy(fontSize = 12.sp),
                color = palette.muted,
            )
        }
        if (entry.securityRelevant) {
            AceStatusChip(label = stringResource(R.string.activity_security_chip), tone = palette.ink)
        }
    }
}

/**
 * Local time in the device's zone, with an explicit fallback when the row has no time.
 *
 * The formatter is built once: it is used for every visible row, and this list can be
 * hundreds of entries long after a few pages.
 */
private val activityTimestampFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm").withZone(ZoneId.systemDefault())

/**
 * Formats a row's timestamp, or [fallback] when the record has none or it cannot be read.
 *
 * The fallback is a parameter rather than a literal because this function has no resource
 * context: "Time not reported" is copy, and copy belongs in strings.xml. Passing it in
 * keeps the formatter free of presentation while leaving one place that decides what the
 * row says when time is unknown.
 */
private fun formatTimestamp(epochSeconds: Long?, fallback: String): String {
    if (epochSeconds == null) return fallback
    return runCatching {
        activityTimestampFormat.format(Instant.ofEpochSecond(epochSeconds))
    }.getOrDefault(fallback)
}
