package com.kottvse.suspiciouspigeon.chats

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.view.TextureView
import androidx.camera.view.PreviewView
import com.kottvse.suspiciouspigeon.settings.Motion
import com.kottvse.suspiciouspigeon.settings.motion
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.animation.ValueAnimator
import android.view.animation.LinearInterpolator
import android.widget.ProgressBar
import android.widget.FrameLayout
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets
import com.kottvse.suspiciouspigeon.ui.FullscreenTextEditor
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.NestedScrollView
import com.google.android.material.card.MaterialCardView
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.comments.InlineCommentsView
import com.kottvse.suspiciouspigeon.comments.PostComment

// Отдельный экран подписки на канал и просмотра его публикаций.
class ChannelActivity : com.kottvse.suspiciouspigeon.PigeonActivity() {
    private lateinit var postList: LinearLayout
    private lateinit var channelScroll: NestedScrollView
    private lateinit var pinnedLabel: TextView
    private lateinit var pinnedBar: LinearLayout
    private lateinit var personalChannelInput: EditText
    private var currentPinnedIndex = 0
    private var recordingDialog: AlertDialog? = null
    private var notePlayback: ValueAnimator? = null
    private val noteCapture by lazy { ChatNoteCapture(this) }
    private val notePlayer by lazy { ChatNotePlayer(this) { toast(getString(R.string.recording_play_failed)) } }
    private val cameraPreferences by lazy { getSharedPreferences("chat_capture", MODE_PRIVATE) }
    private var videoPermissionRequested = false
    private val requestCapturePermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val message = if (missingNotePermissions(videoPermissionRequested).isEmpty()) R.string.recording_permission_ready
            else if (videoPermissionRequested) R.string.recording_permit_video else R.string.recording_permit_audio
        toast(getString(message))
    }
    private var channelTitle = "Городские новости"
    private var channelAvatar = "ГН"
    private val storage by lazy { LocalChats(this) }
    private val channelId by lazy { intent.getStringExtra(ChatConversationActivity.EXTRA_CHAT_ID)
        ?: LocalChats.defaultId("Канал", channelTitle) }
    private var historyReadable = true
    private var lastSavedState: String? = null
    private val channelAttachmentPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && isOwnChannel) {
            AlertDialog.Builder(this).setTitle("Опубликовать файл?")
                .setMessage("Файл сохранится на устройстве. Максимальный размер — 50 МБ.")
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Опубликовать") { _, _ -> importAttachment(uri) }.show()
        }
    }
    private var subscribed = true
    private var isOwnChannel = false
    private var notificationsEnabled = true
    private val posts = mutableListOf(
        ChannelPost("Перекрытие улицы в субботу", "В эту субботу с 9:00 до 14:00 будет временно перекрыта центральная улица. Автобусы пойдут в объезд через проспект Мира.", "09:56", 238, 14, true, true),
        ChannelPost("Встреча жителей района", "Приглашаем обсудить благоустройство сквера. Встречаемся сегодня в 18:30 у главного входа. Можно прийти со своими предложениями.", "Вчера, 18:20", 412, 27, true, false),
        ChannelPost("График работы библиотеки", "На этой неделе библиотека работает по обычному расписанию. В пятницу клуб настольных игр начнётся в 19:00.", "Вчера, 10:14", 306, 11, false, false),
        ChannelPost("Новая детская площадка", "Во дворе дома 12 открыли обновлённую площадку. Спасибо всем соседям, кто помогал с организацией!", "Пн, 16:42", 891, 53, false, false)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_channel)
        // Insets держат верхний контент ниже выреза камеры и системной строки состояния.
        findViewById<android.view.View>(R.id.channelRoot).applySystemAndImeInsets()

        channelTitle = intent.getStringExtra(EXTRA_TITLE) ?: channelTitle
        channelAvatar = intent.getStringExtra(EXTRA_AVATAR) ?: channelAvatar
        isOwnChannel = intent.getBooleanExtra(EXTRA_OWNED, false)
        restoreChannel()
        storage.updateEntry(channelId) {
            put("title", channelTitle)
            put("type", "Канал")
            put("avatar", channelAvatar)
            put("owned", isOwnChannel)
            put("removed", false)
        }
        findViewById<TextView>(R.id.channelTitle).text = channelTitle
        findViewById<TextView>(R.id.channelAvatar).text = channelAvatar
        postList = findViewById(R.id.channelPostList)
        channelScroll = findViewById(R.id.channelScroll)
        pinnedLabel = findViewById(R.id.channelPinned)
        pinnedBar = findViewById(R.id.channelPinnedBar)
        pinnedLabel.setOnClickListener { showNextPinnedPost() }
        findViewById<Button>(R.id.channelPinnedListButton).setOnClickListener { showPinnedPosts() }
        currentPinnedIndex = posts.count { it.pinned } - 1
        renderPosts()

        findViewById<Button>(R.id.channelBack).setOnClickListener { finish() }
        findViewById<View>(R.id.channelInfoTarget).setOnClickListener { showChannelInfo() }
        findViewById<Button>(R.id.channelMenu).setOnClickListener { showChannelMenu(it) }
        findViewById<Button>(R.id.channelSubscribe).setOnClickListener {
            subscribed = !subscribed
            updateSubscriptionButton()
            saveChannel()
        }
        findViewById<Button>(R.id.channelNotifications).setOnClickListener {
            notificationsEnabled = !notificationsEnabled
            storage.updateEntry(channelId) { put("muted", !notificationsEnabled) }
            toast(if (notificationsEnabled) "Уведомления включены" else "Уведомления выключены")
        }
        if (isOwnChannel) configurePersonalChannelComposer() else updateSubscriptionButton()
    }

    // Обновляет плавающую плашку и нумерацию закрепов в порядке их показа.
    private fun updatePinnedPostBar() {
        val pinned = posts.filter { it.pinned }
        if (pinned.isEmpty()) {
            pinnedBar.visibility = View.GONE
            currentPinnedIndex = 0
            return
        }
        currentPinnedIndex = currentPinnedIndex.coerceIn(0, pinned.lastIndex)
        val post = pinned[currentPinnedIndex]
        pinnedBar.visibility = View.VISIBLE
        pinnedLabel.text = "📌 Закреплённое сообщение #" + (currentPinnedIndex + 1) +
            " из " + pinned.size + "\n" + post.title + ": " + post.body.take(72)
    }

    // Переходит к текущему закреплённому посту и показывает в плашке следующий.
    private fun showNextPinnedPost() {
        val pinned = posts.filter { it.pinned }
        if (pinned.isEmpty()) return
        val current = pinned[currentPinnedIndex.coerceIn(0, pinned.lastIndex)]
        val itemIndex = posts.indexOf(current)
        postList.getChildAt(itemIndex)?.let { target ->
            channelScroll.smoothScrollTo(0, target.top)
        }
        currentPinnedIndex = (currentPinnedIndex + 1) % pinned.size
        updatePinnedPostBar()
    }

    // Открывает весь список закрепов и позволяет быстро перейти к выбранному.
    private fun showPinnedPosts() {
        val pinned = posts.filter { it.pinned }
        if (pinned.isEmpty()) return
        val labels = pinned.mapIndexed { index, post ->
            "#" + (index + 1) + " · " + post.title + ": " + post.body
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Закреплённые сообщения (" + pinned.size + ")")
            .setItems(labels) { _, index ->
                currentPinnedIndex = index
                updatePinnedPostBar()
                val itemIndex = posts.indexOf(pinned[index])
                postList.getChildAt(itemIndex)?.let { target ->
                    channelScroll.smoothScrollTo(0, target.top)
                }
            }
            .setNeutralButton("Открепить все") { _, _ ->
                posts.forEach { it.pinned = false }
                currentPinnedIndex = 0
                renderPosts()
            }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun configurePersonalChannelComposer() {
        val actions = findViewById<LinearLayout>(R.id.channelActions)
        actions.removeAllViews()
        actions.orientation = LinearLayout.VERTICAL
        actions.gravity = Gravity.CENTER_VERTICAL
        actions.setPadding(dp(8), dp(6), dp(8), dp(6))
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE; setPadding(dp(10), dp(8), dp(10), dp(8)) }
        val tabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val packRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val grid = android.widget.GridLayout(this).apply { columnCount = 8 }
        var showingStickers = false
        var selectedStickerPack = "gnomes_vk"
        fun renderPicker() {
            packRow.removeAllViews(); grid.removeAllViews()
            val packs = listOf("gnomes_vk", "hsr_mem_vk", "stan_gravityfalls")
            if (showingStickers) {
                packs.forEach { pack ->
                    val preview = channelImageAssets("stickers/$pack").firstOrNull()
                    val icon = ImageButton(this).apply {
                        background = null; scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = pack
                        preview?.let { setImageDrawable(loadChannelAsset(it, dp(36))) }
                        setOnClickListener { selectedStickerPack = pack; renderPicker() }
                    }
                    packRow.addView(icon, LinearLayout.LayoutParams(dp(42), dp(42)))
                }
                channelImageAssets("stickers/$selectedStickerPack").forEach { asset ->
                    grid.addView(ImageView(this).apply {
                        scaleType = ImageView.ScaleType.FIT_CENTER; setImageDrawable(loadChannelAsset(asset, dp(42)))
                        setOnClickListener { addChannelPost("[[sticker:$asset]]"); panel.visibility = View.GONE }
                    }, android.widget.GridLayout.LayoutParams().apply { width = 0; height = dp(50); columnSpec = android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f) })
                }
            } else {
                listOf("😀", "😂", "🥰", "😍", "🙂", "😉", "😎", "🤔", "😭", "😮", "😡", "👍", "👎", "👏", "🙏", "🔥", "❤️", "💔", "✨", "🎉", "☕", "🐦", "🐱", "🌲").forEach { emoji ->
                    grid.addView(TextView(this).apply { text = emoji; textSize = 25f; gravity = Gravity.CENTER; setOnClickListener { insertChannelText(emoji) } }, android.widget.GridLayout.LayoutParams().apply { width = 0; height = dp(42); columnSpec = android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f) })
                }
                listOf("developer_emoji_png", "font_minecraft_png").forEach { pack ->
                    channelImageAssets("emojis/$pack").forEach { asset ->
                        grid.addView(ImageView(this).apply {
                            scaleType = ImageView.ScaleType.FIT_CENTER; setImageDrawable(loadChannelAsset(asset, dp(34))); setPadding(dp(2), dp(2), dp(2), dp(2))
                            setOnClickListener { insertChannelText("[[emoji:$asset]]") }
                        }, android.widget.GridLayout.LayoutParams().apply { width = 0; height = dp(42); columnSpec = android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f) })
                    }
                }
            }
        }
        fun pickerTab(label: String, stickers: Boolean) = TextView(this).apply {
            text = label; textSize = 14f; gravity = Gravity.CENTER; setTextColor(getColor(R.color.text_primary)); setPadding(dp(18), dp(8), dp(18), dp(8))
            background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(getColor(R.color.surface_secondary)) }
            setOnClickListener { showingStickers = stickers; renderPicker() }
        }
        tabRow.addView(pickerTab("Эмодзи", false))
        tabRow.addView(pickerTab("Стикеры", true), LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8) })
        panel.addView(tabRow)
        panel.addView(packRow)
        panel.addView(android.widget.ScrollView(this).apply { addView(grid) }, LinearLayout.LayoutParams(-1, 0, 1f))
        actions.addView(panel, LinearLayout.LayoutParams(-1, dp(218)))
        renderPicker()

        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; orientation = LinearLayout.HORIZONTAL }
        fun iconButton(icon: Int, description: String): ImageButton = ImageButton(this).apply {
            setImageResource(icon); imageTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.text_primary))
            background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(getColor(R.color.surface_secondary)) }
            contentDescription = description; setPadding(dp(11), dp(11), dp(11), dp(11))
        }
        val emoji = iconButton(R.drawable.ic_action_smile, "Эмодзи и стикеры")
        row.addView(emoji, LinearLayout.LayoutParams(dp(42), dp(42)))
        val input = EditText(this).apply {
            hint = "Публикация"; setTextColor(getColor(R.color.text_primary)); setHintTextColor(getColor(R.color.text_hint)); textSize = 15f; minLines = 1; maxLines = 6
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(20).toFloat(); setColor(getColor(R.color.surface_secondary)) }
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        personalChannelInput = input
        input.setText(formatChannelBody(restoredDraft))
        row.addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })
        val attach = iconButton(R.drawable.ic_action_attach, "Прикрепить файл")
        row.addView(attach, LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginStart = dp(4) })
        val voice = iconButton(R.drawable.ic_action_mic, "Удерживайте для голосового; нажмите для режима кружка")
        var videoMode = false
        var preferFront = cameraPreferences.getBoolean("front", true)
        val switch = iconButton(R.drawable.ic_recording_switch_camera, getString(R.string.recording_switch_to_rear))
        switch.visibility = View.GONE
        switch.setOnClickListener {
            preferFront = !preferFront
            cameraPreferences.edit().putBoolean("front", preferFront).apply()
            switch.contentDescription = getString(if (preferFront) R.string.recording_switch_to_rear else R.string.recording_switch_to_front)
            toast(getString(if (preferFront) R.string.recording_front else R.string.recording_rear))
        }
        switch.contentDescription = getString(if (preferFront) R.string.recording_switch_to_rear else R.string.recording_switch_to_front)
        row.addView(switch, LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginStart = dp(4) })
        row.addView(voice, LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginStart = dp(4) })
        val send = iconButton(R.drawable.ic_action_send, "Опубликовать")
        send.background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(getColor(R.color.navigation_active)) }
        send.imageTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.on_accent)); send.visibility = View.GONE
        row.addView(send, LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginStart = dp(4) })
        actions.addView(row)
        emoji.setOnClickListener {
            panel.visibility = if (panel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            if (panel.visibility == View.VISIBLE) (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(input.windowToken, 0)
        }
        input.setOnClickListener { panel.visibility = View.GONE }
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { val hasText = !s.isNullOrBlank(); send.visibility = if (hasText) View.VISIBLE else View.GONE; voice.visibility = if (hasText) View.GONE else View.VISIBLE; attach.visibility = if (hasText) View.GONE else View.VISIBLE; switch.visibility = if (!hasText && videoMode) View.VISIBLE else View.GONE }
            override fun afterTextChanged(s: android.text.Editable?) = Unit
        })
        send.setOnClickListener { val body = input.text.toString().trim(); if (body.isNotEmpty()) { addChannelPost(body); input.text.clear(); panel.visibility = View.GONE } }
        attach.setOnClickListener { channelAttachmentPicker.launch(arrayOf("*/*")) }
        voice.setOnClickListener {
            videoMode = !videoMode
            voice.setImageResource(if (videoMode) R.drawable.ic_action_camera else R.drawable.ic_action_mic)
            switch.visibility = if (videoMode) View.VISIBLE else View.GONE
        }
        voice.setOnLongClickListener {
            showChannelRecording(videoMode, preferFront)
            true
        }
    }

    private fun showChannelRecording(video: Boolean, preferFront: Boolean) {
        val missing = missingNotePermissions(video)
        if (missing.isNotEmpty()) {
            videoPermissionRequested = video
            requestCapturePermissions.launch(missing)
            return
        }
        notePlayback?.cancel()
        notePlayer.stop()
        val title = if (video) "Видеокружок" else "Голосовое сообщение"
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(12), dp(20), dp(8))
        }
        val timerLabel = TextView(this).apply {
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.text_primary))
            setText(R.string.recording_starting)
        }
        val waveform = if (!video) RecordingWaveformView(this).apply {
            reset(motion == Motion.ALL)
            setBackgroundResource(R.drawable.bg_voice_waveform)
            body.addView(this, LinearLayout.LayoutParams(-1, dp(40)))
        } else null
        val preview = if (video) PreviewView(this).apply {
            val cameraPreview = this
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            val circle = FrameLayout(this@ChannelActivity).apply {
                setBackgroundResource(R.drawable.bg_recording_preview)
                clipToOutline = true
                addView(cameraPreview, FrameLayout.LayoutParams(-1, -1))
            }
            body.addView(circle, LinearLayout.LayoutParams(dp(208), dp(208)))
        } else null
        body.addView(timerLabel, LinearLayout.LayoutParams(-1, dp(38)))

        val timer = Handler(Looper.getMainLooper())
        val dialog = AlertDialog.Builder(this).setTitle(title).setView(body)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Завершить", null)
            .show()
        recordingDialog = dialog
        val stop = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        stop.isEnabled = false
        val tick = object : Runnable {
            override fun run() {
                if (!dialog.isShowing || !noteCapture.isStarted) return
                val elapsed = noteCapture.elapsedMs
                timerLabel.text = formatNoteTime(elapsed)
                waveform?.addSample(noteCapture.amplitude())
                if (elapsed >= (if (video) 60_000L else 180_000L)) {
                    stop.isEnabled = false
                    noteCapture.finish()
                } else timer.postDelayed(this, RecordingWaveformView.SAMPLE_MS)
            }
        }
        dialog.setOnDismissListener {
            timer.removeCallbacks(tick)
            if (recordingDialog === dialog) {
                recordingDialog = null
                noteCapture.cancel()
            }
        }
        stop.setOnClickListener {
            stop.isEnabled = false
            timer.removeCallbacks(tick)
            noteCapture.finish()
        }
        noteCapture.start(video, preferFront, preview, onStart = {
            stop.isEnabled = true
            tick.run()
        }, onFinish = { captured ->
            recordingDialog = null
            dialog.dismiss()
            if (captured == null) toast(getString(R.string.recording_failed))
            else previewChannelNote(title, captured, waveform?.snapshot().orEmpty())
        })
    }

    private fun previewChannelNote(title: String, note: CapturedNote, peaks: String) {
        val time = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
        val post = ChannelPost(channelTitle, title, time, 0, 0, false, false,
            fileMime = note.mime, noteDurationMs = note.durationMs, videoNote = note.video, peaks = peaks)
        recordingDialog = AlertDialog.Builder(this).setTitle("Предпросмотр")
            .setView(channelNoteView(post, Uri.fromFile(note.file)))
            .setNegativeButton("Удалить", null)
            .setPositiveButton("Опубликовать") { _, _ ->
                notePlayer.stop()
                try {
                    val file = storage.saveRecording(channelId, note)
                    posts.add(0, post.copy(attachment = file.key))
                    renderPosts()
                    channelScroll.scrollTo(0, 0)
                } catch (_: Exception) {
                    toast(getString(R.string.recording_save_failed))
                }
            }.setOnDismissListener {
                notePlayer.stop()
                note.file.delete()
                recordingDialog = null
            }.show()
    }

    private fun channelNoteView(post: ChannelPost, temporaryUri: Uri? = null): View {
        val uri = temporaryUri ?: post.attachment?.let {
            storage.attachmentUri(channelId, it, if (post.videoNote) "Видеокружок.mp4" else "Голосовое.m4a")
        }
        val durationMs = post.noteDurationMs ?: 1000L
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(12), dp(10), dp(8))
        }
        val button = Button(this).apply {
            text = "▶"
            contentDescription = "Воспроизвести демо"
            if (post.videoNote) setBackgroundResource(R.drawable.bg_circle_accent)
        }
        val size = if (post.videoNote) dp(120) else dp(56)
        val texture = if (uri != null && post.videoNote) TextureView(this) else null
        if (texture != null) {
            row.addView(FrameLayout(this).apply {
                setBackgroundResource(R.drawable.bg_avatar)
                clipToOutline = true
                addView(texture, FrameLayout.LayoutParams(-1, -1))
                addView(button, FrameLayout.LayoutParams(dp(46), dp(46), Gravity.CENTER))
            }, LinearLayout.LayoutParams(dp(150), dp(150)))
        } else row.addView(button, LinearLayout.LayoutParams(size, size))
        val progress = (if (post.videoNote) ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
            else VoiceTimeline(this, post.peaks)).apply {
            isEnabled = uri != null
            max = durationMs.toInt()
        }
        row.addView(progress, LinearLayout.LayoutParams(dp(190), dp(if (post.videoNote) 12 else 42)))
        val label = TextView(this).apply {
            text = (if (uri == null) "Демо · " else "") + formatNoteTime(durationMs)
            setTextColor(getColor(R.color.text_secondary))
            gravity = Gravity.CENTER
        }
        row.addView(label)
        if (uri != null) {
            val controls = notePlayer.Controls(uri, texture) { seconds, playing ->
                val position = (seconds * 1000).toLong()
                progress.progress = position.toInt()
                button.text = if (playing) "Ⅱ" else "▶"
                button.contentDescription = if (playing) "Пауза" else "Воспроизвести запись"
                label.text = if (position == 0L) formatNoteTime(durationMs)
                    else formatNoteTime(position) + " / " + formatNoteTime(durationMs)
                if (texture != null) button.alpha = if (playing) 0.45f else 1f
            }
            (progress as? VoiceTimeline)?.onSeek(controls::seek)
            button.setOnClickListener {
                notePlayback?.cancel()
                controls.toggle()
            }
            return row
        }
        button.setOnClickListener {
            notePlayer.stop()
            if (notePlayback?.isRunning == true && notePlayback?.isPaused == false && button.isSelected) {
                notePlayback?.pause()
                button.text = "▶"
                button.contentDescription = "Продолжить воспроизведение"
            } else if (notePlayback?.isPaused == true && button.isSelected) {
                notePlayback?.resume()
                button.text = "Ⅱ"
                button.contentDescription = "Пауза"
            } else {
                notePlayback?.cancel()
                button.isSelected = true
                button.text = "Ⅱ"
                button.contentDescription = "Пауза"
                notePlayback = ValueAnimator.ofInt(0, durationMs.toInt()).apply {
                    this.duration = durationMs
                    interpolator = LinearInterpolator()
                    addUpdateListener {
                        progress.progress = it.animatedValue as Int
                        label.text = formatNoteTime(progress.progress.toLong()) + " / " + formatNoteTime(durationMs)
                    }
                    addListener(object : android.animation.AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: android.animation.Animator) {
                            button.isSelected = false
                            button.text = "▶"
                            button.contentDescription = "Воспроизвести демо"
                            progress.progress = 0
                            label.text = "Демо · " + formatNoteTime(durationMs)
                        }
                    })
                    start()
                }
            }
        }
        return row
    }

    private fun formatNoteTime(ms: Long): String {
        val seconds = ms / 1000
        return "%02d:%02d".format(seconds / 60, seconds % 60)
    }

    private fun insertChannelText(value: String) {
        val input = personalChannelInput
        val start = input.selectionStart.coerceIn(0, input.length())
        val end = input.selectionEnd.coerceIn(0, input.length())
        val cursor = minOf(start, end)
        val updated = android.text.SpannableStringBuilder(input.text).replace(cursor, maxOf(start, end), value)
        if (value.startsWith("[[emoji:")) {
            val assetPath = value.substringAfter(':').substringBefore("]]", "")
            loadChannelAsset(assetPath, dp(28))?.let { drawable ->
                drawable.setBounds(0, 0, dp(28), dp(28))
                updated.setSpan(android.text.style.ImageSpan(drawable, android.text.style.ImageSpan.ALIGN_BOTTOM), cursor, cursor + value.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        input.setText(updated)
        input.setSelection((cursor + value.length).coerceAtMost(input.text.length))
    }

    private fun formatChannelBody(body: String): android.text.SpannableStringBuilder {
        val result = android.text.SpannableStringBuilder(body)
        var scanFrom = 0
        while (scanFrom < body.length) {
            val emojiStart = body.indexOf("[[emoji:", scanFrom)
            val stickerStart = body.indexOf("[[sticker:", scanFrom)
            val start = listOf(emojiStart, stickerStart).filter { it >= 0 }.minOrNull() ?: break
            val pathStart = body.indexOf(':', start) + 1
            val end = body.indexOf("]]", pathStart)
            if (end < 0) break
            val path = body.substring(pathStart, end)
            val size = if (body.startsWith("[[sticker:", start)) dp(130) else dp(28)
            loadChannelAsset(path, size)?.let { drawable ->
                drawable.setBounds(0, 0, size, size)
                result.setSpan(android.text.style.ImageSpan(drawable, android.text.style.ImageSpan.ALIGN_BOTTOM), start, end + 2, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            scanFrom = end + 2
        }
        return result
    }
    private fun addChannelPost(body: String) {
        val time = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
        posts.add(0, ChannelPost(channelTitle, body, time, 0, 0, false, false))
        renderPosts(); channelScroll.post { channelScroll.smoothScrollTo(0, 0) }
    }

    private fun channelImageAssets(root: String): List<String> {
        val result = mutableListOf<String>()
        fun scan(path: String, depth: Int) {
            if (depth > 4) return
            assets.list(path).orEmpty().forEach { entry -> val child = "$path/$entry"; if (entry.substringAfterLast('.', "").lowercase() in setOf("png", "gif", "webp")) result.add(child) else scan(child, depth + 1) }
        }
        scan(root, 0)
        return result.sortedBy { it.substringAfterLast('/').substringBeforeLast('.').toIntOrNull() ?: Int.MAX_VALUE }
    }

    private fun loadChannelAsset(path: String, size: Int): android.graphics.drawable.Drawable? = runCatching {
        val source = android.graphics.ImageDecoder.createSource(assets, path)
        android.graphics.ImageDecoder.decodeDrawable(source) { decoder, info, _ -> val ratio = minOf(size.toFloat() / info.size.width, size.toFloat() / info.size.height, 1f); decoder.setTargetSize((info.size.width * ratio).toInt().coerceAtLeast(1), (info.size.height * ratio).toInt().coerceAtLeast(1)) }
    }.getOrNull()
    private fun importAttachment(uri: Uri) {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { storage.copyAttachment(channelId, uri) } }
            val file = result.getOrElse {
                toast(if (it is LocalChats.AttachmentTooLarge) "Файл больше 50 МБ" else "Не удалось прочитать файл")
                return@launch
            }
            posts.add(0, ChannelPost(channelTitle, file.name, "сейчас", 0, 0, false, false,
                attachment = file.key, fileMime = file.mime))
            renderPosts()
            channelScroll.scrollTo(0, 0)
        }
    }

    private fun openAttachment(post: ChannelPost) {
        val uri = post.attachment?.let { storage.attachmentUri(channelId, it, post.body) }
            ?: return toast("Файл недоступен")
        startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, post.fileMime ?: "application/octet-stream")
            clipData = ClipData.newRawUri("Вложение", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }, "Открыть файл"))
    }

    private var restoredDraft = ""

    private fun restoreChannel() {
        val state = try {
            storage.load(channelId)
        } catch (_: Exception) {
            historyReadable = false
            toast("Не удалось прочитать локальную историю канала")
            null
        }
        notificationsEnabled = storage.entry(channelId)?.optBoolean("muted") != true
        if (state == null) {
            if (intent.getBooleanExtra(ChatConversationActivity.EXTRA_EMPTY_CHAT, false)) posts.clear()
            return
        }
        subscribed = state.optBoolean("subscribed", true)
        restoredDraft = state.optString("draft")
        posts.clear()
        posts.addAll(state.optJSONArray("posts").objects().map { row ->
            ChannelPost(row.optString("title"), row.optString("body"), row.optString("time"),
                row.optInt("views"), row.optInt("comments"), row.optBoolean("pinned"),
                row.optBoolean("saved"), row.optInt("likes"), row.optBoolean("liked"),
                row.optBoolean("edited"), attachment = row.optionalString("attachment"),
                fileMime = row.optionalString("mime"),
                noteDurationMs = row.optLong("noteDurationMs").takeIf { it > 0 },
                peaks = row.optString("peaks"), videoNote = row.optBoolean("videoNote"), commentItems = row.optJSONArray("thread").objects().map { comment ->
                    PostComment(id = comment.getString("id"), author = comment.optString("author"),
                        body = comment.optString("body"), time = comment.optString("time"),
                        isMine = comment.optBoolean("mine"), replyToAuthor = comment.optionalString("replyAuthor"),
                        replyToId = comment.optionalString("reply"), likes = comment.optInt("likes"),
                        isLiked = comment.optBoolean("liked"), edited = comment.optBoolean("edited"))
                }.toMutableList())
        })
        lastSavedState = state.toString()
    }

    private fun saveChannel(): Boolean {
        if (!historyReadable) return false
        val draft = if (::personalChannelInput.isInitialized) personalChannelInput.text.toString() else restoredDraft
        val state = JSONObject().put("subscribed", subscribed).put("draft", draft)
            .put("posts", JSONArray(posts.map { post ->
                JSONObject().put("title", post.title).put("body", post.body).put("time", post.time)
                    .put("views", post.views).put("comments", post.comments).put("pinned", post.pinned)
                    .put("saved", post.saved).put("likes", post.likes).put("liked", post.liked)
                    .put("edited", post.edited).put("attachment", post.attachment).put("mime", post.fileMime)
                    .put("noteDurationMs", post.noteDurationMs).put("videoNote", post.videoNote).put("peaks", post.peaks)
                    .put("thread", JSONArray(post.commentItems.map { comment ->
                        JSONObject().put("id", comment.id).put("author", comment.author)
                            .put("body", comment.body).put("time", comment.time).put("mine", comment.isMine)
                            .put("replyAuthor", comment.replyToAuthor).put("reply", comment.replyToId)
                            .put("likes", comment.likes).put("liked", comment.isLiked).put("edited", comment.edited)
                    }))
            }))
        val serialized = state.toString()
        if (lastSavedState == serialized) return true
        try {
            storage.save(channelId, state)
            lastSavedState = serialized
            storage.updateEntry(channelId) {
                val post = posts.firstOrNull()
                put("preview", post?.let { if (it.title == channelTitle) it.body.take(120) else it.title } ?: "Публикаций пока нет")
                put("time", post?.time?.substringAfterLast(", ") ?: "")
                put("draft", draft.isNotBlank())
            }
            return true
        } catch (_: java.io.IOException) {
            toast("Не удалось сохранить историю канала")
            return false
        }
    }

    private val gate = ChatGate(this)
    override fun onStart() {
        super.onStart()
        gate.check(channelId)
    }

    override fun onStop() {
        noteCapture.cancel()
        recordingDialog?.dismiss()
        notePlayer.stop()
        notePlayback?.cancel()
        notePlayback = null
        if (storage.entry(channelId)?.optBoolean("removed") != true) saveChannel()
        super.onStop()
    }

    private fun updateSubscriptionButton() {
        findViewById<Button>(R.id.channelSubscribe).text =
            if (subscribed) "Вы подписаны" else "Подписаться"
        findViewById<TextView>(R.id.channelSubscribers).text =
            if (subscribed) "12,4 тыс. подписчиков" else "12,3 тыс. подписчиков"
    }

    // Новые публикации размещаются над более старыми.
    private fun renderPosts() {
        notePlayer.stop()
        notePlayback?.cancel()
        notePlayback = null
        postList.removeAllViews()
        posts.forEach { post -> postList.addView(createPostCard(post)) }
        updatePinnedPostBar()
        saveChannel()
    }

    private fun createPostCard(post: ChannelPost): View {
        val card = MaterialCardView(this).apply {
            radius = dp(14).toFloat()
            cardElevation = dp(1).toFloat()
            setCardBackgroundColor(getColor(R.color.block))
            useCompatPadding = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        // Долгое нажатие по публикации открывает меню как в списке каналов Telegram.
        card.setOnLongClickListener {
            showPostMenu(card, post)
            true
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(10))
        }

        // В канале публикации отображаются от имени канала, а не автора.
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val identity = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        identity.addView(TextView(this).apply {
            text = channelTitle
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(getColor(R.color.text_primary))
        })
        identity.addView(TextView(this).apply {
            text = if (post.edited) "${post.time} · ред." else post.time
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
        })
        header.addView(identity)

        val menuButton = TextView(this).apply {
            text = "⋮"
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(42))
            contentDescription = "Действия с постом"
        }
        menuButton.setOnClickListener { showPostMenu(menuButton, post) }
        header.addView(menuButton)
        content.addView(header)

        if (post.noteDurationMs != null) content.addView(channelNoteView(post))
        if (post.attachment != null && post.noteDurationMs == null) {
            content.addView(Button(this).apply {
                text = "Открыть файл"
                isAllCaps = false
                setOnClickListener { openAttachment(post) }
            })
        }
        if (post.title != post.body) {
            content.addView(TextView(this).apply {
                text = post.title
                textSize = 17f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(getColor(R.color.text_primary))
                setPadding(0, dp(10), 0, dp(4))
            })
        }
        val postBody = TextView(this).apply {
            text = formatChannelBody(post.body)
            textSize = 15f
            setTextColor(getColor(R.color.text_primary))
            setPadding(0, dp(4), 0, dp(6))
            maxLines = if (post.expanded) Int.MAX_VALUE else 5
            ellipsize = if (post.expanded) null else android.text.TextUtils.TruncateAt.END
        }
        content.addView(postBody)
        if (post.body.length > 220) {
            content.addView(TextView(this).apply {
                text = if (post.expanded) "Свернуть" else "Ещё"
                textSize = 14f
                setTextColor(getColor(R.color.navigation_active))
                setOnClickListener {
                    post.expanded = !post.expanded
                    renderPosts()
                }
            })
        }

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        footer.addView(actionCounter(
            if (post.liked) R.drawable.ic_action_like_filled else R.drawable.ic_action_like_outline,
            post.likes
        ) {
            post.liked = !post.liked
            post.likes += if (post.liked) 1 else -1
            renderPosts()
        })
        footer.addView(TextView(this).apply {
            text = "◯ ${post.comments} комментариев"
            setTextColor(getColor(R.color.text_primary))
            setPadding(dp(6), dp(8), dp(12), dp(8))
            setOnClickListener { post.commentsExpanded = !post.commentsExpanded; renderPosts() }
        })
        footer.addView(actionCounter(R.drawable.ic_action_share, label = "Поделиться") { sharePost(post) })
        footer.addView(actionCounter(R.drawable.ic_action_views, post.views, alignEnd = true))
        content.addView(footer)
        // Комментарии разворачиваются непосредственно под постом канала.
        if (post.commentsExpanded) {
            content.addView(
                InlineCommentsView.create(
                    activity = this,
                    comments = post.commentItems,
                    initialCount = post.comments,
                    currentUserName = "Александр Воронов",
                    isPostOwner = true,
                    showAll = post.showAllComments,
                    onShowAllChanged = { post.showAllComments = it },
                    onCountChanged = { post.comments = (post.comments + it).coerceAtLeast(0) },
                    onRefresh = { renderPosts() }
                )
            )
        }
        card.addView(content)
        return card
    }

    // Меню поста включает копирование, скрытие, жалобу, закладки и управление закреплением.
    private fun showPostMenu(anchor: View, post: ChannelPost) {
        PopupMenu(this, anchor).apply {
            menu.add("Скопировать ссылку").setOnMenuItemClickListener {
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Ссылка", "https://suspicious.pigeon/channel/post"))
                toast("Ссылка скопирована")
                true
            }
            menu.add("Скрыть пост").setOnMenuItemClickListener {
                posts.remove(post)
                renderPosts()
                if (saveChannel()) post.attachment?.let { storage.deleteAttachment(channelId, it) }
                true
            }
            menu.add("Пожаловаться").setOnMenuItemClickListener {
                toast("Жалоба отправлена (демо)")
                true
            }
            menu.add(if (post.saved) "Убрать из закладок" else "Добавить в закладки").setOnMenuItemClickListener {
                post.saved = !post.saved
                saveChannel()
                toast(if (post.saved) "Добавлено в закладки" else "Убрано из закладок")
                true
            }
            menu.add(if (post.pinned) "Открепить" else "Закрепить").setOnMenuItemClickListener {
                post.pinned = !post.pinned
                if (post.pinned) currentPinnedIndex = posts.filter { it.pinned }.indexOf(post)
                renderPosts()
                toast(if (post.pinned) "Пост закреплён" else "Закрепление снято")
                true
            }
            if (post.attachment == null && post.noteDurationMs == null) menu.add("Редактировать пост").setOnMenuItemClickListener {
                editPost(post)
                true
            }
            menu.add("Удалить пост").setOnMenuItemClickListener {
                posts.remove(post)
                renderPosts()
                if (saveChannel()) post.attachment?.let { storage.deleteAttachment(channelId, it) }
                true
            }
            show()
        }
    }

    private fun editPost(post: ChannelPost) {
        val input = EditText(this).apply {
            setText(post.body)
            minLines = 4
        }
        AlertDialog.Builder(this)
            .setTitle("Редактировать публикацию")
            .setView(FullscreenTextEditor.wrapWithExpandButton(this, input, "Редактировать публикацию"))
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Сохранить") { _, _ ->
                post.body = input.text.toString()
                post.edited = true
                renderPosts()
            }
            .show()
    }

    // В прототипе канал считается управляемым текущим пользователем, поэтому доступно создание поста.
    private fun showChannelMenu(anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add("Поиск").setOnMenuItemClickListener {
                val input = EditText(this@ChannelActivity).apply { hint = "Текст публикации" }
                AlertDialog.Builder(this@ChannelActivity)
                    .setTitle("Поиск по каналу")
                    .setView(input)
                    .setPositiveButton("Найти") { _, _ ->
                        val matches = posts.count { it.body.contains(input.text.toString(), ignoreCase = true) }
                        toast("Найдено публикаций: $matches")
                    }
                    .setNegativeButton("Отмена", null)
                    .show()
                true
            }
            menu.add("Создать публикацию").setOnMenuItemClickListener {
                createPost()
                true
            }
            menu.add("Ссылка-приглашение").setOnMenuItemClickListener {
                toast("Ссылка-приглашение скопирована (демо)")
                true
            }
            menu.add("Управление каналом").setOnMenuItemClickListener {
                showChannelInfo()
                true
            }
            show()
        }
    }

    private fun createPost() {
        val input = EditText(this).apply {
            hint = "Текст публикации"
            minLines = 4
            gravity = Gravity.TOP
        }
        AlertDialog.Builder(this)
            .setTitle("Новая публикация")
            .setView(FullscreenTextEditor.wrapWithExpandButton(this, input, "Новая публикация"))
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Опубликовать") { _, _ ->
                val body = input.text.toString().trim()
                if (body.isNotEmpty()) {
                    posts.add(0, ChannelPost(body.take(48), body, "сейчас", 1, 0, false, false))
                    renderPosts()
                    channelScroll.smoothScrollTo(0, 0)
                } else toast("Введите текст публикации")
            }
            .show()
    }

    // Открывает отдельный профиль владельца с управлением каналом.
    private fun showChannelInfo() {
        startActivity(Intent(this, ChannelProfileActivity::class.java).apply {
            putExtra(ChannelProfileActivity.EXTRA_TITLE, channelTitle)
            putExtra(ChannelProfileActivity.EXTRA_AVATAR, channelAvatar)
        })
    }

    // Единый вид счётчика с тематической иконкой внизу публикации.
    private fun actionCounter(
        icon: Int,
        count: Int? = null,
        label: String? = null,
        alignEnd: Boolean = false,
        onClick: (() -> Unit)? = null
    ) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(ImageView(this@ChannelActivity).apply {
            setImageResource(icon)
            layoutParams = LinearLayout.LayoutParams(dp(18), dp(18))
            contentDescription = label ?: "Действие"
        })
        if (count != null || label != null) {
            addView(TextView(this@ChannelActivity).apply {
                text = label ?: count.toString()
                textSize = 12f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(dp(4), 0, 0, 0)
            })
        }
        setPadding(dp(6), dp(8), dp(12), dp(8))
        if (alignEnd) layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { gravity = Gravity.END }
        onClick?.let { setOnClickListener { it() } }
    }

    private fun sharePost(post: ChannelPost) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "$channelTitle: ${post.body}")
        }
        startActivity(Intent.createChooser(intent, "Поделиться публикацией"))
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private data class ChannelPost(
        val title: String,
        var body: String,
        val time: String,
        var views: Int,
        var comments: Int,
        var pinned: Boolean,
        var saved: Boolean,
        var likes: Int = 0,
        var liked: Boolean = false,
        var edited: Boolean = false,
        var expanded: Boolean = false,
        var commentsExpanded: Boolean = false,
        var showAllComments: Boolean = false,
        val commentItems: MutableList<PostComment> = mutableListOf(),
        val attachment: String? = null,
        val fileMime: String? = null,
        val noteDurationMs: Long? = null,
        val videoNote: Boolean = false,
        val peaks: String = ""
    )

    companion object {
        const val EXTRA_TITLE = "channel_title"
        const val EXTRA_AVATAR = "channel_avatar"
        const val EXTRA_OWNED = "channel_owned"
    }
}
