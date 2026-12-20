package com.mochyy.mochymusic.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ColorOs17ChromePhysicsTest {

    @Test
    fun rubberBandDisplacementIsBoundedOddAndMonotonic() {
        val limit = 52f
        assertEquals(0f, rubberBandDisplacement(0f, limit), 0.0001f)

        val small = rubberBandDisplacement(5f, limit)
        assertTrue(small > 4f && small < 5f)

        val mid = rubberBandDisplacement(40f, limit)
        val huge = rubberBandDisplacement(500f, limit)
        assertTrue(small < mid && mid < huge)
        assertTrue(huge < limit)

        assertEquals(-mid, rubberBandDisplacement(-40f, limit), 0.0001f)
        assertEquals(0f, rubberBandDisplacement(20f, 0f), 0.0001f)
    }

    @Test
    fun elasticStretchScalesRespondToHorizontalAndVerticalPull() {
        val (restX, restY) = elasticStretchScales(0f, 0f, 24f, 52f)
        assertEquals(1f, restX, 0.0001f)
        assertEquals(1f, restY, 0.0001f)

        val (horizX, horizY) = elasticStretchScales(20f, 0f, 24f, 52f)
        assertTrue(horizX > 1f)
        assertTrue(horizY < 1f)

        val (vertX, vertY) = elasticStretchScales(0f, 40f, 24f, 52f)
        assertTrue(vertY > 1f)
        assertTrue(vertX < 1f)
    }

    @Test
    fun rubberBandTabPositionFollowsInsideBoundsAndDampsEdges() {
        assertEquals(0f, rubberBandTabPosition(0f, 4), 0.0001f)
        assertEquals(1.4f, rubberBandTabPosition(1.4f, 4), 0.0001f)
        assertEquals(3f, rubberBandTabPosition(3f, 4), 0.0001f)

        val leftOver = rubberBandTabPosition(-1.5f, 4, maxOvershoot = 0.24f)
        assertTrue(leftOver < 0f && abs(leftOver) < 0.24f)

        val rightOver = rubberBandTabPosition(4.8f, 4, maxOvershoot = 0.24f)
        assertTrue(rightOver > 3f && rightOver - 3f < 0.24f)

        assertEquals(0f, rubberBandTabPosition(2f, 1), 0.0001f)
    }

    @Test
    fun chromeScrollCollapseTracksDownScrollThresholdAndResets() {
        val state = ChromeScrollCollapseState().apply {
            enabled = true
            thresholdPx = 100f
        }

        // scrolling down builds squeeze before collapsing
        state.onVerticalDelta(-50f)
        assertFalse(state.collapsed)
        assertEquals(0.5f, state.squeeze, 0.0001f)

        // crossing the threshold collapses the bar into its compact droplet form
        state.onVerticalDelta(-60f)
        assertTrue(state.collapsed)
        assertEquals(1f, state.squeeze, 0.0001f)

        // a small upward flick does not expand yet
        state.onVerticalDelta(30f)
        assertTrue(state.collapsed)

        // scrolling up past 55% of the threshold expands again
        state.onVerticalDelta(30f)
        assertFalse(state.collapsed)

        // expand() always resets both collapsed and squeeze
        state.onVerticalDelta(-120f)
        assertTrue(state.collapsed)
        state.expand()
        assertFalse(state.collapsed)
        assertEquals(0f, state.squeeze, 0.0001f)
    }

    @Test
    fun colorOs17CollapsedLayoutInterpolatesFromMiniPillToSingleRow() {
        val rowWidth = 360f
        val rowHeight = 64f
        val orb = 52f
        val gap = 10f
        val miniTop = -68f
        val miniHeight = 60f

        val open = computeColorOs17CollapsedLayout(
            fold = 0f,
            rowWidth = rowWidth,
            rowHeight = rowHeight,
            orbSize = orb,
            gap = gap,
            miniFromLeft = 0f,
            miniFromRight = 0f,
            miniFromTop = miniTop,
            miniFromHeight = miniHeight,
            hasRightOrb = true,
        )
        assertEquals(0f, open.capsuleLeft, 0.001f)
        assertEquals(rowWidth, open.capsuleWidth, 0.001f)
        assertEquals(miniTop, open.capsuleTop, 0.001f)
        assertEquals(miniHeight, open.capsuleHeight, 0.001f)
        assertEquals(0f, open.rightOrbWidth, 0.001f)
        assertEquals(0f, open.rightOrbAlpha, 0.001f)

        val mid = computeColorOs17CollapsedLayout(
            fold = 0.5f,
            rowWidth = rowWidth,
            rowHeight = rowHeight,
            orbSize = orb,
            gap = gap,
            miniFromLeft = 0f,
            miniFromRight = 0f,
            miniFromTop = miniTop,
            miniFromHeight = miniHeight,
            hasRightOrb = true,
        )
        assertTrue(mid.capsuleLeft > 0f && mid.capsuleLeft < orb + gap)
        assertTrue(mid.capsuleTop > miniTop && mid.capsuleTop < 6f)
        assertTrue(mid.capsuleHeight < miniHeight && mid.capsuleHeight > orb)
        assertTrue(mid.rightOrbWidth > 0f && mid.rightOrbWidth < orb)
        assertTrue(mid.rightOrbAlpha > 0f && mid.rightOrbAlpha < 1f)

        val closedWithOrb = computeColorOs17CollapsedLayout(
            fold = 1f,
            rowWidth = rowWidth,
            rowHeight = rowHeight,
            orbSize = orb,
            gap = gap,
            miniFromLeft = 0f,
            miniFromRight = 0f,
            miniFromTop = miniTop,
            miniFromHeight = miniHeight,
            hasRightOrb = true,
        )
        assertEquals(6f, closedWithOrb.leftOrbTop, 0.001f)
        assertEquals(orb + gap, closedWithOrb.capsuleLeft, 0.001f)
        assertEquals(6f, closedWithOrb.capsuleTop, 0.001f)
        assertEquals(orb, closedWithOrb.capsuleHeight, 0.001f)
        assertEquals(rowWidth - (orb + gap) * 2f, closedWithOrb.capsuleWidth, 0.001f)
        assertEquals(orb, closedWithOrb.rightOrbWidth, 0.001f)
        assertEquals(1f, closedWithOrb.rightOrbScale, 0.001f)
        assertEquals(1f, closedWithOrb.rightOrbAlpha, 0.001f)
        assertEquals(rowWidth - orb, closedWithOrb.rightOrbLeft, 0.001f)

        val closedNoOrb = computeColorOs17CollapsedLayout(
            fold = 1.4f,
            rowWidth = rowWidth,
            rowHeight = rowHeight,
            orbSize = orb,
            gap = gap,
            miniFromLeft = 0f,
            miniFromRight = 0f,
            miniFromTop = miniTop,
            miniFromHeight = miniHeight,
            hasRightOrb = false,
        )
        assertEquals(orb + gap, closedNoOrb.capsuleLeft, 0.001f)
        assertEquals(rowWidth - orb - gap, closedNoOrb.capsuleWidth, 0.001f)
        assertEquals(0f, closedNoOrb.rightOrbWidth, 0.001f)
        assertEquals(0f, closedNoOrb.rightOrbAlpha, 0.001f)

        val negativeSafe = computeColorOs17CollapsedLayout(
            fold = -0.5f,
            rowWidth = rowWidth,
            rowHeight = rowHeight,
            orbSize = orb,
            gap = gap,
            miniFromLeft = 0f,
            miniFromRight = 0f,
            miniFromTop = miniTop,
            miniFromHeight = miniHeight,
            hasRightOrb = true,
        )
        assertEquals(0f, negativeSafe.capsuleLeft, 0.001f)
        assertEquals(miniTop, negativeSafe.capsuleTop, 0.001f)
        assertEquals(0f, negativeSafe.rightOrbWidth, 0.001f)
    }
}
