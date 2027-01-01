package app.tab.aid.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tab.aid.R
import tab.aid.core.Account
import tab.aid.design.AceAvatar
import tab.aid.design.AceCard
import tab.aid.design.AceCopyId
import tab.aid.design.AceDivider
import tab.aid.design.AceListRow
import tab.aid.design.AceMark
import tab.aid.design.AceMotion
import tab.aid.design.AcePalette
import tab.aid.design.AceStatusChip
import tab.aid.design.AceSymbols
import tab.aid.design.AceTheme
import tab.aid.design.AceTypeScale
import tab.aid.design.aceHeading

/**
 * The Ace ID card: the account's identity, alive under the finger.
 *
 * Two motions, both from the card's own physics:
 *  - **tilt** — while a pointer is over it (a finger dragging, or a mouse), the card
 *    leans towards that point on its X and Y axes, and springs flat when the pointer
 *    leaves. It is a 3D rotation on a graphics layer, so nothing recomposes while it
 *    moves.
 *  - **flip** — a tap turns the card over on its Y axis and shows the back (the Ace ID
 *    number, the handle, and who issued it); another tap turns it back. The face
 *    switches at the halfway point so the back is never seen mirrored.
 *
 * With system animations off the card still flips (instantly) and does not tilt — the
 * same contract as the rest of the app.
 */
@Composable
internal fun AceIdCard(
    account: Account,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AceTheme.palette
    val animate = AceMotion.animationsEnabled()
    var flipped by rememberSaveable { mutableStateOf(false) }
    val turn = remember { Animatable(0f) }
    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(flipped, animate) {
        if (animate) {
            turn.animateTo(
                targetValue = if (flipped) 180f else 0f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
            )
        } else {
            turn.snapTo(if (flipped) 180f else 0f)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                rotationX = tiltX
                rotationY = tiltY + turn.value
                // Enough perspective that the tilt reads as a card and not a squash.
                cameraDistance = 12f * density
            }
            .pointerInput(animate) {
                if (!animate) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Exit) {
                            tiltX = 0f
                            tiltY = 0f
                            continue
                        }
                        val change = event.changes.firstOrNull() ?: continue
                        val width = size.width.coerceAtLeast(1).toFloat()
                        val height = size.height.coerceAtLeast(1).toFloat()
                        // Lean towards the pointer: right and down tilt the card that way.
                        tiltY = ((change.position.x / width) - 0.5f) * -16f
                        tiltX = ((change.position.y / height) - 0.5f) * 12f
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { flipped = !flipped }
            },
    ) {
        if (turn.value <= 90f) {
            CardFront(account = account, onOpen = onOpen, palette = palette)
        } else {
            // The back is drawn mirrored so it reads the right way round at 180°.
            Box(Modifier.graphicsLayer { rotationY = 180f }) {
                CardBack(account = account, palette = palette)
            }
        }
    }
}

@Composable
private fun CardFront(account: Account, onOpen: () -> Unit, palette: AcePalette) {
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
private fun CardBack(account: Account, palette: AcePalette) {
    AceCard(modifier = Modifier.fillMaxWidth(), strong = true, contentPadding = AceTheme.spacing.card) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AceMark(size = 36.dp, tint = palette.ink)
            Spacer(Modifier.width(AceTheme.spacing.tight))
            Column(Modifier.weight(1f)) {
                Text(
                    text = aceHeading(account.handle),
                    style = AceTypeScale.Section.copy(fontSize = 20.sp, lineHeight = 24.sp),
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.id_card_issued_by),
                    style = AceTypeScale.Small,
                    color = palette.muted,
                )
            }
        }
        Spacer(Modifier.height(AceTheme.spacing.tight))
        AceDivider()
        Spacer(Modifier.height(AceTheme.spacing.half))
        if (account.subject.isNotBlank()) {
            AceCopyId(
                value = account.subject,
                copyDescription = stringResource(R.string.identity_copy_id),
                copiedDescription = stringResource(R.string.identity_id_copied),
            )
        }
        val email = account.email
        if (email != null) {
            Spacer(Modifier.height(AceTheme.spacing.half))
            Text(
                text = email,
                style = AceTypeScale.Small,
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(AceTheme.spacing.tight))
        Text(
            text = stringResource(R.string.id_card_flip_back_hint),
            style = AceTypeScale.Small,
            color = palette.muted,
            modifier = Modifier.padding(top = AceTheme.spacing.half),
        )
    }
}
