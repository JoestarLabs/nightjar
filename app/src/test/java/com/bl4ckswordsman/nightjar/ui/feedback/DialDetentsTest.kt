package com.bl4ckswordsman.nightjar.ui.feedback

import org.junit.Assert.assertEquals
import org.junit.Test

class DialDetentsTest {

    private val max = 7_200L

    @Test
    fun `no detent when seconds unchanged or within same minute`() {
        assertEquals(DialDetent.None, detentCrossed(300L, 300L, max))
        assertEquals(DialDetent.None, detentCrossed(305L, 345L, max))
        assertEquals(DialDetent.None, detentCrossed(345L, 305L, max))
    }

    @Test
    fun `minute detent when crossing whole minute boundary`() {
        assertEquals(DialDetent.Minute, detentCrossed(299L, 300L, max))
        assertEquals(DialDetent.Minute, detentCrossed(300L, 299L, max))
        assertEquals(DialDetent.Minute, detentCrossed(359L, 360L, max))
    }

    @Test
    fun `no double fire when moving off exact mark`() {
        assertEquals(DialDetent.None, detentCrossed(300L, 301L, max))
        assertEquals(DialDetent.None, detentCrossed(1800L, 1801L, max))
    }

    @Test
    fun `quarter detent takes precedence over minute detent`() {
        assertEquals(DialDetent.Quarter, detentCrossed(1790L, 1800L, max))
        assertEquals(DialDetent.Quarter, detentCrossed(1810L, 1800L, max))
        assertEquals(DialDetent.Quarter, detentCrossed(3590L, 3610L, max))
        assertEquals(DialDetent.Quarter, detentCrossed(5399L, 5400L, max))
    }

    @Test
    fun `12 oclock wrap in both directions returns Quarter`() {
        assertEquals(DialDetent.Quarter, detentCrossed(7180L, 15L, max))
        assertEquals(DialDetent.Quarter, detentCrossed(15L, 7180L, max))
    }

    @Test
    fun `backward drag across quarter boundary emits only one cue at 1800s`() {
        assertEquals(DialDetent.Quarter, detentCrossed(1810L, 1800L, max))
        assertEquals(DialDetent.None, detentCrossed(1800L, 1799L, max))
        // Subsequent minute crossing below 1800 still fires Minute
        assertEquals(DialDetent.Minute, detentCrossed(1800L, 1739L, max))
        assertEquals(DialDetent.Minute, detentCrossed(1740L, 1739L, max))
    }

    @Test
    fun `slider milestones escalate and re-arm properly`() {
        assertEquals(null to 0, sliderHapticFor(0.10f, 0))
        assertEquals(HapticEvent.SliderMilestone to 1, sliderHapticFor(0.25f, 0))
        assertEquals(null to 1, sliderHapticFor(0.40f, 1))
        assertEquals(HapticEvent.SliderMilestone to 2, sliderHapticFor(0.50f, 1))
        assertEquals(HapticEvent.SliderThresholdCrossed to 3, sliderHapticFor(0.85f, 2))
        // Backing below 0.85 re-arms milestone 3
        assertEquals(null to 2, sliderHapticFor(0.80f, 3))
        assertEquals(HapticEvent.SliderThresholdCrossed to 3, sliderHapticFor(0.86f, 2))
        // Dropping below 0.20 resets
        assertEquals(null to 0, sliderHapticFor(0.19f, 2))
    }
}
