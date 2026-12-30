package com.mochyy.mochymusic.module.soundcloud

import com.mochyy.mochymusic.module.AccountState
import com.mochyy.mochymusic.module.HttpRequest
import com.mochyy.mochymusic.module.HttpResponse
import com.mochyy.mochymusic.module.IntegrationCapability
import com.mochyy.mochymusic.module.ModuleHost
import com.mochyy.mochymusic.module.ModuleStorage
import com.mochyy.mochymusic.module.NO_ACCOUNT_LABEL
import com.mochyy.mochymusic.module.ServiceHeaders
import kotlinx.coroutines.runBlocking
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
import java.io.File
import kotlin.io.path.createTempDirectory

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

    @Test
    fun supportsOptionalSignInProfileLikesPlaylistsAndShelves() = runBlocking {
        val sampleId = "aBcDeFgHiJkLmNoPqRsTuVwXyZ012345"
        val sampleTrack = """
            {
              "kind": "track",
              "id": 999,
              "title": "Cloud Echo",
              "duration": 180000,
              "artwork_url": "https://i1.sndcdn.com/art-large.jpg",
              "permalink_url": "https://soundcloud.com/u/cloud-echo",
              "policy": "ALLOW",
              "user": { "username": "Echo" },
              "media": {
                "transcodings": [
                  { "url": "https://sc/mp3", "snipped": false, "format": { "protocol": "progressive", "mime_type": "audio/mpeg" } }
                ]
              }
            }
        """.trimIndent()
        val host = object : ModuleHost {
            val map = java.util.concurrent.ConcurrentHashMap<String, String>()
            override val storage = object : ModuleStorage {
                override fun get(key: String) = map[key]
                override fun set(key: String, value: String?) {
                    if (value == null) map.remove(key) else map[key] = value
                }
            }
            override fun http(request: HttpRequest): HttpResponse = when {
                request.url == "https://soundcloud.com" -> HttpResponse(200, """var x={client_id:"$sampleId"};""".toByteArray())
                request.url.contains("/me?") && request.headers["Authorization"] == "OAuth sc_token_123456" -> HttpResponse(
                    200,
                    """{"id":77,"username":"TrongTan","permalink":"trongtan","avatar_url":"https://i1.sndcdn.com/av-large.jpg","permalink_url":"https://soundcloud.com/trongtan"}""".toByteArray(),
                )
                request.url.contains("/users/77/track_likes") -> HttpResponse(
                    200,
                    """{"collection":[{"track":$sampleTrack}]}""".toByteArray(),
                )
                request.url.contains("/me/library/all") -> HttpResponse(
                    200,
                    """{"collection":[{"type":"playlist","playlist":{"id":42,"title":"Night Mix","track_count":1,"user":{"username":"TrongTan"},"artwork_url":"https://i1.sndcdn.com/pl-large.jpg"}}]}""".toByteArray(),
                )
                request.url.contains("/playlists/42") -> HttpResponse(
                    200,
                    """{"id":42,"title":"Night Mix","tracks":[$sampleTrack]}""".toByteArray(),
                )
                request.url.contains("/charts?kind=trending&genre=soundcloud%3Agenres%3Aall-music") -> HttpResponse(
                    200,
                    """{"collection":[{"track":$sampleTrack}]}""".toByteArray(),
                )
                request.url.contains("/mixed-selections") -> HttpResponse(200, """{"collection":[]}""".toByteArray())
                request.url.contains("/charts/selections") -> HttpResponse(200, """{"collection":[]}""".toByteArray())
                request.url.contains("/system-playlists/") -> HttpResponse(200, """{"tracks":[$sampleTrack]}""".toByteArray())
                else -> HttpResponse(404, ByteArray(0))
            }
            override fun log(message: String) = Unit
            override val folder: File = createTempDirectory("soundcloud").toFile()
        }

        val module = SoundCloudModule().also { it.attach(host) }
        assertNotNull(module.signIn)
        assertTrue(IntegrationCapability.Playlists in module.integrationCapabilities)
        assertTrue(IntegrationCapability.LikedSongs in module.integrationCapabilities)
        assertEquals(AccountState.SignedIn(NO_ACCOUNT_LABEL), module.accountState())
        assertNull(module.profile())

        assertFalse(module.onSignInHeader("authorization", "OAuth short", "https://api-v2.soundcloud.com/me"))
        assertTrue(module.onSignInHeader(ServiceHeaders.SOUNDCLOUD_TOKEN, "sc_token_123456", "https://soundcloud.com/"))

        val verified = module.verifyAccount()
        assertEquals(AccountState.SignedIn("TrongTan"), verified)
        assertEquals("TrongTan", module.profile()?.displayName)
        assertEquals("trongtan", module.profile()?.handle)

        val playlists = module.playlists()
        assertEquals(2, playlists.size)
        assertTrue(playlists[0].isLiked)
        assertEquals("Night Mix", playlists[1].name)

        assertEquals("Cloud Echo", module.playlistTracks(playlists[0]).first().title)
        assertEquals("Cloud Echo", module.playlistTracks(playlists[1]).first().title)

        val shelves = module.personalizedShelves()
        assertTrue(shelves.any { it.title == "Liked on SoundCloud" })
        assertTrue(shelves.any { it.title == "Your SoundCloud Playlists" })
        assertTrue(shelves.any { it.title == "Trending on SoundCloud" })

        module.signOut()
        assertEquals(AccountState.SignedIn(NO_ACCOUNT_LABEL), module.accountState())
        assertNull(module.profile())
    }

    @Test
    fun `resolves direct svc soundcloud id and remix title fallback without failing artist mismatch`() = runBlocking {
        val sampleId = "c".repeat(32)
        val remixTrack = """{"kind":"track","id":8888,"title":"Nguoi Dung (QKhanh Remix) - Jack","duration":263000,"full_duration":263000,"policy":"ALLOW","user":{"username":"HYO REMIX"},"media":{"transcodings":[{"url":"https://api-v2.soundcloud.com/media/sc:8888/stream/progressive","preset":"mp3_1_0","snipped":false,"format":{"protocol":"progressive","mime_type":"audio/mpeg"}}]}}"""
        val host = object : ModuleHost {
            val map = java.util.concurrent.ConcurrentHashMap<String, String>()
            override val storage = object : ModuleStorage {
                override fun get(key: String) = map[key]
                override fun set(key: String, value: String?) {
                    if (value == null) map.remove(key) else map[key] = value
                }
            }
            override fun http(request: HttpRequest): HttpResponse = when {
                request.url == "https://soundcloud.com" -> HttpResponse(200, """var x={client_id:"$sampleId"};""".toByteArray())
                request.url.contains("/tracks/8888?") -> HttpResponse(200, remixTrack.toByteArray())
                request.url.contains("/search/tracks?") -> HttpResponse(200, """{"collection":[$remixTrack]}""".toByteArray())
                request.url.contains("/media/sc:8888/stream/progressive") -> HttpResponse(200, """{"url":"https://cf-media.sndcdn.com/remix.mp3"}""".toByteArray())
                else -> HttpResponse(404, ByteArray(0))
            }
            override fun log(message: String) = Unit
            override val folder: File = createTempDirectory("soundcloud-direct").toFile()
        }
        val module = SoundCloudModule().also { it.attach(host) }

        val direct = module.resolve(
            com.mochyy.mochymusic.module.TrackQuery(
                title = "Nguoi Dung (QKhanh Remix) - Jack",
                artists = listOf("Jack"),
                videoId = "svc:soundcloud:8888",
            ),
            emptyMap(),
        )
        assertTrue(direct is com.mochyy.mochymusic.module.ResolveResult.Found)

        val remixSearch = module.resolve(
            com.mochyy.mochymusic.module.TrackQuery(
                title = "Nguoi Dung (QKhanh Remix) - Jack",
                artists = listOf("Some Other Label"),
                durationMs = 263_000L,
            ),
            emptyMap(),
        )
        assertTrue(remixSearch is com.mochyy.mochymusic.module.ResolveResult.Found)
    }

    @Test
    fun `builds personalized play history, top stats, and text-seeded recommendations`() = runBlocking {
        val sampleId = "d".repeat(32)
        val t1 = """{"kind":"track","id":101,"title":"Dem Nay (Remix)","duration":210000,"full_duration":210000,"policy":"ALLOW","user":{"id":501,"username":"DJ Viet","avatar_url":"https://i1.sndcdn.com/u1-large.jpg","permalink_url":"https://soundcloud.com/djviet"},"media":{"transcodings":[{"url":"https://sc/101","snipped":false,"format":{"protocol":"progressive","mime_type":"audio/mpeg"}}]}}"""
        val t2 = """{"kind":"track","id":102,"title":"Related Remix","duration":200000,"full_duration":200000,"policy":"ALLOW","user":{"id":502,"username":"DJ Two"},"media":{"transcodings":[{"url":"https://sc/102","snipped":false,"format":{"protocol":"progressive","mime_type":"audio/mpeg"}}]}}"""
        val host = object : ModuleHost {
            val map = java.util.concurrent.ConcurrentHashMap<String, String>()
            override val storage = object : ModuleStorage {
                override fun get(key: String) = map[key]
                override fun set(key: String, value: String?) {
                    if (value == null) map.remove(key) else map[key] = value
                }
            }
            override fun http(request: HttpRequest): HttpResponse = when {
                request.url == "https://soundcloud.com" -> HttpResponse(200, """var x={client_id:"$sampleId"};""".toByteArray())
                request.url.contains("/me?") -> HttpResponse(200, """{"id":501,"username":"DJ Viet"}""".toByteArray())
                request.url.contains("/me/play-history/tracks") -> HttpResponse(200, """{"collection":[{"played_at":1700000000000,"track":$t1}]}""".toByteArray())
                request.url.contains("/users/501/track_likes") -> HttpResponse(200, """{"collection":[{"track":$t1}]}""".toByteArray())
                request.url.contains("/tracks/101/related") -> HttpResponse(200, """{"collection":[$t2]}""".toByteArray())
                request.url.contains("/search/tracks?") -> HttpResponse(200, """{"collection":[$t1,$t2]}""".toByteArray())
                request.url.contains("/users/501/tracks") -> HttpResponse(200, """{"collection":[$t1]}""".toByteArray())
                else -> HttpResponse(404, ByteArray(0))
            }
            override fun log(message: String) = Unit
            override val folder: File = createTempDirectory("soundcloud-personal").toFile()
        }
        val module = SoundCloudModule().also { it.attach(host) }
        assertTrue(IntegrationCapability.TopStats in module.integrationCapabilities)
        assertTrue(IntegrationCapability.History in module.integrationCapabilities)

        // Works anonymously via text/artist seeds (local history personalization)
        val anonRecs = module.recommendations(seedTracks = listOf("query:Dem Nay Remix"), limit = 10)
        assertTrue(anonRecs.any { it.id == "102" })

        val artistRecs = module.recommendations(seedArtists = listOf("name:DJ Viet"), limit = 10)
        assertTrue(artistRecs.isNotEmpty())

        // Works with signed-in OAuth for history and top stats
        assertTrue(module.onSignInHeader(ServiceHeaders.SOUNDCLOUD_TOKEN, "sc_token_personal_123", "https://soundcloud.com/"))
        val hist = module.listeningHistory(limit = 10)
        assertEquals(1, hist.size)
        assertEquals("Dem Nay (Remix)", hist.first().track.title)

        val stats = module.topStats("short_term", 10)
        assertEquals(1, stats.topTracks.size)
        assertEquals("DJ Viet", stats.topArtists.first().name)
        assertEquals("501", stats.topArtists.first().id)
    }

    @Test
    fun `searches soundcloud uploaders and resolves uploader profile with tracks`() = runBlocking {
        val sampleId = "e".repeat(32)
        val uploadTrack = """{"kind":"track","id":701,"title":"Dem Dong Remix","duration":220000,"full_duration":220000,"policy":"ALLOW","user":{"id":9001,"username":"HYO REMIX","avatar_url":"https://i1.sndcdn.com/hyo-large.jpg","permalink_url":"https://soundcloud.com/hyo-remix"},"media":{"transcodings":[{"url":"https://sc/701","snipped":false,"format":{"protocol":"progressive","mime_type":"audio/mpeg"}}]}}"""
        val userJson = """{"kind":"user","id":9001,"username":"HYO REMIX","description":"Nonstop Vinahouse & Remix","followers_count":15200,"track_count":42,"avatar_url":"https://i1.sndcdn.com/hyo-large.jpg","permalink_url":"https://soundcloud.com/hyo-remix","visuals":{"visuals":[{"visual_url":"https://i1.sndcdn.com/hyo-banner.jpg"}]}}"""
        val host = object : ModuleHost {
            val map = java.util.concurrent.ConcurrentHashMap<String, String>()
            override val storage = object : ModuleStorage {
                override fun get(key: String) = map[key]
                override fun set(key: String, value: String?) {
                    if (value == null) map.remove(key) else map[key] = value
                }
            }
            override fun http(request: HttpRequest): HttpResponse = when {
                request.url == "https://soundcloud.com" -> HttpResponse(200, """var x={client_id:"$sampleId"};""".toByteArray())
                request.url.contains("/search/tracks?") -> HttpResponse(200, """{"collection":[$uploadTrack]}""".toByteArray())
                request.url.contains("/search/users?") -> HttpResponse(200, """{"collection":[$userJson]}""".toByteArray())
                request.url.contains("/search/playlists_without_albums?") -> HttpResponse(200, """{"collection":[]}""".toByteArray())
                request.url.contains("/users/9001/toptracks") -> HttpResponse(200, """{"collection":[$uploadTrack]}""".toByteArray())
                request.url.contains("/users/9001/tracks") -> HttpResponse(200, """{"collection":[$uploadTrack]}""".toByteArray())
                request.url.contains("/users/9001?") -> HttpResponse(200, userJson.toByteArray())
                else -> HttpResponse(404, ByteArray(0))
            }
            override fun log(message: String) = Unit
            override val folder: File = createTempDirectory("soundcloud-uploader").toFile()
        }
        val module = SoundCloudModule().also { it.attach(host) }

        val searchRes = module.search("HYO REMIX", limit = 10)
        assertEquals(1, searchRes.artists.size)
        assertEquals("9001", searchRes.artists.first().id)
        assertEquals("HYO REMIX", searchRes.artists.first().name)
        assertEquals("9001", searchRes.tracks.first().artistId)

        val profile = module.resolveLink("https://soundcloud.com/users/9001")
        assertNotNull(profile)
        assertEquals("artist", profile!!.kind)
        assertEquals("HYO REMIX", profile.name)
        assertEquals("Nonstop Vinahouse & Remix", profile.ownerName)
        assertEquals("https://i1.sndcdn.com/hyo-banner.jpg", profile.ownerAvatarUrl)
        assertTrue(profile.ownerUrl!!.contains("15.2K followers"))
        assertEquals(1, profile.tracks.size)
        assertEquals("Dem Dong Remix", profile.tracks.first().title)
    }

    @Test
    fun `preserves soundcloud login on transient 403 or offline and auto-refreshes rotated token on 401`() = runBlocking {
        val sampleId = "f".repeat(32)
        val likedTrack = """{"kind":"track","id":303,"title":"Stay Signed In","duration":180000,"full_duration":180000,"policy":"ALLOW","user":{"id":12,"username":"DJ Keep"},"media":{"transcodings":[{"url":"https://sc/303","snipped":false,"format":{"protocol":"progressive","mime_type":"audio/mpeg"}}]}}"""
        var meStatus = 200
        var activeTokenOnServer = "sc_token_initial_123456"
        var refreshableToken: String? = "sc_token_fresh_987654"
        var clientIdReachable = true

        val host = object : ModuleHost {
            val map = java.util.concurrent.ConcurrentHashMap<String, String>()
            override val storage = object : ModuleStorage {
                override fun get(key: String) = map[key]
                override fun set(key: String, value: String?) {
                    if (value == null) map.remove(key) else map[key] = value
                }
            }
            override fun refreshSoundCloudToken(staleToken: String?): String? =
                refreshableToken?.takeIf { it != staleToken }

            override fun http(request: HttpRequest): HttpResponse = when {
                request.url == "https://soundcloud.com" -> if (clientIdReachable) {
                    HttpResponse(200, """var x={client_id:"$sampleId"};""".toByteArray())
                } else {
                    HttpResponse(599, ByteArray(0))
                }
                request.url.contains("/me?") -> {
                    val auth = request.headers["Authorization"]
                    when {
                        meStatus != 200 -> HttpResponse(meStatus, ByteArray(0))
                        auth == "OAuth $activeTokenOnServer" -> HttpResponse(
                            200,
                            """{"id":77,"username":"TrongTan","permalink":"trongtan","avatar_url":"https://i1.sndcdn.com/u-large.jpg","permalink_url":"https://soundcloud.com/trongtan"}""".toByteArray(),
                        )
                        else -> HttpResponse(401, ByteArray(0))
                    }
                }
                request.url.contains("/users/77/track_likes") -> {
                    val auth = request.headers["Authorization"]
                    if (auth == "OAuth $activeTokenOnServer") {
                        HttpResponse(200, """{"collection":[{"track":$likedTrack}]}""".toByteArray())
                    } else {
                        HttpResponse(401, ByteArray(0))
                    }
                }
                else -> HttpResponse(404, ByteArray(0))
            }
            override fun log(message: String) = Unit
            override val folder: File = createTempDirectory("soundcloud-session").toFile()
        }

        val module = SoundCloudModule().also { it.attach(host) }
        // Ignores api-auth client-credentials headers
        assertFalse(module.onSignInHeader("Authorization", "Bearer client_creds_token_1234", "https://api-auth.soundcloud.com/oauth/token"))
        // Accepts valid user token and verifies profile
        assertTrue(module.onSignInHeader(ServiceHeaders.SOUNDCLOUD_TOKEN, activeTokenOnServer, "https://soundcloud.com/"))
        assertEquals(AccountState.SignedIn("TrongTan"), module.verifyAccount())
        assertEquals("TrongTan", module.profile()?.displayName)

        // 1. Transient Cloudflare 403 must NOT log out or wipe profile
        meStatus = 403
        assertEquals(AccountState.SignedIn("TrongTan"), module.verifyAccount())
        assertNotNull(module.profile())

        // 2. Network outage (599 + unreachable client_id) must NOT log out
        meStatus = 599
        clientIdReachable = false
        assertEquals(AccountState.SignedIn("TrongTan"), module.verifyAccount())
        assertNotNull(module.profile())

        // 3. Server rotates oauth_token -> 401 on /me/likes/tracks silently refreshes via host.refreshSoundCloudToken
        meStatus = 200
        clientIdReachable = true
        activeTokenOnServer = "sc_token_fresh_987654"
        val liked = module.playlistTracks(
            com.mochyy.mochymusic.module.IntegrationPlaylist(
                id = SoundCloudModule.LikedId,
                name = "Liked",
                isLiked = true,
            ),
        )
        assertEquals(1, liked.size)
        assertEquals("Stay Signed In", liked.first().title)
        assertEquals(AccountState.SignedIn("TrongTan"), module.verifyAccount())

        // 4. Genuine unrecoverable 401 (with valid client_id & no refresh token available) marks Expired cleanly
        activeTokenOnServer = "sc_token_completely_different_000"
        refreshableToken = null
        val expiredState = module.verifyAccount()
        assertTrue(expiredState is AccountState.Expired)
    }

    @Test
    fun `avoids retired 404 soundcloud v2 endpoints, parses system playlists, and skips dead abr_sq`() = runBlocking {
        val sampleId = "1".repeat(32)
        val requestedUrls = java.util.Collections.synchronizedList(mutableListOf<String>())
        val modernTrack = """
            {
              "kind": "track",
              "id": 55501,
              "title": "Viet Mix 2026",
              "duration": 215000,
              "full_duration": 215000,
              "artwork_url": "https://i1.sndcdn.com/art-55501-large.jpg",
              "permalink_url": "https://soundcloud.com/dj/viet-mix-2026",
              "track_authorization": "auth_sig_123",
              "policy": "ALLOW",
              "user": { "id": 88, "username": "DJ Live" },
              "media": {
                "transcodings": [
                  { "url": "https://api-v2.soundcloud.com/media/soundcloud:tracks:55501/dead/stream/abr", "preset": "abr_sq", "snipped": false, "format": { "protocol": "hls", "mime_type": "audio/mpegurl" } },
                  { "url": "https://api-v2.soundcloud.com/media/soundcloud:tracks:55501/live/stream/hls", "preset": "aac_160k", "snipped": false, "format": { "protocol": "hls", "mime_type": "audio/mp4; codecs=\"mp4a.40.2\"" } }
                ]
              }
            }
        """.trimIndent()
        val host = object : ModuleHost {
            val map = java.util.concurrent.ConcurrentHashMap<String, String>()
            override val storage = object : ModuleStorage {
                override fun get(key: String) = map[key]
                override fun set(key: String, value: String?) {
                    if (value == null) map.remove(key) else map[key] = value
                }
            }
            override fun http(request: HttpRequest): HttpResponse {
                requestedUrls += request.url
                return when {
                    request.url == "https://soundcloud.com" -> HttpResponse(200, """var x={client_id:"$sampleId"};""".toByteArray())
                    request.url.contains("/me?") -> HttpResponse(200, """{"id":77,"username":"TrongTan"}""".toByteArray())
                    request.url.contains("/me/play-history/tracks") -> HttpResponse(200, """{"collection":[]}""".toByteArray())
                    request.url.contains("/stream?") -> HttpResponse(200, """{"collection":[]}""".toByteArray())
                    request.url.contains("/users/77/track_likes") -> HttpResponse(200, """{"collection":[{"track":$modernTrack}]}""".toByteArray())
                    request.url.contains("/me/library/all") -> HttpResponse(
                        200,
                        """{"collection":[{"type":"system-playlist-like","system_playlist":{"kind":"system-playlist","id":"soundcloud:system-playlists:trending-by-genre:trap","urn":"soundcloud:system-playlists:trending-by-genre:trap","title":"Trap","calculated_artwork_url":"https://i1.sndcdn.com/trap-large.jpg","tracks":[{"id":55501}]}}]}""".toByteArray(),
                    )
                    request.url.contains("/mixed-selections") -> HttpResponse(
                        200,
                        """{"collection":[{"title":"Trending by genre","items":{"collection":[{"kind":"system-playlist","id":"soundcloud:system-playlists:trending-by-genre:trap","urn":"soundcloud:system-playlists:trending-by-genre:trap","title":"Trap","calculated_artwork_url":"https://i1.sndcdn.com/trap-large.jpg","tracks":[{"id":55501}]}]}}]}""".toByteArray(),
                    )
                    request.url.contains("/charts/selections") -> HttpResponse(
                        200,
                        """{"collection":[{"title":"Music Charts US","items":{"collection":[{"kind":"playlist","id":1714689261,"title":"All music genres","tracks":[]}]}}]}""".toByteArray(),
                    )
                    request.url.contains("/charts?kind=trending&genre=soundcloud%3Agenres%3Aall-music") -> HttpResponse(
                        200,
                        """{"collection":[{"track":$modernTrack}]}""".toByteArray(),
                    )
                    request.url.contains("/system-playlists/") -> HttpResponse(
                        200,
                        """{"kind":"system-playlist","id":"soundcloud:system-playlists:trending-by-genre:electronic","title":"Electronic","tracks":[{"id":55501}]}""".toByteArray(),
                    )
                    request.url.contains("/tracks?ids=55501") -> HttpResponse(200, """[$modernTrack]""".toByteArray())
                    request.url.contains("/tracks/55501?") -> HttpResponse(200, modernTrack.toByteArray())
                    request.url.contains("/live/stream/hls") -> HttpResponse(
                        200,
                        """{"url":"https://playback.media-streaming.soundcloud.cloud/hls/55501/playlist.m3u8"}""".toByteArray(),
                    )
                    else -> HttpResponse(404, ByteArray(0))
                }
            }
            override fun log(message: String) = Unit
            override val folder: File = createTempDirectory("soundcloud-no-404").toFile()
        }

        val module = SoundCloudModule().also { it.attach(host) }
        assertTrue(module.onSignInHeader(ServiceHeaders.SOUNDCLOUD_TOKEN, "sc_token_live_123456", "https://soundcloud.com/"))

        val shelves = module.personalizedShelves()
        assertTrue(shelves.any { it.title == "Liked on SoundCloud" })
        assertTrue(shelves.any { it.title == "Your SoundCloud Playlists" && it.playlists.any { p -> p.id == "soundcloud:system-playlists:trending-by-genre:trap" } })
        assertTrue(shelves.any { it.title == "Trending by genre" && it.playlists.any { p -> p.id == "soundcloud:system-playlists:trending-by-genre:trap" } })
        assertTrue(shelves.any { it.title == "Music Charts US" })
        assertTrue(shelves.any { it.title == "Electronic & Remix Trending" && it.tracks.any { t -> t.id == "55501" } })

        // Verify system-playlist tracks resolve cleanly via /system-playlists/{urn} + /tracks?ids=
        val trapPlaylist = shelves.first { it.title == "Trending by genre" }.playlists.first()
        val trapTracks = module.playlistTracks(trapPlaylist)
        assertEquals(1, trapTracks.size)
        assertEquals("Viet Mix 2026", trapTracks.first().title)

        // Verify stream resolution picks working aac_160k on playback.media-streaming.soundcloud.cloud without hitting dead abr_sq
        val resolved = module.resolve(
            com.mochyy.mochymusic.module.TrackQuery(
                title = "Viet Mix 2026",
                artists = listOf("DJ Live"),
                videoId = "svc:soundcloud:55501",
            ),
            emptyMap(),
        )
        assertTrue(resolved is com.mochyy.mochymusic.module.ResolveResult.Found)
        val stream = (resolved as com.mochyy.mochymusic.module.ResolveResult.Found).stream
        assertEquals("https://playback.media-streaming.soundcloud.cloud/hls/55501/playlist.m3u8", stream.url)
        assertEquals("AAC", stream.codec)

        // Assert zero retired/404 endpoints were ever requested
        assertFalse("Must never call retired /me/likes/tracks", requestedUrls.any { "/me/likes/tracks" in it })
        assertFalse("Must never call retired /me/playlists", requestedUrls.any { "/me/playlists" in it })
        assertFalse("Must never call retired /charts?kind=top", requestedUrls.any { "/charts?kind=top" in it })
        assertFalse("Must never call retired genre /charts", requestedUrls.any { "/charts?" in it && "all-music" !in it })
        assertFalse("Must never probe dead abr_sq stream", requestedUrls.any { "/dead/stream/abr" in it })
    }

    @Test
    fun `shareUrlFor returns real cached permalink_url, never 404 tracks url, and resolveLink resolves canonical track id`() = runBlocking {
        val sampleId = "2".repeat(32)
        val trackJson = """
            {
              "kind": "track",
              "id": 88421,
              "title": "Chờ Chút (ZANG Remix)",
              "duration": 251000,
              "full_duration": 251000,
              "artwork_url": "https://i1.sndcdn.com/art-88421-large.jpg",
              "permalink_url": "https://soundcloud.com/zang-music/cho-chut-zang-remix",
              "policy": "ALLOW",
              "user": { "id": 441, "username": "ZANG", "permalink_url": "https://soundcloud.com/zang-music" },
              "media": {
                "transcodings": [
                  { "url": "https://api-v2.soundcloud.com/media/soundcloud:tracks:88421/stream/hls", "preset": "aac_160k", "snipped": false, "format": { "protocol": "hls", "mime_type": "audio/mp4" } }
                ]
              }
            }
        """.trimIndent()
        val host = object : ModuleHost {
            val map = java.util.concurrent.ConcurrentHashMap<String, String>()
            override val storage = object : ModuleStorage {
                override fun get(key: String) = map[key]
                override fun set(key: String, value: String?) {
                    if (value == null) map.remove(key) else map[key] = value
                }
            }
            override fun http(request: HttpRequest): HttpResponse = when {
                request.url == "https://soundcloud.com" -> HttpResponse(200, """var x={client_id:"$sampleId"};""".toByteArray())
                request.url.contains("/tracks/88421?") -> HttpResponse(200, trackJson.toByteArray())
                request.url.contains("/search/tracks?") -> HttpResponse(200, """{"collection":[$trackJson]}""".toByteArray())
                else -> HttpResponse(404, ByteArray(0))
            }
            override fun log(message: String) = Unit
            override val folder: File = createTempDirectory("soundcloud-share-url").toFile()
        }

        val module = SoundCloudModule().also { it.attach(host) }
        // Before any fetch, shareUrlFor("track", ...) must NOT fabricate a broken 404 /tracks/<id> link
        assertNull(module.shareUrlFor("track", "88421"))

        // Resolving via canonical track id endpoint populates permalink cache and returns real permalink_url
        val resolved = module.resolveLink("https://api-v2.soundcloud.com/tracks/88421")
        assertEquals("https://soundcloud.com/zang-music/cho-chut-zang-remix", resolved?.shareUrl)
        assertEquals("https://soundcloud.com/zang-music/cho-chut-zang-remix", module.shareUrlFor("track", "88421"))
        assertEquals("https://soundcloud.com/zang-music", module.shareUrlFor("artist", "441"))

        // matchTrackLink returns real permalink_url for remix tracks
        val matched = module.matchTrackLink("Chờ Chút (ZANG Remix)", listOf("ZANG"), durationMs = 251_000L)
        assertEquals("https://soundcloud.com/zang-music/cho-chut-zang-remix", matched)
    }
}
