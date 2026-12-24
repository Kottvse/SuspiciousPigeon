package com.kottvse.suspiciouspigeon

import com.kottvse.suspiciouspigeon.data.VoiceWaveforms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceWaveformsTest {
    @Test
    fun stylizedWaveformAlwaysHasVisibleVariation() {
        val wave = VoiceWaveforms.stylized(durationMs = 2_500L, seed = 42L)
        assertEquals(VoiceWaveforms.BAR_COUNT, wave.size)
        assertTrue(wave.min() >= 16)
        assertTrue(wave.max() <= 100)
        assertTrue(wave.max() - wave.min() >= 30)
    }

    @Test
    fun silenceFromMicrophoneFallsBackToReadableWaveform() {
        val silence = List(20) { 0 }
        val wave = VoiceWaveforms.fromAmplitudes(silence, durationMs = 1_800L, seed = 7L)
        assertEquals(VoiceWaveforms.BAR_COUNT, wave.size)
        assertTrue(wave.max() - wave.min() >= 30)
    }

    @Test
    fun realLoudnessIsResampledToBarCount() {
        val loudness = (0 until 80).map { index -> if (index % 9 == 0) 28_000 else 3_000 + index * 120 }
        val wave = VoiceWaveforms.fromAmplitudes(loudness, durationMs = 4_000L, seed = 99L)
        assertEquals(VoiceWaveforms.BAR_COUNT, wave.size)
        assertTrue(wave.all { it in 14..100 })
        assertTrue(wave.max() - wave.min() >= 20)
    }
}
