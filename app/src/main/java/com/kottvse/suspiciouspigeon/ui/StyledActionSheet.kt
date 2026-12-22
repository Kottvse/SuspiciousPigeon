package com.kottvse.suspiciouspigeon.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.card.MaterialCardView
import com.kottvse.suspiciouspigeon.R

// Компактное плавающее окно выбора действия с затемнением и blur фона.
object StyledActionSheet {
    data class Action(
        val title: String,
        val subtitle: String,
        val icon: Int,
        val onClick: () -> Unit
    )

    fun show(activity: Activity, title: String, actions: List<Action>) {
        val dialog = Dialog(activity)
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 20), dp(activity, 18), dp(activity, 20), dp(activity, 18))
            background = GradientDrawable().apply {
                setColor(activity.getColor(R.color.background))
                cornerRadius = dp(activity, 24).toFloat()
                setStroke(dp(activity, 1), activity.getColor(R.color.outline))
            }
        }
        content.addView(TextView(activity).apply {
            text = title
            textSize = 19f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(activity.getColor(R.color.text_primary))
            setPadding(0, 0, 0, dp(activity, 14))
        })
        actions.forEach { action ->
            val row = MaterialCardView(activity).apply {
                radius = dp(activity, 16).toFloat()
                cardElevation = 0f
                strokeWidth = dp(activity, 1)
                strokeColor = activity.getColor(R.color.outline)
                setCardBackgroundColor(activity.getColor(R.color.block))
                layoutParams = LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(activity, 8)
                }
                isClickable = true
                isFocusable = true
            }
            val rowContent = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12))
            }
            rowContent.addView(ImageView(activity).apply {
                setImageResource(action.icon)
                layoutParams = LinearLayout.LayoutParams(dp(activity, 24), dp(activity, 24))
                contentDescription = action.title
            })
            val labels = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(activity, 12), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            labels.addView(TextView(activity).apply {
                text = action.title
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(activity.getColor(R.color.text_primary))
            })
            labels.addView(TextView(activity).apply {
                text = action.subtitle
                textSize = 12f
                setTextColor(activity.getColor(R.color.text_secondary))
            })
            rowContent.addView(labels)
            row.addView(rowContent)
            row.setOnClickListener {
                dialog.dismiss()
                action.onClick()
            }
            content.addView(row)
        }
        dialog.setContentView(content)
        dialog.setCanceledOnTouchOutside(true)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.32f)
            setLayout(
                minOf(dp(activity, 480), activity.resources.displayMetrics.widthPixels - dp(activity, 40)),
                WindowManager.LayoutParams.WRAP_CONTENT
            )
            setGravity(Gravity.CENTER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setBackgroundBlurRadius(dp(activity, 18))
            }
        }
    }

    private fun dp(activity: Activity, value: Int) = (value * activity.resources.displayMetrics.density).toInt()
}
