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

// Профиль собеседника открывается из верхней части личного диалога.
class PrivateChatProfileActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_TITLE = "private_profile_title"
        const val EXTRA_AVATAR = "private_profile_avatar"
        const val EXTRA_LAST_SEEN = "private_profile_last_seen"
    }

    private val tabs = listOf("Медиа", "Файлы", "Ссылки")
    private var selectedTab = "Медиа"
    private var isMuted = false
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
        if (selectedTab == "Медиа") {
            val media = listOf("🖼️" to "Фото", "🎞️" to "Видео", "🎥" to "Кружки")
            val grid = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            media.forEach { (icon, label) ->
                grid.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    background = rounded(getColor(R.color.block), 18)
                    setPadding(dp(8), dp(12), dp(8), dp(12))
                    addView(TextView(this@PrivateChatProfileActivity).apply {
                        text = icon
                        textSize = 30f
                        gravity = Gravity.CENTER
                    })
                    addView(TextView(this@PrivateChatProfileActivity).apply {
                        text = label
                        textSize = 12f
                        gravity = Gravity.CENTER
                        setTextColor(getColor(R.color.text_secondary))
                    })
                }, LinearLayout.LayoutParams(0, dp(96), 1f).apply {
                    marginEnd = dp(8)
                })
            }
            tabContent.addView(grid)
            return
        }
        val entries = when (selectedTab) {
            "Файлы" -> listOf("📄  План встречи.pdf", "📦  app-debug.apk")
            else -> listOf("Ссылка на профиль", "GitHub")
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(getColor(R.color.block), 18)
            clipToOutline = true
        }
        entries.forEachIndexed { index, entry ->
            card.addView(TextView(this).apply {
                text = entry
                textSize = 15f
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(15), dp(16), dp(15))
                setTextColor(getColor(R.color.text_primary))
            })
            if (index < entries.lastIndex) card.addView(View(this).apply {
                setBackgroundColor(getColor(R.color.outline))
                layoutParams = LinearLayout.LayoutParams(-1, dp(1))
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
            menu.add("Заблокировать").setOnMenuItemClickListener {
                showConfirm("Заблокировать собеседника?", "$title не сможет написать вам.")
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
            background = rounded(getColor(R.color.background), 24)
            setPadding(dp(20), dp(18), dp(20), dp(18))
        }
        body.addView(TextView(this).apply {
            text = title; textSize = 18f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.text_primary))
        })
        body.addView(TextView(this).apply {
            text = message; textSize = 14f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(10), 0, dp(18))
        })
        body.addView(actionButton("Понятно") { dialog.dismiss() })
        dialog.setContentView(body)
        dialog.show()
    }

    private fun showSheet(title: String, fill: LinearLayout.() -> Unit) {
        val dialog = BottomSheetDialog(this)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(getColor(R.color.background), 24)
            setPadding(dp(20), dp(16), dp(20), dp(20))
        }
        body.addView(TextView(this).apply {
            text = title; textSize = 19f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.text_primary))
            setPadding(0, 0, 0, dp(12))
        })
        body.fill()
        dialog.setContentView(body)
        dialog.show()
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
