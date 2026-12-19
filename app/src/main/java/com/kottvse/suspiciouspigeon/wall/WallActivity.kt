package com.kottvse.suspiciouspigeon.wall

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.chats.ChatsActivity
import com.kottvse.suspiciouspigeon.profille.ProfileActivity
import com.kottvse.suspiciouspigeon.settings.SettingsActivity
import android.widget.LinearLayout

class WallActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_wall)

        val navWall = findViewById<LinearLayout>(R.id.navWall)
        val navChats = findViewById<LinearLayout>(R.id.navChats)
        val navSettings = findViewById<LinearLayout>(R.id.navSettings)
        val navProfile = findViewById<LinearLayout>(R.id.navProfile)
        navWall.setBackgroundResource(R.drawable.navigation_active_bg)

        navWall.setOnClickListener {}
        navChats.setOnClickListener {
            startActivity(Intent(this, ChatsActivity::class.java))
            overridePendingTransition(0, 0)
            finish()
        }
        navSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
            overridePendingTransition(0, 0)
            finish()
        }
        navProfile.setOnClickListener {
            startActivity(Intent(this, ProfileActivity::class.java))
            overridePendingTransition(0, 0)
            finish()
        }
    }
}