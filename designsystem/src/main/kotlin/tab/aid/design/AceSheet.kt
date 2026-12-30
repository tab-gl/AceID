package tab.aid.design

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * A modal bottom sheet, Material 3's own.
 *
 * The sheet's open/close motion comes from the theme's `MotionScheme` — the expressive
 * scheme, set in `AceIdTheme` — so it springs up and settles rather than sliding on a
 * fixed curve. [skipPartiallyExpanded] keeps it in one piece: these sheets are short
 * forms, and a half-open state would only add a second gesture before the first field.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AceSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = AceTheme.palette
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = AceSheetShape,
        containerColor = palette.surface,
        contentColor = palette.ink,
        scrimColor = palette.scrim,
        dragHandle = { BottomSheetDefaults.DragHandle(color = palette.line) },
        content = content,
    )
}
