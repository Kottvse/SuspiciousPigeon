package com.kottvse.suspiciouspigeon.settings

import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import com.kottvse.suspiciouspigeon.SuspiciousPigeonApplication
import com.kottvse.suspiciouspigeon.MainActivity
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.chats.ChatsActivity
import com.kottvse.suspiciouspigeon.profille.ProfileActivity
import com.kottvse.suspiciouspigeon.wall.WallActivity

// Настройки сгруппированы по темам и используют локальное демонстрационное состояние.
class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_settings)
        // Insets держат верхний контент ниже выреза камеры и системной строки состояния.
        findViewById<android.view.View>(R.id.main).applySystemAndImeInsets()
        setupBottomNavigation()
        setupSwitches()
        setupActions()
    }

    override fun onResume() {
        super.onResume()
        val preferences = getSharedPreferences("profile", MODE_PRIVATE)
        val name = preferences.getString("name", "Александр Воронов") ?: "Александр Воронов"
        val tag = preferences.getString("tag", "@voronov") ?: "@voronov"
        findViewById<TextView>(R.id.settingsAccountName).text = name
        findViewById<TextView>(R.id.settingsAccountTag).text = tag
        findViewById<TextView>(R.id.settingsAccountAvatar).text = name
            .split(" ").filter { it.isNotBlank() }.take(2)
            .mapNotNull { it.firstOrNull()?.uppercaseChar()?.toString() }
            .joinToString("").ifEmpty { "Я" }
    }

    // Нижняя навигация открывает только уже существующие основные экраны.
    private fun setupBottomNavigation() {
        val destinations = listOf(
            R.id.navWall to WallActivity::class.java,
            R.id.navChats to ChatsActivity::class.java,
            R.id.navSettings to SettingsActivity::class.java,
            R.id.navProfile to ProfileActivity::class.java
        )
        destinations.forEach { (id, destination) ->
            val item = findViewById<LinearLayout>(id)
            item.isSelected = id == R.id.navSettings
            item.setOnClickListener {
                if (id != R.id.navSettings) {
                    startActivity(Intent(this, destination))
                    overridePendingTransition(0, 0)
                    finish()
                }
            }
        }
    }

    // Переключатели показывают настройки, которые позднее будут храниться в профиле.
    private fun setupSwitches() {
        findViewById<SwitchCompat>(R.id.switchNotifications).setOnCheckedChangeListener { _, enabled ->
            toast(if (enabled) "Уведомления включены" else "Уведомления выключены")
        }
        findViewById<SwitchCompat>(R.id.switchMessagePreview).setOnCheckedChangeListener { _, enabled ->
            toast(if (enabled) "Предпросмотр сообщений включён" else "Предпросмотр сообщений скрыт")
        }
        // Состояние переключателя синхронизируется с сохранённой темой приложения.
        findViewById<SwitchCompat>(R.id.switchDarkTheme).apply {
            isChecked = SuspiciousPigeonApplication.isDarkTheme(this@SettingsActivity)
            setOnCheckedChangeListener { _, enabled ->
                SuspiciousPigeonApplication.setDarkTheme(this@SettingsActivity, enabled)
            }
        }
    }

    // Пункты открывают демонстрационные окна без создания дополнительных Activity.
    private fun setupActions() {
        findViewById<LinearLayout>(R.id.settingsAccount).setOnClickListener {
            startActivity(Intent(this, ProfileActivity::class.java))
        }
        findViewById<TextView>(R.id.settingPrivacy).setOnClickListener {
            showInfo("Приватность", "Кто видит номер телефона, день рождения и статус — настройки профиля и общения.")
        }
        findViewById<TextView>(R.id.settingSecurity).setOnClickListener {
            showInfo("Безопасность аккаунта", "Пароль установлен. Дополнительная защита и активные сеансы появятся позже.")
        }
        findViewById<TextView>(R.id.settingBlocked).setOnClickListener {
            showInfo("Заблокированные пользователи", "Здесь будут отображаться заблокированные контакты.")
        }
        findViewById<TextView>(R.id.settingStorage).setOnClickListener {
            showInfo("Данные и память", "Кэш: 24 МБ\nМедиафайлы: 86 МБ\nОчистка данных пока недоступна.")
        }
        findViewById<TextView>(R.id.settingLanguage).apply {
            val currentLanguage = SuspiciousPigeonApplication.getLanguage(this@SettingsActivity)
            text = getString(
                R.string.settings_language,
                getString(if (currentLanguage == "en") R.string.language_english else R.string.language_russian)
            )
            setOnClickListener {
            AlertDialog.Builder(this@SettingsActivity)
                .setTitle(R.string.language_dialog_title)
                .setSingleChoiceItems(
                    arrayOf(getString(R.string.language_russian), getString(R.string.language_english)),
                    if (currentLanguage == "en") 1 else 0
                ) { dialog, index ->
                    val language = if (index == 1) "en" else "ru"
                    SuspiciousPigeonApplication.setLanguage(this@SettingsActivity, language)
                    toast(getString(if (index == 1) R.string.language_selected_en else R.string.language_selected_ru))
                    dialog.dismiss()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
            }
        }
        findViewById<TextView>(R.id.settingHelp).setOnClickListener {
            showInfo("Помощь", "Опишите вопрос команде поддержки. В прототипе отправка обращения не подключена.")
        }
        findViewById<TextView>(R.id.settingAbout).setOnClickListener {
            showInfo("Suspicious Pigeon", "Версия 2.0 · локальные переписки, голосовые сообщения и вложения.")
        }
        findViewById<android.widget.Button>(R.id.settingsLogout).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Выйти из аккаунта?")
                .setMessage("В демо-режиме это вернёт на экран авторизации.")
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Выйти") { _, _ ->
                    startActivity(Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    })
                    finish()
                }
                .show()
        }
    }

    private fun showInfo(title: String, message: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("Понятно", null)
            .show()
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
