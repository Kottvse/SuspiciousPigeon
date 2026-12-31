package com.kottvse.suspiciouspigeon.ui

import android.app.Activity
import android.content.res.ColorStateList
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import androidx.core.widget.NestedScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.kottvse.suspiciouspigeon.R

object StyledActionSheet {
    data class Action(
        val title: String,
        val subtitle: String,
        val icon: Int,
        val onClick: () -> Unit
    )

    fun show(activity: Activity, title: String, actions: List<Action>) {
        val dialog = BottomSheetDialog(activity)
        val accent = ColorStateList.valueOf(activity.getColor(R.color.post_action_active))
        val ripple = TypedValue()
        activity.theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(activity, 16), 0, dp(activity, 16))
        }
        content.addView(TextView(activity).apply {
            text = title
            isAccessibilityHeading = true
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(activity.getColor(R.color.text_primary))
            setPadding(dp(activity, 20), 0, dp(activity, 20), dp(activity, 10))
        })
        actions.forEach { action ->
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(activity, 60)
                setPadding(dp(activity, 20), dp(activity, 10), dp(activity, 20), dp(activity, 10))
                setBackgroundResource(ripple.resourceId)
                isFocusable = true
                setOnClickListener {
                    dialog.dismiss()
                    action.onClick()
                }
            }
            row.addView(ImageView(activity).apply {
                setImageResource(action.icon)
                imageTintList = accent
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(dp(activity, 24), dp(activity, 24)))
            val labels = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPaddingRelative(dp(activity, 16), 0, 0, 0)
            }
            labels.addView(TextView(activity).apply {
                text = action.title
                textSize = 16f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(activity.getColor(R.color.text_primary))
            })
            if (action.subtitle.isNotBlank()) {
                labels.addView(TextView(activity).apply {
                    text = action.subtitle
                    textSize = 13f
                    setTextColor(activity.getColor(R.color.text_secondary))
                })
            }
            row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            content.addView(row)
        }
        dialog.setContentView(NestedScrollView(activity).apply { addView(content) })
        dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.backgroundTintList =
            ColorStateList.valueOf(activity.getColor(R.color.background))
        dialog.behavior.apply {
            maxWidth = dp(activity, 540)
            skipCollapsed = true
            state = BottomSheetBehavior.STATE_EXPANDED
        }
        dialog.show()
    }

    private fun dp(activity: Activity, value: Int) = (value * activity.resources.displayMetrics.density).toInt()
}
