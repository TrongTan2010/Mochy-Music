package com.mochyy.mochymusic.ui.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// the stack on the mini player: how many balls stand, and everything that brings it down
class StackBodiesTest {

    private fun ground() = StackBodies(tallest = 7, seed = 1).apply {
        shelves[0].run {
            left = 24f
            top = Top
            right = 376f
            bottom = Top + 56f
            radius = 28f
            solid = true
        }
    }

    private fun StackBodies.run(seconds: Float) = repeat((seconds * 60).toInt()) { step(1f / 60f) }

    private fun StackBodies.height() = Top - balls.filter { it.bond != null }.minOf { it.y - it.r }

    private fun StackBodies.add() {
        val r = StackBodies.sizeFor(standing)
        val top = balls.filter { it.bond != null }.minOfOrNull { it.y - it.r } ?: Top
        val ball = scoop(200f, top - r - 12f, r)
        run(0.2f)
        release(ball, 0f, 0f)
        run(1f)
    }

    private fun snowman(balls: Int) = ground().apply { repeat(balls) { add() } }

    @Test
    fun sevenStandAndStayUnderAHundredDp() {
        val snow = snowman(7)
        assertEquals(7, snow.standing)
        snow.run(10f)
        assertEquals(7, snow.standing)
        assertTrue("it's ${snow.height()} dp tall", snow.height() < 100f)
    }

    @Test
    fun theEighthBringsItDown() {
        val snow = snowman(7)
        var fell = false
        snow.onFell = { fell = true }
        snow.add()
        snow.run(5f)
        assertTrue(fell)
        assertTrue(snow.standing < 3)
    }

    @Test
    fun aThrownBallKnocksItOver() {
        val snow = snowman(3)
        var fell = false
        snow.onFell = { fell = true }
        val ball = snow.scoop(60f, Top - snow.height() / 2f, 6.5f)
        snow.release(ball, 1_500f, -60f)
        snow.run(1.5f)
        assertTrue(fell)
        assertTrue(snow.standing < 3)
    }

    @Test
    fun openingThePlayerClearsThePill() {
        val snow = snowman(5)
        snow.burst(620f)
        snow.shelves[0].solid = false
        snow.run(4f)
        assertEquals(0, snow.standing)
        assertTrue(snow.balls.isEmpty())
    }

    @Test
    fun scoopedSnowIsGoneAndFallsBackIn() {
        val pile = Pile(width = 160f, deepest = 9f, seed = 3, corner = 14f).apply { settle(1f) }
        val full = pile.fullness
        assertTrue(pile.scoop(0.5f, 10f, 0.9f) > 0f)
        val scooped = pile.fullness
        assertTrue(scooped < full)
        repeat(300) { pile.land((it % 40) / 40f, 0.6f) }
        assertTrue(pile.fullness > scooped)
    }

    @Test
    fun twoBallsStackIntoSnowmanOnNavBarWhenMiniPlayerDismissed() {
        val snow = StackBodies(tallest = 5, seed = 2).apply {
            shelves[0].solid = false
            shelves[1].run {
                left = 20f
                top = Top + 72f
                right = 380f
                bottom = Top + 136f
                radius = 32f
                solid = true
            }
        }
        repeat(2) {
            val r = StackBodies.sizeFor(snow.standing)
            val topY = snow.balls.filter { it.bond != null }.minOfOrNull { it.y - it.r } ?: (Top + 72f)
            val ball = snow.scoop(200f, topY - r - 10f, r)
            snow.run(0.2f)
            snow.release(ball, 0f, 0f)
            snow.run(1.2f)
        }
        assertEquals(2, snow.standing)
        assertTrue(snow.balls.all { it.bond != null })
    }

    @Test
    fun scaledSeasonalTwoBallSnowmanStacksOnNavBarWhileMiniPlayerAlsoSolid() {
        val snow = StackBodies(tallest = 5, seed = 4, ballScale = 1.45f).apply {
            shelves[0].run {
                left = 80f
                top = Top
                right = 240f
                bottom = Top + 64f
                radius = 30f
                solid = true
            }
            shelves[1].run {
                left = 12f
                top = Top + 74f
                right = 388f
                bottom = Top + 138f
                radius = 32f
                solid = true
            }
        }
        repeat(2) {
            val r = snow.maxSizeFor(snow.standing)
            val topY = snow.balls.filter { it.bond != null }.minOfOrNull { it.y - it.r } ?: (Top + 74f)
            val ball = snow.scoop(320f, topY - r - 8f, r)
            snow.run(0.2f)
            snow.release(ball, 0f, 0f)
            snow.run(1.2f)
        }
        assertEquals(2, snow.standing)
        assertEquals(1, snow.balls.first { it.place == 0 }.bond?.shelfIndex)
    }

    @Test
    fun fastWallThrowShattersSnowballIntoPowder() {
        val snow = ground()
        var puffs = 0
        snow.onPowder = { _, _, _, _, count -> puffs += count }
        val ball = snow.scoop(200f, Top - 40f, 12f)
        snow.release(ball, 1_400f, -120f)
        snow.run(0.6f)
        assertTrue("expected snowball to shatter against screen wall", snow.balls.isEmpty())
        assertTrue("expected burst powder on shatter, got $puffs", puffs >= 16)
    }

    private companion object {
        const val Top = 600f
    }
}
