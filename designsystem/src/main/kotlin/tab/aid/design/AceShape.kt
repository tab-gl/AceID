package tab.aid.design

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.Shapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Ace ID geometry, on the Material 3 Expressive shape scale.
 *
 * The app used to be square throughout (`--ace-radius: 0` in the web tokens). The
 * Material 3 Expressive shape system rounds the whole scale instead: containers grow
 * with their size, and the smallest control (a chip, a badge) is the one with the
 * tightest corner. The palette stays monochrome — shape is the only thing that got
 * louder.
 *
 * The slots are named after what they hold rather than after a size, because that is
 * how the components pick them: [AceShapeExtraSmall] for chips and badges and
 * [AceShapeSmall] for fields are full pills (50% of the short side), [AceShapeMedium]
 * for tiles, [AceShapeLarge] for cards, [AceShapeExtraLarge] for sheets, and
 * [AcePillShape] for buttons and the navigation indicator. Every control is round now —
 * there is no square corner left in the interface.
 */
val AceShapeExtraSmall: CornerBasedShape = RoundedCornerShape(percent = 50)
val AceShapeSmall: CornerBasedShape = RoundedCornerShape(percent = 50)
val AceShapeMedium: CornerBasedShape = RoundedCornerShape(24.dp)
val AceShapeLarge: CornerBasedShape = RoundedCornerShape(28.dp)
val AceShapeExtraLarge: CornerBasedShape = RoundedCornerShape(32.dp)

/** A full round: `50%` of the short side. Material 3 Expressive buttons are pills. */
val AcePillShape: CornerBasedShape = RoundedCornerShape(percent = 50)

/** The circle Material 3 Expressive gives avatars and icon containers. */
val AceCircleShape: CornerBasedShape = RoundedCornerShape(percent = 50)

/**
 * The Material 3 shape slots, filled from the scale above.
 *
 * Built with `copy()`: the eight-slot `Shapes(...)` constructor is internal in the
 * compose-material3 BOM this project resolves, so calling it does not compile.
 */
val AceShapes = Shapes().copy(
    extraSmall = AceShapeExtraSmall,
    small = AceShapeSmall,
    medium = AceShapeMedium,
    large = AceShapeLarge,
    extraLarge = AceShapeExtraLarge,
)

/**
 * The one expressive silhouette that is not a rounded rectangle.
 *
 * `MaterialShapes.PixelCircle` is Material 3 Expressive's own pixel-stepped circle — it
 * carries the pixel character the old square system had, without forcing every card
 * back to a right angle. It is used on the empty-state glyph tile, which is the one
 * place in the app where a shape is decoration rather than a container.
 *
 * A function, not a `val`: `RoundedPolygon.toShape()` is `@Composable` (it remembers the
 * converted path), so the shape can only be built inside a composition.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun acePixelShape(): Shape = MaterialShapes.PixelCircle.toShape()

/**
 * The sheet's silhouette: rounded on the two corners that meet the page, square where it
 * leaves the screen, so it reads as a panel sliding up from the edge.
 */
val AceSheetShape: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
