package com.kottvse.suspiciouspigeon.chats

import android.content.Intent
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.kottvse.suspiciouspigeon.modern
import com.kottvse.suspiciouspigeon.design
import com.kottvse.suspiciouspigeon.glass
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
class ChatsActivity : com.kottvse.suspiciouspigeon.PigeonActivity() {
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
        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = renderChats()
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
        val key = intent.getStringExtra("favorite_id")
        intent.removeExtra("favorite_id")
        if (key != null) chats.find { it.id == key && it.favorite }?.let { openChat(it) }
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
        chats.removeAll { hiddenChats().contains(it.id) }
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
    private fun checkRelease() {
        toast("Проверяю GitHub Releases…")
        val version = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        Thread {
            val result = runCatching {
                val c = java.net.URL("https://api.github.com/repos/Kottvse/SuspiciousPigeon/releases/latest")
                    .openConnection() as java.net.HttpURLConnection
                try {
                    c.connectTimeout = 7000
                    c.readTimeout = 7000
                    if (c.responseCode == 404) "Нет доступных публичных релизов"
                    else {
                        val tag = org.json.JSONObject(c.inputStream.bufferedReader().use { it.readText() }).getString("tag_name")
                        "Установлена версия $version\nПоследний релиз GitHub — $tag"
                    }
                } finally { c.disconnect() }
            }.getOrDefault("Не удалось проверить обновления")
            runOnUiThread {
                if (!isFinishing && !isDestroyed) AlertDialog.Builder(this).setTitle("SuspiciousPigeon")
                    .setMessage(result).setNegativeButton("Закрыть", null)
                    .setPositiveButton("Релизы") { _, _ ->
                        runCatching { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(
                            "https://github.com/Kottvse/SuspiciousPigeon/releases"))) }.onFailure { toast("Нет браузера") }
                    }.show()
            }
        }.start()
    }

    private val restore = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { storage.importChat(uri) } }
            if (result.isSuccess) {
                refreshChats()
                toast("Копия добавлена отдельным чатом")
            } else toast("Не удалось прочитать архив")
        }
    }
    private val flock by lazy { getSharedPreferences("flocks",0) }
    private fun showFlocks() {
        val folders = chats.mapNotNull { flock.getString(it.id,null) }.distinct().sorted()
        AlertDialog.Builder(this).setTitle("Стая · папки")
            .setItems((folders + "＋ Создать папку").toTypedArray()) { _, i ->
                if (i == folders.size) {
                    val input = EditText(this).apply { hint = "Например, 🎮 Друзья" }
                    AlertDialog.Builder(this).setTitle("Название и значок").setView(input)
                        .setPositiveButton("Выбрать чаты") { _, _ ->
                            val name = input.text.toString().trim().take(60)
                            if (name.isNotBlank()) editFlock(name)
                        }.show()
                } else {
                    val members = chats.filter { flock.getString(it.id,null) == folders[i] }
                    AlertDialog.Builder(this).setTitle(folders[i])
                        .setItems(members.map { it.title }.toTypedArray()) { _, j -> openChat(members[j]) }
                        .setPositiveButton("Изменить") { _, _ -> editFlock(folders[i]) }.show()
                }
            }.show()
    }

    private fun editFlock(name: String) {
        val items = chats.toList()
        val checked = BooleanArray(items.size) { flock.getString(items[it].id,null) == name }
        AlertDialog.Builder(this).setTitle("Одна папка на чат")
            .setMultiChoiceItems(items.map { it.title }.toTypedArray(),checked) { _, i, v -> checked[i] = v }
            .setPositiveButton("Сохранить") { _, _ ->
                val change = flock.edit()
                items.forEachIndexed { i, chat ->
                    if (checked[i]) change.putString(chat.id,name)
                    else if (flock.getString(chat.id,null) == name) change.remove(chat.id)
                }
                change.apply()
            }.show()
    }

    private fun companion() {
        val count = getSharedPreferences("feathers",0).getInt("count",0)
        val bird = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 58f
            text = "🕊️"
            contentDescription = "Погладить голубя"
            setOnClickListener {
                text = listOf("🕊️💕","🕊️✨","🕊️🌾","🕊️💤").random()
                animate().rotation(-12f).translationY(-dp(12).toFloat()).setDuration(150).withEndAction {
                    animate().rotation(0f).translationY(0f).setDuration(150).start()
                }.start()
            }
        }
        val rank = when { count >= 100 -> "🏆 Почтмейстер"; count >= 25 -> "🥇 Вестник"; count >= 5 -> "🥈 Курьер"; else -> "🐣 Птенец" }
        AlertDialog.Builder(this).setTitle(rank).setView(bird)
            .setMessage("Перья · $count\nЗа каждое текстовое сообщение даётся одно перо. Новые значки открываются за 5, 25 и 100 перьев.")
            .setPositiveButton("Закрыть",null).show()
    }

    private fun showHeaderMenu(anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add("Гнездо · заметки и файлы").setOnMenuItemClickListener {
                val id = "personal-nest"
                if (hiddenChats().contains(id)) toast("Гнездо в скрытых чатах")
                else openChat(chats.find { it.id == id } ?: ChatPreview("Гнездо","Личные","","","🪺",0,
                    id = id,emptyChat = true, favorite = true))
                true
            }
            menu.add("Стая · папки").setOnMenuItemClickListener { showFlocks(); true }
            menu.add("Голубь и перья").setOnMenuItemClickListener { companion(); true }
            menu.add("Связь с ПК · аккаунты и звонки").setOnMenuItemClickListener {
                addressDialog(true)
                true
            }
            menu.add("Браузер").setOnMenuItemClickListener {
                addressDialog(false)
                true
            }
            menu.add("Онлайн-комната").setOnMenuItemClickListener {
                startActivity(Intent(this@ChatsActivity, RoomActivity::class.java))
                true
            }
            menu.add("Скрытые чаты").setOnMenuItemClickListener {
                verifyOwner {
                    val hidden = hiddenChats().all.keys.mapNotNull { id ->
                        val sample = samples.find { it.id == id }
                        storage.entry(id)?.let { chatFromRecord(it, sample) } ?: sample
                    }
                    if (hidden.isEmpty()) toast("Удерживайте чат, чтобы скрыть его")
                    else AlertDialog.Builder(this@ChatsActivity).setTitle("Скрытые чаты")
                        .setItems(hidden.map { it.title }.toTypedArray()) { _, i ->
                            val item = hidden[i]
                            AlertDialog.Builder(this@ChatsActivity).setTitle(item.title)
                                .setPositiveButton("Открыть") { _, _ -> openChat(item) }
                                .setNeutralButton("Вернуть в список") { _, _ ->
                                    hiddenChats().edit().remove(item.id).apply()
                                    refreshChats()
                                }.show()
                        }.show().window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                }
                true
            }
            menu.add("Восстановить чат из ZIP").setOnMenuItemClickListener {
                AlertDialog.Builder(this@ChatsActivity).setTitle("Восстановление")
                    .setMessage("Используйте только свои архивы. Копия появится в общем списке отдельным чатом.")
                    .setPositiveButton("Выбрать ZIP") { _, _ -> restore.launch(arrayOf("application/zip","application/x-zip-compressed")) }
                    .setNegativeButton("Отмена",null).show()
                true
            }
            menu.add("Центр обновлений").setOnMenuItemClickListener {
                val version = packageManager.getPackageInfo(packageName,0).versionName
                AlertDialog.Builder(this@ChatsActivity).setTitle("SuspiciousPigeon · $version")
                    .setMessage("2.3   Связь с ПК\nСетевые аккаунты, звонки, общие видео, жесты и настройка навигации.\n\n2.2   Общение и приватность\nВетки, перевод, редактор фото, общие задачи и блокировка приложения.\n\n2.1   Оформление\nДва дизайна, папки, опросы и резервные копии.\n\n2.0   Онлайн-комнаты\nГолосовой плеер, скрытые чаты и комнаты.\n\n1.8   Голосовые\nВолна и перемотка по записи.")
                    .setPositiveButton("Проверить GitHub") { _,_ -> checkRelease() }
                    .setNegativeButton("Закрыть",null).show()
                true
            }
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
        FavoritesWidget.refresh(this)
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
                text = "Ничего не найдено"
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
            addSectionLabel(if (query.isBlank()) "Все чаты" else "Результаты")
            addChatRows(unpinned)
        } else {
            addSectionLabel(if (query.isBlank()) "Все чаты" else "Результаты")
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
            if (!modern && index != items.lastIndex) addChatDivider()
        }
    }

    // Контекстное меню строки чата: закрепление, избранное, уведомления и состояние прочтения.
    private fun showChatContextMenu(anchor: View, chat: ChatPreview) {
        PopupMenu(this, anchor).apply {
            menu.add("Скрыть чат").setOnMenuItemClickListener {
                verifyOwner {
                    storeChat(chat)
                    hiddenChats().edit().putBoolean(chat.id, true).apply()
                    refreshChats()
                }
                true
            }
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
            setPadding(dp(14), dp(10), dp(14), dp(10))
            if (modern) {
                background = glass(23)
                elevation = dp(1).toFloat()
                setPadding(dp(14),dp(15),dp(14),dp(15))
                layoutParams = LinearLayout.LayoutParams(-1,-2).apply {
                    setMargins(dp(12),dp(4),dp(12),dp(5))
                }
            }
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
            setPadding(dp(12), 0, dp(8), 0)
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
        val timeColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(
                dp(56),
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(6) }
        }
        timeColumn.addView(TextView(this).apply {
            text = chat.time
            textSize = 12f
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            isSingleLine = true
            setTextColor(getColor(R.color.text_secondary))
        })
        timeColumn.addView(android.widget.ImageView(this).apply {
            setImageResource(R.drawable.ic_chat_pinned)
            visibility = if (chat.pinned) View.VISIBLE else View.GONE
            layoutParams = LinearLayout.LayoutParams(dp(14), dp(14)).apply {
                gravity = Gravity.END
                topMargin = dp(2)
            }
            contentDescription = if (chat.pinned) "Закреплённый чат" else null
        })
        titleLine.addView(title)
        titleLine.addView(timeColumn)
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
                setTextColor(getColor(R.color.on_accent))
                setBackgroundResource(R.drawable.bg_chat_unread)
                layoutParams = LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginStart = dp(8) }
            }
            row.addView(unread)
        }
        return row
    }

    // Разделитель начинается под аватаром, как в компактных списках диалогов.
    private fun addChatDivider() {
        chatsList.addView(View(this).apply {
            setBackgroundColor(getColor(R.color.outline))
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
        var muted: Boolean = false,
        val id: String = LocalChats.defaultId(type, title),
        val lastActivity: Long = 0L,
        val emptyChat: Boolean = false,
        val owned: Boolean = false
    )
}
