package com.kottvse.suspiciouspigeon.profille

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.card.MaterialCardView
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.chats.ChatsActivity
import com.kottvse.suspiciouspigeon.settings.SettingsActivity
import com.kottvse.suspiciouspigeon.wall.WallActivity

// Личный профиль с тестовыми данными, вкладками публикаций и быстрыми действиями.
class ProfileActivity : AppCompatActivity() {
    private lateinit var contentList: LinearLayout
    private var showingMedia = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_profile)
        // Insets держат верхний контент ниже выреза камеры и системной строки состояния.
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
        setupBottomNavigation()
        bindProfileTarget()
        contentList = findViewById(R.id.profileContentList)
        renderProfileContent()

        findViewById<Button>(R.id.profileEditButton).setOnClickListener { showEditProfile() }
        findViewById<TextView>(R.id.profileAvatar).setOnClickListener {
            Toast.makeText(this, "Смена аватара появится позже", Toast.LENGTH_SHORT).show()
        }
        findViewById<TextView>(R.id.profilePostsTab).setOnClickListener {
            showingMedia = false
            updateTabs()
            renderProfileContent()
        }
        findViewById<TextView>(R.id.profileMediaTab).setOnClickListener {
            showingMedia = true
            updateTabs()
            renderProfileContent()
        }
    }

    // Когда профиль открыт из стены, отображаем выбранного автора и скрываем редактирование.
    private fun bindProfileTarget() {
        val targetName = intent.getStringExtra(EXTRA_PROFILE_NAME) ?: return
        findViewById<TextView>(R.id.profileName).text = targetName
        findViewById<TextView>(R.id.profileTag).text =
            "${intent.getStringExtra(EXTRA_PROFILE_TAG) ?: "@user"} · 🐦"
        findViewById<TextView>(R.id.profileAvatar).text =
            intent.getStringExtra(EXTRA_PROFILE_AVATAR) ?: targetName.take(1)
        findViewById<Button>(R.id.profileEditButton).visibility = android.view.View.GONE
        findViewById<TextView>(R.id.profileAbout).text = "Профиль пользователя"
    }

    // Нижняя навигация открывает существующие основные разделы.
    private fun setupBottomNavigation() {
        val destinations = listOf(
            R.id.navWall to WallActivity::class.java,
            R.id.navChats to ChatsActivity::class.java,
            R.id.navSettings to SettingsActivity::class.java,
            R.id.navProfile to ProfileActivity::class.java
        )
        destinations.forEach { (id, destination) ->
            val item = findViewById<LinearLayout>(id)
            item.isSelected = id == R.id.navProfile
            item.setOnClickListener {
                if (id != R.id.navProfile) {
                    startActivity(Intent(this, destination))
                    overridePendingTransition(0, 0)
                    finish()
                }
            }
        }
    }

    // Вкладки меняют локальное наполнение профиля без backend.
    private fun updateTabs() {
        findViewById<TextView>(R.id.profilePostsTab).setTextColor(
            getColor(if (showingMedia) R.color.navigation_inactive else R.color.navigation_active)
        )
        findViewById<TextView>(R.id.profileMediaTab).setTextColor(
            getColor(if (showingMedia) R.color.navigation_active else R.color.navigation_inactive)
        )
    }

    private fun renderProfileContent() {
        contentList.removeAllViews()
        if (showingMedia) {
            listOf("📷  Фото с прогулки · 2 дня назад", "🎥  Видео из поездки · 8 июня", "📎  Список любимых мест").forEach {
                contentList.addView(createContentCard(it, "Открыть вложение (демо)"))
            }
        } else {
            val author = findViewById<TextView>(R.id.profileName).text
            listOf(
                "$author · 2 часа назад\nКто-нибудь был на новой кофейне рядом с парком?",
                "$author · Вчера\nНебольшой фотоотчёт с прогулки по набережной.",
                "$author · 10 июня\nСегодня отличный день, чтобы начать что-то новое."
            ).forEach { contentList.addView(createContentCard(it, "♡  8     ◯  3     ↗")) }
        }
    }

    private fun createContentCard(text: String, footerText: String): View {
        val card = MaterialCardView(this).apply {
            radius = dp(14).toFloat()
            cardElevation = 0f
            setCardBackgroundColor(getColor(R.color.block))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(12))
        }
        content.addView(TextView(this).apply {
            this.text = text
            setTextColor(getColor(R.color.white))
            textSize = 15f
        })
        content.addView(TextView(this).apply {
            this.text = footerText
            setTextColor(getColor(R.color.navigation_active))
            setPadding(0, dp(12), 0, 0)
        })
        card.addView(content)
        card.setOnClickListener { toast("Публикация открыта (демо)") }
        return card
    }

    // Диалог позволяет проверить редактирование основных публичных полей.
    private fun showEditProfile() {
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val name = android.widget.EditText(this).apply {
            hint = "Имя и фамилия"
            setText(findViewById<TextView>(R.id.profileName).text)
        }
        val tag = android.widget.EditText(this).apply {
            hint = "Юзертег"
            setText(findViewById<TextView>(R.id.profileTag).text.toString().substringBefore(" · ").removePrefix("@"))
        }
        val about = android.widget.EditText(this).apply {
            hint = "О себе"
            minLines = 2
            setText(findViewById<TextView>(R.id.profileAbout).text)
        }
        fields.addView(name)
        fields.addView(tag)
        fields.addView(about)
        AlertDialog.Builder(this)
            .setTitle("Редактировать профиль")
            .setView(fields)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Сохранить") { _, _ ->
                findViewById<TextView>(R.id.profileName).text = name.text.toString()
                findViewById<TextView>(R.id.profileTag).text = "@${tag.text.toString().removePrefix("@")} · 🐦"
                findViewById<TextView>(R.id.profileAbout).text = about.text.toString()
            }
            .show()
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_PROFILE_NAME = "profile_name"
        const val EXTRA_PROFILE_TAG = "profile_tag"
        const val EXTRA_PROFILE_AVATAR = "profile_avatar"
    }
}
