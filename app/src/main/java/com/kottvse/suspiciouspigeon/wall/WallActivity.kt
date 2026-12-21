package com.kottvse.suspiciouspigeon.wall

import android.content.Intent
import android.os.Bundle
import android.text.format.DateUtils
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
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.NestedScrollView
import com.google.android.material.card.MaterialCardView
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.chats.ChatsActivity
import com.kottvse.suspiciouspigeon.profille.ProfileActivity
import com.kottvse.suspiciouspigeon.settings.SettingsActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Главный экран ленты с локальными тестовыми публикациями.
class WallActivity : AppCompatActivity() {
    private lateinit var feed: LinearLayout
    private lateinit var feedScroll: NestedScrollView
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
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        setupBottomNavigation()
        feed = findViewById(R.id.wallFeedContainer)
        feedScroll = findViewById(R.id.wallFeedScroll)
        renderFeed()

        // Обе кнопки используют общий выбор типа публикации.
        findViewById<Button>(R.id.wallHeaderAdd).setOnClickListener { showCreatePostOptions() }
        findViewById<Button>(R.id.wallFloatingAdd).setOnClickListener { showCreatePostOptions() }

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

    // Нижняя навигация открывает только уже существующие Activity.
    private fun setupBottomNavigation() {
        val destinations = listOf(
            R.id.navWall to WallActivity::class.java,
            R.id.navChats to ChatsActivity::class.java,
            R.id.navSettings to SettingsActivity::class.java,
            R.id.navProfile to ProfileActivity::class.java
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
        feed.removeAllViews()
        posts.sortedBy { it.ageSeconds }.forEach { post ->
            feed.addView(createPostCard(post))
        }
    }

    private fun createPostCard(post: WallPost): View {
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

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(10))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val avatar = TextView(this).apply {
            text = post.avatar
            gravity = Gravity.CENTER
            textSize = 17f
            setTextColor(getColor(R.color.white))
            setBackgroundResource(R.drawable.navigation_item_selector)
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
        }
        header.addView(avatar)

        val authorColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, dp(4), 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val author = TextView(this).apply {
            text = post.author
            textSize = 15f
            setTextColor(getColor(R.color.white))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val metadata = TextView(this).apply {
            text = "${post.tag} · ${post.kind} · ${relativeTime(post.ageSeconds)}${if (post.edited) " · ред." else ""}"
            textSize = 12f
            setTextColor(getColor(android.R.color.darker_gray))
        }
        authorColumn.addView(author)
        authorColumn.addView(metadata)
        // Нажатие на автора открывает канал либо публичный профиль пользователя.
        authorColumn.setOnClickListener { openPostAuthor(post) }
        avatar.setOnClickListener { openPostAuthor(post) }
        header.addView(authorColumn)

        // Цветная метка дополнена словом, чтобы тип не зависел только от цвета.
        val typeBadge = TextView(this).apply {
            text = if (post.kind == "Канал") "● Канал" else "● Тред"
            textSize = 11f
            setTextColor(getColor(if (post.kind == "Канал") android.R.color.holo_red_light else R.color.navigation_active))
        }
        header.addView(typeBadge)

        val menuButton = TextView(this).apply {
            text = "⋮"
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.white))
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(44))
            contentDescription = "Действия с публикацией"
        }
        menuButton.setOnClickListener { showPostMenu(menuButton, post) }
        header.addView(menuButton)
        content.addView(header)

        val body = TextView(this).apply {
            text = post.body
            textSize = 15f
            setTextColor(getColor(R.color.white))
            setPadding(0, dp(12), 0, dp(8))
            maxLines = if (post.expanded) Int.MAX_VALUE else 3
            ellipsize = if (post.expanded) null else android.text.TextUtils.TruncateAt.END
            setOnClickListener {
                if (!post.expanded && lineCount >= 3) {
                    post.expanded = true
                    renderFeed()
                }
            }
        }
        content.addView(body)

        if (post.body.length > 130) {
            val more = TextView(this).apply {
                text = if (post.expanded) "Свернуть" else "Ещё"
                textSize = 14f
                setTextColor(getColor(R.color.navigation_active))
                setOnClickListener {
                    post.expanded = !post.expanded
                    renderFeed()
                }
            }
            content.addView(more)
        }

        // Долгое нажатие по посту открывает то же меню, что и кнопка с тремя точками.
        card.setOnLongClickListener {
            showPostMenu(card, post)
            true
        }

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
        }
        val like = TextView(this).apply {
            text = if (post.liked) "♥ ${post.likes}" else "♡ ${post.likes}"
            setTextColor(getColor(R.color.white))
            setPadding(0, 0, dp(16), 0)
            setOnClickListener {
                post.liked = !post.liked
                post.likes += if (post.liked) 1 else -1
                renderFeed()
            }
        }
        val comments = TextView(this).apply {
            text = "◯ ${post.comments}"
            setTextColor(getColor(R.color.white))
            setPadding(0, 0, dp(16), 0)
            setOnClickListener { showComments(post) }
        }
        val share = TextView(this).apply {
            text = "↗ Поделиться"
            setTextColor(getColor(R.color.white))
            setPadding(0, 0, dp(16), 0)
            setOnClickListener { sharePost(post) }
        }
        val views = TextView(this).apply {
            text = "◉ ${post.views}"
            setTextColor(getColor(android.R.color.darker_gray))
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        footer.addView(like)
        footer.addView(comments)
        footer.addView(share)
        footer.addView(views)
        content.addView(footer)
        card.addView(content)
        return card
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
                    posts.remove(post)
                    renderFeed()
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
        startActivity(Intent(this, ProfileActivity::class.java).apply {
            putExtra(ProfileActivity.EXTRA_PROFILE_NAME, post.author)
            putExtra(ProfileActivity.EXTRA_PROFILE_TAG, post.tag)
            putExtra(ProfileActivity.EXTRA_PROFILE_AVATAR, post.avatar)
        })
    }

    private fun openDirectMessage(post: WallPost) {
        startActivity(Intent(this, com.kottvse.suspiciouspigeon.chats.ChatConversationActivity::class.java).apply {
            putExtra(com.kottvse.suspiciouspigeon.chats.ChatConversationActivity.EXTRA_TITLE, post.author)
            putExtra(com.kottvse.suspiciouspigeon.chats.ChatConversationActivity.EXTRA_TYPE, "Личные")
            putExtra(com.kottvse.suspiciouspigeon.chats.ChatConversationActivity.EXTRA_AVATAR, post.avatar)
        })
    }

    private fun editPost(post: WallPost) {
        val input = EditText(this).apply {
            setText(post.body)
            minLines = 4
        }
        AlertDialog.Builder(this)
            .setTitle("Редактировать тред")
            .setView(input)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Сохранить") { _, _ ->
                post.body = input.text.toString()
                post.edited = true
                renderFeed()
            }
            .show()
    }

    // Общая кнопка добавления предлагает создать тред или публикацию канала.
    private fun showCreatePostOptions() {
        AlertDialog.Builder(this)
            .setTitle("Добавить публикацию")
            .setItems(arrayOf("Создать тред", "Создать пост в канале")) { _, choice ->
                showCreatePostDialog(if (choice == 0) "Тред" else "Канал")
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun showCreatePostDialog(kind: String) {
        val input = EditText(this).apply {
            hint = "Текст публикации"
            minLines = 4
            gravity = Gravity.TOP
        }
        AlertDialog.Builder(this)
            .setTitle(if (kind == "Тред") "Новый тред" else "Пост в канале")
            .setView(input)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Опубликовать") { _, _ ->
                val body = input.text.toString().trim()
                if (body.isNotEmpty()) {
                    posts.add(0, WallPost("Александр Воронов", "@voronov", kind, "АВ", body, 0, 0, 1, true, false, 0))
                    renderFeed()
                    feedScroll.smoothScrollTo(0, 0)
                } else {
                    toast("Введите текст публикации")
                }
            }
            .show()
    }

    private fun showComments(post: WallPost) {
        val comments = mutableListOf(
            DemoComment("Мария", "Отличная мысль!", 2, false),
            DemoComment("Илья", "Спасибо, что поделился.", 1, false),
            DemoComment("Александр", "Рад, что вам интересно.", 0, true)
        )
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        val input = EditText(this).apply { hint = "Написать комментарий" }
        comments.forEach { comment ->
            val commentBlock = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(8), 0, dp(8))
            }
            val row = TextView(this).apply {
                text = "${comment.author}: ${comment.body}"
                setTextColor(getColor(R.color.white))
                textSize = 14f
            }
            commentBlock.addView(row)

            val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val like = TextView(this).apply {
                text = "♡ ${comment.likes}   "
                setTextColor(getColor(R.color.navigation_active))
                setOnClickListener {
                    comment.likes += 1
                    text = "♥ ${comment.likes}   "
                }
            }
            val reply = TextView(this).apply {
                text = "Ответить   "
                setTextColor(getColor(R.color.navigation_active))
                setOnClickListener {
                    input.setText("@${comment.author} ")
                    input.requestFocus()
                }
            }
            actions.addView(like)
            actions.addView(reply)

            // Автор комментария может редактировать его, владелец поста — удалить.
            if (comment.isMine) {
                val edit = TextView(this).apply {
                    text = "Изменить   "
                    setTextColor(getColor(R.color.navigation_active))
                    setOnClickListener {
                        val editInput = EditText(this@WallActivity).apply { setText(comment.body) }
                        AlertDialog.Builder(this@WallActivity)
                            .setTitle("Изменить комментарий")
                            .setView(editInput)
                            .setNegativeButton("Отмена", null)
                            .setPositiveButton("Сохранить") { _, _ ->
                                comment.body = editInput.text.toString()
                                row.text = "${comment.author}: ${comment.body}"
                            }
                            .show()
                    }
                }
                actions.addView(edit)
            }
            val delete = TextView(this).apply {
                text = "Удалить"
                setTextColor(getColor(R.color.navigation_active))
                setOnClickListener {
                    comments.remove(comment)
                    list.removeView(commentBlock)
                    toast("Комментарий удалён (демо)")
                }
            }
            actions.addView(delete)
            commentBlock.addView(actions)
            list.addView(commentBlock)
        }
        list.addView(input)
        AlertDialog.Builder(this)
            .setTitle("Комментарии · ${post.comments}")
            .setView(list)
            .setNegativeButton("Закрыть", null)
            .setPositiveButton("Отправить") { _, _ ->
                if (input.text.isNotBlank()) {
                    post.comments += 1
                    toast("Комментарий добавлен (демо)")
                    renderFeed()
                }
            }
            .show()
    }

    private fun sharePost(post: WallPost) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "${post.author}: ${post.body}")
        }
        startActivity(Intent.createChooser(sendIntent, "Поделиться постом"))
    }

    // Отображаем секунды, минуты, часы, затем календарные дату и время.
    private fun relativeTime(ageSeconds: Long): String = when {
        ageSeconds < 60 -> "${ageSeconds}с"
        ageSeconds < 3600 -> "${ageSeconds / 60}м"
        ageSeconds < 86_400 -> "${ageSeconds / 3600}ч"
        else -> SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
            .format(Date(System.currentTimeMillis() - ageSeconds * 1000))
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private data class DemoComment(
        val author: String,
        var body: String,
        var likes: Int,
        val isMine: Boolean
    )

    private data class WallPost(
        val author: String,
        val tag: String,
        val kind: String,
        val avatar: String,
        var body: String,
        var likes: Int,
        var comments: Int,
        val views: Int,
        val isMine: Boolean,
        var saved: Boolean,
        val ageSeconds: Long,
        var expanded: Boolean = false,
        var liked: Boolean = false,
        var edited: Boolean = false
    )
}
