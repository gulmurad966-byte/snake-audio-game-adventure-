package com.snakeaudio.adventure.spatial

import com.snakeaudio.adventure.game.RelativePosition
import com.snakeaudio.adventure.settings.AudioMode
import org.junit.Assert.*
import org.junit.Test

class SpatialMathTest {
    private val sr = 48000
    private fun bin(a: Int, r: Int) = SpatialMath.compute(RelativePosition(a, r), AudioMode.BINAURAL, true, sr)
    private fun pan(a: Int, r: Int) = SpatialMath.compute(RelativePosition(a, r), AudioMode.STEREO_PAN, true, sr)

    @Test fun straightAheadIsCentered() {
        val p = bin(5, 0)
        assertEquals(p.gainL, p.gainR, 1e-4f)
        assertEquals(0f, p.delayL, 0f); assertEquals(0f, p.delayR, 0f)
        assertEquals(0f, p.rearAmount, 0f)
    }

    @Test fun rightSourceIsLouderAndEarlierInRightEar() {
        val p = bin(0, 4)
        assertTrue(p.gainR > p.gainL)
        // Woodworth ITD for a 8.75 cm head at 90 degrees is about 0.66 ms = about 31.5 samples at 48 kHz
        assertTrue("delayL=${p.delayL}", p.delayL in 28f..35f)
        assertEquals(0f, p.delayR, 0f)
    }

    @Test fun leftSourceMirrorsRight() {
        val l = bin(0, -4)
        val r = bin(0, 4)
        assertEquals(r.gainR, l.gainL, 1e-4f)
        assertEquals(r.delayL, l.delayR, 1e-3f)
        assertTrue(l.gainL > l.gainR)
    }

    @Test fun headShadowDarkensTheFarEarAndBrightensTheNearEar() {
        val p = bin(0, 4)
        val near = p.shadowR!!
        val far = p.shadowL!!
        assertTrue(near.highFrequencyGain > 1.5f)
        assertTrue(far.highFrequencyGain < 0.5f)
        // DC gain of both filters must be 1 so low frequencies are not changed
        for (h in listOf(near, far)) assertEquals(1f, (h.b0 + h.b1) / (1f + h.a1), 1e-3f)
    }

    @Test fun rearSourceGetsRearCueAndIsQuieterThanFront() {
        val front = bin(4, 0)
        val rear = bin(-4, 0)
        assertEquals(1f, rear.rearAmount, 1e-4f)
        assertEquals(0f, front.rearAmount, 0f)
        assertTrue(rear.gainL < front.gainL)
    }

    @Test fun stereoPanModeHasNoDelaysShadowsOrRearCue() {
        val p = pan(-4, 3)
        assertEquals(0f, p.delayL, 0f); assertEquals(0f, p.delayR, 0f)
        assertNull(p.shadowL); assertNull(p.shadowR)
        assertEquals(0f, p.rearAmount, 0f)
        val front = pan(4, 3)
        assertEquals(front.gainL, p.gainL, 1e-4f) // front/back indistinguishable by design
        assertEquals(front.gainR, p.gainR, 1e-4f)
    }

    @Test fun spatialOffMeansCenteredForEverything() {
        val p = SpatialMath.compute(RelativePosition(0, 9), AudioMode.BINAURAL, false, sr)
        assertEquals(SpatialMath.CENTER_GAIN, p.gainL, 1e-4f)
        assertEquals(SpatialMath.CENTER_GAIN, p.gainR, 1e-4f)
    }

    @Test fun nearerIsLouder() {
        assertTrue(bin(2, 0).gainL > bin(10, 0).gainL)
    }

    @Test fun sameCellIsCentered() {
        assertEquals(SpatialMath.CENTER_GAIN, bin(0, 0).gainL, 1e-4f)
    }
    @Test fun farSoundsAreDullerThanNearOnes() {
        assertEquals(0f, bin(1, 0).dullness, 1e-6f)
        assertEquals(0.4f, bin(7, 0).dullness, 1e-4f)
        assertEquals(0.8f, bin(13, 0).dullness, 1e-4f)
        assertEquals(0.8f, bin(40, 0).dullness, 1e-4f)
        assertTrue(bin(5, 0).dullness < bin(10, 0).dullness)
        assertTrue("stereo mode also gets distance dullness", pan(10, 0).dullness > 0f)
    }
    @Test fun hrtfSendUsesOnlyTheGameDistanceModel() {
        val near = SpatialMath.hrtfSend(RelativePosition(1, 0))
        assertEquals(1f / 1.12f, near.gain, 1e-4f)
        assertEquals(1f, near.lowpassHf, 1e-6f)
        val far = SpatialMath.hrtfSend(RelativePosition(13, 0))
        assertEquals(0.2f, far.lowpassHf, 1e-4f)
        assertTrue(far.gain < near.gain)
        assertTrue("distance 40 is clamped, never silent", SpatialMath.hrtfSend(RelativePosition(40, 0)).gain >= 0.2f)
        assertEquals(1f, SpatialMath.hrtfSend(RelativePosition(0, 0)).gain, 1e-6f)
    }
}
