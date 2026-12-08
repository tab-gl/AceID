package app.tab.aid

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import java.util.Calendar
import java.util.Locale

class RegisterActivity : Activity() {
    private var birthDateValue: String? = null
    private var genderIndex = -1
    private lateinit var status: TextView

    override fun finish() {
        super.finish()
        Motion.closeTransition(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AceFonts.init(this)
        setContentView(R.layout.activity_register)

        val birthDate = findViewById<EditText>(R.id.birthDate)
        val displayName = findViewById<EditText>(R.id.displayName)
        val username = findViewById<EditText>(R.id.username)
        val email = findViewById<EditText>(R.id.email)
        val gender = findViewById<EditText>(R.id.gender)
        val password = findViewById<EditText>(R.id.password)
        val confirm = findViewById<EditText>(R.id.confirmPassword)
        status = findViewById(R.id.status)

        Ui.bindReveal(password, findViewById<ImageButton>(R.id.revealPassword))
        Ui.bindReveal(confirm, findViewById<ImageButton>(R.id.revealConfirm))

        val genders = listOf(
            getString(R.string.gender_female),
            getString(R.string.gender_male),
            getString(R.string.gender_non_binary),
            getString(R.string.gender_other),
            getString(R.string.gender_prefer_not)
        )
        gender.setOnClickListener {
            Ui.hideKeyboard(this)
            Pickers.choose(this, getString(R.string.label_gender), genders, genderIndex) {
                genderIndex = it
                gender.setText(genders[it])
            }
        }
        birthDate.setOnClickListener {
            Ui.hideKeyboard(this)
            val start = Calendar.getInstance().apply { add(Calendar.YEAR, -18) }
            Pickers.date(this, getString(R.string.label_birth_date), start) { y, m, d ->
                birthDateValue = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                birthDate.setText(birthDateValue)
            }
        }

        val create = findViewById<Button>(R.id.create)
        create.setOnClickListener {
            val usernameOk = Regex("^[A-Za-z0-9_.]{3,20}$").matches(username.text.toString())
            val error = when {
                birthDateValue == null -> getString(R.string.error_birth_date)
                displayName.text.isNullOrBlank() -> getString(R.string.error_display_name)
                !usernameOk -> getString(R.string.error_username)
                !Patterns.EMAIL_ADDRESS.matcher(email.text.toString().trim()).matches() ->
                    getString(R.string.error_email_invalid)
                genderIndex < 0 -> getString(R.string.error_gender)
                password.text.length < 8 -> getString(R.string.error_password_short)
                password.text.toString() != confirm.text.toString() ->
                    getString(R.string.error_password_mismatch)
                else -> null
            }
            if (error != null) {
                Ui.notice(status, error, true)
            } else {
                Ui.notice(status, getString(R.string.notice_register_web), false)
            }
        }

        social(R.id.github, Provider.GITHUB)
        social(R.id.microsoft, Provider.MICROSOFT)
        social(R.id.discord, Provider.DISCORD)
        findViewById<TextView>(R.id.back).setOnClickListener { finish() }
        AceFonts.apply(findViewById(android.R.id.content))
        Motion.enter(this)
    }

    private fun social(id: Int, provider: Provider) {
        val button = findViewById<Button>(id)
        Motion.pressable(button, 0.98f)
        button.setOnClickListener {
            Ui.hideKeyboard(this)
            WebAuth.social(this, provider, {
                startActivity(
                    Intent(this, AccountActivity::class.java)
                        .putExtra("email", getString(R.string.signed_in_with, provider.label))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                )
                Motion.open(this)
            }) { Ui.notice(status, it, true) }
        }
    }
}
