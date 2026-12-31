package com.kottvse.suspiciouspigeon.chats

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets
import androidx.appcompat.app.AppCompatActivity
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.profille.ProfileActivity
import com.kottvse.suspiciouspigeon.settings.SettingsActivity
import com.kottvse.suspiciouspigeon.wall.WallActivity
import com.kottvse.suspiciouspigeon.ui.StyledActionSheet
import com.google.android.material.card.MaterialCardView
import java.util.concurrent.TimeUnit

internal val demoContacts = listOf(
    "Анна Смирнова", "Дмитрий Орлов", "Екатерина Смирнова",
    "Илья Петров", "Мария Лебедева", "Сергей Волков"
)

// Экран обзора существующих и демонстрационных чатов.
class ChatsActivity : AppCompatActivity() {
    private lateinit var chatsList: LinearLayout
    private lateinit var searchInput: EditText
    private val storage by lazy { LocalChats(this) }
    private val chats = mutableListOf<ChatPreview>()
    private val samples = listOf(
        ChatPreview("Мария Лебедева", "Личные", "Ты: Тогда увидимся после работы!", "10:42", "МЛ", 2, pinned = true),
        ChatPreview("Соседи · беседа", "Беседа", "Илья: Кто заберёт посылку?", "10:18", "С", 4),
        ChatPreview("Городские новости", "Канал", "Перекрытие улицы в субботу", "09:56", "ГН", 0),
        ChatPreview("Александр Воронов", "Личные", "Отправил фотографию", "Вчера", "АВ", 0, pinned = true),
        ChatPreview("Книжный клуб", "Беседа", "Анна: Книга уже у меня", "Вчера", "КК", 1),
        ChatPreview("Музыкальный клуб", "Канал", "Новый плейлист недели", "Пн", "♫", 0),
        ChatPreview("Екатерина Смирнова", "Личные", "Спасибо большое 🙂", "Вс", "ЕС", 0),
        ChatPreview("Поездка на дачу", "Беседа", "Сергей: Выезжаем в 9:00", "Сб", "ПД", 3),
        ChatPreview("Волонтёры района", "Канал", "Сбор вещей открыт", "Пт", "В", 0),
        ChatPreview("Дмитрий Орлов", "Личные", "Созвонимся завтра", "12.06", "ДО", 0),
        ChatPreview("Семья", "Беседа", "Мама: Всем хорошего дня!", "11:12", "С", 5, pinned = true),
        ChatPreview("Sapphire Integrated", "Сервис", "Добро пожаловать в мессенджер", "10.06", "SI", 0)
    )

    private var activeFilter = "Все"
    private val filters = listOf(
        R.id.filterAll to "Все",
        R.id.filterPrivate to "Личные",
        R.id.filterGroups to "Беседа",
        R.id.filterChannels to "Канал"
    )

    private val availableUsers = demoContacts

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_chats)
        // Insets держат верхний контент ниже выреза камеры и системной строки состояния.
        findViewById<android.view.View>(R.id.main).applySystemAndImeInsets()

        chatsList = findViewById(R.id.chatsList)
        searchInput = findViewById(R.id.chatSearch)
        setupChatFilters()

        // Поиск обновляет список сразу при вводе названия или текста сообщения.
        val clearSearch = findViewById<ImageButton>(R.id.clearChatSearch)
        clearSearch.setOnClickListener {
            searchInput.text.clear()
            searchInput.requestFocus()
        }
        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                clearSearch.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
                renderChats()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        findViewById<ImageButton>(R.id.chatsMenuButton).setOnClickListener { showHeaderMenu(it) }
        findViewById<ImageButton>(R.id.createChatButton).setOnClickListener { showCreateOptions() }

        // Отмечаем текущий пункт и переключаемся между существующими основными экранами.
        setupBottomNavigation()
    }

    override fun onResume() {
        super.onResume()
        refreshChats()
    }

    private fun refreshChats() {
        val records = storage.entries().filter { it.optString("id") != LocalChats.SUPPORT_ID }
            .associateBy { it.optString("id") }.toMutableMap()
        chats.clear()
        for (sample in samples) {
            val record = records.remove(sample.id)
            if (record?.optBoolean("removed") == true) continue
            chats.add(if (record == null) sample.copy() else chatFromRecord(record, sample))
        }
        chats.addAll(0, records.values.filterNot { it.optBoolean("removed") }
            .map { chatFromRecord(it, null) })
        chats.sortByDescending { it.lastActivity }
        renderChats()
    }

    private fun chatFromRecord(record: org.json.JSONObject, sample: ChatPreview?): ChatPreview {
        val id = record.getString("id")
        return ChatPreview(
            title = record.optString("title", sample?.title.orEmpty()),
            type = record.optString("type", sample?.type.orEmpty()),
            lastMessage = if (record.optBoolean("draft")) "Черновик" else
                record.optString("preview", sample?.lastMessage ?: "Сообщений пока нет"),
            time = record.optString("time", sample?.time.orEmpty()),
            avatar = record.optString("avatar", sample?.avatar.orEmpty()),
            unread = record.optInt("unread", sample?.unread ?: 0),
            favorite = record.optBoolean("favorite", false),
            pinned = record.optBoolean("pinned", sample?.pinned ?: false),
            muted = record.optBoolean("muted", false),
            id = id,
            lastActivity = record.optLong("lastActivity"),
            emptyChat = record.optBoolean("empty", false),
            owned = record.optBoolean("owned", false)
        )
    }

    private fun storeChat(chat: ChatPreview) {
        storage.updateEntry(chat.id) {
            put("title", chat.title)
            put("type", chat.type)
            put("avatar", chat.avatar)
            put("unread", chat.unread)
            put("pinned", chat.pinned)
            put("favorite", chat.favorite)
            put("muted", chat.muted)
            put("empty", chat.emptyChat)
            put("owned", chat.owned)
            put("removed", false)
        }
    }

    private fun setupBottomNavigation() {
        val destinations = listOf(
            R.id.navWall to WallActivity::class.java,
            R.id.navChats to ChatsActivity::class.java,
            R.id.navProfile to ProfileActivity::class.java,
            R.id.navMenu to SettingsActivity::class.java
        )
        destinations.forEach { (viewId, destination) ->
            val item = findViewById<LinearLayout>(viewId)
            item.isSelected = viewId == R.id.navChats
            item.setOnClickListener {
                if (viewId != R.id.navChats) {
                    startActivity(Intent(this, destination))
                    overridePendingTransition(0, 0)
                    finish()
                }
            }
        }
    }

    // Верхнее меню содержит избранное и создание чатов.
    private fun showHeaderMenu(anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add("Избранное").setOnMenuItemClickListener {
                showFavorites()
                true
            }
            menu.add("Создать чат").setOnMenuItemClickListener {
                showCreateOptions()
                true
            }
            show()
        }
    }

    // Плюс открывает фирменное окно выбора типа нового чата.
    private fun showCreateOptions() {
        StyledActionSheet.show(
            activity = this,
            title = "Создать",
            actions = listOf(
                StyledActionSheet.Action(
                    title = "Создать беседу",
                    subtitle = "Групповой чат с несколькими участниками",
                    icon = R.drawable.ic_nav_chats,
                    onClick = { promptForChatName("Новая беседа", "Беседа") }
                ),
                StyledActionSheet.Action(
                    title = "Создать канал",
                    subtitle = "Публикации от имени канала",
                    icon = R.drawable.ic_action_add,
                    onClick = { promptForChatName("Новый канал", "Канал") }
                ),
                StyledActionSheet.Action(
                    title = "Начать личный чат",
                    subtitle = "Выбрать пользователя приложения",
                    icon = R.drawable.ic_nav_profile,
                    onClick = { showAvailableUsers() }
                )
            )
        )
    }

    // Избранное открывает доступные отмеченные чаты вместо демонстрационного счётчика.
    private fun showFavorites() {
        val favorites = chats.filter { it.favorite }
        if (favorites.isEmpty()) {
            toast("Чтобы добавить чат в избранное, нажмите на него и удерживайте")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Избранное")
            .setItems(favorites.map { it.title }.toTypedArray()) { _, index ->
                openChat(favorites[index])
            }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun openChat(chat: ChatPreview) {
        val target = if (chat.type == "Канал") ChannelActivity::class.java else ChatConversationActivity::class.java
        chat.unread = 0
        storeChat(chat)
        startActivity(Intent(this, target).apply {
            putExtra(ChatConversationActivity.EXTRA_CHAT_ID, chat.id)
            putExtra(ChatConversationActivity.EXTRA_EMPTY_CHAT, chat.emptyChat)
            putExtra(ChannelActivity.EXTRA_OWNED, chat.owned)
            putExtra(ChatConversationActivity.EXTRA_TITLE, chat.title)
            putExtra(ChatConversationActivity.EXTRA_TYPE, chat.type)
            putExtra(ChatConversationActivity.EXTRA_AVATAR, chat.avatar)
            putExtra(ChannelActivity.EXTRA_TITLE, chat.title)
            putExtra(ChannelActivity.EXTRA_AVATAR, chat.avatar)
        })
    }

    // Список пользователей доступен из того же сценария, что и в Telegram.
    private fun showAvailableUsers() {
        AlertDialog.Builder(this)
            .setTitle("Пользователи")
            .setItems(availableUsers.toTypedArray()) { _, index ->
                val user = availableUsers[index]
                val chat = chats.firstOrNull { it.title == user && it.type == "Личные" }
                    ?: ChatPreview(user, "Личные", "Сообщений пока нет", "", initials(user), 0, emptyChat = true)
                openChat(chat)
            }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun promptForChatName(dialogTitle: String, type: String) {
        val nameInput = EditText(this).apply { hint = "Название" }
        AlertDialog.Builder(this)
            .setTitle(dialogTitle)
            .setView(nameInput)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Создать") { _, _ ->
                val name = nameInput.text.toString().trim()
                if (name.isNotEmpty()) {
                    openChat(ChatPreview(name, type, "Сообщений пока нет", "", initials(name), 0,
                        id = LocalChats.newId(), emptyChat = true, owned = type == "Канал"))
                } else {
                    toast("Введите название")
                }
            }
            .show()
    }

    private fun setupChatFilters() {
        filters.forEach { (viewId, filter) ->
            findViewById<TextView>(viewId).setOnClickListener {
                activeFilter = filter
                filters.forEach { (id, value) -> findViewById<View>(id).isSelected = value == activeFilter }
                renderChats()
            }
        }
        filters.forEach { (id, value) -> findViewById<View>(id).isSelected = value == activeFilter }
    }

    // Закреплённые чаты идут отдельным блоком и не дублируются в общей ленте.
    private fun renderChats() {
        if (!::chatsList.isInitialized) return
        chatsList.removeAllViews()
        val query = searchInput.text.toString().trim()
        val filtered = chats.filter { chat ->
            (activeFilter == "Все" ||
                (activeFilter == "Личные" && chat.type == "Личные") ||
                (activeFilter == "Беседа" && chat.type == "Беседа") ||
                (activeFilter == "Канал" && chat.type == "Канал")) &&
                (chat.title.contains(query, ignoreCase = true) ||
                    chat.lastMessage.contains(query, ignoreCase = true) ||
                    (query.isNotBlank() && storage.match(chat.id, query)))
        }
        if (filtered.isEmpty()) {
            chatsList.addView(TextView(this).apply {
                text = if (query.isBlank()) "Здесь пока нет чатов" else "Ничего не найдено"
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                gravity = Gravity.CENTER
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, dp(36), 0, dp(36))
            })
            return
        }
        val pinned = if (query.isBlank()) filtered.filter { it.pinned } else emptyList()
        val unpinned = if (query.isBlank()) filtered.filterNot { it.pinned } else filtered
        if (pinned.isNotEmpty()) {
            addSectionLabel("Закреплённые")
            addChatRows(pinned)
        }
        if (unpinned.isNotEmpty()) {
            if (pinned.isNotEmpty()) addSectionLabel("Остальные чаты")
            addChatRows(unpinned)
        }
    }

    private fun addSectionLabel(label: String) {
        chatsList.addView(TextView(this).apply {
            text = label
            textSize = 12f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(getColor(R.color.text_secondary))
            setPadding(dp(16), dp(12), dp(16), dp(6))
        })
    }

    private fun addChatRows(items: List<ChatPreview>) {
        items.forEachIndexed { index, chat ->
            chatsList.addView(createChatRow(chat))
            if (index != items.lastIndex) addChatDivider()
        }
    }

    // Контекстное меню строки чата: закрепление, избранное, уведомления и состояние прочтения.
    private fun showChatContextMenu(anchor: View, chat: ChatPreview) {
        PopupMenu(this, anchor).apply {
            menu.add(if (chat.pinned) "Открепить" else "Закрепить").setOnMenuItemClickListener {
                chat.pinned = !chat.pinned
                storeChat(chat)
                renderChats()
                true
            }
            menu.add(if (chat.favorite) "Убрать из избранного" else "В избранное").setOnMenuItemClickListener {
                chat.favorite = !chat.favorite
                storeChat(chat)
                renderChats()
                true
            }
            menu.add(if (chat.muted) "Включить уведомления" else "Выключить уведомления").setOnMenuItemClickListener {
                chat.muted = !chat.muted
                storeChat(chat)
                toast(if (chat.muted) "Чат без звука" else "Уведомления включены")
                true
            }
            menu.add(if (chat.unread == 0) "Отметить непрочитанным" else "Отметить прочитанным").setOnMenuItemClickListener {
                chat.unread = if (chat.unread == 0) 1 else 0
                storeChat(chat)
                renderChats()
                true
            }
            menu.add("Удалить чат").setOnMenuItemClickListener {
                AlertDialog.Builder(this@ChatsActivity)
                    .setMessage("Удалить «${chat.title}» и локальную историю?")
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Удалить") { _, _ ->
                        storage.delete(chat.id)
                        chats.remove(chat)
                        renderChats()
                    }
                    .show()
                true
            }
            show()
        }
    }

    // Одна строка содержит аватар, имя и время, последнее сообщение и счётчик непрочитанного.
    private fun createChatRow(chat: ChatPreview): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(10))
            val ripple = android.util.TypedValue()
            theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
            setBackgroundResource(ripple.resourceId)
            isClickable = true
            isFocusable = true
            setOnClickListener { openChat(chat) }
            // Долгое нажатие открывает меню управления выбранным диалогом.
            setOnLongClickListener {
                showChatContextMenu(it, chat)
                true
            }
        }
        val avatar = TextView(this).apply {
            text = chat.avatar
            gravity = Gravity.CENTER
            textSize = 17f
            val avatarColors = intArrayOf(
                Color.rgb(241, 229, 255),
                Color.rgb(255, 239, 196),
                Color.rgb(220, 244, 230),
                Color.rgb(255, 225, 211),
                Color.rgb(220, 238, 255),
                Color.rgb(250, 225, 237)
            )
            val foregroundColors = intArrayOf(
                Color.rgb(112, 67, 174),
                Color.rgb(135, 95, 20),
                Color.rgb(43, 119, 78),
                Color.rgb(159, 78, 40),
                Color.rgb(52, 104, 151),
                Color.rgb(145, 62, 105)
            )
            val colorIndex = Math.floorMod(chat.title.hashCode(), avatarColors.size)
            setTextColor(foregroundColors[colorIndex])
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(avatarColors[colorIndex])
            }
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
        }
        row.addView(avatar)

        val details = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleLine = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val title = TextView(this).apply {
            text = (if (chat.favorite) "★ " else "") +
                (if (chat.type == "Канал") "# " else "") + chat.title
            textSize = 16f
            setTextColor(getColor(R.color.text_primary))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleLine.addView(title)
        titleLine.addView(TextView(this).apply {
            text = chat.time
            textSize = 12f
            fontFeatureSettings = "tnum"
            setSingleLine()
            maxWidth = dp(108)
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(getColor(R.color.text_secondary))
            setPaddingRelative(dp(8), 0, 0, 0)
        })
        details.addView(titleLine)

        val preview = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(24)
            setPadding(0, dp(2), 0, 0)
        }
        preview.addView(TextView(this).apply {
            text = chat.lastMessage
            textSize = 14f
            setTextColor(getColor(R.color.text_secondary))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, -2, 1f))
        if (chat.pinned) {
            preview.addView(android.widget.ImageView(this).apply {
                setImageResource(R.drawable.ic_chat_pinned)
                imageTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.text_secondary))
                contentDescription = "Закреплённый чат"
            }, LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginStart = dp(6) })
        }
        if (chat.unread > 0) {
            preview.addView(TextView(this).apply {
                text = if (chat.unread > 99) "99+" else chat.unread.toString()
                contentDescription = "Непрочитанных сообщений — ${chat.unread}"
                gravity = Gravity.CENTER
                textSize = 12f
                minimumWidth = dp(22)
                minimumHeight = dp(22)
                setPadding(dp(6), 0, dp(6), 0)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(getColor(R.color.on_accent))
                setBackgroundResource(R.drawable.bg_chat_unread)
                if (chat.muted) {
                    backgroundTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.block))
                    setTextColor(getColor(R.color.text_secondary))
                }
            }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) })
        }
        details.addView(preview)
        row.addView(details)
        return row
    }

    // Разделитель начинается под аватаром, как в компактных списках диалогов.
    private fun addChatDivider() {
        chatsList.addView(View(this).apply {
            setBackgroundColor(getColor(R.color.outline))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1).apply {
                marginStart = dp(76)
            }
        })
    }

    private fun initials(name: String): String =
        name.split(" ").take(2).mapNotNull { it.firstOrNull()?.toString() }.joinToString("")

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private data class ChatPreview(
        val title: String,
        val type: String,
        val lastMessage: String,
        val time: String,
        val avatar: String,
        var unread: Int,
        var favorite: Boolean = false,
        var pinned: Boolean = false,
        var muted: Boolean = false,
        val id: String = LocalChats.defaultId(type, title),
        val lastActivity: Long = 0L,
        val emptyChat: Boolean = false,
        val owned: Boolean = false
    )
}

