package com.kottvse.suspiciouspigeon.chats

import androidx.activity.viewModels
import com.kottvse.suspiciouspigeon.wall.ArticleStart
import com.kottvse.suspiciouspigeon.wall.WallThread
import com.kottvse.suspiciouspigeon.wall.WallThreadDraft
import com.kottvse.suspiciouspigeon.wall.WallThreadEditor
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.lifecycleScope
import androidx.activity.addCallback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Bundle

import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.widget.NestedScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.activity.enableEdgeToEdge
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets
import com.kottvse.suspiciouspigeon.ui.FullscreenTextEditor
import com.kottvse.suspiciouspigeon.ui.StyledActionSheet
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
import com.google.android.material.bottomsheet.BottomSheetDialog

// Кликабельный локальный прототип личного чата и беседы.
class ChatConversationActivity : AppCompatActivity() {
    private val articleDraft by viewModels<WallThreadDraft>()
    private lateinit var articleEditor: WallThreadEditor
    private lateinit var messageList: LinearLayout
    private lateinit var messageInput: EditText
    private lateinit var conversationScroll: NestedScrollView
    private val media = ChatComposerMedia(this, { isBlocked }, ::sendSticker, ::sendRecordedNote)
    private lateinit var replyPreview: View
    private var replyingToMessage: DemoMessage? = null
    private val messages = mutableListOf<DemoMessage>()
    private var muted = false
    private val storage by lazy { LocalChats(this) }
    private val chatId by lazy {
        if (isSupport) LocalChats.SUPPORT_ID else intent.getStringExtra(EXTRA_CHAT_ID)
            ?: LocalChats.defaultId(chatType, chatTitle)
    }
    private var lastSavedState: String? = null
    private var historyReadable = true
    private var restoredDraft = ""
    private var restoredReply: DemoMessage? = null
    private val discardAttachments = mutableSetOf<String>()
    private val isSupport by lazy { intent.getBooleanExtra(EXTRA_SUPPORT, false) }
    private var chatTitle = "Мария Лебедева"
    private var chatType = "Личные"
    private var chatAvatar = "МЛ"
    // Список сохраняет порядок закрепления; верхняя плашка циклически его просматривает.
    private val pinnedMessages = mutableListOf<DemoMessage>()
    private var currentPinnedIndex = 0
    private var importingAttachments = false
    private var pendingAttachments = emptyList<Uri>()
    private val attachmentPicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val distinct = uris.distinct()
        pendingAttachments = distinct.take(10)
        if (distinct.size > pendingAttachments.size) toast("Можно отправить до 10 файлов за раз")
        if (pendingAttachments.isNotEmpty()) confirmAttachments()
    }

    private fun confirmAttachments() {
        val picked = pendingAttachments
        val names = picked.map { uri ->
            runCatching { contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }
                .getOrNull() ?: "Вложение"
        }
        AlertDialog.Builder(this).setTitle("Отправить файлы (${picked.size})?")
            .setMessage(names.joinToString("\n").take(800))
            .setNegativeButton("Отмена") { _, _ -> pendingAttachments = emptyList() }
            .setPositiveButton("Отправить") { _, _ ->
                pendingAttachments = emptyList()
                importAttachments(picked)
            }
            .setOnCancelListener { pendingAttachments = emptyList() }.show()
    }

    private fun importAttachments(uris: List<Uri>) {
        if (importingAttachments || isBlocked) return
        importingAttachments = true
        toast("Копирование вложений…")
        lifecycleScope.launch {
            val completed = mutableListOf<LocalChats.Attachment>()
            val imported = try {
                withContext(Dispatchers.IO) {
                    uris.map { uri ->
                        ensureActive()
                        runCatching { storage.copyAttachment(chatId, uri).also(completed::add) }
                    }
                }
            } catch (cancelled: CancellationException) {
                completed.forEach { storage.deleteAttachment(chatId, it.key) }
                throw cancelled
            }
            importingAttachments = false
            val files = imported.mapNotNull { it.getOrNull() }
            if (isBlocked || isFinishing) {
                files.forEach { storage.deleteAttachment(chatId, it.key) }
                return@launch
            }
            files.forEach { file ->
                val kind = when {
                    file.mime == "image/gif" -> "gif"
                    file.mime.startsWith("image/") -> "image"
                    else -> "file"
                }
                messages.add(DemoMessage("Вы", "", true, currentMessageTime(), replyTo = replyingToMessage,
                    mediaKind = kind, mediaUri = storage.attachmentUri(chatId, file.key, file.name),
                    fileName = file.name, fileMimeType = file.mime, attachment = file.key,
                    fileSizeLabel = android.text.format.Formatter.formatShortFileSize(this@ChatConversationActivity, file.size)))
            }
            if (files.isNotEmpty()) {
                clearReplyPreview()
                persistHistory()
                renderMessages()
            }
            if (files.size < uris.size) {
                val tooLarge = imported.any { it.exceptionOrNull() is LocalChats.AttachmentTooLarge }
                toast(if (tooLarge) "Часть файлов не добавлена. Лимит — 50 МБ на файл"
                    else "Часть файлов не удалось прочитать")
            }
        }
    }

    private fun openAttachment(message: DemoMessage, share: Boolean = false) {
        val uri = message.mediaUri ?: return toast("Файл недоступен")
        val fileIntent = Intent(if (share) Intent.ACTION_SEND else Intent.ACTION_VIEW).apply {
            val mime = message.fileMimeType ?: "application/octet-stream"
            if (share) {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
            } else setDataAndType(uri, mime)
            clipData = android.content.ClipData.newRawUri("Вложение", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(Intent.createChooser(fileIntent, if (share) "Поделиться файлом" else "Открыть файл"))
        } catch (_: android.content.ActivityNotFoundException) {
            toast("Нет приложения для открытия файла")
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putStringArrayList("pendingAttachments", ArrayList(pendingAttachments.map(Uri::toString)))
        outState.putBoolean("videoNoteMode", media.videoNoteMode)
        super.onSaveInstanceState(outState)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_chat_conversation)
        // Insets держат верхний контент ниже выреза камеры и системной строки состояния.
        findViewById<android.view.View>(R.id.chatConversationRoot).applySystemAndImeInsets()

        media.videoNoteMode = savedInstanceState?.getBoolean("videoNoteMode") ?: false
        chatTitle = if (isSupport) getString(R.string.menu_support_name)
            else intent.getStringExtra(EXTRA_TITLE) ?: chatTitle
        chatType = intent.getStringExtra(EXTRA_TYPE) ?: chatType
        chatAvatar = intent.getStringExtra(EXTRA_AVATAR) ?: chatAvatar
        articleEditor = WallThreadEditor(this, articleDraft, historyId = chatId,
            sendMessage = true, saveToHistory = ::saveArticle)
        loadHistory()
        if (isSupport) findViewById<View>(R.id.conversationCall).visibility = View.GONE

        findViewById<TextView>(R.id.conversationTitle).text = chatTitle
        findViewById<View>(R.id.unblockChat).setOnClickListener {
            confirmBlockChange(chatTitle) { updateBlockedState() }
        }
        findViewById<TextView>(R.id.conversationAvatar).text = chatAvatar
        messageList = findViewById(R.id.messageList)
        messageInput = findViewById(R.id.messageInput)
        conversationScroll = findViewById(R.id.conversationScroll)
        replyPreview = findViewById(R.id.replyPreview)
        media.bindMessageRow(findViewById(R.id.chatConversationRoot), messageInput, ::sendMessage, ::showAttachmentOptions)
        onBackPressedDispatcher.addCallback(this) {
            if (!media.handleBack()) finish()
        }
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

        pendingAttachments = savedInstanceState?.getStringArrayList("pendingAttachments")
            .orEmpty().map(Uri::parse)
        if (pendingAttachments.isNotEmpty()) confirmAttachments()
        messageInput.setText(media.formatCustomEmojiText(restoredDraft, dp(28)))
        messageInput.setSelection(messageInput.length())
        restoredReply?.let { showReplyPreview(it, focus = false) }
        articleEditor.restore()
    }

    override fun onResume() {
        super.onResume()
        muted = storage.entry(chatId)?.optBoolean("muted") ?: false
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
            media.hidePicker()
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
            val body = correctedSupportText(item.getString("body"), mine)
            messages.add(DemoMessage(if (mine) "Вы" else chatTitle, body, mine,
                item.getString("time"), if (mine) "Я" else chatAvatar))
        }
    }

    private fun loadHistory() {
        val existing = try {
            storage.load(chatId)
        } catch (_: Exception) {
            historyReadable = false
            toast("Не удалось прочитать локальную историю")
            null
        }
        if (existing == null) {
            if (isSupport) loadSupportChat() else if (
                !intent.getBooleanExtra(EXTRA_EMPTY_CHAT, false) &&
                storage.entry(chatId)?.optBoolean("removed") != true
            ) loadDemoChat()
        } else {
            val rows = existing.optJSONArray("messages").objects()
            messages.addAll(rows.map { row -> readMessage(row) })
            val byId = messages.associateBy { it.id }
            rows.zip(messages).forEach { (row, message) ->
                message.replyTo = byId[row.optString("reply")]
            }
            pinnedMessages.addAll(existing.optJSONArray("pinned").strings().mapNotNull(byId::get))
            currentPinnedIndex = pinnedMessages.lastIndex
            restoredDraft = existing.optString("draft")
            restoredReply = byId[existing.optString("draftReply")]
            lastSavedState = existing.toString()
        }
        if (isSupport && storage.entry(chatId)?.optBoolean("removed") == true) {
            storage.updateEntry(chatId) { put("removed", false) }
        }
        if (!isSupport) storage.updateEntry(chatId) {
            put("title", chatTitle)
            put("type", chatType)
            put("avatar", chatAvatar)
            put("removed", false)
            put("unread", 0)
        }
    }

    private fun correctedSupportText(value: String, outgoing: Boolean): String =
        if (isSupport && !outgoing) value.replace("Дух машгины", getString(R.string.menu_support_name))
        else value

    private fun readMessage(row: JSONObject): DemoMessage {
        val fileKey = row.optionalString("attachment")
        val fileName = row.optionalString("fileName")
        val reactions = linkedMapOf<String, Int>()
        row.optJSONObject("reactions")?.let { values ->
            for (key in values.keys()) reactions[key] = values.getInt(key)
        }
        val outgoing = row.optBoolean("outgoing")
        return DemoMessage(
            sender = correctedSupportText(row.optString("sender"), outgoing),
            body = correctedSupportText(row.optString("body"), outgoing),
            isOutgoing = outgoing, time = row.optString("time"),
            avatar = row.optString("avatar"), reactions = reactions,
            myReaction = row.optionalString("myReaction"), mediaKind = row.optionalString("mediaKind"),
            mediaSource = row.optionalString("source"),
            mediaUri = fileKey?.let { storage.attachmentUri(chatId, it, fileName) },
            stickerEmoji = row.optionalString("emoji"), fileName = fileName,
            fileSizeLabel = row.optString("fileSize", "Файл"), fileMimeType = row.optionalString("mime"),
            durationSeconds = row.optDouble("duration").takeIf(Double::isFinite)?.toFloat(),
            id = row.getString("id"), attachment = fileKey,
            article = row.optJSONObject("article")?.let { articleDraft.store.decode(it) }
        )
    }

    private fun persistHistory(): Boolean {
        if (!historyReadable) return false
        val currentIds = messages.mapTo(mutableSetOf()) { it.id }
        val state = JSONObject()
            .put("draft", messageInput.text.toString())
            .put("draftReply", (replyingToMessage ?: restoredReply)?.id)
            .put("pinned", JSONArray(pinnedMessages.map { it.id }))
            .put("messages", JSONArray(messages.map { message ->
                JSONObject().put("id", message.id).put("sender", message.sender)
                    .put("body", message.body).put("outgoing", message.isOutgoing)
                    .put("time", message.time).put("avatar", message.avatar)
                    .put("reply", message.replyTo?.id?.takeIf(currentIds::contains))
                    .put("reactions", JSONObject(message.reactions)).put("myReaction", message.myReaction)
                    .put("mediaKind", message.mediaKind).put("source", message.mediaSource)
                    .put("attachment", message.attachment).put("emoji", message.stickerEmoji)
                    .put("fileName", message.fileName).put("fileSize", message.fileSizeLabel).put("mime", message.fileMimeType)
                    .put("duration", message.durationSeconds?.toDouble())
                    .put("article", message.article?.let(articleDraft.store::encode))
            }))
        val serialized = state.toString()
        if (serialized == lastSavedState) return true
        try {
            storage.save(chatId, state)
            lastSavedState = serialized
            discardAttachments.forEach { storage.deleteAttachment(chatId, it) }
            discardAttachments.clear()
        } catch (_: java.io.IOException) {
            toast("Не удалось сохранить историю")
            return false
        }
        if (!isSupport) {
            val latest = messages.lastOrNull()
            storage.updateEntry(chatId) {
                if (latest?.isOutgoing == true && latest.id != optString("latestMessage")) {
                    put("lastActivity", System.currentTimeMillis())
                }
                put("latestMessage", latest?.id)
                put("preview", latest?.let { messagePreview(it).take(160) } ?: "Сообщений пока нет")
                put("time", latest?.time?.substringAfterLast(", ") ?: "")
                put("draft", messageInput.text.isNotBlank())
            }
        }
        if (isSupport) getSharedPreferences("support_demo", MODE_PRIVATE).edit().remove("chat").apply()
        return true
    }

    override fun onDestroy() {
        articleEditor.onDestroy()
        super.onDestroy()
    }

    override fun onStop() {
        articleEditor.onStop()
        media.stop()
        if (::messageInput.isInitialized && storage.entry(chatId)?.optBoolean("removed") != true) persistHistory()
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
                    val demoMessage = template.copy(time = time, id = UUID.randomUUID().toString(),
                        reactions = linkedMapOf())
                    // В длинной тестовой истории часть реплик связана с исходными сообщениями.
                    if (index % 7 == 3 && isNotEmpty()) demoMessage.replyTo = last()
                    add(demoMessage)
                }
            }
        }
    }

    // Отображаем тестовую переписку пузырями, различая отправителя выравниванием.
    private fun renderMessages(preserveScrollY: Int? = null) {
        articleEditor.content.stop()
        media.stopPlayback()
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
                strokeWidth = 0
                setCardBackgroundColor(when {
                    roundMedia -> android.graphics.Color.TRANSPARENT
                    message.isOutgoing -> getColor(R.color.message_outgoing)
                    else -> getColor(R.color.block)
                })
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginStart = dp(if (message.isOutgoing) 28 else 4)
                    marginEnd = dp(if (message.isOutgoing) 4 else 28)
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
                    setTextColor(getColor(R.color.post_action_active))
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
                        setTextColor(getColor(R.color.post_action_active))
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
                "article" -> {
                    val article = message.article
                    if (article == null) {
                        content.addView(TextView(this).apply { text = message.body })
                    } else {
                        articleEditor.content.addTo(content, article) { index, part ->
                            val current = message.article ?: return@addTo
                            message.article = current.copy(blocks = current.blocks.toMutableList().apply { set(index, part) })
                            persistHistory()
                        }
                    }
                }
                "sticker", "gif", "image" -> {
                    val mediaView = ImageView(this).apply {
                        scaleType = if (message.mediaKind == "sticker") ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP
                        adjustViewBounds = true
                        val bound = if (message.mediaKind == "sticker") dp(180) else dp(240)
                        val drawable = if (message.mediaKind == "sticker") {
                            message.mediaSource?.let { media.loadStickerDrawable(it, bound) }
                        } else message.mediaUri?.let { loadGifDrawable(it, bound) }
                        setImageDrawable(drawable)
                        contentDescription = messagePreview(message)
                        if (message.mediaKind != "sticker") {
                            if (drawable == null) setImageResource(R.drawable.ic_action_attach)
                            setOnClickListener { openAttachment(message) }
                            setOnLongClickListener { showMessageActions(this, message); true }
                        }
                    }
                    val height = if (message.mediaKind == "sticker") 180 else 190
                    content.addView(mediaView, LinearLayout.LayoutParams(dp(220), dp(height)))
                }
                "voice" -> content.addView(media.createVoiceNoteView(message.mediaUri, message.durationSeconds ?: 1f) { showMessageActions(it, message) }, LinearLayout.LayoutParams(dp(245), -2))
                "video_note" -> content.addView(media.createVideoNoteView(message.mediaUri, message.durationSeconds ?: 1f) { showMessageActions(it, message) }, LinearLayout.LayoutParams(dp(164), dp(164)))
                "file" -> content.addView(TextView(this).apply {
                    text = "▤  " + (message.fileName ?: "Файл") + "\n" + message.fileSizeLabel
                    maxWidth = dp(245)
                    setOnClickListener { openAttachment(message) }
                    setOnLongClickListener { showMessageActions(this, message); true }
                    textSize = 15f
                    setTextColor(getColor(R.color.text_primary))
                    setPadding(dp(10), dp(12), dp(10), dp(12))
                    background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = dp(12).toFloat()
                        setColor(getColor(R.color.surface_secondary))
                    }
                })
                else -> content.addView(TextView(this).apply {
                    text = media.formatCustomEmojiText(message.body, dp(30))
                    textSize = 16f
                    setTextColor(getColor(R.color.text_primary))
                })
            }
            content.addView(TextView(this).apply {
                text = message.time
                textSize = 11f
                fontFeatureSettings = "tnum"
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
                persistHistory()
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
        if (message.attachment != null) {
            action("Открыть файл", "▤") { dialog.dismiss(); openAttachment(message) }
            action("Поделиться файлом", "➦") { dialog.dismiss(); openAttachment(message, share = true) }
        }
        action("Ответить", "↶") {
            dialog.dismiss()
            setReplyPreview(message)
        }
        action("Скопировать", "▢") {
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
            val text = if (message.mediaKind == null) message.body else messagePreview(message)
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Сообщение", text))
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
                media.openStickerPack(message.mediaSource.orEmpty())
            }
        }
        action(if (pinnedMessages.any { it === message }) "Открепить" else "Закрепить", "📌") {
            val isPinned = pinnedMessages.any { it === message }
            if (isPinned) removePinnedMessage(message) else {
                pinnedMessages.add(message)
                currentPinnedIndex = pinnedMessages.lastIndex
            }
            updatePinnedMessage()
            persistHistory()
            dialog.dismiss()
            toast(if (isPinned) "Закрепление снято" else "Сообщение закреплено")
        }
        if (message.isOutgoing && message.article != null) {
            action("Изменить статью", "✎") {
                dialog.dismiss()
                openArticle(thread = message.article)
            }
        }
        if (message.isOutgoing && message.mediaKind == null) {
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
                        val updated = input.text.toString().trim()
                        if (updated.isNotBlank()) {
                            message.body = updated
                            persistHistory()
                            renderMessages(conversationScroll.scrollY)
                        }
                    }.show()
            }
        }
        if (message.isOutgoing) {
            action("Удалить", "⌫") {
                dialog.dismiss()
                messages.remove(message)
                removePinnedMessage(message)
                messages.filter { it.replyTo === message }.forEach { it.replyTo = null }
                if (replyingToMessage === message) clearReplyPreview()
                message.article?.mediaKeys?.let(discardAttachments::addAll)
                message.attachment?.takeIf { key -> messages.none { it.attachment == key } }
                    ?.let(discardAttachments::add)
                persistHistory()
                renderMessages(conversationScroll.scrollY)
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
            text = media.stickerPackTitle(selected.mediaSource ?: "")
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
        media.packAssets(media.stickerPackFor(selected.mediaSource ?: "")).forEach { assetPath ->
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
                setImageDrawable(media.loadStickerDrawable(assetPath, dp(92)))
                contentDescription = "Стикер " + media.stickerEmojiFor(assetPath)
            }, LinearLayout.LayoutParams(dp(104), dp(96)))
            tile.addView(TextView(this).apply {
                text = media.stickerEmojiFor(assetPath)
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
                    putExtra(Intent.EXTRA_TEXT, "Набор стикеров " + media.stickerPackTitle(selected.mediaSource ?: ""))
                }
                startActivity(Intent.createChooser(share, "Поделиться набором"))
                true
            }
            popup.menu.add("Копировать название").setOnMenuItemClickListener {
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText(
                    "Набор стикеров", media.stickerPackTitle(selected.mediaSource.orEmpty())
                ))
                toast("Название набора скопировано")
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
        persistHistory()
        renderMessages(preserveScrollY = currentScrollY)
    }

    // Показываем, на какое сообщение будет дан ответ, и оставляем поле готовым к вводу.
    private fun setReplyPreview(message: DemoMessage) {
        if (isBlocked) return toast(getString(R.string.pref_blocked_hint))
        showReplyPreview(message)
    }

    private fun showReplyPreview(message: DemoMessage, focus: Boolean = true) {
        replyingToMessage = message
        restoredReply = null
        findViewById<TextView>(R.id.replyPreviewSender).text = message.sender
        findViewById<TextView>(R.id.replyPreviewText).text = messagePreview(message)
        replyPreview.visibility = View.VISIBLE
        if (focus) messageInput.requestFocus()
    }

    private fun clearReplyPreview() {
        replyingToMessage = null
        restoredReply = null
        replyPreview.visibility = View.GONE
    }

    private fun sendMessage() {
        if (isBlocked) return toast(getString(R.string.pref_blocked_hint))
        val body = messageInput.text.toString().trim()
        if (body.isEmpty()) return
        messages.add(DemoMessage("Вы", body, true, currentMessageTime(), replyTo = replyingToMessage))
        if (isSupport) {
            messages.add(DemoMessage(chatTitle, getString(R.string.menu_support_answer), false, currentMessageTime(), chatAvatar))
        }
        clearReplyPreview()
        messageInput.text.clear()

        persistHistory()
        renderMessages()
    }

    // Действия над текущим диалогом остаются локальными заглушками.
    private fun showChatMenu(anchor: View) {
        android.widget.PopupMenu(this, anchor).apply {
            menu.add(if (muted) "Включить уведомления" else "Выключить уведомления").setOnMenuItemClickListener {
                muted = !muted
                storage.updateEntry(chatId) { put("muted", muted) }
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
                        messages.mapNotNullTo(discardAttachments) { it.attachment }
                        messages.forEach { it.article?.mediaKeys?.let(discardAttachments::addAll) }
                        messages.clear()
                        pinnedMessages.clear()
                        clearReplyPreview()
                        persistHistory()
                        currentPinnedIndex = 0
                        renderMessages()
                    }
                    .show()
                true
            }
            menu.add("Удалить чат").setOnMenuItemClickListener {
                AlertDialog.Builder(this@ChatConversationActivity)
                    .setMessage("Удалить чат и его локальную историю?")
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Удалить") { _, _ ->
                        storage.delete(chatId)
                        if (isSupport) getSharedPreferences("support_demo", MODE_PRIVATE).edit().remove("chat").apply()
                        finish()
                    }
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

    private fun sendSticker(assetPath: String) {
        if (isBlocked) return toast(getString(R.string.pref_blocked_hint))
        media.rememberPickerItem("stickers", assetPath)
        messages.add(DemoMessage("Вы", "", true, currentMessageTime(), "Я", replyTo = replyingToMessage,
            mediaKind = "sticker", mediaSource = assetPath, stickerEmoji = media.stickerEmojiFor(assetPath)))
        clearReplyPreview()
        persistHistory()
        renderMessages()
    }

    private fun currentMessageTime(): String =
        java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())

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
        "voice" -> "Голосовое сообщение · " + media.formatDuration(message.durationSeconds ?: 1f)
        "video_note" -> "Видеокружок · " + media.formatDuration(message.durationSeconds ?: 1f)
        else -> message.body.replace(Regex("\\[\\[emoji:[^]]+]]"), "◉")
    }

    private fun recordedMessage(note: CapturedNote, uri: Uri?, attachment: String? = null) =
        DemoMessage("Вы", "", true, currentMessageTime(), replyTo = replyingToMessage,
            mediaKind = if (note.video) "video_note" else "voice", durationSeconds = note.durationMs / 1000f,
            mediaUri = uri, fileMimeType = note.mime, fileName = note.displayName, attachment = attachment)

    private fun sendRecordedNote(note: CapturedNote) {
        if (isBlocked) {
            note.file.delete()
            return
        }
        try {
            val file = storage.saveRecording(chatId, note)
            messages.add(recordedMessage(note, storage.attachmentUri(chatId, file.key, file.name), file.key))
            clearReplyPreview()
            persistHistory()
            renderMessages()
        } catch (_: Exception) {
            note.file.delete()
            toast(getString(R.string.recording_save_failed))
        }
    }

    private fun openArticle(start: ArticleStart = ArticleStart.ARTICLE, thread: WallThread? = null) {
        if (isBlocked) return toast(getString(R.string.pref_blocked_hint))
        if (!historyReadable) return toast("История недоступна")
        media.hidePicker()
        media.stopPlayback()
        val text = if (thread == null) messageInput.text.toString() else ""
        articleEditor.show(thread, text, start)
    }

    private fun saveArticle(article: WallThread): Boolean {
        if (isBlocked || !historyReadable) {
            toast(if (isBlocked) getString(R.string.pref_blocked_hint) else "История недоступна")
            return false
        }
        val existing = messages.firstOrNull { it.article?.id == article.id }
        val body = article.plainText()
        if (existing != null) {
            val previous = existing.article
            val previousBody = existing.body
            existing.article = article
            existing.body = body
            if (!persistHistory()) {
                existing.article = previous
                existing.body = previousBody
                return false
            }
            renderMessages(conversationScroll.scrollY)
            return true
        }
        if (article.edited) return false
        val reply = replyingToMessage
        val previousText = messageInput.text.toString()
        val message = DemoMessage("Вы", body, true, currentMessageTime(), replyTo = reply,
            mediaKind = "article", article = article)
        messages.add(message)
        if (previousText == articleDraft.initialText) messageInput.text.clear()
        clearReplyPreview()
        if (!persistHistory()) {
            messages.remove(message)
            messageInput.setText(media.formatCustomEmojiText(previousText, dp(28)))
            messageInput.setSelection(messageInput.length())
            reply?.let { showReplyPreview(it, focus = false) }
            return false
        }
        renderMessages()
        return true
    }

    private fun showAttachmentOptions() {
        if (importingAttachments) return toast("Дождитесь загрузки текущих файлов")
        val recent = messages.asReversed().asSequence()
            .filter { it.attachment != null && it.mediaUri != null }
            .distinctBy { it.attachment }.take(3)
            .map { message ->
                StyledActionSheet.Action(
                    title = message.fileName ?: "Вложение",
                    subtitle = "Недавний файл · ${message.fileSizeLabel}",
                    icon = R.drawable.ic_action_attach,
                    onClick = { confirmResend(message) }
                )
            }.toList()
        showChatAttachmentSheet(attachmentPicker, "Выбрать до 10 элементов", recent) { openArticle(it) }
    }

    private fun confirmResend(source: DemoMessage) {
        AlertDialog.Builder(this).setTitle("Отправить файл ещё раз?")
            .setMessage(source.fileName ?: "Вложение")
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Отправить") { _, _ ->
                if (!isBlocked) {
                    messages.add(source.copy(id = UUID.randomUUID().toString(), sender = "Вы",
                        isOutgoing = true, avatar = "Я", time = currentMessageTime(),
                        replyTo = replyingToMessage, reactions = linkedMapOf(), myReaction = null))
                    clearReplyPreview()
                    persistHistory()
                    renderMessages()
                }
            }.show()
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
        val id: String = UUID.randomUUID().toString(),
        val attachment: String? = null,
        var article: WallThread? = null
    )

    companion object {
        const val EXTRA_SUPPORT = "support_chat"
        const val EXTRA_CHAT_ID = "local_chat_id"
        const val EXTRA_EMPTY_CHAT = "local_empty_chat"
        const val EXTRA_TITLE = "chat_title"
        const val EXTRA_TYPE = "chat_type"
        const val EXTRA_AVATAR = "chat_avatar"
    }
}
