package com.kottvse.suspiciouspigeon.chats

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets

// Экран информации и локального управления беседой для кликабельного прототипа.
class GroupSettingsActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_TITLE = "group_title"
        const val EXTRA_AVATAR = "group_avatar"
    }

    private data class Member(
        val name: String,
        val avatar: String,
        val status: String,
        var admin: Boolean = false
    )

    private data class Tab(val title: String, val icon: String = "")

    private val avatarPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            getSharedPreferences("group_profile", MODE_PRIVATE)
                .edit()
                .putString("avatar_uri_$groupName", uri.toString())
                .apply()
            applyAvatarImage(uri)
        }
    }

    private val members = mutableListOf(
        Member("Ярослав Колмогорцев", "ЯК", "в сети", admin = true),
        Member("Александр Воронов", "АВ", "был(а) вчера в 9:05", admin = true),
        Member("Мария Лебедева", "МЛ", "был(а) недавно"),
        Member("Илья Петров", "ИП", "в сети"),
        Member("Анна Смирнова", "АС", "был(а) недавно"),
        Member("Екатерина Смирнова", "ЕС", "была вчера")
    )
    private val tabs = listOf("Участники", "Медиа", "Файлы", "Ссылки", "Музыка", "Голосовые", "GIF")
    private val permissionQuestions = listOf(
        "Кто может приглашать в чат",
        "Кто может редактировать информацию чата",
        "Кто может редактировать закреплённое сообщение",
        "Кто может отправлять массовые упоминания",
        "Кто может видеть ссылку на чат",
        "Кто может начинать групповые звонки",
        "Кто может назначать администраторов",
        "Кто может исключать участников чата"
    )
    private val permissionChoices = listOf(
        "Только создатель",
        "Создатель и администраторы",
        "Все участники"
    )
    private var groupName = "Соседи"
    private var description = "Обсуждаем планы и делимся новостями."
    private var selectedTab = "Участники"
    private var isMuted = false
    private var isEditing = false
    private var slowMode = "Нет"
    private lateinit var root: View
    private lateinit var profileContent: LinearLayout
    private lateinit var editContent: LinearLayout
    private lateinit var toolbarTitle: TextView
    private lateinit var nameInput: EditText
    private lateinit var descriptionInput: EditText
    private lateinit var editButton: ImageButton
    private lateinit var saveButton: Button
    private lateinit var heroName: TextView
    private lateinit var memberCount: TextView
    private lateinit var tabStrip: LinearLayout
    private lateinit var tabContent: LinearLayout
    private lateinit var settingsRows: LinearLayout
    private lateinit var quickActions: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_group_settings)
        root = findViewById(R.id.groupSettingsRoot)
        root.applySystemAndImeInsets()

        groupName = intent.getStringExtra(EXTRA_TITLE) ?: groupName
        val avatar = intent.getStringExtra(EXTRA_AVATAR) ?: "С"
        toolbarTitle = findViewById(R.id.groupSettingsToolbarTitle)
        profileContent = findViewById(R.id.groupProfileContent)
        editContent = findViewById(R.id.groupEditContent)
        nameInput = findViewById(R.id.groupNameInput)
        descriptionInput = findViewById(R.id.groupDescriptionInput)
        editButton = findViewById(R.id.groupEditButton)
        saveButton = findViewById(R.id.groupSaveButton)
        heroName = findViewById(R.id.groupHeroName)
        memberCount = findViewById(R.id.groupHeroMemberCount)
        tabStrip = findViewById(R.id.groupTabs)
        tabContent = findViewById(R.id.groupTabContent)
        settingsRows = findViewById(R.id.groupSettingsRows)
        quickActions = findViewById(R.id.groupQuickActions)

        findViewById<TextView>(R.id.groupHeroAvatar).text = avatar
        findViewById<TextView>(R.id.groupEditAvatar).text = avatar
        getSharedPreferences("group_profile", MODE_PRIVATE)
            .getString("avatar_uri_$groupName", null)
            ?.let(Uri::parse)
            ?.let { applyAvatarImage(it) }
        findViewById<ImageButton>(R.id.groupSettingsBack).setOnClickListener { finish() }
        findViewById<ImageButton>(R.id.groupMoreButton).setOnClickListener { showMoreMenu(it) }
        findViewById<TextView>(R.id.groupEditAvatar).setOnClickListener { showAvatarActions() }
        editButton.setOnClickListener { showEditor() }
        saveButton.setOnClickListener { saveEditor() }
        renderAll()
    }

    private fun renderAll() {
        heroName.text = groupName
        memberCount.text = "${members.size} участников"
        toolbarTitle.text = if (isEditing) "Изменить" else "Информация о беседе"
        profileContent.visibility = if (isEditing) View.GONE else View.VISIBLE
        editContent.visibility = if (isEditing) View.VISIBLE else View.GONE
        editButton.visibility = if (isEditing) View.GONE else View.VISIBLE
        saveButton.visibility = if (isEditing) View.VISIBLE else View.GONE
        renderQuickActions()
        renderTabs()
        renderTabContent()
        renderSettingsRows()
    }

    // Четыре главных действия расположены в карточках, как на странице группы Telegram.
    private fun renderQuickActions() {
        quickActions.removeAllViews()
        val actions = listOf(
            Triple(if (isMuted) "♩" else "♫", "Уведомления", { toggleSound() }),
            Triple("＋", "Добавить участников", { showAddParticipants() })
        )
        actions.forEach { (icon, label, action) ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = rounded(getColor(R.color.block), 20)
                setPadding(dp(6), dp(10), dp(6), dp(10))
                isClickable = true
                isFocusable = true
                setOnClickListener { action() }
            }
            card.addView(TextView(this).apply {
                text = icon
                textSize = 25f
                gravity = Gravity.CENTER
                setTextColor(getColor(R.color.text_primary))
            })
            card.addView(TextView(this).apply {
                text = label
                textSize = 12f
                gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(getColor(R.color.text_primary))
            })
            quickActions.addView(card, LinearLayout.LayoutParams(0, dp(76), 1f).apply {
                marginStart = dp(3); marginEnd = dp(3)
            })
        }
    }

    private fun renderTabs() {
        tabStrip.removeAllViews()
        tabs.forEach { title ->
            val selected = title == selectedTab
            val tab = TextView(this).apply {
                text = title
                textSize = 13f
                gravity = Gravity.CENTER
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(getColor(if (selected) R.color.navigation_active else R.color.text_secondary))
                background = rounded(
                    getColor(if (selected) R.color.surface_secondary else R.color.background),
                    22
                )
                setPadding(dp(14), dp(9), dp(14), dp(9))
                setOnClickListener { selectedTab = title; renderTabs(); renderTabContent() }
            }
            tabStrip.addView(tab)
        }
    }

    private fun renderTabContent() {
        tabContent.removeAllViews()
        if (selectedTab == "Участники") {
            val card = columnCard()
            members.forEachIndexed { index, member ->
                card.addView(memberRow(member, index))
                if (index < members.lastIndex) card.addView(divider())
            }
            tabContent.addView(card)
            return
        }
        val entries = when (selectedTab) {
            "Медиа" -> listOf("🖼️  Фото с прогулки", "🎞️  Видео встречи", "🖼️  Макет приложения", "🎥  Кружок · 0:08")
            "Файлы" -> listOf("📄  План встречи.pdf · 2,4 МБ", "📦  app-debug.apk · 13,8 МБ", "📝  Список покупок.txt · 1 КБ")
            "Ссылки" -> listOf("GitHub · SuspiciousPigeon", "Карта района · maps.example", "Статья о городском фестивале")
            "Музыка" -> listOf("▶  Без названия · 3:26", "▶  Город засыпает · 4:12")
            "Голосовые" -> listOf("⬇  Сегодня, 10:34 · 00:12", "⬇  Вчера, 18:20 · 00:06", "⬇  Понедельник · 00:25")
            else -> listOf("🎞️  Доброе утро.gif", "🎞️  Реакция на встречу.gif")
        }
        val card = columnCard()
        entries.forEachIndexed { index, entry ->
            card.addView(TextView(this).apply {
                text = entry
                textSize = 15f
                setTextColor(getColor(R.color.text_primary))
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(17), dp(16), dp(17))
            })
            if (index < entries.lastIndex) card.addView(divider())
        }
        tabContent.addView(card)
    }

    private fun memberRow(member: Member, index: Int): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(8), dp(10))
        }
        row.addView(avatar(member.avatar, 52))
        val labels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(6), 0)
        }
        labels.addView(TextView(this).apply {
            text = member.name
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(getColor(R.color.text_primary))
        })
        labels.addView(TextView(this).apply {
            text = if (member.admin) "Администратор · ${member.status}" else member.status
            textSize = 13f
            setTextColor(getColor(R.color.text_secondary))
        })
        row.addView(labels, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val menu = TextView(this).apply {
            text = "⋮"
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.text_secondary))
            visibility = if (member.admin && index == 0) View.INVISIBLE else View.VISIBLE
            setOnClickListener { showMemberActions(member) }
        }
        row.addView(menu, LinearLayout.LayoutParams(dp(36), dp(48)))
        row.setOnClickListener {
            if (index == 0) toast("Это ваш профиль")
            else toast("Профиль участника: ${member.name}")
        }
        return row
    }

    // Редактирование профиля группы и переходы к отдельным настройкам.
    private fun renderSettingsRows() {
        settingsRows.removeAllViews()
        val preferences = getSharedPreferences("group_permissions_$groupName", MODE_PRIVATE)
        permissionQuestions.forEachIndexed { index, question ->
            val selected = preferences.getString(question, permissionChoices[1]) ?: permissionChoices[1]
            settingsRows.addView(settingRow("⚿", question, selected) {
                chooseFromSheet(question, permissionChoices) { choice ->
                    preferences.edit().putString(question, choice).apply()
                    renderSettingsRows()
                }
            })
            if (index < permissionQuestions.lastIndex) settingsRows.addView(divider())
        }
    }

    private fun showEditor() {
        isEditing = true
        nameInput.setText(groupName)
        descriptionInput.setText(description)
        renderAll()
        findViewById<ScrollView>(R.id.groupSettingsScroll).smoothScrollTo(0, 0)
    }

    private fun applyAvatarImage(uri: Uri) {
        val options = BitmapFactory.Options().apply { inSampleSize = 4 }
        val source = contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return
        val cropSize = minOf(source.width, source.height)
        val left = (source.width - cropSize) / 2
        val top = (source.height - cropSize) / 2
        val output = Bitmap.createBitmap(cropSize, cropSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val circle = Path().apply {
            addOval(RectF(0f, 0f, cropSize.toFloat(), cropSize.toFloat()), Path.Direction.CW)
        }
        canvas.clipPath(circle)
        canvas.drawBitmap(
            source,
            Rect(left, top, left + cropSize, top + cropSize),
            Rect(0, 0, cropSize, cropSize),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        )
        source.recycle()
        listOf<Int>(R.id.groupEditAvatar, R.id.groupHeroAvatar).forEach { id ->
            findViewById<TextView>(id).apply {
                text = ""
                background = BitmapDrawable(resources, output)
            }
        }
    }

    private fun showAvatarActions() {
        showItemSheet("Фотография беседы") {
            addView(sheetButton("Загрузить фотографию") {
                avatarPicker.launch(arrayOf("image/*"))
            })
            addView(sheetButton("Удалить фотографию", destructive = true) {
                val initials = groupName.split(" ").take(2)
                    .mapNotNull { it.firstOrNull()?.toString() }
                    .joinToString("")
                listOf<Int>(R.id.groupEditAvatar, R.id.groupHeroAvatar).forEach { id ->
                    findViewById<TextView>(id).apply {
                        text = initials
                        background = getDrawable(R.drawable.bg_avatar)
                    }
                }
                getSharedPreferences("group_profile", MODE_PRIVATE)
                    .edit()
                    .remove("avatar_uri_$groupName")
                    .apply()
                toast("Фотография беседы удалена")
            })
        }
    }

    private fun saveEditor() {
        val newName = nameInput.text?.toString()?.trim().orEmpty()
        if (newName.isNotEmpty()) groupName = newName
        description = descriptionInput.text?.toString()?.trim().orEmpty()
        isEditing = false
        renderAll()
        toast("Изменения беседы сохранены")
    }

    private fun showMoreMenu(anchor: View) {
        val menu = android.widget.PopupMenu(this, anchor)
        menu.menu.add("Автоудаление").setOnMenuItemClickListener {
            chooseFromSheet("Автоудаление сообщений", listOf("Выключено", "Через 1 день", "Через 1 неделю", "Через 1 месяц"))
            true
        }
        menu.menu.add("Начать видеочат").setOnMenuItemClickListener {
            toast("Видеочат появится после подключения сервера"); true
        }
        menu.menu.add("Поиск участников").setOnMenuItemClickListener {
            showMemberSearch(); true
        }
        menu.menu.add("Создать ярлык").setOnMenuItemClickListener {
            toast("Ярлык беседы добавлен (демо)"); true
        }
        menu.menu.add("Покинуть беседу").setOnMenuItemClickListener { confirmLeave(); true }
        menu.show()
    }


    private fun showInviteLinks() {
        val dialog = styledSheet("Пригласительные ссылки")
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(20))
        }
        body.addView(TextView(this).apply {
            text = "Основная ссылка\nhttps://t.me/+NeighborsDemo"
            textSize = 15f
            setTextColor(getColor(R.color.text_primary))
            setPadding(0, dp(8), 0, dp(16))
        })
        body.addView(sheetButton("Скопировать ссылку") {
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Ссылка на беседу", "https://t.me/+NeighborsDemo"))
            toast("Ссылка скопирована")
        })
        body.addView(sheetButton("Создать ссылку с ограничениями") {
            dialog.dismiss()
            showInviteLinkCreator()
        })
        dialog.setContentView(body)
        dialog.show()
    }

    private fun showInviteLinkCreator() {
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(18))
        }
        body.addView(TextView(this).apply {
            text = "Срок действия"
            textSize = 15f
            setTextColor(getColor(R.color.navigation_active))
        })
        body.addView(choiceChips(listOf("1 час", "1 день", "1 нед.", "∞")))
        body.addView(TextView(this).apply {
            text = "Число пользователей"
            textSize = 15f
            setPadding(0, dp(16), 0, 0)
            setTextColor(getColor(R.color.navigation_active))
        })
        body.addView(choiceChips(listOf("1", "10", "100", "∞")))
        val approval = Switch(this).apply { text = "Заявки на вступление"; setTextColor(getColor(R.color.text_primary)) }
        body.addView(approval)
        body.addView(sheetButton("Создать ссылку") {
            val link = "https://t.me/+Group${System.currentTimeMillis().toString().takeLast(5)}"
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Приглашение", link))
            toast("Новая ссылка создана и скопирована")
        })
        styledSheet("Новая ссылка").apply { setContentView(body); show() }
    }

    private fun showAdministrators() {
        val admins = members.filter { it.admin }
        showItemSheet("Администраторы · ${admins.size}") {
            admins.forEach { admin ->
                addView(infoRow("✧", admin.name, if (admin == members.first()) "Владелец" else "Администратор"))
            }
            addView(sheetButton("Добавить администратора") {
                val candidate = members.firstOrNull { !it.admin }
                if (candidate == null) toast("Все участники уже администраторы")
                else { candidate.admin = true; renderAll(); toast("${candidate.name} назначен администратором") }
            })
        }
    }

    private fun showMemberActions(member: Member) {
        showItemSheet(member.name) {
            addView(infoRow("♙", member.name, if (member.admin) "Администратор" else "Участник"))
            addView(sheetButton(if (member.admin) "Снять права администратора" else "Сделать администратором") {
                member.admin = !member.admin
                renderAll()
                toast(if (member.admin) "Права администратора выданы" else "Права администратора сняты")
            })
                addView(sheetButton("Удалить из группы", destructive = true) {
                members.remove(member)
                renderAll()
                toast("Участник удалён из беседы")
            })
        }
    }

    private fun showAddParticipants() {
        val available = listOf("Анна Смирнова", "Екатерина Смирнова", "Илья Петров", "Сергей Волков")
            .filter { candidate -> members.none { it.name == candidate } }
        if (available.isEmpty()) {
            toast("Все демонстрационные участники уже добавлены")
            return
        }
        showItemSheet("Добавить участников") {
            available.forEach { candidate ->
                addView(sheetButton("＋   $candidate") {
                    members.add(Member(candidate, candidate.take(1), "в сети"))
                    renderAll()
                    toast("$candidate добавлен(а) в беседу")
                })
            }
        }
    }

    private fun showMemberSearch() {
        val input = EditText(this).apply {
            hint = "Имя участника"
            setTextColor(getColor(R.color.text_primary))
            setHintTextColor(getColor(R.color.text_hint))
        }
        androidx.appcompat.app.AlertDialog.Builder(this, R.style.ThemeOverlay_SuspiciousPigeon_AlertDialog)
            .setTitle("Поиск участников")
            .setView(input)
            .setPositiveButton("Найти") { _, _ ->
                val query = input.text.toString()
                val found = members.filter { it.name.contains(query, ignoreCase = true) }
                toast(if (found.isEmpty()) "Участники не найдены" else "Найдено: ${found.joinToString { it.name }}")
            }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun showReactions() {
        val choices = listOf("Все", "Только ❤️ 👍 😂", "Только администраторы")
        chooseFromSheet("Реакции", choices) { choice -> toast("Режим реакций: $choice") }
    }

    private fun showStatistics() {
        showItemSheet("Статистика беседы") {
            addView(infoRow("♙", "Участники", members.size.toString()))
            addView(infoRow("▤", "Сообщения за неделю", "284"))
            addView(infoRow("↗", "Активность", "Самый активный день — среда"))
            addView(infoRow("◉", "Просмотры закреплённых", "1 208"))
        }
    }

    private fun showRecentActions() {
        showItemSheet("Недавние действия · 48 часов") {
            listOf(
                "Ярослав закрепил сообщение · 10:42",
                "Анна присоединилась по ссылке · 09:18",
                "Илья изменил описание беседы · Вчера",
                "Сергей удалил сообщение · Вчера",
                "Екатерина пригласила участника · Пн"
            ).forEach { addView(infoRow("•", it, "")) }
        }
    }

    private fun confirmLeave() {
        androidx.appcompat.app.AlertDialog.Builder(this, R.style.ThemeOverlay_SuspiciousPigeon_AlertDialog)
            .setTitle("Покинуть беседу?")
            .setMessage("Вы сможете вернуться по приглашению.")
            .setNegativeButton("Остаться", null)
            .setPositiveButton("Покинуть") { _, _ -> finish() }
            .show()
    }

    private fun toggleSound() {
        isMuted = !isMuted
        renderQuickActions()
        toast(if (isMuted) "Уведомления беседы выключены" else "Уведомления беседы включены")
    }

    private fun chooseFromSheet(title: String, choices: List<String>, onSelected: (String) -> Unit = {}) {
        val dialog = styledSheet(title)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(18))
        }
        choices.forEach { choice ->
            body.addView(sheetButton(choice) { dialog.dismiss(); onSelected(choice) })
        }
        dialog.setContentView(body)
        dialog.show()
    }

    private fun showItemSheet(title: String, fill: LinearLayout.() -> Unit) {
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(18))
            fill()
        }
        val scroll = ScrollView(this).apply { addView(body) }
        styledSheet(title).apply { setContentView(scroll); show() }
    }

    private fun styledSheet(title: String): BottomSheetDialog {
        val dialog = BottomSheetDialog(this)
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.background))
            setPadding(0, dp(10), 0, 0)
        }
        outer.addView(TextView(this).apply {
            text = title
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.text_primary))
            setPadding(dp(20), dp(14), dp(20), dp(14))
        })
        dialog.setContentView(outer)
        return dialog
    }

    private fun sheetButton(label: String, destructive: Boolean = false, action: () -> Unit): View =
        TextView(this).apply {
            text = label
            textSize = 15f
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(getColor(if (destructive) R.color.error else R.color.text_primary))
            background = rounded(getColor(R.color.surface_secondary), 14)
            setPadding(dp(15), 0, dp(15), 0)
            layoutParams = LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(5) }
            setOnClickListener { action() }
        }

    private fun infoRow(icon: String, title: String, value: String): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(9), dp(8), dp(9))
            addView(TextView(this@GroupSettingsActivity).apply {
                text = icon
                textSize = 20f
                setTextColor(getColor(R.color.navigation_active))
            }, LinearLayout.LayoutParams(dp(38), dp(42)))
            val labels = LinearLayout(this@GroupSettingsActivity).apply { orientation = LinearLayout.VERTICAL }
            labels.addView(TextView(this@GroupSettingsActivity).apply {
                text = title
                textSize = 14f
                setTextColor(getColor(R.color.text_primary))
            })
            if (value.isNotEmpty()) labels.addView(TextView(this@GroupSettingsActivity).apply {
                text = value
                textSize = 12f
                setTextColor(getColor(R.color.text_secondary))
            })
            addView(labels)
        }

    private fun choiceChips(items: List<String>): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            items.forEachIndexed { index, item ->
                addView(TextView(this@GroupSettingsActivity).apply {
                    text = item
                    gravity = Gravity.CENTER
                    textSize = 12f
                    setTextColor(getColor(R.color.text_primary))
                    background = rounded(getColor(R.color.block), 12)
                    setOnClickListener {
                        for (i in 0 until childCount) getChildAt(i).alpha = if (i == index) 1f else .62f
                    }
                }, LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                    marginEnd = dp(4)
                })
            }
        }

    private fun settingRow(icon: String, title: String, summary: String, action: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(5), dp(10), dp(5))
            isClickable = true
            setOnClickListener { action() }
            addView(TextView(this@GroupSettingsActivity).apply {
                text = icon
                gravity = Gravity.CENTER
                textSize = 21f
                setTextColor(getColor(R.color.text_secondary))
            }, LinearLayout.LayoutParams(dp(42), dp(52)))
            val labels = LinearLayout(this@GroupSettingsActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), 0, 0, 0)
            }
            labels.addView(TextView(this@GroupSettingsActivity).apply {
                text = title
                textSize = 14f
                setTextColor(getColor(R.color.text_primary))
            })
            labels.addView(TextView(this@GroupSettingsActivity).apply {
                text = summary
                textSize = 12f
                setTextColor(getColor(R.color.text_secondary))
            })
            addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            addView(TextView(this@GroupSettingsActivity).apply {
                text = "›"
                textSize = 24f
                setTextColor(getColor(R.color.text_hint))
            })
        }

    private fun avatar(initials: String, size: Int): View =
        TextView(this).apply {
            text = initials
            gravity = Gravity.CENTER
            textSize = size * .29f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.avatar_foreground))
            background = getDrawable(R.drawable.bg_avatar)
            layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
        }

    private fun columnCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(getColor(R.color.block), 20)
        clipToOutline = true
    }

    private fun divider() = View(this).apply {
        setBackgroundColor(getColor(R.color.outline))
        layoutParams = LinearLayout.LayoutParams(-1, dp(1)).apply {
            marginStart = dp(64); marginEnd = dp(12)
        }
    }

    private fun rounded(color: Int, radiusDp: Int) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(radiusDp).toFloat()
        setColor(color)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
