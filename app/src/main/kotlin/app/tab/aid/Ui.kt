package app.tab.aid

import android.app.Activity
import android.content.Context
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView

object Ui {
    fun notice(view: TextView, message: String, error: Boolean) {
        view.text = message
        view.setBackgroundResource(
            if (error) R.drawable.bg_ace_notice_error else R.drawable.bg_ace_notice_success
        )
        view.setTextColor(
            view.resources.getColor(
                if (error) R.color.ace_danger else R.color.ace_success,
                view.context.theme
            )
        )
        Motion.reveal(view)
        if (error) view.postDelayed({ Motion.shake(view) }, 120)
    }

    fun hideKeyboard(activity: Activity) {
        val focus = activity.currentFocus ?: return
        val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(focus.windowToken, 0)
        focus.clearFocus()
    }

    fun bindReveal(field: EditText, toggle: ImageButton) {
        var shown = false
        toggle.setOnClickListener {
            shown = !shown
            field.transformationMethod = if (shown) {
                HideReturnsTransformationMethod.getInstance()
            } else {
                PasswordTransformationMethod.getInstance()
            }
            field.setSelection(field.text.length)
            toggle.animate().alpha(if (shown) 1f else 0.6f).setDuration(160).start()
        }
    }

    fun visible(view: View, show: Boolean) {
        view.visibility = if (show) View.VISIBLE else View.GONE
    }
}
