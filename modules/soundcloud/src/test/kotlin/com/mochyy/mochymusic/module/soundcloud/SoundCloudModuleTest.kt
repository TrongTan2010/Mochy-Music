package com.mochyy.mochymusic.module.soundcloud

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundCloudModuleTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun extractsClientIdFromScriptOrQuery() {
        val sampleId = "aBcDeFgHiJkLmNoPqRsTuVwXyZ012345"
        assertEquals(sampleId, SoundCloudModule.extractClientId("""var x = {client_id:"$sampleId"};"""))
        assertEquals(sampleId, SoundCloudModule.extractClientId("https://api-v2.soundcloud.com/me?client_id=$sampleId&x=1"))
        assertNull(SoundCloudModule.extractClientId("client_id=short"))
    }

    @Test
    fun ordersTranscodingsAvoidingAbrAndSnipped() {
        val abr = json.parseToJsonElement(
            """{"url":"https://sc/abr","preset":"abr_sq","snipped":false,"format":{"protocol":"hls","mime_type":"audio/mpegurl"}}"""
        ) as JsonObject
        val hlsAac160 = json.parseToJsonElement(
            """{"url":"https://sc/aac160","preset":"aac_160k","snipped":false,"format":{"protocol":"hls","mime_type":"audio/mp4; codecs=\"mp4a.40.2\""}}"""
        ) as JsonObject
        val progMp3 = json.parseToJsonElement(
            """{"url":"https://sc/mp3","preset":"mp3_1_0","snipped":false,"format":{"protocol":"progressive","mime_type":"audio/mpeg"}}"""
        ) as JsonObject
        val snippedMp3 = json.parseToJsonElement(
            """{"url":"https://sc/snip","preset":"mp3_1_0","snipped":true,"format":{"protocol":"progressive","mime_type":"audio/mpeg"}}"""
        ) as JsonObject

        val autoOrder = SoundCloudModule.orderTranscodings(listOf(abr, hlsAac160, snippedMp3, progMp3), SoundCloudModule.OptionAuto)
        assertEquals("https://sc/mp3", (autoOrder.first()["url"] as JsonPrimitive).contentOrNull)
        assertEquals("https://sc/abr", (autoOrder.last()["url"] as JsonPrimitive).contentOrNull)
        assertEquals(3, autoOrder.size)

        val hlsOrder = SoundCloudModule.orderTranscodings(listOf(abr, progMp3, hlsAac160), SoundCloudModule.OptionHls)
        assertEquals("https://sc/aac160", (hlsOrder.first()["url"] as JsonPrimitive).contentOrNull)
        assertEquals("https://sc/abr", (hlsOrder.last()["url"] as JsonPrimitive).contentOrNull)
    }

    @Test
    fun parsesFullTrackAndUpgradesArtwork() {
        val module = SoundCloudModule()
        val obj = json.parseToJsonElement(
            """
            {
              "kind": "track",
              "id": 123456789,
              "title": "Midnight Drive",
              "duration": 210000,
              "full_duration": 210000,
              "artwork_url": "https://i1.sndcdn.com/artworks-abc-large.jpg",
              "permalink_url": "https://soundcloud.com/artist/midnight-drive",
              "policy": "ALLOW",
              "user": { "username": "DJ Test" },
              "media": {
                "transcodings": [
                  { "url": "https://sc/aac", "snipped": false, "format": { "protocol": "hls", "mime_type": "audio/mp4" } }
                ]
              }
            }
            """.trimIndent()
        ) as JsonObject

        val parsed = module.parseTrack(obj)
        assertNotNull(parsed)
        assertEquals(123456789L, parsed!!.id)
        assertEquals("Midnight Drive", parsed.catalog.title)
        assertEquals("DJ Test", parsed.catalog.artist)
        assertEquals(210000L, parsed.catalog.durationMs)
        assertTrue(parsed.artworkUrl!!.endsWith("-t500x500.jpg"))
        assertFalse(parsed.isPreviewOnly)
    }
}
