package app.tab.aid

import android.app.Activity
import android.os.Bundle
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val email = findViewById<EditText>(R.id.email)
        val password = findViewById<EditText>(R.id.password)
        val reveal = findViewById<ImageButton>(R.id.revealPassword)
        val status = findViewById<TextView>(R.id.status)
        val signIn = findViewById<Button>(R.id.signIn)

        var shown = false
        reveal.setOnClickListener {
            shown = !shown
            password.transformationMethod = if (shown) {
                HideReturnsTransformationMethod.getInstance()
            } else {
                PasswordTransformationMethod.getInstance()
            }
            password.setSelection(password.text.length)
            reveal.alpha = if (shown) 1f else 0.6f
        }

        signIn.setOnClickListener {
            val message = when {
                email.text.isNullOrBlank() -> getString(R.string.error_email_required)
                password.text.length < 8 -> getString(R.string.error_password_short)
                else -> null
            }
            if (message == null) {
                status.visibility = View.GONE
            } else {
                status.text = message
                status.visibility = View.VISIBLE
            }
        }
    }
}
