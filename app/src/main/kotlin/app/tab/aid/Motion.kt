package app.tab.aid

import android.animation.ObjectAnimator
import android.app.Activity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.widget.LinearLayout

/**
 * Motion language for Ace ID: ease-out entrances (slow in, slow out), staggered reveals,
 * anticipation + follow-through on press, interruptible animations, short durations for
 * frequent actions and longer ones for first impressions.
 */
object Motion {
    val easeOut = PathInterpolator(0.16f, 1f, 0.3f, 1f)
    val easeIn = PathInterpolator(0.5f, 0f, 0.9f, 0.4f)
    val easeInOut = PathInterpolator(0.65f, 0f, 0.35f, 1f)

    fun dp(view: View, value: Float): Float = value * view.resources.displayMetrics.density

    fun stagger(views: List<View>, rise: Float = 22f) {
        if (views.isEmpty()) return
        val step = (520L / views.size).coerceIn(24L, 60L)
        views.forEachIndexed { i, v ->
            v.animate().cancel()
            v.alpha = 0f
            v.translationY = dp(v, rise)
            v.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(60L + step * i)
                .setDuration(460)
                .setInterpolator(easeOut)
                .start()
        }
    }

    /** Fades the card in while its children rise in sequence. */
    fun enter(activity: Activity) {
        var v: View = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        while (v is ViewGroup && v.childCount == 1) v = v.getChildAt(0)
        val items = mutableListOf<View>()
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                val c = v.getChildAt(i)
                if (c is LinearLayout && c.background != null && c.childCount > 1) {
                    c.alpha = 0f
                    c.animate().alpha(1f).setStartDelay(80).setDuration(380).setInterpolator(easeOut).start()
                    for (j in 0 until c.childCount) items.add(c.getChildAt(j))
                } else {
                    items.add(c)
                }
            }
        }
        stagger(items.filter { it.visibility == View.VISIBLE })
    }

    /** Anticipation on press, follow-through (small overshoot) on release. */
    fun pressable(view: View, depth: Float = 0.97f) {
        view.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN ->
                    v.animate().scaleX(depth).scaleY(depth).setDuration(90).setInterpolator(easeOut).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    v.animate().scaleX(1f).scaleY(1f).setDuration(300).setInterpolator(OvershootInterpolator(3f)).start()
            }
            false
        }
    }

    fun reveal(view: View) {
        view.animate().cancel()
        view.alpha = 0f
        view.translationY = -dp(view, 8f)
        view.visibility = View.VISIBLE
        view.animate().alpha(1f).translationY(0f).setDuration(260).setInterpolator(easeOut).start()
    }

    fun shake(view: View) {
        val d = dp(view, 1f)
        ObjectAnimator.ofFloat(view, View.TRANSLATION_X, 0f, -10 * d, 9 * d, -6 * d, 4 * d, -2 * d, 0f)
            .setDuration(420)
            .apply { interpolator = easeOut }
            .start()
    }

    fun open(activity: Activity) {
        @Suppress("DEPRECATION")
        activity.overridePendingTransition(R.anim.screen_in, R.anim.screen_hold)
    }

    fun closeTransition(activity: Activity) {
        @Suppress("DEPRECATION")
        activity.overridePendingTransition(R.anim.screen_back_in, R.anim.screen_back_out)
    }
}
