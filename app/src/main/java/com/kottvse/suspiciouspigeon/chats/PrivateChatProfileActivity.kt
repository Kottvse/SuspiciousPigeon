package com.kottvse.suspiciouspigeon.chats

import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets
import com.kottvse.suspiciouspigeon.ui.showProfileContent
import com.kottvse.suspiciouspigeon.settings.blockedUsers
import com.kottvse.suspiciouspigeon.settings.confirmBlockChange

// Профиль собеседника открывается из верхней части личного диалога.
class PrivateChatProfileActivity : com.kottvse.suspiciouspigeon.PigeonActivity() {
    companion object {
        const val EXTRA_TITLE = "private_profile_title"
        const val EXTRA_AVATAR = "private_profile_avatar"
        const val EXTRA_LAST_SEEN = "private_profile_last_seen"
    }

    private val tabs = listOf("Медиа", "Файлы", "Ссылки")
    private var selectedTab = "Медиа"
    private var isMuted = false
    private val storage by lazy { LocalChats(this) }
    private val chatId by lazy { intent.getStringExtra(ChatConversationActivity.EXTRA_CHAT_ID)
        ?: LocalChats.defaultId("Личные", title) }
    private lateinit var actions: LinearLayout
    private lateinit var tabStrip: LinearLayout
    private lateinit var tabContent: LinearLayout
    private lateinit var title: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_private_chat_profile)
        findViewById<View>(R.id.privateProfileRoot).applySystemAndImeInsets()

        title = intent.getStringExtra(EXTRA_TITLE) ?: "Мария Лебедева"
        val avatar = intent.getStringExtra(EXTRA_AVATAR) ?: "МЛ"
        findViewById<TextView>(R.id.privateProfileName).text = title
        findViewById<TextView>(R.id.privateProfileAvatar).text = avatar
        findViewById<TextView>(R.id.privateProfileUsername).text =
            "@${title.lowercase().replace(" ", "").replace("ё", "e")}"
        val lastSeen = intent.getStringExtra(EXTRA_LAST_SEEN)
            ?: SimpleDateFormat("d MMMM, HH:mm", Locale.forLanguageTag("ru")).format(Date())
        findViewById<TextView>(R.id.privateProfileStatus).text = "был(а) в сети $lastSeen"
        actions = findViewById(R.id.privateProfileActions)
        tabStrip = findViewById(R.id.privateProfileTabs)
        tabContent = findViewById(R.id.privateProfileTabContent)
        findViewById<ImageButton>(R.id.privateProfileBack).setOnClickListener { finish() }
        findViewById<ImageButton>(R.id.privateProfileMore).setOnClickListener { showMore(it) }
        findViewById<Button>(R.id.privateProfileOpenFull).setOnClickListener {
            startActivity(Intent(this, com.kottvse.suspiciouspigeon.profille.ProfileActivity::class.java).apply {
                putExtra(com.kottvse.suspiciouspigeon.profille.ProfileActivity.EXTRA_PROFILE_NAME, title)
                putExtra(com.kottvse.suspiciouspigeon.profille.ProfileActivity.EXTRA_PROFILE_TAG, findViewById<TextView>(R.id.privateProfileUsername).text.toString())
                putExtra(com.kottvse.suspiciouspigeon.profille.ProfileActivity.EXTRA_PROFILE_AVATAR, avatar)
            })
        }
        isMuted = storage.entry(chatId)?.optBoolean("muted") ?: false
        render()
    }

    private fun render() {
        renderActions()
        renderTabs()
        renderTabContent()
    }

    // Кнопки повторяют основные действия из профиля Telegram.
    private fun renderActions() {
        actions.removeAllViews()
        listOf(
            Triple("●", "Чат") { finish() },
            Triple(if (isMuted) "♩" else "♫", "Уведомления") {
                isMuted = !isMuted
                storage.updateEntry(chatId) { put("muted", isMuted) }
                renderActions()
                toast(if (isMuted) "Уведомления выключены" else "Уведомления включены")
            }
        ).forEach { (icon, label, action) ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = rounded(getColor(R.color.block), 20)
                setPadding(dp(4), dp(8), dp(4), dp(8))
                isClickable = true
                isFocusable = true
                setOnClickListener { action() }
            }
            card.addView(TextView(this).apply {
                text = icon; textSize = 25f; gravity = Gravity.CENTER
                setTextColor(getColor(R.color.text_primary))
            })
            card.addView(TextView(this).apply {
                text = label; textSize = 12f; gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(getColor(R.color.text_primary))
            })
            actions.addView(card, LinearLayout.LayoutParams(0, dp(76), 1f).apply {
                marginStart = dp(3); marginEnd = dp(3)
            })
        }
    }

    private fun renderTabs() {
        tabStrip.removeAllViews()
        tabs.forEach { tab ->
            val selected = tab == selectedTab
            tabStrip.addView(TextView(this).apply {
                text = tab
                gravity = Gravity.CENTER
                textSize = 13f
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(getColor(if (selected) R.color.navigation_active else R.color.text_secondary))
                background = rounded(getColor(if (selected) R.color.surface_secondary else R.color.background), 22)
                setPadding(dp(14), dp(9), dp(14), dp(9))
                setOnClickListener { selectedTab = tab; renderTabs(); renderTabContent() }
            })
        }
    }

    private fun renderTabContent() {
        tabContent.removeAllViews()
        val messages = runCatching { storage.load(chatId)?.optJSONArray("messages").objects() }.getOrDefault(emptyList())
        val entries = if (selectedTab == "Ссылки") {
            val url = Regex("https?://[^\\s<>]+")
            messages.flatMap { row -> url.findAll(row.optString("body")).map { it.value }.toList() }
                .distinct().map { Triple(it, android.net.Uri.parse(it), null) }
        } else messages.asReversed().filter {
            val kind = it.optString("mediaKind")
            if (selectedTab == "Медиа") kind == "image" || kind == "gif" || it.optString("mime").startsWith("video/")
            else kind == "file" && !it.optString("mime").startsWith("video/")
        }.mapNotNull { row ->
            val key = row.optionalString("attachment") ?: return@mapNotNull null
            val name = row.optString("fileName", "Вложение")
            val uri = storage.attachmentUri(chatId, key, name) ?: return@mapNotNull null
            Triple(name, uri, row.optionalString("mime") ?: "application/octet-stream")
        }
        if (entries.isEmpty()) {
            tabContent.addView(TextView(this).apply {
                text = when (selectedTab) {
                    "Медиа" -> "В чате пока нет фото и видео"
                    "Файлы" -> "В чате пока нет файлов"
                    else -> "В чате пока нет ссылок"
                }
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(24), dp(16), dp(24))
                setTextColor(getColor(R.color.text_secondary))
            })
            return
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_styled_dialog)
            clipToOutline = true
        }
        entries.forEach { (name, uri, mime) ->
            card.addView(TextView(this).apply {
                text = name
                textSize = 15f
                setPadding(dp(16), dp(14), dp(16), dp(14))
                setTextColor(getColor(R.color.text_primary))
                setOnClickListener {
                    try {
                        val viewer = Intent(Intent.ACTION_VIEW)
                        if (mime == null) viewer.data = uri else {
                            viewer.setDataAndType(uri, mime)
                            viewer.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(viewer)
                    } catch (_: android.content.ActivityNotFoundException) {
                        toast("Нет приложения для открытия")
                    }
                }
            })
        }
        tabContent.addView(card)
    }

    private fun showMore(anchor: View) {
        android.widget.PopupMenu(this, anchor).apply {
            menu.add("Очистить историю").setOnMenuItemClickListener {
                showConfirm("Очистить историю чата?", "Сообщения останутся только в демонстрационном прототипе.")
                true
            }
            val blocked = this@PrivateChatProfileActivity.title in blockedUsers()
            menu.add(if (blocked) R.string.pref_unblock else R.string.pref_block).setOnMenuItemClickListener {
                confirmBlockChange(this@PrivateChatProfileActivity.title)
                true
            }
            menu.add("Пожаловаться").setOnMenuItemClickListener { toast("Жалоба отправлена (демо)"); true }
            show()
        }
    }

    private fun showConfirm(title: String, message: String) {
        val dialog = BottomSheetDialog(this)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), 0, dp(20), dp(20))
        }
        body.addView(TextView(this).apply {
            text = message
            textSize = 14f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, 0, 0, dp(18))
        })
        body.addView(actionButton("Понятно") { dialog.dismiss() })
        dialog.showProfileContent(title, body)
    }

    private fun showSheet(title: String, fill: LinearLayout.() -> Unit) {
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), 0, dp(20), dp(20))
            fill()
        }
        BottomSheetDialog(this).showProfileContent(title, body)
    }

    private fun infoRow(icon: String, label: String, value: String): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(10), dp(8), dp(10))
            addView(TextView(this@PrivateChatProfileActivity).apply {
                text = icon; textSize = 24f
                setTextColor(getColor(R.color.navigation_active))
            }, LinearLayout.LayoutParams(dp(48), dp(48)))
            val labels = LinearLayout(this@PrivateChatProfileActivity).apply { orientation = LinearLayout.VERTICAL }
            labels.addView(TextView(this@PrivateChatProfileActivity).apply {
                text = label; textSize = 15f; setTextColor(getColor(R.color.text_primary))
            })
            labels.addView(TextView(this@PrivateChatProfileActivity).apply {
                text = value; textSize = 12f; setTextColor(getColor(R.color.text_secondary))
            })
            addView(labels)
        }

    private fun actionButton(label: String, action: () -> Unit) =
        TextView(this).apply {
            text = label; gravity = Gravity.CENTER
            textSize = 15f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.on_accent))
            background = rounded(getColor(R.color.navigation_active), 26)
            layoutParams = LinearLayout.LayoutParams(-1, dp(50))
            setOnClickListener { action() }
        }

    private fun rounded(color: Int, radiusDp: Int) = GradientDrawable().apply {
        cornerRadius = dp(radiusDp).toFloat()
        setColor(color)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
