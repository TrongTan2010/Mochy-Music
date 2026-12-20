// GoogleDriveLoopbackServer.kt

package com.mochyy.mochymusic.backup

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

internal data class RedirectParams(
    val code: String?,
    val state: String?,
    val error: String?,
)

internal const val GoogleDriveCallbackPath = "/oauth2redirect"
internal const val GoogleDriveReturnSchemeUrl = "mochy-backup://google-drive-done"

internal fun parseRequestTarget(requestLine: String): String? {
    val parts = requestLine.trim().split(' ')
    if (parts.size < 2 || parts[0] != "GET") return null
    val target = parts[1]
    return target.takeIf { it.startsWith("/") }
}

internal fun parseRedirectParams(rawUrl: String): RedirectParams? {
    val trimmed = rawUrl.trim()
    val queryStart = trimmed.indexOf('?')
    if (queryStart < 0 || queryStart == trimmed.lastIndex) return null
    val query = trimmed.substring(queryStart + 1).substringBefore('#')
    if (query.isBlank()) return null

    var code: String? = null
    var state: String? = null
    var error: String? = null
    for (pair in query.split('&')) {
        if (pair.isEmpty()) continue
        val eq = pair.indexOf('=')
        val rawKey = if (eq >= 0) pair.substring(0, eq) else pair
        val rawValue = if (eq >= 0) pair.substring(eq + 1) else ""
        val key = runCatching { URLDecoder.decode(rawKey, StandardCharsets.UTF_8.name()) }.getOrNull() ?: continue
        val value = runCatching { URLDecoder.decode(rawValue, StandardCharsets.UTF_8.name()) }.getOrDefault("")
        when (key) {
            "code" -> code = value
            "state" -> state = value
            "error" -> error = value
        }
    }
    if (code == null && state == null && error == null) return null
    return RedirectParams(code = code, state = state, error = error)
}

/** short-lived loopback listener for Google Desktop OAuth redirects on 127.0.0.1 */
internal class GoogleDriveLoopbackServer(
    scope: CoroutineScope,
    timeoutMs: Long = 5 * 60_000L,
    onCallback: (String) -> Unit,
) : AutoCloseable {
    private val server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1")).apply {
        reuseAddress = true
        soTimeout = 5_000
    }

    val port: Int = server.localPort
    val redirectUri: String = "http://127.0.0.1:$port$GoogleDriveCallbackPath"

    private val listenerJob: Job = scope.launch(Dispatchers.IO) {
        val deadline = System.currentTimeMillis() + timeoutMs
        try {
            while (isActive && !server.isClosed && System.currentTimeMillis() <= deadline) {
                val socket = try {
                    server.accept()
                } catch (_: SocketTimeoutException) {
                    continue
                } catch (_: IOException) {
                    break
                }
                val handledCallback = socket.use { client ->
                    client.soTimeout = 5_000
                    val reader = BufferedReader(InputStreamReader(client.getInputStream(), StandardCharsets.US_ASCII))
                    val requestLine = reader.readLine() ?: return@use false
                    while (true) {
                        val header = reader.readLine() ?: break
                        if (header.isEmpty()) break
                    }
                    val target = parseRequestTarget(requestLine)
                    val path = target?.substringBefore('?')
                    val out = client.getOutputStream()
                    if (target == null || path != GoogleDriveCallbackPath) {
                        out.write(NotFoundResponse)
                        out.flush()
                        false
                    } else {
                        val fullUrl = "http://127.0.0.1:$port$target"
                        onCallback(fullUrl)
                        out.write(SuccessResponse)
                        out.flush()
                        true
                    }
                }
                if (handledCallback) break
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            // socket closed while waiting
        } finally {
            closeServer()
        }
    }

    override fun close() {
        listenerJob.cancel()
        closeServer()
    }

    private fun closeServer() {
        try {
            if (!server.isClosed) server.close()
        } catch (_: IOException) {
            // ignored during shutdown
        }
    }

    private companion object {
        val NotFoundResponse: ByteArray = (
            "HTTP/1.1 404 Not Found\r\n" +
                "Content-Length: 0\r\n" +
                "Connection: close\r\n\r\n"
            ).toByteArray(StandardCharsets.US_ASCII)

        val SuccessHtmlBytes: ByteArray = """
            <!doctype html>
            <html lang="en">
            <head>
              <meta charset="utf-8">
              <meta name="viewport" content="width=device-width,initial-scale=1">
              <meta http-equiv="refresh" content="0;url=$GoogleDriveReturnSchemeUrl">
              <title>Mochy Music</title>
              <style>
                body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;background:#0e0e11;color:#f5f5f7;font-family:system-ui,-apple-system,sans-serif;padding:24px;text-align:center}
                .card{max-width:360px;background:#1a1a1f;border:1px solid #2c2c35;border-radius:20px;padding:28px 24px}
                h1{font-size:20px;margin:0 0 8px}
                p{font-size:14px;color:#b0b0ba;margin:0 0 20px;line-height:1.45}
                a{display:inline-block;background:#ffffff;color:#0e0e11;text-decoration:none;font-weight:600;padding:12px 22px;border-radius:999px}
              </style>
            </head>
            <body>
              <div class="card">
                <h1>Sign-in complete</h1>
                <p>Returning to Mochy Music. If it doesn't open automatically, tap the button below.</p>
                <a href="$GoogleDriveReturnSchemeUrl">Open Mochy Music</a>
              </div>
              <script>window.location.replace("$GoogleDriveReturnSchemeUrl");</script>
            </body>
            </html>
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)

        val SuccessResponse: ByteArray = (
            "HTTP/1.1 200 OK\r\n" +
                "Content-Type: text/html; charset=utf-8\r\n" +
                "Content-Length: ${SuccessHtmlBytes.size}\r\n" +
                "Connection: close\r\n\r\n"
            ).toByteArray(StandardCharsets.US_ASCII) + SuccessHtmlBytes
    }
}
