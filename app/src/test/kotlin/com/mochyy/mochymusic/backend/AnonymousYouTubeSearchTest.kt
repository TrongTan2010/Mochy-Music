package com.mochyy.mochymusic.backend

import com.mochyy.mochymusic.module.catalog.AlbumItem
import com.mochyy.mochymusic.module.catalog.ArtistItem
import com.mochyy.mochymusic.module.catalog.CatalogLocale
import com.mochyy.mochymusic.module.catalog.PlaylistItem
import com.mochyy.mochymusic.module.catalog.SearchFilter
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.module.catalog.WatchEndpoint
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnonymousYouTubeSearchTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun `anonymous request never includes Google account cookies or auth headers`() {
        CatalogBackend.cookie = "SAPISID=secret_value; SID=secret_sid"
        CatalogBackend.authUser = "0"
        CatalogBackend.pageId = "1234567890"
        try {
            val req = AnonymousYouTubeSearch.buildAnonymousRequest(
                endpoint = "search",
                payload = """{"query":"test"}""",
                locale = CatalogLocale("VN", "vi"),
            )
            assertNull("Cookie header must never be sent", req.header("Cookie"))
            assertNull("Authorization header must never be sent", req.header("Authorization"))
            assertNull("X-Goog-AuthUser must never be sent", req.header("X-Goog-AuthUser"))
            assertNull("X-Goog-PageId must never be sent", req.header("X-Goog-PageId"))
            assertNull("X-Goog-Visitor-Id must never be sent", req.header("X-Goog-Visitor-Id"))
            assertEquals("67", req.header("X-YouTube-Client-Name"))
        } finally {
            CatalogBackend.cookie = null
            CatalogBackend.authUser = null
            CatalogBackend.pageId = null
        }
    }

    @Test
    fun `parseSuggestions extracts both query strings and recommended items`() {
        val raw = """
        {
          "contents": [
            {
              "searchSuggestionsSectionRenderer": {
                "contents": [
                  {
                    "searchSuggestionRenderer": {
                      "navigationEndpoint": { "searchEndpoint": { "query": "lạc trôi" } }
                    }
                  },
                  {
                    "musicResponsiveListItemRenderer": {
                      "playlistItemData": { "videoId": "RKvRLLQtDbg" },
                      "thumbnail": { "musicThumbnailRenderer": { "thumbnail": { "thumbnails": [{"url": "https://img/song.jpg"}] } } },
                      "flexColumns": [
                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{"text": "Lạc Trôi"}] } } },
                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [
                          {"text": "Song"}, {"text": " • "},
                          {"text": "Sơn Tùng M-TP", "navigationEndpoint": {"browseEndpoint": {"browseId": "UC123", "browseEndpointContextSupportedConfigs": {"browseEndpointContextMusicConfig": {"pageType": "MUSIC_PAGE_TYPE_ARTIST"}}}}},
                          {"text": " • "}, {"text": "3:53"}
                        ] } } }
                      ]
                    }
                  }
                ]
              }
            }
          ]
        }
        """.trimIndent()
        val parsed = AnonymousYouTubeSearch.parseSuggestions(json.parseToJsonElement(raw).jsonObject)
        assertEquals(listOf("lạc trôi"), parsed.queries)
        assertEquals(1, parsed.recommendedItems.size)
        val song = parsed.recommendedItems.first() as SongItem
        assertEquals("RKvRLLQtDbg", song.id)
        assertEquals("Lạc Trôi", song.title)
        assertEquals(233, song.duration)
        assertEquals("Sơn Tùng M-TP", song.artists.first().name)
        assertEquals(WatchEndpoint.MUSIC_VIDEO_TYPE_ATV, song.musicVideoType)
    }

    @Test
    fun `parseFilteredSearch extracts songs and continuation token`() {
        val raw = """
        {
          "contents": {
            "tabbedSearchResultsRenderer": {
              "tabs": [{
                "tabRenderer": {
                  "content": {
                    "sectionListRenderer": {
                      "contents": [{
                        "musicShelfRenderer": {
                          "contents": [{
                            "musicResponsiveListItemRenderer": {
                              "playlistItemData": { "videoId": "Hg-eKLuK2bU" },
                              "thumbnail": { "musicThumbnailRenderer": { "thumbnail": { "thumbnails": [{"url": "https://img/1.jpg"}] } } },
                              "badges": [{"musicInlineBadgeRenderer": {"icon": {"iconType": "MUSIC_EXPLICIT_BADGE"}}}],
                              "flexColumns": [
                                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{"text": "Chạy Ngay Đi"}] } } },
                                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [
                                  {"text": "Sơn Tùng M-TP", "navigationEndpoint": {"browseEndpoint": {"browseId": "UC3mu", "browseEndpointContextSupportedConfigs": {"browseEndpointContextMusicConfig": {"pageType": "MUSIC_PAGE_TYPE_ARTIST"}}}}},
                                  {"text": " • "},
                                  {"text": "Sky Tour", "navigationEndpoint": {"browseEndpoint": {"browseId": "MPREb_123", "browseEndpointContextSupportedConfigs": {"browseEndpointContextMusicConfig": {"pageType": "MUSIC_PAGE_TYPE_ALBUM"}}}}},
                                  {"text": " • "}, {"text": "4:08"}
                                ] } } }
                              ]
                            }
                          }],
                          "continuations": [{"nextContinuationData": {"continuation": "NEXT_TOKEN_ABC"}}]
                        }
                      }]
                    }
                  }
                }
              }]
            }
          }
        }
        """.trimIndent()
        val res = AnonymousYouTubeSearch.parseFilteredSearch(json.parseToJsonElement(raw).jsonObject, SearchFilter.FILTER_SONG)
        assertEquals("NEXT_TOKEN_ABC", res.continuation)
        assertEquals(1, res.items.size)
        val song = res.items.first() as SongItem
        assertEquals("Hg-eKLuK2bU", song.id)
        assertTrue(song.explicit)
        assertEquals("Sky Tour", song.album?.name)
        assertEquals("MPREb_123", song.album?.id)
        assertEquals(248, song.duration)
    }

    @Test
    fun `parseSummary handles both musicCardShelfRenderer and flat itemSectionRenderer rows`() {
        val raw = """
        {
          "contents": {
            "tabbedSearchResultsRenderer": {
              "tabs": [{
                "tabRenderer": {
                  "content": {
                    "sectionListRenderer": {
                      "contents": [
                        {
                          "musicCardShelfRenderer": {
                            "title": { "runs": [{"text": "Sơn Tùng M-TP"}] },
                            "subtitle": { "runs": [{"text": "Artist"}] },
                            "thumbnail": { "musicThumbnailRenderer": { "thumbnail": { "thumbnails": [{"url": "https://img/a.jpg"}] } } },
                            "onTap": { "browseEndpoint": { "browseId": "UC3mu", "browseEndpointContextSupportedConfigs": { "browseEndpointContextMusicConfig": { "pageType": "MUSIC_PAGE_TYPE_ARTIST" } } } }
                          }
                        },
                        {
                          "itemSectionRenderer": {
                            "contents": [{
                              "musicResponsiveListItemRenderer": {
                                "overlay": { "musicItemThumbnailOverlayRenderer": { "content": { "musicPlayButtonRenderer": { "playNavigationEndpoint": { "watchEndpoint": { "videoId": "VID_1", "watchEndpointMusicSupportedConfigs": { "watchEndpointMusicConfig": { "musicVideoType": "MUSIC_VIDEO_TYPE_ATV" } } } } } } } },
                                "thumbnail": { "musicThumbnailRenderer": { "thumbnail": { "thumbnails": [{"url": "https://img/s1.jpg"}] } } },
                                "flexColumns": [
                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{"text": "Âm Thầm Bên Em"}] } } },
                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{"text": "Bài hát"}, {"text": " • "}, {"text": "Sơn Tùng M-TP"}] } } }
                                ]
                              }
                            }]
                          }
                        },
                        {
                          "itemSectionRenderer": {
                            "contents": [{
                              "musicResponsiveListItemRenderer": {
                                "navigationEndpoint": { "browseEndpoint": { "browseId": "VLPL123", "browseEndpointContextSupportedConfigs": { "browseEndpointContextMusicConfig": { "pageType": "MUSIC_PAGE_TYPE_PLAYLIST" } } } },
                                "thumbnail": { "musicThumbnailRenderer": { "thumbnail": { "thumbnails": [{"url": "https://img/p1.jpg"}] } } },
                                "flexColumns": [
                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{"text": "Top Hits"}] } } },
                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{"text": "Playlist"}, {"text": " • "}, {"text": "Curator"}, {"text": " • "}, {"text": "30 songs"}] } } }
                                ]
                              }
                            }]
                          }
                        },
                        {
                          "itemSectionRenderer": {
                            "contents": [{
                              "musicResponsiveListItemRenderer": {
                                "navigationEndpoint": { "browseEndpoint": { "browseId": "MPREb_999", "browseEndpointContextSupportedConfigs": { "browseEndpointContextMusicConfig": { "pageType": "MUSIC_PAGE_TYPE_ALBUM" } } } },
                                "thumbnail": { "musicThumbnailRenderer": { "thumbnail": { "thumbnails": [{"url": "https://img/alb.jpg"}] } } },
                                "flexColumns": [
                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{"text": "m-tp M-TP"}] } } },
                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{"text": "Album"}, {"text": " • "}, {"text": "Sơn Tùng M-TP"}, {"text": " • "}, {"text": "2017"}] } } }
                                ]
                              }
                            }]
                          }
                        }
                      ]
                    }
                  }
                }
              }]
            }
          }
        }
        """.trimIndent()

        val page = AnonymousYouTubeSearch.parseSummary(json.parseToJsonElement(raw).jsonObject, CatalogLocale("VN", "vi"))
        assertEquals(4, page.summaries.size)
        assertTrue(page.summaries[0].items.first() is ArtistItem)
        assertTrue(page.summaries[1].items.first() is SongItem)
        assertEquals("VID_1", (page.summaries[1].items.first() as SongItem).id)
        val album = page.summaries[2].items.first() as AlbumItem
        assertEquals(2017, album.year)
        val pl = page.summaries[3].items.first() as PlaylistItem
        assertEquals("PL123", pl.id)
    }

    @Test
    fun `parseContinuation decodes musicShelfContinuation items and next token`() {
        val raw = """
        {
          "continuationContents": {
            "musicShelfContinuation": {
              "contents": [{
                "musicResponsiveListItemRenderer": {
                  "playlistItemData": { "videoId": "VID_CONT" },
                  "thumbnail": { "musicThumbnailRenderer": { "thumbnail": { "thumbnails": [{"url": "https://img/c.jpg"}] } } },
                  "flexColumns": [
                    { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{"text": "Next Track"}] } } },
                    { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{"text": "Artist A"}, {"text": " và "}, {"text": "Artist B"}, {"text": " • "}, {"text": "3:10"}] } } }
                  ]
                }
              }],
              "continuations": [{"nextContinuationData": {"continuation": "PAGE_3"}}]
            }
          }
        }
        """.trimIndent()
        val res = AnonymousYouTubeSearch.parseContinuation(json.parseToJsonElement(raw).jsonObject, SearchFilter.FILTER_VIDEO)
        assertEquals("PAGE_3", res.continuation)
        val song = res.items.first() as SongItem
        assertEquals("VID_CONT", song.id)
        assertEquals(WatchEndpoint.MUSIC_VIDEO_TYPE_OMV, song.musicVideoType)
        assertEquals(listOf("Artist A", "Artist B"), song.artists.map { it.name })
    }

    @Test
    fun `extractArtists ignores Vietnamese and English conjunction runs`() {
        val raw = """
        {
          "continuationContents": {
            "musicShelfContinuation": {
              "contents": [{
                "musicResponsiveListItemRenderer": {
                  "playlistItemData": { "videoId": "VID_CONJ" },
                  "thumbnail": { "musicThumbnailRenderer": { "thumbnail": { "thumbnails": [{"url": "https://img/d.jpg"}] } } },
                  "flexColumns": [
                    { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{"text": "Collab Track"}] } } },
                    { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{"text": "Singer One"}, {"text": " AND "}, {"text": "Singer Two"}, {"text": " • "}, {"text": "3:00"}] } } }
                  ]
                }
              }]
            }
          }
        }
        """.trimIndent()
        val res = AnonymousYouTubeSearch.parseContinuation(json.parseToJsonElement(raw).jsonObject, SearchFilter.FILTER_SONG)
        val song = res.items.first() as SongItem
        assertEquals(WatchEndpoint.MUSIC_VIDEO_TYPE_ATV, song.musicVideoType)
        assertEquals(listOf("Singer One", "Singer Two"), song.artists.map { it.name })
    }
}
