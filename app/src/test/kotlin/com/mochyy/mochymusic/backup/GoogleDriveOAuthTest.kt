package com.mochyy.mochymusic.backup

import com.mochyy.mochymusic.backup.drive.GoogleDriveBackup
import com.mochyy.mochymusic.backup.drive.GoogleDriveBackupException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class GoogleDriveOAuthTest {

    @Test
    fun clientIdValidationAcceptsValidDesktopClientIdsAndRejectsBadValues() {
        assertTrue(GoogleDriveOAuthConfig.isValidGoogleClientId("1234567890-abcdef123.apps.googleusercontent.com"))
        assertTrue(GoogleDriveOAuthConfig.isValidGoogleClientId("  1234567890-ab_cd.apps.googleusercontent.com  "))

        assertFalse(GoogleDriveOAuthConfig.isValidGoogleClientId(""))
        assertFalse(GoogleDriveOAuthConfig.isValidGoogleClientId("12345.apps.googleusercontent.com"))
        assertFalse(GoogleDriveOAuthConfig.isValidGoogleClientId("1234567890-abc.example.com"))
        assertFalse(GoogleDriveOAuthConfig.isValidGoogleClientId("1234567890 abc.apps.googleusercontent.com"))
    }

    @Test
    fun authorizeUrlIncludesPkceOfflineScopeAndRedirectUri() {
        val creds = OAuthCredentials(
            clientId = "1234567890-test.apps.googleusercontent.com",
            clientSecret = "GOCSPX-testsecret",
        )
        val url = OAuthApp.GoogleDrive.authorizeUrlString(
            state = "state-xyz",
            challenge = "challenge-abc",
            credentials = creds,
            redirectUriOverride = "http://127.0.0.1:43210/oauth2redirect",
        ).toHttpUrl()

        assertEquals("https", url.scheme)
        assertEquals("accounts.google.com", url.host)
        assertEquals("/o/oauth2/v2/auth", url.encodedPath)
        assertEquals(creds.clientId, url.queryParameter("client_id"))
        assertEquals("code", url.queryParameter("response_type"))
        assertEquals("http://127.0.0.1:43210/oauth2redirect", url.queryParameter("redirect_uri"))
        assertEquals("state-xyz", url.queryParameter("state"))
        assertEquals("challenge-abc", url.queryParameter("code_challenge"))
        assertEquals("S256", url.queryParameter("code_challenge_method"))
        assertEquals("offline", url.queryParameter("access_type"))
        assertEquals("consent select_account", url.queryParameter("prompt"))
        val scopes = url.queryParameter("scope").orEmpty().split(' ').toSet()
        assertTrue(GoogleDriveBackup.SCOPE in scopes)
        assertTrue("https://www.googleapis.com/auth/userinfo.email" in scopes)
    }

    @Test
    fun parseRequestTargetAndRedirectParamsHandleLoopbackAndEdgeCases() {
        assertEquals("/oauth2redirect?state=s1&code=c1", parseRequestTarget("GET /oauth2redirect?state=s1&code=c1 HTTP/1.1"))
        assertNull(parseRequestTarget("POST /oauth2redirect?code=c1 HTTP/1.1"))
        assertNull(parseRequestTarget("GET http://evil.example/cb HTTP/1.1"))

        val loopback = parseRedirectParams("  http://127.0.0.1:37515/oauth2redirect?state=abc%2B1&code=4%2F0AfJoh&scope=drive#done  ")
        assertNotNull(loopback)
        assertEquals("abc+1", loopback?.state)
        assertEquals("4/0AfJoh", loopback?.code)
        assertNull(loopback?.error)

        val denied = parseRedirectParams("mochy-backup://google-drive?state=st&error=access_denied")
        assertNotNull(denied)
        assertEquals("st", denied?.state)
        assertNull(denied?.code)
        assertEquals("access_denied", denied?.error)

        assertNull(parseRedirectParams("https://example.com/no-oauth-params?foo=bar"))
        assertNull(parseRedirectParams("not a url"))
    }

    @Test
    fun loopbackServerIgnoresFaviconCapturesCallbackAndRedirectsBackToApp() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val captured = AtomicReference<String?>(null)
        val done = CountDownLatch(1)
        val server = GoogleDriveLoopbackServer(scope, timeoutMs = 10_000L) { url ->
            captured.set(url)
            done.countDown()
        }
        try {
            assertTrue(server.redirectUri.startsWith("http://127.0.0.1:${server.port}/oauth2redirect"))

            val faviconReply = sendRawHttpGet(server.port, "/favicon.ico")
            assertTrue(faviconReply.startsWith("HTTP/1.1 404"))
            assertNull(captured.get())

            val callbackReply = sendRawHttpGet(server.port, "/oauth2redirect?state=st123&code=cd456")
            assertTrue(callbackReply.startsWith("HTTP/1.1 200"))
            assertTrue(callbackReply.contains(GoogleDriveReturnSchemeUrl))
            assertTrue(done.await(3, TimeUnit.SECONDS))
            val params = parseRedirectParams(captured.get().orEmpty())
            assertEquals("st123", params?.state)
            assertEquals("cd456", params?.code)
        } finally {
            server.close()
            scope.cancel()
        }
    }

    @Test
    fun driveCloudMapsHttpErrorsAndRetriesOnceOn401() = runBlocking {
        assertEquals(CloudProblem.SignedOut, GoogleDriveCloud.mapException(GoogleDriveBackupException(401)).problem)
        assertEquals(CloudProblem.Full, GoogleDriveCloud.mapException(GoogleDriveBackupException(403, "storageQuotaExceeded")).problem)
        assertEquals(CloudProblem.Busy, GoogleDriveCloud.mapException(GoogleDriveBackupException(403, "userRateLimitExceeded")).problem)
        assertEquals(CloudProblem.Denied, GoogleDriveCloud.mapException(GoogleDriveBackupException(403, "forbidden")).problem)
        assertEquals(CloudProblem.NotFound, GoogleDriveCloud.mapException(GoogleDriveBackupException(404)).problem)
        assertEquals(CloudProblem.Busy, GoogleDriveCloud.mapException(GoogleDriveBackupException(503)).problem)

        val renewCount = AtomicInteger(0)
        val rejectedSeen = AtomicReference<String?>(null)
        val attempts = AtomicInteger(0)
        val result = GoogleDriveCloud.executeWithDriveRetry(
            fetchToken = { "expired-token" },
            renewToken = { rejected ->
                rejectedSeen.set(rejected)
                renewCount.incrementAndGet()
                "fresh-token"
            },
            run = { token ->
                if (attempts.incrementAndGet() == 1) {
                    assertEquals("expired-token", token)
                    throw GoogleDriveBackupException(401)
                }
                assertEquals("fresh-token", token)
                "ok"
            },
        )
        assertEquals("ok", result)
        assertEquals(1, renewCount.get())
        assertEquals("expired-token", rejectedSeen.get())
        assertEquals(2, attempts.get())

        val double401Renew = AtomicInteger(0)
        val double401Error = runCatching {
            GoogleDriveCloud.executeWithDriveRetry(
                fetchToken = { "old" },
                renewToken = {
                    double401Renew.incrementAndGet()
                    "still-bad"
                },
                run = { throw GoogleDriveBackupException(401) },
            )
        }.exceptionOrNull() as? CloudException
        assertEquals(CloudProblem.SignedOut, double401Error?.problem)
        assertEquals(1, double401Renew.get())

        val quotaRenew = AtomicInteger(0)
        val quotaError = runCatching {
            GoogleDriveCloud.executeWithDriveRetry(
                fetchToken = { "good" },
                renewToken = {
                    quotaRenew.incrementAndGet()
                    "unused"
                },
                run = { throw GoogleDriveBackupException(403, "storageQuotaExceeded") },
            )
        }.exceptionOrNull() as? CloudException
        assertEquals(CloudProblem.Full, quotaError?.problem)
        assertEquals(0, quotaRenew.get())
    }

    private fun sendRawHttpGet(port: Int, path: String): String =
        Socket("127.0.0.1", port).use { socket ->
            socket.soTimeout = 3_000
            val out = socket.getOutputStream()
            out.write("GET $path HTTP/1.1\r\nHost: 127.0.0.1:$port\r\nConnection: close\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
            out.flush()
            socket.getInputStream().readBytes().toString(StandardCharsets.UTF_8)
        }
}
