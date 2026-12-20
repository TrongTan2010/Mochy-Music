// offscreen WebView minter for fresh Spotify WebPlayer bearer tokens from the user's sp_dc cookie

package com.mochyy.mochymusic.modules.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject
import timber.log.Timber
import java.io.ByteArrayInputStream
import java.net.URI
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Mints a real Spotify WebPlayer `/api/token` payload using an offscreen WebView with the user's
 * `sp_dc` cookie applied. Spotify's `/api/token` endpoint validates a short-lived bundle TOTP and
 * downstream APIs reject forged tokens; letting the real page mint its own token guarantees
 * Pathfinder search, Home shelves, and color-lyrics work reliably.
 */
object SpotifyWebTokenMinter {
    private const val TAG = "SpotifyTokenMinter"
    private const val BRIDGE_NAME = "MochySpotifyTokenBridge"
    private const val TIMEOUT_MS = 18_000L
    private const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/136.0.0.0 Safari/537.36"

    private val SPOTIFY_ORIGINS = setOf(
        "https://open.spotify.com",
        "https://accounts.spotify.com",
    )

    private val SKIP_EXTENSIONS = listOf(
        ".png", ".jpg", ".jpeg", ".webp", ".gif", ".svg",
        ".woff", ".woff2", ".ttf", ".css", ".mp4", ".mp3",
    )

    private val main = Handler(Looper.getMainLooper())
    private val oneAtATime = Any()

    /** Blocking mint returning raw `/api/token` JSON payload, or null on timeout/error. Must run off main thread. */
    fun mint(context: Context, spDc: String): String? {
        val cleanCookie = spDc.trim()
        if (cleanCookie.length < 16) return null
        if (Looper.myLooper() == Looper.getMainLooper()) return null

        synchronized(oneAtATime) {
            val result = CompletableFuture<String?>()
            val holder = arrayOfNulls<WebView>(1)
            val appCtx = context.applicationContext
            main.post { start(appCtx, cleanCookie, result, holder) }
            return try {
                runCatching { result.get(TIMEOUT_MS, TimeUnit.MILLISECONDS) }.getOrNull()
            } finally {
                main.post {
                    val view = holder[0]
                    holder[0] = null
                    runCatching {
                        view?.removeJavascriptInterface(BRIDGE_NAME)
                        view?.stopLoading()
                        view?.destroy()
                    }
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private fun start(
        context: Context,
        cookie: String,
        future: CompletableFuture<String?>,
        holder: Array<WebView?>,
    ) {
        if (future.isDone) return
        val cookieManager = runCatching { CookieManager.getInstance() }.getOrNull() ?: run {
            future.complete(null)
            return
        }
        runCatching {
            cookieManager.setAcceptCookie(true)
            SPOTIFY_ORIGINS.forEach { origin ->
                cookieManager.setCookie("$origin/", "sp_dc=$cookie; Domain=.spotify.com; Path=/; Secure")
            }
            cookieManager.flush()
            val storage = WebStorage.getInstance()
            SPOTIFY_ORIGINS.forEach { storage.deleteOrigin(it) }
        }

        val pageUrl = AtomicReference<String?>(null)
        val view = runCatching { WebView(context) }.getOrElse { err ->
            Timber.tag(TAG).w(err, "Couldn't create WebView to mint Spotify token")
            future.complete(null)
            return
        }
        holder[0] = view

        runCatching {
            view.settings.javaScriptEnabled = true
            view.settings.domStorageEnabled = true
            view.settings.loadsImagesAutomatically = false
            view.settings.blockNetworkImage = true
            view.settings.allowFileAccess = false
            view.settings.allowContentAccess = false
            view.settings.mediaPlaybackRequiresUserGesture = true
            view.settings.userAgentString = DESKTOP_UA
            cookieManager.setAcceptThirdPartyCookies(view, true)
            view.addJavascriptInterface(TokenBridge(future) { pageUrl.get() }, BRIDGE_NAME)
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                runCatching { WebViewCompat.addDocumentStartJavaScript(view, HOOK_JS, SPOTIFY_ORIGINS) }
            }
            view.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    !isAllowedSpotifyUrl(request.url?.toString())

                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest,
                ): WebResourceResponse? {
                    val path = request.url?.path?.lowercase().orEmpty()
                    return if (SKIP_EXTENSIONS.any { path.endsWith(it) }) {
                        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    } else {
                        null
                    }
                }

                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    pageUrl.set(url)
                    if (isAllowedSpotifyUrl(url)) view.evaluateJavascript(HOOK_JS, null)
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    super.onPageFinished(view, url)
                    pageUrl.set(url)
                    if (isAllowedSpotifyUrl(url)) view.evaluateJavascript(HOOK_JS, null)
                }
            }
            view.loadUrl("https://open.spotify.com/")
        }.onFailure { err ->
            Timber.tag(TAG).w(err, "Spotify token mint WebView setup failed")
            future.complete(null)
        }
    }

    private fun isAllowedSpotifyUrl(url: String?): Boolean {
        val host = runCatching { URI(url ?: return false).host?.lowercase()?.trimEnd('.') }.getOrNull() ?: return false
        return host == "open.spotify.com" || host == "accounts.spotify.com" || host.endsWith(".spotify.com")
    }

    class TokenBridge(
        private val future: CompletableFuture<String?>,
        private val pageUrl: () -> String?,
    ) {
        @JavascriptInterface
        fun onTokenPayload(payload: String?) {
            if (payload.isNullOrBlank() || future.isDone) return
            if (!isAllowedSpotifyUrl(pageUrl())) return
            runCatching {
                val obj = JSONObject(payload)
                val token = obj.optString("accessToken").trim()
                val isAnonymous = obj.optBoolean("isAnonymous", false)
                if (token.length < 20 || isAnonymous) return
                future.complete(payload)
            }
        }
    }

    private val HOOK_JS = """
        (function () {
          if (window.__mochySpotifyMintHook) return;
          window.__mochySpotifyMintHook = true;
          var report = function (body) {
            try { $BRIDGE_NAME.onTokenPayload(body); } catch (e) {}
          };
          var isTokenUrl = function (u) {
            try {
              var s = String(u || '');
              return s.indexOf('/api/token') !== -1 || s.indexOf('/get_access_token') !== -1;
            } catch (e) { return false; }
          };
          try {
            var sessionEl = document.getElementById('session');
            if (sessionEl && sessionEl.textContent) report(sessionEl.textContent);
          } catch (e) {}
          var origFetch = window.fetch;
          if (typeof origFetch === 'function') {
            window.fetch = function (input, init) {
              var url = (input && input.url) ? input.url : input;
              var result = origFetch.apply(this, arguments);
              if (isTokenUrl(url)) {
                try {
                  result.then(function (res) {
                    if (res && typeof res.clone === 'function') {
                      res.clone().text().then(report).catch(function () {});
                    }
                  }).catch(function () {});
                } catch (e) {}
              }
              return result;
            };
          }
          var origOpen = XMLHttpRequest.prototype.open;
          var origSend = XMLHttpRequest.prototype.send;
          XMLHttpRequest.prototype.open = function (method, url) {
            try { this.__mochyTokenUrl = url; } catch (e) {}
            return origOpen.apply(this, arguments);
          };
          XMLHttpRequest.prototype.send = function () {
            try {
              if (isTokenUrl(this.__mochyTokenUrl)) {
                this.addEventListener('load', function () {
                  try { report(this.responseText); } catch (e) {}
                });
              }
            } catch (e) {}
            return origSend.apply(this, arguments);
          };
        })();
    """.trimIndent()
}
