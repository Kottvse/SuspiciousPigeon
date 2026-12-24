package com.kottvse.suspiciouspigeon.chats

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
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
import com.kottvse.suspiciouspigeon.ui.PigeonWeight
import com.kottvse.suspiciouspigeon.ui.applySoftAvatar
import com.kottvse.suspiciouspigeon.ui.dp
import com.kottvse.suspiciouspigeon.ui.roundedDrawable
import com.kottvse.suspiciouspigeon.ui.setPigeonFont
import org.json.JSONArray
import org.json.JSONObject

// Отдельный экран подписки на канал и просмотра его публикаций.
class ChannelActivity : AppCompatActivity() {
    private lateinit var postList: LinearLayout
    private lateinit var channelScroll: NestedScrollView
    private lateinit var pinnedLabel: TextView
    private lateinit var pinnedBar: LinearLayout
    private var currentPinnedIndex = 0
    private var channelTitle = "Городские новости"
    private var channelAvatar = "ГН"
    private var subscribed = true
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
        restorePosts()
        findViewById<TextView>(R.id.channelTitle).text = channelTitle
        findViewById<TextView>(R.id.channelAvatar).apply {
            text = channelAvatar
            applySoftAvatar(channelTitle, 42, 15f)
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
        }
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
        updateSubscriptionButton()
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
        pinnedLabel.text = "Закреплённое сообщение · " + (currentPinnedIndex + 1) +
            " из " + pinned.size + "\n" + post.title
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
        savePosts()
    }

    private fun createPostCard(post: ChannelPost): View {
        val card = MaterialCardView(this).apply {
            radius = dp(22).toFloat()
            cardElevation = 0f
            strokeWidth = 0
            strokeColor = android.graphics.Color.TRANSPARENT
            useCompatPadding = false
            setCardBackgroundColor(getColor(R.color.input_surface))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        card.setOnLongClickListener {
            showPostMenu(card, post)
            true
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(10))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = channelAvatar
            applySoftAvatar(channelTitle, 32, 11f)
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32))
        })
        val identity = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(dp(10), 0, 0, 0)
        }
        identity.addView(TextView(this).apply {
            text = channelTitle
            textSize = 14f
            setPigeonFont(PigeonWeight.SEMIBOLD)
            setTextColor(getColor(R.color.text_primary))
        })
        identity.addView(TextView(this).apply {
            text = if (post.edited) "${post.time} · изменено" else post.time
            textSize = 11f
            setPigeonFont(PigeonWeight.REGULAR)
            setTextColor(getColor(R.color.text_hint))
            setPadding(0, dp(2), 0, 0)
        })
        header.addView(identity)

        val menuButton = ImageView(this).apply {
            setImageResource(R.drawable.ic_more_24)
            setColorFilter(getColor(R.color.text_secondary))
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
            contentDescription = "Действия с постом"
            isClickable = true
            isFocusable = true
        }
        menuButton.setOnClickListener { showPostMenu(menuButton, post) }
        header.addView(menuButton)
        content.addView(header)

        if (post.title != post.body) {
            content.addView(TextView(this).apply {
                text = post.title
                textSize = 19f
                setPigeonFont(PigeonWeight.SEMIBOLD)
                setTextColor(getColor(R.color.text_primary))
                setPadding(0, dp(13), 0, dp(5))
                setLineSpacing(dp(2).toFloat(), 1f)
            })
        }
        val postBody = TextView(this).apply {
            text = post.body
            textSize = 15f
            setPigeonFont(PigeonWeight.REGULAR)
            setTextColor(getColor(R.color.text_primary))
            setPadding(0, dp(4), 0, dp(6))
            setLineSpacing(dp(3).toFloat(), 1f)
            maxLines = if (post.expanded) Int.MAX_VALUE else 5
            ellipsize = if (post.expanded) null else android.text.TextUtils.TruncateAt.END
        }
        content.addView(postBody)
        if (post.body.length > 220) {
            content.addView(TextView(this).apply {
                text = if (post.expanded) "Свернуть" else "Ещё"
                textSize = 13f
                setPigeonFont(PigeonWeight.SEMIBOLD)
                setTextColor(getColor(R.color.accent_soft_text))
                setPadding(0, dp(2), 0, dp(4))
                setOnClickListener {
                    post.expanded = !post.expanded
                    renderPosts()
                }
            })
        }

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, 0)
        }
        footer.addView(actionCounter(
            if (post.liked) R.drawable.ic_action_like_filled else R.drawable.ic_action_like_outline,
            post.likes
        ) {
            post.liked = !post.liked
            post.likes += if (post.liked) 1 else -1
            renderPosts()
        })
        footer.addView(actionCounter(R.drawable.ic_comment_24, post.comments) {
            post.commentsExpanded = !post.commentsExpanded
            renderPosts()
        })
        footer.addView(actionCounter(R.drawable.ic_action_share) { sharePost(post) })
        footer.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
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
                savePosts()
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
        alignEnd: Boolean = false,
        onClick: (() -> Unit)? = null
    ) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(ImageView(this@ChannelActivity).apply {
            setImageResource(icon)
            setColorFilter(getColor(R.color.text_secondary))
            layoutParams = LinearLayout.LayoutParams(dp(18), dp(18))
            contentDescription = "Действие"
        })
        if (count != null) {
            addView(TextView(this@ChannelActivity).apply {
                text = count.toString()
                textSize = 12f
                setPigeonFont(PigeonWeight.MEDIUM)
                setTextColor(getColor(R.color.text_secondary))
                setPadding(dp(5), 0, 0, 0)
            })
        }
        minimumHeight = dp(36)
        setPadding(dp(8), dp(6), dp(10), dp(6))
        if (alignEnd) layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.END }
        onClick?.let { setOnClickListener { it() } }
    }

    private fun sharePost(post: ChannelPost) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "$channelTitle: ${post.body}")
        }
        startActivity(Intent.createChooser(intent, "Поделиться публикацией"))
    }

    // Публикации канала хранятся отдельно для каждого канала, чтобы лайки,
    // закрепления, правки и новые посты переживали перезапуск приложения.
    private fun channelPreferences() = getSharedPreferences("pigeon_channels_v1", MODE_PRIVATE)

    private fun savePosts() {
        val array = JSONArray()
        posts.forEach { post ->
            val comments = JSONArray()
            post.commentItems.forEach { comment ->
                comments.put(JSONObject().apply {
                    put("id", comment.id)
                    put("author", comment.author)
                    put("body", comment.body)
                    put("time", comment.time)
                    put("isMine", comment.isMine)
                    put("likes", comment.likes)
                    put("isLiked", comment.isLiked)
                    put("edited", comment.edited)
                    if (comment.replyToAuthor != null) put("replyToAuthor", comment.replyToAuthor)
                    if (comment.replyToId != null) put("replyToId", comment.replyToId)
                })
            }
            array.put(JSONObject().apply {
                put("title", post.title)
                put("body", post.body)
                put("time", post.time)
                put("views", post.views)
                put("comments", post.comments)
                put("pinned", post.pinned)
                put("saved", post.saved)
                put("likes", post.likes)
                put("liked", post.liked)
                put("edited", post.edited)
                put("expanded", post.expanded)
                put("commentsExpanded", post.commentsExpanded)
                put("showAllComments", post.showAllComments)
                put("commentItems", comments)
            })
        }
        channelPreferences().edit().putString("posts:$channelTitle", array.toString()).apply()
    }

    private fun restorePosts() {
        val raw = channelPreferences().getString("posts:$channelTitle", null) ?: return
        runCatching {
            val array = JSONArray(raw)
            val restored = mutableListOf<ChannelPost>()
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                val comments = mutableListOf<PostComment>()
                val commentArray = item.optJSONArray("commentItems") ?: JSONArray()
                for (c in 0 until commentArray.length()) {
                    val comment = commentArray.getJSONObject(c)
                    comments.add(PostComment(
                        id = comment.optString("id", java.util.UUID.randomUUID().toString()),
                        author = comment.optString("author"),
                        body = comment.optString("body"),
                        time = comment.optString("time", "сейчас"),
                        isMine = comment.optBoolean("isMine"),
                        replyToAuthor = if (comment.has("replyToAuthor")) comment.optString("replyToAuthor") else null,
                        replyToId = if (comment.has("replyToId")) comment.optString("replyToId") else null,
                        likes = comment.optInt("likes"),
                        isLiked = comment.optBoolean("isLiked"),
                        edited = comment.optBoolean("edited")
                    ))
                }
                restored.add(ChannelPost(
                    title = item.optString("title"),
                    body = item.optString("body"),
                    time = item.optString("time"),
                    views = item.optInt("views"),
                    comments = item.optInt("comments"),
                    pinned = item.optBoolean("pinned"),
                    saved = item.optBoolean("saved"),
                    likes = item.optInt("likes"),
                    liked = item.optBoolean("liked"),
                    edited = item.optBoolean("edited"),
                    expanded = item.optBoolean("expanded"),
                    commentsExpanded = item.optBoolean("commentsExpanded"),
                    showAllComments = item.optBoolean("showAllComments"),
                    commentItems = comments
                ))
            }
            posts.clear()
            posts.addAll(restored)
        }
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
    }
}




