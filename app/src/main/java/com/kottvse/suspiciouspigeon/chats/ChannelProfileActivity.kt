package com.kottvse.suspiciouspigeon.chats

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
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

    private data class QuickAction(val icon: String, val label: String, val run: () -> Unit)
    private data class ManagementRow(val icon: String, val title: String, val value: String, val run: () -> Unit)

    private val tabs = listOf("Подарки 🎂", "Медиа", "Ссылки", "Опросы")
    private var selectedTab = "Подарки 🎂"
    private var channelName = "Логово дачника 🎮"
    private var avatarText = "ЛД"
    private var description = "Разработчик Python ботов для социальных сетей ВКонтакте и Telegram, начинающий разработчик модов Minecraft Forge, а также автор игровых проектов."
    private val publicLink = "t.me/dachny_corporate"
    private var notificationsEnabled = true
    private var isEditing = false
    private lateinit var actions: LinearLayout
    private lateinit var details: LinearLayout
    private lateinit var management: LinearLayout
    private lateinit var tabStrip: LinearLayout
    private lateinit var tabContent: LinearLayout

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

        findViewById<Button>(resourceId("channelProfileBack")).setOnClickListener { finish() }
        findViewById<Button>(resourceId("channelProfileEdit")).setOnClickListener { showEditor() }
        findViewById<Button>(resourceId("channelProfileMore")).setOnClickListener { showMore(it) }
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
        findViewById<Button>(resourceId("channelProfileEdit")).visibility = if (isEditing) View.GONE else View.VISIBLE
        findViewById<Button>(resourceId("channelProfileMore")).visibility = if (isEditing) View.GONE else View.VISIBLE
        renderActions()
        renderDetails()
        renderManagement()
        renderTabs()
        renderTabContent()
    }

    private fun renderActions() {
        actions.removeAllViews()
        listOf(
            QuickAction("▥", "Трансляция") { toast("Трансляция появится после подключения сервера") },
            QuickAction(if (notificationsEnabled) "♫" else "♩", "Звук") {
                notificationsEnabled = !notificationsEnabled
                renderActions()
                toast(if (notificationsEnabled) "Уведомления включены" else "Уведомления выключены")
            },
            QuickAction("●", "Обсуждение") { toast("Канал не связан с беседой в демо") },
            QuickAction("⊕", "Новая история") { toast("Истории канала доступны после подключения сервера") }
        ).forEach { (icon, label, action) ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = rounded(getColor(R.color.block), 20)
                setPadding(dp(3), dp(8), dp(3), dp(8))
                isClickable = true
                isFocusable = true
                setOnClickListener { action() }
            }
            card.addView(TextView(this).apply {
                text = icon; textSize = 25f; gravity = Gravity.CENTER
                setTextColor(getColor(R.color.text_primary))
            })
            card.addView(TextView(this).apply {
                text = label; textSize = 11f; gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(getColor(R.color.text_primary))
            })
            actions.addView(card, LinearLayout.LayoutParams(0, dp(76), 1f).apply {
                marginStart = dp(3); marginEnd = dp(3)
            })
        }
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
        linkRow.addView(linkLabels, LinearLayout.LayoutParams(0, -2, 1f))
        linkRow.addView(TextView(this).apply {
            text = "▦"; textSize = 26f; gravity = Gravity.CENTER
            setTextColor(getColor(R.color.text_primary))
            setOnClickListener { showQr() }
        }, LinearLayout.LayoutParams(dp(42), dp(48)))
        linkRow.setOnClickListener { showInviteLinks() }
        details.addView(linkRow)
    }

    private fun renderManagement() {
        management.removeAllViews()
        listOf(
            ManagementRow("♙", "Подписчики", "58") { showSubscribers() },
            ManagementRow("✧", "Администраторы", "1") { showAdministrators() },
            ManagementRow("Ⓢ", "Баланс", "⭐ 13") { showBalance() },
            ManagementRow("☷", "Настройки канала", "") { showSettings() }
        ).forEachIndexed { index, (icon, title, value, action) ->
            management.addView(managementRow(icon, title, value, action))
            if (index < 3) management.addView(divider())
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
        val cards = when {
            selectedTab.startsWith("Подарки") -> listOf("🎂", "🎁", "🌟")
            selectedTab == "Медиа" -> listOf("🖼️  Обложка канала", "🎞️  История канала", "🖼️  Макет приложения")
            selectedTab == "Ссылки" -> listOf("GitHub · SuspiciousPigeon", publicLink, "Сайт проекта")
            else -> listOf("Опрос · Какую тему выбрать?", "Опрос · Время встречи")
        }
        if (selectedTab.startsWith("Подарки")) {
            val buttons = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            buttons.addView(chip("Все подарки", true) { toast("Показаны все подарки") })
            buttons.addView(chip("＋ Добавить коллекцию", false) { toast("Коллекция создана (демо)") })
            tabContent.addView(buttons)
            cards.forEach { gift ->
                tabContent.addView(TextView(this).apply {
                    text = gift; gravity = Gravity.CENTER
                    textSize = 54f
                    background = rounded(getColor(R.color.block), 20)
                    layoutParams = LinearLayout.LayoutParams(-1, dp(140)).apply {
                        topMargin = dp(10)
                    }
                    setOnClickListener { toast("Подарок канала (демо)") }
                })
            }
            return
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
        popup.menu.add("Автоудаление").setOnMenuItemClickListener { choose("Автоудаление", listOf("Выключено", "1 день", "1 неделя", "1 месяц")); true }
        popup.menu.add("Начать трансляцию").setOnMenuItemClickListener { toast("Трансляция появится позже"); true }
        popup.menu.add("Статистика").setOnMenuItemClickListener { showStatistics(); true }
        popup.menu.add("Архив историй").setOnMenuItemClickListener { toast("Архив историй пока пуст"); true }
        popup.menu.add("Поделиться").setOnMenuItemClickListener { shareChannel(); true }
        popup.menu.add("Отправить подарок").setOnMenuItemClickListener { toast("Подарок отправлен (демо)"); true }
        popup.menu.add("Просмотреть обсуждение").setOnMenuItemClickListener { toast("К беседе можно подключиться в настройках канала"); true }
        popup.menu.add("Создать ярлык").setOnMenuItemClickListener { toast("Ярлык канала создан (демо)"); true }
        popup.menu.add("Покинуть канал").setOnMenuItemClickListener { confirmAction("Покинуть канал?") { finish() }; true }
        popup.menu.add("Удалить канал").setOnMenuItemClickListener { confirmAction("Удалить канал?") { finish() }; true }
        popup.show()
    }

    private fun showSettings() = showSheet("Настройки канала") {
        addView(settingOption("Тип канала", "Публичный") {
            choose("Тип канала", listOf("Публичный", "Частный"))
        })
        addView(settingOption("Обсуждение", "Не подключено") {
            toast("Выберите беседу для обсуждения (демо)")
        })
        addView(settingOption("Подписывать сообщения", "Выключено") {
            choose("Подпись сообщений", listOf("Выключено", "Имя администратора"))
        })
        addView(settingOption("Автоперевод сообщений", "Выключен") { toast("Настройка перевода (демо)") })
        addView(settingOption("Реакции", "74") { choose("Реакции", listOf("Все", "Только выбранные", "Выключены")) })
        addView(settingOption("Приветствие", "Выключено") { toast("Приветствие (демо)") })
        addView(settingOption("Недавние действия", "") { showRecentActions() })
    }

    private fun showSubscribers() = showSheet("Подписчики · 58") {
        addView(actionRow("＋", "Добавить подписчиков", "") { toast("Выберите контакты для приглашения") })
        addView(actionRow("↗", "Пригласить по ссылке", "") { showInviteLinks() })
        listOf("Tester", "Олег", "Юра лентяй", "Лучший Работник", "Черный рынок", "Ярослав Колмогорцев")
            .forEachIndexed { index, name ->
                addView(actionRow(name.take(1), name, if (index == 5) "в сети" else "участник недавно") {
                    toast("Подписчик: $name")
                })
            }
    }

    private fun showAdministrators() = showSheet("Администраторы") {
        addView(actionRow("✧", "Добавить администратора", "") { toast("Выберите подписчика (демо)") })
        addView(actionRow("ЛД", "Логово дачника", "Владелец") {})
        addView(TextView(this@ChannelProfileActivity).apply {
            text = "Вы можете назначать помощников для управления каналом."
            setTextColor(getColor(R.color.text_secondary))
            textSize = 13f
            setPadding(dp(10), dp(10), dp(10), dp(10))
        })
        val sign = android.widget.Switch(this@ChannelProfileActivity).apply {
            text = "Подписывать сообщения"
            setTextColor(getColor(R.color.text_primary))
        }
        addView(sign)
    }

    private fun showBalance() = showSheet("Баланс канала") {
        addView(infoRow("⭐", "Доступно звёзд", "13"))
        addView(actionRow("↗", "История операций", "Пока нет операций") { toast("История операций пуста") })
        addView(actionButton("Вывести средства") { toast("Вывод средств появится позже") })
    }

    private fun showStatistics() = showSheet("Статистика канала") {
        addView(infoRow("♙", "Подписчики", "58"))
        addView(infoRow("◉", "Просмотры за неделю", "8 420"))
        addView(infoRow("↗", "Охват публикаций", "67%"))
        addView(infoRow("♡", "Реакции", "312"))
    }

    private fun showRecentActions() = showSheet("Недавние действия") {
        listOf("Опубликована запись · 10:34", "Добавлен подписчик · 09:18", "Изменено описание · Вчера")
            .forEach { addView(infoRow("•", it, "")) }
    }

    private fun showInviteLinks() = showSheet("Пригласительные ссылки") {
        addView(infoRow("↗", "Публичная ссылка", publicLink))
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

    private fun showQr() = showSheet("Публичная ссылка") {
        addView(TextView(this@ChannelProfileActivity).apply {
            text = "▦"; textSize = 86f; gravity = Gravity.CENTER
            setTextColor(getColor(R.color.text_primary))
        })
        addView(infoRow("↗", publicLink, "Ссылка на канал"))
        addView(actionButton("Скопировать ссылку") { copy(publicLink); toast("Ссылка скопирована") })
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

    private fun choose(title: String, options: List<String>) = showSheet(title) {
        options.forEach { option ->
            addView(actionButton(option) { toast("$title: $option") })
        }
    }

    private fun settingOption(title: String, value: String, action: () -> Unit) =
        actionRow("›", title, value, action)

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

    private fun infoRow(icon: String, title: String, value: String): View =
        actionRow(icon, title, value) {}

    private fun chip(label: String, selected: Boolean, action: () -> Unit) =
        TextView(this).apply {
            text = label; gravity = Gravity.CENTER; textSize = 13f
            typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            setTextColor(getColor(if (selected) R.color.text_primary else R.color.text_secondary))
            background = rounded(getColor(R.color.block), 20)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnClickListener { action() }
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
