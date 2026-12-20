package com.mochyy.mochymusic.ui.component

import org.junit.Assert.assertEquals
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
}
