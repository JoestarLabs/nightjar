package com.bl4ckswordsman.nightjar.ui.components.aurora

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

class AuroraDynamicsTest {

    @Test
    fun springParallaxSettlesWithBoundedOvershoot() {
        val dynamics = AuroraDynamics()
        var maxX = 0f

        repeat(240) {
            dynamics.step(
                dtSec = 1f / 60f,
                progress = 0.5f,
                rawAx = 9.8f,
                rawAy = 9.8f,
                gravityAngleRad = 0f,
                linAx = 0f,
                linAy = 0f,
            )
            if (dynamics.parallaxX > maxX) maxX = dynamics.parallaxX
        }

        // Underdamped spring overshoots 1.0 slightly, but stays well below 1.25
        assertTrue("Expected subtle overshoot > 1.0, got $maxX", maxX > 1.0f)
        assertTrue("Expected bounded overshoot < 1.25, got $maxX", maxX < 1.25f)
        // After 4 seconds it should settle cleanly to target 1.0
        assertEquals(1.0f, dynamics.parallaxX, 0.01f)
        assertEquals(0.0f, dynamics.parallaxY, 0.01f)
    }

    @Test
    fun dtClampingPreventsInstabilityOnLargeStalls() {
        val dynamics = AuroraDynamics()
        dynamics.step(
            dtSec = 5.0f, // huge frame stall
            progress = 0.5f,
            rawAx = 9.8f,
            rawAy = 9.8f,
            gravityAngleRad = 0.5f,
            linAx = 0f,
            linAy = 0f,
        )

        assertTrue(dynamics.parallaxX.isFinite())
        assertTrue(abs(dynamics.parallaxX) < 1.5f)
        // Clamped to MAX_DT_SEC (0.05s), so time advances by at most ~0.07s
        assertTrue(dynamics.time <= 0.1f)
    }

    @Test
    fun resetClearsAllState() {
        val dynamics = AuroraDynamics()
        repeat(30) {
            dynamics.step(
                dtSec = 1f / 60f,
                progress = 0.8f,
                rawAx = 6f,
                rawAy = 4f,
                gravityAngleRad = 1.2f,
                linAx = 10f,
                linAy = 0f,
            )
        }
        assertTrue(dynamics.time > 0f)
        assertTrue(dynamics.substorm > 0f)

        dynamics.reset()

        assertEquals(0f, dynamics.parallaxX, 0f)
        assertEquals(0f, dynamics.parallaxY, 0f)
        assertEquals(0f, dynamics.lean, 0f)
        assertEquals(0f, dynamics.substorm, 0f)
        assertEquals(0f, dynamics.time, 0f)
    }

    @Test
    fun rayLeanIsWrapSafeAcrossPiBoundaryAndBounded() {
        val dynamics = AuroraDynamics()
        val pi = PI.toFloat()

        // Approach +pi
        repeat(60) {
            dynamics.step(1f / 60f, 0.5f, 0f, -9.8f, pi - 0.05f, 0f, 0f)
        }
        val leanBeforeWrap = dynamics.lean

        // Cross to -pi + 0.05 (continuous rotation)
        dynamics.step(1f / 60f, 0.5f, 0f, -9.8f, -pi + 0.05f, 0f, 0f)
        val leanAfterWrap = dynamics.lean

        assertTrue(
            "Lean jumped across +-pi boundary: before=$leanBeforeWrap after=$leanAfterWrap",
            abs(leanAfterWrap - leanBeforeWrap) < 0.05f
        )
        assertTrue(abs(leanAfterWrap) <= AuroraDynamics.MAX_LEAN_RAD + 1e-5f)
    }

    @Test
    fun substormIgnoresNoiseTriggersAboveThresholdRespectsCooldownAndDecays() {
        val dynamics = AuroraDynamics()

        // Sub-threshold jitter should not trigger substorm
        repeat(20) {
            dynamics.step(1f / 60f, 0.5f, 0f, 9.8f, 0f, linAx = 3.0f, linAy = 2.0f)
        }
        assertEquals(0f, dynamics.substorm, 0f)

        // Strong shake triggers substorm
        dynamics.step(1f / 60f, 0.5f, 0f, 9.8f, 0f, linAx = 12.0f, linAy = 0f)
        val peak = dynamics.substorm
        assertTrue("Expected substorm > 0.5, got $peak", peak > 0.5f)
        assertTrue("Expected substorm <= 1.0, got $peak", peak <= 1.0f)

        // Immediate second shake within 400ms cooldown should NOT boost substorm back up
        dynamics.step(1f / 60f, 0.5f, 0f, 9.8f, 0f, linAx = 20.0f, linAy = 0f)
        assertTrue("Expected decay during cooldown", dynamics.substorm < peak)

        // Decay for 2 seconds with no shake
        repeat(120) {
            dynamics.step(1f / 60f, 0.5f, 0f, 9.8f, 0f, linAx = 0f, linAy = 0f)
        }
        assertTrue("Expected substorm decayed near 0, got ${dynamics.substorm}", dynamics.substorm < 0.02f)
    }

    @Test
    fun intensityAndEdgeYAreMonotonicAndInBounds() {
        var prevIntensity = auroraIntensity(0f, 0f)
        var prevEdge = auroraEdgeY(0f)

        for (i in 1..20) {
            val p = i / 20f
            val intensity = auroraIntensity(p, 0f)
            val edge = auroraEdgeY(p)
            assertTrue("auroraIntensity decreased at p=$p", intensity >= prevIntensity)
            assertTrue("auroraEdgeY decreased at p=$p", edge >= prevEdge)
            assertTrue(edge in 0.15f..0.60f)
            prevIntensity = intensity
            prevEdge = edge
        }

        assertEquals(0.15f, auroraEdgeY(0f), 1e-5f)
        assertEquals(0.60f, auroraEdgeY(1f), 1e-5f)
        assertTrue(auroraIntensity(1f, 1f) > auroraIntensity(1f, 0f))
    }

    @Test
    fun fourStageCurvesProgressMonotonicallyAndRespectStageBoundaries() {
        // Stage 1 (p=0.05): quiet milky horizon arc, zero breakup, zero corona
        assertEquals(0f, auroraColorSat(0.05f), 1e-5f)
        assertEquals(0f, auroraBreakup(0.05f), 1e-5f)
        assertEquals(0f, auroraCorona(0.05f, 0f), 1e-5f)

        // Stage 2-3 (p=0.50): vivid color saturation and active breakup, no corona at rest
        assertEquals(1f, auroraColorSat(0.50f), 1e-5f)
        assertTrue(auroraBreakup(0.50f) > 0.7f)
        assertEquals(0f, auroraCorona(0.50f, 0f), 1e-5f)

        // Stage 4 (p=1.0): full corona held right to lock
        assertEquals(1f, auroraCorona(1.0f, 0f), 1e-5f)
        assertEquals(1f, auroraSkyDepth(1.0f), 1e-5f)
    }

    @Test
    fun windDriftRespondsToTiltVelocityAndResetsCleanly() {
        val dynamics = AuroraDynamics()
        repeat(15) {
            dynamics.step(1f / 60f, 0.5f, rawAx = 9.8f, rawAy = 9.8f, 0f, 0f, 0f)
        }
        assertTrue("Expected positive windDrift when tilting right", dynamics.windDrift > 0.05f)
        assertTrue(abs(dynamics.windDrift) <= AuroraDynamics.MAX_WIND_DRIFT + 1e-5f)

        dynamics.reset()
        assertEquals(0f, dynamics.windDrift, 0f)
    }
}
