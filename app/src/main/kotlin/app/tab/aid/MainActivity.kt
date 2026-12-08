package app.tab.aid

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AceFonts.init(this)
        setContentView(R.layout.activity_main)

        val email = findViewById<EditText>(R.id.email)
        val password = findViewById<EditText>(R.id.password)
        val signIn = findViewById<Button>(R.id.signIn)
        status = findViewById(R.id.status)
        Ui.bindReveal(password, findViewById<ImageButton>(R.id.revealPassword))

        signIn.setOnClickListener {
            val error = when {
                email.text.isNullOrBlank() -> getString(R.string.error_email_required)
                password.text.length < 8 -> getString(R.string.error_password_short)
                else -> null
            }
            if (error != null) {
                Ui.notice(status, error, true)
            } else {
                Ui.hideKeyboard(this)
                val who = email.text.toString().trim()
                WebAuth.password(this, who, password.text.toString(), { account(who) }) {
                    Ui.notice(status, it, true)
                }
            }
        }

        social(R.id.github, Provider.GITHUB)
        social(R.id.microsoft, Provider.MICROSOFT)
        social(R.id.discord, Provider.DISCORD)

        findViewById<TextView>(R.id.forgot).setOnClickListener {
            startActivity(Intent(this, ForgotActivity::class.java))
            Motion.open(this)
        }
        findViewById<TextView>(R.id.create).setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
            Motion.open(this)
        }
        AceFonts.apply(findViewById(android.R.id.content))
        Motion.enter(this)
    }

    private fun social(id: Int, provider: Provider) {
        val button = findViewById<Button>(id)
        Motion.pressable(button, 0.98f)
        button.setOnClickListener {
            Ui.hideKeyboard(this)
            WebAuth.social(this, provider, { account(getString(R.string.signed_in_with, provider.label)) }) {
                Ui.notice(status, it, true)
            }
        }
    }

    private fun account(label: String) {
        startActivity(
            Intent(this, AccountActivity::class.java)
                .putExtra("email", label)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        Motion.open(this)
    }
}
