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

    @Test
    fun colorOs17SideArcStyleRespondsToHorizontalDrag() {
        val rest = computeColorOs17SideArcStyle(dragX = 0f, limitX = 24f)
        assertEquals(0.46f, rest.leftAlpha, 0.0001f)
        assertEquals(0.46f, rest.rightAlpha, 0.0001f)
        assertEquals(0f, rest.leftOffsetRatio, 0.0001f)
        assertEquals(0f, rest.rightOffsetRatio, 0.0001f)

        val zeroLimit = computeColorOs17SideArcStyle(dragX = 18f, limitX = 0f)
        assertEquals(rest, zeroLimit)

        val negativeLimit = computeColorOs17SideArcStyle(dragX = -18f, limitX = -10f)
        assertEquals(rest, negativeLimit)

        val dragRightMid = computeColorOs17SideArcStyle(dragX = 12f, limitX = 24f)
        assertEquals(0.66f, dragRightMid.rightAlpha, 0.0001f)
        assertEquals(0.34f, dragRightMid.leftAlpha, 0.0001f)
        assertEquals(0.5f, dragRightMid.rightOffsetRatio, 0.0001f)
        assertEquals(0f, dragRightMid.leftOffsetRatio, 0.0001f)

        val dragLeftMid = computeColorOs17SideArcStyle(dragX = -12f, limitX = 24f)
        assertEquals(0.66f, dragLeftMid.leftAlpha, 0.0001f)
        assertEquals(0.34f, dragLeftMid.rightAlpha, 0.0001f)
        assertEquals(0.5f, dragLeftMid.leftOffsetRatio, 0.0001f)
        assertEquals(0f, dragLeftMid.rightOffsetRatio, 0.0001f)

        val clampedRight = computeColorOs17SideArcStyle(dragX = 200f, limitX = 24f)
        assertEquals(0.86f, clampedRight.rightAlpha, 0.0001f)
        assertEquals(0.22f, clampedRight.leftAlpha, 0.0001f)
        assertEquals(1f, clampedRight.rightOffsetRatio, 0.0001f)
        assertEquals(0f, clampedRight.leftOffsetRatio, 0.0001f)

        val clampedLeft = computeColorOs17SideArcStyle(dragX = -200f, limitX = 24f)
        assertEquals(0.86f, clampedLeft.leftAlpha, 0.0001f)
        assertEquals(0.22f, clampedLeft.rightAlpha, 0.0001f)
        assertEquals(1f, clampedLeft.leftOffsetRatio, 0.0001f)
        assertEquals(0f, clampedLeft.rightOffsetRatio, 0.0001f)
    }

    @Test
    fun colorOs17RowDimensionsMatchCompactLockscreenProportions() {
        for (screenWidth in listOf(360f, 393f, 412f, 430f)) {
            val dims = computeColorOs17RowDimensions(screenWidth = screenWidth)
            val ratio = dims.capsuleWidth / screenWidth
            assertTrue("screen=$screenWidth ratio=$ratio", ratio in 0.45f..0.52f)
            assertEquals(52f, dims.capsuleHeight, 0.001f)
            assertEquals(52f, dims.orbSize, 0.001f)
            assertEquals(
                dims.capsuleSideInset,
                dims.orbOuterMargin + dims.orbSize + dims.orbToCapsuleGap,
                0.001f,
            )
            assertTrue("screen=$screenWidth gap=${dims.orbToCapsuleGap}", dims.orbToCapsuleGap >= 12f)
        }

        val rowWidth = 369f
        val orb = 52f
        val orbInset = 10f
        val gap = 26f
        val closed = computeColorOs17CollapsedLayout(
            fold = 1f,
            rowWidth = rowWidth,
            rowHeight = 64f,
            orbSize = orb,
            gap = gap,
            miniFromLeft = 88f,
            miniFromRight = 88f,
            miniFromTop = -60f,
            miniFromHeight = 52f,
            hasRightOrb = true,
            orbInset = orbInset,
        )
        assertEquals(orbInset, closed.leftOrbLeft, 0.001f)
        assertEquals(rowWidth - orbInset - orb, closed.rightOrbLeft, 0.001f)
        assertEquals(orbInset + orb + gap, closed.capsuleLeft, 0.001f)
        assertEquals(rowWidth - (orbInset + orb + gap) * 2f, closed.capsuleWidth, 0.001f)
    }

    @Test
    fun dockDragGlowStaysSilentAtRestAndFollowsDraggedTab() {
        val rest = computeDockDragThresholdGlow(rawTabPos = 1f, tabCount = 4, dragGlow = 0f, thresholdPulse = 0f)
        assertEquals(0f, rest.intensity, 0.0001f)
        assertFalse(rest.crossed)

        val midDrag = computeDockDragThresholdGlow(rawTabPos = 2f, tabCount = 4, dragGlow = 1f, thresholdPulse = 0f)
        assertTrue(midDrag.intensity > 0.4f && midDrag.intensity < 0.6f)
        assertEquals(2.5f / 4f, midDrag.focusX, 0.0001f)
        assertFalse(midDrag.crossed)

        val pulsed = computeDockDragThresholdGlow(rawTabPos = 2f, tabCount = 4, dragGlow = 1f, thresholdPulse = 1f)
        assertEquals(1f, pulsed.intensity, 0.0001f)
        assertTrue(pulsed.crossed)
    }

    @Test
    fun dockDragGlowPinsToLeftOrRightEdgePastOvershootThreshold() {
        val leftEdge = computeDockDragThresholdGlow(rawTabPos = -0.30f, tabCount = 4, dragGlow = 1f, thresholdPulse = 0f)
        assertTrue(leftEdge.intensity > 0.6f)
        assertTrue(leftEdge.focusX < 0.05f)
        assertTrue(leftEdge.crossed)

        val rightEdge = computeDockDragThresholdGlow(rawTabPos = 3.35f, tabCount = 4, dragGlow = 1f, thresholdPulse = 0f)
        assertTrue(rightEdge.intensity > 0.6f)
        assertTrue(rightEdge.focusX > 0.95f)
        assertTrue(rightEdge.crossed)

        val empty = computeDockDragThresholdGlow(rawTabPos = 0f, tabCount = 0, dragGlow = 1f, thresholdPulse = 1f)
        assertEquals(0f, empty.intensity, 0.0001f)
    }

    @Test
    fun dockScrollAndOverscrollGlowActivateOnlyPastThresholds() {
        val belowBoth = computeDockScrollThresholdGlow(squeeze = 0.25f, overscrollY = 10f, maxOverscrollPx = 100f)
        assertEquals(0f, belowBoth.intensity, 0.0001f)
        assertFalse(belowBoth.crossed)

        val collapseApproach = computeDockScrollThresholdGlow(squeeze = 0.80f, overscrollY = 0f, maxOverscrollPx = 100f)
        assertTrue(collapseApproach.intensity > 0.3f)
        assertTrue(collapseApproach.focusY < 0.1f)
        assertFalse(collapseApproach.crossed)

        val collapseCrossed = computeDockScrollThresholdGlow(squeeze = 1f, overscrollY = 0f, maxOverscrollPx = 100f)
        assertTrue(collapseCrossed.intensity > 0.8f)
        assertTrue(collapseCrossed.crossed)

        val overscrollDown = computeDockScrollThresholdGlow(squeeze = 0f, overscrollY = 75f, maxOverscrollPx = 100f)
        assertTrue(overscrollDown.intensity > 0.85f)
        assertTrue(overscrollDown.focusY < 0.1f)
        assertTrue(overscrollDown.crossed)

        val overscrollUp = computeDockScrollThresholdGlow(squeeze = 0f, overscrollY = -75f, maxOverscrollPx = 100f)
        assertTrue(overscrollUp.intensity > 0.85f)
        assertTrue(overscrollUp.focusY > 0.9f)
        assertTrue(overscrollUp.crossed)
    }

    @Test
    fun capsuleDragGlowRespondsToDirectionalThresholds() {
        val below = computeCapsuleDragThresholdGlow(
            axis = 1,
            totalDx = 10f,
            totalDy = 0f,
            skipThresholdPx = 48f,
            openThresholdPx = 28f,
            expandThresholdPx = 36f,
        )
        assertEquals(0f, below.intensity, 0.0001f)
        assertFalse(below.crossed)

        val leftCrossed = computeCapsuleDragThresholdGlow(
            axis = 1,
            totalDx = -52f,
            totalDy = 0f,
            skipThresholdPx = 48f,
            openThresholdPx = 28f,
            expandThresholdPx = 36f,
        )
        assertEquals(1f, leftCrossed.intensity, 0.0001f)
        assertTrue(leftCrossed.focusX < 0.05f)
        assertTrue(leftCrossed.crossed)

        val rightApproaching = computeCapsuleDragThresholdGlow(
            axis = 1,
            totalDx = 36f,
            totalDy = 0f,
            skipThresholdPx = 48f,
            openThresholdPx = 28f,
            expandThresholdPx = 36f,
        )
        assertTrue(rightApproaching.intensity > 0.2f && rightApproaching.intensity < 0.7f)
        assertTrue(rightApproaching.focusX > 0.95f)
        assertFalse(rightApproaching.crossed)

        val upCrossed = computeCapsuleDragThresholdGlow(
            axis = 2,
            totalDx = 0f,
            totalDy = -30f,
            skipThresholdPx = 48f,
            openThresholdPx = 28f,
            expandThresholdPx = 36f,
        )
        assertEquals(1f, upCrossed.intensity, 0.0001f)
        assertTrue(upCrossed.focusY < 0.1f)
        assertTrue(upCrossed.crossed)

        val downCrossed = computeCapsuleDragThresholdGlow(
            axis = 2,
            totalDx = 0f,
            totalDy = 40f,
            skipThresholdPx = 48f,
            openThresholdPx = 28f,
            expandThresholdPx = 36f,
        )
        assertEquals(1f, downCrossed.intensity, 0.0001f)
        assertTrue(downCrossed.focusY > 0.9f)
        assertTrue(downCrossed.crossed)
    }

    @Test
    fun builtInTabShiftGlidesContinuouslyWithoutFrameOneTeleport() {
        val fullW = 1000f
        val orbW = 140f
        val pad = 20f
        val tabs = 4
        val slot = (fullW - pad * 2f) / tabs

        for (litIndex in 0 until tabs) {
            val litMiddle = pad + (litIndex + 0.5f) * slot

            // At fold = 0 tabs stay unshifted
            assertEquals(0, computeBuiltInTabShiftPx(0f, fullW, fullW, litIndex, tabs, pad))

            // On the very first collapse frame (fold = 0.05), shift must stay tiny (no +375px jump!)
            val eEarly = 0.05f * 0.05f * (3f - 2f * 0.05f)
            val wEarly = fullW + (orbW - fullW) * eEarly
            val earlyShift = computeBuiltInTabShiftPx(0.05f, wEarly, fullW, litIndex, tabs, pad)
            assertTrue("tab=$litIndex earlyShift=$earlyShift jumped too far", abs(earlyShift) < 20)

            // Throughout the entire morph the active tab stays safely inside [0, currentWidth]
            for (step in 1..19) {
                val f = step / 20f
                val e = f * f * (3f - 2f * f)
                val w = fullW + (orbW - fullW) * e
                val shift = computeBuiltInTabShiftPx(f, w, fullW, litIndex, tabs, pad)
                val placedCenter = litMiddle + shift
                assertTrue("tab=$litIndex fold=$f center=$placedCenter outside [0,$w]", placedCenter in 0f..w)
            }

            // At fold = 1 the active tab lands dead-center inside the orb
            val finalShift = computeBuiltInTabShiftPx(1f, orbW, fullW, litIndex, tabs, pad)
            assertEquals(orbW / 2f, litMiddle + finalShift, 1.0f)
        }
    }
}
