package com.kottvse.suspiciouspigeon.wall

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import com.kottvse.suspiciouspigeon.ui.postActions
import com.kottvse.suspiciouspigeon.ui.addPostText
import com.kottvse.suspiciouspigeon.ui.postMenuButton
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets
import com.kottvse.suspiciouspigeon.ui.FullscreenTextEditor
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.NestedScrollView
import com.google.android.material.card.MaterialCardView
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.comments.InlineCommentsView
import com.kottvse.suspiciouspigeon.comments.PostComment
import com.kottvse.suspiciouspigeon.chats.ChatsActivity
import com.kottvse.suspiciouspigeon.profille.ProfileActivity
import com.kottvse.suspiciouspigeon.profille.bindAvatar
import com.kottvse.suspiciouspigeon.profille.profilePrefs
import com.kottvse.suspiciouspigeon.profille.initials
import com.kottvse.suspiciouspigeon.settings.SettingsActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Главный экран ленты с локальными тестовыми публикациями.
class WallActivity : AppCompatActivity() {
    private var ownName = "Александр Воронов"
    private var ownTag = "@voronov"
    private var ownPhoto: String? = null
    private lateinit var feed: LinearLayout
    private val feedOpenedAt = System.currentTimeMillis()
    private val timestamps = mutableListOf<Pair<TextView, WallPost>>()
    private val refreshTimes = object : Runnable {
        override fun run() {
            var next = 60L
            timestamps.forEach { (view, post) ->
                val age = postAge(post)
                val label = metadataLabel(post, age)
                if (view.text != label) view.text = label
                next = minOf(next, if (age < 60) 1L else 60 - age % 60)
            }
            feed.postDelayed(this, next * 1000)
        }
    }

    override fun onStart() {
        super.onStart()
        feed.post(refreshTimes)
    }

    private lateinit var feedScroll: NestedScrollView
    private val threadDraft by viewModels<WallThreadDraft>()
    private lateinit var threadEditor: WallThreadEditor
    private lateinit var threadContent: WallThreadContent
    private val posts = mutableListOf(
        WallPost("Городские новости", "@city_news", "Канал", "🌇", "Сегодня в городе пройдёт открытая встреча жителей. Начало в 18:30 на центральной площади. Приходите обсудить планы на лето!", 2, 14, 238, false, false, 18),
        WallPost("Александр Воронов", "@voronov", "Тред", "АВ", "Кто уже был на новой кофейне рядом с парком? Думаю заглянуть на выходных — поделитесь впечатлениями.", 8, 5, 96, true, false, 75),
        WallPost("Книжный клуб", "@read_together", "Канал", "📚", "В эту субботу обсуждаем «Мастера и Маргариту». Можно присоединиться даже если не успели дочитать: сначала поговорим о любимых главах.", 12, 9, 412, false, true, 3_900),
        WallPost("Мария Лебедева", "@masha_l", "Тред", "МЛ", "Небольшой фотоотчёт с нашей прогулки по набережной. Погода наконец-то порадовала, а вечером был очень красивый закат над рекой.", 15, 3, 184, false, false, 86_400),
        WallPost("Соседи района", "@district", "Канал", "🏘", "Напоминание: завтра с 10:00 до 13:00 будут ремонтировать детскую площадку. Пожалуйста, не оставляйте там велосипеды и самокаты.", 4, 7, 529, false, false, 172_800),
        WallPost("Анна Смирнова", "@anna_s", "Тред", "АС", "Доброе утро! Сегодня отличный день, чтобы прогуляться после работы. Кто-нибудь хочет присоединиться?", 6, 4, 73, false, false, 245),
        WallPost("Кофейня у парка", "@park_coffee", "Канал", "☕", "Сегодня у нас сезонный напиток — раф с малиной. Работаем до 21:00, будем рады видеть вас.", 9, 6, 307, false, false, 1_800),
        WallPost("Дмитрий Орлов", "@d_orlov", "Тред", "ДО", "Подскажите, где в районе можно спокойно поработать с ноутбуком пару часов? Ищу место с хорошим интернетом.", 3, 11, 120, false, false, 7_200),
        WallPost("Объявления района", "@local_info", "Канал", "📌", "На выходных во дворе пройдет небольшой обмен книгами и настольными играми. Можно принести то, чем готовы поделиться.", 7, 2, 448, false, false, 21_600),
        WallPost("Екатерина", "@katya", "Тред", "ЕК", "Первый раз пробежала пять километров без остановки. Маленькая победа, но очень рада!", 21, 8, 201, false, false, 90_000),
        WallPost("Музыкальный клуб", "@music_club", "Канал", "🎵", "Собираем плейлист для встречи в пятницу. Напишите в комментариях, какую песню обязательно добавить.", 18, 15, 690, false, false, 259_200),
        WallPost("Сергей Волков", "@s_volkov", "Тред", "СВ", "Кто-нибудь ездил недавно на озеро за городом? Интересует состояние дороги и где лучше оставить машину.", 5, 6, 152, false, false, 604_800),
        WallPost("Волонтёры", "@help_local", "Канал", "🤝", "В воскресенье нужна помощь разобрать коробки с вещами для приюта. Если можете присоединиться хотя бы на час — напишите нам.", 13, 4, 381, false, false, 1_209_600)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_wall)
        // Insets держат верхний контент ниже выреза камеры и системной строки состояния.
        findViewById<android.view.View>(R.id.main).applySystemAndImeInsets()

        setupBottomNavigation()
        feed = findViewById(R.id.wallFeedContainer)
        feedScroll = findViewById(R.id.wallFeedScroll)
        threadEditor = WallThreadEditor(this, threadDraft, ::showPublishedThread)
        threadDraft.store.all().forEach { posts.add(newThreadPost(it)) }
        threadContent = threadEditor.content
        threadEditor.restore()
        // Кнопка профиля в шапке открывает редактируемый профиль текущего пользователя.
        findViewById<TextView>(R.id.wallUserAvatar).setOnClickListener {
            startActivity(Intent(this, ProfileActivity::class.java))
        }

        // Плавающая кнопка открывает создание публикации.
        findViewById<Button>(R.id.wallFloatingAdd).setOnClickListener { threadEditor.show() }

        // Логотип возвращает ленту к самому свежему посту.
        findViewById<TextView>(R.id.wallLogo).setOnClickListener {
            feedScroll.smoothScrollTo(0, 0)
            Toast.makeText(this, "Лента обновлена", Toast.LENGTH_SHORT).show()
        }

        // В прототипе уведомления представлены простым тестовым диалогом.
        findViewById<Button>(R.id.wallNotifications).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Уведомления")
                .setMessage("Новых уведомлений пока нет.")
                .setPositiveButton("Понятно", null)
                .show()
        }
    }

    override fun onStop() {
        feed.removeCallbacks(refreshTimes)
        threadEditor.onStop()
        threadContent.stop()
        super.onStop()
    }

    override fun onDestroy() {
        threadEditor.onDestroy()
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        val name = profilePrefs.getString("name", "Александр Воронов").orEmpty()
        val tag = profilePrefs.getString("tag", "@voronov").orEmpty()
        val photo = profilePrefs.getString("avatar", null)
        if (feed.childCount > 0 && ownName == name && ownTag == tag && ownPhoto == photo) return
        ownPhoto = photo
        findViewById<TextView>(R.id.wallUserAvatar).bindAvatar(this, name, photo)
        posts.filter { it.isMine }.forEach {
            it.author = name
            it.tag = tag
            it.avatar = initials(name)
        }
        ownName = name
        ownTag = tag
        renderFeed()
    }

    // Нижняя навигация открывает только уже существующие Activity.
    private fun setupBottomNavigation() {
        val destinations = listOf(
            R.id.navWall to WallActivity::class.java,
            R.id.navChats to ChatsActivity::class.java,
            R.id.navProfile to ProfileActivity::class.java,
            R.id.navMenu to SettingsActivity::class.java
        )
        destinations.forEach { (viewId, destination) ->
            val item = findViewById<LinearLayout>(viewId)
            item.isSelected = viewId == R.id.navWall
            item.setOnClickListener {
                if (viewId != R.id.navWall) {
                    startActivity(Intent(this, destination))
                    overridePendingTransition(0, 0)
                    finish()
                }
            }
        }
    }

    // Карточки строятся из тестовых данных и сортируются по времени публикации.
    private fun renderFeed() {
        threadContent.stop()
        timestamps.clear()
        feed.removeAllViews()
        posts.sortedBy(::postAge).forEach { post ->
            feed.addView(createPostCard(post))
        }
    }

    private fun createPostCard(post: WallPost): View {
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

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(4))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val avatar = TextView(this).apply {
            text = post.avatar
            gravity = Gravity.CENTER
            textSize = 17f
            val colors = intArrayOf(
                Color.rgb(241, 229, 255), Color.rgb(255, 239, 196),
                Color.rgb(220, 244, 230), Color.rgb(255, 225, 211),
                Color.rgb(220, 238, 255), Color.rgb(250, 225, 237)
            )
            val foregrounds = intArrayOf(
                Color.rgb(112, 67, 174), Color.rgb(135, 95, 20),
                Color.rgb(43, 119, 78), Color.rgb(159, 78, 40),
                Color.rgb(52, 104, 151), Color.rgb(145, 62, 105)
            )
            val index = Math.floorMod(post.author.hashCode(), colors.size)
            setTextColor(foregrounds[index])
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(colors[index])
            }
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
        }
        if (post.isMine) avatar.bindAvatar(this, ownName)
        header.addView(avatar)

        val authorColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, dp(4), 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val author = TextView(this).apply {
            text = post.author
            textSize = 16f
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(getColor(R.color.text_primary))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val metadata = TextView(this).apply {
            text = metadataLabel(post, postAge(post))
            timestamps.add(this to post)
            textSize = 13f
            fontFeatureSettings = "tnum"
            setTextColor(getColor(R.color.text_secondary))
        }
        authorColumn.addView(author)
        authorColumn.addView(metadata)
        // Нажатие на автора открывает канал либо публичный профиль пользователя.
        authorColumn.setOnClickListener { openPostAuthor(post) }
        avatar.setOnClickListener { openPostAuthor(post) }
        header.addView(authorColumn)

        header.addView(postMenuButton { showPostMenu(it, post) })
        content.addView(header)

        addPostBody(content, post)

        val footer = createPostFooter(post)
        content.addView(footer)
        addPostComments(content, post)
        card.setOnLongClickListener {
            showPostMenu(card, post)
            true
        }
        card.addView(content)
        return card
    }

    private fun addPostBody(content: LinearLayout, post: WallPost) {
        post.thread?.let { thread ->
            threadContent.addTo(content, thread) { index, block ->
                if (post.deleting) return@addTo
                val current = post.thread ?: return@addTo
                val updated = current.copy(blocks = current.blocks.toMutableList().apply { set(index, block) })
                post.thread = updated
                threadDraft.store.saveInteraction(updated)
            }
            return
        }
        content.addPostText(post.body, post.expanded, collapsedLines = 5) { expanded ->
            post.expanded = expanded
            renderFeed()
        }
    }

    private fun createPostFooter(post: WallPost) = postActions(
        post.likes, post.liked, post.comments, post.commentsExpanded, post.views,
        onLike = {
            post.liked = !post.liked
            post.likes += if (post.liked) 1 else -1
            renderFeed()
        },
        onComments = {
            post.commentsExpanded = !post.commentsExpanded
            renderFeed()
        },
        onShare = { sharePost(post) }
    )

    private fun addPostComments(content: LinearLayout, post: WallPost) {
        // Ветка комментариев находится прямо под метриками поста, как в ленте соцсети.
        if (post.commentsExpanded) {
            content.addView(
                InlineCommentsView.create(
                    activity = this,
                    comments = post.commentItems,
                    initialCount = post.comments,
                    currentUserName = ownName,
                    isPostOwner = post.isMine,
                    showAll = post.showAllComments,
                    onShowAllChanged = { post.showAllComments = it },
                    onCountChanged = { post.comments = (post.comments + it).coerceAtLeast(0) },
                    onRefresh = { renderFeed() }
                )
            )
        }
    }

    // Меню содержит действия для всех пользователей и дополнительные действия владельца.
    private fun showPostMenu(anchor: View, post: WallPost) {
        PopupMenu(this, anchor).apply {
            menu.add("Скопировать ссылку").setOnMenuItemClickListener {
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Ссылка", "https://suspicious.pigeon/post/${post.tag.removePrefix("@")}"))
                Toast.makeText(this@WallActivity, "Ссылка скопирована", Toast.LENGTH_SHORT).show()
                true
            }
            if (post.kind == "Канал") {
                menu.add("Перейти в канал").setOnMenuItemClickListener {
                    openChannel(post)
                    true
                }
            } else {
                menu.add("Открыть профиль").setOnMenuItemClickListener {
                    openUserProfile(post)
                    true
                }
                menu.add("Написать в личные сообщения").setOnMenuItemClickListener {
                    openDirectMessage(post)
                    true
                }
            }
            menu.add("Скрыть пост").setOnMenuItemClickListener {
                posts.remove(post)
                renderFeed()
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
            if (post.isMine) {
                menu.add("Редактировать").setOnMenuItemClickListener {
                    editPost(post)
                    true
                }
                menu.add("Удалить пост").setOnMenuItemClickListener {
                    removePost(post)
                    true
                }
            }
            show()
        }
    }

    private fun openPostAuthor(post: WallPost) {
        if (post.kind == "Канал") openChannel(post) else openUserProfile(post)
    }

    private fun openChannel(post: WallPost) {
        startActivity(Intent(this, com.kottvse.suspiciouspigeon.chats.ChannelActivity::class.java).apply {
            putExtra(com.kottvse.suspiciouspigeon.chats.ChannelActivity.EXTRA_TITLE, post.author)
            putExtra(com.kottvse.suspiciouspigeon.chats.ChannelActivity.EXTRA_AVATAR, post.avatar)
        })
    }

    private fun openUserProfile(post: WallPost) {
        val intent = Intent(this, ProfileActivity::class.java)
        // Свой пост открывает собственный профиль без extras чужого пользователя.
        if (!post.isMine) {
            intent.putExtra(ProfileActivity.EXTRA_PROFILE_NAME, post.author)
            intent.putExtra(ProfileActivity.EXTRA_PROFILE_TAG, post.tag)
            intent.putExtra(ProfileActivity.EXTRA_PROFILE_AVATAR, post.avatar)
        }
        startActivity(intent)
    }

    private fun openDirectMessage(post: WallPost) {
        startActivity(Intent(this, com.kottvse.suspiciouspigeon.chats.ChatConversationActivity::class.java).apply {
            putExtra(com.kottvse.suspiciouspigeon.chats.ChatConversationActivity.EXTRA_TITLE, post.author)
            putExtra(com.kottvse.suspiciouspigeon.chats.ChatConversationActivity.EXTRA_TYPE, "Личные")
            putExtra(com.kottvse.suspiciouspigeon.chats.ChatConversationActivity.EXTRA_AVATAR, post.avatar)
        })
    }

    private fun editPost(post: WallPost) {
        if (post.deleting) return
        post.thread?.let {
            threadEditor.show(it)
            return
        }
        val input = EditText(this).apply {
            setText(post.body)
            minLines = 4
        }
        AlertDialog.Builder(this)
            .setTitle("Редактировать тред")
            .setView(FullscreenTextEditor.wrapWithExpandButton(this, input, "Редактировать тред"))
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Сохранить") { _, _ ->
                post.body = input.text.toString()
                post.edited = true
                renderFeed()
            }
            .show()
    }

    private fun newThreadPost(thread: WallThread) = WallPost(
        ownName, ownTag, "Тред", initials(ownName), thread.plainText(),
        0, 0, 1, true, false, 0, edited = thread.edited, thread = thread
    )

    private fun showPublishedThread(thread: WallThread) {
        val post = posts.firstOrNull { it.thread?.id == thread.id }
        if (post == null) {
            posts.add(0, newThreadPost(thread))
        } else {
            post.thread = thread
            post.body = thread.plainText()
            post.edited = thread.edited
        }
        renderFeed()
        feed.removeCallbacks(refreshTimes)
        refreshTimes.run()
        if (!thread.edited) feedScroll.smoothScrollTo(0, 0)
    }

    private fun removePost(post: WallPost) {
        val thread = post.thread
        if (thread == null) {
            posts.remove(post)
            renderFeed()
            return
        }
        if (post.deleting) return
        post.deleting = true
        lifecycleScope.launch {
            val removed = withContext(Dispatchers.IO) {
                runCatching { threadDraft.store.remove(thread) }.getOrDefault(false)
            }
            post.deleting = false
            if (removed) {
                posts.remove(post)
                renderFeed()
            } else toast("Не удалось удалить тред")
        }
    }

    private fun postAge(post: WallPost): Long {
        val published = post.thread?.publishedAt ?: (feedOpenedAt - post.ageSeconds * 1000)
        return ((System.currentTimeMillis() - published) / 1000).coerceAtLeast(0)
    }

    private fun metadataLabel(post: WallPost, age: Long): String =
        "${post.tag} · ${post.kind} · ${relativeTime(age)}${if (post.edited) " · ред." else ""}"

    private fun sharePost(post: WallPost) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "${post.author}: ${post.body}")
        }
        startActivity(Intent.createChooser(sendIntent, "Поделиться постом"))
    }

    // Отображаем секунды, минуты, часы, затем календарные дату и время.
    private fun relativeTime(ageSeconds: Long): String = when {
        ageSeconds < 5 -> "сейчас"
        ageSeconds < 60 -> "$ageSeconds с"
        ageSeconds < 3600 -> "${ageSeconds / 60} мин"
        ageSeconds < 86_400 -> "${ageSeconds / 3600} ч"
        else -> SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
            .format(Date(System.currentTimeMillis() - ageSeconds * 1000))
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private data class WallPost(
        var author: String,
        var tag: String,
        val kind: String,
        var avatar: String,
        var body: String,
        var likes: Int,
        var comments: Int,
        val views: Int,
        val isMine: Boolean,
        var saved: Boolean,
        val ageSeconds: Long,
        var expanded: Boolean = false,
        var liked: Boolean = false,
        var edited: Boolean = false,
        var commentsExpanded: Boolean = false,
        var showAllComments: Boolean = false,
        val commentItems: MutableList<PostComment> = mutableListOf(),
        var thread: WallThread? = null,
        var deleting: Boolean = false
    )
}
