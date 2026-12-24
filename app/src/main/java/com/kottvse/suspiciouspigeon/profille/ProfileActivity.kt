package com.kottvse.suspiciouspigeon.profille

import android.app.Dialog
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets
import com.kottvse.suspiciouspigeon.ui.FullscreenTextEditor
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.card.MaterialCardView
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.chats.ChatConversationActivity
import com.kottvse.suspiciouspigeon.chats.ChatsActivity
import com.kottvse.suspiciouspigeon.settings.SettingsActivity
import com.kottvse.suspiciouspigeon.ui.PigeonWeight
import com.kottvse.suspiciouspigeon.ui.setPigeonFont
import com.kottvse.suspiciouspigeon.wall.WallActivity

// Личный профиль с тестовыми данными, вкладками публикаций и быстрыми действиями.
class ProfileActivity : AppCompatActivity() {
    private lateinit var contentList: LinearLayout
    private var showingMedia = false
    private var ownName = "Александр Воронов"
    private var ownTag = "@voronov"
    private var ownAbout = "Люблю городские прогулки, книги и хорошие разговоры."
    private var isOwnProfile = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_profile)
        // Insets держат верхний контент ниже выреза камеры и системной строки состояния.
        findViewById<android.view.View>(R.id.main).applySystemAndImeInsets()
        // Загружаем локальные изменения прототипа до привязки выбранного профиля.
        getSharedPreferences("profile", MODE_PRIVATE).also { preferences ->
            ownName = preferences.getString("name", ownName) ?: ownName
            ownTag = preferences.getString("tag", ownTag) ?: ownTag
            ownAbout = preferences.getString("about", ownAbout) ?: ownAbout
        }
        bindProfileTarget()
        setupBottomNavigation()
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
        updateTabs()
    }

    // Когда профиль открыт из стены, отображаем выбранного автора и скрываем редактирование.
    private fun bindProfileTarget() {
        val targetName = intent.getStringExtra(EXTRA_PROFILE_NAME)
        val isOwn = targetName == null ||
            targetName.equals(ownName, ignoreCase = true) ||
            intent.getStringExtra(EXTRA_PROFILE_TAG) == ownTag
        isOwnProfile = isOwn
        val shownName = if (isOwn) ownName else targetName.orEmpty()
        findViewById<TextView>(R.id.profileName).text = shownName
        findViewById<TextView>(R.id.profileTag).text =
            if (isOwn) ownTag else intent.getStringExtra(EXTRA_PROFILE_TAG) ?: "@user"
        findViewById<TextView>(R.id.profileAvatar).text =
            if (isOwn) "АВ" else intent.getStringExtra(EXTRA_PROFILE_AVATAR) ?: shownName.take(1)
        findViewById<TextView>(R.id.profileAbout).text =
            if (isOwn) ownAbout else "Профиль пользователя"
        findViewById<TextView>(R.id.profileStatus).text =
            getString(if (isOwn) R.string.profile_online else R.string.profile_recently_seen)
        findViewById<TextView>(R.id.profileStatus).setTextColor(
            getColor(if (isOwn) R.color.success else R.color.text_secondary)
        )
        findViewById<Button>(R.id.profileEditButton).visibility =
            if (isOwn) View.VISIBLE else View.GONE
        findViewById<Button>(R.id.profileBackButton).visibility =
            if (isOwn) View.GONE else View.VISIBLE
        findViewById<Button>(R.id.profileBackButton).setOnClickListener { finish() }
        findViewById<LinearLayout>(R.id.profileActionRow).visibility =
            if (isOwn) View.GONE else View.VISIBLE
        findViewById<Button>(R.id.profileMessageButton).setOnClickListener {
            startActivity(Intent(this, ChatConversationActivity::class.java).apply {
                putExtra(ChatConversationActivity.EXTRA_TITLE, shownName)
                putExtra(ChatConversationActivity.EXTRA_TYPE, "Личные")
                putExtra(ChatConversationActivity.EXTRA_AVATAR, intent.getStringExtra(EXTRA_PROFILE_AVATAR) ?: shownName.take(1))
            })
        }
        findViewById<Button>(R.id.profileCallButton).setOnClickListener {
            toast("Звонок появится позже")
        }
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
            item.isSelected = id == R.id.navProfile && isOwnProfile
            item.setOnClickListener {
                if (id == R.id.navProfile && !isOwnProfile) {
                    // Нижняя вкладка «Профиль» возвращает к своему экрану.
                    startActivity(Intent(this, ProfileActivity::class.java))
                    overridePendingTransition(0, 0)
                    finish()
                } else if (id != R.id.navProfile) {
                    startActivity(Intent(this, destination))
                    overridePendingTransition(0, 0)
                    finish()
                }
            }
        }
    }

    // Вкладки меняют локальное наполнение профиля без backend.
    private fun updateTabs() {
        findViewById<TextView>(R.id.profilePostsTab).apply {
            setBackgroundResource(if (showingMedia) 0 else R.drawable.bg_chip_selected)
            setTextColor(getColor(if (showingMedia) R.color.text_secondary else R.color.on_contrast))
            setPigeonFont(if (showingMedia) PigeonWeight.MEDIUM else PigeonWeight.SEMIBOLD)
        }
        findViewById<TextView>(R.id.profileMediaTab).apply {
            setBackgroundResource(if (showingMedia) R.drawable.bg_chip_selected else 0)
            setTextColor(getColor(if (showingMedia) R.color.on_contrast else R.color.text_secondary))
            setPigeonFont(if (showingMedia) PigeonWeight.SEMIBOLD else PigeonWeight.MEDIUM)
        }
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
            radius = dp(20).toFloat()
            cardElevation = 0f
            strokeWidth = 0
            setCardBackgroundColor(getColor(R.color.input_surface))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(13))
        }
        content.addView(TextView(this).apply {
            this.text = text
            setTextColor(getColor(R.color.text_primary))
            textSize = 15f
            setPigeonFont(PigeonWeight.REGULAR)
            setLineSpacing(dp(2).toFloat(), 1f)
        })
        content.addView(TextView(this).apply {
            this.text = footerText
            setTextColor(getColor(R.color.accent_soft_text))
            setPigeonFont(PigeonWeight.MEDIUM)
            textSize = 13f
            setPadding(0, dp(12), 0, 0)
        })
        card.addView(content)
        card.setOnClickListener { toast("Публикация открыта (демо)") }
        return card
    }

    // Фирменное окно редактирования не зависит от системного AlertDialog.
    private fun showEditProfile() {
        val dialog = Dialog(this)
        val card = MaterialCardView(this).apply {
            radius = dp(24).toFloat()
            cardElevation = dp(12).toFloat()
            strokeWidth = dp(1)
            strokeColor = getColor(R.color.outline)
            setCardBackgroundColor(getColor(R.color.background))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(18))
        }
        content.addView(TextView(this).apply {
            text = "Редактировать профиль"
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(getColor(R.color.text_primary))
        })
        content.addView(TextView(this).apply {
            text = "Эти данные видны другим пользователям"
            textSize = 13f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(14))
        })
        fun editor(hintText: String, value: String, multiline: Boolean = false) = EditText(this).apply {
            hint = hintText
            setText(value)
            textSize = 14f
            maxLines = if (multiline) 6 else 1
            if (multiline) minLines = 2
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(getColor(R.color.block))
            }
            layoutParams = LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
        val nameInput = editor("Имя и фамилия", ownName)
        val tagInput = editor("Юзертег", ownTag.removePrefix("@"))
        val aboutInput = editor("О себе", ownAbout, multiline = true)
        content.addView(nameInput)
        content.addView(tagInput)
        content.addView(FullscreenTextEditor.wrapWithExpandButton(this, aboutInput, "О себе"))
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        buttons.addView(TextView(this).apply {
            text = "Отмена"
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.text_secondary))
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setOnClickListener { dialog.dismiss() }
        })
        buttons.addView(Button(this).apply {
            text = "Сохранить"
            isAllCaps = false
            setOnClickListener {
                val newName = nameInput.text.toString().trim()
                val newTag = tagInput.text.toString().trim().removePrefix("@")
                if (newName.isNotEmpty() && newTag.isNotEmpty()) {
                    ownName = newName
                    ownTag = "@$newTag"
                    ownAbout = aboutInput.text.toString().trim()
                    getSharedPreferences("profile", MODE_PRIVATE).edit()
                        .putString("name", ownName)
                        .putString("tag", ownTag)
                        .putString("about", ownAbout)
                        .apply()
                    findViewById<TextView>(R.id.profileName).text = ownName
                    findViewById<TextView>(R.id.profileTag).text = ownTag
                    findViewById<TextView>(R.id.profileAbout).text = ownAbout
                    renderProfileContent()
                    dialog.dismiss()
                } else {
                    Toast.makeText(this@ProfileActivity, "Заполните имя и юзертег", Toast.LENGTH_SHORT).show()
                }
            }
        })
        content.addView(buttons)
        card.addView(content)
        dialog.setContentView(card)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.35f)
            setLayout(
                minOf(dp(480), resources.displayMetrics.widthPixels - dp(40)),
                WindowManager.LayoutParams.WRAP_CONTENT
            )
            setGravity(Gravity.CENTER)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                setBackgroundBlurRadius(dp(16))
            }
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_PROFILE_NAME = "profile_name"
        const val EXTRA_PROFILE_TAG = "profile_tag"
        const val EXTRA_PROFILE_AVATAR = "profile_avatar"
    }
}
