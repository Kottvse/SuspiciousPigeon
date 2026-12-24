package com.kottvse.suspiciouspigeon.profille

import android.app.Dialog
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.card.MaterialCardView
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.comments.InlineCommentsView
import com.kottvse.suspiciouspigeon.comments.PostComment
import com.kottvse.suspiciouspigeon.chats.ChatConversationActivity
import com.kottvse.suspiciouspigeon.chats.ChatsActivity
import com.kottvse.suspiciouspigeon.settings.SettingsActivity
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets
import com.kottvse.suspiciouspigeon.wall.WallActivity

// Профиль показывает основную статистику и публикации пользователя.
class ProfileActivity : AppCompatActivity() {
    private lateinit var contentList: LinearLayout
    private var ownName = "Александр Воронов"
    private var ownTag = "@voronov"
    private var ownAbout = "Люблю городские прогулки, книги и хорошие разговоры."
    private var displayedProfileName = ownName
    private var isOwnProfile = true
    private val badgeItems = listOf("8 лет вместе!")
    private val achievementItems = listOf(
        "Голос сообщества F", "Страницы, которые жду", "Покоритель страниц F",
        "Слова, которые ценят", "Коллекционер чудес F"
    )
    private val visibleBadges = badgeItems.toMutableSet()
    private val visibleAchievements = achievementItems.toMutableSet()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_profile)
        findViewById<View>(R.id.main).applySystemAndImeInsets()
        moveBadgeSectionsBelowStatistics()
        loadOwnProfile()
        bindProfileTarget()
        contentList = findViewById(R.id.profileContentList)
        renderProfileContent()
        setupBottomNavigation()

        findViewById<ImageButton>(R.id.profileEditButton).setOnClickListener {
            if (isOwnProfile) startActivity(Intent(this, EditProfileActivity::class.java))
        }
        findViewById<TextView>(resourceId("profileStatsMoreTile")).setOnClickListener { showStatistics() }
        findViewById<TextView>(resourceId("profileLevelsHelp")).setOnClickListener { showLevelInfo() }
        findViewById<TextView>(resourceId("profileBadgesShowAll")).setOnClickListener {
            showCollection("Бейджи", badgeItems)
        }
        findViewById<TextView>(resourceId("profileAchievementsShowAll")).setOnClickListener {
            showCollection("Ачивки", achievementItems)
        }
        findViewById<TextView>(resourceId("profileBadgesEdit")).setOnClickListener {
            editCollection("Бейджи", badgeItems, visibleBadges) { renderBadges() }
        }
        findViewById<TextView>(resourceId("profileAchievementsEdit")).setOnClickListener {
            editCollection("Ачивки", achievementItems, visibleAchievements) { renderAchievements() }
        }
        renderBadges()
        renderAchievements()
        findViewById<TextView>(R.id.profileAvatar).setOnClickListener {
            Toast.makeText(this, "Смена аватара появится позже", Toast.LENGTH_SHORT).show()
        }
        findViewById<View>(resourceId("profilePersonalChannel")).setOnClickListener {
            if (isOwnProfile) {
                startActivity(Intent(this, com.kottvse.suspiciouspigeon.chats.ChannelActivity::class.java).apply {
                    putExtra(com.kottvse.suspiciouspigeon.chats.ChannelActivity.EXTRA_TITLE, "Логово дачника 🎮")
                    putExtra(com.kottvse.suspiciouspigeon.chats.ChannelActivity.EXTRA_AVATAR, "ЛД")
                        putExtra(com.kottvse.suspiciouspigeon.chats.ChannelActivity.EXTRA_OWNED, true)
                })
            }
        }
    }

    override fun onResume() {
        super.onResume()
        loadOwnProfile()
        bindProfileTarget()
        if (::contentList.isInitialized) renderProfileContent()
    }

    private fun loadOwnProfile() {
        getSharedPreferences("profile", MODE_PRIVATE).also { preferences ->
            ownName = preferences.getString("name", ownName) ?: ownName
            ownTag = preferences.getString("tag", ownTag) ?: ownTag
            ownAbout = preferences.getString("about", ownAbout) ?: ownAbout
        }
    }

    // Когда профиль открыт из стены, отображаем выбранного автора и скрываем редактирование.
    private fun bindProfileTarget() {
        val targetName = intent.getStringExtra(EXTRA_PROFILE_NAME)
        val isOwn = targetName == null ||
            targetName.equals(ownName, ignoreCase = true) ||
            intent.getStringExtra(EXTRA_PROFILE_TAG) == ownTag
        isOwnProfile = isOwn
        val shownName = if (isOwn) ownName else targetName.orEmpty()
        displayedProfileName = shownName
        findViewById<TextView>(R.id.profileName).text = shownName
        findViewById<TextView>(R.id.profileTag).text =
            if (isOwn) ownTag else intent.getStringExtra(EXTRA_PROFILE_TAG) ?: "@user"
        findViewById<TextView>(resourceId("profileAccountId")).text =
            "#" + (intent.getStringExtra(EXTRA_PROFILE_ID) ?: if (isOwn) "1826017357" else "2050385976")
        findViewById<TextView>(R.id.profileAvatar).text =
            if (isOwn) "АВ" else intent.getStringExtra(EXTRA_PROFILE_AVATAR) ?: shownName.take(1)
        findViewById<TextView>(R.id.profileAbout).text =
            if (isOwn) ownAbout else "Профиль пользователя"
        findViewById<View>(resourceId("profilePersonalChannel")).visibility =
            if (isOwn) View.VISIBLE else View.GONE
        findViewById<View>(resourceId("profileBadgesEdit")).visibility = if (isOwn) View.VISIBLE else View.GONE
        findViewById<View>(resourceId("profileAchievementsEdit")).visibility = if (isOwn) View.VISIBLE else View.GONE
        findViewById<TextView>(resourceId("profileTestBadge")).visibility =
            if (badgeItems.first() in visibleBadges) View.VISIBLE else View.GONE
        findViewById<ImageButton>(R.id.profileEditButton).visibility =
            if (isOwn) View.VISIBLE else View.GONE
        findViewById<ImageButton>(R.id.profileBackButton).visibility =
            if (isOwn) View.GONE else View.VISIBLE
        findViewById<ImageButton>(R.id.profileBackButton).setOnClickListener { finish() }
        findViewById<LinearLayout>(R.id.profileActionRow).visibility =
            if (isOwn) View.GONE else View.VISIBLE
        findViewById<Button>(R.id.profileMessageButton).setOnClickListener {
            startActivity(Intent(this, ChatConversationActivity::class.java).apply {
                putExtra(ChatConversationActivity.EXTRA_TITLE, shownName)
                putExtra(ChatConversationActivity.EXTRA_TYPE, "Личные")
                putExtra(ChatConversationActivity.EXTRA_AVATAR, intent.getStringExtra(EXTRA_PROFILE_AVATAR) ?: shownName.take(1))
            })
        }
        val friendButton = findViewById<Button>(resourceId("profileFriendButton"))
        val friendKey = "friend_state_${findViewById<TextView>(R.id.profileTag).text}"
        val friendPreferences = getSharedPreferences("profile_relationships", MODE_PRIVATE)
        fun updateFriendLabel() {
            friendButton.text = when (friendPreferences.getInt(friendKey, 0)) {
                1 -> "Заявка отправлена"
                2 -> "В друзьях"
                else -> "Добавить в друзья"
            }
        }
        updateFriendLabel()
        friendButton.setOnClickListener {
            val nextState = (friendPreferences.getInt(friendKey, 0) + 1) % 3
            friendPreferences.edit().putInt(friendKey, nextState).apply()
            updateFriendLabel()
            if (nextState == 1) toast("Заявка в друзья отправлена")
        }
    }

    // Порядок вкладок одинаков на стене, в чатах, профиле и меню настроек.
    private fun setupBottomNavigation() {
        val destinations = listOf(
            R.id.navWall to WallActivity::class.java,
            R.id.navChats to ChatsActivity::class.java,
            R.id.navProfile to ProfileActivity::class.java,
            resourceId("navMenu") to SettingsActivity::class.java
        )
        destinations.forEach { (id, destination) ->
            val item = findViewById<LinearLayout>(id)
            item.isSelected = id == R.id.navProfile && isOwnProfile
            item.setOnClickListener {
                if (id == R.id.navProfile && !isOwnProfile) {
                    startActivity(Intent(this, ProfileActivity::class.java))
                    overridePendingTransition(0, 0)
                    finish()
                } else if (id != R.id.navProfile) {
                    startActivity(Intent(this, destination))
                    overridePendingTransition(0, 0)
                    finish()
                }
            }
        }
    }

    private val profilePosts = mutableListOf(
        ProfilePost("Кто-нибудь был на новой кофейне рядом с парком?", 8, 3, 96, "2 часа назад"),
        ProfilePost("Небольшой фотоотчёт с прогулки по набережной.", 8, 3, 184, "Вчера"),
        ProfilePost("Сегодня отличный день, чтобы начать что-то новое.", 8, 3, 201, "10 июня")
    )

    private fun moveBadgeSectionsBelowStatistics() {
        val badges = findViewById<View>(resourceId("profileBadgesCard"))
        val achievements = findViewById<View>(resourceId("profileAchievementsCard"))
        val parent = badges.parent as? LinearLayout ?: return
        parent.removeView(badges)
        parent.removeView(achievements)
        val statsIndex = parent.indexOfChild(findViewById<View>(resourceId("profileStatsCard")))
        parent.addView(badges, statsIndex + 1)
        parent.addView(achievements, statsIndex + 2)
    }

    private fun renderBadges() {
        val badge = findViewById<LinearLayout>(resourceId("profileBadgeItem"))
        val visible = badgeItems.firstOrNull { it in visibleBadges }
        badge.visibility = if (visible == null) View.GONE else View.VISIBLE
        if (visible != null) findViewById<TextView>(resourceId("profileBadgeCaption")).text = visible
        findViewById<TextView>(resourceId("profileTestBadge")).visibility =
            if (visible != null) View.VISIBLE else View.GONE
    }

    private fun renderAchievements() {
        val list = findViewById<LinearLayout>(resourceId("profileAchievementsList"))
        list.removeAllViews()
        val colors = listOf(0xFFFFD6B8.toInt(), 0xFFDCEBFF.toInt(), 0xFFE9DDF7.toInt(), 0xFFFFD9E5.toInt(), 0xFFD8F0E2.toInt())
        achievementItems.filter { it in visibleAchievements }.forEachIndexed { index, title ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(88), -2).apply { marginEnd = dp(8) }
            }
            val emblem = TextView(this).apply {
                text = listOf("✦", "▤", "★", "❝", "◇")[index % 5]
                gravity = Gravity.CENTER
                textSize = 25f
                setTextColor(getColor(R.color.avatar_foreground))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(colors[index % colors.size])
                    setStroke(dp(1), getColor(R.color.navigation_active))
                }
            }
            item.addView(emblem, LinearLayout.LayoutParams(dp(58), dp(58)))
            item.addView(TextView(this).apply {
                text = title
                gravity = Gravity.CENTER
                textSize = 11f
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, dp(6), 0, 0)
            })
            list.addView(item)
        }
    }

    private fun showCollection(title: String, items: List<String>) {
        if (title == "Бейджи") {
            val dialog = Dialog(this)
            val page = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    cornerRadius = dp(24).toFloat()
                    setColor(getColor(R.color.background))
                }
                setPadding(dp(20), dp(18), dp(20), dp(20))
            }
            page.addView(TextView(this).apply {
                text = title
                textSize = 20f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(getColor(R.color.text_primary))
                setPadding(0, 0, 0, dp(14))
            })
            items.forEach { badgeName ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(16).toFloat()
                        setColor(getColor(R.color.block))
                    }
                }
                row.addView(android.widget.ImageView(this).apply {
                    setImageResource(R.drawable.ic_badge_anniversary)
                    contentDescription = badgeName
                }, LinearLayout.LayoutParams(dp(64), dp(64)))
                row.addView(TextView(this).apply {
                    text = badgeName
                    textSize = 15f
                    setTextColor(getColor(R.color.text_primary))
                    setPadding(dp(12), 0, 0, 0)
                })
                page.addView(row)
            }
            page.addView(TextView(this).apply {
                text = "Готово"
                gravity = Gravity.CENTER
                textSize = 14f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(getColor(R.color.navigation_active))
                setPadding(0, dp(16), 0, dp(4))
                setOnClickListener { dialog.dismiss() }
            })
            dialog.setContentView(page)
            dialog.show()
            dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
            dialog.window?.setLayout(dp(340), -2)
            return
        }
        AlertDialog.Builder(this, R.style.ThemeOverlay_SuspiciousPigeon_AlertDialog)
            .setTitle(title)
            .setItems(items.toTypedArray(), null)
            .setPositiveButton("Готово", null)
            .show()
    }

    private fun editCollection(
        title: String,
        items: List<String>,
        selected: MutableSet<String>,
        onSaved: () -> Unit
    ) {
        val checked = BooleanArray(items.size) { items[it] in selected }
        AlertDialog.Builder(this, R.style.ThemeOverlay_SuspiciousPigeon_AlertDialog)
            .setTitle("Что показывать: $title")
            .setMultiChoiceItems(items.toTypedArray(), checked) { _, which, isChecked -> checked[which] = isChecked }
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Сохранить") { _, _ ->
                selected.clear()
                items.forEachIndexed { index, item -> if (checked[index]) selected.add(item) }
                onSaved()
            }
            .show()
    }

    private fun renderProfileContent() {
        contentList.removeAllViews()
        profilePosts.forEach { contentList.addView(createContentCard(it)) }
        findViewById<TextView>(resourceId("profilePostsCount")).text =
            listOf("☏", "Посты", profilePosts.size.toString()).joinToString(System.lineSeparator())
    }

    private fun createContentCard(post: ProfilePost): View {
        val card = MaterialCardView(this).apply {
            radius = dp(15).toFloat()
            cardElevation = dp(1).toFloat()
            strokeWidth = dp(1)
            strokeColor = getColor(R.color.outline)
            setCardBackgroundColor(getColor(R.color.block))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(10)
                marginStart = dp(4)
                marginEnd = dp(4)
            }
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(13), dp(12), dp(13), dp(10))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = displayedProfileName
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(getColor(R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        header.addView(TextView(this).apply {
            text = post.time + if (post.edited) " · ред." else ""
            textSize = 11f
            setTextColor(getColor(R.color.text_secondary))
        })
        header.addView(TextView(this).apply {
            text = "⋮"
            gravity = Gravity.CENTER
            textSize = 23f
            setTextColor(getColor(R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32))
            contentDescription = "Действия с публикацией"
            setOnClickListener { showProfilePostMenu(this, post) }
        })
        content.addView(header)
        content.addView(TextView(this).apply {
            text = post.body
            textSize = 15f
            setTextColor(getColor(R.color.text_primary))
            setPadding(0, dp(7), 0, dp(8))
        })

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(3), 0, 0)
        }
        footer.addView(profilePostAction(
            if (post.liked) R.drawable.ic_action_like_filled else R.drawable.ic_action_like_outline,
            post.likes.toString(),
            iconTint = if (post.liked) null else R.color.text_secondary,
            countColor = if (post.liked) R.color.error else R.color.text_secondary
        ) {
            post.liked = !post.liked
            post.likes = (post.likes + if (post.liked) 1 else -1).coerceAtLeast(0)
            renderProfileContent()
        })
        footer.addView(profilePostAction(R.drawable.ic_nav_chats, post.comments.toString()) {
            post.commentsExpanded = !post.commentsExpanded
            renderProfileContent()
        })
        footer.addView(profilePostAction(R.drawable.ic_action_share, "Поделиться") {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "$displayedProfileName: ${post.body}")
            }
            startActivity(Intent.createChooser(shareIntent, "Поделиться публикацией"))
        })
        footer.addView(profilePostAction(R.drawable.ic_action_views, post.views.toString(), alignEnd = true) {})
        content.addView(footer)
        if (post.commentsExpanded) {
            content.addView(InlineCommentsView.create(
                activity = this,
                comments = post.commentItems,
                initialCount = post.comments,
                currentUserName = ownName,
                isPostOwner = isOwnProfile,
                showAll = post.showAllComments,
                onShowAllChanged = { post.showAllComments = it },
                onCountChanged = { post.comments = (post.comments + it).coerceAtLeast(0) },
                onRefresh = { renderProfileContent() }
            ))
        }
        card.addView(content)
        card.setOnLongClickListener {
            showProfilePostMenu(it, post)
            true
        }
        return card
    }

    private fun profilePostAction(
        icon: Int,
        label: String,
        alignEnd: Boolean = false,
        iconTint: Int? = R.color.text_secondary,
        countColor: Int = R.color.text_secondary,
        onClick: () -> Unit
    ) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = if (alignEnd) {
            LinearLayout.LayoutParams(0, dp(28), 1f).apply { gravity = Gravity.END }
        } else LinearLayout.LayoutParams(-2, dp(28))
        addView(android.widget.ImageView(this@ProfileActivity).apply {
            setImageResource(icon)
            iconTint?.let { imageTintList = android.content.res.ColorStateList.valueOf(getColor(it)) }
            layoutParams = LinearLayout.LayoutParams(dp(16), dp(16))
        })
        addView(TextView(this@ProfileActivity).apply {
            text = label
            textSize = 12f
            setTextColor(getColor(countColor))
            setPadding(dp(4), 0, dp(12), 0)
        })
        setOnClickListener { onClick() }
    }

    private fun showProfilePostMenu(anchor: View, post: ProfilePost) {
        PopupMenu(this, anchor).apply {
            menu.add(if (post.saved) "Убрать из закладок" else "Добавить в закладки").setOnMenuItemClickListener {
                post.saved = !post.saved
                toast(if (post.saved) "Добавлено в закладки" else "Убрано из закладок")
                true
            }
            menu.add("Скопировать текст").setOnMenuItemClickListener {
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Публикация", post.body))
                toast("Текст скопирован")
                true
            }
            if (isOwnProfile) menu.add("Редактировать").setOnMenuItemClickListener {
                val input = EditText(this@ProfileActivity).apply { setText(post.body); minLines = 3 }
                AlertDialog.Builder(this@ProfileActivity)
                    .setTitle("Редактировать публикацию")
                    .setView(input)
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Сохранить") { _, _ ->
                        val updated = input.text.toString().trim()
                        if (updated.isNotEmpty()) {
                            post.body = updated
                            post.edited = true
                            renderProfileContent()
                        }
                    }.show()
                true
            }
            if (isOwnProfile) menu.add("Удалить публикацию").setOnMenuItemClickListener {
                AlertDialog.Builder(this@ProfileActivity)
                    .setMessage("Удалить эту публикацию?")
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Удалить") { _, _ ->
                        profilePosts.remove(post)
                        renderProfileContent()
                    }.show()
                true
            }
            show()
        }
    }

    private fun showLevelInfo() {
        val levels = listOf(
            "Закаленное Тело" to 10,
            "Начальный Элемент" to 140,
            "Преобразование Ци" to 350,
            "Разделение и Воссоединение" to 400,
            "Истинный Элемент" to 600,
            "Бессмертное Вознесение" to 1000,
            "Трансцендентность" to 1500,
            "Святой" to 3000,
            "Святой король" to 5000,
            "Возвращение Происхождения" to 8000,
            "Король Происхождения" to 15000,
            "Источник Дао" to 25000,
            "Псевдо-Император" to 40000,
            "Император" to 60000,
            "Печать Дао" to 70000,
            "Полуоткрытые небеса" to 80000,
            "Открытые Небеса" to 90000,
            "Созидание" to 100000
        )
        val dialog = Dialog(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(getColor(R.color.background))
                cornerRadius = dp(24).toFloat()
            }
            setPadding(dp(20), dp(18), dp(20), dp(22))
        }
        content.addView(TextView(this).apply {
            text = "Уровни и опыт"
            textSize = 20f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.text_primary))
            setPadding(0, 0, 0, dp(8))
        })
        content.addView(TextView(this).apply {
            text = "Количество опыта, необходимое для достижения каждого уровня"
            textSize = 13f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, 0, 0, dp(10))
        })
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        levels.forEachIndexed { index, (name, xp) ->
            rows.addView(TextView(this).apply {
                text = "${index + 1}. $name — $xp опыта"
                textSize = 15f
                setTextColor(getColor(R.color.text_primary))
                setPadding(0, dp(7), 0, dp(7))
            })
        }
        val scroll = android.widget.ScrollView(this).apply { addView(rows) }
        content.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        content.addView(TextView(this).apply {
            text = "Закрыть"
            gravity = Gravity.CENTER
            textSize = 14f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.navigation_active))
            setPadding(0, dp(14), 0, 0)
            setOnClickListener { dialog.dismiss() }
        })
        dialog.setContentView(content)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(.45f)
            setLayout(-1, (resources.displayMetrics.heightPixels * .82f).toInt())
            setGravity(Gravity.BOTTOM)
        }
    }

    private fun showStatistics() {
        val dialog = Dialog(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(18), dp(22), dp(20))
            background = GradientDrawable().apply {
                setColor(getColor(R.color.background))
                cornerRadius = dp(26).toFloat()
            }
        }
        content.addView(TextView(this).apply {
            text = "Статистика"
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(getColor(R.color.text_primary))
            setPadding(0, 0, 0, dp(12))
        })
        listOf(
            "◉" to ("Прочтений" to "4.5K"),
            "♡" to ("Лайки" to "4.3K"),
            "♙" to ("Друзья" to "1"),
            "♧" to ("Подписчики" to "1"),
            "☏" to ("Посты" to "12"),
            "☏☏" to ("Комментарии" to "3"),
            "▦" to ("Дата регистрации" to "09.01.2026")
        ).forEach { (icon, pair) ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(52)
            }
            row.addView(TextView(this).apply {
                text = icon
                textSize = 21f
                setTextColor(getColor(R.color.text_primary))
                layoutParams = LinearLayout.LayoutParams(dp(42), -2)
            })
            row.addView(TextView(this).apply {
                text = pair.first
                textSize = 15f
                setTextColor(getColor(R.color.text_primary))
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            })
            row.addView(TextView(this).apply {
                text = pair.second
                textSize = 15f
                setTextColor(getColor(R.color.text_primary))
            })
            content.addView(row)
        }
        dialog.setContentView(content)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(.4f)
            setLayout(-1, WindowManager.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
        }
    }

    private fun resourceId(name: String): Int = resources.getIdentifier(name, "id", packageName)

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private data class ProfilePost(
        var body: String,
        var likes: Int,
        var comments: Int,
        val views: Int,
        val time: String,
        var liked: Boolean = false,
        var saved: Boolean = false,
        var edited: Boolean = false,
        var commentsExpanded: Boolean = false,
        var showAllComments: Boolean = false,
        val commentItems: MutableList<PostComment> = mutableListOf()
    )

    companion object {
        const val EXTRA_PROFILE_NAME = "profile_name"
        const val EXTRA_PROFILE_TAG = "profile_tag"
        const val EXTRA_PROFILE_AVATAR = "profile_avatar"
        const val EXTRA_PROFILE_ID = "profile_id"
    }
}
