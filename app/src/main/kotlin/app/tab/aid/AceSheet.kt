package app.tab.aid

import android.app.Activity
import android.app.Dialog
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.TextView

/** Bottom sheet with a stepped top edge. Drag the handle or header to dismiss. */
class AceSheet(private val activity: Activity, title: String) {
    private val dialog = Dialog(activity, R.style.AceDialog)
    private val root = LayoutInflater.from(activity).inflate(R.layout.sheet_container, null) as FrameLayout
    private val scrim: View = root.findViewById(R.id.scrim)
    private val panel: View = root.findViewById(R.id.panel)
    private val content: FrameLayout = root.findViewById(R.id.content)
    private var closing = false

    var onClosed: (() -> Unit)? = null
    var onBack: (() -> Boolean)? = null

    init {
        root.findViewById<TextView>(R.id.title).text = title
        root.findViewById<ImageButton>(R.id.close).setOnClickListener { dismiss() }
        scrim.setOnClickListener { dismiss() }
        scrim.alpha = 0f
        panel.alpha = 0f

        dialog.setCancelable(false)
        dialog.setContentView(root)
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        dialog.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                if (onBack?.invoke() != true) dismiss()
                true
            } else {
                false
            }
        }
        dialog.setOnDismissListener { onClosed?.invoke() }

        @Suppress("DEPRECATION")
        root.setOnApplyWindowInsetsListener { _, insets ->
            panel.setPadding(panel.paddingLeft, panel.paddingTop, panel.paddingRight, insets.systemWindowInsetBottom)
            insets
        }
        attachDrag(root.findViewById(R.id.grabber))
        attachDrag(root.findViewById(R.id.header))
    }

    fun setContent(view: View, heightPx: Int? = null) {
        content.removeAllViews()
        val h = heightPx ?: ViewGroup.LayoutParams.WRAP_CONTENT
        content.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h))
    }

    fun show() {
        AceFonts.apply(root)
        dialog.show()
        root.post {
            panel.translationY = panel.height.toFloat() + 1f
            panel.alpha = 1f
            scrim.animate().alpha(1f).setDuration(260).setInterpolator(Motion.easeOut).start()
            panel.animate().translationY(0f).setDuration(460).setInterpolator(Motion.easeOut).start()
        }
    }

    fun dismiss(then: (() -> Unit)? = null) {
        if (closing) return
        closing = true
        scrim.animate().cancel()
        panel.animate().cancel()
        scrim.animate().alpha(0f).setDuration(220).start()
        panel.animate()
            .translationY(panel.height.toFloat() + 1f)
            .setDuration(240)
            .setInterpolator(Motion.easeIn)
            .withEndAction {
                dialog.dismiss()
                then?.invoke()
            }
            .start()
    }

    private fun attachDrag(handle: View) {
        var downY = 0f
        var dragging = false
        var tracker: VelocityTracker? = null
        handle.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    panel.animate().cancel()
                    scrim.animate().cancel()
                    downY = e.rawY - panel.translationY
                    tracker = VelocityTracker.obtain().also { it.addMovement(e) }
                    dragging = true
                }
                MotionEvent.ACTION_MOVE -> if (dragging) {
                    tracker?.addMovement(e)
                    val dy = (e.rawY - downY).coerceAtLeast(0f)
                    panel.translationY = dy
                    scrim.alpha = 1f - (dy / panel.height.coerceAtLeast(1)).coerceIn(0f, 1f) * 0.9f
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) {
                    dragging = false
                    tracker?.computeCurrentVelocity(1000)
                    val vy = tracker?.yVelocity ?: 0f
                    tracker?.recycle()
                    tracker = null
                    if (panel.translationY > panel.height * 0.28f || vy > 1400f) {
                        dismiss()
                    } else {
                        panel.animate().translationY(0f).setDuration(380)
                            .setInterpolator(OvershootInterpolator(1.6f)).start()
                        scrim.animate().alpha(1f).setDuration(200).start()
                    }
                }
            }
            true
        }
    }
}
