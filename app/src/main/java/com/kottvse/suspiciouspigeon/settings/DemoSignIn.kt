package com.kottvse.suspiciouspigeon.settings

import android.content.Context
import android.text.InputFilter
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.kottvse.suspiciouspigeon.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

// Локальная демонстрация входа. Как и в регистрации, код не отправляется за пределы приложения.
private const val TEST_CODE = "123456"

internal fun Context.promptDemoCode(title: Int, onSuccess: () -> Unit) {
    val code = EditText(this).apply {
        inputType = InputType.TYPE_CLASS_NUMBER
        filters = arrayOf(InputFilter.LengthFilter(6))
        hint = context.getString(R.string.pref_code)
        isSaveEnabled = false
    }
    val wrapper = column().apply {
        setPadding(dp(24), dp(6), dp(24), 0)
        addView(code)
    }
    val dialog = AlertDialog.Builder(this).setTitle(title).setMessage(R.string.pref_verify_hint)
        .setView(wrapper).setNegativeButton(R.string.pref_cancel, null)
        .setPositiveButton(R.string.pref_next, null).show()
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
        if (code.text.toString() == TEST_CODE) {
            dialog.dismiss()
            onSuccess()
        } else code.error = getString(R.string.pref_code_error)
    }
}

internal fun AppCompatActivity.demoLogin(button: Button, password: EditText, onSuccess: () -> Unit) {
    fun checkAuthenticator() {
        if (securityPrefs.getBoolean("auth_enabled", false)) promptDemoCode(R.string.pref_authenticator, onSuccess)
        else onSuccess()
    }
    fun checkEmail() {
        if (securityPrefs.getBoolean("email_code", false)) promptDemoCode(R.string.pref_email_code, ::checkAuthenticator)
        else checkAuthenticator()
    }
    // До смены пароля сохраняется привычный вход в прототип без заполнения формы.
    val verifier = securityPrefs.getString("password_verifier", null)
    if (verifier == null) return checkEmail()
    button.isEnabled = false
    val value = password.text.toString()
    lifecycleScope.launch {
        val valid = withContext(Dispatchers.Default) { DemoPassword.matches(value, verifier) }
        button.isEnabled = true
        if (valid) checkEmail() else {
            password.requestFocus()
            password.error = getString(R.string.pref_password_wrong)
        }
    }
}

internal object DemoPassword {
    private fun derive(value: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(value.toCharArray(), salt, 120_000, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun create(value: String): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return Base64.getEncoder().encodeToString(salt + derive(value, salt))
    }

    fun matches(value: String, verifier: String?): Boolean {
        if (verifier == null) return value == TEST_CODE
        val bytes = Base64.getDecoder().decode(verifier)
        return MessageDigest.isEqual(bytes.copyOfRange(16, bytes.size), derive(value, bytes.copyOf(16)))
    }
}
