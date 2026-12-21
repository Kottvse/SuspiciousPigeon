package com.kottvse.suspiciouspigeon.settings

import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.chats.ChatsActivity
import com.kottvse.suspiciouspigeon.profille.ProfileActivity
import com.kottvse.suspiciouspigeon.settings.SettingsActivity
import com.kottvse.suspiciouspigeon.wall.WallActivity

// Базовая навигация существующего раздела приложения.
class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        // Пункты ведут только между уже существующими основными экранами.
        val destinations = listOf(
            R.id.navWall to WallActivity::class.java,
            R.id.navChats to ChatsActivity::class.java,
            R.id.navSettings to SettingsActivity::class.java,
            R.id.navProfile to ProfileActivity::class.java
        )
        val selectedId = R.id.navSettings

        // Подсвечиваем активный раздел и игнорируем повторное нажатие на него.
        destinations.forEach { (viewId, destination) ->
            val item = findViewById<LinearLayout>(viewId)
            item.isSelected = viewId == selectedId
            item.setOnClickListener {
                if (viewId != selectedId) {
                    // Без анимации нижняя навигация воспринимается как переключение соседних вкладок.
                    startActivity(Intent(this, destination))
                    overridePendingTransition(0, 0)
                    finish()
                }
            }
        }
    }
}
