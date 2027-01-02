package app.tab.aid.ui.onboarding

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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.tab.aid.R
import kotlinx.coroutines.launch
import tab.aid.design.AceBackdrop
import tab.aid.design.AceEyebrow
import tab.aid.design.AceIcon
import tab.aid.design.AcePrimaryButton
import tab.aid.design.AceSecondaryButton
import tab.aid.design.AceSymbols
import tab.aid.design.AceTextButton
import tab.aid.design.AceTheme
import tab.aid.design.AceTypeScale

/** One page of the tour: the web tour's four fields, in the app's own words. */
data class OnboardingStep(
    val eyebrow: String,
    val title: String,
    val body: String,
    val bullets: List<String>,
    val note: String? = null,
)

/**
 * The welcome tour, shown once after the first sign-in.
 *
 * Same four steps as the web account's tour (welcome, protect, review, ready), same
 * swipe-and-dots navigation, adapted to the app's own sections: Identity, Security, Apps
 * and Activity. It changes nothing on its own — it only says where things are.
 */
@Composable
fun OnboardingTour(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    steps: List<OnboardingStep> = onboardingSteps(),
) {
    val palette = AceTheme.palette
    val pagerState = rememberPagerState(pageCount = { steps.size })
    val scope = rememberCoroutineScope()
    val lastPage = pagerState.currentPage == steps.lastIndex

    AceBackdrop(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = AceTheme.spacing.screenGutter, vertical = AceTheme.spacing.section),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                AceTextButton(text = stringResource(R.string.onboarding_skip), onClick = onDone)
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
            ) { page ->
                StepPage(steps[page])
            }

            Dots(count = steps.size, current = pagerState.currentPage)
            Spacer(Modifier.height(AceTheme.spacing.step))

            Row(horizontalArrangement = Arrangement.spacedBy(AceTheme.spacing.step)) {
                if (pagerState.currentPage > 0) {
                    AceSecondaryButton(
                        text = stringResource(R.string.onboarding_back),
                        onClick = { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) } },
                        modifier = Modifier.weight(1f),
                    )
                }
                AcePrimaryButton(
                    text = stringResource(
                        if (lastPage) R.string.onboarding_done else R.string.onboarding_next,
                    ),
                    onClick = {
                        if (lastPage) {
                            onDone()
                        } else {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun StepPage(step: OnboardingStep) {
    val palette = AceTheme.palette
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = AceTheme.spacing.section),
    ) {
        AceEyebrow(step.eyebrow)
        Spacer(Modifier.height(AceTheme.spacing.tight))
        Text(
            text = step.title,
            modifier = Modifier.semantics { heading() },
            style = AceTypeScale.Display,
            color = palette.ink,
        )
        Spacer(Modifier.height(AceTheme.spacing.step))
        Text(
            text = step.body,
            style = AceTypeScale.Subtitle,
            color = palette.muted,
        )
        Spacer(Modifier.height(AceTheme.spacing.card))
        step.bullets.forEach { bullet ->
            Row(
                modifier = Modifier.padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(AceTheme.spacing.tight),
            ) {
                AceIcon(symbol = AceSymbols.Check, size = 18.dp, tint = palette.ink)
                Text(
                    text = bullet,
                    style = AceTypeScale.Body,
                    color = palette.ink,
                )
            }
        }
        if (step.note != null) {
            Spacer(Modifier.height(AceTheme.spacing.card))
            Text(
                text = step.note,
                style = AceTypeScale.Small,
                color = palette.muted,
            )
        }
    }
}

/** The page dots; the current one is filled, the rest are hairlines. */
@Composable
private fun Dots(count: Int, current: Int) {
    val palette = AceTheme.palette
    val description = stringResource(R.string.onboarding_step_of, current + 1, count)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = description },
        horizontalArrangement = Arrangement.Center,
    ) {
        repeat(count) { index ->
            Box(
                Modifier
                    .padding(horizontal = 4.dp)
                    .size(width = if (index == current) 20.dp else 8.dp, height = 8.dp)
                    .background(
                        color = if (index == current) palette.ink else palette.line,
                        shape = CircleShape,
                    ),
            )
        }
    }
}

/** The four steps, resolved from the resources here where the language is known. */
@Composable
fun onboardingSteps(): List<OnboardingStep> = listOf(
    OnboardingStep(
        eyebrow = stringResource(R.string.onboarding_step1_eyebrow),
        title = stringResource(R.string.onboarding_step1_title),
        body = stringResource(R.string.onboarding_step1_body),
        bullets = listOf(
            stringResource(R.string.onboarding_step1_bullet1),
            stringResource(R.string.onboarding_step1_bullet2),
            stringResource(R.string.onboarding_step1_bullet3),
        ),
    ),
    OnboardingStep(
        eyebrow = stringResource(R.string.onboarding_step2_eyebrow),
        title = stringResource(R.string.onboarding_step2_title),
        body = stringResource(R.string.onboarding_step2_body),
        bullets = listOf(
            stringResource(R.string.onboarding_step2_bullet1),
            stringResource(R.string.onboarding_step2_bullet2),
            stringResource(R.string.onboarding_step2_bullet3),
        ),
    ),
    OnboardingStep(
        eyebrow = stringResource(R.string.onboarding_step3_eyebrow),
        title = stringResource(R.string.onboarding_step3_title),
        body = stringResource(R.string.onboarding_step3_body),
        bullets = listOf(
            stringResource(R.string.onboarding_step3_bullet1),
            stringResource(R.string.onboarding_step3_bullet2),
            stringResource(R.string.onboarding_step3_bullet3),
        ),
    ),
    OnboardingStep(
        eyebrow = stringResource(R.string.onboarding_step4_eyebrow),
        title = stringResource(R.string.onboarding_step4_title),
        body = stringResource(R.string.onboarding_step4_body),
        bullets = listOf(
            stringResource(R.string.onboarding_step4_bullet1),
            stringResource(R.string.onboarding_step4_bullet2),
            stringResource(R.string.onboarding_step4_bullet3),
        ),
        note = stringResource(R.string.onboarding_note),
    ),
)

/**
 * Shows the tour over [content] until it has been seen once.
 *
 * The stored flag is read before the tour can appear, so a returning person never sees
 * it flash. Finishing or skipping writes the flag and takes the tour away.
 */
@Composable
fun OnboardingGate(
    store: OnboardingStore,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var seen by remember { mutableStateOf<Boolean?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(store) {
        seen = runCatching { store.completed() }.getOrDefault(true)
    }
    Box(modifier.fillMaxSize()) {
        content()
        if (seen == false) {
            OnboardingTour(
                onDone = {
                    seen = true
                    scope.launch { runCatching { store.markCompleted() } }
                },
            )
        }
    }
}
