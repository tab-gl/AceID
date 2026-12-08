package app.tab.aid

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView

class ForgotActivity : Activity() {
    override fun finish() {
        super.finish()
        Motion.closeTransition(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AceFonts.init(this)
        setContentView(R.layout.activity_forgot)

        val email = findViewById<EditText>(R.id.email)
        val status = findViewById<TextView>(R.id.status)

        findViewById<Button>(R.id.send).setOnClickListener {
            val value = email.text.toString().trim()
            if (!value.contains("@") || value.length < 5) {
                status.setBackgroundResource(R.drawable.bg_ace_notice_error)
                status.setTextColor(getColor(R.color.ace_danger))
                status.setText(R.string.error_email_invalid)
            } else {
                status.setBackgroundResource(R.drawable.bg_ace_notice_ok)
                status.setTextColor(getColor(R.color.ace_success))
                status.setText(R.string.notice_link_sent)
            }
            status.visibility = View.VISIBLE
        }

        findViewById<TextView>(R.id.back).setOnClickListener { finish() }
        AceFonts.apply(findViewById(android.R.id.content))
        Motion.enter(this)
    }
}
