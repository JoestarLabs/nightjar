package com.bl4ckswordsman.nightjar.ui.components

import com.bl4ckswordsman.nightjar.ui.effects.EffectsQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DialMotionTest {

    @Test
    fun `resolveStartMotion differentiates normal, commitment, reduced, and minimal`() {
        val normal = resolveStartMotion(commitment = false, quality = EffectsQuality.FULL)
        assertFalse(normal.snap)
        assertEquals(MotionTempo.Default, normal.spatialTempo)
        assertEquals(MotionTempo.Default, normal.effectsTempo)
        assertTrue(normal.allowOvershoot)

        val committed = resolveStartMotion(commitment = true, quality = EffectsQuality.FULL)
        assertFalse(committed.snap)
        assertEquals(MotionTempo.Slow, committed.spatialTempo)
        assertEquals(MotionTempo.Slow, committed.effectsTempo)
        assertTrue(committed.allowOvershoot)

        val reduced = resolveStartMotion(commitment = false, quality = EffectsQuality.REDUCED)
        assertFalse(reduced.snap)
        assertEquals(MotionTempo.Fast, reduced.spatialTempo)
        assertFalse(reduced.allowOvershoot)

        val minimal = resolveStartMotion(commitment = false, quality = EffectsQuality.MINIMAL)
        assertTrue(minimal.snap)
        assertFalse(minimal.allowOvershoot)
    }

    @Test
    fun `resolveExitMotion differentiates stop, emergency unlock, finish, and minimal`() {
        val stop = resolveExitMotion(DialExit.Stop, EffectsQuality.FULL)
        assertFalse(stop.snap)
        assertTrue(stop.sequential)
        assertEquals(MotionTempo.Default, stop.spatialTempo)

        val emergency = resolveExitMotion(DialExit.EmergencyUnlock, EffectsQuality.FULL)
        assertFalse(emergency.snap)
        assertFalse(emergency.sequential)
        assertEquals(MotionTempo.Fast, emergency.spatialTempo)
        assertFalse(emergency.allowOvershoot)

        val finish = resolveExitMotion(DialExit.Finish, EffectsQuality.FULL)
        assertFalse(finish.snap)
        assertTrue(finish.sequential)
        assertTrue(finish.allowOvershoot)
        assertEquals(MotionTempo.Slow, finish.spatialTempo)

        val minimal = resolveExitMotion(DialExit.Stop, EffectsQuality.MINIMAL)
        assertTrue(minimal.snap)
    }

    @Test
    fun `fillSweep interpolates and clamps fraction`() {
        assertEquals(90f, fillSweep(90f, 360f, 0f), 0.001f)
        assertEquals(225f, fillSweep(90f, 360f, 0.5f), 0.001f)
        assertEquals(360f, fillSweep(90f, 360f, 1f), 0.001f)
        assertEquals(90f, fillSweep(90f, 360f, -0.5f), 0.001f)
        assertEquals(360f, fillSweep(90f, 360f, 1.5f), 0.001f)
    }
}
