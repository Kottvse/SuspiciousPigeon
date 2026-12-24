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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_profile)
        findViewById<View>(R.id.main).applySystemAndImeInsets()
        loadOwnProfile()
        bindProfileTarget()
        contentList = findViewById(R.id.profileContentList)
        renderProfileContent()
        setupBottomNavigation()

        findViewById<ImageButton>(R.id.profileEditButton).setOnClickListener {
            if (isOwnProfile) startActivity(Intent(this, EditProfileActivity::class.java))
        }
        findViewById<TextView>(resourceId("profileStatsMoreTile")).setOnClickListener { showStatistics() }
        findViewById<TextView>(R.id.profileAvatar).setOnClickListener {
            Toast.makeText(this, "Смена аватара появится позже", Toast.LENGTH_SHORT).show()
        }
        findViewById<View>(resourceId("profilePersonalChannel")).setOnClickListener {
            if (isOwnProfile) {
                startActivity(Intent(this, com.kottvse.suspiciouspigeon.chats.ChannelActivity::class.java).apply {
                    putExtra(com.kottvse.suspiciouspigeon.chats.ChannelActivity.EXTRA_TITLE, "Логово дачника 🎮")
                    putExtra(com.kottvse.suspiciouspigeon.chats.ChannelActivity.EXTRA_AVATAR, "ЛД")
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
