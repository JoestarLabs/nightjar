package com.bl4ckswordsman.nightjar.ui.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleHapticsTest {

    @Test
    fun `crossing step boundary emits TitleStretchStep`() {
        val noStep = titleStretchHapticFor(prevWidth = 115f, nextWidth = 118f)
        assertNull(noStep.event)
        assertFalse(noStep.hitLimit)

        // 25 + 15*6 = 115; 114 -> 115 crosses step 5 -> 6
        val crossed = titleStretchHapticFor(prevWidth = 114f, nextWidth = 115f)
        assertEquals(HapticEvent.TitleStretchStep, crossed.event)
        assertFalse(crossed.hitLimit)
    }

    @Test
    fun `hitting min or max emits TitleStretchLimit once and re-arms inside rearmBand`() {
        // Hit max (150f)
        val hitMax = titleStretchHapticFor(prevWidth = 148f, nextWidth = 150f, hitLimit = false)
        assertEquals(HapticEvent.TitleStretchLimit, hitMax.event)
        assertTrue(hitMax.hitLimit)

        // Staying/pushing against max while hitLimit=true emits nothing
        val stillMax = titleStretchHapticFor(prevWidth = 149f, nextWidth = 150f, hitLimit = true)
        assertNull(stillMax.event)
        assertTrue(stillMax.hitLimit)

        // Moving slightly inside (within 8f rearm band) keeps hitLimit=true
        val nearMax = titleStretchHapticFor(prevWidth = 150f, nextWidth = 145f, hitLimit = true)
        assertTrue(nearMax.hitLimit)

        // Moving past rearm band (<= 142f) clears hitLimit
        val rearmed = titleStretchHapticFor(prevWidth = 145f, nextWidth = 141f, hitLimit = true)
        assertFalse(rearmed.hitLimit)

        // Hit min (25f)
        val hitMin = titleStretchHapticFor(prevWidth = 28f, nextWidth = 25f, hitLimit = false)
        assertEquals(HapticEvent.TitleStretchLimit, hitMin.event)
        assertTrue(hitMin.hitLimit)
    }
}
