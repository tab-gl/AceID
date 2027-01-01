package tab.aid.design

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * The controls, built from Material 3 Expressive components.
 *
 * These used to be drawn by hand (a clipped Box with a border, a BasicTextField, a
 * rotating square). They now wrap the official components — [Button], [OutlinedButton],
 * [OutlinedTextField], [Switch], [SegmentedButton], [ListItem], [LoadingIndicator],
 * [TextButton] — themed with the Ace ID monochrome palette by [AceIdTheme]. The Ace*
 * signatures are unchanged, so no screen had to be rewritten to gain the expressive
 * shape, the spring motion, the ripple and the state layers that come with them.
 */

/**
 * The primary action — Material 3's [Button], filled with ink.
 *
 * The button is a pill ([AcePillShape]), 50dp tall like the web control. [loading]
 * swaps the leading glyph for Material 3 Expressive's [LoadingIndicator] and disables
 * the button, so a tap during a request cannot double-fire, and a screen reader is
 * told the state through `stateDescription`.
 */
@Composable
fun AcePrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    symbol: AceSymbols? = null,
    shape: Shape = AcePillShape,
) {
    val palette = AceTheme.palette
    // The button's own interaction source, so the squash below sees the same press the
    // ripple does: a second source would never be pressed.
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AceTheme.spacing.buttonHeight)
            .aceSquash(interaction)
            .then(
                if (loading) {
                    // A button that ignores taps while loading must say so: without this a
                    // screen reader reports a live control that silently does nothing.
                    Modifier.semantics { stateDescription = "Loading" }
                } else {
                    Modifier
                },
            ),
        enabled = enabled && !loading,
        shape = shape,
        interactionSource = interaction,
        colors = ButtonDefaults.buttonColors(
            containerColor = palette.ink,
            contentColor = palette.onInk,
            disabledContainerColor = palette.ink.copy(alpha = 0.38f),
            disabledContentColor = palette.onInk,
        ),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
    ) {
        if (loading) {
            AceSpinner(size = 18.dp, color = palette.onInk)
            Spacer(Modifier.width(10.dp))
        } else if (symbol != null) {
            AceIcon(symbol = symbol, size = 18.dp, tint = palette.onInk)
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = text,
            style = AceTypeScale.Button,
            maxLines = 1,
        )
    }
}

/**
 * The secondary action — Material 3's [OutlinedButton]: paper fill, ink outline, ink
 * label. [trailingLabel] renders the small status chip the product puts at the end of
 * a row (a count, a "Recommended").
 */
@Composable
fun AceSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    symbol: AceSymbols? = null,
    trailingLabel: String? = null,
    shape: Shape = AcePillShape,
) {
    val palette = AceTheme.palette
    val interaction = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AceTheme.spacing.buttonHeight)
            .aceSquash(interaction),
        enabled = enabled,
        shape = shape,
        interactionSource = interaction,
        border = BorderStroke(
            AceTheme.spacing.hairline,
            if (enabled) palette.line else palette.lineSoft,
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = palette.surface,
            contentColor = palette.ink,
            disabledContentColor = palette.muted,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    ) {
        if (symbol != null) {
            AceIcon(symbol = symbol, size = 20.dp, tint = palette.ink)
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = text,
            style = AceTypeScale.Button,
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
 * The provider/social button: an [OutlinedButton] with the provider's own logo, matched
 * to `.social-button` (full width, 52dp, icon on the left).
 */
@Composable
fun AceProviderButton(
    label: String,
    provider: AceProvider,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = AceTheme.palette
    val interaction = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AceTheme.spacing.buttonHeightLarge)
            .aceSquash(interaction),
        enabled = enabled,
        shape = AceShapeMedium,
        interactionSource = interaction,
        border = BorderStroke(AceTheme.spacing.hairline, palette.line),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = palette.surface,
            contentColor = palette.ink,
            disabledContentColor = palette.muted,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        AceProviderLogo(provider = provider, size = 20.dp)
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = AceTypeScale.Button,
            maxLines = 1,
        )
    }
}

/**
 * A tappable row — Material 3's [ListItem].
 *
 * The whole row is one TalkBack node with a button role; the chevron only appears when
 * the row actually navigates, because a chevron on a row that does nothing is a promise
 * the row breaks.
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
    val supportingContent: (@Composable () -> Unit)? = if (supporting != null) {
        { Text(text = supporting, style = AceTypeScale.Small, color = palette.muted) }
    } else {
        null
    }
    val leadingContent: (@Composable () -> Unit)? = if (leading != null) {
        { AceIcon(symbol = leading, size = 20.dp, tint = palette.ink) }
    } else {
        null
    }
    val trailingContent: (@Composable () -> Unit)? = when {
        trailing != null -> trailing
        showChevron && onClick != null -> {
            { AceIcon(symbol = AceSymbols.Chevron, size = 18.dp, tint = palette.muted) }
        }
        else -> null
    }
    val colors = ListItemDefaults.colors(
        containerColor = Color.Transparent,
        contentColor = palette.ink,
        supportingContentColor = palette.muted,
        leadingContentColor = palette.ink,
        trailingContentColor = palette.muted,
    )
    val headline: @Composable () -> Unit = {
        Text(text = title, style = AceTypeScale.BodyStrong, color = palette.ink)
    }

    if (onClick != null) {
        ListItem(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            leadingContent = leadingContent,
            trailingContent = trailingContent,
            supportingContent = supportingContent,
            colors = colors,
            content = headline,
        )
    } else {
        ListItem(
            modifier = modifier.fillMaxWidth(),
            leadingContent = leadingContent,
            trailingContent = trailingContent,
            supportingContent = supportingContent,
            colors = colors,
            content = headline,
        )
    }
}

/**
 * The labelled text input — Material 3's [OutlinedTextField].
 *
 * The label floats into the outline instead of sitting above the box, the outline takes
 * the error colour when [error] is set, and the message is announced through
 * `contentDescription` when [errorAnnouncement] is supplied: the visible node keeps the
 * message as text, while a screen reader hears the "Error: …" form.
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
    val placeholderContent: (@Composable () -> Unit)? = if (placeholder != null) {
        { Text(text = placeholder, style = AceTypeScale.Body, color = palette.muted) }
    } else {
        null
    }
    val supportingContent: (@Composable () -> Unit)? = if (error != null) {
        {
            Text(
                text = error,
                style = AceTypeScale.Small,
                color = palette.danger,
                modifier = Modifier.semantics {
                    errorAnnouncement?.let { contentDescription = it }
                },
            )
        }
    } else {
        null
    }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        textStyle = AceTypeScale.Body,
        label = { Text(text = label, style = AceTypeScale.Label) },
        placeholder = placeholderContent,
        trailingIcon = trailing,
        supportingText = supportingContent,
        isError = error != null,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = true,
        shape = AceShapeSmall,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = palette.ink,
            unfocusedTextColor = palette.ink,
            disabledTextColor = palette.muted,
            errorTextColor = palette.ink,
            focusedContainerColor = palette.surface,
            unfocusedContainerColor = palette.surface,
            disabledContainerColor = palette.soft,
            errorContainerColor = palette.surface,
            cursorColor = palette.ink,
            errorCursorColor = palette.danger,
            focusedBorderColor = palette.ink,
            unfocusedBorderColor = palette.line,
            disabledBorderColor = palette.lineSoft,
            errorBorderColor = palette.danger,
            focusedLabelColor = palette.ink,
            unfocusedLabelColor = palette.muted,
            disabledLabelColor = palette.muted,
            errorLabelColor = palette.danger,
            focusedPlaceholderColor = palette.muted,
            unfocusedPlaceholderColor = palette.muted,
            disabledPlaceholderColor = palette.muted,
            errorPlaceholderColor = palette.muted,
            focusedSupportingTextColor = palette.muted,
            unfocusedSupportingTextColor = palette.muted,
            disabledSupportingTextColor = palette.muted,
            errorSupportingTextColor = palette.danger,
            focusedTrailingIconColor = palette.ink,
            unfocusedTrailingIconColor = palette.muted,
            disabledTrailingIconColor = palette.muted,
            errorTrailingIconColor = palette.danger,
        ),
    )
}

/**
 * A labelled switch row — Material 3's [ListItem] with a [Switch] as its trailing
 * content. The whole row toggles, so the target is the full 56dp row and not the
 * 32dp switch alone.
 */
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
    val supportingContent: (@Composable () -> Unit)? = if (description != null) {
        { Text(text = description, style = AceTypeScale.Small, color = palette.muted) }
    } else {
        null
    }
    ListItem(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            ),
        supportingContent = supportingContent,
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                // Material 3 Expressive's switch marks its state on the thumb: a tick when
                // it is on, a cross when it is off. The glyph comes from the app's own
                // pack — Material Icons are not a dependency of this project.
                thumbContent = {
                    AceIcon(
                        symbol = if (checked) AceSymbols.Check else AceSymbols.Close,
                        size = 14.dp,
                        tint = if (checked) palette.ink else palette.muted,
                    )
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = palette.surface,
                    checkedTrackColor = palette.ink,
                    checkedBorderColor = palette.ink,
                    uncheckedThumbColor = palette.surface,
                    uncheckedTrackColor = palette.soft,
                    uncheckedBorderColor = palette.line,
                ),
            )
        },
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = if (enabled) palette.ink else palette.muted,
            supportingContentColor = palette.muted,
        ),
        content = {
            Text(
                text = title,
                style = AceTypeScale.BodyStrong,
                color = if (enabled) palette.ink else palette.muted,
            )
        },
    )
}

/**
 * A segmented choice for small, mutually exclusive sets (theme, a filter) — Material 3's
 * [SingleChoiceSegmentedButtonRow]. The selected segment inverts to ink, the same
 * inversion as the primary button; no check glyph is drawn, because the app carries its
 * own icon pack and does not pull Material Icons in for one tick.
 */
@Composable
fun <T> AceSegmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AceTheme.palette
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (value, label) ->
            SegmentedButton(
                selected = value == selected,
                onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = palette.ink,
                    activeContentColor = palette.onInk,
                    activeBorderColor = palette.ink,
                    inactiveContainerColor = palette.surface,
                    inactiveContentColor = palette.muted,
                    inactiveBorderColor = palette.line,
                ),
                icon = {},
                label = {
                    Text(
                        text = label,
                        style = AceTypeScale.Button.copy(fontSize = 13.sp),
                        maxLines = 1,
                    )
                },
            )
        }
    }
}

/**
 * A pressable tile with an icon, title and supporting copy — a [ListItem] on a
 * [Surface], so it keeps its own outline and shape while gaining Material's state layer.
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
    val foreground = when {
        destructive -> palette.danger
        !enabled -> palette.muted
        else -> palette.ink
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = AceShapeMedium,
        color = palette.surface,
        border = BorderStroke(
            AceTheme.spacing.hairline,
            if (destructive) palette.danger else palette.lineSoft,
        ),
    ) {
        // ListItem's own click overload, not a clickable wrapper around a static one: the
        // item merges its title, supporting line and chevron into one node, so a screen
        // reader says "Security settings, button" instead of reading three parts and
        // announcing an unlabelled image.
        ListItem(
            onClick = onClick,
            enabled = enabled,
            leadingContent = { AceIcon(symbol = symbol, size = 20.dp, tint = foreground) },
            trailingContent = { AceIcon(symbol = AceSymbols.Chevron, size = 18.dp, tint = palette.muted) },
            supportingContent = {
                Text(text = supporting, style = AceTypeScale.Small, color = palette.muted)
            },
            colors = ListItemDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = foreground,
                supportingContentColor = palette.muted,
            ),
            content = {
                Text(text = title, style = AceTypeScale.BodyStrong, color = foreground)
            },
        )
    }
}

/**
 * The loading mark: Material 3 Expressive's [LoadingIndicator], which morphs between
 * shapes while it runs. Decorative — callers announce the state in text — and it stops
 * when the system animator duration scale is off.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AceSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    color: Color = AceTheme.palette.ink,
) {
    if (!AceMotion.animationsEnabled()) {
        // Reduced motion: a static ring, drawn rather than animated.
        Box(
            modifier
                .size(size)
                .background(color, AceCircleShape)
                .padding(3.dp)
                .background(AceTheme.palette.background, AceCircleShape),
        )
        return
    }
    LoadingIndicator(
        modifier = modifier.size(size),
        color = color,
    )
}

/** Raw hairline border for callers that build their own container. */
@Composable
fun aceHairline(): BorderStroke = BorderStroke(AceTheme.spacing.hairline, AceTheme.palette.line)

/**
 * The inline text link — Material 3's [TextButton], 12sp, ink. [bordered] adds the
 * hairline outline where a card needs a secondary action that is not a full button
 * ("See all", "Try again", "Dismiss") without dropping below the 48dp touch target.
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
    TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = AceTheme.spacing.minTouchTarget),
        enabled = enabled,
        shape = AcePillShape,
        colors = ButtonDefaults.textButtonColors(
            contentColor = palette.ink,
            disabledContentColor = palette.muted,
        ),
        border = if (bordered) BorderStroke(AceTheme.spacing.hairline, palette.line) else null,
        contentPadding = PaddingValues(
            horizontal = if (bordered) 14.dp else 10.dp,
            vertical = 6.dp,
        ),
    ) {
        Text(
            text = text,
            style = AceTypeScale.Button.copy(fontSize = 12.sp),
            maxLines = 1,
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
    val clipboard = LocalClipboardManager.current
    val view = LocalView.current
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
                style = AceTypeScale.Identifier.copy(fontSize = 13.sp),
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
            tint = if (copied) palette.success else palette.muted,
        )
    }
}

/** An identifier in small mono type; tapping the line copies it. */
@Composable
fun AceCopyId(
    value: String,
    copyDescription: String,
    copiedDescription: String,
    modifier: Modifier = Modifier,
) {
    val palette = AceTheme.palette
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2_000)
            copied = false
        }
    }
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(onClickLabel = copyDescription) {
                clipboard.setText(AnnotatedString(value))
                copied = true
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = value,
            style = AceTypeScale.Identifier.copy(fontSize = 11.sp),
            color = palette.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        AceIcon(
            symbol = if (copied) AceSymbols.Check else AceSymbols.Copy,
            size = 14.dp,
            tint = if (copied) palette.success else palette.muted,
            modifier = Modifier.semantics {
                contentDescription = if (copied) copiedDescription else copyDescription
            },
        )
    }
}
