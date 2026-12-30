package com.mochyy.mochymusic.modules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SourceModulesCatalogDedupTest {

    @Test
    fun `mergeStreamOrder removes stale catalog module id and keeps single youtube slot`() {
        val savedOrder = listOf(
            "nhaccuatui",
            "mochy.innertube",
            "soundcloud",
            "spotify",
            SourceModules.YouTubeId,
            "jiosaavn",
        )

        val cleaned = SourceModules.mergeStreamOrder(
            current = savedOrder,
            installed = listOf("nhaccuatui", "soundcloud", "spotify", "jiosaavn"),
            catalogIds = setOf("mochy.innertube"),
        )

        assertEquals(
            listOf("nhaccuatui", "soundcloud", "spotify", SourceModules.YouTubeId, "jiosaavn"),
            cleaned,
        )
        assertFalse("Catalog backend module must not duplicate youtube slot", "mochy.innertube" in cleaned)
    }

    @Test
    fun `mergeStreamOrder slots new non-catalog audio sources before youtube and skips catalog modules`() {
        val current = listOf("monochrome", SourceModules.YouTubeId)
        val merged = SourceModules.mergeStreamOrder(
            current = current,
            installed = listOf("monochrome", "mochy.innertube", "spotify", "soundcloud"),
            catalogIds = setOf("mochy.innertube"),
        )

        assertEquals(listOf("monochrome", "spotify", "soundcloud", SourceModules.YouTubeId), merged)
    }
}
