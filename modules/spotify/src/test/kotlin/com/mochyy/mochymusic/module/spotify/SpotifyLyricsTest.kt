package com.mochyy.mochymusic.module.spotify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpotifyLyricsTest {

    @Test
    fun parsesLineSyncedColorLyricsToLrc() {
        val json = """
            {
              "lyrics": {
                "syncType": "LINE_SYNCED",
                "lines": [
                  { "startTimeMs": "0", "words": "First line" },
                  { "startTimeMs": "12340", "words": "Second line" },
                  { "startTimeMs": "75090", "words": "   " },
                  { "startTimeMs": 125500, "words": "Final line" }
                ]
              }
            }
        """.trimIndent()

        val result = SpotifyModule.parseColorLyrics(json)
        assertEquals("[00:00.00]First line\n[00:12.34]Second line\n[02:05.50]Final line", result)
    }

    @Test
    fun parsesUnsyncedColorLyricsAsPlainText() {
        val json = """
            {
              "lyrics": {
                "syncType": "UNSYNCED",
                "lines": [
                  { "startTimeMs": "0", "words": "Hello world" },
                  { "startTimeMs": "0", "words": "" },
                  { "startTimeMs": "0", "words": "Second verse" }
                ]
              }
            }
        """.trimIndent()

        assertEquals("Hello world\nSecond verse", SpotifyModule.parseColorLyrics(json))
    }

    @Test
    fun returnsNullOnEmptyOrMalformedLyrics() {
        assertNull(SpotifyModule.parseColorLyrics("{}"))
        assertNull(SpotifyModule.parseColorLyrics("not json"))
        assertNull(SpotifyModule.parseColorLyrics("""{"lyrics":{"syncType":"LINE_SYNCED","lines":[{"startTimeMs":"0","words":" "}]}}"""))
    }
}
