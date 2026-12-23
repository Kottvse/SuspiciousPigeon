package com.kottvse.suspiciouspigeon.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.kottvse.suspiciouspigeon.R

// Полноэкранный редактор сохраняет длинный текст и возвращает его в исходное поле.
object FullscreenTextEditor {
    // Добавляет кнопку расширения к любому многострочному полю прототипа.
    fun wrapWithExpandButton(activity: Activity, input: EditText, title: String): LinearLayout {
        input.maxLines = 6
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 4), dp(activity, 4), dp(activity, 4), 0)
        }
        val expand = TextView(activity).apply {
            text = "⤢  Развернуть"
            textSize = 13f
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setTextColor(activity.getColor(R.color.navigation_active))
            setPadding(dp(activity, 8), dp(activity, 6), dp(activity, 8), dp(activity, 6))
            visibility = View.GONE
            setOnClickListener {
                show(activity, title, input.text.toString(), input.hint.toString()) { updatedText ->
                    input.setText(updatedText)
                    input.setSelection(input.text.length)
                }
            }
        }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                input.post { expand.visibility = if (input.lineCount >= 6) View.VISIBLE else View.GONE }
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        container.addView(input)
        container.addView(expand)
        input.post { expand.visibility = if (input.lineCount >= 6) View.VISIBLE else View.GONE }
        return container
    }

    fun show(
        activity: Activity,
        title: String,
        initialText: String,
        hint: String,
        onApply: (String) -> Unit
    ) {
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 16), dp(activity, 10), dp(activity, 16), dp(activity, 12))
            setBackgroundColor(activity.getColor(R.color.background))
        }
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleView = TextView(activity).apply {
            text = title
            textSize = 18f
            setTextColor(activity.getColor(R.color.text_primary))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, dp(activity, 52), 1f)
        }
        val cancel = TextView(activity).apply {
            text = "Отмена"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(activity.getColor(R.color.text_secondary))
            setPadding(dp(activity, 10), 0, dp(activity, 10), 0)
        }
        val save = TextView(activity).apply {
            text = "Готово"
            textSize = 14f
            gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(activity.getColor(R.color.navigation_active))
            setPadding(dp(activity, 10), 0, dp(activity, 4), 0)
        }
        header.addView(titleView)
        header.addView(cancel)
        header.addView(save)
        root.addView(header)

        val input = EditText(activity).apply {
            this.hint = hint
            setText(initialText)
            setSelection(text.length)
            minLines = 6
            maxLines = Int.MAX_VALUE
            gravity = Gravity.TOP or Gravity.START
            textSize = 16f
            setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12))
            setTextColor(activity.getColor(R.color.text_primary))
            setHintTextColor(activity.getColor(R.color.text_hint))
            background = GradientDrawable().apply {
                cornerRadius = dp(activity, 14).toFloat()
                setColor(activity.getColor(R.color.block))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            ).apply { topMargin = dp(activity, 8) }
        }
        root.addView(input)

        val dialog = Dialog(activity)
        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        cancel.setOnClickListener { dialog.dismiss() }
        save.setOnClickListener {
            onApply(input.text.toString())
            dialog.dismiss()
        }
        dialog.show()
        dialog.window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        input.requestFocus()
        input.post {
            val keyboard = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            keyboard.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun dp(activity: Activity, value: Int): Int =
        (value * activity.resources.displayMetrics.density).toInt()
}
