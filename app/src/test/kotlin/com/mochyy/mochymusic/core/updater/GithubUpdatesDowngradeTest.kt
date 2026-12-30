package com.mochyy.mochymusic.core.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GithubUpdatesDowngradeTest {

    private fun release(tag: String, nightly: Boolean = false) = GithubRelease(
        title = "Mochy Music $tag",
        tag = tag,
        version = tag.removePrefix("v"),
        body = "Notes for $tag",
        htmlUrl = "https://github.com/TrongTan2010/Mochy-Music/releases/tag/$tag",
        apkUrl = "https://github.com/TrongTan2010/Mochy-Music/releases/download/$tag/MochyMusic-$tag.apk",
        apkName = "MochyMusic-$tag.apk",
        apkSizeBytes = 47_000_000L,
        publishedAt = "2026-12-30T00:00:00Z",
        isNightly = nightly,
    )

    @Test
    fun `filterOlderReleases lists all older stable versions newest-first and excludes current or newer`() {
        val all = listOf(
            release("v1.9.1"),
            release("v1.10.3"),
            release("v1.10.2"),
            release("v1.10.1"),
            release("v1.10.0"),
            release("v1.9.2"),
            release("v1.10.1.1", nightly = true),
        )

        val older = filterOlderReleases(
            releases = all,
            installedVersionName = "1.10.2",
            channel = UpdateChannel.Release,
            isInstalledNightly = false,
        )

        assertEquals(listOf("v1.10.1", "v1.10.0", "v1.9.2", "v1.9.1"), older.map { it.tag })
    }

    @Test
    fun `filterOlderReleases keeps nightly channel isolated from stable releases`() {
        val all = listOf(
            release("v1.10.2.3", nightly = true),
            release("v1.10.2.2", nightly = true),
            release("v1.10.2.1", nightly = true),
            release("v1.10.2", nightly = false),
        )

        val older = filterOlderReleases(
            releases = all,
            installedVersionName = "1.10.2.3",
            channel = UpdateChannel.Nightly,
            isInstalledNightly = true,
        )

        assertEquals(listOf("v1.10.2.2", "v1.10.2.1"), older.map { it.tag })
        assertTrue(
            filterOlderReleases(all, "1.10.2.3", UpdateChannel.Release, isInstalledNightly = true).isEmpty(),
        )
    }

    @Test
    fun `isVersionOlder detects older releases accurately while ignoring build numbers`() {
        assertTrue(isVersionOlder("1.10.1", "1.10.2"))
        assertTrue(isVersionOlder("1.9.2", "1.10.2"))
        assertFalse(isVersionOlder("1.10.2", "1.10.2"))
        assertFalse(isVersionOlder("1.10.2 (100)", "1.10.2 (200)"))
        assertFalse(isVersionOlder("1.10.3", "1.10.2"))
    }
}
