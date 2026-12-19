package com.kottvse.suspiciouspigeon.settings

import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.chats.ChatsActivity
import com.kottvse.suspiciouspigeon.profille.ProfileActivity
import com.kottvse.suspiciouspigeon.wall.WallActivity

class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        val navWall = findViewById<LinearLayout>(R.id.navWall)
        val navChats = findViewById<LinearLayout>(R.id.navChats)
        val navSettings = findViewById<LinearLayout>(R.id.navSettings)
        val navProfile = findViewById<LinearLayout>(R.id.navProfile)
        navSettings.setBackgroundResource(R.drawable.navigation_active_bg)

        navWall.setOnClickListener {
            startActivity(Intent(this, WallActivity::class.java))
            overridePendingTransition(0, 0)
            finish()
        }
        navChats.setOnClickListener {
            startActivity(Intent(this, ChatsActivity::class.java))
            overridePendingTransition(0, 0)
            finish()
        }
        navSettings.setOnClickListener {}
        navProfile.setOnClickListener {
            startActivity(Intent(this, ProfileActivity::class.java))
            overridePendingTransition(0, 0)
            finish()
        }
    }
}