package com.kottvse.suspiciouspigeon.chats

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.NestedScrollView
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.data.Chat
import com.kottvse.suspiciouspigeon.data.ChatStore
import com.kottvse.suspiciouspigeon.data.ChatType
import com.kottvse.suspiciouspigeon.profille.ProfileActivity
import com.kottvse.suspiciouspigeon.settings.SettingsActivity
import com.kottvse.suspiciouspigeon.ui.PigeonWeight
import com.kottvse.suspiciouspigeon.ui.StyledActionSheet
import com.kottvse.suspiciouspigeon.ui.applySoftAvatar
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets
import com.kottvse.suspiciouspigeon.ui.dp
import com.kottvse.suspiciouspigeon.ui.roundedDrawable
import com.kottvse.suspiciouspigeon.ui.setPigeonFont
import com.kottvse.suspiciouspigeon.wall.WallActivity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Список диалогов. Все данные читаются из ChatStore и сохраняются между запусками. */
class ChatsActivity : AppCompatActivity() {
    private lateinit var chatsList: LinearLayout
    private lateinit var searchInput: EditText
    private lateinit var chatsScroll: NestedScrollView
    private lateinit var filterRow: LinearLayout
    private var activeFilter = ChatFilter.ALL

    private val availableUsers = listOf(
        "Анна Смирнова", "Дмитрий Орлов", "Екатерина Смирнова",
        "Илья Петров", "Мария Лебедева", "Сергей Волков"
    )

    private enum class ChatFilter(val label: String) {
        ALL("Все"), PERSONAL("Личные"), GROUPS("Беседы"), CHANNELS("Каналы")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_chats)
        findViewById<View>(R.id.main).applySystemAndImeInsets()

        chatsList = findViewById(R.id.chatsList)
        chatsScroll = findViewById(R.id.chatsScroll)
        searchInput = findViewById(R.id.chatSearch)
        filterRow = findViewById(R.id.chatsFilterRow)
        buildFilterChips()

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = renderChats()
            override fun afterTextChanged(s: Editable?) = Unit
        })

        findViewById<Button>(R.id.chatsMenuButton).setOnClickListener { showHeaderMenu(it) }
        findViewById<Button>(R.id.createChatButton).setOnClickListener { showCreateOptions() }
        setupBottomNavigation()
    }

    override fun onResume() {
        super.onResume()
        if (::chatsList.isInitialized) renderChats()
    }

    private fun setupBottomNavigation() {
        val destinations = listOf(
            R.id.navWall to WallActivity::class.java,
            R.id.navChats to ChatsActivity::class.java,
            R.id.navSettings to SettingsActivity::class.java,
            R.id.navProfile to ProfileActivity::class.java
        )
        destinations.forEach { (viewId, destination) ->
            val item = findViewById<LinearLayout>(viewId)
            item.isSelected = viewId == R.id.navChats
            item.setOnClickListener {
                if (viewId != R.id.navChats) {
                    startActivity(Intent(this, destination))
                    finish()
                }
            }
        }
    }

    private fun buildFilterChips() {
        filterRow.removeAllViews()
        ChatFilter.entries.forEach { filter ->
            val chip = TextView(this).apply {
                text = filter.label
                textSize = 13f
                setPigeonFont(PigeonWeight.MEDIUM)
                gravity = Gravity.CENTER
                setPadding(dp(16), 0, dp(16), 0)
                isClickable = true
                isFocusable = true
                minHeight = dp(36)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)
                ).apply { marginEnd = dp(8) }
                setOnClickListener {
                    activeFilter = filter
                    updateFilterChips()
                    renderChats()
                }
            }
            filterRow.addView(chip)
        }
        updateFilterChips()
    }

    private fun updateFilterChips() {
        ChatFilter.entries.forEachIndexed { index, filter ->
            val chip = filterRow.getChildAt(index) as? TextView ?: return@forEachIndexed
            val selected = filter == activeFilter
            chip.background = ContextCompat.getDrawable(
                this, if (selected) R.drawable.bg_chip_selected else R.drawable.bg_chip_normal
            )
            chip.setTextColor(getColor(if (selected) R.color.on_contrast else R.color.text_secondary))
            chip.setPigeonFont(if (selected) PigeonWeight.SEMIBOLD else PigeonWeight.MEDIUM)
        }
    }

    private fun chatMatchesFilter(chat: Chat): Boolean = when (activeFilter) {
        ChatFilter.ALL -> true
        ChatFilter.PERSONAL -> chat.type == ChatType.PERSONAL
        ChatFilter.GROUPS -> chat.type == ChatType.GROUP
        ChatFilter.CHANNELS -> chat.type == ChatType.CHANNEL
    }

    private fun renderChats() {
        if (!::chatsList.isInitialized) return
        chatsList.removeAllViews()
        val query = searchInput.text?.toString()?.trim().orEmpty()
        val filtered = ChatStore.getChats()
            .filter { chatMatchesFilter(it) }
            .filter {
                query.isBlank() ||
                    it.title.contains(query, ignoreCase = true) ||
                    it.lastMessage.contains(query, ignoreCase = true)
            }
            .sortedWith(
                compareByDescending<Chat> { it.pinned }.thenByDescending { it.lastMessageAt }
            )

        if (filtered.isEmpty()) {
            chatsList.addView(createEmptyState(query.isNotBlank()))
            return
        }

        val pinned = filtered.filter { it.pinned }
        val ordinary = filtered.filterNot { it.pinned }
        if (pinned.isNotEmpty()) {
            chatsList.addView(createSectionLabel("Закреплённые"))
            pinned.forEachIndexed { index, chat ->
                chatsList.addView(createChatRow(chat))
                if (index != pinned.lastIndex) addChatDivider()
            }
        }
        if (ordinary.isNotEmpty()) {
            if (pinned.isNotEmpty()) chatsList.addView(createSectionLabel("Все чаты"))
            ordinary.forEachIndexed { index, chat ->
                chatsList.addView(createChatRow(chat))
                if (index != ordinary.lastIndex) addChatDivider()
            }
        }
    }

    private fun createSectionLabel(title: String): TextView = TextView(this).apply {
        text = title
        textSize = 12f
        setTextColor(getColor(R.color.text_hint))
        setPigeonFont(PigeonWeight.SEMIBOLD)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(20), dp(12), dp(20), dp(4))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(36)
        )
    }

    private fun createEmptyState(hasQuery: Boolean): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(32), dp(72), dp(32), dp(32))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        box.addView(ImageView(this).apply {
            setImageResource(if (hasQuery) R.drawable.ic_search_24 else R.drawable.ic_nav_chats)
            setColorFilter(getColor(R.color.text_hint))
            background = roundedDrawable(getColor(R.color.input_surface), 32f)
            setPadding(dp(20), dp(20), dp(20), dp(20))
            contentDescription = null
        }, LinearLayout.LayoutParams(dp(64), dp(64)))
        box.addView(TextView(this).apply {
            text = if (hasQuery) "Ничего не найдено" else "Здесь пока пусто"
            textSize = 18f
            setPigeonFont(PigeonWeight.SEMIBOLD)
            setTextColor(getColor(R.color.text_primary))
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(6))
        })
        box.addView(TextView(this).apply {
            text = if (hasQuery) "Попробуйте изменить запрос или выбрать другой фильтр." else "Начните разговор или создайте новую беседу."
            textSize = 14f
            setPigeonFont(PigeonWeight.REGULAR)
            setTextColor(getColor(R.color.text_secondary))
            gravity = Gravity.CENTER
            setLineSpacing(dp(2).toFloat(), 1f)
        })
        return box
    }

    private fun createChatRow(chat: Chat): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(10), dp(20), dp(10))
            minimumHeight = dp(76)
            isClickable = true
            isFocusable = true
            setBackgroundResource(selectableBackgroundResource())
            contentDescription = buildString {
                append(chat.title)
                if (chat.lastMessage.isNotEmpty()) append(", ").append(chat.lastMessage)
                if (chat.unread > 0) append(", непрочитанных ").append(chat.unread)
            }
            setOnClickListener { openChat(chat) }
            setOnLongClickListener {
                showChatContextMenu(it, chat)
                true
            }
        }

        val avatar = TextView(this).apply {
            text = chat.avatar.ifBlank { initials(chat.title) }
            applySoftAvatar(chat.title, 52, 17f)
            layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
            contentDescription = null
        }
        row.addView(avatar)

        val details = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, dp(8), 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleLine = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        if (chat.type == ChatType.GROUP || chat.type == ChatType.CHANNEL) {
            titleLine.addView(ImageView(this).apply {
                setImageResource(if (chat.type == ChatType.CHANNEL) R.drawable.ic_channel_24 else R.drawable.ic_group_24)
                setColorFilter(getColor(R.color.text_hint))
                contentDescription = chat.type
            }, LinearLayout.LayoutParams(dp(15), dp(15)).apply { marginEnd = dp(5) })
        }
        titleLine.addView(TextView(this).apply {
            text = chat.title
            textSize = 16f
            setPigeonFont(if (chat.unread > 0) PigeonWeight.SEMIBOLD else PigeonWeight.MEDIUM)
            setTextColor(getColor(R.color.text_primary))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        titleLine.addView(TextView(this).apply {
            text = formatListTime(chat.lastMessageAt)
            textSize = 11f
            setPigeonFont(PigeonWeight.REGULAR)
            setTextColor(getColor(R.color.text_hint))
            setPadding(dp(8), 0, 0, 0)
        })
        details.addView(titleLine)

        val previewLine = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, 0)
        }
        if (chat.muted) {
            previewLine.addView(TextView(this).apply {
                text = "🔕"
                textSize = 12f
                setPadding(0, 0, dp(4), 0)
            })
        }
        previewLine.addView(TextView(this).apply {
            text = chat.lastMessage.ifBlank { "Нет сообщений" }
            textSize = 14f
            setPigeonFont(if (chat.unread > 0) PigeonWeight.MEDIUM else PigeonWeight.REGULAR)
            setTextColor(getColor(if (chat.unread > 0) R.color.text_primary else R.color.text_secondary))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        details.addView(previewLine)
        row.addView(details)

        if (chat.unread > 0) {
            row.addView(TextView(this).apply {
                text = if (chat.unread > 99) "99+" else chat.unread.toString()
                textSize = 11f
                gravity = Gravity.CENTER
                setPigeonFont(PigeonWeight.SEMIBOLD)
                setTextColor(getColor(R.color.on_accent))
                background = ContextCompat.getDrawable(this@ChatsActivity, R.drawable.bg_unread_badge)
                minWidth = dp(24)
                setPadding(dp(6), 0, dp(6), 0)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(24)).apply {
                gravity = Gravity.CENTER_VERTICAL
            })
        }
        return row
    }

    private fun selectableBackgroundResource(): Int {
        val value = TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)
        return value.resourceId
    }

    private fun addChatDivider() {
        chatsList.addView(View(this).apply {
            setBackgroundColor(getColor(R.color.divider))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1)
            ).apply {
                marginStart = dp(86)
                marginEnd = dp(20)
            }
        })
    }

    private fun openChat(chat: Chat) {
        ChatStore.markRead(chat.id)
        if (chat.type == ChatType.CHANNEL) {
            startActivity(
                Intent(this, ChannelActivity::class.java).apply {
                    putExtra(ChannelActivity.EXTRA_TITLE, chat.title)
                    putExtra(ChannelActivity.EXTRA_AVATAR, chat.avatar)
                }
            )
        } else {
            startActivity(
                Intent(this, ChatConversationActivity::class.java).apply {
                    putExtra(ChatConversationActivity.EXTRA_CHAT_ID, chat.id)
                    putExtra(ChatConversationActivity.EXTRA_TITLE, chat.title)
                    putExtra(ChatConversationActivity.EXTRA_TYPE, chat.type)
                    putExtra(ChatConversationActivity.EXTRA_AVATAR, chat.avatar)
                }
            )
        }
    }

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

    private fun showCreateOptions() {
        StyledActionSheet.show(
            activity = this,
            title = "Новый чат",
            actions = listOf(
                StyledActionSheet.Action(
                    title = "Создать беседу",
                    subtitle = "Групповой чат с несколькими участниками",
                    icon = R.drawable.ic_group_24,
                    onClick = { promptForChatName("Новая беседа", ChatType.GROUP) }
                ),
                StyledActionSheet.Action(
                    title = "Создать канал",
                    subtitle = "Публикации от имени канала",
                    icon = R.drawable.ic_channel_24,
                    onClick = { promptForChatName("Новый канал", ChatType.CHANNEL) }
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

    private fun showFavorites() {
        val favorites = ChatStore.getChats().filter { it.favorite }
        if (favorites.isEmpty()) {
            toast("Удерживайте чат в списке, чтобы добавить его в избранное")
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

    private fun showAvailableUsers() {
        AlertDialog.Builder(this)
            .setTitle("Пользователи")
            .setItems(availableUsers.toTypedArray()) { _, index ->
                val user = availableUsers[index]
                val existing = ChatStore.findPersonalChat(user)
                val chat = existing ?: ChatStore.createChat(user, ChatType.PERSONAL, initials(user))
                renderChats()
                openChat(chat)
            }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun promptForChatName(dialogTitle: String, type: String) {
        val nameInput = EditText(this).apply {
            hint = if (type == ChatType.GROUP) "Название беседы" else "Название канала"
            setPigeonFont(PigeonWeight.REGULAR)
            setTextColor(getColor(R.color.text_primary))
            setHintTextColor(getColor(R.color.text_hint))
            background = roundedDrawable(getColor(R.color.input_surface), 14f)
            backgroundTintList = null
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        AlertDialog.Builder(this)
            .setTitle(dialogTitle)
            .setView(nameInput)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Создать") { _, _ ->
                val name = nameInput.text.toString().trim()
                if (name.isNotEmpty()) {
                    val chat = ChatStore.createChat(name, type, initials(name))
                    renderChats()
                    openChat(chat)
                } else {
                    toast("Введите название")
                }
            }
            .show()
    }

    private fun showChatContextMenu(anchor: View, chat: Chat) {
        PopupMenu(this, anchor).apply {
            menu.add(if (chat.pinned) "Открепить" else "Закрепить").setOnMenuItemClickListener {
                ChatStore.togglePinned(chat.id)
                renderChats()
                true
            }
            menu.add(if (chat.favorite) "Убрать из избранного" else "В избранное").setOnMenuItemClickListener {
                ChatStore.toggleFavorite(chat.id)
                renderChats()
                true
            }
            menu.add(if (chat.muted) "Включить уведомления" else "Выключить уведомления").setOnMenuItemClickListener {
                ChatStore.toggleMuted(chat.id)
                renderChats()
                toast(if (chat.muted) "Чат без звука" else "Уведомления включены")
                true
            }
            menu.add(if (chat.unread == 0) "Отметить непрочитанным" else "Отметить прочитанным").setOnMenuItemClickListener {
                ChatStore.toggleUnread(chat.id)
                renderChats()
                true
            }
            menu.add("Удалить чат").setOnMenuItemClickListener {
                AlertDialog.Builder(this@ChatsActivity)
                    .setTitle("Удалить чат?")
                    .setMessage("«${chat.title}» и вся его история будут удалены с этого устройства.")
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Удалить") { _, _ ->
                        ChatStore.deleteChat(chat.id)
                        renderChats()
                    }
                    .show()
                true
            }
            show()
        }
    }

    private fun formatListTime(timestamp: Long): String {
        if (timestamp <= 0L) return ""
        val now = Calendar.getInstance()
        val date = Calendar.getInstance().apply { timeInMillis = timestamp }
        val startOfToday = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val dayMs = 24 * 60 * 60 * 1000L
        return when {
            timestamp >= startOfToday -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
            timestamp >= startOfToday - dayMs -> if (SuspiciousPigeonLanguage.isEnglish(this)) "Yesterday" else "Вчера"
            timestamp >= startOfToday - 6 * dayMs -> {
                val day = SimpleDateFormat("EE", Locale.getDefault()).format(Date(timestamp))
                day.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
            }
            date.get(Calendar.YEAR) == now.get(Calendar.YEAR) ->
                SimpleDateFormat("dd.MM", Locale.getDefault()).format(Date(timestamp))
            else -> SimpleDateFormat("dd.MM.yy", Locale.getDefault()).format(Date(timestamp))
        }
    }

    private fun initials(name: String): String =
        name.split(" ").filter { it.isNotBlank() }.take(2)
            .mapNotNull { it.firstOrNull()?.uppercaseChar()?.toString() }
            .joinToString("").ifEmpty { "?" }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private object SuspiciousPigeonLanguage {
        fun isEnglish(context: android.content.Context): Boolean =
            com.kottvse.suspiciouspigeon.SuspiciousPigeonApplication.getLanguage(context) == "en"
    }
}
