package app.tab.aid

import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.Interpolator
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject

enum class Provider(val id: String, val label: String) {
    GITHUB("github", "GitHub"),
    MICROSOFT("microsoft", "Microsoft"),
    DISCORD("discord", "Discord")
}

/**
 * Runs the real Ace ID web sign-in inside a sheet so sessions, MFA, passkeys, approvals and the
 * social OAuth callbacks behave exactly like the web app. Success is the account page (/me).
 */
object WebAuth {
    private const val HOST = "identity.ace-base.cc"
    private const val BASE = "https://$HOST"

    fun social(activity: Activity, provider: Provider, onSuccess: () -> Unit, onError: (String) -> Unit) {
        run(
            activity = activity,
            title = activity.getString(R.string.social_title, provider.label),
            veilText = activity.getString(R.string.opening_provider, provider.label),
            url = "$BASE/auth/${provider.id}",
            provider = provider,
            email = null,
            password = null,
            onSuccess = onSuccess,
            onError = onError
        )
    }

    fun password(
        activity: Activity,
        email: String,
        password: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        run(
            activity = activity,
            title = activity.getString(R.string.password_title),
            veilText = activity.getString(R.string.signing_in),
            url = "$BASE/login",
            provider = null,
            email = email,
            password = password,
            onSuccess = onSuccess,
            onError = onError
        )
    }

    fun signOut() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
    }

    private fun message(activity: Activity, provider: Provider, code: String): String = when {
        code == "denied" -> activity.getString(R.string.err_social_cancelled, provider.label)
        code.endsWith("unverified_account") -> activity.getString(R.string.err_social_unverified, provider.label)
        code.endsWith("timeout") -> activity.getString(R.string.err_social_timeout, provider.label)
        code.endsWith("configuration") -> activity.getString(R.string.err_social_config, provider.label)
        else -> activity.getString(R.string.err_social_generic, provider.label)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun run(
        activity: Activity,
        title: String,
        veilText: String,
        url: String,
        provider: Provider?,
        email: String?,
        password: String?,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val density = activity.resources.displayMetrics.density
        val sheet = AceSheet(activity, title)
        val frame = FrameLayout(activity)
        val web = WebView(activity)
        var pendingPassword = password
        var submitted = false
        var finished = false

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportMultipleWindows(false)
            @Suppress("DEPRECATION")
            saveFormData = false
        }
        CookieManager.getInstance().setAcceptCookie(true)

        val bar = View(activity).apply {
            setBackgroundColor(activity.getColor(R.color.ace_fg))
            pivotX = 0f
            scaleX = 0f
        }

        // Veil: hides the web page while we sign in / hop to the provider, with a stepped pixel loader.
        val veil = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(activity.getColor(R.color.ace_surface))
            isClickable = true
        }
        val loader = ImageView(activity).apply {
            setImageResource(R.drawable.ic_ace_loading)
            setColorFilter(activity.getColor(R.color.ace_fg))
        }
        veil.addView(loader, LinearLayout.LayoutParams((32 * density).toInt(), (32 * density).toInt()))
        veil.addView(
            TextView(activity).apply {
                text = veilText
                setTextColor(activity.getColor(R.color.ace_muted))
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(0, (14 * density).toInt(), 0, 0)
            }
        )
        val spin = ObjectAnimator.ofFloat(loader, View.ROTATION, 0f, 360f).apply {
            duration = 900
            repeatCount = ObjectAnimator.INFINITE
            interpolator = Interpolator { (it * 8).toInt() / 8f }
            start()
        }

        fun reveal() {
            if (veil.visibility != View.VISIBLE) return
            veil.animate().alpha(0f).setDuration(220).withEndAction {
                veil.visibility = View.GONE
                spin.cancel()
            }.start()
        }

        fun finish(block: () -> Unit) {
            if (finished) return
            finished = true
            sheet.dismiss(block)
        }

        fun inspect(raw: String?) {
            if (finished || raw == null) return
            val uri = Uri.parse(raw)
            if (uri.host != HOST) return
            val path = uri.path.orEmpty()
            val err = provider?.let { uri.getQueryParameter(it.id + "_error") }
            if (provider != null && path == "/login" && err != null) {
                finish { onError(message(activity, provider, err)) }
            } else if (path == "/me" || (path.startsWith("/me/") && !path.startsWith("/me/id-binds"))) {
                finish { onSuccess() }
            }
        }

        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                request.url.scheme != "https"

            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                inspect(url)
            }

            override fun onPageFinished(view: WebView, url: String?) {
                inspect(url)
                if (finished) return
                val uri = Uri.parse(url ?: return)
                val onLogin = uri.host == HOST && uri.path == "/login"
                if (email != null && !submitted && onLogin) {
                    submitted = true
                    val pw = pendingPassword.orEmpty()
                    pendingPassword = null
                    val js = "(function(){var e=document.getElementById('email'),p=document.getElementById('password');" +
                        "if(!e||!p)return 'nofield';e.value=" + JSONObject.quote(email) + ";p.value=" +
                        JSONObject.quote(pw) + ";var f=e.form;if(f.requestSubmit){f.requestSubmit();}else{f.submit();}" +
                        "return 'ok';})()"
                    view.evaluateJavascript(js) { result -> if (result?.contains("nofield") == true) reveal() }
                } else {
                    reveal()
                }
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) finish { onError(activity.getString(R.string.err_network)) }
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                bar.animate().cancel()
                bar.alpha = 1f
                bar.animate().scaleX(newProgress / 100f).setDuration(180).setInterpolator(Motion.easeOut)
                    .withEndAction { if (newProgress >= 100) bar.animate().alpha(0f).setDuration(240).start() }
                    .start()
            }
        }

        frame.addView(web, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        frame.addView(veil, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        frame.addView(bar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (3 * density).toInt(), Gravity.TOP))

        sheet.setContent(frame, (activity.resources.displayMetrics.heightPixels * 0.76f).toInt())
        sheet.onBack = {
            if (web.canGoBack() && veil.visibility != View.VISIBLE) {
                web.goBack()
                true
            } else {
                false
            }
        }
        sheet.onClosed = {
            spin.cancel()
            web.stopLoading()
            frame.removeAllViews()
            web.destroy()
        }
        sheet.show()
        web.loadUrl(url)
    }
}
