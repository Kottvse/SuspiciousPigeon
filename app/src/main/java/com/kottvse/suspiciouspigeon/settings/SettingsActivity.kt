package com.kottvse.suspiciouspigeon.settings

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.chats.ChatConversationActivity
import com.kottvse.suspiciouspigeon.chats.ChatsActivity
import com.kottvse.suspiciouspigeon.profille.EditProfileActivity
import com.kottvse.suspiciouspigeon.profille.ProfileActivity
import com.kottvse.suspiciouspigeon.profille.bindAvatar
import com.kottvse.suspiciouspigeon.profille.profilePrefs
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets
import com.kottvse.suspiciouspigeon.wall.WallActivity

class SettingsActivity : com.kottvse.suspiciouspigeon.PigeonActivity() {
    private lateinit var vpnStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_settings)
        findViewById<View>(R.id.main).applySystemAndImeInsets()
        setupBottomNavigation()
        listOf(R.id.settingsAccount, R.id.menuActions, R.id.menuHelpActions).forEach {
            findViewById<View>(it).clipToOutline = true
        }
        findViewById<View>(R.id.settingsAccount).setOnClickListener {
            startActivity(Intent(this, ProfileActivity::class.java))
        }

        with(findViewById<LinearLayout>(R.id.menuActions)) {
            row(getString(R.string.menu_edit), getString(R.string.menu_edit_hint), R.drawable.ic_nav_profile) {
                startActivity(Intent(context, EditProfileActivity::class.java))
            }
            divider(66)
            row(getString(R.string.menu_security), getString(R.string.menu_security_hint), R.drawable.ic_menu_security) {
                startActivity(Intent(context, AccountSecurityActivity::class.java))
            }
            divider(66)
            row(getString(R.string.menu_app), getString(R.string.menu_app_hint), R.drawable.ic_action_settings) {
                startActivity(Intent(context, AppSettingsActivity::class.java))
            }
            divider(66)
            vpnStatus = row(getString(R.string.menu_vpn), getString(R.string.menu_vpn_hint), R.drawable.ic_menu_vpn) {
                startActivity(Intent(context, VpnSettingsActivity::class.java))
            }
        }
        with(findViewById<LinearLayout>(R.id.menuHelpActions)) {
            row(getString(R.string.menu_support), getString(R.string.menu_support_hint), R.drawable.ic_menu_support) {
                startActivity(Intent(context, ChatConversationActivity::class.java).apply {
                    putExtra(ChatConversationActivity.EXTRA_SUPPORT, true)
                    putExtra(ChatConversationActivity.EXTRA_TITLE, getString(R.string.menu_support_name))
                    putExtra(ChatConversationActivity.EXTRA_AVATAR, "ДМ")
                })
            }
            divider(66)
            row(getString(R.string.menu_feedback), getString(R.string.menu_feedback_hint), R.drawable.ic_menu_feedback) {
                startActivity(Intent(context, FeedbackActivity::class.java))
            }
        }
        findViewById<View>(R.id.settingsLogout).setOnClickListener {
            confirm(getString(R.string.menu_logout_title), R.string.menu_logout_yes, R.string.menu_logout_message) {
                VpnSettingsActivity.disconnect(this)
                returnToLogin()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val name = profilePrefs.getString("name", "Александр Воронов").orEmpty()
        findViewById<TextView>(R.id.menuAccountName).text = name
        findViewById<TextView>(R.id.menuAccountId).text = getString(R.string.menu_id, "1826017357")
        findViewById<TextView>(R.id.menuAvatar).bindAvatar(this, name)
        vpnStatus.text = VpnSettingsActivity.summary(this)
    }

    private fun setupBottomNavigation() {
        val destinations = listOf(
            R.id.navWall to WallActivity::class.java,
            R.id.navChats to ChatsActivity::class.java,
            R.id.navProfile to ProfileActivity::class.java,
            R.id.navMenu to SettingsActivity::class.java
        )
        destinations.forEach { (id, destination) ->
            val item = findViewById<LinearLayout>(id)
            item.isSelected = id == R.id.navMenu
            item.setOnClickListener {
                if (id != R.id.navMenu) {
                    startActivity(Intent(this, destination))
                    overridePendingTransition(0, 0)
                    finish()
                }
            }
        }
    }
}
