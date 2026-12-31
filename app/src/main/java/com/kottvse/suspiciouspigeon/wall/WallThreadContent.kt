package com.kottvse.suspiciouspigeon.wall

import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.ImageView
import android.view.View
import android.widget.CheckBox
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.button.MaterialButton
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.chats.ChatComposerMedia

internal class WallThreadContent(
    private val host: androidx.appcompat.app.AppCompatActivity,
    private val store: WallThreadStore,
    private val media: ChatComposerMedia,
    private val historyId: String? = null
) {
    fun stop() = media.stopPlayback()

    fun addSticker(parent: LinearLayout, sticker: ThreadBlock.Sticker) {
        parent.addView(ImageView(host).apply {
            contentDescription = "Стикер " + media.stickerEmojiFor(sticker.path)
            setImageDrawable(media.loadStickerDrawable(sticker.path, dp(168)))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, LinearLayout.LayoutParams(dp(148), dp(148)))
    }

    fun addTo(parent: LinearLayout, thread: WallThread, update: (Int, ThreadBlock) -> Unit) {
        val content = column().apply { setPadding(0, dp(8), 0, dp(4)) }
        thread.blocks.forEachIndexed { index, block ->
            val part = column().apply {
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
            }
            when (block) {
                is ThreadBlock.Text -> addText(part, block) { update(index, it) }
                is ArticleTable -> addTable(part, block)
                is ThreadBlock.Poll -> addPoll(part, block) { update(index, it) }
                is ThreadBlock.Sticker -> addSticker(part, block)
                is ThreadBlock.Media -> addMedia(part, historyId ?: thread.id, block)
            }
            content.addView(part)
        }
        parent.addView(content)
    }

    private fun addText(parent: LinearLayout, block: ThreadBlock.Text, update: (ThreadBlock.Text) -> Unit) {
        when (block.style) {
            ThreadStyle.BULLETS, ThreadStyle.NUMBERS -> {
                block.items().forEachIndexed { index, value ->
                    val row = LinearLayout(host).apply { gravity = Gravity.TOP }
                    val marker = if (block.style == ThreadStyle.NUMBERS) "${index + 1}." else "•"
                    row.addView(text(marker), LinearLayout.LayoutParams(dp(34), -2))
                    row.addView(text(value), LinearLayout.LayoutParams(0, -2, 1f))
                    parent.addView(row)
                }
            }
            ThreadStyle.CHECKLIST -> {
                var checked = block.checked
                block.items().forEachIndexed { index, value ->
                    parent.addView(CheckBox(host).apply {
                        text = media.formatCustomEmojiText(value, dp(23))
                        setTextColor(host.getColor(R.color.text_primary))
                        isChecked = index in checked
                        minHeight = dp(48)
                        setOnCheckedChangeListener { _, selected ->
                            checked = if (selected) checked + index else checked - index
                            update(block.copy(checked = checked))
                        }
                    })
                }
            }
            ThreadStyle.FOLD -> {
                val sectionTitle = block.title.ifBlank { "Подробности" }
                val body = text(block.text).apply {
                    visibility = View.GONE
                    setPadding(dp(12), dp(4), dp(12), dp(8))
                }
                parent.addView(button("▸  $sectionTitle").apply {
                    setOnClickListener {
                        val expanded = body.visibility == View.VISIBLE
                        body.visibility = if (expanded) View.GONE else View.VISIBLE
                        text = if (expanded) "▸  $sectionTitle" else "▾  $sectionTitle"
                    }
                })
                parent.addView(body)
            }
            ThreadStyle.CODE -> {
                val code = text(block.text, 14f).apply {
                    typeface = Typeface.MONOSPACE
                    setTextIsSelectable(true)
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                }
                parent.addView(HorizontalScrollView(host).apply {
                    isFillViewport = true
                    background = panel()
                    addView(code)
                })
            }
            else -> {
                val size = when (block.style) {
                    ThreadStyle.TITLE -> 22f
                    ThreadStyle.SMALL -> 12f
                    else -> 15f
                }
                val body = text(block.text, size)
                when (block.style) {
                    ThreadStyle.TITLE -> body.setTypeface(body.typeface, Typeface.BOLD)
                    ThreadStyle.QUOTE -> {
                        body.setTypeface(body.typeface, Typeface.ITALIC)
                        body.setPadding(dp(10), dp(6), dp(8), dp(6))
                        val quote = LinearLayout(host)
                        quote.addView(View(host).apply {
                            setBackgroundColor(host.getColor(R.color.navigation_active))
                        }, LinearLayout.LayoutParams(dp(3), -1))
                        quote.addView(body, LinearLayout.LayoutParams(0, -2, 1f))
                        parent.addView(quote)
                        return
                    }
                    ThreadStyle.CALLOUT -> {
                        body.background = panel()
                        body.setPadding(dp(12), dp(10), dp(12), dp(10))
                    }
                    ThreadStyle.INDENT -> body.setPaddingRelative(dp(24), 0, 0, 0)
                    ThreadStyle.SMALL -> body.setTextColor(host.getColor(R.color.text_secondary))
                    else -> Unit
                }
                parent.addView(body)
            }
        }
    }

    private fun addTable(parent: LinearLayout, table: ArticleTable) {
        val grid = column()
        val width = dp(if (table.compact) 94 else 128)
        table.rows.forEachIndexed { r, cells ->
            val row = LinearLayout(host)
            cells.forEachIndexed { c, cell ->
                row.addView(text(cell.text).apply {
                    applyTableStyle(table, r, c)
                }, LinearLayout.LayoutParams(width, -1))
            }
            grid.addView(row)
        }
        parent.addView(HorizontalScrollView(host).apply { addView(grid) })
    }

    private fun addPoll(parent: LinearLayout, poll: ThreadBlock.Poll, update: (ThreadBlock.Poll) -> Unit) {
        parent.background = panel()
        parent.setPadding(dp(12), dp(8), dp(12), dp(8))
        parent.addView(text(poll.question, 17f).apply { setTypeface(typeface, Typeface.BOLD) })
        if (poll.description.isNotBlank()) parent.addView(text(poll.description))
        val caption = text("", 13f).apply { setTextColor(host.getColor(R.color.text_secondary)) }
        parent.addView(caption)
        var votes = poll.votes
        var selected = votes
        val order = if (poll.shuffle) poll.options.indices.shuffled(kotlin.random.Random(poll.hashCode() - poll.votes.hashCode()))
            else poll.options.indices.toList()
        val choices = mutableMapOf<Int, MaterialButton>()
        val confirm = button("Проголосовать")
        fun closed() = poll.closesAt > 0 && System.currentTimeMillis() >= poll.closesAt
        fun redraw() {
            val locked = closed() || (!poll.changeable && votes.isNotEmpty())
            caption.text = when {
                closed() -> "Опрос завершён"
                poll.correct >= 0 && votes.isNotEmpty() -> if (poll.correct in votes) "Верно" else "Неверно"
                poll.correct >= 0 -> "Викторина"
                poll.multiple -> "Можно выбрать несколько ответов"
                else -> "Один ответ"
            }
            choices.forEach { (index, choice) ->
                val marker = when {
                    votes.isNotEmpty() && poll.correct == index -> "✓"
                    index in selected -> if (poll.multiple) "☑" else "●"
                    poll.multiple -> "☐"
                    else -> "○"
                }
                choice.text = "$marker   ${poll.options[index]}"
                choice.isSelected = index in selected
                choice.isEnabled = !locked
                choice.setTextColor(host.getColor(if (index in selected) R.color.navigation_active else R.color.text_primary))
            }
            confirm.visibility = if (poll.multiple && !locked) View.VISIBLE else View.GONE
            confirm.isEnabled = selected != votes && (selected.isNotEmpty() || poll.changeable)
            confirm.text = if (selected.isEmpty() && votes.isNotEmpty()) "Отозвать голос" else "Проголосовать"
        }
        fun commit() {
            if (!closed()) {
                votes = selected
                update(poll.copy(votes = votes))
            } else selected = votes
            redraw()
        }
        order.forEach { index ->
            val choice = button("").apply {
                setOnClickListener {
                    if (closed()) {
                        selected = votes
                        redraw()
                    } else if (poll.multiple) {
                        selected = if (index in selected) selected - index else selected + index
                        redraw()
                    } else {
                        selected = if (index in selected) emptySet() else setOf(index)
                        commit()
                    }
                }
            }
            choices[index] = choice
            parent.addView(choice)
        }
        confirm.setOnClickListener { commit() }
        parent.addView(confirm)
        redraw()
    }

    fun addMedia(parent: LinearLayout, id: String, block: ThreadBlock.Media) {
        val uri = store.attachments.attachmentUri(id, block.key, block.name)
        if (uri == null) {
            parent.addView(text("${block.name} · файл недоступен", 14f))
            return
        }
        if (block.kind == ThreadMedia.FILE) {
            parent.addView(button("📎  ${block.name}").apply {
                setOnClickListener {
                    runCatching {
                        host.startActivity(Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, block.mime)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        })
                    }.onFailure { toast("Нет приложения для открытия файла") }
                }
            })
            return
        }
        val duration = block.durationMs.coerceAtLeast(1) / 1000f
        if (block.kind == ThreadMedia.VIDEO) {
            parent.addView(media.createVideoNoteView(uri, duration), LinearLayout.LayoutParams(dp(164), dp(164)))
        } else {
            parent.addView(media.createVoiceNoteView(uri, duration))
        }
    }

    private fun column() = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }
    private fun text(value: String, size: Float = 15f) = TextView(host).apply {
        text = media.formatCustomEmojiText(value, dp(23))
        textSize = size
        setTextColor(host.getColor(R.color.text_primary))
    }
    private fun button(value: String) = MaterialButton(host,
        null, com.google.android.material.R.attr.borderlessButtonStyle).apply {
        text = media.formatCustomEmojiText(value, dp(23))
        isAllCaps = false
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        minHeight = dp(48)
        setTextColor(host.getColor(R.color.text_primary))
    }

    private fun panel() = GradientDrawable().apply {
        cornerRadius = dp(10).toFloat()
        setColor(host.getColor(R.color.surface_secondary))
    }

    private fun toast(value: String) = Toast.makeText(host, value, Toast.LENGTH_SHORT).show()
    private fun dp(value: Int) = (value * host.resources.displayMetrics.density + 0.5f).toInt()
}
