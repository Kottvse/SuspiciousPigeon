package com.kottvse.suspiciouspigeon.chats

import android.animation.ValueAnimator
import android.view.TextureView
import androidx.camera.view.PreviewView
import android.content.res.ColorStateList
import android.view.HapticFeedbackConstants
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.BaseInputConnection
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import android.net.Uri
import android.widget.SeekBar
import com.google.android.material.progressindicator.CircularProgressIndicator
import kotlinx.coroutines.launch
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.kottvse.suspiciouspigeon.R
import androidx.core.widget.doAfterTextChanged
import com.kottvse.suspiciouspigeon.ui.FullscreenTextEditor
import com.kottvse.suspiciouspigeon.settings.Motion
import com.kottvse.suspiciouspigeon.settings.motion
import org.json.JSONArray
import com.google.android.material.button.MaterialButton

internal class ChatComposerMedia(
    private val host: AppCompatActivity,
    private val isBlocked: () -> Boolean,
    private val sendSticker: (String) -> Unit,
    private val sendRecordedNote: (CapturedNote) -> Unit,
    private val updateComposerActions: (() -> Unit)? = null,
    private val reviewAction: String = "Отправить",
    private val onRecordingChanged: (Boolean) -> Unit = {}
) {
    private lateinit var root: View
    private lateinit var activeInput: () -> EditText
    private val messageInput get() = activeInput()
    private fun <T : View> findViewById(id: Int): T = requireNotNull(root.findViewById(id))
    private fun dp(value: Int) = (value * host.resources.displayMetrics.density + 0.5f).toInt()
    private fun toast(value: String) = Toast.makeText(host, value, Toast.LENGTH_SHORT).show()

    private lateinit var voiceButton: MaterialButton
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
    var videoNoteMode = false
    var recordingActive = false
        private set
    private var recordingReview = false
    private var playback: DemoPlayback? = null
    private var previewDialog: AlertDialog? = null
    private var recordingLocked = false
    private var recordingIsVideoNote = false
    private val noteCapture by lazy { ChatNoteCapture(host) }
    private val notePlayer by lazy { ChatNotePlayer(host) { toast(host.getString(R.string.recording_play_failed)) } }
    private val cameraPreferences by lazy { host.getSharedPreferences("chat_capture", android.content.Context.MODE_PRIVATE) }
    private var preferFrontCamera = true
    private var finishingCapture = false
    private var sendOnFinalize = false
    private lateinit var recordingWave: RecordingWaveformView
    private lateinit var recordingStop: View
    private lateinit var cameraSwitch: View
    private var videoPermissionRequested = false
    private val requestCapturePermissions = host.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val message = if (host.missingNotePermissions(videoPermissionRequested).isEmpty()) R.string.recording_permission_ready
            else if (videoPermissionRequested) R.string.recording_permit_video else R.string.recording_permit_audio
        toast(host.getString(message))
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
    private val pickerPreferences by lazy { host.getSharedPreferences("chat_picker", android.content.Context.MODE_PRIVATE) }
    private val stickerCatalog by lazy { imageAssetsUnder("stickers").groupBy(::stickerPackFor) }
    private val customEmojiCatalog by lazy {
        listOf("developer_emoji_png", "font_minecraft_png").associateWith { imageAssetsUnder("emojis/$it") }
    }
    private var currentStickerPack = "recent"
    private enum class PickerPage { EMOJI, STICKERS }

    // Чаты и собственные каналы используют одну строку ввода. У статьи своя панель форматирования.
    fun bindMessageRow(view: View, input: EditText, onSend: () -> Unit, onAttach: () -> Unit) {
        bind(view) { input }
        findViewById<View>(R.id.messageSend).setOnClickListener { onSend() }
        findViewById<View>(R.id.messageAttach).setOnClickListener {
            hidePicker()
            onAttach()
        }
        findViewById<View>(R.id.messageExpand).setOnClickListener {
            FullscreenTextEditor.show(host, input.hint.toString(), input.text.toString(), "Введите текст") {
                input.setText(formatCustomEmojiText(it, dp(28)))
                input.setSelection(input.length())
            }
        }
        input.doAfterTextChanged { refreshMessageRow() }
        refreshMessageRow()
    }

    private fun refreshMessageRow() {
        val hasText = messageInput.text.isNotBlank()
        findViewById<View>(R.id.messageSend).visibility = if (hasText) View.VISIBLE else View.GONE
        showControls(!hasText)
        messageInput.post {
            findViewById<View>(R.id.messageExpand).visibility =
                if (messageInput.lineCount >= messageInput.maxLines) View.VISIBLE else View.GONE
        }
    }

    fun bind(view: View, input: () -> EditText) {
        root = view
        activeInput = input
        preferFrontCamera = cameraPreferences.getBoolean("front", true)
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
        if (recentItems("emoji").isEmpty()) currentEmojiCategory = "all"
        if (recentItems("stickers").isEmpty()) currentStickerPack = stickerCatalog.keys.firstOrNull() ?: "recent"
        buildPickerCategories()
        pickerSearchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = renderCurrentPickerPage()
            override fun afterTextChanged(s: Editable?) = Unit
        })
        voiceButton = findViewById(R.id.messageVoice)
        cameraSwitch = findViewById<View>(R.id.messageCameraSwitch).apply {
            setOnClickListener {
                preferFrontCamera = !preferFrontCamera
                cameraPreferences.edit().putBoolean("front", preferFrontCamera).apply()
                updateRecordingIcon()
                toast(host.getString(if (preferFrontCamera) R.string.recording_front else R.string.recording_rear))
            }
        }
        messageStickerButton.setOnClickListener { toggleEmojiStickerPanel() }
        messageInput.setOnClickListener {
            if (emojiStickerPanel.visibility == View.VISIBLE) showKeyboard()
        }
        configureRecordingControls()
    }

    fun showControls(visible: Boolean) {
        voiceButton.visibility = if (visible) View.VISIBLE else View.GONE
        cameraSwitch.visibility = if (visible && videoNoteMode) View.VISIBLE else View.GONE
    }

    fun handleBack(): Boolean {
        when {
            recordingActive -> cancelRecording()
            emojiStickerPanel.visibility == View.VISIBLE -> hidePicker()
            else -> return false
        }
        return true
    }

    fun openStickerPack(path: String) {
        host.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(messageInput.windowToken, 0)
        emojiStickerPanel.visibility = View.VISIBLE
        messageStickerButton.setIconResource(R.drawable.ic_action_keyboard)
        currentStickerPack = stickerPackFor(path)
        showPickerPage(PickerPage.STICKERS)
    }

    fun stop() {
        pendingHold?.let(recordingHandler::removeCallbacks)
        pendingHold = null
        previewDialog?.dismiss()
        recordingPointer = -1
        if (recordingActive) resetRecording(animate = false)
        stopPlayback()
    }

    // Кнопка композера переключает системную клавиатуру и встроенный выбор вложений.
    private fun toggleEmojiStickerPanel() {
        if (emojiStickerPanel.visibility == View.VISIBLE) {
            showKeyboard()
        } else {
            (host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                .hideSoftInputFromWindow(messageInput.windowToken, 0)
            emojiStickerPanel.visibility = View.VISIBLE
            messageStickerButton.setIconResource(R.drawable.ic_action_keyboard)
            showPickerPage(currentPickerPage)
        }
    }

    fun hidePicker() {
        emojiStickerPanel.visibility = View.GONE
        messageStickerButton.setIconResource(R.drawable.ic_action_smile)
    }

    private fun showKeyboard() {
        hidePicker()
        messageInput.requestFocus()
        messageInput.post {
            (host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as InputMethodManager)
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
                setTextColor(host.getColor(if (selected) R.color.text_primary else R.color.text_secondary))
                setTypeface(typeface, if (selected) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dp(20).toFloat()
                    setColor(host.getColor(if (selected) R.color.surface_secondary else android.R.color.transparent))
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
                ImageView(host).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setPadding(dp(6), dp(6), dp(6), dp(6))
                    setImageDrawable(loadStickerDrawable(preview, dp(36), animate = false))
                }
            } else TextView(host).apply {
                text = label
                textSize = 21f
                gravity = Gravity.CENTER
                setTextColor(host.getColor(R.color.text_primary))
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
                ImageView(host).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setPadding(dp(7), dp(7), dp(7), dp(7))
                    setImageDrawable(loadStickerDrawable(item, dp(36), animate = false))
                    contentDescription = item.substringAfterLast('/').substringBeforeLast('.')
                }
            } else TextView(host).apply {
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
            LinearLayout(host).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = android.widget.AbsListView.LayoutParams(-1, dp(88))
                val reaction = stickerEmojiFor(name)
                contentDescription = "Стикер " + reaction
                addView(ImageView(host).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setImageDrawable(loadStickerDrawable(name, dp(70), animate = false))
                }, LinearLayout.LayoutParams(dp(72), dp(68)))
                addView(TextView(host).apply {
                    text = reaction
                    gravity = Gravity.CENTER
                    textSize = 12f
                })
            }
        }.setOnItemClickListener { _, _, index, _ -> sendSticker(names[index]) }
    }

    private fun showPickerGrid(items: List<String>, columns: Int, empty: String,
                               createCell: (String) -> View): android.widget.GridView {
        val grid = android.widget.GridView(host).apply {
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
        if (items.isEmpty()) pickerContent.addView(TextView(host).apply {
            text = empty
            gravity = Gravity.CENTER
            setTextColor(host.getColor(R.color.text_secondary))
            setPadding(dp(16), dp(22), dp(16), dp(16))
        }, FrameLayout.LayoutParams(-1, -2))
        else pickerContent.addView(grid, FrameLayout.LayoutParams(-1, -1))
        return grid
    }

    private fun recentItems(category: String) =
        JSONArray(pickerPreferences.getString(category, "[]")).strings()

    fun rememberPickerItem(category: String, item: String) {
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
            host.assets.list(path).orEmpty().forEach { entry ->
                val childPath = "$path/$entry"
                if (entry.substringAfterLast('.', "").lowercase() in setOf("png", "gif", "webp")) result.add(childPath)
                else collect(childPath, depth + 1)
            }
        }
        collect(root, 0)
        return result.sortedWith(compareBy<String>({ it.substringAfterLast('/').substringBeforeLast('.').toIntOrNull() ?: Int.MAX_VALUE }, { it }))
    }

    private fun customEmojiAssets(pack: String) = customEmojiCatalog[pack].orEmpty()

    fun packAssets(pack: String) = stickerCatalog[pack].orEmpty()

    private fun customEmojiMarker(assetPath: String): String = "[[emoji:$assetPath]]"

    fun formatCustomEmojiText(text: CharSequence, sizePx: Int): android.text.SpannableStringBuilder {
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

    fun stickerPackFor(assetPath: String): String = when {
        assetPath.contains("/gnomes_vk/") -> "gnomes_vk"
        assetPath.contains("/hsr_mem_vk/") -> "hsr_mem_vk"
        assetPath.contains("/stan_gravityfalls/") -> "stan_gravityfalls"
        assetPath.contains("/developer_emoji_png/") -> "developer_emoji_png"
        assetPath.contains("/font_minecraft_png/") -> "font_minecraft_png"
        else -> "Le Fantasque"
    }

    fun stickerPackTitle(assetPath: String): String = when (stickerPackFor(assetPath)) {
        "gnomes_vk" -> "Гномы"
        "hsr_mem_vk" -> "HSR мемы"
        "stan_gravityfalls" -> "Стэн и Гравити Фолз"
        "developer_emoji_png" -> "Developer Emoji"
        "font_minecraft_png" -> "Minecraft Emoji"
        else -> "Le Fantasque"
    }
    // Связываем каждую демо-картинку с базовой эмоцией её набора.
    fun stickerEmojiFor(assetPath: String): String = when (assetPath.substringAfterLast('/').substringBefore('.').toIntOrNull()) {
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

    fun loadStickerDrawable(assetPath: String, maxSize: Int, animate: Boolean = true): android.graphics.drawable.Drawable? = runCatching {
        val source = ImageDecoder.createSource(host.assets, assetPath)
        ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
            val ratio = minOf(maxSize.toFloat() / info.size.width, maxSize.toFloat() / info.size.height, 1f)
            decoder.setTargetSize((info.size.width * ratio).toInt().coerceAtLeast(1), (info.size.height * ratio).toInt().coerceAtLeast(1))
        }.also {
            if (animate && it is AnimatedImageDrawable && host.motion != Motion.SAVER) {
                if (host.motion == Motion.REDUCED) it.repeatCount = 0
                it.start()
            }
        }
    }.getOrNull()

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
            if (!recordingActive && !recordingReview && !isBlocked()) {
                startRecording()
                lockRecording()
            }
            true
        }
        voiceButton.setOnTouchListener { _, event -> handleRecordingTouch(event) }
    }

    private fun handleRecordingTouch(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (recordingActive || recordingReview || isBlocked()) return true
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
                    val slop = ViewConfiguration.get(host).scaledTouchSlop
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
        voiceButton.parent?.requestDisallowInterceptTouchEvent(false)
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
        if (host.motion == Motion.ALL && ValueAnimator.areAnimatorsEnabled()) {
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
        updateComposerActions?.invoke() ?: refreshMessageRow()
        toast(if (videoNoteMode) "Режим видеокружка" else "Режим голосового сообщения")
    }

    private fun updateRecordingIcon() {
        voiceButton.setIconResource(if (videoNoteMode) R.drawable.ic_action_camera else R.drawable.ic_action_mic)
        cameraSwitch.contentDescription = host.getString(if (preferFrontCamera) R.string.recording_switch_to_rear else R.string.recording_switch_to_front)
        voiceButton.contentDescription = if (videoNoteMode) "Удерживайте для записи видеокружка" else "Удерживайте для записи голосового"
    }

    private fun startRecording() {
        val missing = host.missingNotePermissions(videoNoteMode)
        if (missing.isNotEmpty()) {
            releaseRecordingPointer()
            videoPermissionRequested = videoNoteMode
            requestCapturePermissions.launch(missing)
            return
        }
        stopPlayback()
        hidePicker()
        host.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(messageInput.windowToken, 0)
        recordingActive = true
        onRecordingChanged(true)
        finishingCapture = false
        sendOnFinalize = false
        recordingLocked = false
        recordingIsVideoNote = videoNoteMode
        messageInput.isEnabled = false
        findViewById<View>(R.id.messageAttach).isEnabled = false
        messageStickerButton.isEnabled = false
        cameraSwitch.isEnabled = false
        recordingWave.reset(host.motion == Motion.ALL)
        recordingWave.visibility = View.INVISIBLE
        voiceRecordingHint.visibility = View.VISIBLE
        voiceRecordingHint.setText(R.string.recording_starting)
        videoRecordingHint.setText(R.string.recording_starting)
        voiceRecordingTimer.text = "0:00"
        videoNoteRecordingTimer.text = "0:00"
        setCaptureActionsEnabled(false)
        recordingLock.isClickable = true
        recordingLock.setIconResource(R.drawable.ic_recording_lock_open)
        recordingLock.iconTint = ColorStateList.valueOf(host.getColor(R.color.text_primary))
        recordingLock.backgroundTintList = ColorStateList.valueOf(host.getColor(R.color.surface_secondary))
        recordingLock.contentDescription = host.getString(R.string.recording_lock)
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
        recordingLock.iconTint = ColorStateList.valueOf(host.getColor(R.color.on_accent))
        recordingLock.backgroundTintList = ColorStateList.valueOf(host.getColor(R.color.navigation_active))
        recordingLock.contentDescription = host.getString(R.string.recording_locked)
        recordingLock.isClickable = false
        voiceRecordingHint.setText(R.string.recording_locked)
        videoRecordingHint.setText(R.string.recording_locked)
        recordingLock.animate().cancel()
        recordingLock.alpha = 1f
        if (host.motion == Motion.ALL && ValueAnimator.areAnimatorsEnabled()) {
            recordingLock.scaleX = 1.14f
            recordingLock.scaleY = 1.14f
            recordingLock.animate().scaleX(1f).scaleY(1f).translationY(0f)
                .setDuration(220L).setInterpolator(DecelerateInterpolator()).start()
        }
        recordingLock.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }

    private fun setRecordingSurfaceVisible(view: View, visible: Boolean, animate: Boolean = true) {
        view.animate().cancel()
        val motionMode = host.motion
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
            toast(host.getString(R.string.recording_failed))
            return
        }
        if (sendNow) {
            sendRecordedNote(captured)
            return
        }
        val video = captured.video
        val uri = Uri.fromFile(captured.file)
        val duration = captured.durationMs / 1000f
        var accepted = false
        val preview = LinearLayout(host).apply {
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(12), dp(20), dp(12))
            if (video) addView(createVideoNoteView(uri, duration), LinearLayout.LayoutParams(dp(164), dp(164)))
            else addView(createVoiceNoteView(uri, duration), LinearLayout.LayoutParams(-1, -2))
        }
        recordingReview = true
        previewDialog = AlertDialog.Builder(host)
            .setTitle(if (video) "Видеокружок" else "Голосовое сообщение")
            .setView(preview)
            .setNegativeButton("Удалить", null)
            .setPositiveButton(reviewAction) { _, _ ->
                stopPlayback()
                accepted = true
                sendRecordedNote(captured)
            }
            .setOnDismissListener {
                stopPlayback()
                if (!accepted) captured.file.delete()
                recordingReview = false
                previewDialog = null
            }
            .show()
    }

    private fun cancelRecording() {
        if (!recordingActive) return
        resetRecording()
        toast("Запись удалена")
    }

    private fun resetRecording(animate: Boolean = true) {
        noteCapture.cancel()
        if (recordingActive) onRecordingChanged(false)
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

    fun createVoiceNoteView(uri: Uri?, duration: Float, onHold: ((View) -> Unit)? = null): View {
        val row = LinearLayout(host).apply { gravity = Gravity.CENTER_VERTICAL }
        val play = TextView(host).apply {
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(host.getColor(R.color.on_accent))
            setBackgroundResource(R.drawable.bg_circle_accent)
        }
        row.addView(play, LinearLayout.LayoutParams(dp(44), dp(44)))
        val timeline = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), 0, 0, 0)
        }
        val seek = SeekBar(host).apply {
            max = (duration * 1000f).toInt()
            contentDescription = "Позиция воспроизведения"
        }
        val time = TextView(host).apply {
            textSize = 12f
            setTextColor(host.getColor(R.color.text_secondary))
            setPadding(dp(10), 0, 0, 0)
        }
        timeline.addView(seek, LinearLayout.LayoutParams(-1, dp(36)))
        timeline.addView(time)
        row.addView(timeline, LinearLayout.LayoutParams(0, -2, 1f))
        val draw: (Float, Boolean) -> Unit = { elapsed, playing ->
            play.text = if (playing) "Ⅱ" else "▶"
            play.contentDescription = if (playing) "Пауза" else "Воспроизвести сообщение"
            time.text = if (elapsed > 0) "${formatDuration(elapsed)} / ${formatDuration(duration)}"
                else formatDuration(duration) + if (uri == null) " · Демо" else ""
            seek.progress = (elapsed * 1000f).toInt()
        }
        val seekTo: (Float) -> Unit
        if (uri != null) {
            val controls = notePlayer.Controls(uri, null, draw)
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
        if (onHold != null) play.setOnLongClickListener { onHold(it); true }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(view: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) seekTo(progress / 1000f)
            }
            override fun onStartTrackingTouch(view: SeekBar) = Unit
            override fun onStopTrackingTouch(view: SeekBar) = Unit
        })
        return row
    }

    fun createVideoNoteView(uri: Uri?, duration: Float, onHold: ((View) -> Unit)? = null): View {
        val circle = FrameLayout(host).apply {
            background = host.getDrawable(R.drawable.bg_avatar)
            clipToOutline = true
            isFocusable = true
        }
        val progress = CircularProgressIndicator(host).apply {
            indicatorSize = dp(154)
            trackThickness = dp(3)
            max = 1000
            setIndicatorColor(host.getColor(R.color.navigation_active))
            trackColor = host.getColor(R.color.outline)
        }
        val texture = if (uri != null) TextureView(host).also {
            circle.addView(it, FrameLayout.LayoutParams(-1, -1))
        } else null
        circle.addView(progress, FrameLayout.LayoutParams(-1, -1))
        val icon = TextView(host).apply {
            gravity = Gravity.CENTER
            textSize = 28f
            setTextColor(host.getColor(R.color.avatar_foreground))
        }
        circle.addView(icon, FrameLayout.LayoutParams(-1, -1))
        val time = TextView(host).apply {
            gravity = Gravity.CENTER
            textSize = 12f
            setTextColor(host.getColor(R.color.avatar_foreground))
        }
        circle.addView(time, FrameLayout.LayoutParams(-1, dp(30), Gravity.BOTTOM).apply {
            bottomMargin = dp(15)
        })
        val draw: (Float, Boolean) -> Unit = { elapsed, playing ->
            icon.text = if (playing) { if (uri == null) "Ⅱ" else "" } else "▶"
            if (uri != null) {
                val contrast = host.getColor(R.color.white)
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
        if (onHold != null) circle.setOnLongClickListener { onHold(it); true }
        return circle
    }

    fun stopPlayback() {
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

    fun formatDuration(duration: Float): String {
        val totalTenths = (duration * 10).toInt().coerceAtLeast(0)
        return "%02d:%02d".format(totalTenths / 600, (totalTenths / 10) % 60)
    }
}
