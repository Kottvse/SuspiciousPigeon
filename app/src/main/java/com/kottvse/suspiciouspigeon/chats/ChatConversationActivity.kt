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
    private lateinit var replyPreview: View
    private var replyingToMessage: DemoMessage? = null
    private val messages = mutableListOf<DemoMessage>()
    private var muted = false
    private var chatTitle = "Мария Лебедева"
    private var chatType = "Личные"
    private var chatAvatar = "МЛ"
    // Список сохраняет порядок закрепления; верхняя плашка циклически его просматривает.
    private val pinnedMessages = mutableListOf<DemoMessage>()
    private var currentPinnedIndex = 0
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
        messages.clear()
        messages.addAll(createDemoMessages(isGroup = chatType == "Беседа"))
        // Несколько сообщений уже имеют реакции, чтобы визуально проверить варианты счётчиков.
        messages.getOrNull(2)?.apply {
            reactions["❤️"] = 2
            reactions["👍"] = 1
        }
        messages.getOrNull(7)?.apply {
            reactions["😂"] = 3
            myReaction = "😂"
        }
        messages.getOrNull(13)?.apply { reactions["🔥"] = 1 }

        // Закрепляем раннее и недавнее сообщения, чтобы проверить переходы по длинной истории.
        pinnedMessages.clear()
        messages.getOrNull(5)?.let(pinnedMessages::add)
        messages.getOrNull(messages.lastIndex - 5)?.let(pinnedMessages::add)
        currentPinnedIndex = pinnedMessages.lastIndex

        findViewById<TextView>(R.id.conversationTitle).text = chatTitle
        findViewById<TextView>(R.id.conversationSubtitle).text =
            if (chatType == "Беседа") "участники недавно были в сети" else "был(а) недавно"
        findViewById<TextView>(R.id.conversationAvatar).text = chatAvatar
        messageList = findViewById(R.id.messageList)
        messageInput = findViewById(R.id.messageInput)
        conversationScroll = findViewById(R.id.conversationScroll)
        replyPreview = findViewById(R.id.replyPreview)
        findViewById<Button>(R.id.replyPreviewCancel).setOnClickListener { clearReplyPreview() }
        renderMessages()
        findViewById<TextView>(R.id.conversationPinned).setOnClickListener {
            showNextPinnedMessage()
        }
        findViewById<Button>(R.id.conversationPinnedListButton).setOnClickListener {
            showPinnedMessages()
        }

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

    // Генерирует длинную, но читаемую историю с сообщениями за несколько периодов.
    private fun createDemoMessages(isGroup: Boolean): List<DemoMessage> {
        val otherName = chatTitle
        val templates = if (isGroup) {
            listOf(
                DemoMessage("Мария Лебедева", "Кто-нибудь уже выбрал место для встречи?", false, "", "МЛ"),
                DemoMessage("Илья Петров", "Можно собраться в кофейне рядом с парком.", false, "", "ИП"),
                DemoMessage("Екатерина Смирнова", "Я за! Там есть большой стол.", false, "", "ЕС"),
                DemoMessage("Вы", "Отлично, тогда давайте в 18:30.", true, "", "Я"),
                DemoMessage("Сергей Волков", "Подтверждаю, буду.", false, "", "СВ"),
                DemoMessage("Мария Лебедева", "Я могу забронировать столик на шесть человек.", false, "", "МЛ"),
                DemoMessage("Вы", "Спасибо! Напиши, пожалуйста, когда подтвердят бронь.", true, "", "Я"),
                DemoMessage("Илья Петров", "Там есть розетки и можно спокойно поговорить.", false, "", "ИП"),
                DemoMessage("Екатерина Смирнова", "Кто-нибудь будет немного раньше?", false, "", "ЕС"),
                DemoMessage("Вы", "Я постараюсь прийти к 18:15.", true, "", "Я"),
                DemoMessage("Сергей Волков", "Тогда встречаемся у входа со стороны парка.", false, "", "СВ"),
                DemoMessage("Мария Лебедева", "Отправила геометку в чат, так будет проще найти.", false, "", "МЛ"),
                DemoMessage("Вы", "Нашёл, спасибо! До встречи 🙂", true, "", "Я"),
                DemoMessage("Илья Петров", "Заказал столик у окна на 18:30.", false, "", "ИП"),
                DemoMessage("Екатерина Смирнова", "Отлично, я буду вовремя.", false, "", "ЕС"),
                DemoMessage("Вы", "Если планы поменяются, напишите сюда.", true, "", "Я"),
                DemoMessage("Сергей Волков", "Все договорились, увидимся вечером!", false, "", "СВ"),
                DemoMessage("Мария Лебедева", "Я уже на месте, стол у окна свободен.", false, "", "МЛ")
            )
        } else {
            listOf(
                DemoMessage(otherName, "Привет! Ты сегодня свободен?", false, "", chatAvatar),
                DemoMessage("Вы", "Привет! Да, после шести могу.", true, "", "Я"),
                DemoMessage(otherName, "Отлично, давай тогда встретимся у парка 🙂", false, "", chatAvatar),
                DemoMessage("Вы", "Договорились. Напиши, когда будешь выходить.", true, "", "Я"),
                DemoMessage(otherName, "Хорошо! Кстати, ты посмотрел тот список мест?", false, "", chatAvatar),
                DemoMessage("Вы", "Да, кофейня рядом с парком выглядит отлично.", true, "", "Я"),
                DemoMessage(otherName, "Там ещё есть веранда и большой стол.", false, "", chatAvatar),
                DemoMessage("Вы", "Тогда можно спокойно посидеть и поговорить.", true, "", "Я"),
                DemoMessage(otherName, "Я пришлю адрес, чтобы не потеряться.", false, "", chatAvatar),
                DemoMessage("Вы", "Спасибо, сохранил сообщение.", true, "", "Я"),
                DemoMessage(otherName, "Как прошёл твой день?", false, "", chatAvatar),
                DemoMessage("Вы", "Насыщенно, но всё успел. А у тебя?", true, "", "Я"),
                DemoMessage(otherName, "Тоже хорошо. Закончил дела и теперь отдыхаю.", false, "", chatAvatar),
                DemoMessage("Вы", "Звучит заслуженно 😄", true, "", "Я"),
                DemoMessage(otherName, "К выходным обещают хорошую погоду.", false, "", chatAvatar),
                DemoMessage("Вы", "Отлично, тогда точно прогуляемся.", true, "", "Я"),
                DemoMessage(otherName, "Буду примерно через десять минут.", false, "", chatAvatar),
                DemoMessage("Вы", "Я уже рядом с входом в парк.", true, "", "Я")
            )
        }
        return buildList {
            repeat(3) { period ->
                templates.forEachIndexed { index, template ->
                    val baseMinutes = when (period) {
                        0 -> 9 * 60
                        1 -> 16 * 60
                        else -> 10 * 60
                    }
                    val minutes = baseMinutes + index * 3
                    val clock = "%02d:%02d".format(minutes / 60, minutes % 60)
                    val time = if (period < 2) "Вчера, " + clock else clock
                    val demoMessage = template.copy(time = time)
                    // В длинной тестовой истории часть реплик связана с исходными сообщениями.
                    if (index % 7 == 3 && isNotEmpty()) demoMessage.replyTo = last()
                    add(demoMessage)
                }
            }
        }
    }

    // Отображаем тестовую переписку пузырями, различая отправителя выравниванием.
    private fun renderMessages(preserveScrollY: Int? = null) {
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
                // Входящие и исходящие сообщения используют один цвет пузыря в обеих темах.
                setCardBackgroundColor(getColor(R.color.block))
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
            // Ответ оформлен цитатой с цветной полосой и укороченным текстом исходного сообщения.
            message.replyTo?.let { replied ->
                val quote = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        val originalIndex = messages.indexOfFirst { it === replied }
                        if (originalIndex < 0) {
                            toast("Сообщение удалено")
                        } else {
                            conversationScroll.post {
                                messageList.getChildAt(originalIndex)?.let { original ->
                                    conversationScroll.smoothScrollTo(0, original.top)
                                }
                            }
                        }
                    }
                    setPadding(dp(7), dp(5), dp(7), dp(5))
                    background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = dp(8).toFloat()
                        setColor(getColor(R.color.surface_secondary))
                    }
                }
                quote.addView(View(this).apply {
                    setBackgroundColor(getColor(R.color.navigation_active))
                    layoutParams = LinearLayout.LayoutParams(dp(3), dp(34))
                })
                quote.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(7), 0, 0, 0)
                    addView(TextView(this@ChatConversationActivity).apply {
                        text = replied.sender
                        textSize = 12f
                        setTextColor(getColor(R.color.navigation_active))
                        setTypeface(typeface, android.graphics.Typeface.BOLD)
                    })
                    addView(TextView(this@ChatConversationActivity).apply {
                        text = replied.body
                        textSize = 12f
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        setTextColor(getColor(R.color.text_secondary))
                    })
                })
                content.addView(quote, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(6) })
            }
            content.addView(TextView(this).apply {
                text = message.body
                textSize = 16f
                setTextColor(getColor(R.color.text_primary))
            })
            content.addView(TextView(this).apply {
                text = message.time
                textSize = 10f
                gravity = Gravity.END
                setTextColor(getColor(R.color.text_secondary))
            })
            bubble.addView(content)

            // Реакции — компактные кликабельные плашки у нижнего края пузыря.
            if (message.reactions.isNotEmpty()) {
                val reactionRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = if (message.isOutgoing) Gravity.END else Gravity.START
                    setPadding(dp(8), 0, dp(8), dp(7))
                }
                message.reactions.forEach { (emoji, count) ->
                    val selected = emoji == message.myReaction
                    reactionRow.addView(TextView(this).apply {
                        text = "$emoji $count"
                        textSize = 12f
                        setTextColor(getColor(if (selected) R.color.navigation_active else R.color.text_primary))
                        setPadding(dp(8), dp(3), dp(8), dp(3))
                        background = android.graphics.drawable.GradientDrawable().apply {
                            cornerRadius = dp(12).toFloat()
                            setColor(getColor(if (selected) R.color.background else R.color.surface_secondary))
                            setStroke(dp(1), getColor(if (selected) R.color.navigation_active else R.color.surface_secondary))
                        }
                        setOnClickListener { toggleReaction(message, emoji) }
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { marginEnd = dp(4) }
                    })
                }
                content.addView(reactionRow)
            }
            // Короткое нажатие открывает действия и быстрый выбор реакции.
            bubble.setOnClickListener { showMessageActions(bubble, message) }

            // Оборачиваем пузырь и реакции в вертикальную колонку, оставляя место для аватара.
            val messageColumn = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(bubble)
            }
            if (chatType == "Беседа" && !message.isOutgoing) {
                messageRow.addView(createSenderAvatar(message.avatar))
            }
            messageRow.addView(messageColumn)
            if (chatType == "Беседа" && message.isOutgoing) {
                messageRow.addView(createSenderAvatar(message.avatar))
            }
            messageList.addView(messageRow)
        }
        updatePinnedMessage()
        conversationScroll.post {
            if (preserveScrollY != null) {
                conversationScroll.scrollTo(0, preserveScrollY)
            } else {
                conversationScroll.fullScroll(View.FOCUS_DOWN)
            }
        }
    }

    // Плашка показывает текущий закреп и счётчик всей цепочки.
    private fun updatePinnedMessage() {
        val bar = findViewById<View>(R.id.conversationPinnedBar)
        val label = findViewById<TextView>(R.id.conversationPinned)
        if (pinnedMessages.isEmpty()) {
            bar.visibility = View.GONE
            return
        }
        currentPinnedIndex = currentPinnedIndex.coerceIn(0, pinnedMessages.lastIndex)
        val pinned = pinnedMessages[currentPinnedIndex]
        bar.visibility = View.VISIBLE
        label.text = "📌 Закреплённое сообщение #" + (currentPinnedIndex + 1) +
            " из " + pinnedMessages.size + "\n" + pinned.sender + ": " + pinned.body
    }

    // При удалении закрепа сохраняет выбранную позицию в оставшейся цепочке.
    private fun removePinnedMessage(message: DemoMessage) {
        val removedIndex = pinnedMessages.indexOfFirst { it === message }
        if (removedIndex < 0) return
        pinnedMessages.removeAt(removedIndex)
        currentPinnedIndex = when {
            pinnedMessages.isEmpty() -> 0
            removedIndex < currentPinnedIndex -> currentPinnedIndex - 1
            else -> currentPinnedIndex.coerceAtMost(pinnedMessages.lastIndex)
        }
    }

    // Переход ведёт к текущему закрепу, после чего плашка готовит следующий.
    private fun showNextPinnedMessage() {
        if (pinnedMessages.isEmpty()) return
        scrollToPinned(currentPinnedIndex)
        currentPinnedIndex = (currentPinnedIndex + 1) % pinnedMessages.size
        updatePinnedMessage()
    }

    private fun scrollToPinned(index: Int) {
        val pinned = pinnedMessages.getOrNull(index) ?: return
        val messageIndex = messages.indexOfFirst { it === pinned }
        if (messageIndex >= 0) conversationScroll.post {
            messageList.getChildAt(messageIndex)?.let { conversationScroll.smoothScrollTo(0, it.top) }
        }
    }

    // Список позволяет открыть любой закреп или снять все закрепления разом.
    private fun showPinnedMessages() {
        if (pinnedMessages.isEmpty()) return
        val items = pinnedMessages.mapIndexed { index, message ->
            "#" + (index + 1) + " · " + message.sender + ": " + message.body
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Закреплённые сообщения (" + pinnedMessages.size + ")")
            .setItems(items) { _, index ->
                currentPinnedIndex = index
                updatePinnedMessage()
                scrollToPinned(index)
            }
            .setNeutralButton("Открепить все") { _, _ ->
                pinnedMessages.clear()
                currentPinnedIndex = 0
                updatePinnedMessage()
            }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun createSenderAvatar(initials: String): TextView =
        TextView(this).apply {
            text = initials
            gravity = Gravity.CENTER
            textSize = 10f
            setTextColor(getColor(R.color.text_primary))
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

    // Плавающая карточка действий имитирует контекстное окно мессенджера.
    private fun showMessageActions(@Suppress("UNUSED_PARAMETER") anchor: View, message: DemoMessage) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(8))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(getColor(R.color.block))
                setStroke(dp(1), getColor(R.color.surface_secondary))
            }
        }
        lateinit var dialog: androidx.appcompat.app.AlertDialog
        val reactionBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        listOf("❤️", "👍", "😂", "😮", "😢", "🔥").forEach { emoji ->
            reactionBar.addView(TextView(this).apply {
                text = emoji
                textSize = 22f
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(4), dp(4), dp(4))
                contentDescription = "Поставить реакцию $emoji"
                setOnClickListener {
                    dialog.dismiss()
                    toggleReaction(message, emoji)
                }
            }, LinearLayout.LayoutParams(0, dp(42), 1f))
        }
        // Кнопка раскрывает расширенный набор реакций, не перегружая быстрый ряд.
        reactionBar.addView(TextView(this).apply {
            text = "⌄"
            textSize = 21f
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.text_primary))
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(getColor(R.color.surface_secondary))
            }
            contentDescription = "Показать больше реакций"
            setOnClickListener {
                dialog.dismiss()
                showMoreReactions(message)
            }
        }, LinearLayout.LayoutParams(dp(36), dp(36)).apply {
            marginStart = dp(4)
            marginEnd = dp(2)
        })
        panel.addView(reactionBar)
        panel.addView(View(this).apply {
            setBackgroundColor(getColor(R.color.surface_secondary))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply {
                topMargin = dp(4)
                bottomMargin = dp(4)
            }
        })
        fun action(label: String, icon: String, callback: () -> Unit) {
            panel.addView(TextView(this).apply {
                text = "$icon   $label"
                textSize = 15f
                setTextColor(getColor(R.color.text_primary))
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), 0, dp(8), 0)
                minHeight = dp(44)
                isClickable = true
                isFocusable = true
                setOnClickListener { callback() }
            })
        }
        dialog = androidx.appcompat.app.AlertDialog.Builder(this)
            .setView(panel)
            .create()
        action("Ответить", "↶") {
            dialog.dismiss()
            setReplyPreview(message)
        }
        action("Скопировать", "▢") {
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Сообщение", message.body))
            dialog.dismiss()
            toast("Сообщение скопировано")
        }
        action("Переслать", "➦") {
            dialog.dismiss()
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "${message.sender}: ${message.body}")
            }
            startActivity(Intent.createChooser(sendIntent, "Переслать сообщение"))
        }
        action(if (pinnedMessages.any { it === message }) "Открепить" else "Закрепить", "📌") {
            val isPinned = pinnedMessages.any { it === message }
            if (isPinned) removePinnedMessage(message) else {
                pinnedMessages.add(message)
                currentPinnedIndex = pinnedMessages.lastIndex
            }
            updatePinnedMessage()
            dialog.dismiss()
            toast(if (isPinned) "Закрепление снято" else "Сообщение закреплено")
        }
        if (message.isOutgoing) {
            action("Изменить", "✎") {
                dialog.dismiss()
                val input = EditText(this).apply { setText(message.body) }
                AlertDialog.Builder(this)
                    .setTitle("Изменить сообщение")
                    .setView(input)
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Сохранить") { _, _ ->
                        message.body = input.text.toString()
                        renderMessages()
                    }.show()
            }
            action("Удалить", "⌫") {
                dialog.dismiss()
                messages.remove(message)
                removePinnedMessage(message)
                renderMessages()
            }
        }
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout(dp(300), android.view.WindowManager.LayoutParams.WRAP_CONTENT)
    }

    // Полная сетка реакций открывается из стрелки рядом с быстрыми эмодзи.
    private fun showMoreReactions(message: DemoMessage) {
        val reactions = listOf(
            "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣", "😊", "🙂", "🙃", "😉",
            "😍", "🥰", "😘", "😋", "😎", "🤔", "🤗", "🤩", "🥳", "😭", "😢", "😮",
            "😱", "😴", "🤯", "😡", "👍", "👎", "👏", "🙌", "🙏", "🤝", "💪", "🫶",
            "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "💔", "💯", "✨", "🎉", "🔥",
            "🌹", "☕", "🐦", "🐱", "🐶", "🦋", "🍕", "🍰", "⚽", "🎵", "✅", "👀"
        )
        val grid = android.widget.GridLayout(this).apply {
            columnCount = 6
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Реакции")
            .setView(android.widget.ScrollView(this).apply { addView(grid) })
            .setNegativeButton("Закрыть", null)
            .create()
        reactions.forEach { emoji ->
            grid.addView(TextView(this).apply {
                text = emoji
                textSize = 25f
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                contentDescription = "Поставить реакцию $emoji"
                setOnClickListener {
                    dialog.dismiss()
                    toggleReaction(message, emoji)
                }
            }, android.widget.GridLayout.LayoutParams().apply {
                width = dp(48)
                height = dp(48)
                setMargins(dp(2), dp(2), dp(2), dp(2))
            })
        }
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
    }

    // Переключаем собственную реакцию, сохраняя счётчики реакций других участников.
    private fun toggleReaction(message: DemoMessage, emoji: String) {
        // Перерисовка списка не должна перескакивать к последнему сообщению.
        val currentScrollY = conversationScroll.scrollY
        message.myReaction?.let { old ->
            val remaining = (message.reactions[old] ?: 1) - 1
            if (remaining <= 0) message.reactions.remove(old) else message.reactions[old] = remaining
        }
        if (message.myReaction == emoji) {
            message.myReaction = null
        } else {
            message.myReaction = emoji
            message.reactions[emoji] = (message.reactions[emoji] ?: 0) + 1
        }
        renderMessages(preserveScrollY = currentScrollY)
    }

    // Показываем, на какое сообщение будет дан ответ, и оставляем поле готовым к вводу.
    private fun setReplyPreview(message: DemoMessage) {
        replyingToMessage = message
        findViewById<TextView>(R.id.replyPreviewSender).text = message.sender
        findViewById<TextView>(R.id.replyPreviewText).text = message.body
        replyPreview.visibility = View.VISIBLE
        messageInput.requestFocus()
    }

    private fun clearReplyPreview() {
        replyingToMessage = null
        replyPreview.visibility = View.GONE
    }

    private fun sendMessage() {
        val body = messageInput.text.toString().trim()
        if (body.isEmpty()) return
        messages.add(DemoMessage("Вы", body, true, "сейчас", replyTo = replyingToMessage))
        clearReplyPreview()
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
                        pinnedMessages.clear()
                        currentPinnedIndex = 0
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
            setTextColor(getColor(R.color.text_primary))
            setPadding(0, dp(12), 0, dp(12))
        })
        // Разделы медиа остаются локальными демонстрационными ссылками.
        val mediaButtons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Медиа", "Файлы", "Ссылки", "Голосовые", "Опросы").forEach { mediaSection ->
            mediaButtons.addView(TextView(this).apply {
                text = mediaSection
                textSize = 12f
                setTextColor(getColor(R.color.navigation_active))
                setPadding(dp(4), dp(8), dp(4), dp(8))
                setOnClickListener { toast("Раздел «$mediaSection» пока пуст (демо)") }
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
        var replyTo: DemoMessage? = null,
        val reactions: MutableMap<String, Int> = linkedMapOf(),
        var myReaction: String? = null
    )

    companion object {
        const val EXTRA_TITLE = "chat_title"
        const val EXTRA_TYPE = "chat_type"
        const val EXTRA_AVATAR = "chat_avatar"
    }
}

