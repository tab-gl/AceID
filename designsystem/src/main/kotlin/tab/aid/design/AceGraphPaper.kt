package tab.aid.design

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * The graph-paper backdrop.
 *
 * The product's landing hero paints a 64px graph-paper grid on the soft paper surface
 * and lets it answer the pointer: the lines darken in a soft 240px circle around it and
 * the sheet drifts a few pixels, proportional to how far off-centre the pointer is
 * (`public/css/landing.css` `.hero::before` / `.hero::after`, `public/js/landing.js`
 * `lightGrid`). The app draws the same grid behind every page, from the same values:
 *
 * | Web | Here |
 * | --- | --- |
 * | `--s-8` cells, 1px lines | [GraphCell] 64dp, [GraphStroke] 1dp |
 * | `--ace-line-soft` at 50%, 62% lit | [GRAPH_BASE_ALPHA] / [GRAPH_LIT_ALPHA] |
 * | `--ace-fg` at 30% in a 240px circle | [GRAPH_POINTER_ALPHA], [GraphLightRadius] |
 * | `radial-gradient(120% 90% at 50% 0%, #000 30%, transparent 85%)` | the top-down fade |
 * | `(x/w - 0.5) * 10px` drift | [GraphDrift] |
 * | `transition: .25s ease-out` / `.35s ease` | [GRAPH_DRIFT_MILLIS] / [GRAPH_LIGHT_MILLIS] |
 *
 * It is one draw pass behind the content — a dozen lines, masked with `DstIn`. The pointer
 * only writes state that the draw phase reads (an [Animatable] and the pointer position),
 * so moving a finger across the page redraws the grid and recomposes nothing. With the
 * system animations off (`ANIMATOR_DURATION_SCALE` 0, the web's `prefers-reduced-motion`)
 * the grid is drawn still: no lighting, no drift.
 */
private val GraphCell = 64.dp
private val GraphStroke = 1.dp
private val GraphLightRadius = 240.dp
private val GraphDrift = 10.dp

private const val GRAPH_BASE_ALPHA = 0.50f
private const val GRAPH_LIT_ALPHA = 0.62f
private const val GRAPH_POINTER_ALPHA = 0.30f
private const val GRAPH_FADE_START = 0.30f
private const val GRAPH_FADE_END = 0.85f
private const val GRAPH_CIRCLE_FADE = 0.72f
private const val GRAPH_DRIFT_MILLIS = 250
private const val GRAPH_LIGHT_MILLIS = 350

/** CSS `ease-out`, the timing of the sheet's drift and of the light fading. */
private val GraphEaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)

/**
 * Draws the graph-paper backdrop behind a page and lets the pointer light it.
 *
 * Applied to the container of the page's content: the pointer is read on the Initial
 * pass, so a scroll, a button or a list item under the finger still gets its own events
 * untouched, and nothing here consumes a gesture.
 */
@Composable
fun Modifier.aceGraphPaper(): Modifier {
    val palette = AceTheme.palette
    val reducedMotion = rememberReducedMotion()
    // The pointer loop is not a CoroutineScope of its own (PointerInputScope is a Density),
    // so the drift and light animations are launched in the composition's scope.
    val scope = rememberCoroutineScope()
    val drift = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val lit = remember { Animatable(0f) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var pointer by remember { mutableStateOf<Offset?>(null) }

    return this
        .onSizeChanged { size = it }
        .pointerInput(reducedMotion) {
            if (reducedMotion) return@pointerInput
            val span = GraphDrift.toPx()
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    when (event.type) {
                        PointerEventType.Move, PointerEventType.Press -> {
                            val position = event.changes.lastOrNull()?.position ?: continue
                            pointer = position
                            // A few dp of drift, proportional to how far off-centre the
                            // pointer is: ±5dp at the edges, 0 in the middle.
                            val target = if (size.width > 0 && size.height > 0) {
                                Offset(
                                    (position.x / size.width - 0.5f) * span,
                                    (position.y / size.height - 0.5f) * span,
                                )
                            } else {
                                Offset.Zero
                            }
                            scope.launch {
                                drift.animateTo(target, tween(GRAPH_DRIFT_MILLIS, easing = GraphEaseOut))
                            }
                            scope.launch {
                                lit.animateTo(1f, tween(GRAPH_LIGHT_MILLIS, easing = GraphEaseOut))
                            }
                        }
                        // A finger that lifts, or a pointer that leaves the page: the grid
                        // settles back to rest, as the web's pointerleave does.
                        PointerEventType.Release, PointerEventType.Exit -> {
                            pointer = null
                            scope.launch {
                                drift.animateTo(Offset.Zero, tween(GRAPH_DRIFT_MILLIS, easing = GraphEaseOut))
                            }
                            scope.launch {
                                lit.animateTo(0f, tween(GRAPH_LIGHT_MILLIS, easing = GraphEaseOut))
                            }
                        }
                    }
                }
            }
        }
        .drawBehind {
            drawGraphPaper(palette = palette, drift = drift.value, lit = lit.value, pointer = pointer)
        }
}

/** The grid itself: the soft base, then the ink lines inside the pointer's circle. */
private fun DrawScope.drawGraphPaper(
    palette: AcePalette,
    drift: Offset,
    lit: Float,
    pointer: Offset?,
) {
    val cell = GraphCell.toPx()
    val stroke = GraphStroke.toPx()

    // The base grid. The mask fades it down the page from the top centre; the pointer
    // lifts it from 50% to 62% while it is lit.
    drawMaskedGrid(
        color = palette.lineSoft.copy(alpha = lerp(GRAPH_BASE_ALPHA, GRAPH_LIT_ALPHA, lit)),
        cell = cell,
        stroke = stroke,
        drift = drift,
        mask = Brush.radialGradient(
            colorStops = arrayOf(
                0f to Color.Black,
                GRAPH_FADE_START to Color.Black,
                GRAPH_FADE_END to Color.Transparent,
            ),
            center = Offset(size.width * 0.5f, 0f),
            radius = maxOf(size.width * 1.2f, size.height * 0.9f),
        ),
    )

    if (pointer != null && lit > 0f) {
        drawMaskedGrid(
            color = palette.ink.copy(alpha = GRAPH_POINTER_ALPHA * lit),
            cell = cell,
            stroke = stroke,
            drift = drift,
            mask = Brush.radialGradient(
                colorStops = arrayOf(0f to Color.Black, GRAPH_CIRCLE_FADE to Color.Transparent),
                center = pointer,
                radius = GraphLightRadius.toPx(),
            ),
        )
    }
}

/**
 * Draws the grid lines and clips them to [mask] with `DstIn`.
 *
 * The mask is a shader, not a shape, so it needs its own layer: the lines go into it,
 * then the gradient is composited over them keeping only the destination where the
 * gradient has alpha.
 */
private fun DrawScope.drawMaskedGrid(
    color: Color,
    cell: Float,
    stroke: Float,
    drift: Offset,
    mask: Brush,
) {
    drawIntoCanvas { canvas ->
        canvas.saveLayer(Rect(Offset.Zero, size), Paint())
        var x = drift.x % cell
        if (x > 0f) x -= cell
        while (x < size.width) {
            drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = stroke)
            x += cell
        }
        var y = drift.y % cell
        if (y > 0f) y -= cell
        while (y < size.height) {
            drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = stroke)
            y += cell
        }
        drawRect(brush = mask, blendMode = BlendMode.DstIn)
        canvas.restore()
    }
}

private fun lerp(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

/**
 * True when the system animations are off (Settings → Accessibility → Remove animations,
 * or the developer option). The web reads `prefers-reduced-motion` for the same switch.
 * Observed, so flipping it takes effect without restarting the app.
 */
@Composable
private fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    var reduced by remember { mutableStateOf(readAnimationsOff(context)) }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = readAnimationsOff(context)
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    return reduced
}

private fun readAnimationsOff(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}.getOrDefault(false)
