package app.tab.aid.ui

import android.content.Context
import android.content.Intent

/**
 * Hand a plain-text payload to the system share sheet.
 *
 * Used by "Export my data" and "Share diagnostics": the app never sends anything itself —
 * the person picks the destination. A device with no share target is not an error worth a
 * dialog, so the launch is guarded.
 */
fun shareText(context: Context, chooserTitle: String, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, chooserTitle)) }
}
