package com.kottvse.suspiciouspigeon.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.kottvse.suspiciouspigeon.R
import kotlin.math.min

/**
 * Полоса голосового сообщения в духе Telegram: ряд отдельных оранжевых столбиков,
 * высота которых зависит от громкости записи. Пройденная часть подсвечивается,
 * когда сообщение воспроизводится.
 */
class VoiceWaveformView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var bars: List<Int> = emptyList()
    private var progress: Float = 0f

    private val accent = context.getColor(R.color.navigation_active)
    private val played = context.getColor(R.color.accent_soft_text)

    init {
        setWillNotDraw(false)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    fun setWaveform(values: List<Int>, progress: Float = 0f) {
        bars = values.ifEmpty { listOf(22, 48, 36, 76, 54, 88, 41, 63, 74, 33, 59, 85, 46, 70, 31, 52) }
        this.progress = progress.coerceIn(0f, 1f)
        contentDescription = "Голосовое сообщение: ${(this.progress * 100).toInt()}%"
        invalidate()
    }

    fun setProgress(value: Float) {
        val safe = value.coerceIn(0f, 1f)
        if (safe == progress) return
        progress = safe
        contentDescription = "Голосовое сообщение: ${(progress * 100).toInt()}%"
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredWidth = context.dp(140) + paddingLeft + paddingRight
        val desiredHeight = context.dp(40) + paddingTop + paddingBottom
        setMeasuredDimension(
            resolveSize(desiredWidth, widthMeasureSpec),
            resolveSize(desiredHeight, heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (bars.isEmpty() || width == 0) return
        val availableWidth = width - paddingLeft - paddingRight
        val availableHeight = height - paddingTop - paddingBottom
        if (availableWidth <= 0 || availableHeight <= 0) return

        val count = bars.size
        val step = availableWidth.toFloat() / count
        val barWidth = min(context.dpFloat(3.2f), step * 0.62f).coerceAtLeast(context.dpFloat(1.6f))
        val top = paddingTop.toFloat()
        val centerY = top + availableHeight / 2f
        val minHeight = context.dpFloat(3.5f)
        val maxHeight = availableHeight.toFloat() * 0.92f
        val progressEdge = progress * count

        for (index in 0 until count) {
            val level = (bars[index].coerceIn(4, 100) / 100f)
            val barHeight = minHeight + (maxHeight - minHeight) * level
            val left = paddingLeft + step * index + (step - barWidth) / 2f
            val right = left + barWidth
            paint.color = if (index < progressEdge) played else accent
            canvas.drawRoundRect(
                left, centerY - barHeight / 2f, right, centerY + barHeight / 2f,
                barWidth / 2f, barWidth / 2f, paint
            )
        }
    }
}
