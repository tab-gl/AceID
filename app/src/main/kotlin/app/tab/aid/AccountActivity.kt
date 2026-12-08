package app.tab.aid

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class AccountActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AceFonts.init(this)
        setContentView(R.layout.activity_account)

        findViewById<TextView>(R.id.email).text = intent.getStringExtra("email").orEmpty()

        val rows = findViewById<LinearLayout>(R.id.rows)
        val items = listOf(
            R.drawable.ic_ace_user to R.string.row_profile,
            R.drawable.ic_ace_shield to R.string.row_security,
            R.drawable.ic_ace_devices to R.string.row_devices,
            R.drawable.ic_ace_clock to R.string.row_activity
        )
        for ((icon, label) in items) {
            val row = layoutInflater.inflate(R.layout.item_row, rows, false)
            row.findViewById<ImageView>(R.id.icon).setImageResource(icon)
            row.findViewById<TextView>(R.id.label).setText(label)
            Motion.pressable(row, 0.985f)
            rows.addView(row)
        }

        findViewById<Button>(R.id.signOut).setOnClickListener {
            AceModal(this, getString(R.string.modal_signout_title), getString(R.string.modal_signout_body))
                .primary(getString(R.string.action_signout)) {
                    WebAuth.signOut()
                    startActivity(
                        Intent(this, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    )
                    Motion.closeTransition(this)
                }
                .secondary(getString(R.string.action_cancel))
                .show()
        }
        AceFonts.apply(findViewById(android.R.id.content))
        Motion.enter(this)
    }
}
