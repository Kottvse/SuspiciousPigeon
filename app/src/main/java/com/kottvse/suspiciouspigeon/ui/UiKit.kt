package com.kottvse.suspiciouspigeon.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.kottvse.suspiciouspigeon.R
import kotlin.math.abs

enum class PigeonWeight { REGULAR, MEDIUM, SEMIBOLD, BOLD }

fun Context.dp(value: Int): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

fun Context.dpFloat(value: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

fun TextView.setPigeonFont(weight: PigeonWeight = PigeonWeight.REGULAR) {
    val fontRes = when (weight) {
        PigeonWeight.REGULAR -> R.font.inter_regular
        PigeonWeight.MEDIUM -> R.font.inter_medium
        PigeonWeight.SEMIBOLD -> R.font.inter_semibold
        PigeonWeight.BOLD -> R.font.inter_bold
    }
    val typeface: Typeface? = ResourcesCompat.getFont(context, fontRes)
    setTypeface(typeface)
    includeFontPadding = false
}

fun Context.pigeonTypeface(weight: PigeonWeight = PigeonWeight.REGULAR): Typeface? {
    val fontRes = when (weight) {
        PigeonWeight.REGULAR -> R.font.inter_regular
        PigeonWeight.MEDIUM -> R.font.inter_medium
        PigeonWeight.SEMIBOLD -> R.font.inter_semibold
        PigeonWeight.BOLD -> R.font.inter_bold
    }
    return ResourcesCompat.getFont(this, fontRes)
}

fun Context.roundedDrawable(
    color: Int,
    radiusDp: Float,
    strokeColor: Int? = null,
    strokeWidthDp: Float = 0f
): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.RECTANGLE
    setColor(color)
    cornerRadius = dpFloat(radiusDp)
    if (strokeColor != null) setStroke(dpFloat(strokeWidthDp).toInt().coerceAtLeast(1), strokeColor)
}

fun Context.ovalDrawable(color: Int): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    setColor(color)
}

private val avatarBackgrounds = intArrayOf(
    R.color.avatar_0_bg, R.color.avatar_1_bg, R.color.avatar_2_bg,
    R.color.avatar_3_bg, R.color.avatar_4_bg, R.color.avatar_5_bg
)
private val avatarForegrounds = intArrayOf(
    R.color.avatar_0_fg, R.color.avatar_1_fg, R.color.avatar_2_fg,
    R.color.avatar_3_fg, R.color.avatar_4_fg, R.color.avatar_5_fg
)

fun avatarPaletteIndex(key: String): Int = abs(key.hashCode()) % avatarBackgrounds.size

fun TextView.applySoftAvatar(key: String, sizeDp: Int, textSizeSp: Float = 16f) {
    val index = avatarPaletteIndex(key)
    background = context.ovalDrawable(context.getColor(avatarBackgrounds[index]))
    setTextColor(context.getColor(avatarForegrounds[index]))
    setPigeonFont(PigeonWeight.SEMIBOLD)
    textSize = textSizeSp
    gravity = Gravity.CENTER
    includeFontPadding = false
}
