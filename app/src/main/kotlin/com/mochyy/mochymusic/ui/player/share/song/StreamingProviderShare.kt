// StreamingProviderShare.kt

package com.mochyy.mochymusic.ui.player.share.song

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.backend.ServiceIntegrationBackend
import com.mochyy.mochymusic.backend.ServiceLinkResolver
import com.mochyy.mochymusic.linkresolver.LinkResolverService
import com.mochyy.mochymusic.linkresolver.ResolveAttempt
import com.mochyy.mochymusic.linkresolver.ResolveException
import com.mochyy.mochymusic.linkresolver.ResolveFailure
import com.mochyy.mochymusic.linkresolver.ResolvedLink
import com.mochyy.mochymusic.linkresolver.StreamingPlatform
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.RemoteFocus
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.player.menu.MenuRowSurface
import com.mochyy.mochymusic.ui.player.share.ShareTitle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private sealed interface Lookup {
    data object Loading : Lookup
    data class Found(val link: ResolvedLink) : Lookup
    data class Failed(val message: String) : Lookup
}

// a short row under the share tiles instead of a fourth tile, so the sheet keeps fitting on small screens
@Composable
internal fun StreamingShareRow(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MenuRowSurface)
            .clickable(interactionSource = interaction, indication = RemoteFocus, onClick = onClick)
            .padding(horizontal = 20.dp),
    ) {
        Icon(
            painterResource(R.drawable.link),
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.8f),
            modifier = Modifier.size(24.dp),
        )
        Column {
            Text(stringResource(R.string.streaming_share_tile), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.streaming_share_tile_hint), color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
        }
    }
}

// pick a streaming service, then open, copy or share this track's link there
internal fun PopupSheetState.showStreamingProviderPage(session: SongShareSession): PopupSheetHandle {
    val popup = this
    return showWithHandle(buttonBar = { GoBackButton(popup::dismiss) }) {
        val context = LocalContext.current
        ShareTitle(stringResource(R.string.streaming_share_title), stringResource(R.string.streaming_share_subtitle))
        if (ServiceLinkResolver.isLocalSong(session.song)) {
            Text(
                stringResource(R.string.streaming_share_local_file),
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 14.sp,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        } else {
            StreamingProviderContent(session, context)
        }
    }
}

@Composable
private fun StreamingProviderContent(session: SongShareSession, context: Context) {
    var selected by remember { mutableStateOf<StreamingPlatform?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var lookup by remember { mutableStateOf<Lookup>(Lookup.Loading) }

    val target = selected
    if (target == null) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp, bottom = 20.dp)) {
            StreamingPlatform.entries.forEach { platform ->
                PillRow(platform.label) { selected = platform }
            }
        }
        return
    }

    LaunchedEffect(target, attempt) {
        lookup = Lookup.Loading
        lookup = try {
            Lookup.Found(resolvePlatformLink(context, session, target))
        } catch (e: CancellationException) {
            throw e
        } catch (e: ResolveFailure) {
            LinkResolverService.logFailure(e)
            Lookup.Failed(failureMessage(context, e, target))
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp, bottom = 20.dp)) {
        Text(target.label, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        when (val state = lookup) {
            Lookup.Loading -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(vertical = 18.dp),
            ) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.streaming_share_finding), color = Color.White, fontSize = 15.sp)
            }
            is Lookup.Failed -> {
                Text(state.message, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
                PillRow(stringResource(R.string.streaming_share_try_again)) { attempt++ }
            }
            is Lookup.Found -> {
                val link = state.link
                link.title?.let { Text(it, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
                link.artist?.let { Text(it, color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp) }
                Text(
                    if (link.exact) stringResource(R.string.streaming_share_found_by, link.resolver)
                    else stringResource(R.string.streaming_share_approximate, target.label),
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                PillRow(stringResource(R.string.streaming_share_open)) { openLink(context, link.url) }
                PillRow(stringResource(R.string.streaming_share_copy)) {
                    copyLink(context, link.url)
                    TopToaster.show(
                        context.getString(R.string.streaming_share_copied, target.label),
                        thumbnail = session.song.thumbnailUrl,
                    )
                }
                PillRow(stringResource(R.string.streaming_share_share)) { shareLink(context, link.url) }
            }
        }
        PillRow(stringResource(R.string.streaming_share_another)) { selected = null }
    }
}

private suspend fun resolvePlatformLink(
    context: Context,
    session: SongShareSession,
    target: StreamingPlatform,
): ResolvedLink = withContext(Dispatchers.IO) {
    val artistLine = session.song.artists.joinToString(", ") { it.name }.ifBlank { null }
    fun directHit(url: String, via: String, resolver: String) = ResolvedLink(
        platform = target,
        url = url,
        title = session.song.title,
        artist = artistLine,
        exact = true,
        via = via,
        resolver = resolver,
    )

    val currentLink = withContext(Dispatchers.Main) { session.link }

    // 1. Instant hit when the song's current link already points to the target platform
    if (currentLink != null && ServiceLinkResolver.platformOf(currentLink) == target) {
        return@withContext directHit(currentLink, via = "direct", resolver = target.label)
    }

    // 2. Instant YouTube Music hit for tracks that already carry a real YouTube video ID
    if (target == StreamingPlatform.YOUTUBE_MUSIC) {
        ServiceLinkResolver.youtubeFallback(session.song)?.let { ytUrl ->
            return@withContext directHit(ytUrl, via = "direct", resolver = target.label)
        }
    }

    // 3. Direct native pack lookup for Spotify, SoundCloud and Apple Music
    val nativeServiceId = when (target) {
        StreamingPlatform.SPOTIFY -> ServiceIds.SPOTIFY
        StreamingPlatform.SOUNDCLOUD -> ServiceIds.SOUNDCLOUD
        StreamingPlatform.APPLE_MUSIC -> ServiceIds.APPLE_MUSIC
        else -> null
    }
    if (nativeServiceId != null && ServiceIntegrationBackend.isInstalled(nativeServiceId)) {
        ServiceLinkResolver.resolveLinkFor(nativeServiceId, session.song)?.let { url ->
            return@withContext directHit(url, via = "module", resolver = target.label)
        }
    }

    // 4. Cross-platform lookup through configured resolvers (Kurl / custom endpoints)
    val seedUrl = currentLink
        ?: ServiceLinkResolver.resolvePreferredSongLink(context, session.song)?.also { resolved ->
            withContext(Dispatchers.Main) {
                session.link = resolved
                session.linkProvider = ServiceLinkResolver.providerDisplayName(resolved)
            }
        }

    if (seedUrl != null && ServiceLinkResolver.platformOf(seedUrl) == target) {
        return@withContext directHit(seedUrl, via = "direct", resolver = target.label)
    }

    var primaryFailure: ResolveFailure? = null
    if (seedUrl != null) {
        try {
            return@withContext LinkResolverService.session(context, seedUrl).resolve(target)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ResolveFailure) {
            primaryFailure = e
        }
    }

    // 5. Retry Kurl with a canonical Spotify link when converting from SoundCloud/non-Spotify sources
    if (ServiceLinkResolver.platformOf(seedUrl) != StreamingPlatform.SPOTIFY &&
        ServiceIntegrationBackend.isInstalled(ServiceIds.SPOTIFY)
    ) {
        val spotifySeed = ServiceLinkResolver.resolveLinkFor(ServiceIds.SPOTIFY, session.song)
        if (spotifySeed != null && spotifySeed != seedUrl) {
            if (target == StreamingPlatform.SPOTIFY) {
                return@withContext directHit(spotifySeed, via = "module", resolver = target.label)
            }
            try {
                return@withContext LinkResolverService.session(context, spotifySeed).resolve(target)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ResolveFailure) {
                if (primaryFailure == null) primaryFailure = e
            }
        }
    }

    // 6. Anonymous YouTube Music search fallback when targeting YouTube Music from a Spotify/SoundCloud track
    if (target == StreamingPlatform.YOUTUBE_MUSIC) {
        ServiceLinkResolver.resolveYouTubeMusicLink(session.song)?.let { ytUrl ->
            return@withContext directHit(ytUrl, via = "search", resolver = target.label)
        }
    }

    throw primaryFailure ?: ResolveFailure(
        listOf(ResolveAttempt(target.label, ResolveException.Kind.NOT_FOUND, "No source link available")),
    )
}

// the same grey pill the other share and sort sheets use
@Composable
private fun PillRow(text: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MenuRowSurface)
            .clickable(interactionSource = interaction, indication = RemoteFocus, onClick = onClick)
            .padding(horizontal = 16.dp),
    ) {
        Text(text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

private fun failureMessage(context: Context, failure: ResolveFailure, target: StreamingPlatform): String = when {
    failure.attempts.isEmpty() -> context.getString(R.string.streaming_share_no_resolver)
    failure.attempts.all { it.kind == ResolveException.Kind.NETWORK } -> context.getString(R.string.streaming_share_offline)
    else -> context.getString(R.string.streaming_share_not_found, target.label)
}

private fun copyLink(context: Context, link: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.final_clipboard_streaming_link), link))
}

private fun openLink(context: Context, link: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private fun shareLink(context: Context, link: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, link)
    }
    runCatching {
        context.startActivity(
            Intent.createChooser(send, context.getString(R.string.streaming_share_chooser)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
