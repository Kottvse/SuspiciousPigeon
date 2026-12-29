package com.kottvse.suspiciouspigeon.chats

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import com.kottvse.suspiciouspigeon.R
import kotlin.math.pow

/** Новая амплитуда появляется справа, а предыдущие столбики плавно смещаются влево. */
class RecordingWaveformView(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val history = FloatArray(100)
    private val samples = StringBuilder()
    fun snapshot() = samples.toString()

    private var newest = 0
    private var recentAmplitude = 0f
    private var sampledAt = 0L
    private var slide = true
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.text_primary)
        strokeWidth = 1.7f * density
        strokeCap = Paint.Cap.ROUND
    }

    fun reset(animate: Boolean) {
        samples.clear()
        history.fill(0f)
        newest = 0
        recentAmplitude = 0f
        sampledAt = 0L
        slide = animate && ValueAnimator.areAnimatorsEnabled()
        invalidate()
    }

    fun addSample(amplitude: Float) {
        val value = (amplitude.coerceIn(0f, 1f) * 2.8f).coerceAtMost(1f).pow(0.65f)
        recentAmplitude = if (value > recentAmplitude) value
            else recentAmplitude * 0.6f + value * 0.4f
        newest = (newest + 1) % history.size
        history[newest] = recentAmplitude
        samples.append((recentAmplitude * 15).toInt().digitToChar(16))
        sampledAt = SystemClock.uptimeMillis()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val center = height / 2f
        val step = density * 3.8f
        val elapsed = SystemClock.uptimeMillis() - sampledAt
        val slideProgress = if (slide && sampledAt > 0) (elapsed / SAMPLE_MS.toFloat()).coerceIn(0f, 1f) else 1f
        val right = width - paint.strokeWidth
        for (index in history.indices) {
            val x = right - index * step + step * (1f - slideProgress)
            if (x < paint.strokeWidth) break
            if (x > right) continue
            val level = history[(newest - index + history.size) % history.size]
            val halfBar = (height * 0.36f * level).coerceAtLeast(0.15f)
            if (index == 0) paint.alpha = (135 + 120 * slideProgress).toInt() else paint.alpha = 255
            canvas.drawLine(x, center - halfBar, x, center + halfBar, paint)
        }
        if (slideProgress < 1f && isShown) postInvalidateOnAnimation()
    }

    internal companion object {
        const val SAMPLE_MS = 70L
    }
}
