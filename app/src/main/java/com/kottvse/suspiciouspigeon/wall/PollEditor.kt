package com.kottvse.suspiciouspigeon.wall

import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentDialog
import androidx.activity.addCallback
import androidx.core.view.WindowCompat
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.materialswitch.MaterialSwitch
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets
import java.text.DateFormat
import java.util.Date

internal class PollEditor(
    private val host: androidx.appcompat.app.AppCompatActivity,
    private val draft: WallThreadDraft,
    private val original: ThreadBlock.Poll?,
    private val done: (ThreadBlock.Poll) -> Unit
) {
    private val dialog = ComponentDialog(host)
    private var poll: ThreadBlock.Poll
        get() = requireNotNull(draft.pollDraft)
        set(value) { draft.pollDraft = value }
    private val answers = column()
    private val settings = column()

    fun show() {
        if (draft.pollDraft == null) poll = original ?: ThreadBlock.Poll()
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = column().apply {
            setBackgroundColor(host.getColor(R.color.background))
            applySystemAndImeInsets()
        }
        val header = LinearLayout(host).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(12), dp(6))
            addView(android.widget.ImageButton(host).apply {
                setImageResource(R.drawable.ic_action_back)
                setColorFilter(host.getColor(R.color.text_primary))
                background = rounded(R.color.surface_secondary, 24)
                contentDescription = "Вернуться к тексту"
                setOnClickListener { cancel() }
            }, LinearLayout.LayoutParams(dp(46), dp(46)))
            addView(label(if (original == null) "Новый опрос" else "Опрос", 19f).apply {
                gravity = Gravity.CENTER
                setTypeface(typeface, Typeface.BOLD)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(label(if (original == null) "Создать" else "Готово", 15f).apply {
                gravity = Gravity.CENTER
                background = rounded(R.color.navigation_active, 24)
                setTextColor(host.getColor(R.color.on_accent))
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(16), 0, dp(16), 0)
                setOnClickListener { submit() }
            }, LinearLayout.LayoutParams(-2, dp(44)))
        }
        root.addView(header)
        val form = column().apply { setPadding(dp(14), dp(10), dp(14), dp(24)) }
        form.addView(section("Вопрос").apply {
            addView(input(poll.question, "Текст вопроса", 300) { poll = poll.copy(question = it) })
            addView(divider())
            addView(input(poll.description, "Описание (необязательно)", 1000) { poll = poll.copy(description = it) })
        })
        form.addView(section("Варианты ответа").apply { addView(answers) })
        form.addView(section("Настройки").apply { addView(settings) })
        root.addView(ScrollView(host).apply { addView(form) }, LinearLayout.LayoutParams(-1, 0, 1f))
        updateAnswers()
        updateSettings()
        dialog.setContentView(root)
        dialog.setCanceledOnTouchOutside(false)
        dialog.onBackPressedDispatcher.addCallback { cancel() }
        dialog.window?.apply {
            WindowCompat.setDecorFitsSystemWindows(this, false)
            setBackgroundDrawable(ColorDrawable(host.getColor(R.color.background)))
        }
        dialog.show()
        dialog.window?.setLayout(-1, -1)
    }

    private fun updateAnswers(focus: Int = -1) {
        answers.removeAllViews()
        poll.options.forEachIndexed { index, value ->
            val row = LinearLayout(host).apply { gravity = Gravity.CENTER_VERTICAL }
            val quiz = poll.correct >= 0
            val selected = poll.correct == index
            row.addView(label(if (quiz) (if (selected) "●" else "○") else "${index + 1}", 16f).apply {
                setTextColor(host.getColor(if (selected) R.color.navigation_active else R.color.text_hint))
                gravity = Gravity.CENTER
                if (quiz) {
                    contentDescription = "Выбрать правильный ответ ${index + 1}"
                    setOnClickListener {
                        poll = poll.copy(correct = index)
                        updateAnswers()
                    }
                }
            }, LinearLayout.LayoutParams(dp(34), dp(48)))
            val field = input(value, "Ответ", 150) { text ->
                poll = poll.copy(options = poll.options.toMutableList().apply { set(index, text) })
            }
            row.addView(field, LinearLayout.LayoutParams(0, -2, 1f))
            if (poll.options.size > 2) {
                row.addView(label("×", 22f).apply {
                    gravity = Gravity.CENTER
                    contentDescription = "Убрать ответ ${index + 1}"
                    setOnClickListener {
                        val correct = when {
                            poll.correct == index -> 0
                            poll.correct > index -> poll.correct - 1
                            else -> poll.correct
                        }
                        poll = poll.copy(options = poll.options.toMutableList().apply { removeAt(index) }, correct = correct)
                        updateAnswers()
                    }
                }, LinearLayout.LayoutParams(dp(42), dp(48)))
            }
            answers.addView(row)
            if (index == focus) field.post { field.requestFocus() }
            answers.addView(divider())
        }
        if (poll.options.size < 12) {
            answers.addView(label("＋  Добавить ответ", 16f).apply {
                accent()
                setOnClickListener {
                    poll = poll.copy(options = poll.options + "")
                    updateAnswers(poll.options.lastIndex)
                }
            })
        }
    }

    private fun updateSettings() {
        settings.removeAllViews()
        fun toggle(title: String, checked: Boolean, change: (Boolean) -> Unit) {
            settings.addView(MaterialSwitch(host).apply {
                text = title
                textSize = 16f
                minHeight = dp(54)
                setTextColor(host.getColor(R.color.text_primary))
                isChecked = checked
                setOnCheckedChangeListener { _, enabled -> change(enabled) }
            }, LinearLayout.LayoutParams(-1, -2))
        }
        toggle("Несколько ответов", poll.multiple) {
            poll = poll.copy(multiple = it, correct = -1)
            updateAnswers()
            updateSettings()
        }
        toggle("Можно изменить голос", poll.changeable) { poll = poll.copy(changeable = it) }
        toggle("Случайный порядок", poll.shuffle) { poll = poll.copy(shuffle = it) }
        toggle("Правильный ответ", poll.correct >= 0) {
            poll = poll.copy(correct = if (it) 0 else -1, multiple = false)
            updateAnswers()
            updateSettings()
        }
        if (poll.correct >= 0) settings.addView(label("Отметьте верный вариант слева от ответа", 14f))
        val deadline = if (poll.closesAt == 0L) "Без срока" else
            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(poll.closesAt))
        settings.addView(label("Завершение  ·  $deadline  ▾", 15f).apply {
            accent()
            setOnClickListener { anchor ->
                val menu = PopupMenu(host, anchor)
                listOf("Без срока" to 0, "Через час" to 1, "Через сутки" to 24, "Через неделю" to 168)
                    .forEach { (title, hours) ->
                        menu.menu.add(title).setOnMenuItemClickListener {
                            poll = poll.copy(closesAt = if (hours == 0) 0 else System.currentTimeMillis() + hours * 3600000L)
                            updateSettings()
                            true
                        }
                    }
                menu.show()
            }
        })
    }

    private fun submit() {
        val options = poll.options.map(String::trim)
        if (poll.question.isBlank() || options.any(String::isBlank) ||
            options.distinctBy { it.lowercase() }.size != options.size) {
            Toast.makeText(host, "Заполните вопрос и укажите разные варианты ответа", Toast.LENGTH_SHORT).show()
            return
        }
        val keepVotes = original?.question == poll.question.trim() && original.options == options &&
            original.multiple == poll.multiple && original.correct == poll.correct
        val result = poll.copy(question = poll.question.trim(), description = poll.description.trim(),
            options = options, votes = if (keepVotes) poll.votes else emptySet())
        cancel()
        done(result)
    }

    private fun cancel() {
        draft.pollDraft = null
        draft.pollIndex = -1
        dismiss()
    }

    fun dismiss() = dialog.dismiss()

    private fun input(value: String, prompt: String, limit: Int, change: (String) -> Unit) = EditText(host).apply {
        background = null
        textSize = 17f
        setTextColor(host.getColor(R.color.text_primary))
        setHintTextColor(host.getColor(R.color.text_hint))
        hint = prompt
        setPadding(0, dp(10), 0, dp(10))
        minHeight = dp(52)
        setText(value)
        filters = arrayOf(InputFilter.LengthFilter(maxOf(limit, value.length)))
        doAfterTextChanged { change(it.toString()) }
    }

    private fun section(title: String) = column().apply {
        background = rounded(R.color.surface_secondary, 18)
        setPadding(dp(16), dp(8), dp(16), dp(6))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) }
        addView(label(title, 14f).apply { accent(); setTypeface(typeface, Typeface.BOLD) })
    }

    private fun TextView.accent() {
        gravity = Gravity.CENTER_VERTICAL
        minHeight = dp(44)
        setTextColor(host.getColor(R.color.navigation_active))
    }

    private fun label(value: String, size: Float) = TextView(host).apply {
        text = value
        textSize = size
        setTextColor(host.getColor(R.color.text_primary))
    }

    private fun divider() = View(host).apply {
        setBackgroundColor(host.getColor(R.color.outline))
        alpha = 0.45f
        layoutParams = LinearLayout.LayoutParams(-1, 1)
    }
    private fun column() = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }
    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        cornerRadius = dp(radius).toFloat()
        setColor(host.getColor(color))
    }
    private fun dp(value: Int) = (value * host.resources.displayMetrics.density + 0.5f).toInt()
}
