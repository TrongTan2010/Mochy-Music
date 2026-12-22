// a module's sign-in in a sheet over its page: the library import's own browser bar, web view and apple scripts

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.importer.account.AccountService
import com.mochyy.mochymusic.module.AccountState
import com.mochyy.mochymusic.module.MochyModule
import com.mochyy.mochymusic.module.ServiceHeaders
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.modules.security.ModuleUrlGuard
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.screens.settings.importsync.CaptureWebContent
import com.mochyy.mochymusic.ui.screens.settings.importsync.onSignInTick
import com.mochyy.mochymusic.ui.screens.settings.importsync.showBrowserSignInSheet
import com.mochyy.mochymusic.ui.screens.settings.importsync.spotifySignedInCookie
import com.mochyy.mochymusic.ui.screens.setup.onboarding.ProviderSquircle
import com.mochyy.mochymusic.viewmodels.ModulesViewModel

// domains belonging to mochy's own logins that an untrusted third-party module can't hijack via shared webview cookies
private val ProtectedSignInHosts = setOf(
    "google.com", "youtube.com", "googleapis.com", "discord.com", "discordapp.com",
    "spotify.com", "apple.com", "dropbox.com", "onedrive.live.com", "live.com", "microsoftonline.com",
    "last.fm", "libre.fm", "listenbrainz.org", "musicbrainz.org", "feed.mochy.fun", "mochy-module-feed.mochyy.workers.dev",
)

private fun isAllowedSignInUrl(url: String, trusted: Boolean): Boolean {
    if (!url.startsWith("https://", ignoreCase = true)) return false
    if (!ModuleUrlGuard.isSafeRemoteUrl(url)) return false
    if (trusted) return true
    val host = runCatching { java.net.URI(url).host?.lowercase()?.trimEnd('.') }.getOrNull() ?: return false
    return ProtectedSignInHosts.none { blocked -> host == blocked || host.endsWith(".$blocked") }
}

private val SoundCloudCookieOrigins = listOf(
    "https://soundcloud.com",
    "https://m.soundcloud.com",
    "https://secure.soundcloud.com",
    "https://api-v2.soundcloud.com",
    "https://api-auth.soundcloud.com",
)

private const val SoundCloudReadTokenJs = """
(function() {
  try {
    var m = document.cookie.match(/(?:^|;\s*)(?:oauth_token|sc_oauth_token)=([^;]+)/);
    if (m && m[1]) return decodeURIComponent(m[1]).replace(/^["']|["']$/g, '');
    var ls = window.localStorage;
    if (ls) {
      var tok = ls.getItem('oauth_token') || ls.getItem('sc_oauth_token') || ls.getItem('access_token');
      if (tok) return tok.replace(/^["']|["']$/g, '');
    }
    return '';
  } catch (e) { return ''; }
})();
"""

private fun cleanSoundCloudToken(raw: String?): String? {
    val value = raw?.trim()?.trim('"', '\'').orEmpty()
    if (value.length <= 8 || value.equals("null", ignoreCase = true) || value.equals("undefined", ignoreCase = true)) {
        return null
    }
    return value
}

private fun soundCloudSignedInToken(): String? = runCatching {
    val cookies = android.webkit.CookieManager.getInstance()
    cookies.flush()
    for (origin in SoundCloudCookieOrigins) {
        val raw = cookies.getCookie(origin) ?: continue
        val pair = raw.split(';')
            .map { it.trim() }
            .firstOrNull { it.startsWith("oauth_token=") || it.startsWith("sc_oauth_token=") }
            ?: continue
        val encoded = pair.substringAfter('=').trim()
        val decoded = runCatching { java.net.URLDecoder.decode(encoded, "UTF-8") }.getOrDefault(encoded)
        cleanSoundCloudToken(decoded)?.let { return it }
    }
    null
}.getOrNull()

/** opens the module's sign-in; [onDone] hears how it went once the account is in, the sheet closes itself */
fun PopupSheetState.showModuleSignInSheet(module: MochyModule, viewModel: ModulesViewModel, onDone: (AccountState) -> Unit) {
    val spec = module.signIn ?: return
    val id = module.info.id
    val trusted = (id == ServiceIds.APPLE_MUSIC || id == ServiceIds.SPOTIFY || id == ServiceIds.SOUNDCLOUD) && viewModel.isOfficialOrBuiltIn(id)
    if (!isAllowedSignInUrl(spec.startUrl, trusted) || spec.sessionOrigins.any { !isAllowedSignInUrl(it, trusted) }) {
        onDone(AccountState.Expired(com.mochyy.mochymusic.App.string(R.string.s3_sign_in_blocked)))
        return
    }
    val importService = when (id) {
        ServiceIds.APPLE_MUSIC -> AccountService.APPLE_MUSIC
        ServiceIds.SPOTIFY -> AccountService.SPOTIFY
        else -> null
    }
    val apple = trusted && importService == AccountService.APPLE_MUSIC
    val startUrl = if (apple) requireNotNull(AccountService.APPLE_MUSIC.loginUrl) else spec.startUrl
    showBrowserSignInSheet(
        title = { stringResource(R.string.module_sign_in_to, module.info.name) },
        icon = {
            if (importService != null) ProviderSquircle(importService, size = 38.dp) else ModuleLogo(id, module.info.name, size = 38)
        },
        startUrl = startUrl,
    ) { onUrlChange, close, modifier ->
        val finish: (AccountState) -> Unit = { state ->
            close()
            onDone(state)
        }
        DisposableEffect(Unit) {
            viewModel.resetSignIn()
            onDispose { }
        }
        CaptureWebContent(
            startUrl = startUrl,
            playerOrigins = spec.sessionOrigins,
            apiHosts = importService?.apiHosts ?: if (id == ServiceIds.SOUNDCLOUD) setOf("soundcloud.com", "sndcdn.com") else emptySet(),
            desktopSite = apple || spec.desktopSite,
            onHeader = { name, value, at -> viewModel.onSignInHeader(id, name, value, at, finish) },
            onTick = { view ->
                importService?.onSignInTick(
                    view,
                    onApplePageProbe = { viewModel.onApplePageProbe(id, it, finish) },
                    onCookies = { viewModel.onAppleCookies(id, it, finish) },
                )
                if (id == ServiceIds.SPOTIFY) {
                    spotifySignedInCookie()?.let { spDc ->
                        viewModel.onSignInHeader(id, ServiceHeaders.SPOTIFY_COOKIE, spDc, "https://open.spotify.com/", finish)
                    }
                }
                if (id == ServiceIds.SOUNDCLOUD) {
                    val cookieTok = soundCloudSignedInToken()
                    if (cookieTok != null) {
                        viewModel.onSignInHeader(id, ServiceHeaders.SOUNDCLOUD_TOKEN, cookieTok, "https://soundcloud.com/", finish)
                    } else {
                        view.evaluateJavascript(SoundCloudReadTokenJs) { raw ->
                            val stripped = raw?.trim()?.trim('"')
                                ?.replace("\\\"", "\"")
                                ?.let(::cleanSoundCloudToken)
                            if (stripped != null) {
                                viewModel.onSignInHeader(id, ServiceHeaders.SOUNDCLOUD_TOKEN, stripped, "https://soundcloud.com/", finish)
                            }
                        }
                    }
                }
            },
            onExit = close,
            onUrlChange = onUrlChange,
            modifier = modifier,
        )
    }
}
