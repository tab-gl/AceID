package app.tab.aid

import android.content.Context
import android.graphics.Typeface
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import java.io.File

/** Loads Figtree and Instrument Serif from base64 assets and applies them to a view tree. */
object AceFonts {
    private var ready = false
    private var regular: Typeface = Typeface.SANS_SERIF
    private var bold: Typeface = Typeface.DEFAULT_BOLD
    private var display: Typeface = Typeface.SERIF

    fun init(context: Context) {
        if (ready) return
        ready = true
        try {
            val figtree = fontFile(context, "figtree")
            regular = Typeface.Builder(figtree).setFontVariationSettings("'wght' 450").build() ?: regular
            bold = Typeface.Builder(figtree).setFontVariationSettings("'wght' 750").build() ?: bold
        } catch (e: Exception) {
            // keep system fallbacks
        }
        try {
            display = Typeface.Builder(fontFile(context, "instrument-serif")).build() ?: display
        } catch (e: Exception) {
            // keep system fallback
        }
    }

    fun apply(view: View) {
        if (view is TextView) {
            view.typeface = when {
                view.tag == "display" -> display
                view.typeface?.isBold == true -> bold
                else -> regular
            }
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) apply(view.getChildAt(i))
        }
    }

    private fun fontFile(context: Context, name: String): File {
        val file = File(context.cacheDir, "$name.ttf")
        if (!file.exists() || file.length() == 0L) {
            val text = context.assets.open("fonts/$name.ttf.b64").bufferedReader().use { it.readText() }
            file.writeBytes(Base64.decode(text.trim(), Base64.DEFAULT))
        }
        return file
    }
}
