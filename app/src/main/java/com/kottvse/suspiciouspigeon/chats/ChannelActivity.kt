package com.kottvse.suspiciouspigeon.chats

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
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
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.NestedScrollView
import com.google.android.material.card.MaterialCardView
import com.kottvse.suspiciouspigeon.R

// Отдельный экран подписки на канал и просмотра его публикаций.
class ChannelActivity : AppCompatActivity() {
    private lateinit var postList: LinearLayout
    private lateinit var channelScroll: NestedScrollView
    private lateinit var pinnedLabel: TextView
    private var channelTitle = "Городские новости"
    private var channelAvatar = "ГН"
    private var subscribed = true
    private var notificationsEnabled = true
    private val posts = mutableListOf(
        ChannelPost("Перекрытие улицы в субботу", "В эту субботу с 9:00 до 14:00 будет временно перекрыта центральная улица. Автобусы пойдут в объезд через проспект Мира.", "09:56", 238, 14, true, true),
        ChannelPost("Встреча жителей района", "Приглашаем обсудить благоустройство сквера. Встречаемся сегодня в 18:30 у главного входа. Можно прийти со своими предложениями.", "Вчера, 18:20", 412, 27, false, false),
        ChannelPost("График работы библиотеки", "На этой неделе библиотека работает по обычному расписанию. В пятницу клуб настольных игр начнётся в 19:00.", "Вчера, 10:14", 306, 11, false, false),
        ChannelPost("Новая детская площадка", "Во дворе дома 12 открыли обновлённую площадку. Спасибо всем соседям, кто помогал с организацией!", "Пн, 16:42", 891, 53, false, false)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_channel)
        // Insets держат верхний контент ниже выреза камеры и системной строки состояния.
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.channelRoot)) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        channelTitle = intent.getStringExtra(EXTRA_TITLE) ?: channelTitle
        channelAvatar = intent.getStringExtra(EXTRA_AVATAR) ?: channelAvatar
        findViewById<TextView>(R.id.channelTitle).text = channelTitle
        findViewById<TextView>(R.id.channelAvatar).text = channelAvatar
        postList = findViewById(R.id.channelPostList)
        channelScroll = findViewById(R.id.channelScroll)
        pinnedLabel = findViewById(R.id.channelPinned)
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
        val pinned = posts.firstOrNull { it.pinned }
        pinnedLabel.visibility = if (pinned == null) View.GONE else View.VISIBLE
        pinnedLabel.text = pinned?.let { "📌 ${it.body.take(64)}" } ?: ""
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
            setTextColor(getColor(R.color.white))
        })
        identity.addView(TextView(this).apply {
            text = if (post.edited) "${post.time} · ред." else post.time
            textSize = 12f
            setTextColor(getColor(android.R.color.darker_gray))
        })
        header.addView(identity)

        val menuButton = TextView(this).apply {
            text = "⋮"
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.white))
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
                setTextColor(getColor(R.color.white))
                setPadding(0, dp(10), 0, dp(4))
            })
        }
        val postBody = TextView(this).apply {
            text = post.body
            textSize = 15f
            setTextColor(getColor(R.color.white))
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
        footer.addView(TextView(this).apply {
            text = "♡ ${post.likes}"
            setTextColor(getColor(R.color.white))
            setPadding(0, dp(8), dp(16), dp(8))
            setOnClickListener {
                post.liked = !post.liked
                post.likes += if (post.liked) 1 else -1
                renderPosts()
            }
        })
        footer.addView(TextView(this).apply {
            text = "◯ ${post.comments} комментариев"
            setTextColor(getColor(R.color.white))
            setPadding(dp(6), dp(8), dp(12), dp(8))
            setOnClickListener { showComments(post) }
        })
        footer.addView(TextView(this).apply {
            text = "↗"
            setTextColor(getColor(R.color.white))
            setPadding(dp(8), dp(8), dp(12), dp(8))
            setOnClickListener { sharePost(post) }
        })
        footer.addView(TextView(this).apply {
            text = "◉ ${post.views}"
            gravity = Gravity.END
            setTextColor(getColor(android.R.color.darker_gray))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        content.addView(footer)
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
                posts.forEach { it.pinned = false }
                post.pinned = !post.pinned
                renderPosts()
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
            .setView(input)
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
            .setView(input)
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

    // Карточка канала содержит описание, ссылку и действия управления подпиской.
    private fun showChannelInfo() {
        val details = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(4))
        }
        details.addView(TextView(this).apply {
            text = "Публичный канал · @${channelTitle.lowercase().replace(" ", "_")}"
            setTextColor(getColor(R.color.navigation_active))
        })
        details.addView(TextView(this).apply {
            text = "Новости, объявления и важные события нашего сообщества."
            setTextColor(getColor(R.color.white))
            setPadding(0, dp(12), 0, dp(12))
        })
        details.addView(TextView(this).apply {
            text = "Публикации · Медиа · Файлы · Ссылки · Голосовые"
            setTextColor(getColor(android.R.color.darker_gray))
        })
        AlertDialog.Builder(this)
            .setTitle(channelTitle)
            .setView(details)
            .setNeutralButton("Скопировать ссылку") { _, _ -> toast("Ссылка канала скопирована (демо)") }
            .setNegativeButton("Закрыть", null)
            .setPositiveButton(if (subscribed) "Отписаться" else "Подписаться") { _, _ ->
                subscribed = !subscribed
                updateSubscriptionButton()
            }
            .show()
    }

    private fun showComments(post: ChannelPost) {
        val input = EditText(this).apply { hint = "Написать комментарий" }
        AlertDialog.Builder(this)
            .setTitle("Комментарии · ${post.comments}")
            .setMessage("Мария: Спасибо за информацию!\nИлья: Очень полезно.")
            .setView(input)
            .setNegativeButton("Закрыть", null)
            .setPositiveButton("Отправить") { _, _ ->
                if (input.text.isNotBlank()) {
                    post.comments += 1
                    toast("Комментарий добавлен (демо)")
                    renderPosts()
                }
            }
            .show()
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
        var expanded: Boolean = false
    )

    companion object {
        const val EXTRA_TITLE = "channel_title"
        const val EXTRA_AVATAR = "channel_avatar"
    }
}
