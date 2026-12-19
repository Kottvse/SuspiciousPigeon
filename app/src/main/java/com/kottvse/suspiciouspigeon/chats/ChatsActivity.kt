package com.kottvse.suspiciouspigeon.chats

import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.profille.ProfileActivity
import com.kottvse.suspiciouspigeon.settings.SettingsActivity
import com.kottvse.suspiciouspigeon.wall.WallActivity

class ChatsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chats)

        val navWall = findViewById<LinearLayout>(R.id.navWall)
        val navChats = findViewById<LinearLayout>(R.id.navChats)
        val navSettings = findViewById<LinearLayout>(R.id.navSettings)
        val navProfile = findViewById<LinearLayout>(R.id.navProfile)
        navChats.setBackgroundResource(R.drawable.navigation_active_bg)

        navWall.setOnClickListener {
            startActivity(Intent(this, WallActivity::class.java))
            overridePendingTransition(0, 0)
            finish()
        }
        navChats.setOnClickListener {}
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