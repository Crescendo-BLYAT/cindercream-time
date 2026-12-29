package com.crescendo.cindertime

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DspTest {
    private fun sine(frames: Int, amp: Float) = FloatArray(frames * 2) { (amp * sin(2 * PI * 440 * (it / 2) / RATE)).toFloat() }

    @Test fun valveIsCleanWhenOffAndBoundedWhenDriven() {
        assertEquals(0f, valve(0f, 1f), 1e-6f)
        assertEquals(0.1f, valve(0.1f, 0f), 0.001f)
        for (i in -100..100) assertTrue(abs(valve(i / 25f, 1f)) < 1.5f)
    }

    @Test fun outputNeverClipsPastFullScale() {
        val buf = sine(RATE, 1f)
        Chain().process(buf, RATE, Tone(1f, 1f, 1f, 1f, 1f, 1f, 1f), 1f)
        assertTrue(buf.all { it.isFinite() && abs(it) <= 1f })
    }

    @Test fun volumeZeroAndSleepFadeAreSilent() {
        val buf = sine(4800, 0.5f)
        Chain().process(buf, 4800, Tone(volume = 0f), 1f)
        assertTrue(buf.all { abs(it) < 1e-4f })
        assertEquals(0f, sleepFade(0), 0f)
        assertTrue(sleepFade(20_000) in 0.2f..0.5f && sleepFade(30_000) > sleepFade(20_000))
        assertEquals(1f, sleepShut(0), 0f)
        assertEquals(0f, sleepShut(600_000), 0f)
        assertEquals(5, closingCues(40_000, 0).size)
        assertEquals(1f, sleepFade(600_000), 0f)
    }

    @Test fun levelsFollowTheMusic() {
        val chain = Chain()
        chain.process(sine(RATE, 0.5f), RATE, Tone(), 1f)
        val loud = chain.levels.all
        chain.process(FloatArray(RATE * 2), RATE, Tone(), 1f)
        assertTrue(loud > 0.05f && chain.levels.all < loud / 5)
    }

    @Test fun keySoundsAreShortAndQuiet() {
        for (s in listOf(Fx.key(), Fx.knob(), Fx.tuning(), Fx.off())) assertTrue(s.size <= RATE && s.all { abs(it) < 0.7f } && s.any { abs(it) > 0.02f })
    }
}
