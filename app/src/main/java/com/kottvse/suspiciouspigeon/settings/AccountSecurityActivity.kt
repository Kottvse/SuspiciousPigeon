package com.kottvse.suspiciouspigeon.settings

import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.util.Patterns
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.google.android.material.switchmaterial.SwitchMaterial
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.chats.demoContacts
import com.kottvse.suspiciouspigeon.ui.ProfilePageDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AccountSecurityActivity : SettingsPageActivity(R.string.menu_security) {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        body.note(R.string.pref_demo_security)
        passwordForm()
        emailAndVerification()
        body.section(R.string.pref_sessions).row(getString(R.string.pref_devices),
            Build.MODEL, R.drawable.ic_menu_device) { showDevices() }
        val privacy = body.section(R.string.pref_privacy)
        lateinit var count: TextView
        count = privacy.row(getString(R.string.pref_blocked), blockedUsers().size.toString(), R.drawable.ic_menu_blocked) {
            showBlocked { count.text = blockedUsers().size.toString() }
        }
        privacy.divider()
        privacy.toggle(R.string.pref_private, securityPrefs.getBoolean("private", false), R.string.pref_private_hint) {
            securityPrefs.edit().putBoolean("private", it).apply()
        }
    }

    private fun passwordForm() {
        val card = body.section(R.string.pref_password)
        val demo = card.note(R.string.pref_password_demo)
        demo.isVisible = !securityPrefs.contains("password_verifier")
        val type = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        val current = card.field(R.id.passwordCurrent, R.string.pref_password_current, type = type, limit = 256)
        val next = card.field(R.id.passwordNew, R.string.pref_password_new, type = type, limit = 256)
        val repeated = card.field(R.id.passwordConfirmation, R.string.pref_password_repeat, type = type, limit = 256)
        lateinit var change: View
        change = card.action(R.string.pref_password_change) {
            val old = current.text.toString()
            val value = next.text.toString()
            when {
                old.isEmpty() -> current.invalid(R.string.pref_password_wrong)
                value.length < 6 || value.isBlank() -> next.invalid(R.string.pref_password_short)
                value == old -> next.invalid(R.string.pref_password_same)
                value != repeated.text.toString() -> repeated.invalid(R.string.pref_password_mismatch)
                else -> {
                    change.isEnabled = false
                    val verifier = securityPrefs.getString("password_verifier", null)
                    lifecycleScope.launch {
                        val updated = withContext(Dispatchers.Default) {
                            if (DemoPassword.matches(old, verifier)) DemoPassword.create(value) else null
                        }
                        change.isEnabled = true
                        if (updated == null) {
                            current.invalid(R.string.pref_password_wrong)
                        } else {
                            securityPrefs.edit().putString("password_verifier", updated).apply()
                            listOf(current, next, repeated).forEach { it.text.clear() }
                            demo.isVisible = false
                            notifyUser(R.string.pref_password_changed)
                        }
                    }
                }
            }
        }
    }

    private fun emailAndVerification() {
        val mail = body.section(R.string.pref_mail)
        val email = mail.field(R.id.securityEmail, R.string.pref_email,
            securityPrefs.getString("email", "").orEmpty(),
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, 254)
        mail.action(R.string.pref_mail_save) {
            val value = email.text.toString().trim()
            if (!Patterns.EMAIL_ADDRESS.matcher(value).matches()) email.invalid(R.string.pref_mail_error)
            else {
                securityPrefs.edit().putString("email", value).apply()
                notifyUser(R.string.pref_mail_saved)
            }
        }

        val verification = body.section(R.string.pref_verification)
        lateinit var emailCode: SwitchMaterial
        emailCode = verification.toggle(R.string.pref_email_code,
            securityPrefs.getBoolean("email_code", false), R.string.pref_email_code_hint) { enabled ->
            if (enabled && securityPrefs.getString("email", null).isNullOrBlank()) {
                emailCode.isChecked = false
                email.invalid(R.string.pref_mail_first)
            } else securityPrefs.edit().putBoolean("email_code", enabled).apply()
        }
        verification.divider()
        val auth = column()
        verification.addView(auth)
        renderAuthenticator(auth)
    }

    private fun renderAuthenticator(card: LinearLayout) {
        card.removeAllViews()
        if (securityPrefs.getBoolean("auth_linked", false)) {
            card.toggle(R.string.pref_authenticator, securityPrefs.getBoolean("auth_enabled", false), R.string.pref_auth_hint) {
                securityPrefs.edit().putBoolean("auth_enabled", it).apply()
            }
            card.action(R.string.pref_unlink, danger = true) {
                confirm(getString(R.string.pref_unlink_title), R.string.pref_unlink, R.string.pref_unlink_message) {
                    securityPrefs.edit().remove("auth_linked").remove("auth_enabled").apply()
                    renderAuthenticator(card)
                }
            }
        } else {
            card.row(getString(R.string.pref_authenticator), getString(R.string.pref_auth_hint))
            card.action(R.string.pref_link) {
                promptDemoCode(R.string.pref_link_title) {
                    securityPrefs.edit().putBoolean("auth_linked", true).putBoolean("auth_enabled", true).apply()
                    renderAuthenticator(card)
                }
            }
        }
    }

    private fun listPage(title: Int): LinearLayout {
        val content = column()
        content.setPadding(dp(16), 0, dp(16), dp(24))
        ProfilePageDialog(this, getString(title)).showContent(ScrollView(this).apply { addView(content) })
        return content
    }

    private fun showDevices() {
        val page = listPage(R.string.pref_devices)
        val sessions = mapOf("PC" to R.string.pref_device_1, "Pixel 7" to R.string.pref_device_2)
        fun render() {
            page.removeAllViews()
            page.section(R.string.pref_this_device).row(Build.MODEL, "Android ${Build.VERSION.RELEASE}", R.drawable.ic_menu_device)
            val active = sessions.filterKeys { securityPrefs.getBoolean("session_$it", true) }
            if (active.isEmpty()) {
                page.note(R.string.pref_only_session)
                return
            }
            val others = page.section(R.string.pref_other_devices)
            active.entries.forEachIndexed { index, (model, label) ->
                if (index > 0) others.divider()
                others.row(model, getString(label)) {
                    confirm(getString(R.string.pref_end_session, model), R.string.pref_end) {
                        securityPrefs.edit().putBoolean("session_$model", false).apply()
                        render()
                    }
                }
            }
            page.action(R.string.pref_end_all, danger = true) {
                confirm(getString(R.string.pref_end_all_message), R.string.pref_end) {
                    val editor = securityPrefs.edit()
                    active.keys.forEach { editor.putBoolean("session_$it", false) }
                    editor.apply()
                    render()
                }
            }
        }
        render()
    }

    private fun showBlocked(onUpdate: () -> Unit) {
        val page = listPage(R.string.pref_blocked)
        fun render() {
            page.removeAllViews()
            val blocked = blockedUsers()
            val contacts = demoContacts.filterNot { it in blocked }.toTypedArray()
            if (contacts.isNotEmpty()) page.section().row(getString(R.string.pref_block), icon = R.drawable.ic_action_add) {
                AlertDialog.Builder(this).setTitle(R.string.pref_block)
                    .setItems(contacts) { _, i ->
                        confirmBlockChange(contacts[i]) { render() }
                    }.setNegativeButton(R.string.pref_cancel, null).show()
            }
            if (blocked.isEmpty()) page.note(R.string.pref_blocked_empty)
            else {
                val list = page.section()
                blocked.sorted().forEachIndexed { index, name ->
                    if (index > 0) list.divider(66)
                    list.row(name, getString(R.string.pref_unblock), R.drawable.ic_nav_profile) {
                        confirmBlockChange(name) { render() }
                    }
                }
            }
            onUpdate()
        }
        render()
    }
}
