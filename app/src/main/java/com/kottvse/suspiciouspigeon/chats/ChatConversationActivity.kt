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
import androidx.core.widget.NestedScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.kottvse.suspiciouspigeon.R
import com.google.android.material.card.MaterialCardView

// Кликабельный локальный прототип личного чата и беседы.
class ChatConversationActivity : AppCompatActivity() {
    private lateinit var messageList: LinearLayout
    private lateinit var messageInput: EditText
    private lateinit var conversationScroll: NestedScrollView
    private lateinit var sendButton: Button
    private lateinit var voiceButton: Button
    private val messages = mutableListOf(
        DemoMessage("Мария Лебедева", "Привет! Ты сегодня свободен?", false, "10:34"),
        DemoMessage("Вы", "Привет! Да, после шести могу.", true, "10:36"),
        DemoMessage("Мария Лебедева", "Отлично, давай тогда встретимся у парка 🙂", false, "10:42")
    )
    private var muted = false
    private var chatTitle = "Мария Лебедева"
    private var chatType = "Личные"
    private var chatAvatar = "МЛ"
    private val attachmentPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) toast("Вложение выбрано (демо)")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_chat_conversation)
        // Insets держат верхний контент ниже выреза камеры и системной строки состояния.
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.chatConversationRoot)) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        chatTitle = intent.getStringExtra(EXTRA_TITLE) ?: chatTitle
        chatType = intent.getStringExtra(EXTRA_TYPE) ?: chatType
        chatAvatar = intent.getStringExtra(EXTRA_AVATAR) ?: chatAvatar
        if (chatType == "Беседа") {
            messages.clear()
            messages.addAll(
                listOf(
                    DemoMessage("Мария Лебедева", "Кто-нибудь уже выбрал место для встречи?", false, "10:31", "МЛ"),
                    DemoMessage("Илья Петров", "Можно собраться в кофейне рядом с парком.", false, "10:33", "ИП"),
                    DemoMessage("Екатерина Смирнова", "Я за! Там есть большой стол.", false, "10:35", "ЕС"),
                    DemoMessage("Вы", "Отлично, тогда давайте в 18:30.", true, "10:37", "Я"),
                    DemoMessage("Сергей Волков", "Подтверждаю, буду.", false, "10:39", "СВ")
                )
            )
        }

        findViewById<TextView>(R.id.conversationTitle).text = chatTitle
        findViewById<TextView>(R.id.conversationSubtitle).text =
            if (chatType == "Беседа") "участники недавно были в сети" else "был(а) недавно"
        findViewById<TextView>(R.id.conversationAvatar).text = chatAvatar
        messageList = findViewById(R.id.messageList)
        messageInput = findViewById(R.id.messageInput)
        conversationScroll = findViewById(R.id.conversationScroll)
        renderMessages()

        findViewById<Button>(R.id.conversationBack).setOnClickListener { finish() }
        findViewById<View>(R.id.conversationProfileTarget).setOnClickListener { showChatProfile() }
        findViewById<Button>(R.id.conversationCall).setOnClickListener { toast("Звонки появятся позже") }
        findViewById<Button>(R.id.conversationMenu).setOnClickListener { showChatMenu(it) }
        sendButton = findViewById(R.id.messageSend)
        voiceButton = findViewById(R.id.messageVoice)
        sendButton.setOnClickListener { sendMessage() }
        updateComposerActions()
        messageInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = updateComposerActions()
            override fun afterTextChanged(s: Editable?) = Unit
        })
        findViewById<Button>(R.id.messageSticker).setOnClickListener { showEmojiPicker() }
        findViewById<Button>(R.id.messageAttach).setOnClickListener { showAttachmentOptions() }
        findViewById<Button>(R.id.messageVoice).setOnClickListener { toast("Запись голосового сообщения появится позже") }
    }

    // Отображаем тестовую переписку пузырями, различая отправителя выравниванием.
    private fun renderMessages() {
        messageList.removeAllViews()
        messages.forEach { message ->
            val messageRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = if (message.isOutgoing) Gravity.END or Gravity.CENTER_VERTICAL else Gravity.START or Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            }
            val bubble = MaterialCardView(this).apply {
                radius = dp(16).toFloat()
                cardElevation = 0f
                setCardBackgroundColor(getColor(if (message.isOutgoing) R.color.navigation_active else R.color.block))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginStart = dp(6)
                    marginEnd = dp(6)
                }
            }
            val content = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(8), dp(12), dp(6))
            }
            if (!message.isOutgoing && chatType == "Беседа") {
                content.addView(TextView(this).apply {
                    text = message.sender
                    textSize = 12f
                    setTextColor(getColor(R.color.navigation_active))
                })
            }
            content.addView(TextView(this).apply {
                text = message.body
                textSize = 16f
                setTextColor(getColor(R.color.white))
            })
            content.addView(TextView(this).apply {
                text = message.time
                textSize = 10f
                gravity = Gravity.END
                setTextColor(getColor(android.R.color.darker_gray))
            })
            // Выбранная реакция отображается под сообщением и сохраняется в демо-состоянии.
            message.reaction?.let { reaction ->
                content.addView(TextView(this).apply {
                    text = reaction
                    textSize = 15f
                    setTextColor(getColor(R.color.white))
                    gravity = Gravity.END
                })
            }
            bubble.setOnLongClickListener {
                showMessageActions(bubble, message)
                true
            }
            bubble.addView(content)

            // В беседе у каждого сообщения есть компактный аватар отправителя.
            if (chatType == "Беседа" && !message.isOutgoing) {
                messageRow.addView(createSenderAvatar(message.avatar))
            }
            messageRow.addView(bubble)
            if (chatType == "Беседа" && message.isOutgoing) {
                messageRow.addView(createSenderAvatar(message.avatar))
            }
            messageList.addView(messageRow)
        }
        conversationScroll.post { conversationScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun createSenderAvatar(initials: String): TextView =
        TextView(this).apply {
            text = initials
            gravity = Gravity.CENTER
            textSize = 10f
            setTextColor(getColor(R.color.white))
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(0xFF5968B8.toInt() xor (initials.hashCode() and 0x00303030))
            }
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(30))
        }

    // Меняем микрофон на отправку, когда пользователь начал писать.
    private fun updateComposerActions() {
        val hasText = messageInput.text.toString().isNotBlank()
        sendButton.visibility = if (hasText) View.VISIBLE else View.GONE
        voiceButton.visibility = if (hasText) View.GONE else View.VISIBLE
    }

    // Долгое нажатие показывает привычные быстрые действия над сообщением.
    private fun showMessageActions(anchor: View, message: DemoMessage) {
        android.widget.PopupMenu(this, anchor).apply {
            menu.add("Ответить").setOnMenuItemClickListener {
                messageInput.setText("${message.sender}: ")
                messageInput.setSelection(messageInput.text.length)
                true
            }
            menu.add("Скопировать").setOnMenuItemClickListener {
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Сообщение", message.body))
                toast("Сообщение скопировано")
                true
            }
            menu.add(if (message.reaction == null) "Поставить реакцию" else "Изменить реакцию").setOnMenuItemClickListener {
                val reactions = arrayOf("❤️", "👍", "😂", "😮", "😢", "🔥", "Убрать реакцию")
                AlertDialog.Builder(this@ChatConversationActivity)
                    .setTitle("Реакция")
                    .setItems(reactions) { _, index ->
                        message.reaction = if (index == reactions.lastIndex) null else reactions[index]
                        renderMessages()
                    }
                    .show()
                true
            }
            menu.add("Переслать").setOnMenuItemClickListener {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "${message.sender}: ${message.body}")
                }
                startActivity(Intent.createChooser(sendIntent, "Переслать сообщение"))
                true
            }
            if (message.isOutgoing) {
                menu.add("Изменить").setOnMenuItemClickListener {
                    val input = EditText(this@ChatConversationActivity).apply { setText(message.body) }
                    AlertDialog.Builder(this@ChatConversationActivity)
                        .setTitle("Изменить сообщение")
                        .setView(input)
                        .setNegativeButton("Отмена", null)
                        .setPositiveButton("Сохранить") { _, _ ->
                            message.body = input.text.toString()
                            renderMessages()
                        }
                        .show()
                    true
                }
                menu.add("Удалить").setOnMenuItemClickListener {
                    AlertDialog.Builder(this@ChatConversationActivity)
                        .setMessage("Удалить сообщение?")
                        .setNegativeButton("Отмена", null)
                        .setPositiveButton("Удалить") { _, _ ->
                            messages.remove(message)
                            renderMessages()
                        }
                        .show()
                    true
                }
            }
            show()
        }
    }

    private fun sendMessage() {
        val body = messageInput.text.toString().trim()
        if (body.isEmpty()) return
        messages.add(DemoMessage("Вы", body, true, "сейчас"))
        messageInput.text.clear()
        updateComposerActions()
        renderMessages()
    }

    // Действия над текущим диалогом остаются локальными заглушками.
    private fun showChatMenu(anchor: View) {
        android.widget.PopupMenu(this, anchor).apply {
            menu.add(if (muted) "Включить уведомления" else "Выключить уведомления").setOnMenuItemClickListener {
                muted = !muted
                toast(if (muted) "Уведомления выключены" else "Уведомления включены")
                true
            }
            menu.add("Поиск").setOnMenuItemClickListener {
                val queryInput = EditText(this@ChatConversationActivity).apply { hint = "Текст сообщения" }
                AlertDialog.Builder(this@ChatConversationActivity)
                    .setTitle("Поиск в чате")
                    .setView(queryInput)
                    .setPositiveButton("Найти") { _, _ ->
                        val query = queryInput.text.toString()
                        val found = messages.count { it.body.contains(query, ignoreCase = true) }
                        toast("Найдено сообщений: $found")
                    }
                    .setNegativeButton("Отмена", null)
                    .show()
                true
            }
            menu.add("Очистить историю").setOnMenuItemClickListener {
                AlertDialog.Builder(this@ChatConversationActivity)
                    .setMessage("Очистить локальную историю этого диалога?")
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Очистить") { _, _ ->
                        messages.clear()
                        renderMessages()
                    }
                    .show()
                true
            }
            menu.add("Удалить чат").setOnMenuItemClickListener {
                AlertDialog.Builder(this@ChatConversationActivity)
                    .setMessage("Удалить чат из списка (демо)?")
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Удалить") { _, _ -> finish() }
                    .show()
                true
            }
            show()
        }
    }

    // Расширенная карточка профиля/беседы и переходы по существующим действиям.
    private fun showChatProfile() {
        val details = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(4))
        }
        details.addView(TextView(this).apply {
            text = if (chatType == "Беседа") "Беседа · 8 участников" else "@${chatTitle.lowercase().replace(" ", "_")}"
            setTextColor(getColor(R.color.navigation_active))
            textSize = 14f
        })
        details.addView(TextView(this).apply {
            text = if (chatType == "Беседа") "Обсуждаем планы и делимся новостями." else "На связи, пишите в любое время."
            setTextColor(getColor(R.color.white))
            setPadding(0, dp(12), 0, dp(12))
        })
        val mediaButtons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Медиа", "Файлы", "Ссылки", "Опросы", "Голосовые").forEach { section ->
            mediaButtons.addView(TextView(this).apply {
                text = section
                textSize = 12f
                setTextColor(getColor(R.color.navigation_active))
                setPadding(dp(4), dp(8), dp(4), dp(8))
                setOnClickListener { toast("Раздел «$section» пока пуст (демо)") }
            })
        }
        details.addView(mediaButtons)
        AlertDialog.Builder(this)
            .setTitle(chatTitle)
            .setView(details)
            .setNeutralButton(if (muted) "Включить звук" else "Выключить звук") { _, _ ->
                muted = !muted
                toast(if (muted) "Уведомления выключены" else "Уведомления включены")
            }
            .setNegativeButton("Закрыть", null)
            .setPositiveButton("Чат") { _, _ -> conversationScroll.smoothScrollTo(0, messageList.height) }
            .show()
    }

    private fun showEmojiPicker() {
        val emojis = arrayOf("😀", "😂", "❤️", "👍", "🎉", "😎", "🙏", "🐦")
        AlertDialog.Builder(this)
            .setTitle("Эмодзи и стикеры")
            .setItems(emojis) { _, index ->
                val cursor = messageInput.selectionStart.coerceAtLeast(0)
                messageInput.text.insert(cursor, emojis[index])
            }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun showAttachmentOptions() {
        AlertDialog.Builder(this)
            .setTitle("Прикрепить")
            .setItems(arrayOf("Фото или видео", "Файл", "Статья")) { _, choice ->
                when (choice) {
                    0 -> openContentPicker("image/*")
                    1 -> openContentPicker("*/*")
                    else -> toast("Создание статьи появится позже")
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun openContentPicker(mimeType: String) {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = mimeType
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        try {
            attachmentPicker.launch(intent)
        } catch (_: android.content.ActivityNotFoundException) {
            toast("На устройстве нет приложения для выбора файла")
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private data class DemoMessage(
        val sender: String,
        var body: String,
        val isOutgoing: Boolean,
        val time: String,
        val avatar: String = sender.take(1),
        var reaction: String? = null
    )

    companion object {
        const val EXTRA_TITLE = "chat_title"
        const val EXTRA_TYPE = "chat_type"
        const val EXTRA_AVATAR = "chat_avatar"
    }
}
