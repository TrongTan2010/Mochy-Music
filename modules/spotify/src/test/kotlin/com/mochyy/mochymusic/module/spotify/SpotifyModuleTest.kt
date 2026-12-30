package com.mochyy.mochymusic.module.spotify

import com.mochyy.mochymusic.module.AccountState
import com.mochyy.mochymusic.module.HttpRequest
import com.mochyy.mochymusic.module.HttpResponse
import com.mochyy.mochymusic.module.IntegrationCapability
import com.mochyy.mochymusic.module.MochyModule
import com.mochyy.mochymusic.module.ModuleFeature
import com.mochyy.mochymusic.module.ModuleHost
import com.mochyy.mochymusic.module.ModuleStorage
import com.mochyy.mochymusic.module.SourceModule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Base64
import kotlin.io.path.createTempDirectory

class SpotifyModuleTest {

    private class FakeHost(val routes: (HttpRequest) -> HttpResponse) : ModuleHost {
        val requests = java.util.concurrent.CopyOnWriteArrayList<HttpRequest>()
        override val storage = object : ModuleStorage {
            val map = java.util.concurrent.ConcurrentHashMap<String, String>()
            override fun get(key: String) = map[key]
            override fun set(key: String, value: String?) {
                if (value == null) map.remove(key) else map[key] = value
            }
        }
        override fun http(request: HttpRequest): HttpResponse {
            requests += request
            return routes(request)
        }
        override fun log(message: String) = Unit
        override val folder: File = createTempDirectory("spotify").toFile()
    }

    private fun signedInModule(routes: (HttpRequest) -> HttpResponse?): Pair<SpotifyModule, FakeHost> {
        val host = FakeHost { request ->
            routes(request) ?: when {
                request.url == "https://api.spotify.com/v1/me" -> HttpResponse(
                    200,
                    """{"id":"user123","display_name":"Mochy Listener","country":"ID","product":"premium","images":[{"url":"https://i.scdn.co/avatar.jpg","width":300}],"external_urls":{"spotify":"https://open.spotify.com/user/user123"}}""".toByteArray(),
                )
                else -> HttpResponse(404, ByteArray(0))
            }
        }
        val module = SpotifyModule().also { it.attach(host) }
        val tokenPayload = """{"token":"${"A".repeat(40)}","anonymous":false,"clientId":"cid123","clientVersion":"1.2.3"}"""
        assertTrue(module.onSignInHeader("mochy-spotify-token", tokenPayload, "https://open.spotify.com/"))
        return module to host
    }

    @Test
    fun `rejects anonymous tokens and accepts verified user tokens`() = runBlocking {
        val host = FakeHost { HttpResponse(200, """{"id":"user123"}""".toByteArray()) }
        val module = SpotifyModule().also { it.attach(host) }
        assertTrue(ModuleFeature.Integration in module.adds)

        val anon = """{"token":"${"B".repeat(40)}","anonymous":true}"""
        assertFalse(module.onSignInHeader("mochy-spotify-token", anon, "https://open.spotify.com/"))
        assertEquals(AccountState.SignedOut, module.accountState())

        // subsequent Authorization header carrying the same anonymous token stays ignored
        assertFalse(module.onSignInHeader("authorization", "Bearer ${"B".repeat(40)}", "https://api.spotify.com/v1/me"))
        assertEquals(AccountState.SignedOut, module.accountState())

        val real = """{"token":"${"C".repeat(40)}","anonymous":false}"""
        assertTrue(module.onSignInHeader("mochy-spotify-token", real, "https://open.spotify.com/"))
        assertTrue(module.verifyAccount() is AccountState.SignedIn)
    }

    @Test
    fun `verifies account and persists profile fields`() = runBlocking {
        val (module, _) = signedInModule { null }
        val state = module.verifyAccount()
        assertTrue(state is AccountState.SignedIn)
        val profile = module.profile()
        assertNotNull(profile)
        assertEquals("Mochy Listener", profile!!.displayName)
        assertEquals("user123", profile.handle)
        assertEquals("ID", profile.region)
        assertEquals("Premium", profile.planLabel)
        assertEquals("https://open.spotify.com/user/user123", profile.profileUrl)

        module.signOut()
        assertEquals(AccountState.SignedOut, module.accountState())
        assertNull(module.profile())
    }

    @Test
    fun `lists playlists, liked songs and saved albums for import`() = runBlocking {
        val (module, _) = signedInModule { req ->
            when {
                req.url.contains("/v1/me/tracks?limit=1") -> HttpResponse(200, """{"total":42}""".toByteArray())
                req.url.contains("/v1/me/playlists") -> HttpResponse(
                    200,
                    """{"items":[{"id":"pl12345678901234567890","name":"Night Drive","owner":{"id":"user123","display_name":"Mochy"},"tracks":{"total":18},"images":[{"url":"https://i.scdn.co/pl.jpg","width":640}],"external_urls":{"spotify":"https://open.spotify.com/playlist/pl12345678901234567890"}}],"next":null}""".toByteArray(),
                )
                req.url.contains("/v1/playlists/pl12345678901234567890/tracks") -> HttpResponse(
                    200,
                    """{"items":[{"added_at":"2026-01-02T03:04:05Z","track":{"id":"tr1","type":"track","name":"Midnight City","duration_ms":243000,"artists":[{"name":"M83"}],"album":{"name":"Hurry Up"},"external_ids":{"isrc":"FRZ111100123"},"external_urls":{"spotify":"https://open.spotify.com/track/tr1"}}}],"next":null}""".toByteArray(),
                )
                req.url.contains("/v1/me/albums") -> HttpResponse(
                    200,
                    """{"items":[{"added_at":"2026-01-01T00:00:00Z","album":{"id":"alb1","name":"Random Access Memories","release_date":"2013-05-17","total_tracks":13,"artists":[{"name":"Daft Punk"}],"images":[{"url":"https://i.scdn.co/alb.jpg","width":640}],"external_urls":{"spotify":"https://open.spotify.com/album/alb1"}}}],"next":null}""".toByteArray(),
                )
                else -> null
            }
        }
        module.verifyAccount()

        val playlists = module.playlists()
        assertEquals(2, playlists.size)
        assertTrue(playlists[0].isLiked)
        assertEquals(42, playlists[0].trackCount)
        assertEquals("Night Drive", playlists[1].name)
        assertEquals("https://open.spotify.com/playlist/pl12345678901234567890", playlists[1].shareUrl)

        val tracks = module.playlistTracks(playlists[1])
        assertEquals(1, tracks.size)
        assertEquals("Midnight City", tracks[0].title)
        assertEquals("M83", tracks[0].artist)
        assertEquals("FRZ111100123", tracks[0].isrc)
        assertEquals("spotify:track:tr1", tracks[0].sourceId)

        val albums = module.savedAlbums()
        assertEquals(1, albums.size)
        assertEquals("Random Access Memories", albums[0].name)
        assertEquals("2013", albums[0].releaseYear)

        // spotify no longer brings its history in
        assertTrue(module.listeningHistory().isEmpty())
    }

    @Test
    fun `resolveLink falls back across markets and parses base64 initial-state embed`() = runBlocking {
        // 1. Multi-market API fallback: account market ID returns 404, US succeeds
        val (module, host) = signedInModule { req ->
            when {
                req.url.contains("/v1/playlists/37i9dQZF1DXcBWIGoYBM5M?market=ID") -> HttpResponse(404, ByteArray(0))
                req.url.contains("/v1/playlists/37i9dQZF1DXcBWIGoYBM5M?market=US") -> HttpResponse(
                    200,
                    """{"id":"37i9dQZF1DXcBWIGoYBM5M","name":"Today's Top Hits","owner":{"display_name":"Spotify"},"images":[{"url":"https://i.scdn.co/top.jpg","width":640}]}""".toByteArray(),
                )
                req.url.contains("/v1/playlists/37i9dQZF1DXcBWIGoYBM5M/tracks") -> HttpResponse(
                    200,
                    """{"items":[{"track":{"id":"trA","type":"track","name":"Espresso","duration_ms":175000,"artists":[{"name":"Sabrina Carpenter"}],"album":{"name":"Short n' Sweet"},"external_ids":{"isrc":"USUM72403305"}}}],"next":null}""".toByteArray(),
                )
                else -> null
            }
        }
        module.verifyAccount()

        val resolved = module.resolveLink("https://open.spotify.com/intl-id/playlist/37i9dQZF1DXcBWIGoYBM5M")
        assertNotNull(resolved)
        assertEquals("Today's Top Hits", resolved!!.name)
        assertEquals(1, resolved.tracks.size)
        assertEquals("USUM72403305", resolved.tracks[0].isrc)
        assertTrue(host.requests.any { "market=ID" in it.url })
        assertTrue(host.requests.any { "market=US" in it.url })

        // 2. Signed-out embed base64 initial-state fallback
        val embedJson = """{"data":{"entity":{"name":"Indie Chill","subtitle":"Curator","trackList":[{"title":"Dreams","subtitle":"Fleetwood Mac","duration":257000,"uri":"spotify:track:0ofHAoxe9vBkTCp2UQIavz"}]}}}"""
        val b64 = Base64.getEncoder().encodeToString(embedJson.toByteArray())
        val embedHtml = """<html><body><script id="initial-state" type="text/plain">$b64</script></body></html>"""
        val anonHost = FakeHost { req ->
            if ("open.spotify.com/embed/playlist/" in req.url) HttpResponse(200, embedHtml.toByteArray())
            else HttpResponse(404, ByteArray(0))
        }
        val anonMod = SpotifyModule().also { it.attach(anonHost) }
        val fromEmbed = anonMod.resolveLink("https://open.spotify.com/playlist/1234567890123456789012")
        assertNotNull(fromEmbed)
        assertEquals("Indie Chill", fromEmbed!!.name)
        assertEquals(1, fromEmbed.tracks.size)
        assertEquals("Dreams", fromEmbed.tracks[0].title)
        assertEquals("Fleetwood Mac", fromEmbed.tracks[0].artist)

        assertEquals("https://open.spotify.com/playlist/abc", anonMod.shareUrlFor("playlist", "abc"))
        anonMod.trimMemory()
    }

    @Test
    fun `streams widevine audio, imports, searches, copies links, lends canvas and lyrics`() {
        val module: MochyModule = SpotifyModule()
        assertEquals(setOf(ModuleFeature.AudioSource, ModuleFeature.Integration, ModuleFeature.Lyrics), module.adds)
        assertTrue(module is SourceModule)
        val integration = module as SpotifyModule
        val caps = integration.integrationCapabilities
        assertTrue(
            IntegrationCapability.Playback in caps &&
                IntegrationCapability.Playlists in caps &&
                IntegrationCapability.MadeForYou in caps &&
                IntegrationCapability.Search in caps &&
                IntegrationCapability.LinkCopy in caps &&
                IntegrationCapability.Canvas in caps,
        )
        assertFalse(IntegrationCapability.History in caps)
        assertFalse(IntegrationCapability.WriteLibrary in caps || IntegrationCapability.WritePlaylists in caps)
        assertEquals("sources", integration.category)
        assertTrue(integration.choices.any { it.id == SpotifyModule.ChoiceQuality })
    }

    @Test
    fun `matches a song to its spotify link and writes nothing back`() = runBlocking {
        val (module, host) = signedInModule { req ->
            when {
                req.url.contains("/v1/search?") -> HttpResponse(
                    200,
                    """{"tracks":{"items":[{"id":"tr1","name":"Espresso","duration_ms":175000,"artists":[{"id":"ar1","name":"Sabrina Carpenter"}],"album":{"name":"Short n' Sweet"},"external_urls":{"spotify":"https://open.spotify.com/track/tr1"}}]}}""".toByteArray(),
                )
                else -> null
            }
        }
        module.verifyAccount()

        val link = module.matchTrackLink("Espresso", listOf("Sabrina Carpenter"), durationMs = 175_000)
        assertEquals("https://open.spotify.com/track/tr1", link)

        // likes and playlists stay on this phone now
        assertFalse(module.setTrackLiked("tr1", true))
        assertNull(module.createServicePlaylist("Roadtrip", "Vibes"))
        assertTrue(host.requests.none { it.method == "PUT" || it.method == "POST" || it.method == "DELETE" })
    }

    @Test
    fun `searches via pathfinder searchV2 and loads home shelves`() = runBlocking {
        val (module, _) = signedInModule { req ->
            if (!req.url.contains("/pathfinder/v2/query")) return@signedInModule null
            val body = req.body?.decodeToString().orEmpty()
            when {
                "\"operationName\":\"searchTracks\"" in body -> HttpResponse(
                    200,
                    """{"data":{"searchV2":{"tracksV2":{"items":[{"item":{"data":{"__typename":"Track","uri":"spotify:track:t1","name":"Haiyang","artists":{"items":[{"profile":{"name":"Artist A"}}]},"albumOfTrack":{"name":"Ocean","coverArt":{"sources":[{"url":"https://i.scdn.co/t1.jpg","width":640}]}},"duration":{"totalMilliseconds":180000}}}}]}}}}""".toByteArray(),
                )
                "\"operationName\":\"searchArtists\"" in body -> HttpResponse(
                    200,
                    """{"data":{"searchV2":{"artists":{"items":[{"data":{"__typename":"Artist","uri":"spotify:artist:a1","profile":{"name":"Artist A"},"visuals":{"avatarImage":{"sources":[{"url":"https://i.scdn.co/a1.jpg","width":640}]}}}}]}}}}""".toByteArray(),
                )
                "\"operationName\":\"searchAlbums\"" in body -> HttpResponse(
                    200,
                    """{"data":{"searchV2":{"albumsV2":{"items":[{"data":{"__typename":"Album","uri":"spotify:album:al1","name":"Ocean","artists":{"items":[{"profile":{"name":"Artist A"}}]},"date":{"year":2026},"coverArt":{"sources":[{"url":"https://i.scdn.co/al1.jpg","width":640}]}}}]}}}}""".toByteArray(),
                )
                "\"operationName\":\"searchPlaylists\"" in body -> HttpResponse(
                    200,
                    """{"data":{"searchV2":{"playlists":{"items":[{"data":{"__typename":"Playlist","uri":"spotify:playlist:pl1","name":"Ocean Mix","ownerV2":{"data":{"name":"Spotify"}},"images":{"items":[{"sources":[{"url":"https://i.scdn.co/pl1.jpg","width":640}]}]}}}]}}}}""".toByteArray(),
                )
                "\"operationName\":\"home\"" in body -> HttpResponse(
                    200,
                    """{"data":{"home":{"sectionContainer":{"sections":{"items":[{"data":{"__typename":"HomeGenericSectionData","title":{"transformedLabel":"Made For You"}},"sectionItems":{"items":[{"content":{"__typename":"TrackResponseWrapper","data":{"__typename":"Track","uri":"spotify:track:h1","name":"Daily Gem","artists":{"items":[{"profile":{"name":"Singer B"}}]},"albumOfTrack":{"name":"Gems","coverArt":{"sources":[{"url":"https://i.scdn.co/h1.jpg","width":640}]}},"duration":{"totalMilliseconds":200000}}}}]}}]}}}}}""".toByteArray(),
                )
                else -> HttpResponse(404, ByteArray(0))
            }
        }
        val res = module.search("haiyang", limit = 10)
        assertEquals(1, res.tracks.size)
        assertEquals("Haiyang", res.tracks[0].title)
        assertEquals("Artist A", res.tracks[0].artist)
        assertEquals(1, res.artists.size)
        assertEquals("Artist A", res.artists[0].name)
        assertEquals(1, res.albums.size)
        assertEquals("2026", res.albums[0].releaseYear)
        assertEquals(1, res.playlists.size)
        assertEquals("Ocean Mix", res.playlists[0].name)

        val shelves = module.personalizedShelves()
        assertTrue(shelves.any { it.title == "Made For You" && it.tracks.any { t -> t.title == "Daily Gem" } })
    }

    @Test
    fun `refreshes expired token via host mintSpotifyWebToken on 401`() = runBlocking {
        var mintCalls = 0
        val freshToken = "F".repeat(40)
        val staleToken = "S".repeat(40)
        val host = object : ModuleHost {
            val map = HashMap<String, String>()
            override val storage = object : ModuleStorage {
                override fun get(key: String) = map[key]
                override fun set(key: String, value: String?) {
                    if (value == null) map.remove(key) else map[key] = value
                }
            }
            override fun mintSpotifyWebToken(spDc: String): String {
                mintCalls++
                val exp = System.currentTimeMillis() + 3_600_000L
                return """{"accessToken":"$freshToken","isAnonymous":false,"clientId":"newCid","accessTokenExpirationTimestampMs":$exp}"""
            }
            override fun http(request: HttpRequest): HttpResponse {
                val auth = request.headers["Authorization"].orEmpty()
                if (request.url.contains("/pathfinder/v2/query")) {
                    if (auth == "Bearer $staleToken") return HttpResponse(401, ByteArray(0))
                    if (auth == "Bearer $freshToken") {
                        return HttpResponse(
                            200,
                            """{"data":{"searchV2":{"tracksV2":{"items":[{"item":{"data":{"__typename":"Track","uri":"spotify:track:r1","name":"Refreshed","artists":{"items":[{"profile":{"name":"OK"}}]},"duration":{"totalMilliseconds":120000}}}}]}}}}""".toByteArray(),
                        )
                    }
                }
                return HttpResponse(404, ByteArray(0))
            }
            override fun log(message: String) = Unit
            override val folder: File = createTempDirectory("spotify-mint").toFile()
        }
        val module = SpotifyModule().also { it.attach(host) }
        module.onSignInHeader("mochy-spotify-cookie", "spdc_cookie_value_1234567890", "https://open.spotify.com/")
        module.onSignInHeader("mochy-spotify-token", """{"token":"$staleToken","anonymous":false,"clientId":"oldCid"}""", "https://open.spotify.com/")
        val res = module.search("refreshed", limit = 5)
        assertEquals(1, mintCalls)
        assertEquals(1, res.tracks.size)
        assertEquals("Refreshed", res.tracks[0].title)
    }

    @Test
    fun `prefers searchDesktop single call and clamps REST fallback limit to 10`() = runBlocking {
        val (desktopMod, _) = signedInModule { req ->
            if (!req.url.contains("/pathfinder/v2/query")) return@signedInModule null
            val body = req.body?.decodeToString().orEmpty()
            if ("\"operationName\":\"searchDesktop\"" in body) {
                HttpResponse(
                    200,
                    """{"data":{"searchV2":{"tracksV2":{"items":[{"item":{"data":{"__typename":"Track","uri":"spotify:track:d1","name":"Desktop Hit","artists":{"items":[{"profile":{"name":"Desk Artist"}}]},"duration":{"totalMilliseconds":195000}}}}]},"artists":{"items":[{"data":{"__typename":"Artist","uri":"spotify:artist:da1","profile":{"name":"Desk Artist"}}}]},"albumsV2":{"items":[{"data":{"__typename":"Album","uri":"spotify:album:dal1","name":"Desk Album","artists":{"items":[{"profile":{"name":"Desk Artist"}}]},"date":{"year":2026}}}]},"playlists":{"items":[{"data":{"__typename":"Playlist","uri":"spotify:playlist:dpl1","name":"Desk Mix","ownerV2":{"data":{"name":"Spotify"}}}}]}}}}""".toByteArray(),
                )
            } else {
                HttpResponse(404, ByteArray(0))
            }
        }
        val desktopRes = desktopMod.search("desk", limit = 25)
        assertEquals(1, desktopRes.tracks.size)
        assertEquals("Desktop Hit", desktopRes.tracks[0].title)
        assertEquals(1, desktopRes.artists.size)
        assertEquals(1, desktopRes.albums.size)
        assertEquals(1, desktopRes.playlists.size)

        val seenRestUrls = mutableListOf<String>()
        val (restMod, _) = signedInModule { req ->
            if (req.url.contains("/pathfinder/")) return@signedInModule HttpResponse(404, ByteArray(0))
            if (req.url.contains("/v1/search?")) {
                seenRestUrls += req.url
                return@signedInModule HttpResponse(
                    200,
                    """{"tracks":{"items":[{"id":"rest1","name":"Rest Hit","artists":[{"name":"Rest Artist"}],"duration_ms":180000}]}}""".toByteArray(),
                )
            }
            null
        }
        val restRes = restMod.search("rest", limit = 25)
        assertEquals(1, restRes.tracks.size)
        assertEquals("Rest Hit", restRes.tracks[0].title)
        assertTrue(seenRestUrls.any { "limit=10" in it })
    }

    @Test
    fun `provides topStats with liked fallback and recommendations fallback`() = runBlocking {
        val (module, _) = signedInModule { req ->
            when {
                req.url.contains("/v1/me/top/") -> HttpResponse(403, ByteArray(0))
                req.url.contains("/v1/me/player/recently-played") -> HttpResponse(
                    200,
                    """{"items":[{"track":{"id":"0123456789abcdefghijkl","name":"Night Vibe","artists":[{"id":"ar12345678901234567890","name":"Luna"}],"album":{"name":"Moon"},"duration_ms":200000}}]}""".toByteArray(),
                )
                req.url.contains("/v1/recommendations") -> HttpResponse(404, ByteArray(0))
                req.url.contains("/v1/artists/ar12345678901234567890/top-tracks") -> HttpResponse(
                    200,
                    """{"tracks":[{"id":"recTrack12345678901234","name":"Starlight","artists":[{"name":"Luna"}],"duration_ms":190000}]}""".toByteArray(),
                )
                req.url.contains("/v1/search?") -> HttpResponse(
                    200,
                    """{"tracks":{"items":[{"id":"searchRec1","name":"Lunar Mix","artists":[{"name":"Luna"}],"duration_ms":185000}]}}""".toByteArray(),
                )
                else -> null
            }
        }
        assertTrue(IntegrationCapability.TopStats in module.integrationCapabilities)
        assertTrue(IntegrationCapability.Radio in module.integrationCapabilities)

        val stats = module.topStats("short_term", 10)
        assertEquals(1, stats.topTracks.size)
        assertEquals("Night Vibe", stats.topTracks.first().title)
        assertEquals("Luna", stats.topArtists.first().name)

        val recsByArtistId = module.recommendations(seedArtists = listOf("ar12345678901234567890"), limit = 10)
        assertTrue(recsByArtistId.any { it.title == "Starlight" })

        val recsByArtistName = module.recommendations(seedArtists = listOf("name:Luna"), limit = 10)
        assertTrue(recsByArtistName.any { it.title == "Lunar Mix" })
    }

    @Test
    fun `resolves spotify artist profile with avatar, followers, genres and top tracks`() = runBlocking {
        val artistId = "06HL4z0CvFAxyc27GXpf02"
        val (module, _) = signedInModule { req ->
            when {
                req.url.contains("/v1/artists/$artistId/top-tracks") -> HttpResponse(
                    200,
                    """{"tracks":[{"id":"trTop1","name":"Cruel Summer","duration_ms":178000,"artists":[{"id":"$artistId","name":"Taylor Swift"}],"album":{"name":"Lover","images":[{"url":"https://i.scdn.co/lover.jpg","width":640}]}}]}""".toByteArray(),
                )
                req.url.contains("/v1/artists/$artistId") -> HttpResponse(
                    200,
                    """{"id":"$artistId","name":"Taylor Swift","genres":["pop"],"followers":{"total":125000000},"images":[{"url":"https://i.scdn.co/ts.jpg","width":640}],"external_urls":{"spotify":"https://open.spotify.com/artist/$artistId"}}""".toByteArray(),
                )
                else -> null
            }
        }
        val resolved = module.resolveLink("https://open.spotify.com/artist/$artistId")
        assertNotNull(resolved)
        assertEquals("artist", resolved!!.kind)
        assertEquals("Taylor Swift", resolved.name)
        assertEquals("pop", resolved.ownerName)
        assertEquals("125M followers", resolved.ownerUrl)
        assertEquals("https://i.scdn.co/ts.jpg", resolved.artworkUrl)
        assertEquals(1, resolved.tracks.size)
        assertEquals("Cruel Summer", resolved.tracks.first().title)
        assertEquals(artistId, resolved.tracks.first().artistId)
    }

    @Test
    fun `converts base62 track id to gid and resolves widevine audio stream with license callback`() = runBlocking {
        // Known Spotify base62 -> hex GID vector: 4cOdK2wGLETKBW3PvgPWqT (Never Gonna Give You Up)
        val trackId = "4cOdK2wGLETKBW3PvgPWqT"
        val expectedGid = SpotifyModule.spotifyIdToGid(trackId)
        assertNotNull(expectedGid)
        assertEquals(32, expectedGid!!.length)

        val fakePssh = byteArrayOf(0x00, 0x00, 0x00, 0x10, 0x70, 0x73, 0x73, 0x68)
        val fakePsshB64 = Base64.getEncoder().encodeToString(fakePssh)
        val fakeLicense = byteArrayOf(0x08, 0x01, 0x12, 0x04, 0x55, 0x66, 0x77, 0x88.toByte())

        val seenUrls = mutableListOf<String>()
        var storageV2Calls = 0
        val (module, _) = signedInModule { req ->
            seenUrls += req.url
            when {
                req.url.contains("apresolve.spotify.com") -> HttpResponse(
                    200,
                    """{"spclient":["gue1-spclient.spotify.com:443"]}""".toByteArray(),
                )
                req.url.contains("/metadata/4/track/$expectedGid?market=from_token") -> HttpResponse(
                    200,
                    """{"file":[{"file_id":"f128abc","format":"MP4_128"},{"file_id":"f256xyz","format":"MP4_256"}]}""".toByteArray(),
                )
                req.url.contains("/storage-resolve/v2/files/audio/interactive/11/f256xyz") -> {
                    storageV2Calls++
                    HttpResponse(404, ByteArray(0))
                }
                req.url.contains("/storage-resolve/files/audio/interactive/f256xyz") -> HttpResponse(
                    200,
                    """{"result":"CDN","cdnurl":["https://audio-fa.spotifycdn.com/audio/f256xyz?token=ok"]}""".toByteArray(),
                )
                req.url.contains("seektables.scdn.co/seektable/f256xyz.json") -> HttpResponse(
                    200,
                    """{"pssh":"$fakePsshB64"}""".toByteArray(),
                )
                req.url.contains("/widevine-license/v1/audio/license") && req.method == "POST" -> HttpResponse(
                    200,
                    fakeLicense,
                )
                else -> null
            }
        }

        val res = module.resolve(
            com.mochyy.mochymusic.module.TrackQuery(
                title = "Never Gonna Give You Up",
                artists = listOf("Rick Astley"),
                videoId = "svc:spotify:$trackId",
            ),
            mapOf(SpotifyModule.ChoiceQuality to SpotifyModule.OptionAuto),
        )
        assertTrue(res is com.mochyy.mochymusic.module.ResolveResult.Found)
        val stream = (res as com.mochyy.mochymusic.module.ResolveResult.Found).stream
        assertEquals("https://audio-fa.spotifycdn.com/audio/f256xyz?token=ok", stream.url)
        assertEquals("AAC 256", stream.qualityLabel)
        assertEquals("AAC", stream.codec)
        assertTrue(seenUrls.any { "/metadata/4/track/$expectedGid?market=from_token" in it })
        assertTrue(storageV2Calls >= 1)
        val drm = stream.drm as? com.mochyy.mochymusic.module.StreamDrm.Widevine
        assertNotNull(drm)
        assertEquals(1, drm!!.initData.size)
        assertTrue(fakeLicense.contentEquals(drm.license.acquire(byteArrayOf(1, 2, 3))))
    }

    @Test
    fun `prefers pure cenc mp4 over dual, resolves melody license url, falls back across storage profiles, and wraps raw pssh`() = runBlocking {
        val trackId = "4cOdK2wGLETKBW3PvgPWqT"
        val expectedGid = SpotifyModule.spotifyIdToGid(trackId)!!
        val rawProtoPssh = byteArrayOf(0x08, 0x01, 0x12, 0x04, 0x11, 0x22, 0x33, 0x44)
        val rawPsshB64 = Base64.getEncoder().encodeToString(rawProtoPssh)
        val fakeLicense = byteArrayOf(0x0A, 0x0B, 0x0C, 0x0D)

        var licensePostUrl: String? = null
        var sentAppVersion: String? = null
        val requestedStoragePaths = mutableListOf<String>()

        val (module, _) = signedInModule { req ->
            when {
                req.url.contains("apresolve.spotify.com") -> HttpResponse(
                    200,
                    """{"spclient":["gue4-spclient.spotify.com:443"]}""".toByteArray(),
                )
                req.url.contains("/metadata/4/track/$expectedGid") -> {
                    sentAppVersion = req.headers["spotify-app-version"]
                    HttpResponse(
                        200,
                        """{"file":[{"file_id":"f256dual","format":"MP4_256_DUAL"},{"file_id":"f256cenc","format":"MP4_256"}]}""".toByteArray(),
                    )
                }
                req.url.contains("/storage-resolve/v2/files/audio/interactive/11/f256cenc") -> {
                    requestedStoragePaths += "v2-11"
                    // returns 200 but empty cdnurl: should fall through to /10/
                    HttpResponse(200, """{"result":"STORAGE","cdnurl":[]}""".toByteArray())
                }
                req.url.contains("/storage-resolve/v2/files/audio/interactive/10/f256cenc") -> {
                    requestedStoragePaths += "v2-10"
                    HttpResponse(
                        200,
                        """{"result":"CDN","cdnurl":["https://audio4-fa.spotifycdn.com/audio/f256cenc?token=ok"]}""".toByteArray(),
                    )
                }
                req.url.contains("seektables.scdn.co/seektable/f256cenc.json") -> HttpResponse(
                    200,
                    """{"pssh":"$rawPsshB64"}""".toByteArray(),
                )
                req.url.contains("/melody/v1/license_url") -> HttpResponse(
                    200,
                    """{"uri":"https://gue4-spclient.spotify.com/widevine-license/v1/audio/license?tok=signed123&exp=4102444800"}""".toByteArray(),
                )
                req.url.contains("/widevine-license/v1/audio/license") && req.method == "POST" -> {
                    licensePostUrl = req.url
                    HttpResponse(200, fakeLicense)
                }
                else -> null
            }
        }

        val res = module.resolve(
            com.mochyy.mochymusic.module.TrackQuery(
                title = "Never Gonna Give You Up",
                artists = listOf("Rick Astley"),
                videoId = "spotify:track:$trackId",
            ),
            mapOf(SpotifyModule.ChoiceQuality to SpotifyModule.OptionAuto),
        )
        assertTrue(res is com.mochyy.mochymusic.module.ResolveResult.Found)
        val stream = (res as com.mochyy.mochymusic.module.ResolveResult.Found).stream
        assertEquals("https://audio4-fa.spotifycdn.com/audio/f256cenc?token=ok", stream.url)
        assertEquals(listOf("v2-11", "v2-10"), requestedStoragePaths)
        assertTrue(sentAppVersion != null && sentAppVersion != "896000000")

        val drm = stream.drm as com.mochyy.mochymusic.module.StreamDrm.Widevine
        assertEquals(1, drm.initData.size)
        val psshBox = drm.initData.single()
        assertEquals(32 + rawProtoPssh.size, psshBox.size)
        assertEquals("pssh", String(psshBox.copyOfRange(4, 8), Charsets.US_ASCII))

        assertTrue(fakeLicense.contentEquals(drm.license.acquire(byteArrayOf(9, 8, 7))))
        assertEquals(
            "https://gue4-spclient.spotify.com/widevine-license/v1/audio/license?tok=signed123&exp=4102444800",
            licensePostUrl,
        )
    }

    @Test
    fun `resolves 2026 track-playback file_ids_mp4 manifest for free account with deterministic pssh fallback and cert probe`() = runBlocking {
        val trackId = "4cOdK2wGLETKBW3PvgPWqT"
        val file128 = "0123456789abcdef0123456789abcdef01234567"
        val file256 = "fedcba9876543210fedcba9876543210fedcba98"
        val fakeCert = byteArrayOf(0x30, 0x82.toByte(), 0x01, 0x22)
        val fakeLicense = byteArrayOf(0x77, 0x66, 0x55, 0x44)
        var pickedStorageFormat: String? = null

        val (module, host) = signedInModule { req ->
            when {
                req.url.contains("apresolve.spotify.com") -> HttpResponse(
                    200,
                    """{"spclient":["gue1-spclient.spotify.com:443"]}""".toByteArray(),
                )
                req.url.contains("/track-playback/v1/media/spotify:track:$trackId?manifestFileFormat=file_ids_mp4") -> HttpResponse(
                    200,
                    """{"media":{"spotify:track:$trackId":{"item":{"manifest":{"file_ids_mp4":[{"file_id":"$file256","format":"11"},{"file_id":"$file128","format":"10"}]}}}}}""".toByteArray(),
                )
                req.url.contains("/storage-resolve/v2/files/audio/interactive/10/$file128") -> {
                    pickedStorageFormat = "10"
                    HttpResponse(
                        200,
                        """{"result":"CDN","cdnurl":["https://audio4-fa.spotifycdn.com/audio/$file128?token=freeok"]}""".toByteArray(),
                    )
                }
                req.url.contains("seektables.scdn.co/seektable/$file128.json") -> HttpResponse(404, ByteArray(0))
                req.url.contains("/widevine-license/v1/application-certificate") -> HttpResponse(200, fakeCert)
                req.url.contains("/widevine-license/v1/audio/license") && req.method == "POST" -> HttpResponse(200, fakeLicense)
                else -> null
            }
        }
        host.storage.set("profile_plan", "Free")

        val res = module.resolve(
            com.mochyy.mochymusic.module.TrackQuery(
                title = "Never Gonna Give You Up",
                artists = listOf("Rick Astley"),
                videoId = "svc:spotify:$trackId",
            ),
            mapOf(SpotifyModule.ChoiceQuality to SpotifyModule.OptionAuto),
        )
        assertTrue(res is com.mochyy.mochymusic.module.ResolveResult.Found)
        val stream = (res as com.mochyy.mochymusic.module.ResolveResult.Found).stream
        assertEquals("https://audio4-fa.spotifycdn.com/audio/$file128?token=freeok", stream.url)
        assertEquals("AAC 128", stream.qualityLabel)
        assertEquals("10", pickedStorageFormat)

        val drm = stream.drm as com.mochyy.mochymusic.module.StreamDrm.Widevine
        assertEquals(1, drm.initData.size)
        val pssh = drm.initData.single()
        assertEquals(32 + 57, pssh.size)
        assertEquals("pssh", String(pssh.copyOfRange(4, 8), Charsets.US_ASCII))
        assertTrue(String(pssh, Charsets.ISO_8859_1).contains("spotify"))

        // 2-byte CAQ= service certificate probe routes to application-certificate
        assertTrue(fakeCert.contentEquals(drm.license.acquire(byteArrayOf(0x08, 0x04))))
        // regular Widevine license challenge routes to widevine-license/v1/audio/license
        assertTrue(fakeLicense.contentEquals(drm.license.acquire(byteArrayOf(0x08, 0x01, 0x12, 0x02))))
    }

    @Test
    fun `matchTrackLink falls back to pathfinder searchV2 when REST search rejects web tokens`() = runBlocking {
        val trackId = "4uLU6hMCjMI75M1A2tKUQC"
        val (module, _) = signedInModule { req ->
            when {
                req.url.contains("/v1/search?") -> HttpResponse(403, """{"error":{"status":403,"message":"Forbidden"}}""".toByteArray())
                req.url.contains("/pathfinder/v2/query") -> HttpResponse(
                    200,
                    """{"data":{"searchV2":{"tracksV2":{"items":[{"item":{"data":{"__typename":"Track","uri":"spotify:track:$trackId","name":"Never Gonna Give You Up","artists":{"items":[{"profile":{"name":"Rick Astley"}}]},"albumOfTrack":{"name":"Whenever You Need Somebody","coverArt":{"sources":[{"url":"https://i.scdn.co/t.jpg","width":640}]}},"duration":{"totalMilliseconds":213000}}}}]}}}}""".toByteArray(),
                )
                else -> null
            }
        }
        module.verifyAccount()

        val link = module.matchTrackLink("Never Gonna Give You Up", listOf("Rick Astley"), durationMs = 213_000L)
        assertEquals("https://open.spotify.com/track/$trackId", link)
    }
}
