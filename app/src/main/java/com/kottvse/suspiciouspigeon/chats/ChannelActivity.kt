package com.kottvse.suspiciouspigeon.chats

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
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
class ChannelActivity : AppCompatActivity() {
    private lateinit var postList: LinearLayout
    private lateinit var channelScroll: NestedScrollView
    private lateinit var pinnedLabel: TextView
    private lateinit var pinnedBar: LinearLayout
    private lateinit var personalChannelInput: EditText
    private var currentPinnedIndex = 0
    private var channelTitle = "Городские новости"
    private var channelAvatar = "ГН"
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
        }
        findViewById<Button>(R.id.channelNotifications).setOnClickListener {
            notificationsEnabled = !notificationsEnabled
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
        panel.addView(tabRow); panel.addView(packRow); panel.addView(grid)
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
        row.addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })
        val attach = iconButton(R.drawable.ic_action_attach, "Прикрепить файл")
        row.addView(attach, LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginStart = dp(4) })
        val voice = iconButton(R.drawable.ic_action_mic, "Удерживайте для голосового; нажмите для режима кружка")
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
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { val hasText = !s.isNullOrBlank(); send.visibility = if (hasText) View.VISIBLE else View.GONE; voice.visibility = if (hasText) View.GONE else View.VISIBLE; attach.visibility = if (hasText) View.GONE else View.VISIBLE }
            override fun afterTextChanged(s: android.text.Editable?) = Unit
        })
        send.setOnClickListener { val body = input.text.toString().trim(); if (body.isNotEmpty()) { addChannelPost(body); input.text.clear(); panel.visibility = View.GONE } }
        attach.setOnClickListener { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "*/*" }, REQUEST_CHANNEL_ATTACHMENT) }
        var videoMode = false
        voice.setOnClickListener { videoMode = !videoMode; voice.setImageResource(if (videoMode) R.drawable.ic_action_camera else R.drawable.ic_action_mic) }
        voice.setOnLongClickListener { addChannelPost(if (videoMode) "Видеокружок · 00:01" else "Голосовое сообщение · 00:01"); true }
    }

    private fun insertChannelText(value: String) {
        val input = personalChannelInput
        val cursor = input.selectionStart.coerceIn(0, input.text.length)
        val updated = android.text.SpannableStringBuilder(input.text).insert(cursor, value)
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
        posts.add(0, ChannelPost(channelTitle, body, "сейчас", 0, 0, false, false))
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
    @Deprecated("Prototype attachment picker callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CHANNEL_ATTACHMENT && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val name = contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Файл"
            addChannelPost("📎 $name")
        }
    }
    private fun updateSubscriptionButton() {
        findViewById<Button>(R.id.channelSubscribe).text =
            if (subscribed) "Вы подписаны" else "Подписаться"
        findViewById<TextView>(R.id.channelSubscribers).text =
            if (subscribed) "12,4 тыс. подписчиков" else "12,3 тыс. подписчиков"
    }

    // Новые публикации размещаются над более старыми.
    private fun renderPosts() {
        postList.removeAllViews()
        posts.forEach { post -> postList.addView(createPostCard(post)) }
        updatePinnedPostBar()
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
                true
            }
            menu.add("Пожаловаться").setOnMenuItemClickListener {
                toast("Жалоба отправлена (демо)")
                true
            }
            menu.add(if (post.saved) "Убрать из закладок" else "Добавить в закладки").setOnMenuItemClickListener {
                post.saved = !post.saved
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
            menu.add("Редактировать пост").setOnMenuItemClickListener {
                editPost(post)
                true
            }
            menu.add("Удалить пост").setOnMenuItemClickListener {
                posts.remove(post)
                renderPosts()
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
        val commentItems: MutableList<PostComment> = mutableListOf()
    )

    companion object {
        const val EXTRA_TITLE = "channel_title"
        const val EXTRA_AVATAR = "channel_avatar"
        const val EXTRA_OWNED = "channel_owned"
        private const val REQUEST_CHANNEL_ATTACHMENT = 702
    }
}







