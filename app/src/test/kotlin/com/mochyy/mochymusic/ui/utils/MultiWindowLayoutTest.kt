package com.mochyy.mochymusic.ui.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiWindowLayoutTest {

    @Test
    fun fullScreenPortraitKeepsOriginalDimensionsUntouched() {
        val m = computeMultiWindowMetrics(inMultiWindow = false, widthDp = 393f, heightDp = 873f)
        assertFalse(m.inMultiWindow)
        assertFalse(m.hideNavLabels)
        assertFalse(m.useLandscapePlayer)
        assertFalse(m.isWideWindow)
        assertTrue(m.showCapsuleSideArcs)
        assertEquals(64f, m.navBarHeightDp, 0.001f)
        assertEquals(64f, m.miniPlayerHeightDp, 0.001f)
        assertEquals(12f, m.barSideInsetDp, 0.001f)
        assertEquals(0.6f, m.heroHeightFraction, 0.001f)
    }

    @Test
    fun narrowFloatingWindowCompactsChromeAndHidesCrowdedTabLabels() {
        // Typical ColorOS / MIUI compact floating window (~300x500dp)
        val m = computeMultiWindowMetrics(inMultiWindow = true, widthDp = 300f, heightDp = 500f)
        assertTrue(m.inMultiWindow)
        assertTrue(m.isCompactHeight)
        assertTrue(m.isCompactWidth)
        assertTrue(m.hideNavLabels)
        assertFalse(m.showCapsuleSideArcs)
        assertFalse(m.useLandscapePlayer)
        assertTrue(m.navBarHeightDp <= 52f)
        assertTrue(m.miniPlayerHeightDp <= 56f)
        assertTrue(m.compactOrbMaxDp <= 42f)
        assertTrue(m.capsuleOrbGapDp <= 10f)
        assertEquals(8f, m.barSideInsetDp, 0.001f)
        assertTrue(m.heroHeightFraction < 0.5f)
    }

    @Test
    fun verticalHalfSplitScreenAvoidsCrushedLandscapePlayer() {
        // 50/50 top-bottom split screen on a standard portrait phone: wider than tall (390x375dp)
        // but way too narrow for side-by-side FlagshipLandscape
        val m = computeMultiWindowMetrics(inMultiWindow = true, widthDp = 390f, heightDp = 375f)
        assertTrue(m.inMultiWindow)
        assertTrue(m.isCompactHeight)
        assertFalse("50/50 vertical phone split must keep single-column player", m.useLandscapePlayer)
        assertEquals(48f, m.navBarHeightDp, 0.001f)
        assertEquals(52f, m.miniPlayerHeightDp, 0.001f)
    }

    @Test
    fun wideHorizontalSplitScreenAndPhoneLandscapeEnableLandscapePlayer() {
        val wideSplit = computeMultiWindowMetrics(inMultiWindow = true, widthDp = 540f, heightDp = 380f)
        assertTrue(wideSplit.useLandscapePlayer)
        assertFalse(wideSplit.isWideWindow)
        assertTrue(wideSplit.isCompactHeight)

        val phoneLandscape = computeMultiWindowMetrics(inMultiWindow = false, widthDp = 850f, heightDp = 393f)
        assertTrue(phoneLandscape.useLandscapePlayer)
        assertTrue(phoneLandscape.isWideWindow)
    }
}
