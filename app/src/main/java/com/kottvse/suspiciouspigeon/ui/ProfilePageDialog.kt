package com.kottvse.suspiciouspigeon.ui

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.kottvse.suspiciouspigeon.R

/** Общая шапка полноэкранных окон профиля. */
class ProfilePageDialog(
    context: Context,
    private val title: String,
    private val doneLabel: String? = null
) : Dialog(context) {
    fun showContent(content: View) {
        val page = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(context.getColor(R.color.background))
        }
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
        }
        val back = ImageButton(context).apply {
            setBackgroundResource(R.drawable.bg_circle_surface)
            setImageResource(R.drawable.ic_action_back)
            imageTintList = ColorStateList.valueOf(context.getColor(R.color.text_primary))
            contentDescription = context.getString(R.string.profile_back)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            val inset = dp(13)
            setPadding(inset, inset, inset, inset)
            setOnClickListener { dismiss() }
        }
        header.addView(back, LinearLayout.LayoutParams(dp(48), dp(48)).apply {
            marginEnd = dp(12)
        })
        header.addView(TextView(context).apply {
            text = title
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(context.getColor(R.color.text_primary))
        }, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        doneLabel?.let { label ->
            header.addView(TextView(context).apply {
                text = label
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(8), 0, dp(8), 0)
                setTextColor(context.getColor(R.color.navigation_active))
                setOnClickListener { dismiss() }
            }, LinearLayout.LayoutParams(WRAP_CONTENT, dp(48)))
        }

        page.addView(header, LinearLayout.LayoutParams(MATCH_PARENT, dp(60)))
        page.addView(content, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        setContentView(page)
        window?.setBackgroundDrawableResource(android.R.color.transparent)
        show()
        window?.setLayout(MATCH_PARENT, MATCH_PARENT)
    }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density + 0.5f).toInt()
}
