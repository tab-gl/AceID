package tab.aid.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * One element that changes state in place: the loading skeleton becomes the loaded card.
 *
 * The point is that there is **one** element, not two. A skeleton that is swapped out for
 * a screen reads as the page flashing; here the outgoing skeleton fades and shrinks a hair
 * while the incoming content springs up from 97% inside a container that *resizes* to the
 * new height ([SizeTransform], unclipped), so the eye follows one object growing into the
 * data rather than a cut between two.
 *
 * [targetState] should be a small phase value (loading / content / error), not the data
 * itself: keying on the whole state would re-run the transition on every refresh.
 */
@Composable
fun <T> AceMorph(
    targetState: T,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = {
            (
                fadeIn(animationSpec = tween(durationMillis = 240)) +
                    scaleIn(initialScale = 0.97f, animationSpec = spring(dampingRatio = 0.66f, stiffness = 380f))
                ).togetherWith(
                fadeOut(animationSpec = tween(durationMillis = 140)) +
                    scaleOut(targetScale = 0.98f),
            ).using(
                SizeTransform(clip = false) { _, _ ->
                    spring(dampingRatio = 0.72f, stiffness = 380f)
                },
            )
        },
        label = "aceMorph",
    ) { state ->
        content(state)
    }
}
