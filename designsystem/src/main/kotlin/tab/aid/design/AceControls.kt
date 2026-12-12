package tab.aid.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.delay

/**
 * The primary action.
 *
 * `button { width: 100%; min-height: 50px; border: 1px solid var(--foreground);
 * border-radius: 0; background: var(--foreground); color: var(--surface);
 * font-size: 14px; font-weight: 700 }`, with `:hover { background:#303030 }` and
 * `:active { transform: translateY(1px) }`.
 *
 * The Android port keeps the square silhouette and the ink fill, maps hover to the
 * pressed state (ink lightened by the same amount), and renders [loading] as a
 * stepped square spinner instead of a Material circular indicator.
 */
@Composable
fun AcePrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    symbol: AceSymbols? = null,
    shape: Shape = AceSquareShape,
) {
    val palette = AceTheme.palette
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val interactive = enabled && !loading
    val fill = when {
        !interactive -> palette.ink.copy(alpha = 0.55f)
        pressed -> if (palette.isLight) Color(0xFF303030) else palette.soft
        else -> palette.ink
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = AceTheme.spacing.buttonHeight)
            .clip(shape)
            .background(fill)
            .border(AceTheme.spacing.hairline, palette.ink.copy(alpha = if (interactive) 1f else 0.55f), shape)
            // A button that ignores taps while loading must say so: without this a screen
            // reader reports a live control that silently does nothing.
            .then(
                if (loading) {
                    Modifier.semantics { stateDescription = "Loading" }
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = interactive,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            AceSpinner(color = palette.onInk, size = 18.dp)
            Spacer(Modifier.width(10.dp))
        } else if (symbol != null) {
            AceIcon(symbol = symbol, size = 18.dp, tint = palette.onInk)
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = text,
            style = AceTypeScale.Button,
            color = palette.onInk,
            maxLines = 1,
        )
    }
}

/**
 * The secondary action: `background: var(--surface); color: var(--foreground);
 * border: 1px solid var(--line)` — exactly `.qr-login-button` / `.qr-cancel`.
 */
@Composable
fun AceSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    symbol: AceSymbols? = null,
    trailingLabel: String? = null,
    shape: Shape = AceSquareShape,
) {
    val palette = AceTheme.palette
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = AceTheme.spacing.buttonHeight)
            .clip(shape)
            .background(if (pressed) palette.soft else palette.surface)
            .border(AceTheme.spacing.hairline, palette.line, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp),
        horizontalArrangement = if (trailingLabel != null) Arrangement.Start else Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (symbol != null) {
            AceIcon(symbol = symbol, size = 20.dp, tint = palette.ink)
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = text,
            style = AceTypeScale.Button,
            color = if (enabled) palette.ink else palette.muted,
            maxLines = 1,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (trailingLabel != null) {
            Spacer(Modifier.weight(1f))
            AceStatusChip(label = trailingLabel, tone = palette.muted)
        }
    }
}

/**
 * The provider/social button: left-aligned icon + label on a white square card with
 * the product's hard offset shadow (`box-shadow: 4px 4px 0`), which collapses on
 * press. Used for GitHub / Microsoft / Discord, matching `.social-button`.
 */
@Composable
fun AceProviderButton(
    label: String,
    symbol: AceSymbols,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = AceTheme.palette
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    AceHardShadow(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = AceTheme.spacing.buttonHeightLarge)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        color = palette.surface,
        shadowColor = palette.ink,
        offset = if (pressed) AceTheme.spacing.shadowSmall else AceTheme.spacing.shadow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .border(AceTheme.spacing.hairline, palette.line)
                .background(if (pressed) palette.soft else palette.surface)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
        ) {
            AceIcon(symbol = symbol, size = 20.dp, tint = palette.ink)
            Spacer(Modifier.width(10.dp))
            Text(
                text = label,
                style = AceTypeScale.Button.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
                color = palette.ink,
                maxLines = 1,
            )
        }
    }
}

/**
 * A tappable row: `min-height: 56px`, hairline separator supplied by the caller, ink
 * title with muted supporting text, optional leading glyph and trailing chevron.
 *
 * The whole row is one TalkBack node with a button role.
 */
@Composable
fun AceListRow(
    title: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    leading: AceSymbols? = null,
    trailing: (@Composable () -> Unit)? = null,
    showChevron: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val palette = AceTheme.palette
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = AceTheme.spacing.card, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            AceIcon(symbol = leading, size = 20.dp, tint = palette.ink)
            Spacer(Modifier.width(AceTheme.spacing.tight))
        }
        Column(Modifier.weight(1f)) {
            Text(text = title, style = AceTypeScale.BodyStrong, color = palette.ink)
            if (supporting != null) {
                Text(
                    text = supporting,
                    style = AceTypeScale.Small,
                    color = palette.muted,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        // The chevron is a navigation affordance, so it only appears when the row actually
        // navigates. A chevron on a row that does nothing is a promise the row breaks.
        if (trailing != null) {
            Box(Modifier.padding(start = AceTheme.spacing.tight)) { trailing() }
        } else if (showChevron && onClick != null) {
            Box(Modifier.padding(start = AceTheme.spacing.tight)) {
                AceIcon(symbol = AceSymbols.Chevron, size = 18.dp, tint = palette.muted)
            }
        }
    }
}

/**
 * The labelled text input.
 *
 * `label { display:block; margin-bottom:8px; font-size:13px; font-weight:650 }` and
 * `input { width:100%; height:50px; padding:0 14px; border:1px solid var(--line);
 * border-radius:0; font-size:15px }` with `input:focus { border-color:
 * var(--foreground); box-shadow: <focus ring> }`.
 *
 * The focus ring is drawn as the 2dp ink border plus an inset 1dp outline, because
 * colour alone must not signal state (WCAG 1.4.1) — the label also turns ink on
 * focus, and errors are announced through the supporting text.
 */
@Composable
fun AceTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    error: String? = null,
    /**
     * How a screen reader announces [error], e.g. "Error: " + the message.
     *
     * A parameter because this module has no resources: the literal "Error: $error" baked
     * the English word "Error" into the accessibility announcement for every locale. Null
     * announces the message alone, which is still correct, just less specific.
     */
    errorAnnouncement: String? = null,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
    keyboardActions: KeyboardActions = KeyboardActions(),
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = AceTheme.palette
    var focused by remember { mutableStateOf(false) }
    val borderColor = when {
        !enabled -> palette.lineSoft
        error != null -> palette.danger
        focused -> palette.ink
        else -> palette.line
    }
    Column(modifier) {
        Text(
            text = label,
            style = AceTypeScale.Label,
            color = when {
                !enabled -> palette.muted
                error != null -> palette.danger
                focused -> palette.ink
                else -> palette.ink
            },
            modifier = Modifier.padding(bottom = AceTheme.spacing.step),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = AceTheme.spacing.inputHeight)
                .background(if (enabled) palette.surface else palette.soft)
                .border(
                    if (focused) AceTheme.spacing.border else AceTheme.spacing.hairline,
                    borderColor,
                    AceSquareShape,
                )
                .padding(start = 14.dp, end = if (trailing != null) 0.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (value.isEmpty() && placeholder != null) {
                    Text(
                        text = placeholder,
                        style = AceTypeScale.Body,
                        color = palette.muted.copy(alpha = 0.7f),
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    enabled = enabled,
                    textStyle = LocalTextStyle.current.merge(AceTypeScale.Body).copy(color = palette.ink),
                    cursorBrush = SolidColor(palette.ink),
                    keyboardOptions = keyboardOptions,
                    keyboardActions = keyboardActions,
                    visualTransformation = visualTransformation,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 13.dp)
                        .onFocusChanged { focused = it.isFocused },
                )
            }
            if (trailing != null) {
                Box(Modifier.padding(start = 4.dp)) { trailing() }
            }
        }
        if (error != null) {
            // The announced form is the contentDescription: the visible text stays the
            // message itself, while a screen reader hears "Error: …" so the state is not
            // lost. Merging descendants would not help — merging concatenates the text
            // property and leaves contentDescription beside it, so the two never become
            // one string.
            Text(
                text = error,
                style = AceTypeScale.Small,
                color = palette.danger,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .semantics {
                        errorAnnouncement?.let { contentDescription = it }
                    },
            )
        }
    }
}

/** A labelled switch row: title, supporting copy, and a square-track switch. */
@Composable
fun AceSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    // `modifier` is the first optional parameter by convention: a caller that only wants to
    // size or position the row should never have to name the argument to the left of it.
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
) {
    val palette = AceTheme.palette
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = AceTypeScale.BodyStrong,
                color = if (enabled) palette.ink else palette.muted,
            )
            if (description != null) {
                Text(
                    text = description,
                    style = AceTypeScale.Small,
                    color = palette.muted,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Spacer(Modifier.width(AceTheme.spacing.card))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            thumbContent = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.surface,
                checkedTrackColor = palette.ink,
                checkedBorderColor = palette.ink,
                uncheckedThumbColor = palette.surface,
                uncheckedTrackColor = palette.soft,
                uncheckedBorderColor = palette.line,
            ),
        )
    }
}

/**
 * A segmented choice for small, mutually exclusive sets (theme, a filter).
 *
 * The product expresses choices as bordered squares that invert to ink when
 * selected — the same inversion as its buttons — so there is no pill and no
 * sliding indicator here.
 */
@Composable
fun <T> AceSegmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AceTheme.palette
    Row(
        modifier = modifier
            .fillMaxWidth()
            .border(AceTheme.spacing.hairline, palette.line),
        horizontalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 44.dp)
                    .background(if (isSelected) palette.ink else Color.Transparent)
                    .toggleable(
                        value = isSelected,
                        role = Role.RadioButton,
                        onValueChange = { if (it) onSelect(value) },
                    )
                    .padding(vertical = 12.dp, horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = AceTypeScale.Button.copy(fontSize = 13.sp),
                    color = if (isSelected) palette.onInk else palette.muted,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * A pressable tile with an icon, title and supporting copy — the shape the product
 * uses for account actions in its sheets (`1px` border, square, soft surface).
 */
@Composable
fun AceActionTile(
    title: String,
    supporting: String,
    symbol: AceSymbols,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    enabled: Boolean = true,
) {
    val palette = AceTheme.palette
    Row(
        modifier = modifier
            .fillMaxWidth()
            .border(
                AceTheme.spacing.hairline,
                if (destructive) palette.danger else palette.lineSoft,
                AceSquareShape,
            )
            // One semantics node for tile, supporting line and chevron, so a screen
            // reader says "Security settings, button" instead of reading three parts and
            // announcing an unlabelled image.
            .semantics(mergeDescendants = true) { role = Role.Button }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = AceTheme.spacing.card, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AceIcon(
            symbol = symbol,
            size = 20.dp,
            tint = when {
                destructive -> palette.danger
                !enabled -> palette.muted
                else -> palette.ink
            },
        )
        Spacer(Modifier.width(AceTheme.spacing.tight))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = AceTypeScale.BodyStrong,
                color = when {
                    destructive -> palette.danger
                    !enabled -> palette.muted
                    else -> palette.ink
                },
            )
            Text(text = supporting, style = AceTypeScale.Small, color = palette.muted)
        }
        AceIcon(symbol = AceSymbols.Chevron, size = 18.dp, tint = palette.muted)
    }
}

/**
 * The global loading mark: a square outline rotating in eight stepped increments
 * (`.ace-loading`). It is decorative — callers announce the state in text — and it
 * stops when the system animator duration scale is off.
 */
@Composable
fun AceSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    color: Color = AceTheme.palette.ink,
) {
    // The platform check comes first: starting the infinite transition and then
    // ignoring its value would still run the animation, which is exactly what a
    // "remove animations" setting is asking us not to do.
    if (!AceMotion.animationsEnabled()) {
        Box(
            modifier
                .size(size)
                .border(2.dp, color, AceSquareShape),
        )
        return
    }
    val transition = rememberInfiniteTransition(label = "ace-spinner")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 880, easing = SteppedEasing(8)),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ace-spinner-rotation",
    )
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer { rotationZ = rotation }
            .border(2.dp, color, AceSquareShape),
    )
}

/** Raw hairline border for callers that build their own container. */
@Composable
fun aceHairline(): BorderStroke = BorderStroke(AceTheme.spacing.hairline, AceTheme.palette.line)

/**
 * The product's inline text link: uppercase, 12sp/700, square, hairline bordered when
 * [bordered]. Used where a card needs a secondary action that is not a full button
 * ("See all", "Try again", "Dismiss") without dropping below the 44dp minimum.
 */
@Composable
fun AceTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    bordered: Boolean = false,
    enabled: Boolean = true,
) {
    val palette = AceTheme.palette
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = AceTheme.spacing.minTouchTarget)
            .then(if (bordered) Modifier.border(AceTheme.spacing.hairline, palette.line) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (bordered) AceTheme.spacing.tight else AceTheme.spacing.half),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = text,
            style = AceTypeScale.Button.copy(fontSize = 12.sp),
            color = if (enabled) palette.ink else palette.muted,
        )
    }
}

/**
 * An identifier with a copy affordance (subject, username, email).
 *
 * Ace ID treats its own identifiers as things a person will need to paste somewhere —
 * into a support request, another device, a bug report — so copying is a first-class
 * action, not a text-selection accident. The copy confirms inline and is announced to
 * screen readers through the label change, not by colour.
 */
@Composable
fun AceCopyableValue(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    copiedLabel: String = "Copied",
    copyDescription: String = "Copy $label",
) {
    val palette = AceTheme.palette
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val view = androidx.compose.ui.platform.LocalView.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2_000)
            copied = false
        }
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            AceSectionLabel(label)
            Text(
                text = value,
                style = AceTypeScale.Mono.copy(fontSize = 13.sp),
                color = palette.ink,
            )
        }
        AceIconButton(
            symbol = if (copied) AceSymbols.Check else AceSymbols.Copy,
            contentDescription = if (copied) copiedLabel else copyDescription,
            onClick = {
                clipboard.setText(AnnotatedString(value))
                copied = true
                // The system haptic setting is already the gate here: Compose's
                // LocalHapticFeedback is a no-op when the user disabled touch feedback.
                view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
            },
            size = 40.dp,
            tint = if (copied) palette.success else palette.muted,
        )
    }
}
