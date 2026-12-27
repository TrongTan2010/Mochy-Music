// offscreen WebView refresher for rotated SoundCloud web OAuth tokens using persistent session cookies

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
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import timber.log.Timber
import java.io.ByteArrayInputStream
import java.net.URI
import java.net.URLDecoder
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Silently refreshes a rotated SoundCloud `oauth_token` without forcing the user to sign in again:
 * 1. First checks Android's persistent CookieManager (<5ms, zero WebView overhead).
 * 2. If CookieManager still holds only the stale token, loads `soundcloud.com/discover` in an
 *    offscreen WebView (preserving existing SoundCloud cookies!) so SoundCloud's own web session
 *    silently rotates `oauth_token`, then captures the fresh token via header / JS / cookie hooks.
 */
object SoundCloudWebTokenRefresher {
    private const val TAG = "SoundCloudTokenRefresh"
    private const val BRIDGE_NAME = "MochySoundCloudTokenBridge"
    private const val TIMEOUT_MS = 14_000L
    private const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/136.0.0.0 Safari/537.36"

    val SESSION_ORIGINS = listOf(
        "https://soundcloud.com",
        "https://m.soundcloud.com",
        "https://secure.soundcloud.com",
        "https://api-v2.soundcloud.com",
        "https://api-auth.soundcloud.com",
    )

    private val SCRIPT_ORIGINS = setOf(
        "https://soundcloud.com",
        "https://m.soundcloud.com",
        "https://secure.soundcloud.com",
    )

    private val SKIP_EXTENSIONS = listOf(
        ".png", ".jpg", ".jpeg", ".webp", ".gif", ".svg",
        ".woff", ".woff2", ".ttf", ".css", ".mp4", ".mp3", ".m4a", ".opus",
    )

    private val main = Handler(Looper.getMainLooper())
    private val oneAtATime = Any()

    /** Blocking silent refresh returning a fresh SoundCloud OAuth token, or null. Must run off main thread. */
    fun refresh(context: Context, staleToken: String? = null): String? {
        if (Looper.myLooper() == Looper.getMainLooper()) return null
        val stale = cleanToken(staleToken)

        // Fast path: persistent CookieManager may already have a fresher oauth_token
        readCookieToken(exclude = stale)?.let { return it }

        synchronized(oneAtATime) {
            // Re-check inside lock in case a concurrent caller just refreshed it
            readCookieToken(exclude = stale)?.let { return it }

            val result = CompletableFuture<String?>()
            val holder = arrayOfNulls<WebView>(1)
            val appCtx = context.applicationContext
            main.post { start(appCtx, stale, result, holder) }
            return try {
                runCatching { result.get(TIMEOUT_MS, TimeUnit.MILLISECONDS) }.getOrNull()
                    ?: readCookieToken(exclude = stale)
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

    internal fun cleanToken(raw: String?): String? {
        val value = raw?.trim()?.trim('"', '\'').orEmpty()
        if (value.length <= 8 || value.equals("null", ignoreCase = true) || value.equals("undefined", ignoreCase = true)) {
            return null
        }
        return value
    }

    internal fun readCookieToken(exclude: String? = null): String? = runCatching {
        val cookies = CookieManager.getInstance()
        cookies.flush()
        for (origin in SESSION_ORIGINS) {
            val raw = cookies.getCookie(origin) ?: continue
            for (part in raw.split(';')) {
                val trimmed = part.trim()
                if (!trimmed.startsWith("oauth_token=") && !trimmed.startsWith("sc_oauth_token=")) continue
                val encoded = trimmed.substringAfter('=').trim()
                val decoded = runCatching { URLDecoder.decode(encoded, "UTF-8") }.getOrDefault(encoded)
                val cleaned = cleanToken(decoded) ?: continue
                if (exclude == null || cleaned != exclude) return cleaned
            }
        }
        null
    }.getOrNull()

    private fun extractAuthHeaderToken(value: String?): String? {
        val trimmed = value?.trim().orEmpty()
        val raw = when {
            trimmed.startsWith("OAuth ", ignoreCase = true) -> trimmed.substring(6)
            trimmed.startsWith("Bearer ", ignoreCase = true) -> trimmed.substring(7)
            else -> return null
        }
        return cleanToken(raw)
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private fun start(
        context: Context,
        staleToken: String?,
        future: CompletableFuture<String?>,
        holder: Array<WebView?>,
    ) {
        if (future.isDone) return
        val cookieManager = runCatching { CookieManager.getInstance() }.getOrNull() ?: run {
            future.complete(null)
            return
        }
        runCatching { cookieManager.setAcceptCookie(true) }

        val pageUrl = AtomicReference<String?>(null)
        val view = runCatching { WebView(context) }.getOrElse { err ->
            Timber.tag(TAG).w(err, "Couldn't create WebView to refresh SoundCloud token")
            future.complete(null)
            return
        }
        holder[0] = view

        fun acceptCandidate(candidate: String?) {
            val clean = cleanToken(candidate) ?: return
            if (staleToken != null && clean == staleToken) return
            if (!future.isDone) future.complete(clean)
        }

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
            view.addJavascriptInterface(TokenBridge(staleToken, future) { pageUrl.get() }, BRIDGE_NAME)
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                runCatching { WebViewCompat.addDocumentStartJavaScript(view, HOOK_JS, SCRIPT_ORIGINS) }
            }
            view.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    !isAllowedSoundCloudUrl(request.url?.toString())

                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest,
                ): WebResourceResponse? {
                    val reqUrl = request.url?.toString().orEmpty()
                    if (isSoundCloudApiUrl(reqUrl)) {
                        request.requestHeaders?.entries?.firstOrNull {
                            it.key.equals("authorization", ignoreCase = true)
                        }?.value?.let { auth ->
                            acceptCandidate(extractAuthHeaderToken(auth))
                        }
                    }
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
                    if (isAllowedSoundCloudUrl(url)) view.evaluateJavascript(HOOK_JS, null)
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    super.onPageFinished(view, url)
                    pageUrl.set(url)
                    readCookieToken(exclude = staleToken)?.let { acceptCandidate(it); return }
                    if (isAllowedSoundCloudUrl(url)) {
                        view.evaluateJavascript(HOOK_JS, null)
                        main.postDelayed({
                            if (!future.isDone) {
                                readCookieToken(exclude = staleToken)?.let(::acceptCandidate)
                                runCatching { view.evaluateJavascript(POLL_JS, null) }
                            }
                        }, 1800L)
                    }
                }
            }
            view.loadUrl("https://soundcloud.com/discover")
        }.onFailure { err ->
            Timber.tag(TAG).w(err, "SoundCloud token refresh WebView setup failed")
            future.complete(null)
        }
    }

    private fun isAllowedSoundCloudUrl(url: String?): Boolean {
        val host = runCatching { URI(url ?: return false).host?.lowercase()?.trimEnd('.') }.getOrNull() ?: return false
        return host == "soundcloud.com" || host.endsWith(".soundcloud.com") || host.endsWith(".sndcdn.com")
    }

    private fun isSoundCloudApiUrl(url: String): Boolean {
        val host = runCatching { URI(url).host?.lowercase()?.trimEnd('.') }.getOrNull() ?: return false
        return host == "api-v2.soundcloud.com" || host == "api.soundcloud.com"
    }

    class TokenBridge(
        private val staleToken: String?,
        private val future: CompletableFuture<String?>,
        private val pageUrl: () -> String?,
    ) {
        @JavascriptInterface
        fun onToken(raw: String?) {
            if (raw.isNullOrBlank() || future.isDone) return
            if (!isAllowedSoundCloudUrl(pageUrl())) return
            val cleaned = cleanToken(raw) ?: return
            if (staleToken != null && cleaned == staleToken) return
            future.complete(cleaned)
        }
    }

    private val POLL_JS = """
        (function () {
          try {
            var m = document.cookie.match(/(?:^|;\s*)(?:oauth_token|sc_oauth_token)=([^;]+)/);
            if (m && m[1]) {
              $BRIDGE_NAME.onToken(decodeURIComponent(m[1]));
              return;
            }
            var ls = window.localStorage;
            if (ls) {
              var tok = ls.getItem('oauth_token') || ls.getItem('sc_oauth_token');
              if (tok) $BRIDGE_NAME.onToken(tok);
            }
          } catch (e) {}
        })();
    """.trimIndent()

    private val HOOK_JS = """
        (function () {
          if (window.__mochySoundCloudRefreshHook) return;
          window.__mochySoundCloudRefreshHook = true;
          var reportAuth = function (val) {
            try {
              if (!val) return;
              var s = String(val).trim();
              if (/^OAuth\s+/i.test(s)) $BRIDGE_NAME.onToken(s.slice(6).trim());
              else if (/^Bearer\s+/i.test(s)) $BRIDGE_NAME.onToken(s.slice(7).trim());
            } catch (e) {}
          };
          var checkCookie = function () {
            try {
              var m = document.cookie.match(/(?:^|;\s*)(?:oauth_token|sc_oauth_token)=([^;]+)/);
              if (m && m[1]) $BRIDGE_NAME.onToken(decodeURIComponent(m[1]));
            } catch (e) {}
          };
          checkCookie();
          var origFetch = window.fetch;
          if (typeof origFetch === 'function') {
            window.fetch = function (input, init) {
              try {
                var url = (input && input.url) ? String(input.url) : String(input || '');
                if (url.indexOf('api-v2.soundcloud.com') !== -1 || url.indexOf('api.soundcloud.com') !== -1) {
                  var hdrs = init && init.headers;
                  if (hdrs) {
                    if (typeof hdrs.get === 'function') reportAuth(hdrs.get('Authorization') || hdrs.get('authorization'));
                    else reportAuth(hdrs.Authorization || hdrs.authorization);
                  }
                }
              } catch (e) {}
              return origFetch.apply(this, arguments);
            };
          }
          var origOpen = XMLHttpRequest.prototype.open;
          var origSetHeader = XMLHttpRequest.prototype.setRequestHeader;
          XMLHttpRequest.prototype.open = function (method, url) {
            try { this.__mochyScUrl = String(url || ''); } catch (e) {}
            return origOpen.apply(this, arguments);
          };
          XMLHttpRequest.prototype.setRequestHeader = function (name, value) {
            try {
              var u = this.__mochyScUrl || '';
              if ((u.indexOf('api-v2.soundcloud.com') !== -1 || u.indexOf('api.soundcloud.com') !== -1) &&
                  String(name || '').toLowerCase() === 'authorization') {
                reportAuth(value);
              }
            } catch (e) {}
            return origSetHeader.apply(this, arguments);
          };
        })();
    """.trimIndent()
}
