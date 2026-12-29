package com.kottvse.suspiciouspigeon.profille

import android.content.res.ColorStateList
import android.text.TextUtils
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.doOnLayout
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.card.MaterialCardView
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.comments.InlineCommentsView
import com.kottvse.suspiciouspigeon.comments.PostComment
import com.kottvse.suspiciouspigeon.chats.ChatConversationActivity
import com.kottvse.suspiciouspigeon.chats.ChatsActivity
import com.kottvse.suspiciouspigeon.settings.SettingsActivity
import com.kottvse.suspiciouspigeon.settings.securityPrefs
import com.kottvse.suspiciouspigeon.ui.ProfilePageDialog
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets
import com.kottvse.suspiciouspigeon.ui.showProfileContent
import com.kottvse.suspiciouspigeon.wall.WallActivity

// Профиль показывает основную статистику и публикации пользователя.
class ProfileActivity : com.kottvse.suspiciouspigeon.PigeonActivity() {
    private lateinit var contentList: LinearLayout
    private var ownName = "Александр Воронов"
    private var ownTag = "@voronov"
    private var ownAbout = "Люблю городские прогулки, книги и хорошие разговоры."
    private var displayedProfileName = ownName
    private var isOwnProfile = true
    private data class ProfileAward(
        val title: String,
        val description: String,
        val icon: String,
        val drawable: Int? = null,
        val progress: AchievementProgress? = null
    )

    private data class AchievementProgress(val current: Int, val goal: Int)

    private val badges = listOf(
        ProfileAward("8 лет вместе!", "Спасибо, что вы с нами!", "✦", R.drawable.ic_badge_anniversary),
        ProfileAward("Первый пост", "Опубликовали первую запись на стене.", "✎"),
        ProfileAward("Голос сообщества", "Ваши реакции и комментарии помогают другим участникам.", "♡"),
        ProfileAward("Исследователь", "Вы открыли для себя разные уголки сообщества.", "⌕")
    )
    private val achievements = listOf(
        ProfileAward(
            "Голос сообщества F ранга",
            "Ваш голос стал важной частью нашего сообщества! Это достижение отмечает ваше активное участие и вклад в обсуждения на форуме. Каждый пост — это возможность поделиться своими мыслями, идеями и опытом, а также вдохновить других участников. Продолжайте делиться знаниями и мнением, ведь ваше слово имеет значение и помогает создавать живую и увлекательную атмосферу общения!",
            "✦",
            progress = AchievementProgress(0, 1)
        ),
        ProfileAward("Страницы, которые жду", "Вы следите за новыми публикациями и поддерживаете авторов.", "▤", progress = AchievementProgress(0, 1)),
        ProfileAward("Покоритель страниц F", "Вы активно читаете и открываете для себя публикации сообщества.", "★", progress = AchievementProgress(0, 1)),
        ProfileAward("Слова, которые ценят", "Ваши комментарии помогают поддерживать доброжелательное общение.", "❝", progress = AchievementProgress(0, 1)),
        ProfileAward("Коллекционер чудес F", "Вы собрали редкие и запоминающиеся моменты сообщества.", "◇", progress = AchievementProgress(0, 1))
    )
    private val badgeItems = badges.map { it.title }
    private val achievementItems = achievements.map { it.title }
    private val visibleBadges = badgeItems.toMutableSet()
    private val visibleAchievements = achievementItems.toMutableSet()

    private val extras by lazy { getSharedPreferences("profile_extras",0) }
    private val chooseTrack = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            extras.edit().putString("track",uri.toString()).apply()
            Toast.makeText(this,"Аудио добавлено",Toast.LENGTH_SHORT).show()
        }.onFailure { Toast.makeText(this,"Файл недоступен",Toast.LENGTH_SHORT).show() }
    }

    private fun profileActions(tag: String) {
        val actions = mutableListOf("QR-код профиля")
        if (isOwnProfile) actions.addAll(listOf("История на 24 часа","Выбрать аудио","Воспроизвести аудио","Убрать аудио"))
        AlertDialog.Builder(this).setTitle(tag).setItems(actions.toTypedArray()) { _, i ->
            when (i) {
                0 -> {
                    val matrix = com.google.zxing.qrcode.QRCodeWriter().encode(tag.take(250),
                        com.google.zxing.BarcodeFormat.QR_CODE, 600,600,
                        mapOf(com.google.zxing.EncodeHintType.CHARACTER_SET to "UTF-8"))
                    val bitmap = android.graphics.Bitmap.createBitmap(600,600,android.graphics.Bitmap.Config.ARGB_8888)
                    val pixels = IntArray(360000) { if (matrix[it % 600,it / 600]) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
                    bitmap.setPixels(pixels,0,600,0,0,600,600)
                    AlertDialog.Builder(this).setTitle(tag).setView(ImageView(this).apply {
                        setImageBitmap(bitmap)
                        adjustViewBounds = true
                    }).show()
                }
                1 -> {
                    val input = EditText(this).apply {
                        hint = "Что нового?"
                        if (extras.getLong("until",0) > System.currentTimeMillis()) setText(extras.getString("story",""))
                    }
                    AlertDialog.Builder(this).setTitle("Моя история · на этом устройстве").setView(input)
                        .setPositiveButton("Сохранить") { _, _ ->
                            extras.edit().putString("story",input.text.toString()).putLong("until",System.currentTimeMillis()+86400000L).apply()
                            recreate()
                        }.setNegativeButton("Отмена",null).show()
                }
                2 -> chooseTrack.launch(arrayOf("audio/*"))
                3 -> runCatching {
                    val uri = android.net.Uri.parse(requireNotNull(extras.getString("track",null)))
                    startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"audio/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }.onFailure { Toast.makeText(this,"Выберите доступный аудиофайл",Toast.LENGTH_SHORT).show() }
                4 -> extras.edit().remove("track").apply()
            }
        }.show()
    }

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
        findViewById<TextView>(resourceId("profileFriendsTile")).setOnClickListener { showFriends() }
        findViewById<TextView>(resourceId("profilePostsCount")).setOnClickListener { openProfilePosts() }
        findViewById<TextView>(resourceId("profileCommentsTile")).setOnClickListener { showMyComments() }
        findViewById<TextView>(resourceId("profileLevelsHelp")).setOnClickListener { showLevelInfo() }
        findViewById<TextView>(resourceId("profileBadgesShowAll")).setOnClickListener {
            showCollection("Бейджи", badges)
        }
        findViewById<TextView>(resourceId("profileAchievementsShowAll")).setOnClickListener {
            showCollection("Ачивки", achievements)
        }
        findViewById<TextView>(resourceId("profileBadgesHelp")).setOnClickListener {
            showCollectionInfo(isBadges = true)
        }
        findViewById<TextView>(resourceId("profileAchievementsHelp")).setOnClickListener {
            showCollectionInfo(isBadges = false)
        }
        findViewById<TextView>(resourceId("profileBadgesEdit")).setOnClickListener {
            editCollection("Бейджи", badgeItems, visibleBadges) { renderBadges() }
        }
        findViewById<TextView>(resourceId("profileAchievementsEdit")).setOnClickListener {
            editCollection("Ачивки", achievementItems, visibleAchievements) { renderAchievements() }
        }
        renderBadges()
        renderAchievements()
        updateFriendsCount()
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
        findViewById<TextView>(R.id.profileToolbarTitle).setText(
            if (isOwn && securityPrefs.getBoolean("private", false)) R.string.pref_private else R.string.nav_profile
        )
        val shownName = if (isOwn) ownName else targetName.orEmpty()
        displayedProfileName = shownName
        val display = findViewById<TextView>(R.id.profileName)
        val statusStore = getSharedPreferences("emoji_status", MODE_PRIVATE)
        if (statusStore.getLong("until",Long.MAX_VALUE) <= System.currentTimeMillis())
            statusStore.edit().remove("status").remove("until").apply()
        display.text = if (isOwn) (shownName + " " + statusStore.getString("status", "")).trim() else shownName
        if (isOwn) {
            display.setOnClickListener {
                val choices = arrayOf("🕊️", "💻", "🎧", "🌙", "🔥", "☕", "🌴", "Убрать статус")
                AlertDialog.Builder(this).setTitle("Эмодзи-статус")
                    .setItems(choices) { _, i ->
                        val emoji = if (i == choices.lastIndex) "" else choices[i]
                        statusStore.edit().putString("status", emoji).remove("until").apply()
                        if (emoji.isNotEmpty()) AlertDialog.Builder(this).setTitle("Срок статуса")
                            .setItems(arrayOf("1 час","8 часов","Сутки","Бессрочно")) { _, choice ->
                                if (choice < 3) statusStore.edit().putLong("until",System.currentTimeMillis() +
                                    longArrayOf(1,8,24)[choice] * 3600000L).apply()
                            }.show()
                        display.text = "$shownName $emoji".trim()
                        display.animate().scaleX(1.05f).scaleY(1.05f).setDuration(110).withEndAction {
                            display.animate().scaleX(1f).scaleY(1f).setDuration(130).start()
                        }.start()
                    }.show()
            }
            findViewById<View>(R.id.profileToolbarTitle).setOnLongClickListener {
                android.widget.Toast.makeText(this, "🕊️ Голубь на связи · 2.1", android.widget.Toast.LENGTH_SHORT).show()
                true
            }
        }
        findViewById<TextView>(R.id.profileTag).text =
            if (isOwn) ownTag else intent.getStringExtra(EXTRA_PROFILE_TAG) ?: "@user"
        findViewById<TextView>(R.id.profileTag).setOnClickListener {
            profileActions((it as TextView).text.toString().ifBlank { "@user" })
        }
        findViewById<TextView>(resourceId("profileAccountId")).text =
            "#" + (intent.getStringExtra(EXTRA_PROFILE_ID) ?: if (isOwn) "1826017357" else "2050385976")
        val avatar = findViewById<TextView>(R.id.profileAvatar)
        if (isOwn) {
            avatar.bindAvatar(this, ownName)
            avatar.setOnClickListener { startActivity(Intent(this, EditProfileActivity::class.java)) }
            findViewById<View>(R.id.profileCover).bindProfileImage(this, profilePrefs.getString("cover", null))
        } else {
            avatar.text = intent.getStringExtra(EXTRA_PROFILE_AVATAR) ?: shownName.take(1)
        }
        findViewById<TextView>(R.id.profileAbout).text =
            if (isOwn && extras.getLong("until",0) > System.currentTimeMillis() && !extras.getString("story","").isNullOrBlank())
                ownAbout + "\n◷  " + extras.getString("story","")
            else if (isOwn) ownAbout else "Профиль пользователя"
        findViewById<View>(resourceId("profilePersonalChannel")).visibility =
            if (isOwn) View.VISIBLE else View.GONE
        findViewById<View>(resourceId("profileBadgesEdit")).visibility = if (isOwn) View.VISIBLE else View.GONE
        findViewById<View>(resourceId("profileAchievementsEdit")).visibility = if (isOwn) View.VISIBLE else View.GONE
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
        renderAwardShelf(R.id.profileBadgesList, badges.filter { it.title in visibleBadges })
    }

    private fun renderAchievements() {
        renderAwardShelf(R.id.profileAchievementsList, achievements.filter { it.title in visibleAchievements })
    }

    private fun renderAwardShelf(listId: Int, awards: List<ProfileAward>) {
        val list = findViewById<LinearLayout>(listId)
        val viewport = list.parent as View
        viewport.doOnLayout {
            val cellWidth = viewport.width / 4
            list.removeAllViews()
            awards.forEach { award ->
                list.addView(awardTile(award, minOf(dp(64), cellWidth)), LinearLayout.LayoutParams(cellWidth, -2))
            }
        }
    }

    private fun awardEmblem(award: ProfileAward, textSizeSp: Float): View {
        if (award.drawable != null) {
            return ImageView(this).apply {
                setImageResource(award.drawable)
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundResource(R.drawable.bg_circle_surface)
                clipToOutline = true
            }
        }
        return TextView(this).apply {
            text = award.icon
            textSize = textSizeSp
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.avatar_foreground))
            setBackgroundResource(R.drawable.bg_avatar)
        }
    }

    private fun awardTile(award: ProfileAward, emblemSize: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        isFocusable = true
        contentDescription = "Открыть «${award.title}»"
        setOnClickListener { showAwardDetails(award) }
        addView(awardEmblem(award, 29f), LinearLayout.LayoutParams(emblemSize, emblemSize))
        addView(TextView(this@ProfileActivity).apply {
            text = award.title
            textSize = 12f
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            minLines = 2
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(getColor(R.color.text_secondary))
            setPadding(dp(2), dp(6), dp(2), 0)
        }, LinearLayout.LayoutParams(-1, -2))
    }

    private fun showAwardDetails(award: ProfileAward) {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(8))
        }
        content.addView(awardEmblem(award, 42f), LinearLayout.LayoutParams(dp(96), dp(96)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(16)
        })
        award.progress?.let { progress ->
            content.addView(TextView(this).apply {
                text = "${progress.current} / ${progress.goal}"
                textSize = 14f
                gravity = Gravity.END
                setTextColor(getColor(R.color.text_secondary))
            }, LinearLayout.LayoutParams(-1, -2))
            content.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = progress.goal
                this.progress = progress.current
                progressTintList = ColorStateList.valueOf(getColor(R.color.navigation_active))
                progressBackgroundTintList = ColorStateList.valueOf(getColor(R.color.outline))
            }, LinearLayout.LayoutParams(-1, dp(8)).apply {
                topMargin = dp(6)
                bottomMargin = dp(12)
            })
        }
        content.addView(TextView(this).apply {
            text = award.description
            textSize = 14f
            setTextColor(getColor(R.color.text_primary))
        })
        AlertDialog.Builder(this, R.style.ThemeOverlay_SuspiciousPigeon_AlertDialog)
            .setTitle(award.title)
            .setView(ScrollView(this).apply { addView(content) })
            .setPositiveButton("Закрыть", null)
            .show()
    }

    private fun showCollection(title: String, awards: List<ProfileAward>) {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }
        awards.chunked(4).forEach { rowAwards ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                isBaselineAligned = false
            }
            rowAwards.forEach { award ->
                row.addView(awardTile(award, dp(56)), LinearLayout.LayoutParams(0, -2, 1f))
            }
            repeat(4 - rowAwards.size) {
                row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            }
            content.addView(row, LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(14)
            })
        }
        ProfilePageDialog(this, title).showContent(ScrollView(this).apply { addView(content) })
    }

    private fun showCollectionInfo(isBadges: Boolean) {
        val title = if (isBadges) "Что такое бейджи?" else "Что такое ачивки?"
        val description = if (isBadges) {
            "Это отметки, которые команда приложения выдаёт за вклад в сообщество, участие в событиях и другие достижения."
        } else {
            "Ачивки отмечают ваши действия и успехи в приложении. У каждой ачивки есть условие и прогресс."
        }
        AlertDialog.Builder(this, R.style.ThemeOverlay_SuspiciousPigeon_AlertDialog)
            .setTitle(title)
            .setMessage(description)
            .setNegativeButton("Закрыть", null)
            .setPositiveButton("Полный список") { _, _ ->
                if (isBadges) showCollection("Бейджи", badges) else showCollection("Ачивки", achievements)
            }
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
        ensureProfileCommentsSeeded()
        profilePosts.forEach { contentList.addView(createContentCard(it)) }
        findViewById<TextView>(resourceId("profilePostsCount")).text =
            listOf("☏", "Публикации", profilePosts.size.toString()).joinToString(System.lineSeparator())
        findViewById<TextView>(resourceId("profileCommentsTile")).text =
            listOf("☏☏", "Комментарии", myCommentEntries().size.toString()).joinToString(System.lineSeparator())
    }

    private fun ensureProfileCommentsSeeded() {
        profilePosts.forEach { post ->
            if (post.commentItems.isEmpty() && post.comments > 0) {
                InlineCommentsView.create(
                    activity = this,
                    comments = post.commentItems,
                    initialCount = post.comments,
                    currentUserName = ownName,
                    isPostOwner = isOwnProfile,
                    showAll = false,
                    onShowAllChanged = { post.showAllComments = it },
                    onCountChanged = { post.comments += it },
                    onRefresh = { }
                )
            }
        }
    }

    private fun openProfilePosts() {
        val scroll = findViewById<androidx.core.widget.NestedScrollView>(resourceId("profileScroll"))
        val heading = findViewById<View>(resourceId("profilePostsHeading"))
        scroll.post { scroll.smoothScrollTo(0, heading.top) }
    }

    private data class MyCommentEntry(val post: ProfilePost, val comment: PostComment)

    private fun myCommentEntries(): List<MyCommentEntry> = profilePosts.flatMap { post ->
        post.commentItems.filter { it.isMine || it.author.equals(ownName, ignoreCase = true) }
            .map { MyCommentEntry(post, it) }
    }

    private fun showMyComments() {
        val entries = myCommentEntries()
        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }
        if (entries.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "Пока нет комментариев"
                gravity = Gravity.CENTER
                textSize = 15f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, dp(36), 0, 0)
            })
        }
        entries.forEach { entry ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                setBackgroundResource(R.drawable.bg_styled_dialog)
            }
            card.addView(TextView(this).apply {
                text = "В публикации: ${entry.post.body}"
                textSize = 12f
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(getColor(R.color.text_secondary))
            })
            card.addView(TextView(this).apply {
                text = entry.comment.body
                textSize = 15f
                setTextColor(getColor(R.color.text_primary))
                setPadding(0, dp(8), 0, dp(6))
            })
            card.addView(TextView(this).apply {
                text = entry.comment.time
                textSize = 12f
                setTextColor(getColor(R.color.text_secondary))
            })
            list.addView(card, LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(10)
            })
        }
        scroll.addView(list)
        ProfilePageDialog(this, "Комментарии").showContent(scroll)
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
                AlertDialog.Builder(this@ProfileActivity, R.style.ThemeOverlay_SuspiciousPigeon_AlertDialog)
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
                AlertDialog.Builder(this@ProfileActivity, R.style.ThemeOverlay_SuspiciousPigeon_AlertDialog)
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
        val dialog = BottomSheetDialog(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), 0, dp(20), dp(20))
        }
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
        content.addView(rows)
        dialog.showProfileContent("Уровни и опыт", content)
    }

    private fun showStatistics() {
        val dialog = BottomSheetDialog(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), 0, dp(20), dp(20))
        }
        listOf(
            "◉" to ("Прочтений" to "4.5K"),
            "♡" to ("Лайки" to "4.3K"),
            "♙" to ("Друзья" to "1"),
            "♧" to ("Подписчики" to "1"),
            "☏" to ("Публикации" to profilePosts.size.toString()),
            "☏☏" to ("Комментарии" to myCommentEntries().size.toString()),
            "▦" to ("Дата регистрации" to "09.01.2026")
        ).forEach { (icon, pair) ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(52)
                if (pair.first == "Друзья" || pair.first == "Публикации" || pair.first == "Комментарии") {
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        dialog.dismiss()
                        when (pair.first) {
                            "Друзья" -> showFriends()
                            "Публикации" -> openProfilePosts()
                            "Комментарии" -> showMyComments()
                        }
                    }
                }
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
                text = when (pair.first) {
                    "Друзья" -> currentFriends().size.toString()
                    "Публикации" -> profilePosts.size.toString()
                    "Комментарии" -> myCommentEntries().size.toString()
                    else -> pair.second
                }
                textSize = 15f
                setTextColor(getColor(R.color.text_primary))
            })
            content.addView(row)
        }
        dialog.showProfileContent("Статистика", content)
    }

    private data class ProfileFriend(
        val name: String,
        val tag: String,
        val duration: String,
        val avatar: String,
        val accountId: String
    )

    private val sampleFriends = listOf(
        ProfileFriend("Мария Лебедева", "@marialebedeva", "9 месяцев", "МЛ", "2050385976"),
        ProfileFriend("Илья Петров", "@ilya_petrov", "1 год", "ИП", "1826017358"),
        ProfileFriend("Анна Смирнова", "@anna_s", "6 месяцев", "АС", "1826017359"),
        ProfileFriend("Екатерина Смирнова", "@ekaterina_s", "2 года", "ЕС", "1826017360")
    )

    private fun currentFriends(): List<ProfileFriend> {
        val removed = getSharedPreferences("profile_relationships", MODE_PRIVATE)
            .getStringSet("removed_friend_ids", emptySet())
            .orEmpty()
        return sampleFriends.filterNot { it.accountId in removed }
    }

    private fun updateFriendsCount() {
        val count = currentFriends().size
        findViewById<TextView>(resourceId("profileFriendsTile"))?.text = "♙\nДрузья\n$count"
    }

    private fun showFriends() {
        val dialog = ProfilePageDialog(this, "Друзья")
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(24))
        }
        fun renderFriends() {
            list.removeAllViews()
            val friends = currentFriends()
            if (friends.isEmpty()) {
                list.addView(TextView(this).apply {
                    text = "Здесь будут ваши друзья"
                    gravity = Gravity.CENTER
                    textSize = 15f
                    setTextColor(getColor(R.color.text_secondary))
                    setPadding(0, dp(36), 0, 0)
                })
            }
            friends.chunked(2).forEach { friendRow ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.TOP
                }
                friendRow.forEach { friend ->
                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(10), dp(10), dp(6), dp(10))
                        setBackgroundResource(R.drawable.bg_styled_dialog)
                    }
                    val avatar = TextView(this).apply {
                        text = friend.avatar
                        gravity = Gravity.CENTER
                        textSize = 17f
                        typeface = android.graphics.Typeface.DEFAULT_BOLD
                        setTextColor(getColor(R.color.avatar_foreground))
                        setBackgroundResource(R.drawable.bg_avatar)
                    }
                    card.addView(avatar, LinearLayout.LayoutParams(dp(56), dp(56)))
                    val details = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(8), 0, 0, 0)
                    }
                    details.addView(TextView(this).apply {
                        text = friend.name
                        textSize = 13f
                        maxLines = 2
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        typeface = android.graphics.Typeface.DEFAULT_BOLD
                        setTextColor(getColor(R.color.text_primary))
                    })
                    details.addView(TextView(this).apply {
                        text = friend.duration
                        textSize = 11f
                        setTextColor(getColor(R.color.text_secondary))
                        setPadding(0, dp(4), 0, 0)
                    })
                    card.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
                    val menuButton = TextView(this).apply {
                        text = "⋮"
                        contentDescription = "Действия с пользователем ${friend.name}"
                        textSize = 21f
                        gravity = Gravity.CENTER
                        setTextColor(getColor(R.color.text_primary))
                        isClickable = true
                        isFocusable = true
                    }
                    card.addView(menuButton, LinearLayout.LayoutParams(dp(28), dp(44)))
                    menuButton.setOnClickListener { anchor ->
                        PopupMenu(this@ProfileActivity, anchor).apply {
                            menu.add("Удалить из друзей").setOnMenuItemClickListener {
                                val preferences = getSharedPreferences("profile_relationships", MODE_PRIVATE)
                                val removed = preferences.getStringSet("removed_friend_ids", emptySet())
                                    .orEmpty().toMutableSet()
                                removed.add(friend.accountId)
                                preferences.edit().putStringSet("removed_friend_ids", removed).apply()
                                updateFriendsCount()
                                renderFriends()
                                true
                            }
                            show()
                        }
                    }
                    card.setOnClickListener {
                        dialog.dismiss()
                        startActivity(Intent(this@ProfileActivity, ProfileActivity::class.java).apply {
                            putExtra(EXTRA_PROFILE_NAME, friend.name)
                            putExtra(EXTRA_PROFILE_TAG, friend.tag)
                            putExtra(EXTRA_PROFILE_AVATAR, friend.avatar)
                            putExtra(EXTRA_PROFILE_ID, friend.accountId)
                        })
                    }
                    row.addView(card, LinearLayout.LayoutParams(0, -2, 1f).apply {
                        marginStart = dp(4)
                        marginEnd = dp(4)
                    })
                }
                if (friendRow.size == 1) {
                    row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply {
                        marginStart = dp(4)
                        marginEnd = dp(4)
                    })
                }
                list.addView(row, LinearLayout.LayoutParams(-1, -2).apply {
                    bottomMargin = dp(12)
                })
            }
        }
        renderFriends()
        dialog.showContent(ScrollView(this).apply { addView(list) })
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
