package com.kottvse.suspiciouspigeon.chats

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.app.Dialog
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets

// Экран профиля и управления каналом, отдельно от его публикаций.
class ChannelProfileActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_TITLE = "channel_profile_title"
        const val EXTRA_AVATAR = "channel_profile_avatar"
    }

    private data class Subscriber(val name: String, var role: String, val status: String)
    private data class ManagementRow(val icon: String, val title: String, val value: String, val run: () -> Unit)

    private val tabs = listOf("Медиа", "Ссылки", "Опросы")
    private var selectedTab = "Медиа"
    private var channelName = "Логово дачника 🎮"
    private var avatarText = "ЛД"
    private var description = "Разработчик Python ботов для социальных сетей ВКонтакте и Telegram, начинающий разработчик модов Minecraft Forge, а также автор игровых проектов."
    private val publicLink = "t.me/dachny_corporate"
    private val subscribers = mutableListOf(
        Subscriber("Tester", "Участник", "с 16 мар. в 6:37 AM"),
        Subscriber("Олег", "Участник", "с 15 мар. в 3:32 PM"),
        Subscriber("Юра лентяй", "Редактор", "с 18 февр. в 6:22 PM"),
        Subscriber("Лучший Работник", "Участник", "с 17 февр. в 5:33 PM"),
        Subscriber("Черный рынок", "Администратор", "с 26 февр. в 8:19 PM"),
        Subscriber("Ярослав Колмогорцев", "Владелец", "в сети")
    )
    private var isEditing = false
    private lateinit var actions: LinearLayout
    private lateinit var details: LinearLayout
    private lateinit var management: LinearLayout
    private lateinit var tabStrip: LinearLayout
    private lateinit var tabContent: LinearLayout
    private var subscriberDialog: BottomSheetDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val profileLayoutId = resources.getIdentifier("activity_channel_profile", "layout", packageName)
        setContentView(profileLayoutId)
        findViewById<View>(resourceId("channelProfileRoot")).applySystemAndImeInsets()

        channelName = intent.getStringExtra(EXTRA_TITLE) ?: channelName
        avatarText = intent.getStringExtra(EXTRA_AVATAR) ?: avatarText
        actions = findViewById(resourceId("channelProfileQuickActions"))
        details = findViewById(resourceId("channelProfileDetails"))
        management = findViewById(resourceId("channelProfileManagement"))
        tabStrip = findViewById(resourceId("channelProfileTabs"))
        tabContent = findViewById(resourceId("channelProfileTabContent"))

        findViewById<ImageButton>(resourceId("channelProfileBack")).setOnClickListener { finish() }
        findViewById<ImageButton>(resourceId("channelProfileEdit")).setOnClickListener { showEditor() }
        findViewById<ImageButton>(resourceId("channelProfileMore")).setOnClickListener { showMore(it) }
        findViewById<Button>(resourceId("channelProfileSubscribe")).setOnClickListener {
            if (isEditing) saveEditor() else finish()
        }
        render()
    }

    private fun render() {
        findViewById<TextView>(resourceId("channelProfileAvatar")).text = avatarText
        findViewById<TextView>(resourceId("channelProfileName")).text = channelName
        findViewById<TextView>(resourceId("channelProfileType")).text =
            if (isEditing) "Редактирование канала" else "публичный канал"
        findViewById<Button>(resourceId("channelProfileSubscribe")).text =
            if (isEditing) "Сохранить" else "Открыть канал"
        findViewById<ImageButton>(resourceId("channelProfileEdit")).visibility = if (isEditing) View.GONE else View.VISIBLE
        findViewById<ImageButton>(resourceId("channelProfileMore")).visibility = if (isEditing) View.GONE else View.VISIBLE
        renderActions()
        renderDetails()
        renderManagement()
        renderTabs()
        renderTabContent()
    }

    private fun renderActions() {
        actions.removeAllViews()
        actions.visibility = View.GONE
    }

    private fun renderDetails() {
        details.removeAllViews()
        details.addView(TextView(this).apply {
            text = description
            textSize = 15f
            setTextColor(getColor(R.color.text_primary))
        })
        details.addView(TextView(this).apply {
            text = "Описание"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(3), 0, dp(18))
        })
        val linkRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val linkLabels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        linkLabels.addView(TextView(this).apply {
            text = publicLink; textSize = 15f
            setTextColor(getColor(R.color.text_primary))
        })
        linkLabels.addView(TextView(this).apply {
            text = "Ссылка-приглашение"; textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
        })
        linkRow.addView(linkLabels, LinearLayout.LayoutParams(-1, -2))
        linkRow.setOnClickListener { showInviteLinks() }
        details.addView(linkRow)
    }

    private fun renderManagement() {
        management.removeAllViews()
        listOf(
            ManagementRow("♙", "Подписчики", "58") { showSubscribers() },
            ManagementRow("☷", "Настройки канала", "") { showSettings() }
        ).forEachIndexed { index, (icon, title, value, action) ->
            management.addView(managementRow(icon, title, value, action))
            if (index < 1) management.addView(divider())
        }
    }

    private fun renderTabs() {
        tabStrip.removeAllViews()
        tabs.forEach { tab ->
            val selected = selectedTab == tab
            tabStrip.addView(TextView(this).apply {
                text = tab; gravity = Gravity.CENTER; textSize = 13f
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
        val cards = when (selectedTab) {
            "Медиа" -> listOf("🖼️  Обложка канала", "🎞️  История канала", "🖼️  Макет приложения")
            "Ссылки" -> listOf("GitHub · SuspiciousPigeon", publicLink, "Сайт проекта")
            else -> listOf("Опрос · Какую тему выбрать?", "Опрос · Время встречи")
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(getColor(R.color.block), 20)
            clipToOutline = true
        }
        cards.forEachIndexed { index, item ->
            card.addView(TextView(this).apply {
                text = item; textSize = 15f
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(15), dp(15), dp(15), dp(15))
                setTextColor(getColor(R.color.text_primary))
            })
            if (index < cards.lastIndex) card.addView(divider())
        }
        tabContent.addView(card)
    }

    private fun showEditor() {
        isEditing = true
        details.removeAllViews()
        val name = EditText(this).apply {
            setText(channelName)
            setTextColor(getColor(R.color.text_primary))
            setHintTextColor(getColor(R.color.text_hint))
            hint = "Название канала"
            textSize = 18f
            backgroundTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.navigation_active))
        }
        val about = EditText(this).apply {
            setText(description)
            setTextColor(getColor(R.color.text_primary))
            setHintTextColor(getColor(R.color.text_hint))
            hint = "Описание канала"
            minLines = 4
            gravity = Gravity.TOP
            textSize = 15f
            backgroundTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.navigation_active))
        }
        details.addView(name)
        details.addView(TextView(this).apply {
            text = "▧     Выбрать фотографию"; textSize = 14f
            setTextColor(getColor(R.color.navigation_active))
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener { toast("Выбор фотографии доступен после подключения профиля") }
        })
        details.addView(about)
        name.tag = "name"
        about.tag = "about"
        render()
        details.removeAllViews()
        details.addView(name)
        details.addView(TextView(this).apply {
            text = "▧     Выбрать фотографию"; textSize = 14f
            setTextColor(getColor(R.color.navigation_active))
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener { toast("Выбор фотографии доступен после подключения профиля") }
        })
        details.addView(about)
    }

    private fun saveEditor() {
        val fields = mutableListOf<EditText>()
        for (i in 0 until details.childCount) {
            (details.getChildAt(i) as? EditText)?.let(fields::add)
        }
        fields.firstOrNull()?.text?.toString()?.trim()?.takeIf(String::isNotEmpty)?.let { channelName = it }
        fields.getOrNull(1)?.text?.toString()?.trim()?.let { description = it }
        isEditing = false
        render()
        toast("Изменения канала сохранены")
    }

    private fun showMore(anchor: View) {
        val popup = PopupMenu(this, anchor)
        popup.menu.add("Поделиться").setOnMenuItemClickListener { shareChannel(); true }
        popup.menu.add("Покинуть канал").setOnMenuItemClickListener { confirmAction("Покинуть канал?") { finish() }; true }
        popup.menu.add("Удалить канал").setOnMenuItemClickListener { confirmAction("Удалить канал?") { finish() }; true }
        popup.show()
    }

    private fun showSettings() {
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
            text = "Настройки канала"
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.text_primary))
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        header.addView(TextView(this).apply {
            text = "Готово"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.navigation_active))
            setOnClickListener { dialog.dismiss() }
        }, LinearLayout.LayoutParams(dp(56), dp(48)))
        page.addView(header)

        val scroll = android.widget.ScrollView(this).apply { clipToPadding = false }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(28))
        }
        fun section(title: String, rows: List<Triple<String, String, List<String>>>) {
            body.addView(TextView(this).apply {
                text = title.uppercase()
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(getColor(R.color.navigation_active))
                setPadding(dp(4), dp(16), dp(4), dp(8))
            })
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = rounded(getColor(R.color.block), 20)
                clipToOutline = true
            }
            rows.forEachIndexed { index, (label, initial, options) ->
                val valueView = TextView(this).apply {
                    text = initial
                    textSize = 13f
                    gravity = Gravity.CENTER_VERTICAL
                    setTextColor(getColor(R.color.navigation_active))
                    setPadding(dp(12), 0, 0, 0)
                }
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(16), dp(13), dp(16), dp(13))
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        val current = options.indexOf(valueView.text.toString()).coerceAtLeast(0)
                        valueView.text = options[(current + 1) % options.size]
                    }
                }
                row.addView(TextView(this).apply {
                    text = label
                    textSize = 15f
                    setTextColor(getColor(R.color.text_primary))
                })
                row.addView(valueView, LinearLayout.LayoutParams(-1, dp(24)))
                card.addView(row)
                if (index < rows.lastIndex) card.addView(divider())
            }
            body.addView(card)
        }
        section("Канал", listOf(
            Triple("Тип канала", "Публичный", listOf("Публичный", "Частный")),
            Triple("Подписывать сообщения", "Выключено", listOf("Выключено", "Имя администратора")),
            Triple("Автоперевод сообщений", "Выключен", listOf("Выключен", "Включен"))
        ))
        section("Сообщения", listOf(
            Triple("Реакции", "Все", listOf("Все", "Выбранные", "Выключены")),
            Triple("Приветствие", "Выключено", listOf("Выключено", "Включено"))
        ))
        section("Управление", listOf(
            Triple("Недавние действия", "Доступны администраторам", listOf("Доступны администраторам", "Выключены"))
        ))
        scroll.addView(body)
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        dialog.setContentView(page)
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
        dialog.window?.setLayout(-1, -1)
    }

    private fun showSubscribers() {
        val dialog = BottomSheetDialog(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(getColor(R.color.background), 24)
            setPadding(dp(18), dp(18), dp(18), dp(24))
        }
        content.addView(TextView(this).apply {
            text = "Подписчики · 58"
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.text_primary))
            setPadding(dp(4), dp(4), dp(4), dp(12))
        })
        content.addView(actionRow("＋", "Добавить пользователя", "") {
            toast("Выберите пользователя для добавления")
        })
        subscribers.forEach { subscriber -> content.addView(subscriberRow(subscriber)) }
        val scroll = android.widget.ScrollView(this).apply { addView(content) }
        subscriberDialog?.dismiss()
        subscriberDialog = dialog
        dialog.setContentView(scroll)
        dialog.show()
    }

    private fun subscriberRow(subscriber: Subscriber): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(8), dp(6), dp(4), dp(6))
        val avatar = TextView(this@ChannelProfileActivity).apply {
            text = subscriber.name.take(1).uppercase()
            gravity = Gravity.CENTER
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.avatar_foreground))
            background = getDrawable(R.drawable.bg_avatar)
        }
        addView(avatar, LinearLayout.LayoutParams(dp(42), dp(42)))
        val labels = LinearLayout(this@ChannelProfileActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(6), 0)
        }
        labels.addView(TextView(this@ChannelProfileActivity).apply {
            text = subscriber.name
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.text_primary))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        labels.addView(TextView(this@ChannelProfileActivity).apply {
            text = "${subscriber.role} · ${subscriber.status}"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        val more = ImageButton(this@ChannelProfileActivity).apply {
            background = getDrawable(R.drawable.bg_circle_surface)
            setImageResource(R.drawable.ic_action_more)
            imageTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.text_secondary))
            contentDescription = "Действия: ${subscriber.name}"
            setPadding(dp(12), dp(12), dp(12), dp(12))
            scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE
            setOnClickListener { showSubscriberMenu(subscriber, this) }
        }
        addView(more, LinearLayout.LayoutParams(dp(40), dp(40)))
    }

    private fun showSubscriberMenu(subscriber: Subscriber, anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add("Открыть профиль").setOnMenuItemClickListener {
                toast("Профиль: ${subscriber.name}"); true
            }
            if (subscriber.role != "Владелец") {
                menu.add(if (subscriber.role == "Редактор") "Снять права редактора" else "Назначить редактором")
                    .setOnMenuItemClickListener {
                        subscriber.role = if (subscriber.role == "Редактор") "Участник" else "Редактор"
                        showSubscribers()
                        true
                    }
                menu.add(if (subscriber.role == "Администратор") "Снять права администратора" else "Назначить администратором")
                    .setOnMenuItemClickListener {
                        subscriber.role = if (subscriber.role == "Администратор") "Участник" else "Администратор"
                        showSubscribers()
                        true
                    }
                menu.add("Удалить из канала").setOnMenuItemClickListener {
                    subscribers.remove(subscriber)
                    showSubscribers()
                    true
                }
            }
            show()
        }
    }

    private fun showInviteLinks() = showSheet("Пригласительные ссылки") {
        addView(actionRow("↗", "Публичная ссылка", publicLink) { copy(publicLink); toast("Ссылка скопирована") })
        addView(actionButton("Скопировать") { copy(publicLink); toast("Ссылка скопирована") })
        addView(actionButton("Поделиться") { shareChannel() })
        addView(actionButton("Создать ссылку") {
            copy("t.me/qLt7v5Sn2hs1MTMy")
            toast("Ссылка создана и скопирована")
        })
        addView(TextView(this@ChannelProfileActivity).apply {
            text = "Можно указать срок действия, ограничение пользователей и заявки на вступление."
            textSize = 13f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(dp(8), dp(12), dp(8), 0)
        })
    }

    private fun showSheet(title: String, fill: LinearLayout.() -> Unit) {
        val dialog = BottomSheetDialog(this)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(getColor(R.color.background), 24)
            setPadding(dp(18), dp(16), dp(18), dp(20))
        }
        body.addView(TextView(this).apply {
            text = title; textSize = 19f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.text_primary))
            setPadding(dp(4), 0, dp(4), dp(12))
        })
        body.fill()
        dialog.setContentView(body)
        dialog.show()
    }

    private fun managementRow(icon: String, title: String, value: String, action: () -> Unit) =
        actionRow(icon, title, value, action)

    private fun actionRow(icon: String, title: String, value: String, action: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(5), dp(10), dp(5))
            isClickable = true
            setOnClickListener { action() }
            addView(TextView(this@ChannelProfileActivity).apply {
                text = icon; textSize = 20f; gravity = Gravity.CENTER
                setTextColor(getColor(R.color.text_secondary))
            }, LinearLayout.LayoutParams(dp(48), dp(54)))
            val labels = LinearLayout(this@ChannelProfileActivity).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0)
            }
            labels.addView(TextView(this@ChannelProfileActivity).apply {
                text = title; textSize = 15f; setTextColor(getColor(R.color.text_primary))
            })
            addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            if (value.isNotEmpty()) addView(TextView(this@ChannelProfileActivity).apply {
                text = value; textSize = 14f; setTextColor(getColor(R.color.navigation_active))
            })
        }

    private fun actionButton(label: String, action: () -> Unit) =
        TextView(this).apply {
            text = label; gravity = Gravity.CENTER; textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.text_primary))
            background = rounded(getColor(R.color.block), 16)
            layoutParams = LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(6) }
            setOnClickListener { action() }
        }

    private fun divider() = View(this).apply {
        setBackgroundColor(getColor(R.color.outline))
        layoutParams = LinearLayout.LayoutParams(-1, dp(1)).apply {
            marginStart = dp(62); marginEnd = dp(12)
        }
    }

    private fun shareChannel() {
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "https://$publicLink")
        }, "Поделиться каналом"))
    }

    private fun copy(value: String) {
        (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager)
            .setPrimaryClip(ClipData.newPlainText("Ссылка на канал", value))
    }

    private fun confirmAction(title: String, action: () -> Unit) {
        showSheet(title) {
            addView(TextView(this@ChannelProfileActivity).apply {
                text = "Это демонстрационное действие. Продолжить?"
                textSize = 14f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(dp(4), dp(4), dp(4), dp(12))
            })
            addView(actionButton("Подтвердить", action))
        }
    }

    // Читаем ID нового экрана по имени, пока индекс Android Studio не обновил R-класс.
    private fun resourceId(name: String): Int = resources.getIdentifier(name, "id", packageName)

    private fun rounded(color: Int, radiusDp: Int) = GradientDrawable().apply {
        cornerRadius = dp(radiusDp).toFloat()
        setColor(color)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
