package tab.aid.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import tab.aid.app.ui.LocalDeveloperMode
import tab.aid.design.AceIdTheme

/** The theme with Developer mode on, so the tests reach every section. */
@Composable
fun DevTheme(content: @Composable () -> Unit) = AceIdTheme(darkTheme = false) {
    CompositionLocalProvider(LocalDeveloperMode provides true, content = content)
}
