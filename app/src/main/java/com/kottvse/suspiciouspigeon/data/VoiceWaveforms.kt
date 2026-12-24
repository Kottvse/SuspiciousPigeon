package com.kottvse.suspiciouspigeon.data

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Преобразует замеры MediaRecorder.maxAmplitude в красивую и читаемую дорожку. */
object VoiceWaveforms {
    const val BAR_COUNT = 32

    fun fromAmplitudes(raw: List<Int>, durationMs: Long, seed: Long = durationMs): MutableList<Int> {
        val normalized = raw.map { amplitude ->
            val fraction = (amplitude.coerceIn(0, 32767) / 32767f)
            (6f + sqrt(fraction) * 94f).toInt().coerceIn(6, 100)
        }
        val peak = normalized.maxOrNull() ?: 0
        val low = normalized.minOrNull() ?: 0
        if (normalized.size < 3 || peak < 18 || peak - low < 22) {
            return stylized(durationMs, seed)
        }
        val result = mutableListOf<Int>()
        val style = stylized(durationMs, seed)
        for (index in 0 until BAR_COUNT) {
            val position = index * (normalized.size - 1).toFloat() / (BAR_COUNT - 1)
            val lower = position.toInt()
            val upper = (lower + 1).coerceAtMost(normalized.lastIndex)
            val fraction = position - lower
            val real = normalized[lower] * (1f - fraction) + normalized[upper] * fraction
            // Сохраняем реальные громкие пики, но добавляем рисунок, чтобы дорожка
            // оставалась выразительной даже у тихого микрофона.
            val value = real * 0.62f + style[index] * 0.58f
            result.add(value.toInt().coerceIn(14, 100))
        }
        return result
    }

    /** Резервный рисунок для очень короткой записи или микрофона без входного сигнала. */
    fun stylized(durationMs: Long, seed: Long = durationMs): MutableList<Int> {
        val random = Random(seed xor 0x5EEDBEEF)
        val bars = mutableListOf<Int>()
        val barsInWave = 7
        val phase = random.nextFloat() * PI.toFloat()
        for (index in 0 until BAR_COUNT) {
            val envelope = 0.55f + 0.32f * sin(index * 0.42f + phase).toFloat()
            val rhythm = 0.68f + 0.30f * sin(index * 1.15f + phase * 0.6f).toFloat()
            val jitter = 0.85f + random.nextFloat() * 0.30f
            val local = if (index % barsInWave == 0) 1.04f else 0.92f
            val raw = 18f + 76f * (envelope * rhythm * jitter * local).coerceIn(0.05f, 1f)
            val shaped = 18f + 82f * ((raw - 18f) / 60f).coerceIn(0.05f, 1f).pow(0.8f)
            bars.add(shaped.toInt().coerceIn(16, 100))
        }
        return bars
    }
}
