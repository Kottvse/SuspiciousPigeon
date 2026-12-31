package com.kottvse.suspiciouspigeon.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import com.kottvse.suspiciouspigeon.R
import kotlin.math.roundToInt

private fun Context.pixels(dp: Int) = (dp * resources.displayMetrics.density).roundToInt()

internal fun Context.postMenuButton(open: (View) -> Unit) = ImageButton(this).apply {
    layoutParams = LinearLayout.LayoutParams(pixels(48), pixels(48))
    setImageResource(R.drawable.ic_action_more)
    imageTintList = ColorStateList.valueOf(getColor(R.color.text_secondary))
    setBackgroundResource(android.R.drawable.list_selector_background)
    contentDescription = "Действия с публикацией"
    setOnClickListener { open(it) }
}

internal fun Context.postActions(
    likes: Int,
    liked: Boolean,
    comments: Int,
    expanded: Boolean,
    views: Int,
    onLike: () -> Unit,
    onComments: () -> Unit,
    onShare: () -> Unit
) = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL
    orientation = LinearLayout.HORIZONTAL
    isBaselineAligned = false

    fun action(icon: Int, label: String, count: Int? = null, active: Boolean = false, click: (() -> Unit)? = null) {
        val color = getColor(if (active) R.color.post_action_active else R.color.text_secondary)
        val button = TextView(context).apply {
            text = count?.toString().orEmpty()
            contentDescription = if (count == null) label else "$label, $count"
            textSize = 13f
            setTextColor(color)
            if (active) setTypeface(typeface, Typeface.BOLD)
            setSingleLine()
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            minHeight = pixels(48)
            compoundDrawablePadding = pixels(5)
            val image = context.getDrawable(icon)!!.mutate()
            image.setBounds(0, 0, pixels(21), pixels(21))
            image.setTint(color)
            setCompoundDrawablesRelative(image, null, null, null)
            if (click != null) {
                setPaddingRelative(pixels(4), 0, pixels(4), 0)
                val style = android.util.TypedValue()
                context.theme.resolveAttribute(android.R.attr.selectableItemBackground, style, true)
                setBackgroundResource(style.resourceId)
                setOnClickListener { click() }
                isFocusable = true
            }
        }
        val params = if (click == null) {
            button.maxWidth = pixels(88)
            LinearLayout.LayoutParams(-2, -2)
        } else LinearLayout.LayoutParams(0, -2, 1f)
        addView(button, params)
    }

    action(if (liked) R.drawable.ic_action_like_filled else R.drawable.ic_action_like_outline,
        if (liked) "Убрать отметку нравится" else "Нравится", likes, liked, onLike)
    action(R.drawable.ic_nav_chats, if (expanded) "Скрыть комментарии" else "Комментарии",
        comments, expanded, onComments)
    action(R.drawable.ic_action_share, "Поделиться", click = onShare)
    action(R.drawable.ic_action_views, "Просмотры", views)
}

internal fun LinearLayout.addPostText(
    body: CharSequence, expanded: Boolean, collapsedLines: Int, onExpanded: (Boolean) -> Unit
) {
    val textView = TextView(context).apply {
        text = body
        textSize = 16f
        setLineSpacing(context.pixels(2).toFloat(), 1f)
        setTextColor(context.getColor(R.color.text_primary))
        setPadding(0, context.pixels(8), 0, context.pixels(6))
        maxLines = if (expanded) Int.MAX_VALUE else collapsedLines
        ellipsize = if (expanded) null else TextUtils.TruncateAt.END
    }
    val more = TextView(context).apply {
        text = if (expanded) "Свернуть" else "Ещё"
        textSize = 14f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(context.getColor(R.color.post_action_active))
        minHeight = context.pixels(48)
        gravity = Gravity.CENTER_VERTICAL
        visibility = if (expanded) View.VISIBLE else View.GONE
        setOnClickListener { onExpanded(!expanded) }
    }
    if (!expanded) {
        textView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val layout = textView.layout ?: return@addOnLayoutChangeListener
            val last = layout.lineCount - 1
            val clipped = last >= 0 && (layout.getEllipsisCount(last) > 0 || layout.getLineEnd(last) < body.length)
            more.visibility = if (clipped) View.VISIBLE else View.GONE
            if (clipped) textView.setOnClickListener { onExpanded(true) }
            else textView.isClickable = false
        }
    }
    addView(textView)
    addView(more)
}
