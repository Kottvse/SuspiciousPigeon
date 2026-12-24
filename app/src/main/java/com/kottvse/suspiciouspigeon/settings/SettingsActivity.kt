package com.kottvse.suspiciouspigeon.settings

import android.app.Dialog
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import com.kottvse.suspiciouspigeon.MainActivity
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.SuspiciousPigeonApplication
import com.kottvse.suspiciouspigeon.chats.ChatsActivity
import com.kottvse.suspiciouspigeon.profille.EditProfileActivity
import com.kottvse.suspiciouspigeon.profille.ProfileActivity
import com.kottvse.suspiciouspigeon.wall.WallActivity
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets
import com.google.android.material.bottomsheet.BottomSheetDialog

class SettingsActivity : AppCompatActivity() {
    private data class MenuEntry(val icon: String, val title: String, val subtitle: String, val action: () -> Unit)

    private var vpnConnected = false
    private var bookmarksDialog: Dialog? = null
    private val savedItems = mutableListOf(
        "Кто-нибудь был на новой кофейне рядом с парком?",
        "Небольшой фотоотчёт с прогулки по набережной.",
        "Перекрытие улицы в субботу"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_settings)
        findViewById<View>(R.id.main).applySystemAndImeInsets()
        setupBottomNavigation()
        bindAccount()
        renderMenu()
        findViewById<Button>(R.id.settingsLogout).setOnClickListener { confirmLogout() }
    }

    private fun bindAccount() {
        val prefs = getSharedPreferences("profile", MODE_PRIVATE)
        val name = prefs.getString("name", "Александр Воронов") ?: "Александр Воронов"
        findViewById<TextView>(R.id.menuAccountName).text = name
        findViewById<TextView>(R.id.menuAccountId).text = "id: 1826017357"
        findViewById<TextView>(R.id.menuAvatar).text = name.split(" ").take(2)
            .mapNotNull { it.firstOrNull()?.toString() }.joinToString("").ifBlank { "АВ" }
        findViewById<LinearLayout>(R.id.settingsAccount).setOnClickListener {
            startActivity(Intent(this, ProfileActivity::class.java))
        }
    }

    private fun renderMenu() {
        val main = findViewById<LinearLayout>(R.id.menuActions)
        main.removeAllViews()
        listOf(
            MenuEntry("✎", "Настройки профиля", "Имя, тег и описание") {
                startActivity(Intent(this, EditProfileActivity::class.java))
            },
            MenuEntry("⚙", "Настройки приложения", "Уведомления, тема, язык и приватность") {
                showAppSettings()
            },
            MenuEntry("▣", "Закладки", "Сохранённые публикации") {
                showBookmarks()
            },
            MenuEntry("◉", "VPN сервис", if (vpnConnected) "Подключён · защищённое соединение" else "Статус и подключение") {
                showVpn()
            }
        ).forEachIndexed { index, entry ->
            val (icon, title, subtitle, action) = entry
            main.addView(menuRow(icon, title, subtitle, action))
            if (index < 3) main.addView(divider())
        }

        val help = findViewById<LinearLayout>(R.id.menuHelpActions)
        help.removeAllViews()
        listOf(
            MenuEntry("✉", "Обратная связь", "Предложить идею или сообщить о проблеме") { showFeedback() },
            MenuEntry("?", "Тех. поддержка", "Ответы и связь с командой") { showSupport() }
        ).forEachIndexed { index, entry ->
            val (icon, title, subtitle, action) = entry
            help.addView(menuRow(icon, title, subtitle, action))
            if (index == 0) help.addView(divider())
        }
    }

    private fun menuRow(icon: String, title: String, subtitle: String, action: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
            addView(TextView(this@SettingsActivity).apply {
                text = icon
                textSize = 23f
                gravity = Gravity.CENTER
                setTextColor(getColor(R.color.navigation_active))
            }, LinearLayout.LayoutParams(dp(42), dp(44)))
            val labels = LinearLayout(this@SettingsActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, dp(8), 0)
            }
            labels.addView(TextView(this@SettingsActivity).apply {
                text = title
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(getColor(R.color.text_primary))
            })
            labels.addView(TextView(this@SettingsActivity).apply {
                text = subtitle
                textSize = 12f
                setTextColor(getColor(R.color.text_secondary))
            })
            addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            addView(TextView(this@SettingsActivity).apply {
                text = "›"
                textSize = 25f
                setTextColor(getColor(R.color.text_hint))
            })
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

    private fun showAppSettings() = showFullscreenPage("Настройки приложения") { body ->
        addSection(body, "УВЕДОМЛЕНИЯ") {
            addSwitchRow(this, "Уведомления", "Получать уведомления о новых сообщениях", "notifications", true)
            addSwitchRow(this, "Предпросмотр сообщений", "Показывать текст в уведомлениях", "message_preview", true)
        }
        addSection(body, "ПРИВАТНОСТЬ И БЕЗОПАСНОСТЬ") {
            addPageRow(this, "Приватность", "Кто видит ваши данные") {
                showInfo("Приватность", "Управление видимостью номера телефона, статуса и личной информации.")
            }
            addPageRow(this, "Безопасность аккаунта", "Пароль и активные сеансы") {
                showInfo("Безопасность аккаунта", "Пароль установлен. Управление сеансами появится в следующем прототипе.")
            }
            addPageRow(this, "Заблокированные пользователи", "Список блокировок") {
                showInfo("Заблокированные пользователи", "Список пока пуст.")
            }
        }
        addSection(body, "ВНЕШНИЙ ВИД И ДАННЫЕ") {
            val themeSwitch = SwitchCompat(this@SettingsActivity).apply {
                isChecked = SuspiciousPigeonApplication.isDarkTheme(this@SettingsActivity)
                setOnCheckedChangeListener { _, enabled ->
                    SuspiciousPigeonApplication.setDarkTheme(this@SettingsActivity, enabled)
                }
            }
            addCustomRow(this, "Тёмная тема", "Переключить оформление", themeSwitch)
            addPageRow(this, "Данные и память", "Кэш и загруженные файлы") {
                showInfo("Данные и память", "Кэш: 24 МБ\nМедиафайлы: 86 МБ\nОчистка данных пока недоступна.")
            }
            addPageRow(this, "Язык", currentLanguageLabel()) { chooseLanguage() }
            addPageRow(this, "О приложении", "Suspicious Pigeon · версия 1.0") {
                showInfo("Suspicious Pigeon", "Кликабельный прототип мессенджера.")
            }
        }
    }

    private fun addSection(body: LinearLayout, title: String, fill: LinearLayout.() -> Unit) {
        body.addView(TextView(this).apply {
            text = title
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.navigation_active))
            setPadding(dp(4), dp(18), dp(4), dp(8))
        })
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(getColor(R.color.block), 20)
            clipToOutline = true
            fill()
        }
        body.addView(card)
    }

    private fun addSwitchRow(parent: LinearLayout, title: String, subtitle: String, key: String, default: Boolean) {
        val prefs = getSharedPreferences("app_settings", MODE_PRIVATE)
        val control = SwitchCompat(this).apply {
            isChecked = prefs.getBoolean(key, default)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean(key, checked).apply() }
        }
        addCustomRow(parent, title, subtitle, control)
    }

    private fun addCustomRow(parent: LinearLayout, title: String, subtitle: String, trailing: View) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        labels.addView(TextView(this).apply {
            text = title; textSize = 15f; setTextColor(getColor(R.color.text_primary))
        })
        labels.addView(TextView(this).apply {
            text = subtitle; textSize = 12f; setTextColor(getColor(R.color.text_secondary))
        })
        row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(trailing)
        parent.addView(row)
        if (parent.childCount > 1) parent.addView(divider())
    }

    private fun addPageRow(parent: LinearLayout, title: String, subtitle: String, action: () -> Unit) {
        parent.addView(menuRow("›", title, subtitle, action))
        if (parent.childCount > 1) parent.addView(divider())
    }

    private fun showBookmarks() {
        showFullscreenPage("Закладки") { body ->
        if (savedItems.isEmpty()) {
            body.addView(TextView(this).apply {
                text = "Сохранённых публикаций пока нет"
                textSize = 15f
                gravity = Gravity.CENTER
                setTextColor(getColor(R.color.text_secondary))
                setPadding(dp(24), dp(48), dp(24), dp(48))
            })
        } else {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = rounded(getColor(R.color.block), 20)
                clipToOutline = true
            }
            savedItems.toList().forEachIndexed { index, item ->
                val row = menuRow("▣", item, "Сохранённая публикация") {
                    AlertDialog.Builder(this)
                        .setItems(arrayOf("Открыть публикацию", "Убрать из закладок")) { _, which ->
                            if (which == 0) showInfo("Публикация", item) else {
                                savedItems.remove(item)
                                bookmarksDialog?.dismiss()
                                showBookmarks()
                            }
                        }.show()
                }
                card.addView(row)
                if (index < savedItems.lastIndex) card.addView(divider())
            }
            body.addView(card)
        }
        }
    }

    private fun showVpn() {
        val dialog = BottomSheetDialog(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(getColor(R.color.background), 24)
            setPadding(dp(20), dp(20), dp(20), dp(24))
        }
        content.addView(TextView(this).apply {
            text = "VPN сервис"
            textSize = 21f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.text_primary))
        })
        content.addView(TextView(this).apply {
            text = if (vpnConnected) "Соединение защищено · 28 мс" else "Подключите защищённое соединение"
            textSize = 14f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(8), 0, dp(16))
        })
        content.addView(actionButton(if (vpnConnected) "Отключить VPN" else "Подключить VPN") {
            vpnConnected = !vpnConnected
            dialog.dismiss()
            renderMenu()
            showToast(if (vpnConnected) "VPN подключён (демо)" else "VPN отключён")
        })
        content.addView(TextView(this).apply {
            text = "Демонстрационный экран. Сетевой VPN туннель не подключён."
            textSize = 12f
            setTextColor(getColor(R.color.text_hint))
            setPadding(0, dp(12), 0, 0)
        })
        dialog.setContentView(content)
        dialog.show()
    }

    private fun showFeedback() {
        val dialog = BottomSheetDialog(this)
        val body = sheetBody()
        body.addView(TextView(this).apply {
            text = "Обратная связь"; textSize = 20f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.text_primary))
        })
        body.addView(TextView(this).apply {
            text = "Расскажите, что улучшить или сообщите о проблеме."
            textSize = 14f; setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(6), 0, dp(14))
        })
        val input = EditText(this).apply {
            hint = "Ваше сообщение"
            minLines = 4
            gravity = Gravity.TOP
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setTextColor(getColor(R.color.text_primary))
            setHintTextColor(getColor(R.color.text_hint))
            background = rounded(getColor(R.color.block), 16)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        body.addView(input)
        body.addView(actionButton("Отправить отзыв") {
            if (input.text.isNullOrBlank()) showToast("Напишите сообщение")
            else { dialog.dismiss(); showToast("Спасибо! Отзыв сохранён в демо") }
        })
        dialog.setContentView(body)
        dialog.show()
    }

    private fun showSupport() {
        val dialog = BottomSheetDialog(this)
        val body = sheetBody()
        body.addView(TextView(this).apply {
            text = "Техническая поддержка"; textSize = 20f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.text_primary))
            setPadding(0, 0, 0, dp(10))
        })
        listOf(
            "Не приходят уведомления" to "Проверьте системные разрешения и настройки уведомлений приложения.",
            "Не отправляется файл" to "Убедитесь, что у приложения есть доступ к выбранному файлу.",
            "Как связаться с поддержкой?" to "Напишите через форму обратной связи — она сохранит обращение в демо."
        ).forEach { (question, answer) ->
            body.addView(menuRow("?", question, "Нажмите, чтобы открыть ответ") {
                showInfo(question, answer)
            })
        }
        body.addView(actionButton("Написать в поддержку") { dialog.dismiss(); showFeedback() })
        dialog.setContentView(body)
        dialog.show()
    }

    private fun showFullscreenPage(title: String, fill: (LinearLayout) -> Unit) {
        val dialog = Dialog(this)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.background))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(16), dp(8))
        }
        val back = ImageButton(this).apply {
            background = getDrawable(R.drawable.bg_circle_surface)
            setImageResource(R.drawable.ic_action_back)
            imageTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.text_primary))
            contentDescription = "Назад"
            setPadding(dp(13), dp(13), dp(13), dp(13))
            scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE
            setOnClickListener { dialog.dismiss() }
        }
        header.addView(back, LinearLayout.LayoutParams(dp(48), dp(48)))
        header.addView(TextView(this).apply {
            text = title
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.text_primary))
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        header.addView(View(this), LinearLayout.LayoutParams(dp(48), dp(48)))
        page.addView(header)
        val scroll = ScrollView(this).apply { clipToPadding = false }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(4), dp(18), dp(28))
        }
        fill(body)
        scroll.addView(body)
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        dialog.setContentView(page)
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout(-1, -1)
        if (title == "Закладки") bookmarksDialog = dialog
    }

    private fun chooseLanguage() {
        val current = SuspiciousPigeonApplication.getLanguage(this)
        AlertDialog.Builder(this)
            .setTitle("Язык интерфейса")
            .setSingleChoiceItems(arrayOf("Русский", "English"), if (current == "en") 1 else 0) { dialog, index ->
                SuspiciousPigeonApplication.setLanguage(this, if (index == 1) "en" else "ru")
                dialog.dismiss()
                showToast(if (index == 1) "Language set to English" else "Язык интерфейса: русский")
                recreate()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun currentLanguageLabel() =
        if (SuspiciousPigeonApplication.getLanguage(this) == "en") "English" else "Русский"

    private fun showInfo(title: String, message: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("Понятно", null)
            .show()
    }

    private fun confirmLogout() {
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

    private fun actionButton(label: String, action: () -> Unit) = TextView(this).apply {
        text = label; gravity = Gravity.CENTER; textSize = 14f; typeface = Typeface.DEFAULT_BOLD
        setTextColor(getColor(R.color.text_primary))
        background = rounded(getColor(R.color.block), 16)
        layoutParams = LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(8) }
        setOnClickListener { action() }
    }

    private fun sheetBody() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(getColor(R.color.background), 24)
        setPadding(dp(20), dp(18), dp(20), dp(24))
    }

    private fun divider() = View(this).apply {
        setBackgroundColor(getColor(R.color.outline))
        layoutParams = LinearLayout.LayoutParams(-1, dp(1)).apply {
            marginStart = dp(58); marginEnd = dp(12)
        }
    }

    private fun rounded(color: Int, radiusDp: Int) = GradientDrawable().apply {
        cornerRadius = dp(radiusDp).toFloat()
        setColor(color)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun showToast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
