package com.kottvse.suspiciouspigeon.ui

import android.graphics.Typeface
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.kottvse.suspiciouspigeon.R

fun BottomSheetDialog.showProfileContent(title: String, content: View) {
    fun dp(value: Int): Int = (value * context.resources.displayMetrics.density + 0.5f).toInt()

    val page = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(18), 0, 0)
    }
    page.addView(TextView(context).apply {
        text = title
        textSize = 20f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(context.getColor(R.color.text_primary))
        setPadding(dp(20), 0, dp(20), dp(12))
        isAccessibilityHeading = true
    })
    page.addView(ScrollView(context).apply { addView(content) }, LinearLayout.LayoutParams(-1, -2))
    setContentView(page)
    show()
    findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
        ?.setBackgroundResource(R.drawable.bg_profile_sheet)
    behavior.state = BottomSheetBehavior.STATE_EXPANDED
}
