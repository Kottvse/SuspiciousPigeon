package com.kottvse.suspiciouspigeon

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.kottvse.suspiciouspigeon.settings.demoLogin
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets
import com.kottvse.suspiciouspigeon.wall.WallActivity

// Хост существующего экрана авторизации и перехода к созданию аккаунта.
class MainActivity : com.kottvse.suspiciouspigeon.PigeonActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        // Учитываем системные панели, чтобы форма оставалась видимой на разных устройствах.
        findViewById<android.view.View>(R.id.main).applySystemAndImeInsets()

        // Открываем уже существующую форму регистрации.
        findViewById<Button>(R.id.registerButton).setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }

        // Текущий прототип авторизации ведёт в существующую основную часть приложения.
        val login = findViewById<Button>(R.id.loginButton)
        login.setOnClickListener {
            demoLogin(login, findViewById(R.id.passwordInpupLogin)) {
                startActivity(Intent(this, WallActivity::class.java))
                finish()
            }
        }
    }
}
