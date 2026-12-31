package com.kottvse.suspiciouspigeon.chats

import androidx.activity.viewModels
import com.kottvse.suspiciouspigeon.wall.ArticleStart
import com.kottvse.suspiciouspigeon.wall.WallThread
import com.kottvse.suspiciouspigeon.wall.WallThreadDraft
import com.kottvse.suspiciouspigeon.wall.WallThreadEditor
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.activity.addCallback
import androidx.constraintlayout.widget.ConstraintLayout
import com.kottvse.suspiciouspigeon.ui.postActions
import com.kottvse.suspiciouspigeon.ui.addPostText
import com.kottvse.suspiciouspigeon.ui.postMenuButton
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import android.os.Bundle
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
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets
import com.kottvse.suspiciouspigeon.ui.FullscreenTextEditor
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.NestedScrollView
import com.google.android.material.card.MaterialCardView
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.comments.InlineCommentsView
import com.kottvse.suspiciouspigeon.comments.PostComment

// Отдельный экран подписки на канал и просмотра его публикаций.
class ChannelActivity : AppCompatActivity() {
    private val articleDraft by viewModels<WallThreadDraft>()
    private lateinit var articleEditor: WallThreadEditor
    private lateinit var postList: LinearLayout
    private lateinit var channelScroll: NestedScrollView
    private lateinit var pinnedLabel: TextView
    private lateinit var pinnedBar: LinearLayout
    private lateinit var personalChannelInput: EditText
    private var currentPinnedIndex = 0
    private val media = ChatComposerMedia(
        this, { !isOwnChannel || !historyReadable }, ::publishSticker, ::publishRecording,
        reviewAction = "Опубликовать"
    )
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
        articleEditor = WallThreadEditor(this, articleDraft, historyId = channelId, saveToHistory = ::saveArticle)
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
        articleEditor.restore()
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
        val root = findViewById<ConstraintLayout>(R.id.channelRoot)
        findViewById<View>(R.id.channelActions).visibility = View.GONE
        layoutInflater.inflate(R.layout.chat_composer, root, true)
        val params = channelScroll.layoutParams as ConstraintLayout.LayoutParams
        params.bottomToTop = R.id.messageComposer
        channelScroll.layoutParams = params

        personalChannelInput = findViewById(R.id.messageInput)
        personalChannelInput.hint = "Публикация"
        findViewById<View>(R.id.messageSend).contentDescription = "Опубликовать"
        media.bindMessageRow(root, personalChannelInput, onSend = {
            val body = personalChannelInput.text.toString().trim()
            if (body.isNotEmpty()) {
                personalChannelInput.text.clear()
                media.hidePicker()
                addChannelPost(body)
            }
        }, onAttach = {
            showChatAttachmentSheet(channelAttachmentPicker, "Выбрать фото или видео") { openArticle(it) }
        })
        personalChannelInput.setText(formatChannelBody(restoredDraft))
        personalChannelInput.setSelection(personalChannelInput.length())
        onBackPressedDispatcher.addCallback(this) {
            if (!media.handleBack()) finish()
        }
    }

    private fun publishSticker(path: String) {
        media.rememberPickerItem("stickers", path)
        media.hidePicker()
        addChannelPost("[[sticker:$path]]")
    }

    private fun publishRecording(note: CapturedNote) {
        try {
            val file = storage.saveRecording(channelId, note)
            val title = if (note.video) "Видеокружок" else "Голосовое сообщение"
            val time = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
            posts.add(0, ChannelPost(channelTitle, title, time, 0, 0, false, false,
                attachment = file.key, fileMime = note.mime, noteDurationMs = note.durationMs, videoNote = note.video))
            renderPosts()
            channelScroll.scrollTo(0, 0)
        } catch (_: Exception) {
            toast(getString(R.string.recording_save_failed))
        } finally {
            note.file.delete()
        }
    }

    private fun channelNoteView(post: ChannelPost): View {
        val uri = post.attachment?.let {
            storage.attachmentUri(channelId, it, if (post.videoNote) "Видеокружок.mp4" else "Голосовое.m4a")
        }
        val seconds = (post.noteDurationMs ?: 1000L) / 1000f
        if (!post.videoNote) return media.createVoiceNoteView(uri, seconds)
        return media.createVideoNoteView(uri, seconds).apply {
            layoutParams = LinearLayout.LayoutParams(dp(164), dp(164)).apply { gravity = Gravity.CENTER_HORIZONTAL }
        }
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
                article = row.optJSONObject("article")?.let { articleDraft.store.decode(it) },
                noteDurationMs = row.optLong("noteDurationMs").takeIf { it > 0 },
                videoNote = row.optBoolean("videoNote"), commentItems = row.optJSONArray("thread").objects().map { comment ->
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
                    .put("article", post.article?.let(articleDraft.store::encode))
                    .put("noteDurationMs", post.noteDurationMs).put("videoNote", post.videoNote)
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

    override fun onDestroy() {
        articleEditor.onDestroy()
        super.onDestroy()
    }

    override fun onStop() {
        articleEditor.onStop()
        media.stop()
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
        articleEditor.content.stop()
        media.stopPlayback()
        postList.removeAllViews()
        posts.forEach { post -> postList.addView(createPostCard(post)) }
        if (posts.isEmpty()) {
            postList.addView(TextView(this).apply {
                text = if (isOwnChannel) "Здесь появится ваша первая публикация" else "Публикаций пока нет"
                textSize = 15f
                gravity = Gravity.CENTER
                setTextColor(getColor(R.color.text_secondary))
                setPadding(dp(20), dp(40), dp(20), dp(40))
            }, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        updatePinnedPostBar()
        saveChannel()
    }

    private fun createPostCard(post: ChannelPost): View {
        val card = MaterialCardView(this).apply {
            radius = dp(14).toFloat()
            cardElevation = 0f
            strokeWidth = 0
            setCardBackgroundColor(getColor(R.color.block))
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
            setPadding(dp(16), dp(12), dp(16), dp(4))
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
            textSize = 16f
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(getColor(R.color.text_primary))
        })
        identity.addView(TextView(this).apply {
            text = if (post.edited) "${post.time} · ред." else post.time
            textSize = 13f
            fontFeatureSettings = "tnum"
            setTextColor(getColor(R.color.text_secondary))
        })
        header.addView(identity)

        header.addView(postMenuButton { showPostMenu(it, post) })
        content.addView(header)

        if (post.noteDurationMs != null) content.addView(channelNoteView(post))
        if (post.attachment != null && post.noteDurationMs == null) {
            content.addView(Button(this).apply {
                text = "Открыть файл"
                isAllCaps = false
                setOnClickListener { openAttachment(post) }
            })
        }
        val article = post.article
        if (article != null) {
            articleEditor.content.addTo(content, article) { index, part ->
                val current = post.article ?: return@addTo
                post.article = current.copy(blocks = current.blocks.toMutableList().apply { set(index, part) })
                saveChannel()
            }
        } else if (post.noteDurationMs == null) {
            addPostText(content, post)
        }

        content.addView(postActions(
            post.likes, post.liked, post.comments, post.commentsExpanded, post.views,
            onLike = {
                post.liked = !post.liked
                post.likes += if (post.liked) 1 else -1
                renderPosts()
            },
            onComments = { post.commentsExpanded = !post.commentsExpanded; renderPosts() },
            onShare = { sharePost(post) }
        ))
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

    private fun addPostText(content: LinearLayout, post: ChannelPost) {
        if (post.title != post.body && post.title != channelTitle) {
            content.addView(TextView(this).apply {
                text = post.title
                textSize = 17f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(getColor(R.color.text_primary))
                setPadding(0, dp(10), 0, dp(4))
            })
        }
        content.addPostText(formatChannelBody(post.body), post.expanded, collapsedLines = 5) { expanded ->
            post.expanded = expanded
            renderPosts()
        }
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
                if (saveChannel()) {
                    post.attachment?.let { storage.deleteAttachment(channelId, it) }
                    post.article?.let { articleDraft.store.deleteAttachments(channelId, it.mediaKeys) }
                }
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
                if (saveChannel()) {
                    post.attachment?.let { storage.deleteAttachment(channelId, it) }
                    post.article?.let { articleDraft.store.deleteAttachments(channelId, it.mediaKeys) }
                }
                true
            }
            show()
        }
    }

    private fun editPost(post: ChannelPost) {
        post.article?.let {
            openArticle(thread = it)
            return
        }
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
                openArticle()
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

    private fun openArticle(start: ArticleStart = ArticleStart.ARTICLE, thread: WallThread? = null) {
        if (!historyReadable) return toast("История канала недоступна")
        media.stopPlayback()
        if (isOwnChannel) media.hidePicker()
        val text = if (thread == null && ::personalChannelInput.isInitialized) {
            personalChannelInput.text.toString()
        } else ""
        articleEditor.show(thread, text, start)
    }

    private fun saveArticle(article: WallThread): Boolean {
        val existing = posts.firstOrNull { it.article?.id == article.id }
        if (existing != null) {
            val previous = existing.article
            val previousBody = existing.body
            val previousEdited = existing.edited
            existing.article = article
            existing.body = article.plainText()
            existing.edited = true
            if (!saveChannel()) {
                existing.article = previous
                existing.body = previousBody
                existing.edited = previousEdited
                return false
            }
        } else {
            if (article.edited) return false
            val time = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
            val post = ChannelPost(channelTitle, article.plainText(), time, 0, 0, false, false, article = article)
            posts.add(0, post)
            val clearInput = ::personalChannelInput.isInitialized &&
                personalChannelInput.text.toString() == articleDraft.initialText
            if (clearInput) personalChannelInput.text.clear()
            if (!saveChannel()) {
                posts.remove(post)
                if (clearInput) personalChannelInput.setText(formatChannelBody(articleDraft.initialText))
                return false
            }
        }
        renderPosts()
        if (existing == null) channelScroll.smoothScrollTo(0, 0)
        return true
    }

    // Открывает отдельный профиль владельца с управлением каналом.
    private fun showChannelInfo() {
        startActivity(Intent(this, ChannelProfileActivity::class.java).apply {
            putExtra(ChannelProfileActivity.EXTRA_TITLE, channelTitle)
            putExtra(ChannelProfileActivity.EXTRA_AVATAR, channelAvatar)
        })
    }

    // Единый вид счётчика с тематической иконкой внизу публикации.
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
        var article: WallThread? = null
    )

    companion object {
        const val EXTRA_TITLE = "channel_title"
        const val EXTRA_AVATAR = "channel_avatar"
        const val EXTRA_OWNED = "channel_owned"
    }
}







