package com.mochyy.mochymusic.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QualityAutoUpgradeTest {

    @Test
    fun ordersQualityTiersFromOpusToHiResFlac() {
        assertTrue(QualityAutoUpgrade.isHigherTier("OPUS", "AAC"))
        assertTrue(QualityAutoUpgrade.isHigherTier("AAC", "FLAC", 44_100, 44_100))
        assertTrue(QualityAutoUpgrade.isHigherTier("FLAC", "FLAC", 44_100, 96_000))
        assertTrue(QualityAutoUpgrade.isHigherTier("OPUS", "ALAC", 48_000, 48_000))

        assertFalse(QualityAutoUpgrade.isHigherTier("AAC", "OPUS"))
        assertFalse(QualityAutoUpgrade.isHigherTier("FLAC", "AAC"))
        assertFalse(QualityAutoUpgrade.isHigherTier("FLAC", "FLAC", 96_000, 44_100))
        assertFalse(QualityAutoUpgrade.isHigherTier("FLAC", "FLAC", 44_100, 44_100))
    }

    @Test
    fun allowsAutoUpgradeFromAnyLossyOnlineProvider() {
        assertTrue(QualityAutoUpgrade.canAutoUpgradeFrom("youtube", "OPUS"))
        assertTrue(QualityAutoUpgrade.canAutoUpgradeFrom("soundcloud", "MP3"))
        assertTrue(QualityAutoUpgrade.canAutoUpgradeFrom("soundcloud", "AAC"))
        assertTrue(QualityAutoUpgrade.canAutoUpgradeFrom("jiosaavn", "AAC"))

        assertFalse(QualityAutoUpgrade.canAutoUpgradeFrom("monochrome", "FLAC", 44_100))
        assertFalse(QualityAutoUpgrade.canAutoUpgradeFrom("web.tidal", "ALAC", 48_000))
        assertFalse(QualityAutoUpgrade.canAutoUpgradeFrom(PlayingFrom.Device, "MP3"))
        assertFalse(QualityAutoUpgrade.canAutoUpgradeFrom(PlayingFrom.Downloads, "OPUS"))
        assertFalse(QualityAutoUpgrade.canAutoUpgradeFrom(null, "OPUS"))
    }
}
