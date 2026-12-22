package com.kottvse.suspiciouspigeon.chats

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.appcompat.app.AppCompatActivity
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.profille.ProfileActivity
import com.kottvse.suspiciouspigeon.settings.SettingsActivity
import com.kottvse.suspiciouspigeon.wall.WallActivity
import com.kottvse.suspiciouspigeon.ui.StyledActionSheet
import com.google.android.material.card.MaterialCardView
import java.util.concurrent.TimeUnit

// Экран обзора существующих и демонстрационных чатов.
class ChatsActivity : AppCompatActivity() {
    private lateinit var chatsList: LinearLayout
    private lateinit var searchInput: EditText
    private val chats = mutableListOf(
        ChatPreview("Мария Лебедева", "Личные", "Ты: Тогда увидимся после работы!", "10:42", "МЛ", 2),
        ChatPreview("Соседи · беседа", "Беседа", "Илья: Кто заберёт посылку?", "10:18", "С", 4),
        ChatPreview("Городские новости", "Канал", "Перекрытие улицы в субботу", "09:56", "ГН", 0),
        ChatPreview("Александр Воронов", "Личные", "Отправил фотографию", "Вчера", "АВ", 0),
        ChatPreview("Книжный клуб", "Беседа", "Анна: Книга уже у меня", "Вчера", "КК", 1),
        ChatPreview("Музыкальный клуб", "Канал", "Новый плейлист недели", "Пн", "♫", 0),
        ChatPreview("Екатерина Смирнова", "Личные", "Спасибо большое 🙂", "Вс", "ЕС", 0),
        ChatPreview("Поездка на дачу", "Беседа", "Сергей: Выезжаем в 9:00", "Сб", "ПД", 3),
        ChatPreview("Волонтёры района", "Канал", "Сбор вещей открыт", "Пт", "В", 0),
        ChatPreview("Дмитрий Орлов", "Личные", "Созвонимся завтра", "12.06", "ДО", 0),
        ChatPreview("Семья", "Беседа", "Мама: Всем хорошего дня!", "11.06", "С", 5),
        ChatPreview("Sapphire Integrated", "Сервис", "Добро пожаловать в мессенджер", "10.06", "SI", 0)
    )

    private val availableUsers = listOf(
        "Анна Смирнова", "Дмитрий Орлов", "Екатерина Смирнова",
        "Илья Петров", "Мария Лебедева", "Сергей Волков"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_chats)
        // Insets держат верхний контент ниже выреза камеры и системной строки состояния.
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        chatsList = findViewById(R.id.chatsList)
        searchInput = findViewById(R.id.chatSearch)
        renderChats()

        // Поиск обновляет список сразу при вводе названия или текста сообщения.
        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = renderChats()
            override fun afterTextChanged(s: Editable?) = Unit
        })

        findViewById<Button>(R.id.chatsMenuButton).setOnClickListener { showHeaderMenu(it) }
        findViewById<Button>(R.id.createChatButton).setOnClickListener { showCreateOptions() }

        // Отмечаем текущий пункт и переключаемся между существующими основными экранами.
        setupBottomNavigation()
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
                    overridePendingTransition(0, 0)
                    finish()
                }
            }
        }
    }

    // Верхнее меню содержит избранное, VPN-заглушку и создание чатов.
    private fun showHeaderMenu(anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add("Избранное").setOnMenuItemClickListener {
                showFavorites()
                true
            }
            menu.add("VPN").setOnMenuItemClickListener {
                toast("Настройка VPN появится позже")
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
        startActivity(Intent(this, target).apply {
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
                if (chats.none { it.title == user && it.type == "Личные" }) {
                    chats.add(0, ChatPreview(user, "Личные", "Чат создан", "сейчас", initials(user), 0))
                    renderChats()
                }
                toast("Открыт личный чат: $user")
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
                    chats.add(0, ChatPreview(name, type, "Чат создан", "сейчас", initials(name), 0))
                    renderChats()
                } else {
                    toast("Введите название")
                }
            }
            .show()
    }

    // Показываем только подходящие результаты поиска, сохраняя исходный порядок списка.
    private fun renderChats() {
        if (!::chatsList.isInitialized) return
        chatsList.removeAllViews()
        val query = searchInput.text.toString().trim()
        val filtered = chats.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.lastMessage.contains(query, ignoreCase = true)
        }.sortedByDescending { it.pinned }
        filtered.forEachIndexed { index, chat ->
            chatsList.addView(createChatRow(chat))
            if (index != filtered.lastIndex) addChatDivider()
        }
        if (filtered.isEmpty()) {
            chatsList.addView(TextView(this).apply {
                text = "Ничего не найдено"
                gravity = Gravity.CENTER
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, dp(36), 0, dp(36))
            })
        }
    }

    // Контекстное меню строки чата: закрепление, избранное, уведомления и состояние прочтения.
    private fun showChatContextMenu(anchor: View, chat: ChatPreview) {
        PopupMenu(this, anchor).apply {
            menu.add(if (chat.pinned) "Открепить" else "Закрепить").setOnMenuItemClickListener {
                chat.pinned = !chat.pinned
                renderChats()
                true
            }
            menu.add(if (chat.favorite) "Убрать из избранного" else "В избранное").setOnMenuItemClickListener {
                chat.favorite = !chat.favorite
                renderChats()
                true
            }
            menu.add(if (chat.muted) "Включить уведомления" else "Выключить уведомления").setOnMenuItemClickListener {
                chat.muted = !chat.muted
                toast(if (chat.muted) "Чат без звука" else "Уведомления включены")
                true
            }
            menu.add(if (chat.unread == 0) "Отметить непрочитанным" else "Отметить прочитанным").setOnMenuItemClickListener {
                chat.unread = if (chat.unread == 0) 1 else 0
                renderChats()
                true
            }
            menu.add("Удалить чат").setOnMenuItemClickListener {
                AlertDialog.Builder(this@ChatsActivity)
                    .setMessage("Удалить «${chat.title}» из списка?")
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Удалить") { _, _ ->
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
            setPadding(dp(14), dp(10), dp(14), dp(10))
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
            setTextColor(getColor(R.color.avatar_foreground))
            textSize = 16f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setBackgroundResource(R.drawable.bg_avatar)
            layoutParams = LinearLayout.LayoutParams(dp(54), dp(54))
        }
        row.addView(avatar)

        val details = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(8), 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleLine = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = (if (chat.favorite) "★ " else "") + (if (chat.type == "Канал") "◉ " else if (chat.type == "Беседа") "👥 " else "") + chat.title
            textSize = 16f
            setTextColor(getColor(R.color.text_primary))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val time = TextView(this).apply {
            text = chat.time
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
        }
        titleLine.addView(title)
        titleLine.addView(time)
        details.addView(titleLine)

        val messageLine = TextView(this).apply {
            text = "${if (chat.type == "Канал") "" else chat.lastMessage.substringBefore(":").let { if (chat.lastMessage.contains(":")) "$it: " else "" }}${chat.lastMessage.substringAfter(": ")}"
            textSize = 14f
            setTextColor(getColor(R.color.text_secondary))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        details.addView(messageLine)
        row.addView(details)

        if (chat.unread > 0) {
            val unread = TextView(this).apply {
                text = chat.unread.toString()
                gravity = Gravity.CENTER
                textSize = 12f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(getColor(R.color.avatar_foreground))
                setBackgroundResource(R.drawable.bg_avatar)
                layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
            }
            row.addView(unread)
        }
        return row
    }

    // Разделитель начинается под аватаром, как в компактных списках диалогов.
    private fun addChatDivider() {
        chatsList.addView(View(this).apply {
            setBackgroundColor(0x332C2C31)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply {
                marginStart = dp(80)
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
        var muted: Boolean = false
    )
}

