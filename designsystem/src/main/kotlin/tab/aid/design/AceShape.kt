package tab.aid.design

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/**
 * Ace ID geometry.
 *
 * The product declares `--ace-radius: 0`: cards, buttons, inputs, sheets and dialogs
 * are all **square**. That is not an oversight to be rounded off during an Android
 * port — it is the signature of the system, and the sign-in page relies on it
 * (`.card`, `button` and `input` each set `border-radius: 0`).
 *
 * So the system has exactly one shape. Everything — surfaces, controls, chips, icon
 * tiles, avatars — is cut with [AceSquareShape]. Nothing here is rounded, notched or
 * circular; a stray `RoundedCornerShape(12.dp)` is a design-system regression, and
 * `tools/verify-build.sh` fails the build if one appears.
 */
// Typed CornerBasedShape, not the generic Shape: Material3's Shapes slots and shape
// parameters accept CornerBasedShape, and typing this as Shape makes AceShapes
// unbuildable. RoundedCornerShape is a CornerBasedShape, so this narrows nothing.
val AceSquareShape: CornerBasedShape = RoundedCornerShape(0.dp)
