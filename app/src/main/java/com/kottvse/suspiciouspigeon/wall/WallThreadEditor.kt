package com.kottvse.suspiciouspigeon.wall

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentDialog
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.WindowCompat
import com.google.android.material.button.MaterialButton
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.chats.ChatComposerMedia
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets

internal enum class ArticleStart(val label: String, val icon: Int, val description: String) {
    ARTICLE("Статья", R.drawable.ic_action_edit, "Оформление текста, списки и вложения"),
    TABLE("Таблица", R.drawable.ic_article_table, "Вставить таблицу в статью"),
    POLL("Опрос", R.drawable.ic_article_poll, "Вопрос, варианты ответа и голосование")
}

internal class WallThreadEditor(
    private val host: androidx.appcompat.app.AppCompatActivity,
    private val draft: WallThreadDraft,
    private val onPublish: (WallThread) -> Unit = {},
    private val historyId: String? = null,
    private val sendMessage: Boolean = false,
    private val saveToHistory: ((WallThread) -> Boolean)? = null
) {
    private var dialog: ComponentDialog? = null
    private var pollEditor: PollEditor? = null
    private lateinit var page: ArticlePage
    private lateinit var publish: TextView
    private lateinit var pollButton: ImageButton
    private lateinit var toolbar: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var composer: LinearLayout
    private var renderedAttachments = 0
    private val filePicker = host.registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        draft.importFiles(it.distinct())
    }
    private val media: ChatComposerMedia = ChatComposerMedia(
        host, { draft.busy || !canAttach() }, ::addSticker, draft::attachNote,
        ::refreshTools, "Прикрепить", ::recordingChanged
    )
    val content = WallThreadContent(host, draft.store, media, historyId)

    init {
        draft.changed.observe(host) {
            draft.published?.let { thread ->
                draft.published = null
                dialog?.dismiss()
                onPublish(thread)
            }
            draft.message?.let(::toast)
            draft.message = null
            if (dialog?.isShowing == true) {
                if (!draft.busy && renderedAttachments != draft.attachmentCount) {
                    page.resetHistory()
                    page.render(draft.blocks.lastIndex)
                    renderedAttachments = draft.attachmentCount
                    scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
                }
                syncBusy()
            }
        }
    }

    fun show(thread: WallThread? = null, initialText: String = "", start: ArticleStart = ArticleStart.ARTICLE) {
        if (dialog?.isShowing == true) return
        draft.open(thread, historyId, initialText)
        if (start == ArticleStart.TABLE) {
            draft.blocks.add(ArticleTable())
            draft.ensureWritingSpace()
        }
        if (initialText.isNotEmpty()) {
            draft.cursorIndex = 1
            draft.cursorOffset = initialText.length
        }
        if (start == ArticleStart.POLL) draft.pollDraft = ThreadBlock.Poll()
        media.stopPlayback()
        val editor = ComponentDialog(host)
        dialog = editor
        editor.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = ConstraintLayout(host).apply {
            setBackgroundColor(host.getColor(R.color.background))
            applySystemAndImeInsets()
        }
        host.layoutInflater.inflate(R.layout.chat_composer, root, true)
        composer = root.findViewById(R.id.messageComposer)
        toolbar = root.findViewById(R.id.messageComposerRow)
        page = ArticlePage(host, draft, media, content, ::openPoll)
        page.render()
        renderedAttachments = draft.attachmentCount
        val body = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            isFocusableInTouchMode = true
            addView(header())
        }
        scroll = ScrollView(host).apply {
            addView(page.page)
            isFillViewport = true
        }
        body.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(body, 0, ConstraintLayout.LayoutParams(0, 0).apply {
            topToTop = 0
            startToStart = 0
            endToEnd = 0
            bottomToTop = R.id.messageComposer
        })
        media.bind(root) { page.input }
        configureToolbar()
        val picker = root.findViewById<View>(R.id.emojiStickerPanel)
        root.addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
            val available = view.height - view.paddingTop - view.paddingBottom
            val height = (available - dp(136)).coerceIn(dp(128), dp(320))
            if (picker.layoutParams.height != height) picker.layoutParams = picker.layoutParams.apply { this.height = height }
        }
        editor.setContentView(root)
        editor.setCanceledOnTouchOutside(false)
        editor.onBackPressedDispatcher.addCallback { if (!media.handleBack()) close() }
        editor.setOnDismissListener {
            media.stop()
            dialog = null
        }
        editor.window?.apply {
            WindowCompat.setDecorFitsSystemWindows(this, false)
            setBackgroundDrawable(ColorDrawable(host.getColor(R.color.background)))
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        }
        editor.show()
        editor.window?.setLayout(-1, -1)
        body.requestFocus()
        syncBusy()
        if (draft.pollDraft != null) openPoll(draft.pollIndex)
    }

    private fun header() = LinearLayout(host).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(8), dp(6), dp(14), dp(6))
        addView(tool("×", "Закрыть") { close() }.apply { textSize = 26f }, LinearLayout.LayoutParams(dp(48), dp(48)))
        addView(label(when {
            historyId != null -> if (draft.original == null) "Новая статья" else "Изменить статью"
            draft.original == null -> "Новый тред"
            else -> "Изменить тред"
        }, 18f).apply {
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(6), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        publish = label(when {
            draft.original != null -> "Сохранить"
            sendMessage -> "Отправить"
            else -> "Опубликовать"
        }, 14f).apply {
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(8), dp(14), dp(8))
            minimumHeight = dp(48)
            isFocusable = true
            background = rounded(R.color.navigation_active, 24)
            setTextColor(host.getColor(R.color.on_accent))
            setOnClickListener { submit() }
        }
        addView(publish, LinearLayout.LayoutParams(-2, -2))
    }

    private fun configureToolbar() {
        val existing = listOf(R.id.messageSticker, R.id.messageAttach, R.id.messageCameraSwitch, R.id.messageVoice)
            .associateWith { toolbar.findViewById<MaterialButton>(it) }
        toolbar.findViewById<LinearLayout>(R.id.messageField).removeAllViews()
        toolbar.removeAllViews()
        composer.setBackgroundColor(host.getColor(R.color.background))
        toolbar.background = rounded(R.color.surface_secondary, 28)
        toolbar.setPadding(dp(4), dp(4), dp(4), dp(4))
        fun insert(view: View) {
            toolbar.addView(view, LinearLayout.LayoutParams(0, dp(48), 1f))
        }
        fun icon(id: Int) = existing.getValue(id).apply {
            minimumWidth = 0
            setPadding(0, 0, 0, 0)
            iconPadding = 0
            backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
        }
        insert(icon(R.id.messageSticker))
        insert(tool("Aa", "Формат текста") { anchor ->
            val styles = ThreadStyle.entries.take(6)
            menu(anchor, styles.map { it.label }) { page.format(styles[it]) }
        })
        insert(symbol(R.drawable.ic_article_list, "Списки и отступ") { anchor ->
            val styles = listOf(ThreadStyle.TEXT) + ThreadStyle.entries.drop(6)
            menu(anchor, listOf("Без списка") + styles.drop(1).map { it.label }) { page.format(styles[it]) }
        })
        insert(symbol(R.drawable.ic_article_table, "Вставить таблицу") { page.insert(ArticleTable()) })
        pollButton = symbol(R.drawable.ic_article_poll, "Создать опрос") { openPoll(-1) }
        insert(pollButton)
        insert(icon(R.id.messageAttach).apply {
            contentDescription = "Вложения и опрос"
            setOnClickListener { anchor ->
                menu(anchor, listOf("Фото и видео", "Файл", "Опрос")) { choice ->
                    when (choice) {
                        0 -> pickFiles("image/*", "video/*")
                        1 -> pickFiles("*/*")
                        else -> openPoll(-1)
                    }
                }
            }
        })
        insert(icon(R.id.messageCameraSwitch))
        insert(icon(R.id.messageVoice).apply {
            iconTint = ColorStateList.valueOf(host.getColor(R.color.navigation_active))
        })
        refreshTools()
    }

    private fun refreshTools() {
        media.showControls(true)
        pollButton.visibility = if (media.videoNoteMode) View.GONE else View.VISIBLE
    }

    private fun menu(anchor: View, labels: List<String>, choose: (Int) -> Unit) {
        val items = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, dp(6))
            background = rounded(R.color.block, 18)
        }
        val panel = ScrollView(host).apply { addView(items) }
        val location = IntArray(2)
        anchor.getLocationInWindow(location)
        val maxHeight = (location[1] - dp(46)).coerceAtLeast(dp(110))
        val popup = PopupWindow(panel, dp(248), minOf(maxHeight, dp(12 + labels.size * 48)), true).apply {
            elevation = dp(12).toFloat()
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            isOutsideTouchable = true
        }
        labels.forEachIndexed { index, value ->
            items.addView(label(value, 16f).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(18), 0, dp(12), 0)
                setBackgroundResource(android.R.drawable.list_selector_background)
                setOnClickListener {
                    popup.dismiss()
                    choose(index)
                }
            }, LinearLayout.LayoutParams(-1, dp(48)))
        }
        popup.showAtLocation(anchor, Gravity.TOP or Gravity.START,
            (location[0] - dp(22)).coerceIn(dp(8), (anchor.rootView.width - popup.width - dp(8)).coerceAtLeast(dp(8))),
            (location[1] - popup.height - dp(8)).coerceAtLeast(dp(12)))
    }

    private fun openPoll(index: Int) {
        if (draft.busy || media.recordingActive) return
        media.hidePicker()
        media.stopPlayback()
        draft.pollIndex = index
        val existing = draft.blocks.getOrNull(index) as? ThreadBlock.Poll
        pollEditor = PollEditor(host, draft, existing) { poll ->
            if (index >= 0) {
                page.checkpoint()
                draft.blocks[index] = poll
                page.render()
            } else page.insert(poll)
        }.also { it.show() }
    }

    private fun addSticker(path: String) {
        if (!canAttach() || draft.busy) return
        media.rememberPickerItem("stickers", path)
        page.insert(ThreadBlock.Sticker(path))
        renderedAttachments = draft.attachmentCount
        media.hidePicker()
        scroll.post { scroll.smoothScrollTo(0, page.input.top) }
    }

    private fun canAttach(): Boolean {
        if (draft.attachmentCount < WallThreadDraft.MAX_ATTACHMENTS) return true
        toast("Достигнут лимит вложений")
        return false
    }

    private fun pickFiles(vararg mime: String) {
        if (!canAttach()) return
        renderedAttachments = draft.attachmentCount
        media.hidePicker()
        runCatching { filePicker.launch(arrayOf(*mime)) }.onFailure { toast("Не удалось открыть список файлов") }
    }

    private fun recordingChanged(active: Boolean) {
        renderedAttachments = draft.attachmentCount
        publish.isEnabled = !active
        publish.alpha = if (active) 0.4f else 1f
        scroll.visibility = if (active && media.videoNoteMode) View.INVISIBLE else View.VISIBLE
    }

    private fun syncBusy() {
        publish.isEnabled = !draft.busy
        publish.alpha = if (draft.busy) 0.4f else 1f
        for (index in 0 until toolbar.childCount) toolbar.getChildAt(index).isEnabled = !draft.busy
        scroll.descendantFocusability = if (draft.busy) ViewGroup.FOCUS_BLOCK_DESCENDANTS else ViewGroup.FOCUS_AFTER_DESCENDANTS
    }

    fun restore() {
        if (draft.id != null) show()
    }

    fun onStop() = media.stop()

    fun onDestroy() {
        pollEditor?.dismiss()
        dialog?.dismiss()
    }

    private fun collect(): List<ThreadBlock> = draft.blocks.filterNot {
        it is ThreadBlock.Text && it.text.isBlank() && it.title.isBlank()
    }

    private fun close() {
        if (draft.busy || media.handleBack()) return
        fun discard() {
            draft.discard()
            dialog?.dismiss()
        }
        if (draft.original?.blocks.orEmpty() == collect()) discard()
        else AlertDialog.Builder(host).setTitle("Закрыть без сохранения?")
            .setNegativeButton("Продолжить", null)
            .setPositiveButton("Уйти") { _, _ -> discard() }.show()
    }

    private fun submit() {
        if (draft.busy || media.recordingActive) return
        val result = collect()
        if (result.isEmpty()) return toast("Добавьте текст или вложение")
        if (result.filterIsInstance<ArticleTable>().any { table -> table.rows.flatten().all { it.text.isBlank() } }) {
            return toast("Заполните таблицу или удалите её")
        }
        host.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(toolbar.windowToken, 0)
        media.hidePicker()
        if (saveToHistory == null) {
            draft.publish(result)
        } else if (draft.publishToHistory(result, saveToHistory)) {
            dialog?.dismiss()
        }
    }

    private fun label(value: String, size: Float) = TextView(host).apply {
        text = value
        textSize = size
        setTextColor(host.getColor(R.color.text_primary))
    }

    private fun symbol(icon: Int, description: String, click: (View) -> Unit): ImageButton = ImageButton(host).apply {
        setBackgroundResource(android.R.drawable.list_selector_background)
        contentDescription = description
        setImageResource(icon)
        setColorFilter(host.getColor(R.color.text_primary))
        setOnClickListener { click(it) }
    }

    private fun tool(value: String, description: String, click: (View) -> Unit) = label(value, 21f).apply {
        gravity = Gravity.CENTER
        setBackgroundResource(android.R.drawable.list_selector_background)
        contentDescription = description
        setOnClickListener { click(it) }
        isFocusable = true
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        cornerRadius = dp(radius).toFloat()
        setColor(host.getColor(color))
    }
    private fun toast(value: String) = Toast.makeText(host, value, Toast.LENGTH_SHORT).show()
    private fun dp(value: Int) = (value * host.resources.displayMetrics.density + 0.5f).toInt()
}
