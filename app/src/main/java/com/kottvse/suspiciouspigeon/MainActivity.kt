package com.kottvse.suspiciouspigeon

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.kottvse.suspiciouspigeon.wall.WallActivity

// Хост существующего экрана авторизации и перехода к созданию аккаунта.
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        // Учитываем системные панели, чтобы форма оставалась видимой на разных устройствах.
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        // Открываем уже существующую форму регистрации.
        findViewById<Button>(R.id.registerButton).setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }

        // Текущий прототип авторизации ведёт в существующую основную часть приложения.
        findViewById<Button>(R.id.loginButton).setOnClickListener {
            startActivity(Intent(this, WallActivity::class.java))
        }
    }
}

