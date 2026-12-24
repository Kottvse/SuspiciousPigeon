package com.kottvse.suspiciouspigeon.chats

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.NestedScrollView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.data.ChatMessage
import com.kottvse.suspiciouspigeon.data.ChatStore
import com.kottvse.suspiciouspigeon.data.ChatType
import com.kottvse.suspiciouspigeon.data.VoiceWaveforms
import com.kottvse.suspiciouspigeon.ui.FullscreenTextEditor
import com.kottvse.suspiciouspigeon.ui.MaxWidthLinearLayout
import com.kottvse.suspiciouspigeon.ui.PigeonWeight
import com.kottvse.suspiciouspigeon.ui.VoiceWaveformView
import com.kottvse.suspiciouspigeon.ui.applySoftAvatar
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets
import com.kottvse.suspiciouspigeon.ui.dp
import com.kottvse.suspiciouspigeon.ui.ovalDrawable
import com.kottvse.suspiciouspigeon.ui.pigeonTypeface
import com.kottvse.suspiciouspigeon.ui.roundedDrawable
import com.kottvse.suspiciouspigeon.ui.setPigeonFont
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.min

/**
 * Личный диалог или беседа. История, реакции, закрепления, вложения и голосовые
 * сообщения читаются и сохраняются через ChatStore. Запись голоса настоящая,
 * с живой дорожкой из амплитуд, а воспроизведение идёт через MediaPlayer.
 */
class ChatConversationActivity : AppCompatActivity() {
    private lateinit var messageList: LinearLayout
    private lateinit var messageInput: EditText
    private lateinit var conversationScroll: NestedScrollView
    private lateinit var sendButton: MaterialButton
    private lateinit var voiceButton: MaterialButton
    private lateinit var expandButton: MaterialButton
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
    private lateinit var voiceRecordingWave: VoiceWaveformView
    private lateinit var voiceRecordingLock: TextView
    private lateinit var videoNoteRecordingLock: TextView
    private lateinit var voiceRecordingSend: TextView
    private lateinit var videoNoteRecordingSend: TextView

    private var chatId: String = ""
    private var chatTitle = "Мария Лебедева"
    private var chatType = ChatType.PERSONAL
    private var chatAvatar = "МЛ"
    private lateinit var messages: MutableList<ChatMessage>
    private var replyingToId: String? = null
    private var currentPinnedIndex = 0

    private enum class PickerPage { EMOJI, STICKERS, GIF }
    private var currentPickerPage = PickerPage.EMOJI
    private var currentEmojiCategory = "all"
    private var pendingAttachmentMimeType: String? = null

    // Состояние записи голосового/видеосообщения.
    private var isRecording = false
    private var recordingLocked = false
    private var recordingIsVideo = false
    private var videoNoteMode = false
    private var recordingStartedAt = 0L
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var holdTriggered = false
    private var pendingHold: Runnable? = null
    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private val recordingAmplitudes = mutableListOf<Int>()
    private val recordingHandler = Handler(Looper.getMainLooper())

    // Состояние проигрывания голосового.
    private data class VoiceBinding(
        val wave: VoiceWaveformView,
        val current: TextView,
        val button: ImageView,
        val message: ChatMessage,
        val totalMs: Long
    )
    private val voiceViews = mutableMapOf<String, VoiceBinding>()
    private var activeVoiceId: String? = null
    private var audioPlayer: MediaPlayer? = null
    private var voicePositionMs = 0L

    private val microphonePermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            toast("Микрофон готов. Удерживайте кнопку для записи.")
        } else {
            toast("Без доступа к микрофону запись невозможна")
        }
    }

    private val attachmentPicker = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data
        val requestedMime = pendingAttachmentMimeType
        pendingAttachmentMimeType = null
        if (result.resultCode == RESULT_OK && uri != null) {
            val name = ChatStore.displayName(uri) ?: uri.lastPathSegment ?: "Вложение"
            val size = ChatStore.fileSize(uri)
            val mime = contentResolver.getType(uri) ?: requestedMime
            val imported = ChatStore.importAttachment(chatId, uri)
            if (imported == null) {
                toast("Не удалось прикрепить файл")
            } else {
                when {
                    mime == "image/gif" || requestedMime == "image/gif" -> sendGif(imported.absolutePath, name)
                    mime?.startsWith("image/") == true || requestedMime?.startsWith("image/") == true ->
                        sendImage(imported.absolutePath, name)
                    else -> sendFile(imported.absolutePath, name, size, mime)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_chat_conversation)
        findViewById<View>(R.id.chatConversationRoot).applySystemAndImeInsets()

        resolveChat()
        messages = ChatStore.getMessages(chatId)
        ChatStore.markRead(chatId)
        bindViews()
        setupHeader()
        setupComposer()
        setupPickers()
        configureVoiceControls()
        renderMessages()
    }

    override fun onStop() {
        pauseVoicePlayback()
        super.onStop()
    }

    override fun onDestroy() {
        recordingHandler.removeCallbacksAndMessages(null)
        if (isRecording) {
            runCatching { if (!recordingIsVideo) recorder?.stop() }
            runCatching { recorder?.release() }
            recorder = null
            recordingFile?.delete()
            recordingFile = null
            isRecording = false
        }
        releaseVoicePlayer()
        super.onDestroy()
    }

    private fun resolveChat() {
        val suppliedId = intent.getStringExtra(EXTRA_CHAT_ID)
        var chat = if (!suppliedId.isNullOrBlank()) ChatStore.getChat(suppliedId) else null
        chatTitle = intent.getStringExtra(EXTRA_TITLE) ?: chatTitle
        chatType = intent.getStringExtra(EXTRA_TYPE) ?: chatType
        chatAvatar = intent.getStringExtra(EXTRA_AVATAR) ?: chatAvatar
        if (chat == null) {
            chat = ChatStore.findOrCreateChat(chatTitle, chatType, chatAvatar)
        }
        chatId = chat.id
        chatTitle = chat.title
        chatType = chat.type
        chatAvatar = chat.avatar.ifBlank { initials(chat.title) }
    }

    private fun bindViews() {
        messageList = findViewById(R.id.messageList)
        messageInput = findViewById(R.id.messageInput)
        conversationScroll = findViewById(R.id.conversationScroll)
        replyPreview = findViewById(R.id.replyPreview)
        emojiStickerPanel = findViewById(R.id.emojiStickerPanel)
        pickerContent = findViewById(R.id.pickerContent)
        messageStickerButton = findViewById(R.id.messageSticker)
        pickerSearchInput = findViewById(R.id.pickerSearchInput)
        pickerCategories = findViewById(R.id.pickerCategories)
        sendButton = findViewById(R.id.messageSend)
        voiceButton = findViewById(R.id.messageVoice)
        expandButton = findViewById(R.id.messageExpand)
        voiceRecordingBar = findViewById(R.id.voiceRecordingBar)
        videoNoteRecordingOverlay = findViewById(R.id.videoNoteRecordingOverlay)
        voiceRecordingTimer = findViewById(R.id.voiceRecordingTimer)
        videoNoteRecordingTimer = findViewById(R.id.videoNoteRecordingTimer)
        voiceRecordingWave = findViewById(R.id.voiceRecordingWave)
        voiceRecordingLock = findViewById(R.id.voiceRecordingLock)
        videoNoteRecordingLock = findViewById(R.id.videoNoteLock)
        voiceRecordingSend = findViewById(R.id.voiceRecordingSend)
        videoNoteRecordingSend = findViewById(R.id.videoNoteSend)
        pickerSearchInput.backgroundTintList = null

        // Поле ввода всегда должно находиться над панелью эмодзи.
        findViewById<LinearLayout>(R.id.messageComposer).apply {
            removeView(emojiStickerPanel)
            addView(emojiStickerPanel)
        }

        findViewById<Button>(R.id.conversationBack).setOnClickListener { finish() }
        findViewById<View>(R.id.conversationProfileTarget).setOnClickListener { showChatProfile() }
        findViewById<Button>(R.id.conversationCall).setOnClickListener { toast("Звонки появятся позже") }
        findViewById<Button>(R.id.conversationMenu).setOnClickListener { showChatMenu(it) }
        findViewById<TextView>(R.id.conversationPinned).setOnClickListener { showNextPinnedMessage() }
        findViewById<Button>(R.id.conversationPinnedListButton).setOnClickListener { showPinnedMessages() }
    }

    private fun setupHeader() {
        findViewById<TextView>(R.id.conversationTitle).text = chatTitle
        findViewById<TextView>(R.id.conversationSubtitle).text = when (chatType) {
            ChatType.GROUP -> "участники недавно были в сети"
            ChatType.SERVICE -> "сервисный аккаунт"
            else -> "был(а) недавно"
        }
        findViewById<TextView>(R.id.conversationAvatar).apply {
            text = chatAvatar
            applySoftAvatar(chatTitle, 42, 15f)
            layoutParams = FrameLayout.LayoutParams(dp(42), dp(42), Gravity.CENTER)
        }
        findViewById<View>(R.id.conversationPresenceDot).visibility =
            if (chatType == ChatType.PERSONAL) View.VISIBLE else View.GONE
    }

    private fun setupComposer() {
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
        messageInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = updateComposerActions()
            override fun afterTextChanged(s: Editable?) = Unit
        })
        messageInput.setOnClickListener {
            if (emojiStickerPanel.visibility == View.VISIBLE) showKeyboard()
        }
        messageStickerButton.setOnClickListener { toggleEmojiStickerPanel() }
        findViewById<Button>(R.id.messageAttach).setOnClickListener { showAttachmentOptions() }
        findViewById<Button>(R.id.replyPreviewCancel).setOnClickListener { clearReplyPreview() }
        updateComposerActions()
    }

    private fun setupPickers() {
        findViewById<TextView>(R.id.pickerEmojiTab).setOnClickListener { showPickerPage(PickerPage.EMOJI) }
        findViewById<TextView>(R.id.pickerStickersTab).setOnClickListener { showPickerPage(PickerPage.STICKERS) }
        findViewById<TextView>(R.id.pickerGifTab).setOnClickListener { showPickerPage(PickerPage.GIF) }
        findViewById<TextView>(R.id.pickerCloseButton).setOnClickListener { showKeyboard() }
        buildPickerCategories()
        pickerSearchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = renderCurrentPickerPage()
            override fun afterTextChanged(s: Editable?) = Unit
        })
    }

    // ---------------------------------------------------------------------
    // История сообщений
    // ---------------------------------------------------------------------

    private fun renderMessages(preserveScrollY: Int? = null) {
        messageList.removeAllViews()
        voiceViews.clear()
        var previousDay = Int.MIN_VALUE
        messages.forEach { message ->
            val day = dayKey(message.timestamp)
            if (day != previousDay) {
                messageList.addView(createDayLabel(dayLabel(message.timestamp)))
                previousDay = day
            }
            messageList.addView(createMessageRow(message))
        }
        if (messages.isEmpty()) messageList.addView(createEmptyConversationView())
        updatePinnedMessage()
        conversationScroll.post {
            if (preserveScrollY != null) conversationScroll.scrollTo(0, preserveScrollY)
            else conversationScroll.fullScroll(View.FOCUS_DOWN)
        }
    }

    private fun createEmptyConversationView(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(28), dp(72), dp(28), dp(32))
        addView(TextView(this@ChatConversationActivity).apply {
            text = "👋"
            textSize = 34f
            gravity = Gravity.CENTER
            background = roundedDrawable(getColor(R.color.input_surface), 32f)
        }, LinearLayout.LayoutParams(dp(64), dp(64)))
        addView(TextView(this@ChatConversationActivity).apply {
            text = "Начните разговор"
            textSize = 18f
            setPigeonFont(PigeonWeight.SEMIBOLD)
            setTextColor(getColor(R.color.text_primary))
            setPadding(0, dp(16), 0, dp(6))
        })
        addView(TextView(this@ChatConversationActivity).apply {
            text = "Напишите сообщение или запишите голосовое — история сохранится."
            textSize = 14f
            setPigeonFont(PigeonWeight.REGULAR)
            setTextColor(getColor(R.color.text_secondary))
            gravity = Gravity.CENTER
            setLineSpacing(dp(2).toFloat(), 1f)
        })
    }

    private fun createDayLabel(label: String): View = FrameLayout(this).apply {
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4); bottomMargin = dp(10) }
        addView(TextView(this@ChatConversationActivity).apply {
            text = label
            textSize = 11f
            setPigeonFont(PigeonWeight.MEDIUM)
            setTextColor(getColor(R.color.text_secondary))
            background = ContextCompat.getDrawable(this@ChatConversationActivity, R.drawable.bg_date_chip)
            setPadding(dp(12), dp(5), dp(12), dp(5))
        }, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL
        ))
    }

    private fun createMessageRow(message: ChatMessage): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (message.isOutgoing) Gravity.END or Gravity.BOTTOM else Gravity.START or Gravity.BOTTOM
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(7) }
            tag = "row:${message.id}"
        }
        val showAvatar = chatType == ChatType.GROUP && !message.isOutgoing
        if (showAvatar) {
            row.addView(TextView(this).apply {
                text = message.avatar.ifBlank { initials(message.sender) }
                applySoftAvatar(message.sender, 28, 10f)
                contentDescription = null
            }, LinearLayout.LayoutParams(dp(28), dp(28)).apply {
                gravity = Gravity.BOTTOM
                marginEnd = dp(6)
                bottomMargin = dp(2)
            })
        }
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val bubble = createBubble(message)
        column.addView(bubble)
        addReactions(column, message)
        row.addView(column)
        return row
    }

    private fun createBubble(message: ChatMessage): View {
        val roundMedia = message.mediaKind == "sticker" || message.mediaKind == "video_note"
        val isVoice = message.mediaKind == "voice"
        val maxBubbleWidth = min(
            resources.displayMetrics.widthPixels - dp(48) - (if (chatType == ChatType.GROUP && !message.isOutgoing) dp(38) else 0),
            dp(332)
        )
        val bubble = MaxWidthLinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            maxWidthPx = maxBubbleWidth
            isClickable = true
            isFocusable = true
            setOnClickListener {
                if (message.mediaKind == "sticker") showStickerPackSheet()
                else showMessageActions(it, message)
            }
        }
        if (isVoice) {
            bubble.orientation = LinearLayout.HORIZONTAL
            bubble.gravity = Gravity.CENTER_VERTICAL
            bubble.background = ContextCompat.getDrawable(this, R.drawable.bg_voice_capsule)
            bubble.setPadding(dp(7), dp(7), dp(12), dp(7))
            bubble.layoutParams = LinearLayout.LayoutParams(
                min(maxBubbleWidth, dp(326)), ViewGroup.LayoutParams.WRAP_CONTENT
            )
        } else if (roundMedia) {
            bubble.setPadding(0, 0, 0, 0)
        } else {
            bubble.background = ContextCompat.getDrawable(
                this, if (message.isOutgoing) R.drawable.bg_bubble_outgoing else R.drawable.bg_bubble_incoming
            )
            bubble.setPadding(dp(14), dp(9), dp(14), dp(8))
        }

        if (chatType == ChatType.GROUP && !message.isOutgoing) {
            bubble.addView(TextView(this).apply {
                text = message.sender
                textSize = 11f
                setPigeonFont(PigeonWeight.SEMIBOLD)
                setTextColor(getColor(R.color.accent_soft_text))
                setPadding(0, 0, 0, dp(4))
            })
        }

        message.replyToId?.let { replyId ->
            messages.firstOrNull { it.id == replyId }?.let { replied ->
                bubble.addView(createReplyQuote(replied, message.isOutgoing), LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(6) })
            }
        }

        when (message.mediaKind) {
            "sticker" -> {
                val image = ImageView(this).apply {
                    adjustViewBounds = true
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setImageDrawable(loadImageFromSource(message.mediaSource, dp(174)))
                    contentDescription = "Стикер"
                }
                bubble.addView(image, LinearLayout.LayoutParams(dp(174), dp(174)))
            }
            "gif", "image" -> {
                val image = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    background = roundedDrawable(Color.TRANSPARENT, 14f)
                    clipToOutline = true
                    setImageDrawable(loadImageFromSource(message.mediaSource, dp(240)))
                    contentDescription = if (message.mediaKind == "gif") "GIF" else "Фото"
                }
                bubble.addView(image, LinearLayout.LayoutParams(dp(228), dp(182)))
            }
            "file" -> bubble.addView(createFileView(message))
            "voice" -> addVoiceContent(bubble, message)
            "video_note" -> bubble.addView(createVideoNoteView(message), LinearLayout.LayoutParams(dp(158), dp(158)))
            else -> if (message.body.isNotEmpty()) {
                bubble.addView(TextView(this).apply {
                    text = message.body
                    textSize = 15.5f
                    setPigeonFont(PigeonWeight.REGULAR)
                    setTextColor(getColor(if (message.isOutgoing) R.color.bubble_outgoing_text else R.color.text_primary))
                    setLineSpacing(dp(2).toFloat(), 1f)
                    maxWidth = maxBubbleWidth - dp(28)
                })
            }
        }

        if (!isVoice && message.mediaKind != "video_note") addMessageFooter(bubble, message)
        return bubble
    }

    private fun createFileView(message: ChatMessage): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedDrawable(getColor(R.color.input_surface), 13f)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        box.addView(TextView(this).apply {
            text = "▤  " + (message.fileName ?: "Файл")
            textSize = 14f
            setPigeonFont(PigeonWeight.SEMIBOLD)
            setTextColor(getColor(R.color.text_primary))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
        })
        box.addView(TextView(this).apply {
            text = message.fileSizeLabel
            textSize = 11f
            setPigeonFont(PigeonWeight.REGULAR)
            setTextColor(getColor(R.color.text_hint))
            setPadding(0, dp(3), 0, 0)
        })
        return box
    }

    private fun addMessageFooter(bubble: LinearLayout, message: ChatMessage) {
        val color = getColor(if (message.isOutgoing) R.color.bubble_outgoing_muted else R.color.text_hint)
        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        if (message.editedAt != null) {
            footer.addView(TextView(this).apply {
                text = "изменено"
                textSize = 10f
                setPigeonFont(PigeonWeight.REGULAR)
                setTextColor(color)
                setPadding(0, 0, dp(6), 0)
            })
        }
        if (message.isPinned) {
            footer.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_pin_24)
                setColorFilter(color)
                contentDescription = "Закреплено"
            }, LinearLayout.LayoutParams(dp(11), dp(11)).apply { marginEnd = dp(3) })
        }
        footer.addView(TextView(this).apply {
            text = clockTime(message.timestamp)
            textSize = 10f
            setPigeonFont(PigeonWeight.MEDIUM)
            setTextColor(color)
        })
        if (message.isOutgoing) {
            footer.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_check_double_24)
                setColorFilter(color)
                contentDescription = "Доставлено"
            }, LinearLayout.LayoutParams(dp(14), dp(14)).apply { marginStart = dp(3) })
        }
        bubble.addView(footer)
    }

    private fun createReplyQuote(replied: ChatMessage, outgoingBubble: Boolean): View {
        val mainColor = getColor(if (outgoingBubble) R.color.bubble_outgoing_text else R.color.text_primary)
        val secondaryColor = getColor(if (outgoingBubble) R.color.bubble_outgoing_muted else R.color.text_secondary)
        val quote = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = roundedDrawable(
                getColor(if (outgoingBubble) R.color.bubble_quote_outgoing else R.color.bubble_quote_incoming), 11f
            )
            isClickable = true
            isFocusable = true
            setOnClickListener { scrollToMessage(replied.id) }
        }
        quote.addView(View(this).apply {
            background = ovalDrawable(getColor(if (outgoingBubble) R.color.white else R.color.navigation_active))
            layoutParams = LinearLayout.LayoutParams(dp(3), dp(31))
        })
        val labels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        labels.addView(TextView(this).apply {
            text = replied.sender
            textSize = 11f
            setPigeonFont(PigeonWeight.SEMIBOLD)
            setTextColor(if (outgoingBubble) mainColor else getColor(R.color.accent_soft_text))
        })
        labels.addView(TextView(this).apply {
            text = messagePreview(replied)
            textSize = 12f
            setPigeonFont(PigeonWeight.REGULAR)
            setTextColor(secondaryColor)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(2), 0, 0)
        })
        quote.addView(labels)
        return quote
    }

    private fun addReactions(column: LinearLayout, message: ChatMessage) {
        if (message.reactions.isEmpty()) return
        val reactionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (message.isOutgoing) Gravity.END else Gravity.START
            setPadding(dp(4), 0, dp(4), 0)
        }
        message.reactions.forEach { (emoji, count) ->
            val selected = emoji == message.myReaction
            reactionRow.addView(TextView(this).apply {
                text = "$emoji $count"
                textSize = 12f
                setPigeonFont(PigeonWeight.MEDIUM)
                setTextColor(getColor(if (selected) R.color.accent_soft_text else R.color.text_primary))
                setPadding(dp(9), dp(4), dp(9), dp(4))
                background = roundedDrawable(
                    getColor(if (selected) R.color.accent_soft else R.color.input_surface),
                    14f,
                    getColor(if (selected) R.color.navigation_active else R.color.input_surface),
                    1f
                )
                setOnClickListener { toggleReaction(message, emoji) }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(4)
                    marginEnd = dp(4)
                }
            })
        }
        column.addView(reactionRow)
    }

    private fun scrollToMessage(messageId: String) {
        val target = messageList.findViewWithTag<View>("row:$messageId")
        if (target == null) {
            toast("Сообщение не найдено")
            return
        }
        conversationScroll.post {
            conversationScroll.smoothScrollTo(0, target.top - dp(10))
            target.animate().alpha(0.6f).setDuration(120).withEndAction {
                target.animate().alpha(1f).setDuration(180).start()
            }.start()
        }
    }

    private fun updatePinnedMessage() {
        val pinned = messages.filter { it.isPinned }
        val bar = findViewById<View>(R.id.conversationPinnedBar)
        val label = findViewById<TextView>(R.id.conversationPinned)
        if (pinned.isEmpty()) {
            bar.visibility = View.GONE
            currentPinnedIndex = 0
            return
        }
        currentPinnedIndex = currentPinnedIndex.coerceIn(0, pinned.lastIndex)
        val pinnedMessage = pinned[currentPinnedIndex]
        bar.visibility = View.VISIBLE
        label.text = "Закреплённое сообщение · ${currentPinnedIndex + 1} из ${pinned.size}\n" +
            "${pinnedMessage.sender}: ${messagePreview(pinnedMessage)}"
    }

    private fun showNextPinnedMessage() {
        val pinned = messages.filter { it.isPinned }
        if (pinned.isEmpty()) return
        currentPinnedIndex = currentPinnedIndex.coerceIn(0, pinned.lastIndex)
        scrollToMessage(pinned[currentPinnedIndex].id)
        currentPinnedIndex = (currentPinnedIndex + 1) % pinned.size
        updatePinnedMessage()
    }

    private fun showPinnedMessages() {
        val pinned = messages.filter { it.isPinned }
        if (pinned.isEmpty()) return
        val items = pinned.mapIndexed { index, message ->
            "#${index + 1} · ${message.sender}: ${messagePreview(message)}"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Закреплённые сообщения (${pinned.size})")
            .setItems(items) { _, index ->
                currentPinnedIndex = index
                updatePinnedMessage()
                scrollToMessage(pinned[index].id)
            }
            .setNeutralButton("Открепить все") { _, _ ->
                pinned.forEach { it.isPinned = false }
                currentPinnedIndex = 0
                ChatStore.persist()
                updatePinnedMessage()
                toast("Закрепления сняты")
            }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun addVoiceContent(bubble: LinearLayout, message: ChatMessage) {
        val play = ImageView(this).apply {
            background = ContextCompat.getDrawable(this@ChatConversationActivity, R.drawable.bg_voice_play)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setImageResource(R.drawable.ic_play_24)
            setColorFilter(getColor(R.color.on_accent))
            contentDescription = "Воспроизвести голосовое сообщение"
            isClickable = true
            isFocusable = true
            setOnClickListener { toggleVoicePlayback(message) }
        }
        bubble.addView(play, LinearLayout.LayoutParams(dp(42), dp(42)))
        val persistedWave = message.waveform
        val range = (persistedWave.maxOrNull() ?: 0) - (persistedWave.minOrNull() ?: 0)
        val resolvedWave = if (persistedWave.size < 8 || range < 20) {
            VoiceWaveforms.stylized(message.durationMs ?: 1000L, message.id.hashCode().toLong())
        } else {
            persistedWave
        }
        val wave = VoiceWaveformView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                marginStart = dp(9)
                marginEnd = dp(9)
            }
            setWaveform(resolvedWave)
        }
        bubble.addView(wave)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42))
        }
        val totalMs = (message.durationMs ?: 1L).coerceAtLeast(1L)
        val current = TextView(this).apply {
            text = formatClock(0L)
            textSize = 12f
            setPigeonFont(PigeonWeight.SEMIBOLD)
            setTextColor(getColor(R.color.text_primary))
            gravity = Gravity.END
        }
        val total = TextView(this).apply {
            text = formatTotal(totalMs)
            textSize = 12f
            setPigeonFont(PigeonWeight.REGULAR)
            setTextColor(getColor(R.color.text_hint))
            gravity = Gravity.END
            setPadding(0, dp(4), 0, 0)
        }
        col.addView(current, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(total, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        bubble.addView(col)
        voiceViews[message.id] = VoiceBinding(wave, current, play, message, totalMs)
        updateVoiceBinding(message.id)
    }

    private fun createVideoNoteView(message: ChatMessage): View {
        var playing = false
        val circle = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(getColor(R.color.surface_secondary))
                setStroke(dp(3), getColor(R.color.navigation_active))
            }
            clipToOutline = true
            isClickable = true
            isFocusable = true
        }
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_play_24)
            setColorFilter(getColor(R.color.navigation_active))
            contentDescription = "Воспроизвести видеосообщение"
        }
        icon.setOnClickListener {
            playing = !playing
            icon.setImageResource(if (playing) R.drawable.ic_pause_24 else R.drawable.ic_play_24)
        }
        circle.addView(icon, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER))
        circle.addView(TextView(this).apply {
            text = formatTotal(message.durationMs ?: 1000L)
            textSize = 11f
            setPigeonFont(PigeonWeight.MEDIUM)
            setTextColor(Color.WHITE)
            setPadding(dp(7), dp(3), dp(7), dp(3))
            background = roundedDrawable(0x99000000.toInt(), 11f)
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END).apply {
            marginEnd = dp(10)
            bottomMargin = dp(10)
        })
        circle.setOnClickListener { icon.performClick() }
        return circle
    }

    // ---------------------------------------------------------------------
    // Реакции, контекстные действия и закрепления
    // ---------------------------------------------------------------------

    private fun showMessageActions(@Suppress("UNUSED_PARAMETER") anchor: View, message: ChatMessage) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(8))
            background = roundedDrawable(getColor(R.color.block), 18f, getColor(R.color.divider), 1f)
        }
        lateinit var dialog: AlertDialog
        val reactionBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val quickReactions = (listOfNotNull(message.stickerEmoji) + listOf("❤️", "👍", "😂", "😮", "😢", "🔥"))
            .distinct().take(6)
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
        reactionBar.addView(TextView(this).apply {
            text = "⌄"
            textSize = 21f
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.text_primary))
            background = ovalDrawable(getColor(R.color.surface_secondary))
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
            setBackgroundColor(getColor(R.color.divider))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
                topMargin = dp(4)
                bottomMargin = dp(4)
            }
        })
        fun action(label: String, icon: String, callback: () -> Unit) {
            panel.addView(TextView(this).apply {
                text = "$icon   $label"
                textSize = 15f
                setPigeonFont(PigeonWeight.MEDIUM)
                setTextColor(getColor(R.color.text_primary))
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), 0, dp(8), 0)
                minHeight = dp(44)
                isClickable = true
                isFocusable = true
                setOnClickListener { callback() }
            })
        }
        dialog = AlertDialog.Builder(this).setView(panel).create()
        action("Ответить", "↶") {
            dialog.dismiss()
            setReplyPreview(message)
        }
        action("Скопировать", "▢") {
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Сообщение", messagePreview(message)))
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
        action(if (message.isPinned) "Открепить" else "Закрепить", "📌") {
            message.isPinned = !message.isPinned
            if (message.isPinned) currentPinnedIndex = messages.count { it.isPinned } - 1
            ChatStore.persist()
            updatePinnedMessage()
            dialog.dismiss()
            toast(if (message.isPinned) "Сообщение закреплено" else "Закрепление снято")
        }
        if (message.isOutgoing && message.mediaKind == null) {
            action("Изменить", "✎") {
                dialog.dismiss()
                val input = EditText(this).apply {
                    setText(message.body)
                    minLines = 1
                    setPigeonFont(PigeonWeight.REGULAR)
                    background = roundedDrawable(getColor(R.color.input_surface), 14f)
                    backgroundTintList = null
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                }
                AlertDialog.Builder(this)
                    .setTitle("Изменить сообщение")
                    .setView(FullscreenTextEditor.wrapWithExpandButton(this, input, "Изменить сообщение"))
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Сохранить") { _, _ ->
                        val updated = input.text.toString().trim()
                        if (updated.isNotEmpty()) {
                            message.body = updated
                            message.editedAt = System.currentTimeMillis()
                            ChatStore.persist()
                            ChatStore.syncChatPreview(chatId)
                            renderMessages()
                        }
                    }.show()
            }
            action("Удалить", "⌫") {
                dialog.dismiss()
                if (activeVoiceId == message.id) releaseVoicePlayer()
                messages.removeAll { it.id == message.id }
                ChatStore.syncChatPreview(chatId)
                renderMessages()
                toast("Сообщение удалено")
            }
        }
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout(dp(304), WindowManager.LayoutParams.WRAP_CONTENT)
    }

    private fun toggleReaction(message: ChatMessage, emoji: String) {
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
        ChatStore.persist()
        renderMessages(preserveScrollY = currentScrollY)
    }

    private fun showMoreReactions(message: ChatMessage) {
        val reactions = listOf(
            "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣", "😊", "🙂", "🙃", "😉",
            "😍", "🥰", "😘", "😋", "😎", "🤔", "🤗", "🤩", "🥳", "😭", "😢", "😮",
            "😱", "😴", "🤯", "😡", "👍", "👎", "👏", "🙌", "🙏", "🤝", "💪", "🫶",
            "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "💔", "💯", "✨", "🎉", "🔥",
            "🌹", "☕", "🐦", "🐱", "🐶", "🦋", "🍕", "🍰", "⚽", "🎵", "✅", "👀"
        )
        val grid = GridLayout(this).apply {
            columnCount = 6
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Реакции")
            .setView(ScrollView(this).apply { addView(grid) })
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
            }, GridLayout.LayoutParams().apply {
                width = dp(48)
                height = dp(48)
                setMargins(dp(2), dp(2), dp(2), dp(2))
            })
        }
        dialog.show()
    }

    private fun setReplyPreview(message: ChatMessage) {
        replyingToId = message.id
        findViewById<TextView>(R.id.replyPreviewSender).text = message.sender
        findViewById<TextView>(R.id.replyPreviewText).text = messagePreview(message)
        replyPreview.visibility = View.VISIBLE
        messageInput.requestFocus()
    }

    private fun clearReplyPreview() {
        replyingToId = null
        replyPreview.visibility = View.GONE
    }

    // ---------------------------------------------------------------------
    // Отправка текста и вложений
    // ---------------------------------------------------------------------

    private fun updateComposerActions() {
        val hasText = messageInput.text.toString().isNotBlank()
        sendButton.visibility = if (hasText) View.VISIBLE else View.GONE
        voiceButton.visibility = if (hasText) View.GONE else View.VISIBLE
        messageInput.post {
            expandButton.visibility = if (messageInput.lineCount >= 6) View.VISIBLE else View.GONE
        }
    }

    private fun sendMessage() {
        val body = messageInput.text.toString().trim()
        if (body.isEmpty()) return
        val message = ChatMessage(
            id = UUID.randomUUID().toString(),
            sender = "Вы",
            body = body,
            isOutgoing = true,
            timestamp = System.currentTimeMillis(),
            avatar = "Я",
            replyToId = replyingToId
        )
        clearReplyPreview()
        messageInput.text.clear()
        updateComposerActions()
        commitMessage(message)
    }

    private fun commitMessage(message: ChatMessage) {
        ChatStore.addMessage(chatId, message)
        renderMessages()
    }

    private fun sendSticker(assetPath: String) {
        commitMessage(
            ChatMessage(
                id = UUID.randomUUID().toString(),
                sender = "Вы",
                body = "",
                isOutgoing = true,
                timestamp = System.currentTimeMillis(),
                avatar = "Я",
                mediaKind = "sticker",
                mediaSource = assetPath,
                stickerEmoji = stickerEmojiFor(assetPath)
            )
        )
    }

    private fun sendImage(source: String, name: String) {
        commitMessage(
            ChatMessage(
                id = UUID.randomUUID().toString(),
                sender = "Вы",
                body = "",
                isOutgoing = true,
                timestamp = System.currentTimeMillis(),
                avatar = "Я",
                mediaKind = "image",
                mediaSource = source,
                fileName = name
            )
        )
    }

    private fun sendGif(source: String, name: String) {
        commitMessage(
            ChatMessage(
                id = UUID.randomUUID().toString(),
                sender = "Вы",
                body = "",
                isOutgoing = true,
                timestamp = System.currentTimeMillis(),
                avatar = "Я",
                mediaKind = "gif",
                mediaSource = source,
                fileName = name
            )
        )
        if (emojiStickerPanel.visibility == View.VISIBLE) showPickerPage(PickerPage.GIF)
    }

    private fun sendFile(source: String, name: String, size: Long, mimeType: String?) {
        commitMessage(
            ChatMessage(
                id = UUID.randomUUID().toString(),
                sender = "Вы",
                body = "",
                isOutgoing = true,
                timestamp = System.currentTimeMillis(),
                avatar = "Я",
                mediaKind = "file",
                mediaSource = source,
                fileName = name,
                fileSizeLabel = formatFileSize(size),
                fileMimeType = mimeType
            )
        )
    }

    private fun stickerEmojiFor(assetPath: String): String =
        when (assetPath.substringAfterLast('/').substringBefore('.').toIntOrNull()) {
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

    private fun formatFileSize(bytes: Long): String = when {
        bytes >= 1024L * 1024L -> "%.1f МБ".format(bytes / (1024f * 1024f))
        bytes >= 1024L -> "%.1f КБ".format(bytes / 1024f)
        bytes > 0L -> "$bytes Б"
        else -> "Файл"
    }

    private fun messagePreview(message: ChatMessage): String = when (message.mediaKind) {
        "sticker" -> "Стикер"
        "gif" -> message.fileName ?: "GIF"
        "image" -> message.fileName ?: "Фото"
        "file" -> message.fileName ?: "Файл"
        "voice" -> "Голосовое сообщение · " + formatTotal(message.durationMs ?: 1000L)
        "video_note" -> "Видеосообщение · " + formatTotal(message.durationMs ?: 1000L)
        else -> message.body.replace('\n', ' ')
    }

    private fun openContentPicker(mimeType: String) {
        val action = if (mimeType.startsWith("image/")) Intent.ACTION_GET_CONTENT else Intent.ACTION_OPEN_DOCUMENT
        val intent = Intent(action).apply {
            type = mimeType
            addCategory(Intent.CATEGORY_OPENABLE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        pendingAttachmentMimeType = mimeType
        try {
            attachmentPicker.launch(intent)
        } catch (_: android.content.ActivityNotFoundException) {
            toast("На устройстве нет приложения для выбора файла")
        }
    }

    private fun loadImageFromSource(source: String?, maxSize: Int): Drawable? = runCatching {
        if (source.isNullOrBlank()) return null
        val decoderSource = when {
            source.startsWith("stickers/") -> ImageDecoder.createSource(assets, source)
            else -> {
                val file = File(source)
                when {
                    file.exists() -> ImageDecoder.createSource(file)
                    source.startsWith("content://") -> ImageDecoder.createSource(contentResolver, Uri.parse(source))
                    else -> return null
                }
            }
        }
        ImageDecoder.decodeDrawable(decoderSource) { decoder, info, _ ->
            val ratio = min(maxSize.toFloat() / info.size.width, maxSize.toFloat() / info.size.height)
            decoder.setTargetSize(
                (info.size.width * ratio).toInt().coerceAtLeast(1),
                (info.size.height * ratio).toInt().coerceAtLeast(1)
            )
        }.also { (it as? AnimatedImageDrawable)?.start() }
    }.getOrNull()

    // ---------------------------------------------------------------------
    // Нижние панели: эмодзи, стикеры, GIF и вложения
    // ---------------------------------------------------------------------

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

    private fun showPickerPage(page: PickerPage) {
        currentPickerPage = page
        pickerSearchInput.setText("")
        val tabs = listOf(
            R.id.pickerEmojiTab to PickerPage.EMOJI,
            R.id.pickerGifTab to PickerPage.GIF,
            R.id.pickerStickersTab to PickerPage.STICKERS
        )
        tabs.forEach { (id, tabPage) ->
            findViewById<TextView>(id).apply {
                val selected = tabPage == page
                setTextColor(getColor(if (selected) R.color.on_contrast else R.color.text_secondary))
                setPigeonFont(if (selected) PigeonWeight.SEMIBOLD else PigeonWeight.MEDIUM)
                background = roundedDrawable(
                    if (selected) getColor(R.color.contrast_surface) else Color.TRANSPARENT, 19f
                )
            }
        }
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

    private fun buildPickerCategories() {
        pickerCategories.removeAllViews()
        val categories = when (currentPickerPage) {
            PickerPage.EMOJI -> listOf("◷" to "all", "☺" to "faces", "🐱" to "animals", "🍎" to "food", "⚽" to "activities", "♡" to "symbols")
            PickerPage.GIF -> listOf("◷" to "recent", "＋" to "add")
            PickerPage.STICKERS -> listOf("◷" to "recent", "🐦" to "Le Fantasque")
        }
        categories.forEach { (label, category) ->
            pickerCategories.addView(TextView(this).apply {
                text = label
                textSize = 21f
                gravity = Gravity.CENTER
                setTextColor(getColor(if (currentEmojiCategory == category) R.color.navigation_active else R.color.text_secondary))
                minWidth = dp(42)
                setOnClickListener {
                    if (currentPickerPage == PickerPage.EMOJI) {
                        currentEmojiCategory = category
                        buildPickerCategories()
                        renderCurrentPickerPage()
                    } else if (currentPickerPage == PickerPage.GIF && category == "add") {
                        openContentPicker("image/gif")
                    } else if (currentPickerPage == PickerPage.STICKERS) {
                        pickerSearchInput.setText("")
                    }
                }
            })
        }
    }

    private fun renderEmojiPicker() {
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
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(6), 0, dp(6), dp(6)) }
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
        pickerContent.addView(ScrollView(this).apply { addView(grid) })
    }

    private fun renderStickerPicker() {
        val query = pickerSearchInput.text.toString().trim()
        val names = (1..9).map { "stickers/$it.gif" }.filter {
            query.isBlank() || it.substringAfterLast('/').contains(query, ignoreCase = true)
        }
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
                    setImageDrawable(loadImageFromSource(name, dp(76)))
                    setPadding(dp(3), dp(3), dp(3), 0)
                }, LinearLayout.LayoutParams(dp(76), dp(72)))
                tile.addView(TextView(this).apply {
                    text = stickerEmojiFor(name)
                    textSize = 12f
                    gravity = Gravity.CENTER
                    setTextColor(getColor(R.color.text_secondary))
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(18)))
                row.addView(tile, LinearLayout.LayoutParams(0, dp(94), 1f))
            }
            grid.addView(row)
        }
        pickerContent.addView(ScrollView(this).apply { addView(grid) })
    }

    private fun renderGifPicker() {
        val query = pickerSearchInput.text.toString().trim()
        val gifs = messages.filter { message ->
            message.mediaKind == "gif" && !message.mediaSource.isNullOrBlank() &&
                (query.isBlank() || (message.fileName ?: "GIF").contains(query, ignoreCase = true))
        }
        if (gifs.isEmpty()) {
            val empty = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(20), dp(28), dp(20), dp(20))
            }
            empty.addView(TextView(this).apply {
                text = "Здесь появятся GIF из ваших сообщений"
                gravity = Gravity.CENTER
                setPigeonFont(PigeonWeight.MEDIUM)
                setTextColor(getColor(R.color.text_secondary))
            })
            empty.addView(Button(this).apply {
                text = "Выбрать GIF"
                isAllCaps = false
                setOnClickListener { openContentPicker("image/gif") }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
                gravity = Gravity.CENTER_HORIZONTAL
            })
            pickerContent.addView(empty)
            return
        }
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), 0, dp(8), dp(6)) }
        gifs.chunked(3).forEach { rowGifs ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowGifs.forEach { message ->
                val image = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    background = roundedDrawable(Color.TRANSPARENT, 12f)
                    clipToOutline = true
                    setImageDrawable(loadImageFromSource(message.mediaSource, dp(94)))
                    contentDescription = message.fileName ?: "GIF"
                    setOnClickListener { message.mediaSource?.let { sendGif(it, message.fileName ?: "GIF") } }
                }
                row.addView(image, LinearLayout.LayoutParams(0, dp(92), 1f).apply {
                    marginEnd = dp(5)
                    bottomMargin = dp(5)
                })
            }
            repeat(3 - rowGifs.size) { row.addView(View(this), LinearLayout.LayoutParams(0, dp(92), 1f)) }
            grid.addView(row)
        }
        pickerContent.addView(ScrollView(this).apply { addView(grid) })
    }

    private fun showStickerPackSheet() {
        val dialog = BottomSheetDialog(this)
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(20))
            background = GradientDrawable().apply {
                cornerRadii = floatArrayOf(
                    dp(28).toFloat(), dp(28).toFloat(), dp(28).toFloat(), dp(28).toFloat(), 0f, 0f, 0f, 0f
                )
                setColor(getColor(R.color.background))
            }
        }
        sheet.addView(View(this).apply {
            background = roundedDrawable(getColor(R.color.outline), 3f)
        }, LinearLayout.LayoutParams(dp(36), dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(10)
        })
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = "Le Fantasque"
            textSize = 20f
            setPigeonFont(PigeonWeight.SEMIBOLD)
            setTextColor(getColor(R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f)
        })
        val close = TextView(this).apply {
            text = "×"
            textSize = 28f
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.text_secondary))
            contentDescription = "Закрыть"
            setOnClickListener { dialog.dismiss() }
        }
        header.addView(close, LinearLayout.LayoutParams(dp(42), dp(42)))
        sheet.addView(header)
        val grid = GridLayout(this).apply { columnCount = 3 }
        (1..9).forEach { index ->
            val assetPath = "stickers/$index.gif"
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
                setImageDrawable(loadImageFromSource(assetPath, dp(94)))
                contentDescription = "Стикер ${stickerEmojiFor(assetPath)}"
            }, LinearLayout.LayoutParams(dp(106), dp(94)))
            tile.addView(TextView(this).apply {
                text = stickerEmojiFor(assetPath)
                gravity = Gravity.CENTER
                textSize = 13f
                setTextColor(getColor(R.color.text_secondary))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(22)))
            grid.addView(tile, GridLayout.LayoutParams().apply {
                width = 0
                height = dp(118)
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            })
        }
        sheet.addView(ScrollView(this).apply { addView(grid) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(382)))
        dialog.setContentView(sheet)
        dialog.show()
    }

    private fun showAttachmentOptions() {
        val dialog = BottomSheetDialog(this)
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(20))
            background = GradientDrawable().apply {
                cornerRadii = floatArrayOf(
                    dp(28).toFloat(), dp(28).toFloat(), dp(28).toFloat(), dp(28).toFloat(), 0f, 0f, 0f, 0f
                )
                setColor(getColor(R.color.background))
            }
        }
        sheet.addView(View(this).apply {
            background = roundedDrawable(getColor(R.color.outline), 3f)
        }, LinearLayout.LayoutParams(dp(36), dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(12)
        })
        sheet.addView(TextView(this).apply {
            text = "Что отправить?"
            textSize = 20f
            setPigeonFont(PigeonWeight.SEMIBOLD)
            setTextColor(getColor(R.color.text_primary))
            setPadding(dp(4), 0, 0, dp(12))
        })
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun actionButton(label: String, iconRes: Int, onClick: () -> Unit): MaterialButton =
            MaterialButton(this).apply {
                text = label
                isAllCaps = false
                setPigeonFont(PigeonWeight.SEMIBOLD)
                textSize = 14f
                setTextColor(getColor(R.color.text_primary))
                icon = ContextCompat.getDrawable(this@ChatConversationActivity, iconRes)
                iconTint = ColorStateList.valueOf(getColor(R.color.text_primary))
                iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
                iconSize = dp(20)
                cornerRadius = dp(22)
                backgroundTintList = ColorStateList.valueOf(getColor(R.color.input_surface))
                insetTop = 0
                insetBottom = 0
                setOnClickListener { onClick() }
            }
        actions.addView(actionButton("Галерея", R.drawable.ic_action_camera) {
            dialog.dismiss()
            openContentPicker("image/*")
        }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(6) })
        actions.addView(actionButton("Файл", R.drawable.ic_action_attach) {
            dialog.dismiss()
            openContentPicker("*/*")
        }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6) })
        sheet.addView(actions)

        val recentMedia = messages.filter {
            it.mediaKind in setOf("image", "gif", "file") && !it.mediaSource.isNullOrBlank()
        }.takeLast(10).reversed()
        if (recentMedia.isNotEmpty()) {
            sheet.addView(TextView(this).apply {
                text = "Недавние"
                textSize = 12f
                setPigeonFont(PigeonWeight.SEMIBOLD)
                setTextColor(getColor(R.color.text_hint))
                setPadding(dp(4), dp(16), 0, dp(8))
            })
            val recentRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            recentMedia.forEach { message ->
                val source = message.mediaSource ?: return@forEach
                val tile = if (message.mediaKind == "file") {
                    TextView(this).apply {
                        text = "▤\n" + (message.fileName ?: "Файл").take(10)
                        gravity = Gravity.CENTER
                        maxLines = 2
                        setPigeonFont(PigeonWeight.MEDIUM)
                        textSize = 11f
                        setTextColor(getColor(R.color.text_primary))
                        background = roundedDrawable(getColor(R.color.input_surface), 14f)
                    }
                } else {
                    ImageView(this).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        background = roundedDrawable(Color.TRANSPARENT, 14f)
                        clipToOutline = true
                        setImageDrawable(loadImageFromSource(source, dp(96)))
                    }
                }
                tile.setOnClickListener {
                    dialog.dismiss()
                    when (message.mediaKind) {
                        "gif" -> sendGif(source, message.fileName ?: "GIF")
                        "image" -> sendImage(source, message.fileName ?: "Фото")
                        else -> sendFile(source, message.fileName ?: "Файл", 0L, message.fileMimeType)
                    }
                }
                recentRow.addView(tile, LinearLayout.LayoutParams(dp(76), dp(76)).apply {
                    marginEnd = dp(7)
                })
            }
            sheet.addView(HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                addView(recentRow)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(82)))
        }
        dialog.setContentView(sheet)
        dialog.show()
    }

    // ---------------------------------------------------------------------
    // Голосовые сообщения: запись, дорожка и воспроизведение
    // ---------------------------------------------------------------------

    private fun configureVoiceControls() {
        findViewById<TextView>(R.id.voiceRecordingCancel).setOnClickListener { cancelRecording() }
        findViewById<TextView>(R.id.videoNoteCancel).setOnClickListener { cancelRecording() }
        voiceRecordingLock.setOnClickListener { toggleRecordingLock() }
        videoNoteRecordingLock.setOnClickListener { toggleRecordingLock() }
        voiceRecordingSend.setOnClickListener { finishRecording() }
        videoNoteRecordingSend.setOnClickListener { finishRecording() }

        voiceButton.setOnClickListener { toggleRecordingMode() }
        voiceButton.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    holdTriggered = false
                    if (ContextCompat.checkSelfPermission(
                            this, Manifest.permission.RECORD_AUDIO
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                        return@setOnTouchListener true
                    }
                    pendingHold = Runnable {
                        pendingHold = null
                        holdTriggered = true
                        startRecording()
                    }.also { recordingHandler.postDelayed(it, 280L) }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (isRecording && !recordingLocked && event.rawY < initialTouchY - dp(84)) {
                        toggleRecordingLock()
                    }
                    if (isRecording && !recordingLocked && event.rawX < initialTouchX - dp(96)) {
                        cancelRecording()
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    pendingHold?.let(recordingHandler::removeCallbacks)
                    pendingHold = null
                    if (!holdTriggered) {
                        voiceButton.performClick()
                    } else if (isRecording && !recordingLocked) {
                        finishRecording()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    pendingHold?.let(recordingHandler::removeCallbacks)
                    pendingHold = null
                    if (isRecording && !recordingLocked) cancelRecording()
                    true
                }
                else -> true
            }
        }
    }

    private fun toggleRecordingMode() {
        if (isRecording) return
        videoNoteMode = !videoNoteMode
        voiceButton.setIconResource(if (videoNoteMode) R.drawable.ic_action_camera else R.drawable.ic_action_mic)
        voiceButton.contentDescription = if (videoNoteMode) {
            "Удерживайте для записи видеосообщения"
        } else {
            "Удерживайте для записи голосового сообщения"
        }
        toast(if (videoNoteMode) "Режим видеосообщения" else "Режим голосового сообщения")
    }

    private fun startRecording() {
        if (isRecording) return
        recordingIsVideo = videoNoteMode
        recordingStartedAt = SystemClock.elapsedRealtime()
        recordingLocked = false
        recordingAmplitudes.clear()
        recordingFile = null
        if (!recordingIsVideo) {
            val file = ChatStore.newAttachmentFile(chatId, "m4a")
            var created: MediaRecorder? = null
            try {
                @Suppress("DEPRECATION")
                val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(this) else MediaRecorder()
                created = mediaRecorder
                mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                mediaRecorder.setAudioEncodingBitRate(96000)
                mediaRecorder.setAudioSamplingRate(44100)
                mediaRecorder.setOutputFile(file.absolutePath)
                mediaRecorder.prepare()
                mediaRecorder.start()
                recorder = mediaRecorder
                recordingFile = file
            } catch (_: Exception) {
                runCatching { created?.release() }
                recorder = null
                file.delete()
                toast("Не удалось начать запись")
                return
            }
        }
        isRecording = true
        voiceRecordingSend.visibility = View.GONE
        videoNoteRecordingSend.visibility = View.GONE
        voiceRecordingLock.text = "🔒"
        videoNoteRecordingLock.text = "🔒"
        voiceRecordingBar.visibility = if (recordingIsVideo) View.GONE else View.VISIBLE
        videoNoteRecordingOverlay.visibility = if (recordingIsVideo) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.videoNotePreview).text = chatAvatar
        voiceButton.setIconResource(R.drawable.ic_action_stop)
        voiceRecordingTimer.text = "00:00"
        videoNoteRecordingTimer.text = "00:00"
        voiceRecordingWave.setWaveform(VoiceWaveforms.stylized(0L, recordingStartedAt), 0f)
        recordingHandler.removeCallbacks(recordingTimerTick)
        recordingTimerTick.run()
    }

    private val recordingTimerTick = object : Runnable {
        override fun run() {
            if (!isRecording) return
            val elapsed = (SystemClock.elapsedRealtime() - recordingStartedAt).coerceAtLeast(0L)
            if (recordingIsVideo && elapsed >= 60_000L) {
                finishRecording()
                return
            }
            val label = formatClock(elapsed)
            voiceRecordingTimer.text = label
            videoNoteRecordingTimer.text = label
            if (!recordingIsVideo) {
                val amplitude = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                recordingAmplitudes.add(amplitude)
                voiceRecordingWave.setWaveform(
                    VoiceWaveforms.fromAmplitudes(recordingAmplitudes, elapsed, recordingStartedAt)
                )
            }
            recordingHandler.removeCallbacks(this)
            recordingHandler.postDelayed(this, 80L)
        }
    }

    private fun toggleRecordingLock() {
        if (!isRecording) return
        recordingLocked = !recordingLocked
        voiceRecordingLock.text = if (recordingLocked) "🔓" else "🔒"
        videoNoteRecordingLock.text = if (recordingLocked) "🔓" else "🔒"
        voiceRecordingSend.visibility = if (recordingLocked && !recordingIsVideo) View.VISIBLE else View.GONE
        videoNoteRecordingSend.visibility = if (recordingLocked && recordingIsVideo) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.voiceRecordingHint).text =
            if (recordingLocked) "Запись продолжается · нажмите ➤, чтобы отправить"
            else "Удерживайте, чтобы записать · отпустите — отправить"
    }

    private fun finishRecording() {
        if (!isRecording) return
        val elapsed = (SystemClock.elapsedRealtime() - recordingStartedAt).coerceAtLeast(0L)
        val isVideo = recordingIsVideo
        val file = recordingFile
        val activeRecorder = recorder
        recorder = null
        val amplitudes = recordingAmplitudes.toList()

        if (!isVideo) {
            val stopped = runCatching { activeRecorder?.stop() }.isSuccess
            runCatching { activeRecorder?.release() }
            if (activeRecorder == null || !stopped || file == null || !file.exists() || elapsed < 600L) {
                file?.delete()
                resetRecordingUi()
                toast("Удерживайте кнопку чуть дольше, чтобы записать")
                return
            }
        }

        resetRecordingUi()
        if (isVideo) {
            commitMessage(
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    sender = "Вы",
                    body = "",
                    isOutgoing = true,
                    timestamp = System.currentTimeMillis(),
                    avatar = "Я",
                    mediaKind = "video_note",
                    durationMs = elapsed.coerceAtLeast(1L),
                    waveform = VoiceWaveforms.stylized(elapsed, recordingStartedAt)
                )
            )
        } else {
            val savedFile = file ?: return
            commitMessage(
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    sender = "Вы",
                    body = "",
                    isOutgoing = true,
                    timestamp = System.currentTimeMillis(),
                    avatar = "Я",
                    mediaKind = "voice",
                    mediaSource = savedFile.absolutePath,
                    durationMs = elapsed.coerceAtLeast(1L),
                    waveform = VoiceWaveforms.fromAmplitudes(amplitudes, elapsed, recordingStartedAt)
                )
            )
        }
    }

    private fun cancelRecording() {
        if (!isRecording) return
        runCatching { if (!recordingIsVideo) recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        recordingFile?.delete()
        recordingFile = null
        resetRecordingUi()
        toast("Запись удалена")
    }

    private fun resetRecordingUi() {
        isRecording = false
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
        findViewById<TextView>(R.id.voiceRecordingHint).text = "Удерживайте, чтобы записать · отпустите — отправить"
        voiceRecordingWave.setWaveform(VoiceWaveforms.stylized(0L, 1L), 0f)
        recordingFile = null
        voiceButton.setIconResource(if (videoNoteMode) R.drawable.ic_action_camera else R.drawable.ic_action_mic)
    }

    private fun toggleVoicePlayback(message: ChatMessage) {
        val source = message.mediaSource
        if (source.isNullOrBlank() || !File(source).exists()) {
            toast("Аудиофайл недоступен")
            return
        }
        if (activeVoiceId == message.id && audioPlayer != null) {
            val player = audioPlayer!!
            if (player.isPlaying) {
                player.pause()
                voicePositionMs = player.currentPosition.toLong()
                recordingHandler.removeCallbacks(voiceTicker)
            } else {
                player.start()
                startVoiceTicker()
            }
            updateVoiceBinding(message.id)
            return
        }
        releaseVoicePlayer()
        runCatching {
            val player = MediaPlayer()
            player.setDataSource(source)
            player.prepare()
            player.setOnCompletionListener { onVoiceCompleted() }
            player.start()
            audioPlayer = player
            activeVoiceId = message.id
            voicePositionMs = 0
            startVoiceTicker()
            updateVoiceBinding(message.id)
        }.onFailure {
            releaseVoicePlayer()
            toast("Не удалось воспроизвести запись")
        }
    }

    private val voiceTicker = object : Runnable {
        override fun run() {
            val id = activeVoiceId ?: return
            val player = audioPlayer ?: return
            if (!player.isPlaying) return
                voicePositionMs = player.currentPosition.toLong()
            updateVoiceBinding(id)
            recordingHandler.removeCallbacks(this)
            recordingHandler.postDelayed(this, 60L)
        }
    }

    private fun startVoiceTicker() {
        recordingHandler.removeCallbacks(voiceTicker)
        recordingHandler.post(voiceTicker)
    }

    private fun updateVoiceBinding(messageId: String) {
        val binding = voiceViews[messageId] ?: return
        val isCurrent = activeVoiceId == messageId && audioPlayer != null
        val isPlaying = isCurrent && audioPlayer?.isPlaying == true
        val total = binding.totalMs.coerceAtLeast(1L)
        val position = if (isCurrent) voicePositionMs.coerceIn(0L, total) else 0L
        binding.button.setImageResource(if (isPlaying) R.drawable.ic_pause_24 else R.drawable.ic_play_24)
        binding.button.contentDescription = if (isPlaying) "Пауза" else "Воспроизвести голосовое сообщение"
        binding.wave.setProgress(position.toFloat() / total)
        binding.current.text = formatClock(position)
    }

    private fun onVoiceCompleted() {
        val completedId = activeVoiceId
        recordingHandler.removeCallbacks(voiceTicker)
        runCatching { audioPlayer?.release() }
        audioPlayer = null
        activeVoiceId = null
        voicePositionMs = 0
        if (completedId != null) {
            voiceViews[completedId]?.let { binding ->
                binding.wave.setProgress(0f)
                binding.current.text = formatClock(0L)
                binding.button.setImageResource(R.drawable.ic_play_24)
                binding.button.contentDescription = "Воспроизвести голосовое сообщение"
            }
        }
    }

    private fun pauseVoicePlayback() {
        val player = audioPlayer ?: return
        if (player.isPlaying) {
            player.pause()
            voicePositionMs = player.currentPosition.toLong()
        }
        recordingHandler.removeCallbacks(voiceTicker)
        activeVoiceId?.let { updateVoiceBinding(it) }
    }

    private fun releaseVoicePlayer() {
        recordingHandler.removeCallbacks(voiceTicker)
        runCatching { audioPlayer?.stop() }
        runCatching { audioPlayer?.release() }
        audioPlayer = null
        activeVoiceId = null
        voicePositionMs = 0
    }

    // ---------------------------------------------------------------------
    // Меню, профиль и сервисные функции
    // ---------------------------------------------------------------------

    private fun showChatMenu(anchor: View) {
        val chat = ChatStore.getChat(chatId)
        PopupMenu(this, anchor).apply {
            menu.add(if (chat?.muted == true) "Включить уведомления" else "Выключить уведомления").setOnMenuItemClickListener {
                ChatStore.toggleMuted(chatId)
                toast(if (ChatStore.getChat(chatId)?.muted == true) "Уведомления выключены" else "Уведомления включены")
                true
            }
            menu.add("Поиск").setOnMenuItemClickListener {
                val queryInput = EditText(this@ChatConversationActivity).apply {
                    hint = "Текст сообщения"
                    setPigeonFont(PigeonWeight.REGULAR)
                    background = roundedDrawable(getColor(R.color.input_surface), 14f)
                    backgroundTintList = null
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                }
                AlertDialog.Builder(this@ChatConversationActivity)
                    .setTitle("Поиск в чате")
                    .setView(queryInput)
                    .setPositiveButton("Найти") { _, _ ->
                        val query = queryInput.text.toString().trim()
                        val found = messages.count {
                            it.body.contains(query, ignoreCase = true) ||
                                (it.fileName?.contains(query, ignoreCase = true) == true)
                        }
                        toast(if (query.isEmpty()) "Введите запрос" else "Найдено сообщений: $found")
                    }
                    .setNegativeButton("Отмена", null)
                    .show()
                true
            }
            menu.add("Очистить историю").setOnMenuItemClickListener {
                AlertDialog.Builder(this@ChatConversationActivity)
                    .setTitle("Очистить историю?")
                    .setMessage("Сообщения и голосовые этого чата будут удалены с устройства.")
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Очистить") { _, _ ->
                        releaseVoicePlayer()
                        ChatStore.clearHistory(chatId)
                        currentPinnedIndex = 0
                        renderMessages()
                        toast("История очищена")
                    }
                    .show()
                true
            }
            menu.add("Удалить чат").setOnMenuItemClickListener {
                AlertDialog.Builder(this@ChatConversationActivity)
                    .setMessage("Удалить чат «$chatTitle» из списка? История также будет удалена.")
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Удалить") { _, _ ->
                        releaseVoicePlayer()
                        ChatStore.deleteChat(chatId)
                        finish()
                    }
                    .show()
                true
            }
            show()
        }
    }

    private fun showChatProfile() {
        if (chatType == ChatType.GROUP) {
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

    private fun dayKey(timestamp: Long): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
        return cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
    }

    private fun dayLabel(timestamp: Long): String {
        val now = Calendar.getInstance()
        val date = Calendar.getInstance().apply { timeInMillis = timestamp }
        val startOfToday = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val startOfDate = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val dayMs = 24 * 60 * 60 * 1000L
        return when {
            startOfDate >= startOfToday -> "Сегодня"
            startOfDate == startOfToday - dayMs -> "Вчера"
            date.get(Calendar.YEAR) == now.get(Calendar.YEAR) ->
                SimpleDateFormat("d MMMM", Locale.forLanguageTag("ru")).format(Date(timestamp))
            else -> SimpleDateFormat("d MMMM yyyy", Locale.forLanguageTag("ru")).format(Date(timestamp))
        }
    }

    private fun clockTime(timestamp: Long): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))

    private fun formatClock(durationMs: Long): String {
        val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000L).toInt()
        return "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)
    }

    private fun formatTotal(durationMs: Long): String {
        val totalSeconds = ((durationMs.coerceAtLeast(0L) + 999L) / 1000L).toInt().coerceAtLeast(1)
        return "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)
    }

    private fun initials(name: String): String =
        name.split(" ").filter { it.isNotBlank() }.take(2)
            .mapNotNull { it.firstOrNull()?.uppercaseChar()?.toString() }
            .joinToString("").ifEmpty { "?" }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    companion object {
        const val EXTRA_CHAT_ID = "chat_id"
        const val EXTRA_TITLE = "chat_title"
        const val EXTRA_TYPE = "chat_type"
        const val EXTRA_AVATAR = "chat_avatar"
    }
}
