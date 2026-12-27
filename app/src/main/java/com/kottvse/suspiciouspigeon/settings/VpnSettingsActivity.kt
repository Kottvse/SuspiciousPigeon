package com.kottvse.suspiciouspigeon.settings

import android.content.Context
import android.net.InetAddresses
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.TextView
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.setPadding
import com.kottvse.suspiciouspigeon.R

/** Демонстрация экрана подключения. Сетевой трафик не изменяется. */
class VpnSettingsActivity : SettingsPageActivity(R.string.menu_vpn) {
    private val prefs by lazy { getSharedPreferences("vpn_demo", MODE_PRIVATE) }
    private var custom = false
    private var connected = false
    private lateinit var status: TextView
    private lateinit var servers: RadioGroup
    private lateinit var editor: LinearLayout
    private lateinit var host: EditText
    private lateinit var port: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        custom = prefs.getBoolean("custom", false)
        connected = prefs.getBoolean("connected", false)
        val state = body.section()
        state.gravity = Gravity.CENTER_HORIZONTAL
        val icon = symbol(R.drawable.ic_menu_vpn).apply {
            setBackgroundResource(R.drawable.bg_circle_surface)
            setPadding(dp(16))
        }
        state.addView(icon, LinearLayout.LayoutParams(dp(68), dp(68)).apply {
            topMargin = dp(20)
            bottomMargin = dp(12)
        })
        status = label("", 19f, R.color.text_primary, true)
        state.addView(status)
        state.note(R.string.pref_vpn_demo).apply {
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(8), dp(20), dp(20))
        }
        servers = body.section(R.string.pref_server).options(
            listOf(getString(R.string.pref_vpn_builtin), getString(R.string.pref_vpn_own)), if (custom) 1 else 0
        ) {
            custom = it == 1
            prefs.edit().putBoolean("custom", custom).apply()
            render()
        }
        editor = body.section()
        host = editor.field(R.id.vpnHost, R.string.pref_host, prefs.getString("host", "").orEmpty(),
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI, 253)
        port = editor.field(R.id.vpnPort, R.string.pref_port, prefs.getString("port", "443").orEmpty(),
            InputType.TYPE_CLASS_NUMBER, 5)
        editor.action(R.string.pref_vpn_save) {
            if (saveServer()) notifyUser(R.string.pref_saved)
        }
        render()
    }

    private fun render() {
        status.text = when {
            !connected -> getString(R.string.pref_vpn_off)
            custom -> getString(R.string.pref_vpn_on) + "\n" + prefs.getString("host", "")
            else -> getString(R.string.pref_vpn_on)
        }
        status.gravity = Gravity.CENTER
        status.setTextColor(getColor(if (connected) R.color.success else R.color.text_primary))
        servers.children.forEach { it.isEnabled = !connected }
        editor.isVisible = custom && !connected
        primaryAction(if (connected) R.string.pref_vpn_disconnect else R.string.pref_vpn_connect) {
            if (!connected && custom && !saveServer()) return@primaryAction
            connected = !connected
            prefs.edit().putBoolean("connected", connected).apply()
            render()
        }
    }

    private fun saveServer(): Boolean {
        val address = host.text.toString().trim()
        val number = port.text.toString()
        if (!SettingsValidation.host(address) && !InetAddresses.isNumericAddress(address)) {
            host.invalid(R.string.pref_bad_host)
            return false
        }
        if (!SettingsValidation.port(number)) {
            port.invalid(R.string.pref_bad_port)
            return false
        }
        prefs.edit().putString("host", address).putString("port", number).apply()
        return true
    }

    companion object {
        fun summary(context: Context): String {
            val prefs = context.getSharedPreferences("vpn_demo", MODE_PRIVATE)
            if (!prefs.getBoolean("connected", false)) return context.getString(R.string.menu_vpn_hint)
            val server = if (prefs.getBoolean("custom", false)) prefs.getString("host", "")
                else context.getString(R.string.pref_vpn_builtin)
            return context.getString(R.string.menu_vpn_active, server)
        }

        fun disconnect(context: Context) {
            context.getSharedPreferences("vpn_demo", MODE_PRIVATE).edit().remove("connected").apply()
        }
    }
}
