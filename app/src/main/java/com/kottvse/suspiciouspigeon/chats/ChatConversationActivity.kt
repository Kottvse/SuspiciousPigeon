package com.kottvse.suspiciouspigeon.chats

import android.content.Intent
import android.net.Uri
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.widget.NestedScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets
import com.kottvse.suspiciouspigeon.ui.FullscreenTextEditor
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.settings.Motion
import com.kottvse.suspiciouspigeon.settings.blockedUsers
import com.kottvse.suspiciouspigeon.settings.confirmBlockChange
import com.kottvse.suspiciouspigeon.settings.motion
import org.json.JSONArray
import org.json.JSONObject
import com.google.android.material.card.MaterialCardView
import com.google.android.material.button.MaterialButton
import com.google.android.material.bottomsheet.BottomSheetDialog

// Кликабельный локальный прототип личного чата и беседы.
class ChatConversationActivity : AppCompatActivity() {
    private lateinit var messageList: LinearLayout
    private lateinit var messageInput: EditText
    private lateinit var conversationScroll: NestedScrollView
    private lateinit var sendButton: Button
    private lateinit var voiceButton: MaterialButton
    private lateinit var expandButton: Button
    private lateinit var replyPreview: View
    private lateinit var emojiStickerPanel: View
    private lateinit var pickerContent: FrameLayout
    private lateinit var messageStickerButton: MaterialButton
    private lateinit var pickerSearchInput: EditText
    private lateinit var pickerCategories: LinearLayout
    private lateinit var voiceRecordingBar: View
    private lateinit var videoNoteRecordingOverlay: View
    private lateinit var voiceRecordingTimer: TextView
    private lateinit var videoNoteRecordingTimer: TextView
    private lateinit var voiceRecordingLock: TextView
    private lateinit var videoNoteRecordingLock: TextView
    private lateinit var voiceRecordingSend: TextView
    private lateinit var videoNoteRecordingSend: TextView
    private var videoNoteMode = false
    private var fakeRecording = false
    private var recordingLocked = false
    private var recordingIsVideoNote = false
    private var recordingStartedAt = 0L
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var holdTriggered = false
    private val recordingHandler = Handler(Looper.getMainLooper())
    private var pendingHold: Runnable? = null
    private var currentPickerPage = PickerPage.EMOJI
    private var currentEmojiCategory = "all"
    private var currentStickerPack = "Le Fantasque"
    private var pendingAttachmentMimeType: String? = null
    private enum class PickerPage { EMOJI, STICKERS, GIF }
    private var replyingToMessage: DemoMessage? = null
    private val messages = mutableListOf<DemoMessage>()
    private var muted = false
    private val isSupport by lazy { intent.getBooleanExtra(EXTRA_SUPPORT, false) }
    private var chatTitle = "Мария Лебедева"
    private var chatType = "Личные"
    private var chatAvatar = "МЛ"
    // Список сохраняет порядок закрепления; верхняя плашка циклически его просматривает.
    private val pinnedMessages = mutableListOf<DemoMessage>()
    private var currentPinnedIndex = 0
    private val attachmentPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        val mimeType = uri?.let { contentResolver.getType(it) } ?: pendingAttachmentMimeType
        if (result.resultCode == RESULT_OK && uri != null) {
            when {
                mimeType == "image/gif" -> sendGif(uri)
                mimeType?.startsWith("image/") == true -> sendImage(uri)
                else -> sendFile(uri, mimeType)
            }
        }
        pendingAttachmentMimeType = null
    }

    override fun onDestroy() {
        recordingHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_chat_conversation)
        // Insets держат верхний контент ниже выреза камеры и системной строки состояния.
        findViewById<android.view.View>(R.id.chatConversationRoot).applySystemAndImeInsets()

        chatTitle = intent.getStringExtra(EXTRA_TITLE) ?: chatTitle
        chatType = intent.getStringExtra(EXTRA_TYPE) ?: chatType
        chatAvatar = intent.getStringExtra(EXTRA_AVATAR) ?: chatAvatar
        if (isSupport) {
            loadSupportChat()
            findViewById<View>(R.id.conversationCall).visibility = View.GONE
        } else {
            loadDemoChat()
        }

        findViewById<TextView>(R.id.conversationTitle).text = chatTitle
        findViewById<View>(R.id.unblockChat).setOnClickListener {
            confirmBlockChange(chatTitle) { updateBlockedState() }
        }
        findViewById<TextView>(R.id.conversationAvatar).text = chatAvatar
        messageList = findViewById(R.id.messageList)
        messageInput = findViewById(R.id.messageInput)
        conversationScroll = findViewById(R.id.conversationScroll)
        replyPreview = findViewById(R.id.replyPreview)
        emojiStickerPanel = findViewById(R.id.emojiStickerPanel)
        // Панель располагается после строки композера, чтобы поле ввода оставалось над сеткой.
        findViewById<LinearLayout>(R.id.messageComposer).apply {
            removeView(emojiStickerPanel)
            addView(emojiStickerPanel)
        }
        pickerContent = findViewById(R.id.pickerContent)
        messageStickerButton = findViewById(R.id.messageSticker)
        pickerSearchInput = findViewById(R.id.pickerSearchInput)
        pickerCategories = findViewById(R.id.pickerCategories)
        findViewById<TextView>(R.id.pickerEmojiTab).setOnClickListener { showPickerPage(PickerPage.EMOJI) }
        findViewById<TextView>(R.id.pickerStickersTab).setOnClickListener { showPickerPage(PickerPage.STICKERS) }
        findViewById<TextView>(R.id.pickerCloseButton).setOnClickListener { showKeyboard() }
        buildPickerCategories()
        pickerSearchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = renderCurrentPickerPage()
            override fun afterTextChanged(s: Editable?) = Unit
        })
        findViewById<Button>(R.id.replyPreviewCancel).setOnClickListener { clearReplyPreview() }
        renderMessages()
        findViewById<TextView>(R.id.conversationPinned).setOnClickListener {
            showNextPinnedMessage()
        }
        findViewById<Button>(R.id.conversationPinnedListButton).setOnClickListener {
            showPinnedMessages()
        }

        findViewById<Button>(R.id.conversationBack).setOnClickListener { finish() }
        if (!isSupport) findViewById<View>(R.id.conversationProfileTarget).setOnClickListener { showChatProfile() }
        findViewById<Button>(R.id.conversationCall).setOnClickListener { toast("Звонки появятся позже") }
        findViewById<Button>(R.id.conversationMenu).setOnClickListener { showChatMenu(it) }
        sendButton = findViewById(R.id.messageSend)
        voiceButton = findViewById(R.id.messageVoice)
        expandButton = findViewById(R.id.messageExpand)
        expandButton.setOnClickListener {
            FullscreenTextEditor.show(
                activity = this,
                title = "Сообщение",
                initialText = messageInput.text.toString(),
                hint = "Введите сообщение"
            ) { updatedText ->
                messageInput.setText(updatedText)
                messageInput.setSelection(messageInput.text.length)
                updateComposerActions()
            }
        }
        sendButton.setOnClickListener { sendMessage() }
        updateComposerActions()
        messageInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = updateComposerActions()
            override fun afterTextChanged(s: Editable?) = Unit
        })
        messageStickerButton.setOnClickListener { toggleEmojiStickerPanel() }
        messageInput.setOnClickListener {
            if (emojiStickerPanel.visibility == View.VISIBLE) showKeyboard()
        }
        findViewById<Button>(R.id.messageAttach).setOnClickListener { showAttachmentOptions() }
        configureFakeRecordingControls()
    }

    override fun onResume() {
        super.onResume()
        updateBlockedState()
    }

    private val isBlocked: Boolean
        get() = !isSupport && chatType != "Беседа" && chatTitle in blockedUsers()

    private fun updateBlockedState() {
        val blocked = isBlocked
        findViewById<TextView>(R.id.conversationSubtitle).text = when {
            isSupport -> getString(R.string.menu_support_status)
            blocked -> getString(R.string.pref_blocked_status)
            chatType == "Беседа" -> "участники недавно были в сети"
            else -> "был(а) недавно"
        }
        findViewById<View>(R.id.unblockChat).visibility = if (blocked) View.VISIBLE else View.GONE
        findViewById<View>(R.id.messageComposerRow).visibility = if (blocked) View.GONE else View.VISIBLE
        if (blocked) {
            emojiStickerPanel.visibility = View.GONE
            clearReplyPreview()
        }
    }

    private fun loadSupportChat() {
        val data = getSharedPreferences("support_demo", MODE_PRIVATE).getString("chat", null)
        if (data == null) {
            messages.add(DemoMessage(chatTitle, getString(R.string.menu_support_intro), false, currentMessageTime(), chatAvatar))
            return
        }
        val history = JSONArray(data)
        for (i in 0 until history.length()) {
            val item = history.getJSONObject(i)
            val mine = item.getBoolean("mine")
            messages.add(DemoMessage(if (mine) "Вы" else chatTitle, item.getString("body"), mine,
                item.getString("time"), if (mine) "Я" else chatAvatar))
        }
    }

    override fun onStop() {
        if (isSupport) {
            val history = JSONArray()
            messages.takeLast(100).forEach {
                history.put(JSONObject().put("mine", it.isOutgoing).put("time", it.time)
                    .put("body", if (it.mediaKind == null) it.body else messagePreview(it)))
            }
            getSharedPreferences("support_demo", MODE_PRIVATE).edit().putString("chat", history.toString()).apply()
        }
        super.onStop()
    }

    private fun loadDemoChat() {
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
                // Стикер и видеокружок сохраняют круглый контент без прямоугольной подложки.
                val roundMedia = message.mediaKind == "sticker" || message.mediaKind == "video_note"
                setCardBackgroundColor(if (roundMedia) android.graphics.Color.TRANSPARENT else getColor(R.color.block))
                if (roundMedia) strokeWidth = 0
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
                val roundMedia = message.mediaKind == "sticker" || message.mediaKind == "video_note"
                val inset = if (roundMedia) 0 else dp(12)
                setPadding(inset, if (roundMedia) 0 else dp(8), inset, if (roundMedia) 0 else dp(6))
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
                        text = messagePreview(replied)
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
            when (message.mediaKind) {
                "sticker", "gif", "image" -> {
                    val mediaView = ImageView(this).apply {
                        scaleType = if (message.mediaKind == "sticker") ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP
                        adjustViewBounds = true
                        val bound = if (message.mediaKind == "sticker") dp(180) else dp(240)
                        val drawable = if (message.mediaKind == "sticker") {
                            message.mediaSource?.let { loadStickerDrawable(it, bound) }
                        } else message.mediaUri?.let { loadGifDrawable(it, bound) }
                        setImageDrawable(drawable)
                        contentDescription = messagePreview(message)
                    }
                    val height = if (message.mediaKind == "sticker") 180 else 190
                    content.addView(mediaView, LinearLayout.LayoutParams(dp(220), dp(height)))
                }
                "voice" -> content.addView(createVoiceNoteView(message))
                "video_note" -> content.addView(createVideoNoteView(message), LinearLayout.LayoutParams(dp(164), dp(164)))
                "file" -> content.addView(TextView(this).apply {
                    text = "▤  " + (message.fileName ?: "Файл") + "\n" + message.fileSizeLabel
                    textSize = 15f
                    setTextColor(getColor(R.color.text_primary))
                    setPadding(dp(10), dp(12), dp(10), dp(12))
                    background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = dp(12).toFloat()
                        setColor(getColor(R.color.surface_secondary))
                    }
                })
                else -> content.addView(TextView(this).apply {
                    text = formatCustomEmojiText(message.body, dp(30))
                    textSize = 16f
                    setTextColor(getColor(R.color.text_primary))
                })
            }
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
            bubble.setOnClickListener {
                if (message.mediaKind == "sticker") showStickerPackSheet(message)
                else showMessageActions(bubble, message)
            }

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
            " из " + pinnedMessages.size + "\n" + pinned.sender + ": " + messagePreview(pinned)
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
            "#" + (index + 1) + " · " + message.sender + ": " + messagePreview(message)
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
        // Кнопка раскрытия появляется, когда обычное поле достигло шести строк.
        messageInput.post {
            expandButton.visibility = if (messageInput.lineCount >= 6) View.VISIBLE else View.GONE
        }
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
        val quickReactions = (listOfNotNull(message.stickerEmoji) + listOf("❤️", "👍", "😂", "😮", "😢", "🔥")).distinct().take(6)
        quickReactions.forEach { emoji ->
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
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Сообщение", messagePreview(message)))
            dialog.dismiss()
            toast("Сообщение скопировано")
        }
        action("Переслать", "➦") {
            dialog.dismiss()
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "${message.sender}: ${messagePreview(message)}")
            }
            startActivity(Intent.createChooser(sendIntent, "Переслать сообщение"))
        }
        if (message.mediaKind == "sticker") {
            action("Открыть набор стикеров", "▦") {
                dialog.dismiss()
                (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
                    .hideSoftInputFromWindow(messageInput.windowToken, 0)
                emojiStickerPanel.visibility = View.VISIBLE
                messageStickerButton.setIconResource(R.drawable.ic_action_keyboard)
                showPickerPage(PickerPage.STICKERS)
            }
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
                val input = EditText(this).apply {
                    setText(message.body)
                    minLines = 1
                }
                AlertDialog.Builder(this)
                    .setTitle("Изменить сообщение")
                    .setView(FullscreenTextEditor.wrapWithExpandButton(this, input, "Изменить сообщение"))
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
    // Стикер открывает карточку всего набора; троеточие даёт действия со ссылкой.
    private fun showStickerPackSheet(selected: DemoMessage) {
        val dialog = BottomSheetDialog(this)
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(20))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadii = floatArrayOf(dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat(), 0f, 0f, 0f, 0f)
                setColor(getColor(R.color.block))
            }
        }
        sheet.addView(View(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(4).toFloat()
                setColor(getColor(R.color.text_hint))
            }
        }, LinearLayout.LayoutParams(dp(36), dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(12)
        })
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = stickerPackTitle(selected.mediaSource ?: "")
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(getColor(R.color.text_primary))
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        val menuButton = TextView(this).apply {
            text = "⋮"
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.text_secondary))
            contentDescription = "Действия с набором"
        }
        header.addView(menuButton, LinearLayout.LayoutParams(dp(44), dp(44)))
        sheet.addView(header)

        val grid = android.widget.GridLayout(this).apply { columnCount = 3 }
        packAssets(stickerPackFor(selected.mediaSource ?: "")).forEach { assetPath ->
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    dialog.dismiss()
                    sendSticker(assetPath)
                }
            }
            tile.addView(ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageDrawable(loadStickerDrawable(assetPath, dp(92)))
                contentDescription = "Стикер " + stickerEmojiFor(assetPath)
            }, LinearLayout.LayoutParams(dp(104), dp(96)))
            tile.addView(TextView(this).apply {
                text = stickerEmojiFor(assetPath)
                gravity = Gravity.CENTER
                textSize = 13f
                setTextColor(getColor(R.color.text_secondary))
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(22)))
            grid.addView(tile, android.widget.GridLayout.LayoutParams().apply {
                width = 0
                height = dp(120)
                columnSpec = android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f)
            })
        }
        sheet.addView(android.widget.ScrollView(this).apply { addView(grid) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(390)))
        menuButton.setOnClickListener {
            val popup = android.widget.PopupMenu(this, menuButton)
            popup.menu.add("Поделиться набором").setOnMenuItemClickListener {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "Набор стикеров " + stickerPackTitle(selected.mediaSource ?: ""))
                }
                startActivity(Intent.createChooser(share, "Поделиться набором"))
                true
            }
            popup.menu.add("Копировать ссылку").setOnMenuItemClickListener {
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Набор стикеров", "https://example.com/stickers/le-fantasque"))
                toast("Ссылка на набор скопирована")
                true
            }
            popup.show()
        }
        sheet.addView(TextView(this).apply {
            text = "Реакция стикера: " + (selected.stickerEmoji ?: "😊")
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.text_secondary))
        })
        dialog.setContentView(sheet)
        dialog.show()
    }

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
        if (isBlocked) return toast(getString(R.string.pref_blocked_hint))
        replyingToMessage = message
        findViewById<TextView>(R.id.replyPreviewSender).text = message.sender
        findViewById<TextView>(R.id.replyPreviewText).text = messagePreview(message)
        replyPreview.visibility = View.VISIBLE
        messageInput.requestFocus()
    }

    private fun clearReplyPreview() {
        replyingToMessage = null
        replyPreview.visibility = View.GONE
    }

    private fun sendMessage() {
        if (isBlocked) return toast(getString(R.string.pref_blocked_hint))
        val body = messageInput.text.toString().trim()
        if (body.isEmpty()) return
        messages.add(DemoMessage("Вы", body, true, if (isSupport) currentMessageTime() else "сейчас", replyTo = replyingToMessage))
        if (isSupport) {
            messages.add(DemoMessage(chatTitle, getString(R.string.menu_support_answer), false, currentMessageTime(), chatAvatar))
        }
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

    // Группа и личный диалог открывают отдельные экраны информации о собеседнике.
    private fun showChatProfile() {
        if (chatType == "Беседа") {
            startActivity(Intent(this, GroupSettingsActivity::class.java).apply {
                putExtra(GroupSettingsActivity.EXTRA_TITLE, chatTitle)
                putExtra(GroupSettingsActivity.EXTRA_AVATAR, chatAvatar)
            })
        } else {
            startActivity(Intent(this, PrivateChatProfileActivity::class.java).apply {
                putExtra(PrivateChatProfileActivity.EXTRA_TITLE, chatTitle)
                putExtra(PrivateChatProfileActivity.EXTRA_AVATAR, chatAvatar)
            })
        }
    }

    // Кнопка композера переключает системную клавиатуру и встроенный выбор вложений.
    private fun toggleEmojiStickerPanel() {
        if (emojiStickerPanel.visibility == View.VISIBLE) {
            showKeyboard()
        } else {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
                .hideSoftInputFromWindow(messageInput.windowToken, 0)
            emojiStickerPanel.visibility = View.VISIBLE
            messageStickerButton.setIconResource(R.drawable.ic_action_keyboard)
            showPickerPage(PickerPage.EMOJI)
        }
    }

    private fun showKeyboard() {
        emojiStickerPanel.visibility = View.GONE
        messageStickerButton.setIconResource(R.drawable.ic_action_smile)
        messageInput.requestFocus()
        messageInput.post {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
                .showSoftInput(messageInput, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    // Нижние вкладки закреплены, а категории и поиск меняются вместе с выбранным типом.
    private fun showPickerPage(page: PickerPage) {
        currentPickerPage = page
        pickerSearchInput.setText("")
        val tabs = listOf(
            R.id.pickerEmojiTab to PickerPage.EMOJI,
            R.id.pickerStickersTab to PickerPage.STICKERS
        )
        tabs.forEach { (id, tabPage) ->
            findViewById<TextView>(id).apply {
                val selected = tabPage == page
                setTextColor(getColor(if (selected) R.color.text_primary else R.color.text_secondary))
                setTypeface(typeface, if (selected) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dp(20).toFloat()
                    setColor(getColor(if (selected) R.color.surface_secondary else android.R.color.transparent))
                }
            }
        }
        pickerSearchInput.visibility = if (page == PickerPage.STICKERS) View.GONE else View.VISIBLE
        findViewById<View>(R.id.pickerDivider).visibility = if (page == PickerPage.STICKERS) View.VISIBLE else View.GONE
        pickerSearchInput.hint = when (page) {
            PickerPage.EMOJI -> "Поиск эмодзи"
            PickerPage.GIF -> "Поиск GIF"
            PickerPage.STICKERS -> "Поиск стикеров"
        }
        buildPickerCategories()
        renderCurrentPickerPage()
    }

    private fun renderCurrentPickerPage() {
        pickerContent.removeAllViews()
        when (currentPickerPage) {
            PickerPage.EMOJI -> renderEmojiPicker()
            PickerPage.STICKERS -> renderStickerPicker()
            PickerPage.GIF -> renderGifPicker()
        }
    }

    // Категории оформлены короткими символами, чтобы верхняя строка оставалась компактной.
    private fun buildPickerCategories() {
        pickerCategories.removeAllViews()
        val categories = when (currentPickerPage) {
            PickerPage.EMOJI -> listOf("◷" to "all", "☺" to "faces", "🐱" to "animals", "🍎" to "food", "⚽" to "activities", "♡" to "symbols", "👨‍💻" to "developer_emoji_png", "⛏️" to "font_minecraft_png")
            PickerPage.GIF -> listOf("◷" to "recent", "＋" to "add")
            PickerPage.STICKERS -> listOf("🐦" to "Le Fantasque", "🧙" to "gnomes_vk", "🚂" to "hsr_mem_vk", "🌲" to "stan_gravityfalls")
        }
        categories.forEach { (label, category) ->
            val categoryView: View = if (currentPickerPage == PickerPage.STICKERS) {
                val preview = stickerAssets().filter { stickerPackFor(it) == category }.firstOrNull()
                ImageView(this).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    contentDescription = preview?.let(::stickerPackTitle) ?: category
                    preview?.let { setImageDrawable(loadStickerDrawable(it, dp(36))) }
                }
            } else {
                TextView(this).apply {
                    text = label
                    textSize = 21f
                    gravity = Gravity.CENTER
                    setTextColor(getColor(if (currentPickerPage == PickerPage.EMOJI && currentEmojiCategory == category) R.color.navigation_active else R.color.text_secondary))
                }
            }
            categoryView.setOnClickListener {
                if (currentPickerPage == PickerPage.EMOJI) {
                    currentEmojiCategory = category
                    buildPickerCategories()
                    renderCurrentPickerPage()
                } else if (currentPickerPage == PickerPage.GIF && category == "add") {
                    openContentPicker("image/gif")
                } else if (currentPickerPage == PickerPage.STICKERS) {
                    currentStickerPack = category
                    buildPickerCategories()
                    renderCurrentPickerPage()
                }
            }
            pickerCategories.addView(categoryView, LinearLayout.LayoutParams(dp(42), dp(44)))
        }
    }
    private fun renderEmojiPicker() {
        if (currentEmojiCategory == "developer_emoji_png" || currentEmojiCategory == "font_minecraft_png") {
            renderCustomEmojiPicker(currentEmojiCategory)
            return
        }
        val allEmojis = listOf(
            "😀","😃","😄","😁","😆","😅","😂","🤣","🥲","😊","😇","🙂","🙃","😉","😍","🥰",
            "😘","😋","😎","🤩","🤔","🤗","😴","😭","😡","🤯","👍","👎","👏","🙌","🙏","💪",
            "❤️","🧡","💛","💚","💙","💜","🖤","🤍","💔","🔥","🎉","✨","💯","✅","☕","🐦",
            "🐱","🐶","🐻","🦋","🍎","🍕","🍰","⚽","🎵","🌹","❄️","👀","🙈","👌","🥳","😜"
        )
        val emojiCategories = mapOf(
            "faces" to allEmojis.take(26),
            "animals" to listOf("🐦","🐱","🐶","🐻","🦋","🙈"),
            "food" to listOf("☕","🍎","🍕","🍰"),
            "activities" to listOf("⚽","🎵","🎉","✨"),
            "symbols" to listOf("❤️","🧡","💛","💚","💙","💜","🖤","🤍","💔","💯","✅","❄️")
        )
        val base = emojiCategories[currentEmojiCategory] ?: allEmojis
        val query = pickerSearchInput.text.toString().trim()
        val emojis = base.filter { query.isBlank() || it.contains(query) }
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        emojis.chunked(8).forEach { rowItems ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowItems.forEach { emoji ->
                row.addView(TextView(this).apply {
                    text = emoji
                    textSize = 25f
                    gravity = Gravity.CENTER
                    isClickable = true
                    setOnClickListener {
                        val cursor = messageInput.selectionStart.coerceIn(0, messageInput.text.length)
                        messageInput.text.insert(cursor, emoji)
                    }
                }, LinearLayout.LayoutParams(0, dp(46), 1f))
            }
            repeat(8 - rowItems.size) { row.addView(View(this), LinearLayout.LayoutParams(0, dp(46), 1f)) }
            grid.addView(row)
        }
        pickerContent.addView(android.widget.ScrollView(this).apply { addView(grid) })
    }

    private fun renderStickerPicker() {
        val query = pickerSearchInput.text.toString().trim()
        val names = stickerAssets().filter { stickerPackFor(it) == currentStickerPack }
            .filter { query.isBlank() || it.substringAfterLast('/').substringBeforeLast('.').contains(query, ignoreCase = true) }
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        names.chunked(3).forEach { rowItems ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            rowItems.forEach { name ->
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { sendSticker(name) }
                }
                tile.addView(ImageView(this).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    contentDescription = "Стикер"
                    setImageDrawable(loadStickerDrawable(name, dp(70)))
                    setPadding(dp(3), dp(3), dp(3), 0)
                }, LinearLayout.LayoutParams(dp(72), dp(68)))
                tile.addView(TextView(this).apply {
                    text = stickerEmojiFor(name)
                    textSize = 12f
                    gravity = Gravity.CENTER
                    setTextColor(getColor(R.color.text_secondary))
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(18)))
                row.addView(tile, LinearLayout.LayoutParams(0, dp(88), 1f))
            }
            grid.addView(row)
        }
        pickerContent.addView(android.widget.ScrollView(this).apply { addView(grid) })
    }

    private fun renderGifPicker() {
        val query = pickerSearchInput.text.toString().trim()
        val gifs = messages.filter { message ->
            message.mediaKind == "gif" && message.mediaUri != null &&
                (query.isBlank() || (message.mediaUri?.lastPathSegment ?: "GIF").contains(query, ignoreCase = true))
        }
        if (gifs.isEmpty()) {
            val empty = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
            }
            empty.addView(TextView(this).apply {
                text = "GIF из файлов чата появятся здесь"
                gravity = Gravity.CENTER
                setTextColor(getColor(R.color.text_secondary))
            })
            empty.addView(Button(this).apply {
                text = "Выбрать GIF"
                setOnClickListener { openContentPicker("image/gif") }
            })
            pickerContent.addView(empty)
            return
        }
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        gifs.chunked(3).forEach { rowGifs ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowGifs.forEach { message ->
                val image = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setImageDrawable(message.mediaUri?.let { loadGifDrawable(it, dp(84)) })
                    setOnClickListener { message.mediaUri?.let(::sendGif) }
                }
                row.addView(image, LinearLayout.LayoutParams(0, dp(84), 1f).apply {
                    marginEnd = dp(4)
                    bottomMargin = dp(4)
                })
            }
            grid.addView(row)
        }
        pickerContent.addView(android.widget.ScrollView(this).apply { addView(grid) })
    }

    private fun imageAssetsUnder(root: String): List<String> {
        val result = mutableListOf<String>()
        fun collect(path: String, depth: Int) {
            if (depth > 4) return
            assets.list(path).orEmpty().forEach { entry ->
                val childPath = "$path/$entry"
                if (entry.substringAfterLast('.', "").lowercase() in setOf("png", "gif", "webp")) result.add(childPath)
                else collect(childPath, depth + 1)
            }
        }
        collect(root, 0)
        return result.sortedWith(compareBy<String>({ it.substringAfterLast('/').substringBeforeLast('.').toIntOrNull() ?: Int.MAX_VALUE }, { it }))
    }

    private fun stickerAssets(): List<String> = imageAssetsUnder("stickers")
    private fun customEmojiAssets(pack: String): List<String> = imageAssetsUnder("emojis/$pack")

    private fun packAssets(pack: String): List<String> = if (pack == "developer_emoji_png" || pack == "font_minecraft_png") customEmojiAssets(pack)
        else stickerAssets().filter { stickerPackFor(it) == pack }

    private fun customEmojiMarker(assetPath: String): String = "[[emoji:$assetPath]]"

    private fun formatCustomEmojiText(text: CharSequence, sizePx: Int): android.text.SpannableStringBuilder {
        val result = android.text.SpannableStringBuilder(text)
        var scanFrom = 0
        while (scanFrom < result.length) {
            val source = result.toString()
            val start = source.indexOf("[[emoji:", scanFrom)
            if (start < 0) break
            val end = source.indexOf("]]", start + 8)
            if (end < 0) break
            val assetPath = source.substring(start + 8, end)
            val drawable = loadStickerDrawable(assetPath, sizePx)
            if (drawable != null) {
                drawable.setBounds(0, 0, sizePx, sizePx)
                result.setSpan(android.text.style.ImageSpan(drawable, android.text.style.ImageSpan.ALIGN_BOTTOM), start, end + 2, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            scanFrom = end + 2
        }
        return result
    }
    private fun insertCustomEmoji(assetPath: String) {
        val marker = customEmojiMarker(assetPath)
        val cursor = messageInput.selectionStart.coerceIn(0, messageInput.text.length)
        val updated = android.text.SpannableStringBuilder(messageInput.text).insert(cursor, marker)
        val drawable = loadStickerDrawable(assetPath, dp(28))
        if (drawable != null) {
            drawable.setBounds(0, 0, dp(28), dp(28))
            updated.setSpan(android.text.style.ImageSpan(drawable, android.text.style.ImageSpan.ALIGN_BOTTOM), cursor, cursor + marker.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        messageInput.setText(updated)
        messageInput.setSelection((cursor + marker.length).coerceAtMost(messageInput.text.length))
    }
    private fun renderCustomEmojiPicker(pack: String) {
        val names = customEmojiAssets(pack)
        val grid = android.widget.GridLayout(this).apply { columnCount = 6 }
        names.forEach { name ->
            grid.addView(ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = name.substringAfterLast('/')
                setImageDrawable(loadStickerDrawable(name, dp(38)))
                setPadding(dp(3), dp(3), dp(3), dp(3))
                setOnClickListener { insertCustomEmoji(name) }
            }, android.widget.GridLayout.LayoutParams().apply {
                width = 0
                height = dp(48)
                columnSpec = android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f)
            })
        }
        pickerContent.addView(android.widget.ScrollView(this).apply { addView(grid) })
    }
    private fun stickerPackFor(assetPath: String): String = when {
        assetPath.contains("/gnomes_vk/") -> "gnomes_vk"
        assetPath.contains("/hsr_mem_vk/") -> "hsr_mem_vk"
        assetPath.contains("/stan_gravityfalls/") -> "stan_gravityfalls"
        assetPath.contains("/developer_emoji_png/") -> "developer_emoji_png"
        assetPath.contains("/font_minecraft_png/") -> "font_minecraft_png"
        else -> "Le Fantasque"
    }

    private fun stickerPackTitle(assetPath: String): String = when (stickerPackFor(assetPath)) {
        "gnomes_vk" -> "Гномы"
        "hsr_mem_vk" -> "HSR мемы"
        "stan_gravityfalls" -> "Стэн и Гравити Фолз"
        "developer_emoji_png" -> "Developer Emoji"
        "font_minecraft_png" -> "Minecraft Emoji"
        else -> "Le Fantasque"
    }
    private fun sendSticker(assetPath: String) {
        if (isBlocked) return toast(getString(R.string.pref_blocked_hint))
        messages.add(DemoMessage("Вы", "", true, currentMessageTime(), "Я", mediaKind = "sticker", mediaSource = assetPath, stickerEmoji = stickerEmojiFor(assetPath)))
        renderMessages()
    }

    // Связываем каждую демо-картинку с базовой эмоцией её набора.
    private fun stickerEmojiFor(assetPath: String): String = when (assetPath.substringAfterLast('/').substringBefore('.').toIntOrNull()) {
        1 -> "😂"
        2 -> "❤️"
        3 -> "👍"
        4 -> "🔥"
        5 -> "🥰"
        6 -> "😮"
        7 -> "🙏"
        8 -> "🎉"
        else -> "😊"
    }

    private fun sendImage(uri: Uri) {
        val name = queryDisplayName(uri)
        messages.add(DemoMessage("Вы", "", true, currentMessageTime(), "Я", mediaKind = "image", mediaUri = uri, fileName = name))
        renderMessages()
    }

    private fun sendFile(uri: Uri, mimeType: String?) {
        val name = queryDisplayName(uri)
        val size = queryFileSize(uri)
        messages.add(DemoMessage("Вы", "", true, currentMessageTime(), "Я", mediaKind = "file", mediaUri = uri, fileName = name, fileSizeLabel = formatFileSize(size), fileMimeType = mimeType))
        renderMessages()
    }

    private fun queryDisplayName(uri: Uri): String = runCatching {
        contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Вложение"
    }.getOrDefault("Вложение")

    private fun queryFileSize(uri: Uri): Long = runCatching {
        contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else 0L
        } ?: 0L
    }.getOrDefault(0L)

    private fun formatFileSize(bytes: Long): String = when {
        bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024f * 1024f))
        bytes >= 1024L -> "%.1f KB".format(bytes / 1024f)
        bytes > 0L -> "$bytes B"
        else -> "Файл"
    }

    private fun sendGif(uri: Uri) {
        messages.add(DemoMessage("Вы", "", true, currentMessageTime(), "Я", mediaKind = "gif", mediaUri = uri, fileName = queryDisplayName(uri)))
        renderMessages()
    }

    private fun currentMessageTime(): String =
        java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())

    private fun loadStickerDrawable(assetPath: String, maxSize: Int): android.graphics.drawable.Drawable? = runCatching {
        val source = ImageDecoder.createSource(assets, assetPath)
        ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
            val ratio = minOf(maxSize.toFloat() / info.size.width, maxSize.toFloat() / info.size.height, 1f)
            decoder.setTargetSize((info.size.width * ratio).toInt().coerceAtLeast(1), (info.size.height * ratio).toInt().coerceAtLeast(1))
        }.also {
            if (it is AnimatedImageDrawable && motion != Motion.SAVER) {
                if (motion == Motion.REDUCED) it.repeatCount = 0
                it.start()
            }
        }
    }.getOrNull()

    private fun loadGifDrawable(uri: Uri, maxSize: Int): android.graphics.drawable.Drawable? = runCatching {
        val source = ImageDecoder.createSource(contentResolver, uri)
        ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
            val ratio = minOf(maxSize.toFloat() / info.size.width, maxSize.toFloat() / info.size.height, 1f)
            decoder.setTargetSize((info.size.width * ratio).toInt().coerceAtLeast(1), (info.size.height * ratio).toInt().coerceAtLeast(1))
        }.also {
            if (it is AnimatedImageDrawable && motion != Motion.SAVER) {
                if (motion == Motion.REDUCED) it.repeatCount = 0
                it.start()
            }
        }
    }.getOrNull()

    private fun messagePreview(message: DemoMessage): String = when (message.mediaKind) {
        "sticker" -> "Стикер"
        "gif" -> message.fileName ?: "GIF"
        "image" -> message.fileName ?: "Фото"
        "file" -> message.fileName ?: "Файл"
        "voice" -> "Голосовое сообщение · " + formatDuration(message.durationSeconds ?: 1f)
        "video_note" -> "Видеокружок · " + formatDuration(message.durationSeconds ?: 1f)
        else -> message.body
    }

    // Удержание запускает fake-запись, короткое нажатие переключает voice/video-note режимы.
    private fun configureFakeRecordingControls() {
        voiceRecordingBar = findViewById(R.id.voiceRecordingBar)
        videoNoteRecordingOverlay = findViewById(R.id.videoNoteRecordingOverlay)
        voiceRecordingTimer = findViewById(R.id.voiceRecordingTimer)
        videoNoteRecordingTimer = findViewById(R.id.videoNoteRecordingTimer)
        voiceRecordingLock = findViewById(R.id.voiceRecordingLock)
        videoNoteRecordingLock = findViewById(R.id.videoNoteLock)
        voiceRecordingSend = findViewById(R.id.voiceRecordingSend)
        videoNoteRecordingSend = findViewById(R.id.videoNoteSend)

        findViewById<TextView>(R.id.voiceRecordingCancel).setOnClickListener { cancelFakeRecording() }
        findViewById<TextView>(R.id.videoNoteCancel).setOnClickListener { cancelFakeRecording() }
        voiceRecordingLock.setOnClickListener { toggleRecordingLock() }
        videoNoteRecordingLock.setOnClickListener { toggleRecordingLock() }
        voiceRecordingSend.setOnClickListener { finishFakeRecording() }
        videoNoteRecordingSend.setOnClickListener { finishFakeRecording() }

        voiceButton.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    holdTriggered = false
                    pendingHold = Runnable {
                        holdTriggered = true
                        startFakeRecording()
                    }.also { recordingHandler.postDelayed(it, 320L) }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (fakeRecording && !recordingLocked && event.rawY < initialTouchY - dp(84)) {
                        toggleRecordingLock()
                    }
                    if (fakeRecording && event.rawX < initialTouchX - dp(96)) cancelFakeRecording()
                    true
                }
                MotionEvent.ACTION_UP -> {
                    pendingHold?.let(recordingHandler::removeCallbacks)
                    pendingHold = null
                    if (!holdTriggered) {
                        voiceButton.performClick()
                        toggleRecordingMode()
                    } else if (fakeRecording && !recordingLocked) finishFakeRecording()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    pendingHold?.let(recordingHandler::removeCallbacks)
                    pendingHold = null
                    if (fakeRecording && !recordingLocked) cancelFakeRecording()
                    true
                }
                else -> true
            }
        }
    }

    private fun toggleRecordingMode() {
        if (fakeRecording) return
        videoNoteMode = !videoNoteMode
        voiceButton.setIconResource(if (videoNoteMode) R.drawable.ic_action_camera else R.drawable.ic_action_mic)
        voiceButton.contentDescription = if (videoNoteMode) "Удерживайте для записи видеокружка" else "Удерживайте для записи голосового"
        toast(if (videoNoteMode) "Режим видеокружка" else "Режим голосового сообщения")
    }

    private fun startFakeRecording() {
        if (fakeRecording) return
        fakeRecording = true
        recordingLocked = false
        recordingIsVideoNote = videoNoteMode
        recordingStartedAt = SystemClock.elapsedRealtime()
        voiceRecordingSend.visibility = View.GONE
        videoNoteRecordingSend.visibility = View.GONE
        voiceRecordingLock.text = "🔒"
        videoNoteRecordingLock.text = "🔒"
        voiceRecordingBar.visibility = if (recordingIsVideoNote) View.GONE else View.VISIBLE
        videoNoteRecordingOverlay.visibility = if (recordingIsVideoNote) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.videoNotePreview).text = chatAvatar.take(2)
        voiceButton.setIconResource(R.drawable.ic_action_stop)
        updateFakeRecordingTimer()
    }

    private val recordingTimerTick = object : Runnable {
        override fun run() {
            if (!fakeRecording) return
            updateFakeRecordingTimer()
            recordingHandler.postDelayed(this, 100L)
        }
    }

    private fun updateFakeRecordingTimer() {
        val elapsed = (SystemClock.elapsedRealtime() - recordingStartedAt).coerceAtLeast(0L)
        if (recordingIsVideoNote && elapsed >= 60_000L) {
            finishFakeRecording()
            return
        }
        val totalTenths = (elapsed / 100L).toInt()
        val label = "● %02d:%02d,%d".format(
            totalTenths / 600,
            (totalTenths / 10) % 60,
            totalTenths % 10
        )
        voiceRecordingTimer.text = label
        videoNoteRecordingTimer.text = label
        recordingHandler.removeCallbacks(recordingTimerTick)
        recordingHandler.postDelayed(recordingTimerTick, 100L)
    }

    private fun toggleRecordingLock() {
        if (!fakeRecording) return
        recordingLocked = !recordingLocked
        voiceRecordingLock.text = if (recordingLocked) "🔓" else "🔒"
        videoNoteRecordingLock.text = if (recordingLocked) "🔓" else "🔒"
        voiceRecordingSend.visibility = if (recordingLocked && !recordingIsVideoNote) View.VISIBLE else View.GONE
        videoNoteRecordingSend.visibility = if (recordingLocked && recordingIsVideoNote) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.voiceRecordingHint).text =
            if (recordingLocked) "Запись продолжается" else "← Влево — отмена"
    }

    private fun finishFakeRecording() {
        if (!fakeRecording) return
        val durationSeconds = ((SystemClock.elapsedRealtime() - recordingStartedAt) / 1000f).coerceAtLeast(1f)
        val isVideo = recordingIsVideoNote
        resetFakeRecording()
        messages.add(
            DemoMessage(
                sender = "Вы",
                body = "",
                isOutgoing = true,
                time = currentMessageTime(),
                avatar = "Я",
                mediaKind = if (isVideo) "video_note" else "voice",
                durationSeconds = durationSeconds
            )
        )
        renderMessages()
    }

    private fun cancelFakeRecording() {
        if (!fakeRecording) return
        resetFakeRecording()
        toast("Запись удалена")
    }

    private fun resetFakeRecording() {
        fakeRecording = false
        recordingLocked = false
        recordingHandler.removeCallbacks(recordingTimerTick)
        pendingHold?.let(recordingHandler::removeCallbacks)
        pendingHold = null
        voiceRecordingBar.visibility = View.GONE
        videoNoteRecordingOverlay.visibility = View.GONE
        voiceRecordingSend.visibility = View.GONE
        videoNoteRecordingSend.visibility = View.GONE
        voiceRecordingLock.text = "🔒"
        videoNoteRecordingLock.text = "🔒"
        voiceButton.setIconResource(if (videoNoteMode) R.drawable.ic_action_camera else R.drawable.ic_action_mic)
    }

    private fun createVoiceNoteView(message: DemoMessage): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        val play = TextView(this).apply {
            text = if (message.isPlaying) "Ⅱ" else "▶"
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.on_accent))
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(getColor(R.color.navigation_active))
            }
            setOnClickListener {
                message.isPlaying = !message.isPlaying
                text = if (message.isPlaying) "Ⅱ" else "▶"
            }
        }
        row.addView(play, LinearLayout.LayoutParams(dp(42), dp(42)))
        row.addView(TextView(this).apply {
            text = "▁▃▅▂▆▄▇▃▅▂▄▆▃▇▅▂▆▄▃▅▁▆▃▅▇▂▄▆▃▅▂"
            textSize = 15f
            setTextColor(getColor(R.color.navigation_active))
            maxLines = 1
            setPadding(dp(10), 0, dp(8), 0)
        }, LinearLayout.LayoutParams(0, dp(38), 1f))
        row.addView(TextView(this).apply {
            text = formatDuration(message.durationSeconds ?: 1f)
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
        })
        return row
    }

    private fun createVideoNoteView(message: DemoMessage): View {
        val circle = FrameLayout(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(getColor(R.color.surface_secondary))
                setStroke(dp(3), getColor(R.color.navigation_active))
            }
            clipToOutline = true
            isClickable = true
            setOnClickListener {
                message.isPlaying = !message.isPlaying
                findViewWithTag<TextView>("video-play-" + message.time)?.text =
                    if (message.isPlaying) "Ⅱ" else "▶"
            }
        }
        circle.addView(TextView(this).apply {
            text = if (message.isPlaying) "Ⅱ" else "▶"
            tag = "video-play-" + message.time
            gravity = Gravity.CENTER
            textSize = 36f
            setTextColor(getColor(R.color.navigation_active))
        }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        circle.addView(TextView(this).apply {
            text = formatDuration(message.durationSeconds ?: 1f)
            textSize = 11f
            setTextColor(getColor(R.color.white))
            setPadding(dp(6), dp(2), dp(6), dp(2))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(0x88000000.toInt())
            }
            val params = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END)
            params.marginEnd = dp(8)
            params.bottomMargin = dp(8)
            layoutParams = params
        })
        return circle
    }

    private fun formatDuration(duration: Float): String {
        val totalTenths = (duration * 10).toInt().coerceAtLeast(0)
        return "%02d:%02d".format(totalTenths / 600, (totalTenths / 10) % 60)
    }

    // Нижняя панель вложений даёт вход в галерею, файловый picker и будущие типы вложений.
    private fun showAttachmentOptions() {
        val dialog = BottomSheetDialog(this)
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(18))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadii = floatArrayOf(dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat(), 0f, 0f, 0f, 0f)
                setColor(getColor(R.color.block))
            }
        }
        sheet.addView(View(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(4).toFloat()
                setColor(getColor(R.color.text_hint))
            }
        }, LinearLayout.LayoutParams(dp(36), dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(12)
        })

        val recentMedia = messages.filter {
            it.mediaKind in setOf("image", "gif", "file") && it.mediaUri != null
        }.takeLast(9).reversed()
        if (recentMedia.isEmpty()) {
            sheet.addView(TextView(this).apply {
                text = "Недавние файлы появятся здесь"
                gravity = Gravity.CENTER
                setTextColor(getColor(R.color.text_secondary))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(115))
            })
        } else {
            val grid = android.widget.GridLayout(this).apply { columnCount = 3 }
            recentMedia.forEach { message ->
                val uri = message.mediaUri ?: return@forEach
                val tile = if (message.mediaKind == "file") {
                    TextView(this).apply {
                        text = "▤\n" + (message.fileName ?: "Файл")
                        gravity = Gravity.CENTER
                        maxLines = 2
                        setTextColor(getColor(R.color.text_primary))
                        setBackgroundColor(getColor(R.color.surface_secondary))
                    }
                } else {
                    ImageView(this).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setImageDrawable(loadGifDrawable(uri, dp(96)))
                    }
                }
                tile.setOnClickListener {
                    dialog.dismiss()
                    val mime = contentResolver.getType(uri) ?: if (message.mediaKind == "gif") "image/gif" else "application/octet-stream"
                    when (message.mediaKind) {
                        "gif" -> sendGif(uri)
                        "image" -> sendImage(uri)
                        else -> sendFile(uri, mime)
                    }
                }
                grid.addView(tile, android.widget.GridLayout.LayoutParams().apply {
                    width = dp(96)
                    height = dp(84)
                    setMargins(dp(2), dp(2), dp(2), dp(2))
                })
            }
            sheet.addView(android.widget.HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                addView(grid)
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(92)))
        }

        val actions = listOf(
            Triple("▧", "Галерея", "image/*"),
            Triple("▤", "Файл", "*/*"),
            Triple("⌖", "Геопозиция", "location"),
            Triple("▤", "Статья", "article"),
            Triple("▦", "Опрос", "poll")
        )
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        actions.forEach { (icon, label, action) ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setPadding(dp(4), dp(8), dp(4), dp(8))
            }
            item.addView(TextView(this).apply {
                text = icon
                textSize = 23f
                gravity = Gravity.CENTER
                setTextColor(getColor(R.color.navigation_active))
            }, LinearLayout.LayoutParams(dp(44), dp(36)))
            item.addView(TextView(this).apply {
                text = label
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(getColor(R.color.text_primary))
                maxLines = 1
            })
            item.setOnClickListener {
                dialog.dismiss()
                when (action) {
                    "location" -> toast("Отправка геопозиции появится позже")
                    "article" -> toast("Создание статьи появится позже")
                    "poll" -> toast("Создание опроса появится позже")
                    else -> openContentPicker(action)
                }
            }
            actionRow.addView(item, LinearLayout.LayoutParams(0, dp(66), 1f))
        }
        sheet.addView(actionRow)
        dialog.setContentView(sheet)
        dialog.show()
    }

    private fun openContentPicker(mimeType: String) {
        val action = if (mimeType.startsWith("image/")) Intent.ACTION_GET_CONTENT else Intent.ACTION_OPEN_DOCUMENT
        val intent = Intent(action).apply {
            type = mimeType
            addCategory(Intent.CATEGORY_OPENABLE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        pendingAttachmentMimeType = mimeType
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
        var myReaction: String? = null,
        val mediaKind: String? = null,
        val mediaSource: String? = null,
        val mediaUri: Uri? = null,
        val stickerEmoji: String? = null,
        val fileName: String? = null,
        val fileSizeLabel: String = "Файл",
        val fileMimeType: String? = null,
        val durationSeconds: Float? = null,
        var isPlaying: Boolean = false
    )

    companion object {
        const val EXTRA_SUPPORT = "support_chat"
        const val EXTRA_TITLE = "chat_title"
        const val EXTRA_TYPE = "chat_type"
        const val EXTRA_AVATAR = "chat_avatar"
    }
}

