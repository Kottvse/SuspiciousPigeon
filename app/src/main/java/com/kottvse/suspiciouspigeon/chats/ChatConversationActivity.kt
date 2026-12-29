package com.kottvse.suspiciouspigeon.chats

import android.animation.ValueAnimator
import android.view.TextureView
import androidx.camera.view.PreviewView
import android.content.Intent
import com.kottvse.suspiciouspigeon.modern
import com.kottvse.suspiciouspigeon.design
import com.kottvse.suspiciouspigeon.glass
import android.content.res.ColorStateList
import android.view.HapticFeedbackConstants
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.BaseInputConnection
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import android.net.Uri
import androidx.lifecycle.lifecycleScope
import androidx.activity.addCallback

import com.google.android.material.progressindicator.CircularProgressIndicator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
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
import com.google.android.material.button.MaterialButton
import com.google.android.material.bottomsheet.BottomSheetDialog

// Кликабельный локальный прототип личного чата и беседы.
class ChatConversationActivity : com.kottvse.suspiciouspigeon.PigeonActivity() {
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
    private lateinit var recordingLock: MaterialButton
    private lateinit var voiceRecordingHint: TextView
    private lateinit var videoRecordingHint: TextView
    private lateinit var voiceRecordingSend: TextView
    private lateinit var videoNoteRecordingSend: TextView
    private var videoNoteMode = false
    private var recordingActive = false
    private var recordingReview = false
    private var playback: DemoPlayback? = null
    private var previewDialog: AlertDialog? = null
    private var recordingLocked = false
    private var recordingIsVideoNote = false
    private val noteCapture by lazy { ChatNoteCapture(this) }
    private val notePlayer by lazy { ChatNotePlayer(this) { toast(getString(R.string.recording_play_failed)) } }
    private val cameraPreferences by lazy { getSharedPreferences("chat_capture", MODE_PRIVATE) }
    private var preferFrontCamera = true
    private var finishingCapture = false
    private var sendOnFinalize = false
    private lateinit var recordingWave: RecordingWaveformView
    private lateinit var recordingStop: View
    private lateinit var cameraSwitch: View
    private var videoPermissionRequested = false
    private val requestCapturePermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val message = if (missingNotePermissions(videoPermissionRequested).isEmpty()) R.string.recording_permission_ready
            else if (videoPermissionRequested) R.string.recording_permit_video else R.string.recording_permit_audio
        toast(getString(message))
    }
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var recordingPointer = -1
    private var touchX = 0f
    private var touchY = 0f
    private var holdTriggered = false
    private val recordingEasing = FastOutSlowInInterpolator()
    private val recordingHandler = Handler(Looper.getMainLooper())
    private var pendingHold: Runnable? = null
    private var currentPickerPage = PickerPage.EMOJI
    private var currentEmojiCategory = "recent"
    private val pickerPreferences by lazy { getSharedPreferences("chat_picker", MODE_PRIVATE) }
    private val stickerCatalog by lazy { imageAssetsUnder("stickers").groupBy(::stickerPackFor) }
    private val customEmojiCatalog by lazy {
        listOf("developer_emoji_png", "font_minecraft_png").associateWith { imageAssetsUnder("emojis/$it") }
    }
    private var currentStickerPack = "recent"
    private enum class PickerPage { EMOJI, STICKERS }
    private var replyingToMessage: DemoMessage? = null
    private val music = MusicDialog(this)
    private val trash = mutableListOf<DemoMessage>()
    private val draftSave = Runnable { if (!isFinishing && !isDestroyed && storage.entry(chatId)?.optBoolean("removed") != true) persistHistory() }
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
    private val backup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { storage.exportChat(chatId,uri) } }
            toast(if (result.isSuccess) "Копия сохранена" else "Ошибка копирования. Проверьте вложения и размер чата")
        }
    }
    private val wallpaper = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            appearance.edit().putString("wall:$chatId",uri.toString()).apply()
            applyWall()
        }.onFailure { toast("Не удалось открыть фото") }
    }
    private fun applyWall() {
        val path = appearance.getString("wall:$chatId",null)
        conversationScroll.background = null
        if (!modern || path == null) return
        lifecycleScope.launch {
            val image = withContext(Dispatchers.IO) { runCatching {
                android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(contentResolver,Uri.parse(path))) { decoder, info, _ ->
                    decoder.setTargetSampleSize(((maxOf(info.size.width,info.size.height)+1599)/1600).coerceAtLeast(1))
                }
            }.getOrNull() }
            if (image != null && path == appearance.getString("wall:$chatId",null)) {
                conversationScroll.background = android.graphics.drawable.BitmapDrawable(resources,image).apply { alpha = 115 }
            }
        }
    }
    private val attachmentPicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val distinct = uris.distinct()
        pendingAttachments = distinct.take(10)
        if (distinct.size > pendingAttachments.size) toast("Можно отправить до 10 файлов за раз")
        if (pendingAttachments.isNotEmpty()) confirmAttachments()
    }

    private fun confirmAttachments() {
        val picked = pendingAttachments
        val names = picked.map { uri ->
            if (uri.scheme == "file") return@map "Изменённое фото.jpg"
            runCatching { contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }
                .getOrNull() ?: "Вложение"
        }
        AlertDialog.Builder(this).setTitle("Отправить файлы (${picked.size})?")
            .setMessage("Оригиналы отправляются без сжатия.\n" + names.joinToString("\n").take(800))
            .apply {
                val photos = picked.filter { it.scheme == "file" || contentResolver.getType(it)?.startsWith("image/") == true }
                if (photos.isNotEmpty()) setNeutralButton("Редактор") { _,_ ->
                    AlertDialog.Builder(this@ChatConversationActivity).setTitle("Выберите фото")
                        .setItems(photos.map { names[picked.indexOf(it)] }.toTypedArray()) { _,i ->
                            val old = photos[i]
                            photoStudio(old) { uri ->
                                if (uri != null) pendingAttachments = picked.map { if(it == old) uri else it }
                                confirmAttachments()
                            }
                        }.setOnCancelListener { confirmAttachments() }.show()
                }
            }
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
            val albumId = if (files.count { it.mime.startsWith("image/") } > 1) UUID.randomUUID().toString() else null
            files.forEach { file ->
                val kind = when {
                    file.mime == "image/gif" -> "gif"
                    file.mime.startsWith("image/") -> "image"
                    else -> "file"
                }
                messages.add(DemoMessage("Вы", "", true, currentMessageTime(), replyTo = replyingToMessage,
                    mediaKind = kind, album = if (kind == "file") null else albumId, mediaUri = storage.attachmentUri(chatId, file.key, file.name),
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

    private fun audioTracks() = messages.mapNotNull { m ->
        if (m.mediaKind == "file" && m.fileMimeType?.startsWith("audio/") == true && m.mediaUri != null)
            (m.fileName ?: "Аудио") to m.mediaUri else null
    }
    private fun openAttachment(message: DemoMessage, share: Boolean = false) {
        val uri = message.mediaUri ?: return toast("Файл недоступен")
        if (!share && message.mediaKind == "file" && message.fileMimeType?.startsWith("audio/") == true) {
            val tracks = audioTracks()
            stopPlayback()
            music.play(tracks,tracks.indexOfFirst { it.second == uri }.coerceAtLeast(0))
            return
        }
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
        outState.putBoolean("videoNoteMode", videoNoteMode)
        super.onSaveInstanceState(outState)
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

        videoNoteMode = savedInstanceState?.getBoolean("videoNoteMode") ?: false
        preferFrontCamera = cameraPreferences.getBoolean("front", true)
        chatTitle = if (isSupport) getString(R.string.menu_support_name)
            else intent.getStringExtra(EXTRA_TITLE) ?: chatTitle
        chatType = intent.getStringExtra(EXTRA_TYPE) ?: chatType
        chatAvatar = intent.getStringExtra(EXTRA_AVATAR) ?: chatAvatar
        loadHistory()
        if (isSupport) findViewById<View>(R.id.conversationCall).visibility = View.GONE

        findViewById<TextView>(R.id.conversationTitle).text = chatTitle
        findViewById<View>(R.id.unblockChat).setOnClickListener {
            confirmBlockChange(chatTitle) { updateBlockedState() }
        }
        findViewById<TextView>(R.id.conversationAvatar).text = chatAvatar
        messageList = findViewById(R.id.messageList)
        messageInput = findViewById(R.id.messageInput)
        val strip = findViewById<View>(R.id.audioStrip)
        val title = findViewById<TextView>(R.id.audioTitle)
        val speed = findViewById<TextView>(R.id.audioSpeed)
        title.setOnClickListener { notePlayer.toggleActive() }
        speed.setOnClickListener { notePlayer.cycleSpeed(); speed.text = "${notePlayer.speed}×" }
        speed.setOnLongClickListener {
            AlertDialog.Builder(this).setTitle("Скорость").setItems(arrayOf("1×","1.5×","2×")) { _, index ->
                val target = floatArrayOf(1f,1.5f,2f)[index]
                while (notePlayer.speed != target) notePlayer.cycleSpeed()
                speed.text = "$target×"
            }.show()
            true
        }
        findViewById<View>(R.id.audioClose).setOnClickListener { stopPlayback() }
        notePlayer.onPlayback = { seconds, playing ->
            strip.visibility = if (seconds < 0f || recordingReview) View.GONE else View.VISIBLE
            title.text = (if (playing) "Ⅱ   " else "▶   ") + formatDuration(seconds) + "   ·   Запись"
            speed.text = "${notePlayer.speed}×"
        }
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
        findViewById<TextView>(R.id.pickerCloseButton).setOnClickListener { hidePicker() }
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
        cameraSwitch = findViewById<View>(R.id.messageCameraSwitch).apply {
            setOnClickListener {
                preferFrontCamera = !preferFrontCamera
                cameraPreferences.edit().putBoolean("front", preferFrontCamera).apply()
                updateRecordingIcon()
                toast(getString(if (preferFrontCamera) R.string.recording_front else R.string.recording_rear))
            }
        }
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
        sendButton.setOnLongClickListener {
            AlertDialog.Builder(this).setTitle("Отправить сообщение")
                .setItems(arrayOf("Без звука", "Жирным", "Курсивом", "Спойлер", "Исчезнет через минуту",
                    "Исчезнет через сутки", "Голубиная почта · выбрать дату")) { _, i ->
                    when (i) {
                        0 -> sendMessage(silent = true)
                        1,2,3 -> sendMessage(style = i)
                        4,5 -> sendMessage(expires = System.currentTimeMillis() + if (i == 4) 60000L else 86400000L)
                        6 -> scheduleLetter()
                    }
                }.show()
            true
        }
        updateComposerActions()
        messageInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = updateComposerActions()
            override fun afterTextChanged(s: Editable?) {
                recordingHandler.removeCallbacks(draftSave)
                recordingHandler.postDelayed(draftSave,1200L)
            }
        })
        messageStickerButton.setOnClickListener { toggleEmojiStickerPanel() }
        messageInput.setOnClickListener {
            if (emojiStickerPanel.visibility == View.VISIBLE) showKeyboard()
        }
        findViewById<Button>(R.id.messageAttach).setOnClickListener { showAttachmentOptions() }
        configureRecordingControls()
        pendingAttachments = savedInstanceState?.getStringArrayList("pendingAttachments")
            .orEmpty().map(Uri::parse)
        if (pendingAttachments.isNotEmpty()) confirmAttachments()
        messageInput.setText(formatCustomEmojiText(restoredDraft, dp(28)))
        messageInput.setSelection(messageInput.length())
        restoredReply?.let { showReplyPreview(it, focus = false) }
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
            letters.addAll(existing.optJSONArray("letters").objects())
            val allRows = existing.optJSONArray("messages").objects()
            trash.addAll(allRows.filter { it.optInt("deletedIndex",-1) >= 0 }.map { readMessage(it) })
            val rows = allRows.filter { it.optInt("deletedIndex",-1) < 0 }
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
            peaks = row.optString("peaks"),
            fileSizeLabel = row.optString("fileSize", "Файл"), fileMimeType = row.optionalString("mime"),
            durationSeconds = row.optDouble("duration").takeIf(Double::isFinite)?.toFloat(),
            id = row.getString("id"), attachment = fileKey,
            revisions = row.optJSONArray("revisions").strings().toMutableList(),
            expires = row.optLong("expires"), silent = row.optBoolean("silent"),
            style = row.optInt("style"), options = row.optJSONArray("options").strings(),
            vote = row.optInt("vote",-1), deletedIndex = row.optInt("deletedIndex",-1), album = row.optionalString("album"), created23 = row.optLong("created23",0)
        )
    }

    private fun persistHistory() {
        if (!historyReadable) return
        val currentIds = messages.mapTo(mutableSetOf()) { it.id }
        val state = JSONObject()
            .put("letters",JSONArray(letters))
            .put("draft", messageInput.text.toString())
            .put("draftReply", (replyingToMessage ?: restoredReply)?.id)
            .put("pinned", JSONArray(pinnedMessages.map { it.id }))
            .put("messages", JSONArray((messages + trash).map { message ->
                JSONObject().put("id", message.id).put("sender", message.sender)
                    .put("body", message.body).put("outgoing", message.isOutgoing)
                    .put("revisions", JSONArray(message.revisions)).put("expires", message.expires)
                    .put("silent", message.silent).put("style", message.style)
                    .put("deletedIndex", message.deletedIndex).put("album",message.album).put("created23",message.created23)
                    .put("options", JSONArray(message.options)).put("vote",message.vote)
                    .put("time", message.time).put("avatar", message.avatar)
                    .put("reply", message.replyTo?.id?.takeIf(currentIds::contains))
                    .put("reactions", JSONObject(message.reactions)).put("myReaction", message.myReaction)
                    .put("mediaKind", message.mediaKind).put("source", message.mediaSource)
                    .put("attachment", message.attachment).put("emoji", message.stickerEmoji)
                    .put("fileName", message.fileName).put("peaks", message.peaks).put("fileSize", message.fileSizeLabel).put("mime", message.fileMimeType)
                    .put("duration", message.durationSeconds?.toDouble())
            }))
        val serialized = state.toString()
        if (serialized == lastSavedState) return
        try {
            storage.save(chatId, state)
            lastSavedState = serialized
            discardAttachments.forEach { storage.deleteAttachment(chatId, it) }
            discardAttachments.clear()
        } catch (_: java.io.IOException) {
            toast("Не удалось сохранить историю")
            return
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
    }

    private val gate = ChatGate(this)
    override fun onStart() {
        super.onStart()
        gate.check(chatId)
        applyWall()
        if (::messageInput.isInitialized) processTimers()
    }

    override fun onStop() {
        music.close()
        recordingHandler.removeCallbacks(draftSave)
        recordingHandler.removeCallbacks(timerTask)
        pendingHold?.let(recordingHandler::removeCallbacks)
        pendingHold = null
        previewDialog?.dismiss()
        recordingPointer = -1
        if (::recordingLock.isInitialized) resetRecording(animate = false)
        stopPlayback()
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
    private val voices = mutableMapOf<String, ChatNotePlayer.Controls>()
    private val appearance by lazy { getSharedPreferences("appearance", MODE_PRIVATE) }
    private fun renderMessages(preserveScrollY: Int? = null) {
        stopPlayback()
        messageList.removeAllViews()
        voices.clear()
        val tint = intArrayOf(0xff479ee6.toInt(), 0xffed8026.toInt(), 0xff24b294.toInt(), 0xff9565da.toInt())[appearance.getInt(chatId, 0)]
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
                radius = dp(if (modern) intArrayOf(21,6,30)[design.getInt("shape",0)] else 16).toFloat()
                cardElevation = 0f
                // Стикер и видеокружок сохраняют круглый контент без прямоугольной подложки.
                val roundMedia = message.mediaKind == "sticker" || message.mediaKind == "video_note"
                setCardBackgroundColor(if (roundMedia) android.graphics.Color.TRANSPARENT else if (message.isOutgoing)
                    androidx.core.graphics.ColorUtils.blendARGB(getColor(R.color.block), tint, 0.22f)
                    else getColor(R.color.block))
                if (modern && !roundMedia) {
                    val color = if (message.isOutgoing) androidx.core.graphics.ColorUtils.blendARGB(
                        getColor(R.color.background), tint, .38f) else getColor(R.color.background)
                    setCardBackgroundColor(androidx.core.graphics.ColorUtils.setAlphaComponent(color,
                        intArrayOf(242,204,153)[design.getInt("opacity",0)]))
                    strokeWidth = 0
                }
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
                        if (message.mediaKind != "sticker") {
                            if (drawable == null) setImageResource(R.drawable.ic_action_attach)
                            setOnClickListener { openAttachment(message) }
                            setOnLongClickListener { showMessageActions(this, message); true }
                        }
                    }
                    val height = if (message.mediaKind == "sticker") 180 else 190
                    content.addView(mediaView, LinearLayout.LayoutParams(dp(220), dp(height)))
                }
                "voice" -> content.addView(createVoiceNoteView(message), LinearLayout.LayoutParams(dp(245), -2))
                "video_note" -> content.addView(createVideoNoteView(message), LinearLayout.LayoutParams(dp(164), dp(164)))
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
                    text = formatCustomEmojiText(message.body, dp(30))
                    when (message.style) {
                        1 -> setTypeface(typeface, android.graphics.Typeface.BOLD)
                        2 -> setTypeface(typeface, android.graphics.Typeface.ITALIC)
                        3 -> {
                            text = "▧  Показать спойлер"
                            setOnClickListener {
                                text = formatCustomEmojiText(message.body, dp(30))
                                setOnClickListener { showMessageActions(this, message) }
                            }
                            setOnLongClickListener { showMessageActions(this, message); true }
                        }
                    }
                    textSize = 16f
                    setTextColor(getColor(R.color.text_primary))
                })
            }
            content.addView(TextView(this).apply {
                text = (if (message.silent) "🔕  " else "") +
                    (if (message.expires > 0) "◷  " else "") +
                    (if (message.revisions.isNotEmpty()) "изменено  " else "") + message.time
                textSize = 10f
                gravity = Gravity.END
                setTextColor(getColor(R.color.text_secondary))
            })
            if (message.album != null) content.addView(TextView(this).apply {
                val photos = messages.filter { it.album == message.album }
                text = "▦  Альбом · ${photos.indexOfFirst { it === message } + 1} / ${photos.size}"
                setPadding(0,dp(8),0,dp(8))
                setOnClickListener { gallery(photos,"Альбом") }
            })
            message.options.forEachIndexed { index, label ->
                content.addView(TextView(this).apply {
                    text = (if (message.vote == index) "●  " else "○  ") + label
                    setTextColor(getColor(if (message.vote == index) R.color.navigation_active else R.color.text_primary))
                    setPadding(dp(6),dp(10),dp(6),dp(10))
                    setOnClickListener {
                        message.vote = if (message.vote == index) -1 else index
                        persistHistory()
                        renderMessages(conversationScroll.scrollY)
                    }
                })
            }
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
                if (animateReaction == message.id && motion == Motion.ALL) {
                    reactionRow.scaleX = .75f
                    reactionRow.scaleY = .75f
                    reactionRow.animate().scaleX(1f).scaleY(1f).setDuration(240)
                        .setInterpolator(android.view.animation.OvershootInterpolator()).start()
                }
            }
            // Короткое нажатие открывает действия и быстрый выбор реакции.
            var x0 = 0f
            var y0 = 0f
            var drag = false
            bubble.setOnTouchListener { v, e ->
                val dx = e.rawX - x0
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { x0 = e.rawX; y0 = e.rawY; drag = false }
                    MotionEvent.ACTION_MOVE -> {
                        if (design.getInt("swipe23",0) != 2 && !drag && dx > dp(12) && dx > kotlin.math.abs(e.rawY - y0)) {
                            drag = true
                            v.animate().cancel()
                            v.parent.requestDisallowInterceptTouchEvent(true)
                            v.isPressed = false
                        }
                        if (drag) v.translationX = dx.coerceIn(0f, dp(80).toFloat())
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (drag) {
                        v.parent.requestDisallowInterceptTouchEvent(false)
                        v.animate().translationX(0f).setDuration(140).start()
                        if (e.actionMasked == MotionEvent.ACTION_UP && dx >= dp(56)) {
                            if (design.getInt("swipe23",0) == 1) toggleReaction(message,"❤️")
                            else setReplyPreview(message)
                        }
                    }
                }
                drag
            }
            var waitingTap = false
            val singleTap = Runnable {
                waitingTap = false
                if (bubble.isAttachedToWindow) {
                    if (message.mediaKind == "sticker") showStickerPackSheet(message)
                    else showMessageActions(bubble, message)
                }
            }
            bubble.setOnClickListener {
                if (waitingTap) {
                    bubble.removeCallbacks(singleTap)
                    waitingTap = false
                    when (val choice = design.getInt("tap23",0)) {
                        3 -> setReplyPreview(message)
                        4 -> showMessageActions(bubble,message)
                        else -> toggleReaction(message,listOf("❤️","👍","🔥")[choice])
                    }
                } else {
                    waitingTap = true
                    bubble.postDelayed(singleTap, android.view.ViewConfiguration.getDoubleTapTimeout().toLong())
                }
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
        animateReaction = null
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

    // Меняем микрофон на отправку, когда пользователь начал писать.
    private fun updateComposerActions() {
        val hasText = messageInput.text.toString().isNotBlank()
        sendButton.visibility = if (hasText) View.VISIBLE else View.GONE
        voiceButton.visibility = if (hasText) View.GONE else View.VISIBLE
        cameraSwitch.visibility = if (hasText || !videoNoteMode) View.GONE else View.VISIBLE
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
            .setView(android.widget.ScrollView(this).apply { addView(panel) })
            .create()
        action("Ветка обсуждения", "↳") { dialog.dismiss(); threadFor(message) }
        if (message.body.isNotBlank()) {
            action("Цитировать фрагмент", "❞") {
                dialog.dismiss()
                val quote = EditText(this).apply {
                    setText(message.body)
                    setTextIsSelectable(true)
                    keyListener = null
                    setSelection(0,length())
                }
                AlertDialog.Builder(this).setTitle("Выделите фрагмент").setView(quote)
                    .setPositiveButton("Цитировать") { _,_ ->
                        val start = minOf(quote.selectionStart,quote.selectionEnd)
                        val end = maxOf(quote.selectionStart,quote.selectionEnd)
                        if (start >= 0 && end > start) {
                            messageInput.text.insert(0,"«" + quote.text.subSequence(start,end) + "»\n")
                            messageInput.setSelection(messageInput.length())
                            setReplyPreview(message)
                            showKeyboard()
                        } else toast("Нет выделения")
                    }.setNegativeButton("Отмена",null).show()
            }
            action("Перевести", "文") { dialog.dismiss(); translateMessage(message.body) }
        }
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
                (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
                    .hideSoftInputFromWindow(messageInput.windowToken, 0)
                emojiStickerPanel.visibility = View.VISIBLE
                messageStickerButton.setIconResource(R.drawable.ic_action_keyboard)
                currentStickerPack = stickerPackFor(message.mediaSource.orEmpty())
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
            persistHistory()
            dialog.dismiss()
            toast(if (isPinned) "Закрепление снято" else "Сообщение закреплено")
        }
        if (message.isOutgoing && message.mediaKind == null) {
            if (message.revisions.isNotEmpty()) action("История изменений", "◷") {
                dialog.dismiss()
                AlertDialog.Builder(this).setTitle("Предыдущие версии")
                    .setItems(message.revisions.asReversed().toTypedArray(), null).show()
            }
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
                            message.revisions.add(message.body)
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
                val index = messages.indexOfFirst { it === message }
                if (index < 0) return@action
                message.deletedIndex = index
                trash.add(message)
                messages.removeAt(index)
                removePinnedMessage(message)
                messages.filter { it.replyTo === message }.forEach { it.replyTo = null }
                if (replyingToMessage === message) clearReplyPreview()
                toast("Перемещено в корзину")
                persistHistory()
                renderMessages(conversationScroll.scrollY)
            }
        }
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
        if (android.os.Build.VERSION.SDK_INT >= 31 && design.getBoolean("blur23",false)) {
            val root = findViewById<View>(R.id.chatConversationRoot)
            root.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(12f,12f,android.graphics.Shader.TileMode.CLAMP))
            dialog.setOnDismissListener { root.setRenderEffect(null) }
        }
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
            popup.menu.add("Копировать название").setOnMenuItemClickListener {
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText(
                    "Набор стикеров", stickerPackTitle(selected.mediaSource.orEmpty())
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
    private var animateReaction: String? = null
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
            animateReaction = message.id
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

    private fun sendMessage(silent: Boolean = false, style: Int = 0, expires: Long = 0) {
        if (isBlocked) return toast(getString(R.string.pref_blocked_hint))
        val body = messageInput.text.toString().trim()
        if (body.isEmpty()) return
        messages.add(DemoMessage("Вы", body, true, currentMessageTime(), replyTo = replyingToMessage,
            silent = silent, style = style, expires = expires))
        val rewards = getSharedPreferences("feathers",0)
        rewards.edit().putInt("count", rewards.getInt("count",0) + 1).apply()
        if (expires > 0) planTimer()
        if (isSupport) {
            messages.add(DemoMessage(chatTitle, getString(R.string.menu_support_answer), false, currentMessageTime(), chatAvatar))
        }
        clearReplyPreview()
        messageInput.text.clear()
        updateComposerActions()
        persistHistory()
        renderMessages()
        if (modern && motion == Motion.ALL) {
            messageList.getChildAt(messageList.childCount - 1)?.apply {
                alpha = 0f
                translationY = dp(16).toFloat()
                animate().alpha(1f).translationY(0f).setDuration(210).start()
            }
        }
    }

    // Действия над текущим диалогом остаются локальными заглушками.
    private val letters = mutableListOf<JSONObject>()
    private val timerTask = Runnable { processTimers() }
    private fun planTimer() {
        recordingHandler.removeCallbacks(timerTask)
        val due = (letters.map { it.optLong("at") } + (messages + trash).map { it.expires })
            .filter { it > 0 }.minOrNull() ?: return
        recordingHandler.postDelayed(timerTask, (due - System.currentTimeMillis()).coerceAtLeast(100))
    }
    private fun processTimers() {
        val now = System.currentTimeMillis()
        val expired = (messages + trash).filter { it.expires in 1..now }.map { it.id }.toSet()
        val due = letters.filter { it.optLong("at") <= now }.sortedBy { it.optLong("at") }
        if (expired.isNotEmpty() || due.isNotEmpty()) {
            messages.removeAll { it.id in expired }
            trash.removeAll { it.id in expired }
            pinnedMessages.removeAll { it.id in expired }
            messages.forEach { if (it.replyTo?.id in expired) it.replyTo = null }
            if (replyingToMessage?.id in expired) clearReplyPreview()
            letters.removeAll(due.toSet())
            due.forEach { messages.add(DemoMessage("Вы",it.optString("body"),true,
                android.text.format.DateFormat.format("HH:mm", it.optLong("at")).toString())) }
            persistHistory()
            renderMessages()
        }
        planTimer()
    }
    private fun scheduleLetter() {
        val text = messageInput.text.toString().trim()
        if (isBlocked || text.isEmpty()) return
        val cal = java.util.Calendar.getInstance()
        android.app.DatePickerDialog(this, { _,y,m,d ->
            android.app.TimePickerDialog(this, { _,h,min ->
                cal.set(y,m,d,h,min,0)
                if (cal.timeInMillis <= System.currentTimeMillis()) toast("Выберите будущее время")
                else {
                    letters.add(JSONObject().put("at",cal.timeInMillis).put("body",text))
                    messageInput.text.clear()
                    clearReplyPreview()
                    persistHistory()
                    planTimer()
                    toast("Письмо сохранено на устройстве")
                }
            },cal.get(11),cal.get(12),true).show()
        },cal.get(1),cal.get(2),cal.get(5)).show()
    }

    private fun threadFor(message: DemoMessage) {
        val members = mutableListOf(message)
        val seen = mutableSetOf(message.id)
        messages.forEach { if (it.replyTo?.id in seen && seen.add(it.id)) members.add(it) }
        AlertDialog.Builder(this).setTitle("Ветка · ${members.size}")
            .setItems(members.map { it.sender + " · " + messagePreview(it) }.toTypedArray()) { _, i ->
                setReplyPreview(members[i])
                showKeyboard()
            }.setNegativeButton("Закрыть",null)
            .setPositiveButton("Ответить") { _,_ -> setReplyPreview(message); showKeyboard() }.show()
    }

    private fun openTrash() {
        val items = trash.toList()
        AlertDialog.Builder(this).setTitle("Корзина · ${items.size}").apply {
            if (items.isEmpty()) setMessage("Здесь появятся удалённые сообщения")
            else {
                setItems(items.map { it.time + " · " + messagePreview(it) }.toTypedArray()) { _,i ->
                    val m = items[i]
                    if (m.expires > 0 && m.expires <= System.currentTimeMillis()) toast("Срок сообщения истёк")
                    else if (trash.remove(m)) {
                        messages.add(m.deletedIndex.coerceIn(0,messages.size),m)
                        m.deletedIndex = -1
                        persistHistory()
                        planTimer()
                        renderMessages()
                        toast("Восстановлено")
                    }
                }
                setNeutralButton("Очистить") { _,_ ->
                    AlertDialog.Builder(this@ChatConversationActivity).setTitle("Удалить содержимое корзины навсегда?")
                        .setNegativeButton("Назад",null).setPositiveButton("Удалить") { _,_ ->
                            trash.mapNotNull { it.attachment }.filter { key -> messages.none { it.attachment == key } }.forEach(discardAttachments::add)
                            trash.clear()
                            persistHistory()
                        }.show()
                }
            }
        }.setNegativeButton("Закрыть",null).show()
    }

    private fun gallery(files: List<DemoMessage>, title: String) {
        if (files.isEmpty()) return toast("Пока нет вложений")
        val grid = android.widget.GridLayout(this).apply { columnCount = 3 }
        val tile = (resources.displayMetrics.widthPixels * .25f).toInt()
        val dialog = AlertDialog.Builder(this).setTitle(title)
            .setView(android.widget.ScrollView(this).apply { addView(grid) }).setNegativeButton("Закрыть",null).create()
        val job = lifecycleScope.launch {
            files.forEach { item ->
                val card = android.widget.FrameLayout(this@ChatConversationActivity)
                val label = TextView(this@ChatConversationActivity).apply {
                    text = messagePreview(item)
                    gravity = Gravity.CENTER
                    maxLines = 4
                }
                card.addView(label,android.widget.FrameLayout.LayoutParams(-1,-1))
                card.setOnClickListener { openAttachment(item) }
                card.setOnLongClickListener { dialog.dismiss(); showMessageActions(card,item); true }
                grid.addView(card,tile,tile)
                if (item.mediaKind in listOf("image","gif") && item.mediaUri != null) {
                    val photo = withContext(Dispatchers.IO) { loadGifDrawable(item.mediaUri,minOf(tile,220)) }
                    if (photo != null) card.addView(android.widget.ImageView(this@ChatConversationActivity).apply {
                        scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                        setImageDrawable(photo)
                        contentDescription = messagePreview(item)
                    },android.widget.FrameLayout.LayoutParams(-1,-1))
                }
            }
        }
        dialog.setOnDismissListener { job.cancel() }
        dialog.show()
    }

    private fun advancedSearch() {
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18),0,dp(18),0) }
        val formatter = java.text.SimpleDateFormat("dd.MM.yyyy",java.util.Locale.ROOT)
        val day = Button(this).apply { text = "Выбрать дату" }
        var filter = ""
        day.setOnClickListener {
            val c = java.util.Calendar.getInstance()
            android.app.DatePickerDialog(this,{ _,y,m,d ->
                c.set(y,m,d)
                filter = formatter.format(c.time)
                day.text = filter
            },c.get(1),c.get(2),c.get(5)).show()
        }
        val type = android.widget.Spinner(this).apply {
            adapter = android.widget.ArrayAdapter(this@ChatConversationActivity,android.R.layout.simple_spinner_dropdown_item,
                listOf("Все сообщения","Текст","Фото","Видео","Аудио","Документы","Стикеры","Голосовые"))
        }
        content.addView(day)
        content.addView(type)
        content.addView(TextView(this).apply { text = "У старых сообщений без даты доступен поиск по типу." })
        AlertDialog.Builder(this).setTitle("Дата и тип").setView(content)
            .setPositiveButton("Найти") { _,_ ->
                val found = messages.filter { m ->
                    (filter.isEmpty() || (m.created23 > 0 && formatter.format(java.util.Date(m.created23)) == filter)) &&
                        when(type.selectedItemPosition) {
                            1 -> m.mediaKind == null
                            2 -> m.mediaKind in listOf("image","gif")
                            3 -> m.mediaKind == "video_note" || m.fileMimeType?.startsWith("video/")==true
                            4 -> m.fileMimeType?.startsWith("audio/")==true
                            5 -> m.mediaKind == "file" && m.fileMimeType?.startsWith("audio/")!=true && m.fileMimeType?.startsWith("video/")!=true
                            6 -> m.mediaKind == "sticker"
                            7 -> m.mediaKind == "voice"
                            else -> true
                        }
                }
                if (found.isEmpty()) toast("Совпадений нет")
                else AlertDialog.Builder(this).setTitle("Найдено · ${found.size}")
                    .setItems(found.map { it.time + " · " + messagePreview(it).take(100) }.toTypedArray()) { _,i ->
                        val index = messages.indexOfFirst { it.id == found[i].id }
                        if (index >= 0) messageList.getChildAt(index)?.let { conversationScroll.smoothScrollTo(0,it.top) }
                    }.show()
            }.setNegativeButton("Отмена",null).show()
    }

    private fun showChatMenu(anchor: View) {
        android.widget.PopupMenu(this, anchor).apply {
            menu.add(if (muted) "Включить уведомления" else "Выключить уведомления").setOnMenuItemClickListener {
                muted = !muted
                storage.updateEntry(chatId) { put("muted", muted) }
                toast(if (muted) "Уведомления выключены" else "Уведомления включены")
                true
            }
            menu.add("Все вложения").setOnMenuItemClickListener {
                gallery(messages.filter { it.attachment != null }.reversed(),"Вложения"); true
            }
            menu.add("Музыка").setOnMenuItemClickListener {
                val tracks = audioTracks()
                if (tracks.isEmpty()) toast("Прикрепите аудиофайл")
                else AlertDialog.Builder(this@ChatConversationActivity).setTitle("Музыка")
                    .setItems(tracks.map { it.first }.toTypedArray()) { _,i -> stopPlayback(); music.play(tracks,i) }.show()
                true
            }
            menu.add("Корзина · ${trash.size}").setOnMenuItemClickListener { openTrash(); true }
            val flags = getSharedPreferences("screen_flags",0)
            val guarded = flags.getBoolean(chatId,false)
            if (!hiddenChats().contains(chatId) && !design.getBoolean("lock22",false))
                menu.add(if (guarded) "Разрешить скриншоты" else "Запретить скриншоты").setOnMenuItemClickListener {
                    flags.edit().putBoolean(chatId,!guarded).apply()
                    if (guarded) window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                    else window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                    true
                }
            menu.add("Голубиная почта · ${letters.size}").setOnMenuItemClickListener {
                AlertDialog.Builder(this@ChatConversationActivity).setTitle("Отложенные сообщения")
                    .apply {
                        if (letters.isEmpty()) setMessage("Напишите сообщение и удерживайте кнопку отправки, чтобы выбрать дату.")
                        else setItems(letters.map { android.text.format.DateFormat.format("dd.MM HH:mm",it.optLong("at")).toString() +
                            "  " + it.optString("body") }.toTypedArray()) { _, i ->
                            val letter = letters.getOrNull(i) ?: return@setItems
                            AlertDialog.Builder(this@ChatConversationActivity).setTitle("Отменить отправку?")
                                .setPositiveButton("Отменить отправку") { _, _ ->
                                    letters.remove(letter)
                                    persistHistory()
                                    planTimer()
                                }.setNegativeButton("Назад",null).show()
                        }
                    }.show()
                true
            }
            menu.add("Сохранить копию чата").setOnMenuItemClickListener {
                AlertDialog.Builder(this@ChatConversationActivity).setTitle("Экспорт ZIP")
                    .setMessage("Архив содержит сообщения и вложения без шифрования. До 256 МБ вложений. Храните его в безопасном месте.")
                    .setPositiveButton("Сохранить") { _, _ ->
                        persistHistory()
                        backup.launch("Pigeon-" + System.currentTimeMillis() + ".zip")
                    }.setNegativeButton("Отмена",null).show()
                true
            }
            if (modern) menu.add("Фото на фоне").setOnMenuItemClickListener {
                AlertDialog.Builder(this@ChatConversationActivity).setItems(arrayOf("Выбрать фото","Убрать фото")) { _, i ->
                    if (i == 0) wallpaper.launch(arrayOf("image/*"))
                    else {
                        appearance.edit().remove("wall:$chatId").apply()
                        applyWall()
                    }
                }.show()
                true
            }
            menu.add("Создать опрос").setOnMenuItemClickListener {
                val input = EditText(this@ChatConversationActivity).apply {
                    hint = "Вопрос и варианты с новой строки"
                    minLines = 4
                }
                AlertDialog.Builder(this@ChatConversationActivity).setTitle("Локальный опрос").setView(input)
                    .setPositiveButton("Создать") { _, _ ->
                        val lines = input.text.lines().map { it.trim() }.filter { it.isNotEmpty() }
                        if (lines.size !in 3..11 || isBlocked) toast("Нужен вопрос и 2–10 вариантов")
                        else {
                            messages.add(DemoMessage("Вы",lines.first(),true,currentMessageTime(),options = lines.drop(1)))
                            persistHistory()
                            renderMessages()
                        }
                    }.setNegativeButton("Отмена",null).show()
                true
            }
            menu.add("Цвет моих сообщений").setOnMenuItemClickListener {
                AlertDialog.Builder(this@ChatConversationActivity).setTitle("Цвет сообщений")
                    .setItems(arrayOf("Небо", "Мандарин", "Мята", "Лаванда")) { _, i ->
                        appearance.edit().putInt(chatId, i).apply()
                        renderMessages(conversationScroll.scrollY)
                    }.show()
                true
            }
            menu.add("Плеер · ${notePlayer.speed}×").setOnMenuItemClickListener {
                val auto = appearance.getBoolean("autoplay", true)
                AlertDialog.Builder(this@ChatConversationActivity).setTitle("Воспроизведение")
                    .setItems(arrayOf("Пуск / пауза", "Изменить скорость · ${notePlayer.speed}×",
                        if (auto) "Отключить автопереход" else "Включить автопереход", "Остановить")) { _, i ->
                        when(i) {
                            0 -> notePlayer.toggleActive()
                            1 -> { notePlayer.cycleSpeed(); toast("Скорость ${notePlayer.speed}×") }
                            2 -> appearance.edit().putBoolean("autoplay", !auto).apply()
                            3 -> stopPlayback()
                        }
                    }.show()
                true
            }
            menu.add("Переслать несколько").setOnMenuItemClickListener {
                val items = messages.filter { it.mediaKind == null }
                val chosen = BooleanArray(items.size)
                AlertDialog.Builder(this@ChatConversationActivity).setTitle("Выберите сообщения")
                    .setMultiChoiceItems(items.map { it.body.take(80) }.toTypedArray(), chosen) { _, i, value -> chosen[i] = value }
                    .setPositiveButton("Поделиться") { _, _ ->
                        val body = items.filterIndexed { i, _ -> chosen[i] }.joinToString("\n") { "${it.sender}: ${it.body}" }
                        if (body.isNotBlank() && body.length < 100000) startActivity(Intent.createChooser(
                            Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, body), "Переслать"))
                        else toast("Выберите от 1 до 99 999 символов")
                    }.setNegativeButton("Отмена", null).show()
                true
            }
            menu.add("По дате и типу").setOnMenuItemClickListener {
                advancedSearch()
                true
            }
            menu.add("Закрепить заметку").setOnMenuItemClickListener {
                val note = EditText(this@ChatConversationActivity).apply { hint = "Текст заметки" }
                AlertDialog.Builder(this@ChatConversationActivity).setTitle("Личная заметка").setView(note)
                    .setPositiveButton("Закрепить") { _,_ ->
                        if (note.text.isNotBlank()) {
                            val item = DemoMessage("Заметка",note.text.toString(),true,currentMessageTime())
                            messages.add(item)
                            pinnedMessages.add(item)
                            currentPinnedIndex = pinnedMessages.lastIndex
                            persistHistory()
                            renderMessages()
                        }
                    }.setNegativeButton("Отмена",null).show()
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
                        (messages + trash).mapNotNullTo(discardAttachments) { it.attachment }
                        trash.clear()
                        letters.clear()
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

    // Кнопка композера переключает системную клавиатуру и встроенный выбор вложений.
    private fun toggleEmojiStickerPanel() {
        if (emojiStickerPanel.visibility == View.VISIBLE) {
            showKeyboard()
        } else {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
                .hideSoftInputFromWindow(messageInput.windowToken, 0)
            emojiStickerPanel.visibility = View.VISIBLE
            messageStickerButton.setIconResource(R.drawable.ic_action_keyboard)
            showPickerPage(currentPickerPage)
        }
    }

    private fun hidePicker() {
        emojiStickerPanel.visibility = View.GONE
        messageStickerButton.setIconResource(R.drawable.ic_action_smile)
    }

    private fun showKeyboard() {
        hidePicker()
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
        pickerSearchInput.hint = "Поиск эмодзи"
        buildPickerCategories()
        renderCurrentPickerPage()
    }

    private fun renderCurrentPickerPage() {
        pickerContent.removeAllViews()
        when (currentPickerPage) {
            PickerPage.EMOJI -> renderEmojiPicker()
            PickerPage.STICKERS -> renderStickerPicker()
        }
    }

    // Категории оформлены короткими символами, чтобы верхняя строка оставалась компактной.
    private fun buildPickerCategories() {
        pickerCategories.removeAllViews()
        val categories = if (currentPickerPage == PickerPage.EMOJI) {
            listOf("◷" to "recent", "☺" to "all", "😄" to "faces", "🐱" to "animals",
                "🍎" to "food", "⚽" to "activities", "♡" to "symbols", "👨‍💻" to "developer_emoji_png", "⛏️" to "font_minecraft_png")
        } else listOf("◷" to "recent") + stickerCatalog.keys.map { "" to it }
        categories.forEach { (label, category) ->
            val selected = if (currentPickerPage == PickerPage.EMOJI) currentEmojiCategory == category
                else currentStickerPack == category
            val preview = if (currentPickerPage == PickerPage.STICKERS) stickerCatalog[category]?.firstOrNull()
                else customEmojiAssets(category).firstOrNull()
            val categoryTitle = when (category) {
                "recent" -> "Недавние"
                "all" -> "Все эмодзи"
                "faces" -> "Лица и эмоции"
                "animals" -> "Животные"
                "food" -> "Еда"
                "activities" -> "Занятия"
                "symbols" -> "Символы"
                else -> preview?.let(::stickerPackTitle) ?: category
            }
            val categoryView = if (preview != null) {
                ImageView(this).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setPadding(dp(6), dp(6), dp(6), dp(6))
                    setImageDrawable(loadStickerDrawable(preview, dp(36), animate = false))
                }
            } else TextView(this).apply {
                text = label
                textSize = 21f
                gravity = Gravity.CENTER
                setTextColor(getColor(R.color.text_primary))
            }
            categoryView.contentDescription = categoryTitle
            categoryView.isSelected = selected
            if (selected) categoryView.setBackgroundResource(R.drawable.bg_circle_surface)
            categoryView.setOnClickListener {
                if (currentPickerPage == PickerPage.EMOJI) currentEmojiCategory = category
                else currentStickerPack = category
                if (pickerSearchInput.text.isNotEmpty()) pickerSearchInput.text.clear()
                buildPickerCategories()
                renderCurrentPickerPage()
            }
            pickerCategories.addView(categoryView, LinearLayout.LayoutParams(dp(42), dp(44)))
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
        val query = pickerSearchInput.text.toString().trim()
        val base = when {
            query.isNotEmpty() -> allEmojis + customEmojiCatalog.values.flatten()
            currentEmojiCategory == "recent" -> recentItems("emoji")
            currentEmojiCategory in customEmojiCatalog -> customEmojiAssets(currentEmojiCategory)
            else -> emojiCategories[currentEmojiCategory] ?: allEmojis
        }
        val emojis = base.filter { query.isBlank() || emojiMatches(it, query) }
        showPickerGrid(emojis, 7, if (query.isBlank()) "Здесь появятся недавние эмодзи" else "Эмодзи не найдены") { item ->
            val cell = if (item.startsWith("emojis/")) {
                ImageView(this).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setPadding(dp(7), dp(7), dp(7), dp(7))
                    setImageDrawable(loadStickerDrawable(item, dp(36), animate = false))
                    contentDescription = item.substringAfterLast('/').substringBeforeLast('.')
                }
            } else TextView(this).apply {
                text = item
                textSize = 24f
                gravity = Gravity.CENTER
            }
            cell.layoutParams = android.widget.AbsListView.LayoutParams(-1, dp(47))
            cell
        }.apply {
            setOnItemClickListener { _, _, index, _ ->
                val item = emojis[index]
                rememberPickerItem("emoji", item)
                insertPickerText(if (item.startsWith("emojis/")) customEmojiMarker(item) else item)
            }
        }
    }

    private fun renderStickerPicker() {
        val names = if (currentStickerPack == "recent") recentItems("stickers")
            else stickerCatalog[currentStickerPack].orEmpty()
        showPickerGrid(names, 3, "Здесь появятся недавние стикеры") { name ->
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = android.widget.AbsListView.LayoutParams(-1, dp(88))
                val reaction = stickerEmojiFor(name)
                contentDescription = "Стикер " + reaction
                addView(ImageView(this@ChatConversationActivity).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setImageDrawable(loadStickerDrawable(name, dp(70), animate = false))
                }, LinearLayout.LayoutParams(dp(72), dp(68)))
                addView(TextView(this@ChatConversationActivity).apply {
                    text = reaction
                    gravity = Gravity.CENTER
                    textSize = 12f
                })
            }
        }.setOnItemClickListener { _, _, index, _ -> sendSticker(names[index]) }
    }

    private fun showPickerGrid(items: List<String>, columns: Int, empty: String,
                               createCell: (String) -> View): android.widget.GridView {
        val grid = android.widget.GridView(this).apply {
            numColumns = columns
            stretchMode = android.widget.GridView.STRETCH_COLUMN_WIDTH
            adapter = object : android.widget.BaseAdapter() {
                override fun getCount() = items.size
                override fun getItem(position: Int) = items[position]
                override fun getItemId(position: Int) = position.toLong()
                override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup) =
                    createCell(getItem(position))
            }
        }
        if (items.isEmpty()) pickerContent.addView(TextView(this).apply {
            text = empty
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.text_secondary))
            setPadding(dp(16), dp(22), dp(16), dp(16))
        }, FrameLayout.LayoutParams(-1, -2))
        else pickerContent.addView(grid, FrameLayout.LayoutParams(-1, -1))
        return grid
    }

    private fun recentItems(category: String) =
        JSONArray(pickerPreferences.getString(category, "[]")).strings()

    private fun rememberPickerItem(category: String, item: String) {
        val items = (listOf(item) + recentItems(category)).distinct().take(24)
        pickerPreferences.edit().putString(category, JSONArray(items).toString()).apply()
    }

    private fun emojiMatches(emoji: String, query: String): Boolean {
        if (emoji.contains(query, ignoreCase = true)) return true
        val names = when (emoji) {
            "😀", "😃", "😄", "🙂", "😊" -> "улыбка радость smile happy"
            "😂", "🤣", "😅" -> "смех смешно laugh"
            "❤️", "💔", "😍", "🥰", "😘" -> "сердце любовь heart love"
            "😭", "🥲" -> "слёзы грусть печаль cry sad"
            "👍", "👎" -> "палец нравится thumb like"
            "🔥" -> "огонь fire"
            "🎉", "🥳" -> "праздник birthday party"
            "❄️" -> "снег снежинка snow"
            "☕" -> "кофе чай coffee"
            "🐱" -> "кот кошка cat"
            "🐶" -> "собака пёс dog"
            else -> ""
        }
        val unicode = emoji.takeUnless { it.startsWith("emojis/") }
            ?.let { Character.getName(it.codePointAt(0)) }.orEmpty()
        return (names + " " + unicode).contains(query, ignoreCase = true)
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

    private fun customEmojiAssets(pack: String) = customEmojiCatalog[pack].orEmpty()

    private fun packAssets(pack: String) = stickerCatalog[pack].orEmpty()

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
            val drawable = if (customEmojiAssets(assetPath.substringAfter('/').substringBefore('/')).contains(assetPath))
                loadStickerDrawable(assetPath, sizePx, animate = false) else null
            if (drawable != null) {
                drawable.setBounds(0, 0, sizePx, sizePx)
                result.setSpan(android.text.style.ImageSpan(drawable, android.text.style.ImageSpan.ALIGN_BOTTOM), start, end + 2, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            scanFrom = end + 2
        }
        return result
    }
    private fun insertPickerText(value: String) {
        val input = messageInput.text
        BaseInputConnection.removeComposingSpans(input)
        val selectionStart = messageInput.selectionStart.takeIf { it >= 0 } ?: input.length
        val selectionEnd = messageInput.selectionEnd.takeIf { it >= 0 } ?: selectionStart
        var start = minOf(selectionStart, selectionEnd).coerceIn(0, input.length)
        var end = maxOf(selectionStart, selectionEnd).coerceIn(start, input.length)
        // Android сообщает смежные ImageSpan даже для курсора без выделения.
        // Расширяем диапазон только при фактическом пересечении с эмодзи.
        input.getSpans(start, end, android.text.style.ImageSpan::class.java).forEach { span ->
            val spanStart = input.getSpanStart(span)
            val spanEnd = input.getSpanEnd(span)
            if (spanStart < end && spanEnd > start) {
                if (start == end) {
                    start = spanEnd
                    end = spanEnd
                } else {
                    start = minOf(start, spanStart)
                    end = maxOf(end, spanEnd)
                }
            }
        }
        input.replace(start, end, formatCustomEmojiText(value, dp(28)))
        messageInput.setSelection((start + value.length).coerceAtMost(input.length))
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
        rememberPickerItem("stickers", assetPath)
        messages.add(DemoMessage("Вы", "", true, currentMessageTime(), "Я", replyTo = replyingToMessage,
            mediaKind = "sticker", mediaSource = assetPath, stickerEmoji = stickerEmojiFor(assetPath)))
        clearReplyPreview()
        persistHistory()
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

    private fun currentMessageTime(): String =
        java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())

    private fun loadStickerDrawable(assetPath: String, maxSize: Int, animate: Boolean = true): android.graphics.drawable.Drawable? = runCatching {
        val source = ImageDecoder.createSource(assets, assetPath)
        ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
            val ratio = minOf(maxSize.toFloat() / info.size.width, maxSize.toFloat() / info.size.height, 1f)
            decoder.setTargetSize((info.size.width * ratio).toInt().coerceAtLeast(1), (info.size.height * ratio).toInt().coerceAtLeast(1))
        }.also {
            if (animate && it is AnimatedImageDrawable && motion != Motion.SAVER) {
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
        else -> if (message.style == 3) "Спойлер" else message.body.replace(Regex("\\[\\[emoji:[^]]+]]"), "◉")
    }

    private fun configureRecordingControls() {
        voiceRecordingBar = findViewById(R.id.voiceRecordingBar)
        videoNoteRecordingOverlay = findViewById(R.id.videoNoteRecordingOverlay)
        voiceRecordingTimer = findViewById(R.id.voiceRecordingTimer)
        videoNoteRecordingTimer = findViewById(R.id.videoNoteRecordingTimer)
        voiceRecordingHint = findViewById(R.id.voiceRecordingHint)
        videoRecordingHint = findViewById(R.id.videoNoteRecordingHint)
        recordingLock = findViewById(R.id.recordingLock)
        voiceRecordingSend = findViewById(R.id.voiceRecordingSend)
        videoNoteRecordingSend = findViewById(R.id.videoNoteSend)
        recordingWave = findViewById(R.id.voiceRecordingWave)
        recordingStop = findViewById<View>(R.id.voiceRecordingStop).apply {
            setOnClickListener { finishRecording() }
        }
        findViewById<PreviewView>(R.id.videoNotePreview).implementationMode = PreviewView.ImplementationMode.COMPATIBLE

        findViewById<View>(R.id.voiceRecordingCancel).setOnClickListener { cancelRecording() }
        findViewById<View>(R.id.videoNoteCancel).setOnClickListener { cancelRecording() }
        recordingLock.setOnClickListener { lockRecording() }
        voiceRecordingSend.setOnClickListener { finishRecording(sendNow = true) }
        videoNoteRecordingSend.setOnClickListener { finishRecording(sendNow = true) }

        updateRecordingIcon()
        voiceButton.setOnClickListener { if (!recordingActive) toggleRecordingMode() }
        voiceButton.setOnLongClickListener {
            if (!recordingActive && !recordingReview && !isBlocked) {
                startRecording()
                lockRecording()
            }
            true
        }
        onBackPressedDispatcher.addCallback(this) {
            when {
                recordingActive -> cancelRecording()
                emojiStickerPanel.visibility == View.VISIBLE -> hidePicker()
                else -> finish()
            }
        }
        voiceButton.setOnTouchListener { _, event -> handleRecordingTouch(event) }
    }

    private fun handleRecordingTouch(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (recordingActive || recordingReview || isBlocked) return true
                recordingPointer = event.getPointerId(0)
                initialTouchX = event.rawX
                initialTouchY = event.rawY
                touchX = initialTouchX
                touchY = initialTouchY
                holdTriggered = false
                voiceButton.parent.requestDisallowInterceptTouchEvent(true)
                voiceButton.isPressed = true
                pendingHold = Runnable {
                    pendingHold = null
                    holdTriggered = true
                    startRecording()
                    if (touchY < initialTouchY || touchX < initialTouchX) updateRecordingGesture()
                }.also { recordingHandler.postDelayed(it, 280L) }
            }
            MotionEvent.ACTION_MOVE -> {
                val index = event.findPointerIndex(recordingPointer)
                if (index >= 0) {
                    touchX = event.getRawX(index)
                    touchY = event.getRawY(index)
                    updateRecordingGesture()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val index = event.actionIndex
                if (event.getPointerId(index) != recordingPointer) return true
                touchX = event.getRawX(index)
                touchY = event.getRawY(index)
                updateRecordingGesture()
                releaseRecordingPointer()
                if (recordingActive && !recordingLocked) {
                    finishRecording()
                } else if (!holdTriggered) {
                    val slop = ViewConfiguration.get(this).scaledTouchSlop
                    if (kotlin.math.abs(touchX - initialTouchX) <= slop &&
                        kotlin.math.abs(touchY - initialTouchY) <= slop
                    ) voiceButton.performClick()
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                releaseRecordingPointer()
                if (recordingActive && !recordingLocked) cancelRecording()
            }
        }
        return true
    }

    private fun releaseRecordingPointer() {
        recordingPointer = -1
        pendingHold?.let(recordingHandler::removeCallbacks)
        pendingHold = null
        voiceButton.isPressed = false
        voiceButton.parent.requestDisallowInterceptTouchEvent(false)
    }

    private fun updateRecordingGesture() {
        if (!recordingActive || recordingLocked) return
        val up = (initialTouchY - touchY).coerceAtLeast(0f)
        val left = (initialTouchX - touchX).coerceAtLeast(0f)
        val lockDistance = dp(52)
        if (up >= lockDistance && up >= left * 0.7f) {
            lockRecording()
            return
        }
        if (left >= dp(96)) {
            cancelRecording()
            return
        }
        if (motion == Motion.ALL && ValueAnimator.areAnimatorsEnabled()) {
            val progress = (up / lockDistance).coerceIn(0f, 1f)
            recordingLock.animate().cancel()
            recordingLock.alpha = 1f
            recordingLock.translationY = dp(12) * (1f - progress)
            val scale = 0.94f + 0.14f * progress
            recordingLock.scaleX = scale
            recordingLock.scaleY = scale
        }
    }

    private fun toggleRecordingMode() {
        if (recordingActive || recordingReview) return
        videoNoteMode = !videoNoteMode
        updateRecordingIcon()
        updateComposerActions()
        toast(if (videoNoteMode) "Режим видеокружка" else "Режим голосового сообщения")
    }

    private fun updateRecordingIcon() {
        voiceButton.setIconResource(if (videoNoteMode) R.drawable.ic_action_camera else R.drawable.ic_action_mic)
        cameraSwitch.contentDescription = getString(if (preferFrontCamera) R.string.recording_switch_to_rear else R.string.recording_switch_to_front)
        voiceButton.contentDescription = if (videoNoteMode) "Удерживайте для записи видеокружка" else "Удерживайте для записи голосового"
    }

    private fun startRecording() {
        val missing = missingNotePermissions(videoNoteMode)
        if (missing.isNotEmpty()) {
            releaseRecordingPointer()
            videoPermissionRequested = videoNoteMode
            requestCapturePermissions.launch(missing)
            return
        }
        stopPlayback()
        hidePicker()
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(messageInput.windowToken, 0)
        recordingActive = true
        finishingCapture = false
        sendOnFinalize = false
        recordingLocked = false
        recordingIsVideoNote = videoNoteMode
        messageInput.isEnabled = false
        findViewById<View>(R.id.messageAttach).isEnabled = false
        messageStickerButton.isEnabled = false
        cameraSwitch.isEnabled = false
        recordingWave.reset(motion == Motion.ALL)
        recordingWave.visibility = View.INVISIBLE
        voiceRecordingHint.visibility = View.VISIBLE
        voiceRecordingHint.setText(R.string.recording_starting)
        videoRecordingHint.setText(R.string.recording_starting)
        voiceRecordingTimer.text = "0:00"
        videoNoteRecordingTimer.text = "0:00"
        setCaptureActionsEnabled(false)
        recordingLock.isClickable = true
        recordingLock.setIconResource(R.drawable.ic_recording_lock_open)
        recordingLock.iconTint = ColorStateList.valueOf(getColor(R.color.text_primary))
        recordingLock.backgroundTintList = ColorStateList.valueOf(getColor(R.color.surface_secondary))
        recordingLock.contentDescription = getString(R.string.recording_lock)
        setRecordingSurfaceVisible(if (recordingIsVideoNote) videoNoteRecordingOverlay else voiceRecordingBar, true)
        setRecordingSurfaceVisible(recordingLock, true)
        voiceButton.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)

        val preview = if (recordingIsVideoNote) findViewById<PreviewView>(R.id.videoNotePreview) else null
        noteCapture.start(recordingIsVideoNote, preferFrontCamera, preview, onStart = {
            setCaptureActionsEnabled(true)
            voiceRecordingHint.visibility = View.GONE
            recordingWave.visibility = View.VISIBLE
            videoRecordingHint.setText(if (recordingLocked) R.string.recording_locked else R.string.recording_swipe_to_lock)
            updateRecordingTimer()
        }, onFinish = ::onCaptureFinished)
    }

    private fun setCaptureActionsEnabled(enabled: Boolean) {
        recordingStop.isEnabled = enabled
        voiceRecordingSend.isEnabled = enabled
        videoNoteRecordingSend.isEnabled = enabled
    }

    private val recordingTimerTick = Runnable { if (recordingActive && !finishingCapture) updateRecordingTimer() }

    private fun updateRecordingTimer() {
        val elapsed = noteCapture.elapsedMs
        if (elapsed >= (if (recordingIsVideoNote) 60_000L else 180_000L)) {
            finishRecording()
            return
        }
        val seconds = elapsed / 1000
        val label = "%d:%02d".format(seconds / 60, seconds % 60)
        voiceRecordingTimer.text = label
        videoNoteRecordingTimer.text = label
        if (!recordingIsVideoNote) recordingWave.addSample(noteCapture.amplitude())
        recordingHandler.postDelayed(recordingTimerTick, RecordingWaveformView.SAMPLE_MS)
    }

    private fun lockRecording() {
        if (!recordingActive || recordingLocked) return
        recordingLocked = true
        recordingLock.setIconResource(R.drawable.ic_recording_lock_closed)
        recordingLock.iconTint = ColorStateList.valueOf(getColor(R.color.on_accent))
        recordingLock.backgroundTintList = ColorStateList.valueOf(getColor(R.color.navigation_active))
        recordingLock.contentDescription = getString(R.string.recording_locked)
        recordingLock.isClickable = false
        voiceRecordingHint.setText(R.string.recording_locked)
        videoRecordingHint.setText(R.string.recording_locked)
        recordingLock.animate().cancel()
        recordingLock.alpha = 1f
        if (motion == Motion.ALL && ValueAnimator.areAnimatorsEnabled()) {
            recordingLock.scaleX = 1.14f
            recordingLock.scaleY = 1.14f
            recordingLock.animate().scaleX(1f).scaleY(1f).translationY(0f)
                .setDuration(220L).setInterpolator(DecelerateInterpolator()).start()
        }
        recordingLock.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }

    private fun setRecordingSurfaceVisible(view: View, visible: Boolean, animate: Boolean = true) {
        view.animate().cancel()
        val motionMode = motion
        if (!animate || motionMode == Motion.SAVER || !ValueAnimator.areAnimatorsEnabled()) {
            view.alpha = 1f
            view.translationY = 0f
            view.scaleX = 1f
            view.scaleY = 1f
            view.visibility = if (visible) View.VISIBLE else View.GONE
            return
        }
        val offset = if (motionMode == Motion.ALL && view !== videoNoteRecordingOverlay) dp(10).toFloat() else 0f
        if (visible) {
            view.alpha = 0f
            view.translationY = offset
            view.scaleX = 1f
            view.scaleY = 1f
            view.visibility = View.VISIBLE
            view.animate().alpha(1f).translationY(0f)
                .setDuration(180L).setInterpolator(recordingEasing).start()
        } else if (view.visibility == View.VISIBLE) {
            view.animate().alpha(0f).translationY(offset)
                .setDuration(130L).setInterpolator(recordingEasing)
                .withEndAction { view.visibility = View.GONE }
                .start()
        }
    }

    private fun finishRecording(sendNow: Boolean = false) {
        if (!recordingActive || finishingCapture) return
        finishingCapture = true
        sendOnFinalize = sendNow
        setCaptureActionsEnabled(false)
        recordingHandler.removeCallbacks(recordingTimerTick)
        noteCapture.finish()
    }

    private fun onCaptureFinished(captured: CapturedNote?) {
        val sendNow = sendOnFinalize
        resetRecording()
        if (captured == null) {
            toast(getString(R.string.recording_failed))
            return
        }
        if (sendNow) {
            sendRecordedNote(captured)
            return
        }
        val video = captured.video
        val note = recordedMessage(captured, Uri.fromFile(captured.file))
        val preview = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(12), dp(20), dp(12))
            if (video) addView(createVideoNoteView(note, preview = true), LinearLayout.LayoutParams(dp(164), dp(164)))
            else addView(createVoiceNoteView(note, preview = true), LinearLayout.LayoutParams(-1, -2))
        }
        recordingReview = true
        previewDialog = AlertDialog.Builder(this)
            .setTitle(if (video) "Видеокружок" else "Голосовое сообщение")
            .setView(preview)
            .setNegativeButton("Удалить", null)
            .setPositiveButton("Отправить") { _, _ ->
                stopPlayback()
                sendRecordedNote(captured)
            }
            .setOnDismissListener {
                stopPlayback()
                captured.file.delete()
                recordingReview = false
                previewDialog = null
            }
            .show()
    }

    private fun recordedMessage(note: CapturedNote, uri: Uri?, attachment: String? = null, size: Long = note.file.length()) =
        DemoMessage("Вы", "", true, currentMessageTime(), replyTo = replyingToMessage,
            mediaKind = if (note.video) "video_note" else "voice", durationSeconds = note.durationMs / 1000f,
            peaks = if (note.video) "" else recordingWave.snapshot(),
            fileSizeLabel = android.text.format.Formatter.formatShortFileSize(this, size),
            mediaUri = uri, fileMimeType = note.mime, fileName = note.displayName, attachment = attachment)

    private fun sendRecordedNote(note: CapturedNote) {
        if (isBlocked) {
            note.file.delete()
            return
        }
        try {
            val file = storage.saveRecording(chatId, note)
            messages.add(recordedMessage(note, storage.attachmentUri(chatId, file.key, file.name), file.key, file.size))
            clearReplyPreview()
            persistHistory()
            renderMessages()
        } catch (_: Exception) {
            note.file.delete()
            toast(getString(R.string.recording_save_failed))
        }
    }

    private fun cancelRecording() {
        if (!recordingActive) return
        resetRecording()
        toast("Запись удалена")
    }

    private fun resetRecording(animate: Boolean = true) {
        noteCapture.cancel()
        recordingActive = false
        finishingCapture = false
        recordingLocked = false
        recordingHandler.removeCallbacks(recordingTimerTick)
        releaseRecordingPointer()
        setRecordingSurfaceVisible(voiceRecordingBar, false, animate)
        setRecordingSurfaceVisible(videoNoteRecordingOverlay, false, animate)
        setRecordingSurfaceVisible(recordingLock, false, animate)
        messageInput.isEnabled = true
        findViewById<View>(R.id.messageAttach).isEnabled = true
        messageStickerButton.isEnabled = true
        cameraSwitch.isEnabled = true
        updateRecordingIcon()
    }

    private fun createVoiceNoteView(message: DemoMessage, preview: Boolean = false): View {
        val duration = message.durationSeconds ?: 1f
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val play = TextView(this).apply {
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.on_accent))
            setBackgroundResource(R.drawable.bg_circle_accent)
        }
        play.background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(0xff479ee6.toInt())
        }
        play.setTextColor(android.graphics.Color.WHITE)
        row.addView(play, LinearLayout.LayoutParams(dp(48), dp(48)))
        val timeline = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), 0, 0, 0)
        }
        val seek = VoiceTimeline(this, message.peaks).apply {
            max = (duration * 1000f).toInt()
            contentDescription = "Позиция воспроизведения"
        }
        val time = TextView(this).apply {
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(dp(10), 0, 0, 0)
        }
        timeline.addView(seek, LinearLayout.LayoutParams(-1, dp(36)))
        timeline.addView(time)
        row.addView(timeline, LinearLayout.LayoutParams(0, -2, 1f))
        val uri = message.mediaUri
        val draw: (Float, Boolean) -> Unit = { elapsed, playing ->
            play.text = if (playing) "Ⅱ" else "▶"
            play.contentDescription = if (playing) "Пауза" else "Воспроизвести сообщение"
            time.text = if (elapsed > 0) "${formatDuration(elapsed)} / ${formatDuration(duration)}"
                else formatDuration(duration) + when {
                    uri == null -> " · Демо"
                    message.fileSizeLabel == "Файл" -> ""
                    else -> " · " + message.fileSizeLabel
                }
            seek.progress = (elapsed * 1000f).toInt()
        }
        val seekTo: (Float) -> Unit
        if (uri != null) {
            val controls = notePlayer.Controls(uri, null, draw)
            if (!preview) {
                voices[message.id] = controls
                controls.completed = {
                    val index = messages.indexOfFirst { it.id == message.id }
                    if (index >= 0 && appearance.getBoolean("autoplay", true))
                        messages.getOrNull(index + 1)?.let { voices[it.id]?.toggle() }
                }
            }
            play.setOnClickListener {
                playback?.stop()
                playback = null
                controls.toggle()
            }
            seekTo = controls::seek
        } else {
            val demo = DemoPlayback(duration, draw)
            play.setOnClickListener { demo.toggle() }
            seekTo = demo::seek
        }
        if (!preview) play.setOnLongClickListener { showMessageActions(play, message); true }
        seek.onSeek(seekTo)
        return row
    }

    private fun createVideoNoteView(message: DemoMessage, preview: Boolean = false): View {
        val duration = message.durationSeconds ?: 1f
        val circle = FrameLayout(this).apply {
            background = getDrawable(R.drawable.bg_avatar)
            clipToOutline = true
            isFocusable = true
        }
        val progress = CircularProgressIndicator(this).apply {
            indicatorSize = dp(154)
            trackThickness = dp(3)
            max = 1000
            setIndicatorColor(getColor(R.color.navigation_active))
            trackColor = getColor(R.color.outline)
        }
        val uri = message.mediaUri
        val texture = if (uri != null) TextureView(this).also {
            circle.addView(it, FrameLayout.LayoutParams(-1, -1))
        } else null
        circle.addView(progress, FrameLayout.LayoutParams(-1, -1))
        val icon = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 28f
            setTextColor(getColor(R.color.avatar_foreground))
        }
        circle.addView(icon, FrameLayout.LayoutParams(-1, -1))
        val time = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 12f
            setTextColor(getColor(R.color.avatar_foreground))
        }
        circle.addView(time, FrameLayout.LayoutParams(-1, dp(30), Gravity.BOTTOM).apply {
            bottomMargin = dp(15)
        })
        val draw: (Float, Boolean) -> Unit = { elapsed, playing ->
            icon.text = if (playing) { if (uri == null) "Ⅱ" else "" } else "▶"
            if (uri != null) {
                val contrast = getColor(R.color.white)
                icon.setTextColor(contrast)
                time.setTextColor(contrast)
                icon.setShadowLayer(dp(4).toFloat(), 0f, 0f, android.graphics.Color.BLACK)
                time.setShadowLayer(dp(4).toFloat(), 0f, 0f, android.graphics.Color.BLACK)
            }
            time.text = (if (uri == null) "Демо · " else "") + formatDuration(if (elapsed == 0f) duration else elapsed)
            circle.contentDescription = if (playing) "Пауза" else "Воспроизвести кружок"
            progress.progress = (elapsed / duration * 1000f).toInt()
        }
        if (uri != null) {
            val controls = notePlayer.Controls(uri, texture, draw)
            circle.setOnClickListener {
                playback?.stop()
                playback = null
                controls.toggle()
            }
        } else {
            val demo = DemoPlayback(duration, draw)
            circle.setOnClickListener { demo.toggle() }
        }
        if (!preview) circle.setOnLongClickListener { showMessageActions(circle, message); true }
        return circle
    }

    private fun stopPlayback() {
        notePlayer.stop()
        playback?.stop()
        playback = null
    }

    private inner class DemoPlayback(private val duration: Float, private val draw: (Float, Boolean) -> Unit) {
        private var position = 0f
        private var startedAt = 0L
        private var playing = false
        private val tick = object : Runnable {
            override fun run() {
                position = (SystemClock.elapsedRealtime() - startedAt) / 1000f
                if (position >= duration) {
                    stopPlayback()
                } else {
                    draw(position, true)
                    recordingHandler.postDelayed(this, 50)
                }
            }
        }

        init { draw(0f, false) }

        fun toggle() {
            if (playing) {
                playing = false
                recordingHandler.removeCallbacks(tick)
                draw(position, false)
            } else {
                if (playback !== this) {
                    stopPlayback()
                    playback = this
                }
                if (position >= duration) position = 0f
                playing = true
                startedAt = SystemClock.elapsedRealtime() - (position * 1000f).toLong()
                tick.run()
            }
        }

        fun seek(seconds: Float) {
            position = seconds.coerceIn(0f, duration)
            startedAt = SystemClock.elapsedRealtime() - (position * 1000f).toLong()
            draw(position, playing)
        }

        fun stop() {
            recordingHandler.removeCallbacks(tick)
            position = 0f
            playing = false
            draw(0f, false)
        }
    }

    private fun formatDuration(duration: Float): String {
        val totalTenths = (duration * 10).toInt().coerceAtLeast(0)
        return "%02d:%02d".format(totalTenths / 600, (totalTenths / 10) % 60)
    }

    private fun showAttachmentOptions() {
        if (importingAttachments) return toast("Дождитесь загрузки текущих файлов")
        val pickerActions = listOf(
            StyledActionSheet.Action(
                title = "Фото и видео",
                subtitle = "Выбрать до 10 элементов",
                icon = R.drawable.ic_action_camera,
                onClick = { openContentPicker("image/*", "video/*") }
            ),
            StyledActionSheet.Action(
                title = "Файлы",
                subtitle = "Документы и другие вложения · до 50 МБ на файл",
                icon = R.drawable.ic_action_attach,
                onClick = { openContentPicker("*/*") }
            )
        )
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
        StyledActionSheet.show(activity = this, title = "Прикрепить", actions = pickerActions + recent)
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

    private fun openContentPicker(vararg mimeTypes: String) {
        try {
            attachmentPicker.launch(arrayOf(*mimeTypes))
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
        val peaks: String = "",
        val fileSizeLabel: String = "Файл",
        val fileMimeType: String? = null,
        val durationSeconds: Float? = null,
        val id: String = UUID.randomUUID().toString(),
        val attachment: String? = null,
        val revisions: MutableList<String> = mutableListOf(),
        val expires: Long = 0,
        val silent: Boolean = false,
        val style: Int = 0,
        val options: List<String> = emptyList(),
        var vote: Int = -1,
        var deletedIndex: Int = -1,
        val album: String? = null,
        val created23: Long = System.currentTimeMillis()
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
