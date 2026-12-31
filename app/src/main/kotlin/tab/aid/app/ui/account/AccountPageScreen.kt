package tab.aid.app.ui.account

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import tab.aid.app.R
import tab.aid.app.ui.failureMessage
import tab.aid.core.AccountPage
import tab.aid.core.PageRow
import tab.aid.core.PageSectionKind
import tab.aid.design.AceBackButton
import tab.aid.design.AceCard
import tab.aid.design.AceDivider
import tab.aid.design.AceErrorState
import tab.aid.design.AceListSkeleton
import tab.aid.design.AcePageHeading
import tab.aid.design.AceSectionLabel
import tab.aid.design.AceTextButton
import tab.aid.design.AceTheme
import tab.aid.design.AceTypeScale

@Composable
fun AccountPageScreen(
    page: AccountPage,
    state: AccountPageViewModel.UiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onManage: () -> Unit,
) {
    val palette = AceTheme.palette
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AceTheme.spacing.screenGutter),
    ) {
        AceBackButton(onClick = onBack)
        Spacer(Modifier.height(AceTheme.spacing.tight))
        AcePageHeading(title = stringResource(pageTitle(page)))
        Spacer(Modifier.height(AceTheme.spacing.card))
        when {
            state.loading -> AceListSkeleton(rows = 3)
            state.errorKind != null || state.sections.isEmpty() -> AceErrorState(
                title = stringResource(pageTitle(page)),
                body = state.errorKind?.let { failureMessage(kind = it, detail = state.errorDetail) }
                    ?: stringResource(R.string.page_empty),
                onRetry = onRetry,
                retryLabel = stringResource(R.string.action_retry_short),
            )
            else -> {
                state.sections.forEach { section ->
                    AceCard(Modifier.fillMaxWidth()) {
                        AceSectionLabel(stringResource(sectionTitle(section.kind)))
                        if (section.rows.isEmpty()) {
                            Spacer(Modifier.height(AceTheme.spacing.step))
                            Text(
                                text = stringResource(R.string.page_empty),
                                style = AceTypeScale.Small,
                                color = palette.muted,
                            )
                        }
                        section.rows.forEachIndexed { index, row ->
                            if (index > 0) AceDivider()
                            PageRowView(row)
                        }
                    }
                    Spacer(Modifier.height(AceTheme.spacing.tight))
                }
                AceTextButton(text = stringResource(R.string.page_manage), onClick = onManage, bordered = true)
            }
        }
        Spacer(Modifier.height(AceTheme.spacing.display))
    }
}

@Composable
private fun PageRowView(row: PageRow) {
    val palette = AceTheme.palette
    val status = row.on?.let { stringResource(if (it) R.string.page_on else R.string.page_off) }
    Column(Modifier.fillMaxWidth().padding(vertical = AceTheme.spacing.step)) {
        Text(
            text = row.title.ifBlank { status.orEmpty() },
            style = AceTypeScale.BodyStrong,
            color = palette.ink,
        )
        val detail = listOfNotNull(
            row.detail,
            status.takeIf { row.title.isNotBlank() },
            if (row.current) stringResource(R.string.page_current) else null,
        ).joinToString("\n")
        if (detail.isNotEmpty()) {
            Text(text = detail, style = AceTypeScale.Small, color = palette.muted)
        }
    }
}

fun pageTitle(page: AccountPage): Int = when (page) {
    AccountPage.SignInMethods -> R.string.page_signin_title
    AccountPage.TrustedBrowsers -> R.string.page_browsers_title
    AccountPage.Webhooks -> R.string.page_webhooks_title
}

private fun sectionTitle(kind: PageSectionKind): Int = when (kind) {
    PageSectionKind.Passkeys -> R.string.page_passkeys
    PageSectionKind.Emails -> R.string.page_emails
    PageSectionKind.Providers -> R.string.page_providers
    PageSectionKind.Authenticator -> R.string.page_authenticator
    PageSectionKind.Browsers -> R.string.page_browsers_title
    PageSectionKind.Webhooks -> R.string.page_webhooks_title
}
