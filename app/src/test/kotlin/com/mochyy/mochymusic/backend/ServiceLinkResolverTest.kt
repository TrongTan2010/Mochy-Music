package com.mochyy.mochymusic.backend

import com.mochyy.mochymusic.linkresolver.StreamingPlatform
import com.mochyy.mochymusic.models.MediaMetadata
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceLinkResolverTest {

    @After
    fun tearDown() {
        ServiceLinkResolver.trimMemory()
    }

    private fun song(id: String, title: String = "Test Song", artist: String = "Artist", localUri: String? = null) =
        MediaMetadata(
            id = id,
            title = title,
            artists = listOf(MediaMetadata.Artist(id = null, name = artist)),
            duration = 210,
            localUri = localUri,
        )

    @Test
    fun `youtubeFallback accepts real 11-char YouTube IDs and rejects synthetic service or local IDs`() {
        assertEquals(
            "https://music.youtube.com/watch?v=RKvRLLQtDbg",
            ServiceLinkResolver.youtubeFallback(song("RKvRLLQtDbg")),
        )
        assertNull(ServiceLinkResolver.youtubeFallback(song("svc:spotify:4uLU6hMCjMI75M1A2tKUQC")))
        assertNull(ServiceLinkResolver.youtubeFallback(song("svc:soundcloud:55501")))
        assertNull(ServiceLinkResolver.youtubeFallback(song("svc:applemusic:123456789")))
        assertNull(ServiceLinkResolver.youtubeFallback(song("mochytrack:monochrome:abc123")))
        assertNull(ServiceLinkResolver.youtubeFallback(song("LOCAL_99")))
        assertNull(ServiceLinkResolver.youtubeFallback(song("RKvRLLQtDbg", localUri = "content://media/audio/1")))
    }

    @Test
    fun `serviceOriginOf parses direct, cached and seed service song IDs`() {
        val sp = ServiceLinkResolver.serviceOriginOf("svc:spotify:4uLU6hMCjMI75M1A2tKUQC")
        assertEquals(ServiceLinkResolver.SOURCE_SPOTIFY, sp?.serviceId)
        assertEquals("4uLU6hMCjMI75M1A2tKUQC", sp?.rawTrackId)

        val spCached = ServiceLinkResolver.serviceOriginOf("svc:spotify:cached:2:4uLU6hMCjMI75M1A2tKUQC")
        assertEquals(ServiceLinkResolver.SOURCE_SPOTIFY, spCached?.serviceId)
        assertEquals("4uLU6hMCjMI75M1A2tKUQC", spCached?.rawTrackId)

        val sc = ServiceLinkResolver.serviceOriginOf("svc:soundcloud:1948273645")
        assertEquals(ServiceLinkResolver.SOURCE_SOUNDCLOUD, sc?.serviceId)
        assertEquals("1948273645", sc?.rawTrackId)

        val scSeed = ServiceLinkResolver.serviceOriginOf("svc:soundcloud:seed:1948273645")
        assertEquals(ServiceLinkResolver.SOURCE_SOUNDCLOUD, scSeed?.serviceId)
        assertEquals("1948273645", scSeed?.rawTrackId)

        // Hash fallback id (negative or non-22-char) keeps serviceId with null rawTrackId
        val spHash = ServiceLinkResolver.serviceOriginOf("svc:spotify:-129384")
        assertEquals(ServiceLinkResolver.SOURCE_SPOTIFY, spHash?.serviceId)
        assertNull(spHash?.rawTrackId)

        assertNull(ServiceLinkResolver.serviceOriginOf("RKvRLLQtDbg"))
    }

    @Test
    fun `initialSongLink returns direct Spotify URL and remembered SoundCloud permalink, rejecting dead tracks URLs`() {
        val spSong = song("svc:spotify:4uLU6hMCjMI75M1A2tKUQC")
        assertEquals(
            "https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC",
            ServiceLinkResolver.initialSongLink(spSong),
        )
        assertEquals("Spotify", ServiceLinkResolver.nativeProviderDisplayName(spSong))

        val scSong = song("svc:soundcloud:55501")
        // Broken 404 /tracks/<id> URL must be ignored
        ServiceLinkResolver.rememberDirectLink(scSong.id, "https://soundcloud.com/tracks/55501")
        assertNull(ServiceLinkResolver.directLinkOf(scSong.id))
        assertNull(ServiceLinkResolver.initialSongLink(scSong))
        assertEquals("SoundCloud", ServiceLinkResolver.nativeProviderDisplayName(scSong))

        // Valid SoundCloud permalink_url is remembered and returned immediately
        ServiceLinkResolver.rememberDirectLink(scSong.id, "https://soundcloud.com/dj-live/viet-mix-2026")
        assertEquals(
            "https://soundcloud.com/dj-live/viet-mix-2026",
            ServiceLinkResolver.initialSongLink(scSong),
        )
    }

    @Test
    fun `providerDisplayName and platformOf recognize all supported streaming platforms`() {
        assertEquals("Spotify", ServiceLinkResolver.providerDisplayName("https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC"))
        assertEquals(StreamingPlatform.SPOTIFY, ServiceLinkResolver.platformOf("https://open.spotify.com/intl-vi/track/4uLU6hMCjMI75M1A2tKUQC"))

        assertEquals("SoundCloud", ServiceLinkResolver.providerDisplayName("https://soundcloud.com/dj-live/viet-mix-2026"))
        assertEquals(StreamingPlatform.SOUNDCLOUD, ServiceLinkResolver.platformOf("https://on.soundcloud.com/abc123"))

        assertEquals("Apple Music", ServiceLinkResolver.providerDisplayName("https://music.apple.com/us/album/x/1?i=2"))
        assertEquals("YouTube Music", ServiceLinkResolver.providerDisplayName("https://music.youtube.com/watch?v=RKvRLLQtDbg"))
        assertEquals(StreamingPlatform.YOUTUBE_MUSIC, ServiceLinkResolver.platformOf("https://youtu.be/RKvRLLQtDbg"))
        assertEquals("Tidal", ServiceLinkResolver.providerDisplayName("https://listen.tidal.com/track/123"))
        assertEquals("Deezer", ServiceLinkResolver.providerDisplayName("https://www.deezer.com/track/123"))
        assertEquals("Bandcamp", ServiceLinkResolver.providerDisplayName("https://artist.bandcamp.com/track/song"))
        assertEquals("Beatport", ServiceLinkResolver.providerDisplayName("https://www.beatport.com/track/song/123"))
        assertEquals("Amazon Music", ServiceLinkResolver.providerDisplayName("https://music.amazon.com/tracks/B001"))

        assertTrue(ServiceLinkResolver.isBrokenSoundCloudTrackUrl("https://soundcloud.com/tracks/55501"))
        assertFalse(ServiceLinkResolver.isBrokenSoundCloudTrackUrl("https://soundcloud.com/artist/track-name"))
        assertFalse(ServiceLinkResolver.isUsableShareUrl("https://soundcloud.com/tracks/55501"))
        assertTrue(ServiceLinkResolver.isUsableShareUrl("https://soundcloud.com/artist/track-name"))
    }
}
