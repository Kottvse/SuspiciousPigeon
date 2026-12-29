package com.kottvse.suspiciouspigeon.chats

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import androidx.appcompat.widget.AppCompatSeekBar

internal class VoiceTimeline(context: Context, private val peaks: String) : AppCompatSeekBar(context) {
    private val unit = resources.displayMetrics.density
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xff479ee6.toInt()
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 2 * unit
    }

    init {
        background = null
        progressDrawable = null
        thumb = null
        setPadding((4 * unit).toInt(), 0, (4 * unit).toInt(), 0)
        contentDescription = "Позиция воспроизведения"
    }

    override fun onDraw(canvas: Canvas) {
        val span = width - paddingLeft - paddingRight
        if (span <= 0) return
        val count = (span / (3.4f * unit)).toInt().coerceAtLeast(1)
        val middle = height / 2f
        val played = progress.toFloat() / max.coerceAtLeast(1)
        for (i in 0 until count) {
            val start = i * peaks.length / count
            val end = ((i + 1) * peaks.length / count).coerceAtLeast(start + 1)
            var peak = 0
            for (j in start until end) peak = maxOf(peak, peaks.getOrNull(j)?.digitToIntOrNull(16) ?: 0)
            val fraction = (i + .5f) / count
            val x = paddingLeft + span * fraction
            val half = (1.3f + peak * .59f) * unit
            ink.alpha = if (fraction <= played) 255 else 120
            canvas.drawLine(x, middle - half, x, middle + half, ink)
        }
    }

    fun onSeek(action: (Float) -> Unit) {
        setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(view: android.widget.SeekBar, value: Int, user: Boolean) {
                if (user) action(value / 1000f)
            }
            override fun onStartTrackingTouch(view: android.widget.SeekBar) = Unit
            override fun onStopTrackingTouch(view: android.widget.SeekBar) = Unit
        })
    }
}
