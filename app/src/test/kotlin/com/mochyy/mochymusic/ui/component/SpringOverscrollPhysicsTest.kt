package com.mochyy.mochymusic.ui.component

import com.mochyy.mochymusic.constants.BounceIntensity
import com.mochyy.mochymusic.ui.utils.AppMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SpringOverscrollPhysicsTest {

    @Test
    fun iOsRubberBandIsBoundedOddAndMonotonic() {
        val max = 120f
        assertEquals(0f, iOsRubberBand(0f, max), 0.0001f)

        val small = iOsRubberBand(20f, max)
        val medium = iOsRubberBand(120f, max)
        val huge = iOsRubberBand(5000f, max)

        assertTrue("Small pull should follow initial slope ~0.55", small > 9f && small < 11.5f)
        assertTrue("Monotonic growth", small < medium && medium < huge)
        assertTrue("Always asymptotically below maxOffset", huge < max)
        assertEquals("Odd symmetry", -medium, iOsRubberBand(-120f, max), 0.0001f)
        assertEquals("Zero max returns 0", 0f, iOsRubberBand(80f, 0f), 0.0001f)
    }

    @Test
    fun inverseRubberBandRoundTripsAccurately() {
        val max = 100f
        val samples = listOf(-400f, -120f, -15f, 0f, 15f, 120f, 400f)
        for (raw in samples) {
            val visual = iOsRubberBand(raw, max)
            val recovered = inverseIOsRubberBand(visual, max)
            assertEquals("Round-trip for raw=$raw", raw, recovered, 0.01f)
        }
    }

    @Test
    fun consumeOverscrollReturnUnwindsTensionBeforePassingRemainder() {
        // pulling back partially from positive overscroll consumes full delta
        val (c1, r1) = consumeOverscrollReturn(rawPull = 120f, delta = -40f)
        assertEquals(-40f, c1, 0.001f)
        assertEquals(80f, r1, 0.001f)

        // pulling back past zero consumes only the stored tension, leaving remainder for normal scroll
        val (c2, r2) = consumeOverscrollReturn(rawPull = 120f, delta = -150f)
        assertEquals(-120f, c2, 0.001f)
        assertEquals(0f, r2, 0.001f)

        // negative overscroll unwinding with positive delta
        val (c3, r3) = consumeOverscrollReturn(rawPull = -90f, delta = 110f)
        assertEquals(90f, c3, 0.001f)
        assertEquals(0f, r3, 0.001f)

        // same-direction drag does not release tension
        val (c4, r4) = consumeOverscrollReturn(rawPull = 120f, delta = 30f)
        assertEquals(0f, c4, 0.001f)
        assertEquals(120f, r4, 0.001f)

        // zero pull passes through untouched
        val (c5, r5) = consumeOverscrollReturn(rawPull = 0f, delta = -25f)
        assertEquals(0f, c5, 0.001f)
        assertEquals(0f, r5, 0.001f)
    }

    @Test
    fun flingImpulseScalesByIntensityAndCapsExtremeFlicks() {
        val density = 3f
        assertEquals(0f, computeFlingImpulseVelocity(3000f, 0f, BounceIntensity.OFF), 0.001f)
        assertEquals(0f, computeFlingImpulseVelocity(80f, 88f * density, BounceIntensity.MEDIUM), 0.001f)

        val light = computeFlingImpulseVelocity(2500f, BounceIntensity.LIGHT.overscrollMaxDp * density, BounceIntensity.LIGHT)
        val medium = computeFlingImpulseVelocity(2500f, BounceIntensity.MEDIUM.overscrollMaxDp * density, BounceIntensity.MEDIUM)
        val strong = computeFlingImpulseVelocity(2500f, BounceIntensity.STRONG.overscrollMaxDp * density, BounceIntensity.STRONG)

        assertTrue("Intensities should increase monotonically: $light < $medium < $strong", light > 0f && light < medium && medium < strong)

        val negMedium = computeFlingImpulseVelocity(-2500f, BounceIntensity.MEDIUM.overscrollMaxDp * density, BounceIntensity.MEDIUM)
        assertEquals(-medium, negMedium, 0.01f)

        val extreme = computeFlingImpulseVelocity(60_000f, BounceIntensity.MEDIUM.overscrollMaxDp * density, BounceIntensity.MEDIUM)
        assertTrue("Extreme flick must stay smoothly capped below runaway speed", abs(extreme) < 8_000f)
    }

    @Test
    fun adaptiveAndEffectivePressScalesObeySizeAndBounceIntensity() {
        assertEquals(1f, AppMotion.effectivePressScale(0.88f, BounceIntensity.OFF), 0.0001f)
        assertEquals(1f, AppMotion.adaptivePressScale(48f, 48f, BounceIntensity.OFF), 0.0001f)

        val btnLight = AppMotion.adaptivePressScale(48f, 48f, BounceIntensity.LIGHT)
        val btnMed = AppMotion.adaptivePressScale(48f, 48f, BounceIntensity.MEDIUM)
        val btnStrong = AppMotion.adaptivePressScale(48f, 48f, BounceIntensity.STRONG)
        assertTrue("Stronger bounce squishes deeper on buttons", btnStrong < btnMed && btnMed < btnLight && btnLight < 1f)

        val cardMed = AppMotion.adaptivePressScale(137f, 180f, BounceIntensity.MEDIUM)
        val rowMed = AppMotion.adaptivePressScale(360f, 64f, BounceIntensity.MEDIUM)
        assertTrue("Small button squishes more than card, card more than wide row", btnMed < cardMed && cardMed < rowMed && rowMed < 1f)

        // Full-screen backdrops must never squish
        assertEquals(1f, AppMotion.adaptivePressScale(400f, 700f, BounceIntensity.STRONG), 0.0001f)
    }

    @Test
    fun chromeOverscrollFollowsWithParallaxAndOwnerIsolation() {
        val off = computeChromeOverscrollTransform(60f, 100f, 0.16f, BounceIntensity.OFF)
        assertEquals(0f, off.translationY, 0.0001f)
        assertEquals(1f, off.scaleX, 0.0001f)
        assertEquals(1f, off.scaleY, 0.0001f)

        val dock = computeChromeOverscrollTransform(80f, 120f, 0.16f, BounceIntensity.MEDIUM)
        val mini = computeChromeOverscrollTransform(80f, 120f, 0.24f, BounceIntensity.MEDIUM)
        assertTrue("Mini player floats with higher parallax than dock", mini.translationY > dock.translationY && dock.translationY > 0f)
        assertTrue("Vertical pull produces elastic vertical stretch and slight horizontal squeeze", dock.scaleY > 1f && dock.scaleX < 1f)

        val ownerA = Any()
        val ownerB = Any()
        ChromeOverscrollBridge.updateVertical(ownerA, 42f, 120f)
        assertEquals(42f, ChromeOverscrollBridge.verticalOffsetPx, 0.001f)

        // detaching an unrelated list must not clear ownerA's active overscroll
        ChromeOverscrollBridge.clearIfOwner(ownerB)
        assertEquals(42f, ChromeOverscrollBridge.verticalOffsetPx, 0.001f)

        // clearing ownerA resets cleanly to 0
        ChromeOverscrollBridge.clearIfOwner(ownerA)
        assertEquals(0f, ChromeOverscrollBridge.verticalOffsetPx, 0.001f)
    }

    @Test
    fun dedicatedQuickServiceCategoryDetectsSpotifyAndSoundCloudLeaks() {
        val spotifyPlaylist = com.mochyy.mochymusic.viewmodels.HomeCategory(
            id = "svc_spotify_pl_daily_mix_1",
            kind = com.mochyy.mochymusic.viewmodels.HomeCategory.Kind.ServiceShelf,
            title = "Daily Mix 1",
            items = emptyList(),
            label = "Spotify",
        )
        val soundcloudPlaylist = com.mochyy.mochymusic.viewmodels.HomeCategory(
            id = "svc_soundcloud_pl_likes",
            kind = com.mochyy.mochymusic.viewmodels.HomeCategory.Kind.ServiceShelf,
            title = "SoundCloud Likes",
            items = emptyList(),
            label = "SoundCloud",
        )
        val ytGenre = com.mochyy.mochymusic.viewmodels.HomeCategory(
            id = "yt_genre_lofi",
            kind = com.mochyy.mochymusic.viewmodels.HomeCategory.Kind.YourGenre,
            title = "Lofi Chill",
            items = emptyList(),
            label = "Because you listen to",
        )
        val appleShelf = com.mochyy.mochymusic.viewmodels.HomeCategory(
            id = "svc_applemusic_pl_replay",
            kind = com.mochyy.mochymusic.viewmodels.HomeCategory.Kind.ServiceShelf,
            title = "Apple Replay",
            items = emptyList(),
            label = "Apple Music",
        )
        assertTrue(com.mochyy.mochymusic.viewmodels.isDedicatedQuickServiceCategory(spotifyPlaylist))
        assertTrue(com.mochyy.mochymusic.viewmodels.isDedicatedQuickServiceCategory(soundcloudPlaylist))
        assertTrue(!com.mochyy.mochymusic.viewmodels.isDedicatedQuickServiceCategory(ytGenre))
        assertTrue(!com.mochyy.mochymusic.viewmodels.isDedicatedQuickServiceCategory(appleShelf))
    }
}
