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
}
