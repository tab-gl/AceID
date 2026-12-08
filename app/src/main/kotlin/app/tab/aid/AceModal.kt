package app.tab.aid

import android.app.Activity
import android.app.Dialog
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView

/** Centered stepped-card modal with a hard shadow. */
class AceModal(activity: Activity, title: String, message: String) {
    private val dialog = Dialog(activity, R.style.AceDialog)
    private val root = LayoutInflater.from(activity).inflate(R.layout.modal_container, null) as FrameLayout
    private val scrim: View = root.findViewById(R.id.scrim)
    private val card: View = root.findViewById(R.id.card)
    private var closing = false

    init {
        root.findViewById<TextView>(R.id.title).text = title
        root.findViewById<TextView>(R.id.message).text = message
        scrim.setOnClickListener { dismiss() }
        scrim.alpha = 0f
        card.alpha = 0f
        dialog.setCancelable(false)
        dialog.setContentView(root)
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        dialog.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                dismiss()
                true
            } else {
                false
            }
        }
    }

    fun primary(label: String, action: () -> Unit): AceModal {
        val b = root.findViewById<Button>(R.id.primary)
        b.text = label
        b.visibility = View.VISIBLE
        b.setOnClickListener { dismiss(action) }
        return this
    }

    fun secondary(label: String, action: () -> Unit = {}): AceModal {
        val b = root.findViewById<Button>(R.id.secondary)
        b.text = label
        b.visibility = View.VISIBLE
        b.setOnClickListener { dismiss(action) }
        return this
    }

    fun show() {
        AceFonts.apply(root)
        dialog.show()
        root.post {
            card.scaleX = 0.92f
            card.scaleY = 0.92f
            card.translationY = Motion.dp(card, 14f)
            card.alpha = 1f
            scrim.animate().alpha(1f).setDuration(220).setInterpolator(Motion.easeOut).start()
            card.animate().scaleX(1f).scaleY(1f).translationY(0f).setDuration(380)
                .setInterpolator(OvershootInterpolator(1.1f)).start()
        }
    }

    fun dismiss(then: (() -> Unit)? = null) {
        if (closing) return
        closing = true
        scrim.animate().alpha(0f).setDuration(160).start()
        card.animate().alpha(0f).scaleX(0.96f).scaleY(0.96f).setDuration(160)
            .setInterpolator(Motion.easeIn)
            .withEndAction {
                dialog.dismiss()
                then?.invoke()
            }
            .start()
    }
}
