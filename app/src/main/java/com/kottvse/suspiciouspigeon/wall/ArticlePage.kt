package com.kottvse.suspiciouspigeon.wall

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputFilter
import android.text.InputType
import android.text.Layout
import android.text.Spanned
import android.text.style.LeadingMarginSpan
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.chats.ChatComposerMedia

internal class ArticlePage(
    private val host: androidx.appcompat.app.AppCompatActivity,
    private val draft: WallThreadDraft,
    private val media: ChatComposerMedia,
    private val content: WallThreadContent,
    private val editPoll: (Int) -> Unit
) {
    val page = LinearLayout(host).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(12), dp(18), dp(28))
    }
    private val parts get() = draft.blocks
    private val fields = mutableMapOf<Int, EditText>()
    private var focused: EditText? = null
    private val undo = ArrayDeque<List<ThreadBlock>>()
    private val redo = ArrayDeque<List<ThreadBlock>>()
    private var typing: EditText? = null
    private var lastTypedAt = 0L
    private val undoButton = historyButton("Отменить", false)
    private val redoButton = historyButton("Повторить", true)

    private fun historyButton(title: String, forward: Boolean) = ImageButton(host).apply {
        setImageResource(R.drawable.ic_article_undo)
        setColorFilter(host.getColor(R.color.text_primary))
        contentDescription = title
        scaleX = if (forward) -1f else 1f
        background = null
        setOnClickListener {
            if (draft.busy || media.recordingActive) return@setOnClickListener
            val from = if (forward) redo else undo
            val to = if (forward) undo else redo
            if (from.isNotEmpty()) {
                to.addLast(parts.toList())
                parts.clear()
                parts.addAll(from.removeLast())
                render(draft.cursorIndex, draft.cursorOffset)
            }
        }
    }

    private fun updateHistoryButtons() {
        undoButton.isEnabled = undo.isNotEmpty()
        redoButton.isEnabled = redo.isNotEmpty()
        undoButton.alpha = if (undoButton.isEnabled) 1f else 0.3f
        redoButton.alpha = if (redoButton.isEnabled) 1f else 0.3f
    }

    fun checkpoint(editor: EditText? = null) {
        val now = android.os.SystemClock.uptimeMillis()
        if (editor == null || typing !== editor || now - lastTypedAt > 700) {
            if (undo.size >= 32) undo.removeFirst()
            undo.addLast(parts.toList())
            redo.clear()
            updateHistoryButtons()
        }
        typing = editor
        lastTypedAt = now
    }

    fun resetHistory() {
        undo.clear()
        redo.clear()
        typing = null
        updateHistoryButtons()
    }

    val input get() = focused ?: fields[draft.cursorIndex] ?: fields.getValue(1.coerceAtMost(parts.lastIndex))

    fun render(focus: Int? = null, offset: Int = 0) {
        media.stopPlayback()
        focused = null
        typing = null
        updateHistoryButtons()
        fields.clear()
        page.removeAllViews()
        draft.ensureWritingSpace()
        parts.forEachIndexed { index, part ->
            when (part) {
                is ThreadBlock.Text -> paragraph(index, part)
                is ArticleTable -> table(index, part)
                is ThreadBlock.Poll -> {
                    val summary = LinearLayout(host).apply {
                        orientation = LinearLayout.VERTICAL
                        background = surface()
                        setPadding(dp(14), dp(12), dp(14), dp(12))
                        addView(label("Опрос  ·  ${part.options.size} отв.", 13f).apply {
                            setTextColor(host.getColor(R.color.navigation_active))
                        })
                        addView(label(part.question, 17f).apply { setTypeface(typeface, Typeface.BOLD) })
                        part.options.forEach { addView(label("○   $it", 15f)) }
                        setOnClickListener { editPoll(index) }
                    }
                    attachment(index, summary)
                }
                is ThreadBlock.Sticker, is ThreadBlock.Media -> {
                    val item = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }
                    if (part is ThreadBlock.Sticker) content.addSticker(item, part)
                    if (part is ThreadBlock.Media) content.addMedia(item, draft.mediaOwner, part)
                    attachment(index, item)
                }
            }
        }
        val destination = fields[focus ?: draft.cursorIndex] ?: fields.values.last()
        focused = destination
        destination.setSelection((if (focus != null) offset else draft.cursorOffset).coerceIn(0, destination.length()))
        if (focus != null) destination.requestFocus()
    }

    private fun field(value: String, prompt: String, index: Int, limit: Int = 16000) = EditText(host).apply {
        background = null
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        gravity = Gravity.TOP or Gravity.START
        setPadding(0, dp(6), 0, dp(6))
        setTextColor(host.getColor(R.color.text_primary))
        setHintTextColor(host.getColor(R.color.text_hint))
        setLineSpacing(dp(2).toFloat(), 1f)
        textSize = 17f
        hint = prompt
        filters = arrayOf(InputFilter.LengthFilter(maxOf(limit, value.length)))
        setText(media.formatCustomEmojiText(value, dp(24)))
        doAfterTextChanged { if (isAttachedToWindow) checkpoint(this) }
        setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                focused = this
                draft.cursorIndex = index
            }
        }
        setOnClickListener { media.hidePicker() }
    }

    private fun paragraph(index: Int, part: ThreadBlock.Text) {
        val style = part.style
        if (style == ThreadStyle.FOLD) {
            page.addView(field(part.title, "Заголовок раздела", index).apply {
                setTypeface(typeface, Typeface.BOLD)
                doAfterTextChanged { parts[index] = (parts[index] as ThreadBlock.Text).copy(title = it.toString()) }
            })
        }
        val prompt = when {
            index == 0 -> "Название"
            style == ThreadStyle.TEXT -> if (index == 1) "Ваш текст…" else "Продолжить…"
            else -> style.label
        }
        val editor = field(part.text, prompt, index)
        fields[index] = editor
        editor.apply {
            when (style) {
                ThreadStyle.TITLE -> {
                    typeface = Typeface.create("serif", Typeface.BOLD)
                    textSize = if (index == 0) 26f else 21f
                }
                ThreadStyle.QUOTE, ThreadStyle.CALLOUT -> {
                    background = surface()
                    if (style == ThreadStyle.QUOTE) {
                        setTypeface(typeface, Typeface.ITALIC)
                        background = android.graphics.drawable.LayerDrawable(arrayOf(
                            android.graphics.drawable.ColorDrawable(host.getColor(R.color.navigation_active)),
                            android.graphics.drawable.ColorDrawable(host.getColor(R.color.surface_secondary))
                        )).apply { setLayerInset(1, dp(3), 0, 0, 0) }
                    }
                    setPadding(dp(12), dp(8), dp(10), dp(8))
                }
                ThreadStyle.CODE -> {
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                    typeface = Typeface.MONOSPACE
                    textSize = 15f
                    background = surface()
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                }
                ThreadStyle.SMALL -> textSize = 13f
                ThreadStyle.INDENT, ThreadStyle.FOLD -> setPaddingRelative(dp(24), dp(5), 0, dp(5))
                ThreadStyle.BULLETS, ThreadStyle.NUMBERS, ThreadStyle.CHECKLIST ->
                    text.setSpan(ListMargin(style), 0, length(), Spanned.SPAN_INCLUSIVE_INCLUSIVE)
                ThreadStyle.TEXT -> if (index == parts.lastIndex) minLines = 3
            }
            doAfterTextChanged {
                val previous = parts[index] as ThreadBlock.Text
                parts[index] = previous.copy(text = it.toString(), checked = emptySet())
                draft.cursorOffset = selectionStart
            }
        }
        if (index == 0) {
            val row = LinearLayout(host).apply { gravity = Gravity.TOP }
            row.addView(editor, LinearLayout.LayoutParams(0, -2, 1f))
            val history = LinearLayout(host).apply {
                background = surface()
                listOf(undoButton, redoButton).forEach { button ->
                    (button.parent as? LinearLayout)?.removeView(button)
                    addView(button, LinearLayout.LayoutParams(dp(42), dp(44)))
                }
            }
            row.addView(history)
            page.addView(row)
        } else page.addView(editor)
    }

    private inner class ListMargin(private val style: ThreadStyle) : LeadingMarginSpan {
        override fun getLeadingMargin(first: Boolean) = dp(32)
        override fun drawLeadingMargin(canvas: Canvas, paint: Paint, x: Int, dir: Int, top: Int,
            baseline: Int, bottom: Int, text: CharSequence, start: Int, end: Int, first: Boolean, layout: Layout) {
            if (!first) return
            val marker = when (style) {
                ThreadStyle.NUMBERS -> "${text.subSequence(0, start).count { it == '\n' } + 1}."
                ThreadStyle.CHECKLIST -> "☐"
                else -> "•"
            }
            canvas.drawText(marker, x.toFloat(), baseline.toFloat(), paint)
        }
    }

    fun format(style: ThreadStyle) {
        val index = fields.entries.firstOrNull { it.value === input }?.key ?: return
        val source = parts[index] as ThreadBlock.Text
        checkpoint()
        val value = source.text
        val start = minOf(input.selectionStart, input.selectionEnd).coerceIn(0, value.length)
        val end = maxOf(input.selectionStart, input.selectionEnd).coerceIn(start, value.length)
        val left = value.lastIndexOf('\n', start - 1) + 1
        val right = value.indexOf('\n', maxOf(start, end - 1)).let { if (it < 0) value.length else it }
        val replacement = mutableListOf<ThreadBlock>()
        if (left > 0) replacement.add(source.copy(text = value.substring(0, left - 1)))
        val target = index + replacement.size
        replacement.add(ThreadBlock.Text(style, value.substring(left, right),
            if (style == ThreadStyle.FOLD) source.title else ""))
        if (right < value.length) replacement.add(source.copy(text = value.substring(right + 1), checked = emptySet()))
        parts.removeAt(index)
        parts.addAll(index, replacement)
        render(target + if (target == 0 && style != ThreadStyle.TITLE) 1 else 0, end - left)
    }

    fun insert(part: ThreadBlock) {
        checkpoint()
        val index = fields.entries.firstOrNull { it.value === input }?.key
        val position = if (index == null) parts.size else index + 1
        val original = parts.getOrNull(position - 1) as? ThreadBlock.Text
        if (index != null && index > 0 && original != null) {
            val cursor = input.selectionEnd.coerceIn(0, original.text.length)
            if (cursor < original.text.length) {
                parts[index] = original.copy(text = original.text.take(cursor))
                parts.add(position, original.copy(text = original.text.drop(cursor), checked = emptySet()))
            }
        }
        parts.add(position, part)
        if (parts.getOrNull(position + 1) !is ThreadBlock.Text) {
            parts.add(position + 1, ThreadBlock.Text(ThreadStyle.TEXT))
        }
        render(position + 1)
    }

    private fun attachment(index: Int, view: View) {
        val row = LinearLayout(host).apply { gravity = Gravity.TOP }
        row.addView(view, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(label("×", 24f).apply {
            gravity = Gravity.CENTER
            contentDescription = "Убрать вложение"
            setOnClickListener {
                if (draft.busy || media.recordingActive) return@setOnClickListener
                media.stopPlayback()
                if (parts[index] is ThreadBlock.Media) resetHistory() else checkpoint()
                val removed = parts.removeAt(index)
                if (removed is ThreadBlock.Media) draft.discardMedia(removed)
                render()
            }
        }, LinearLayout.LayoutParams(dp(44), dp(48)))
        page.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6); bottomMargin = dp(6) })
    }

    private fun table(index: Int, table: ArticleTable) {
        val box = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }
        TableEditor(table, box, { field(it, "", index, 200) }, { checkpoint() }) {
            parts[index] = it
        }
        attachment(index, box)
    }

    private fun label(value: String, size: Float) = TextView(host).apply {
        text = value
        textSize = size
        setTextColor(host.getColor(R.color.text_primary))
        setPadding(0, dp(3), 0, dp(3))
    }

    private fun surface() = GradientDrawable().apply {
        cornerRadius = dp(14).toFloat()
        setColor(host.getColor(R.color.surface_secondary))
    }

    private fun dp(value: Int) = (value * host.resources.displayMetrics.density + 0.5f).toInt()
}
