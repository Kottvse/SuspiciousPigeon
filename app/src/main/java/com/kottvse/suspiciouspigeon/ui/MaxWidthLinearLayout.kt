package com.kottvse.suspiciouspigeon.ui

import android.content.Context
import android.util.AttributeSet
import android.widget.LinearLayout

/** LinearLayout с ограничением ширины: пузырь не растягивается на весь экран. */
class MaxWidthLinearLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {
    var maxWidthPx: Int = Int.MAX_VALUE
        set(value) {
            field = value
            requestLayout()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val mode = MeasureSpec.getMode(widthMeasureSpec)
        val size = MeasureSpec.getSize(widthMeasureSpec)
        val capped = MeasureSpec.makeMeasureSpec(
            if (mode == MeasureSpec.UNSPECIFIED) maxWidthPx else minOf(size, maxWidthPx),
            MeasureSpec.AT_MOST
        )
        super.onMeasure(capped, heightMeasureSpec)
    }
}
