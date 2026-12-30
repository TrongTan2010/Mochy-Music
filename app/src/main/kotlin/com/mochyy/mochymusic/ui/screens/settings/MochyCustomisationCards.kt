// MochyCustomisationCards.kt

package com.mochyy.mochymusic.ui.screens.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.AppLookAutoLayoutKey
import com.mochyy.mochymusic.constants.AppUiLook
import com.mochyy.mochymusic.constants.DefaultHomeSourceKey
import com.mochyy.mochymusic.constants.HomeSourceAccentKey
import com.mochyy.mochymusic.constants.MiniCapsuleGlassKey
import com.mochyy.mochymusic.constants.MiniCapsuleGlassLevel
import com.mochyy.mochymusic.constants.MiniCapsuleSideArcsKey
import com.mochyy.mochymusic.constants.MiniCapsuleSize
import com.mochyy.mochymusic.constants.MiniCapsuleSizeKey
import com.mochyy.mochymusic.constants.MiniCollapsedMode
import com.mochyy.mochymusic.constants.MiniPlayerShowLikeKey
import com.mochyy.mochymusic.constants.MiniPlayerShowNextKey
import com.mochyy.mochymusic.constants.MiniPlayerStyle
import com.mochyy.mochymusic.constants.ShowHomeRewrapBannerKey
import com.mochyy.mochymusic.constants.ShowHomeSourceSwitcherKey
import com.mochyy.mochymusic.ui.screens.audiolab.LabCard
import com.mochyy.mochymusic.ui.screens.audiolab.LabColors
import com.mochyy.mochymusic.ui.screens.audiolab.LabToggleRow
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference
import com.mochyy.mochymusic.viewmodels.HomeViewModel
import java.util.Locale

internal const val AppLookHighlightKey = "App UI looks"
internal const val MiniPlayerHighlightKey = "Mini player styles"
internal const val SeasonalEffectsHighlightKey = "Seasonal effects"

internal fun customVi(): Boolean = Locale.getDefault().language.equals("vi", ignoreCase = true)

internal fun appUiLookLabel(look: AppUiLook): String = if (customVi()) {
    when (look) {
        AppUiLook.MOCHY -> "Mochy Liquid"
        AppUiLook.APPLE_MUSIC -> "Apple Music"
        AppUiLook.SPOTIFY -> "Spotify"
        AppUiLook.YOUTUBE_MUSIC -> "YouTube Music"
        AppUiLook.SOUNDCLOUD -> "SoundCloud"
        AppUiLook.TIDAL_HIFI -> "TIDAL HiFi"
    }
} else {
    when (look) {
        AppUiLook.MOCHY -> "Mochy Liquid"
        AppUiLook.APPLE_MUSIC -> "Apple Music"
        AppUiLook.SPOTIFY -> "Spotify"
        AppUiLook.YOUTUBE_MUSIC -> "YouTube Music"
        AppUiLook.SOUNDCLOUD -> "SoundCloud"
        AppUiLook.TIDAL_HIFI -> "TIDAL HiFi"
    }
}

@Composable
internal fun AppUiLookPreview(
    look: AppUiLook,
    modifier: Modifier = Modifier,
) {
    val accent = Color(look.accentHex)
    val bg = Color(look.bgHex)
    val card = Color(look.cardHex)
    val coverCorner = (look.defaultCoverRadius * 0.45f).coerceIn(3f, 10f).dp
    val phoneShape = RoundedCornerShape(18.dp)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(phoneShape)
                .background(bg)
                .border(1.dp, accent.copy(alpha = if (look == AppUiLook.MOCHY) 0.22f else 0.50f), phoneShape)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                // Brand top bar mockup
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(accent),
                        )
                        Box(
                            modifier = Modifier
                                .width(52.dp)
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.88f)),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(card),
                    )
                }

                // Signature Home layout per platform
                when (look) {
                    AppUiLook.SPOTIFY -> {
                        // Spotify 2-col Hop In grid
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(2) { rowIdx ->
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                                    repeat(2) { colIdx ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(19.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(card),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(19.dp)
                                                    .background(
                                                        if (rowIdx == 0 && colIdx == 0) accent.copy(alpha = 0.85f)
                                                        else Color.White.copy(alpha = 0.16f),
                                                    ),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 5.dp)
                                                    .height(4.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.70f)),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    AppUiLook.APPLE_MUSIC, AppUiLook.SOUNDCLOUD -> {
                        // Apple Music / SoundCloud featured cards row
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            repeat(3) { idx ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .clip(RoundedCornerShape(coverCorner))
                                        .background(
                                            if (idx == 0) Brush.linearGradient(listOf(accent.copy(alpha = 0.82f), card))
                                            else Brush.linearGradient(listOf(card, Color.White.copy(alpha = 0.08f))),
                                        ),
                                )
                            }
                        }
                    }
                    else -> {
                        // Hero + row (Mochy, YTM, TIDAL)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .clip(RoundedCornerShape(coverCorner))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(accent.copy(alpha = 0.42f), card),
                                    ),
                                )
                                .border(0.6.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(coverCorner)),
                        )
                    }
                }

                Spacer(Modifier.weight(1f))

                // Miniature Mini Player bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .clip(RoundedCornerShape(50))
                        .background(card)
                        .border(0.6.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(50)),
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 8.dp, vertical = 1.dp)
                            .fillMaxWidth(0.55f)
                            .height(1.8.dp)
                            .clip(CircleShape)
                            .background(accent),
                    )
                }

                // Miniature Bottom Nav Bar with active tab in platform accent
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.08f)),
                ) {
                    repeat(4) { idx ->
                        Box(
                            modifier = Modifier
                                .size(if (idx == 0) 7.dp else 5.dp)
                                .clip(CircleShape)
                                .background(if (idx == 0) accent else Color.White.copy(alpha = 0.35f)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AppLookAutoLayoutCard(
    modifier: Modifier = Modifier,
) {
    val vi = customVi()
    val (autoLayout, setAutoLayout) = rememberPreference(AppLookAutoLayoutKey, true)
    LabCard(padding = 16.dp, modifier = modifier) {
        LabToggleRow(
            title = if (vi) "Tự đồng bộ bố cục (Trang chủ, Mini Player, Bo góc)" else "Auto-apply layout preset (Home, Mini Player, Rounding)",
            checked = autoLayout,
            onCheckedChange = setAutoLayout,
        )
    }
}

internal fun miniPlayerStyleLabel(style: MiniPlayerStyle): String = if (customVi()) {
    when (style) {
        MiniPlayerStyle.COLOROS_CAPSULE -> "ColorOS 17"
        MiniPlayerStyle.APPLE_MUSIC -> "Apple Music"
        MiniPlayerStyle.SPOTIFY_BAR -> "Spotify Bar"
        MiniPlayerStyle.YOUTUBE_MUSIC_BAR -> "YouTube Music"
        MiniPlayerStyle.DYNAMIC_ISLAND -> "Dynamic Island"
        MiniPlayerStyle.VINYL_SPIN -> "Đĩa Vinyl xoay"
        MiniPlayerStyle.PROGRESS_FILL -> "Tiến độ toàn thanh"
        MiniPlayerStyle.MINIMAL_OLED -> "OLED Tối giản"
    }
} else {
    when (style) {
        MiniPlayerStyle.COLOROS_CAPSULE -> "ColorOS 17"
        MiniPlayerStyle.APPLE_MUSIC -> "Apple Music"
        MiniPlayerStyle.SPOTIFY_BAR -> "Spotify Bar"
        MiniPlayerStyle.YOUTUBE_MUSIC_BAR -> "YouTube Music"
        MiniPlayerStyle.DYNAMIC_ISLAND -> "Dynamic Island"
        MiniPlayerStyle.VINYL_SPIN -> "Vinyl Disc"
        MiniPlayerStyle.PROGRESS_FILL -> "Progress Fill"
        MiniPlayerStyle.MINIMAL_OLED -> "Minimal OLED"
    }
}

internal fun miniCapsuleSizeLabel(size: MiniCapsuleSize): String = if (customVi()) {
    when (size) {
        MiniCapsuleSize.COMPACT -> "Nhỏ gọn"
        MiniCapsuleSize.MEDIUM -> "Vừa"
        MiniCapsuleSize.LARGE -> "To rõ"
    }
} else {
    when (size) {
        MiniCapsuleSize.COMPACT -> "Compact"
        MiniCapsuleSize.MEDIUM -> "Medium"
        MiniCapsuleSize.LARGE -> "Large"
    }
}

internal fun miniCapsuleGlassLabel(level: MiniCapsuleGlassLevel): String = if (customVi()) {
    when (level) {
        MiniCapsuleGlassLevel.SUBTLE -> "Tối giản"
        MiniCapsuleGlassLevel.BALANCED -> "Vừa"
        MiniCapsuleGlassLevel.FROSTED -> "Kính mờ đậm"
    }
} else {
    when (level) {
        MiniCapsuleGlassLevel.SUBTLE -> "Subtle"
        MiniCapsuleGlassLevel.BALANCED -> "Balanced"
        MiniCapsuleGlassLevel.FROSTED -> "Deep glass"
    }
}

@Composable
internal fun MiniPlayerStylePreview(
    style: MiniPlayerStyle,
    modifier: Modifier = Modifier,
) {
    val pillShape = when (style) {
        MiniPlayerStyle.APPLE_MUSIC -> RoundedCornerShape(12.dp)
        MiniPlayerStyle.SPOTIFY_BAR -> RoundedCornerShape(7.dp)
        MiniPlayerStyle.YOUTUBE_MUSIC_BAR -> RoundedCornerShape(2.dp)
        else -> RoundedCornerShape(50)
    }
    val pillBg = when (style) {
        MiniPlayerStyle.COLOROS_CAPSULE -> Brush.horizontalGradient(listOf(Color(0xFF282B32), Color(0xFF1E2026)))
        MiniPlayerStyle.APPLE_MUSIC -> Brush.verticalGradient(listOf(Color(0xFF34343A), Color(0xFF1D1D22)))
        MiniPlayerStyle.SPOTIFY_BAR -> Brush.horizontalGradient(listOf(Color(0xFF1F4733), Color(0xFF163224)))
        MiniPlayerStyle.YOUTUBE_MUSIC_BAR -> Brush.horizontalGradient(listOf(Color(0xFF212121), Color(0xFF212121)))
        MiniPlayerStyle.DYNAMIC_ISLAND -> Brush.horizontalGradient(listOf(Color.Black, Color.Black))
        MiniPlayerStyle.VINYL_SPIN -> Brush.horizontalGradient(listOf(Color(0xFF1A1714), Color(0xFF2B2219)))
        MiniPlayerStyle.PROGRESS_FILL -> Brush.horizontalGradient(listOf(Color(0xFF23262E), Color(0xFF1A1C22)))
        MiniPlayerStyle.MINIMAL_OLED -> Brush.horizontalGradient(listOf(Color(0xFF060608), Color(0xFF060608)))
    }
    val borderCol = when (style) {
        MiniPlayerStyle.COLOROS_CAPSULE -> Color.White.copy(alpha = 0.24f)
        MiniPlayerStyle.APPLE_MUSIC -> Color.White.copy(alpha = 0.28f)
        MiniPlayerStyle.SPOTIFY_BAR -> Color(0xFF1DB954).copy(alpha = 0.35f)
        MiniPlayerStyle.YOUTUBE_MUSIC_BAR -> Color.White.copy(alpha = 0.10f)
        MiniPlayerStyle.DYNAMIC_ISLAND -> Color.White.copy(alpha = 0.16f)
        MiniPlayerStyle.VINYL_SPIN -> Color(0xFFE6C27A).copy(alpha = 0.45f)
        MiniPlayerStyle.PROGRESS_FILL -> Color.White.copy(alpha = 0.22f)
        MiniPlayerStyle.MINIMAL_OLED -> Color.White.copy(alpha = 0.20f)
    }
    val accentCol = when (style) {
        MiniPlayerStyle.COLOROS_CAPSULE -> Color(0xFF1DB954)
        MiniPlayerStyle.APPLE_MUSIC -> Color(0xFFFA2D48)
        MiniPlayerStyle.SPOTIFY_BAR -> Color(0xFF1DB954)
        MiniPlayerStyle.YOUTUBE_MUSIC_BAR -> Color(0xFFFF0033)
        MiniPlayerStyle.DYNAMIC_ISLAND -> Color.White
        MiniPlayerStyle.VINYL_SPIN -> Color(0xFFE6C27A)
        MiniPlayerStyle.PROGRESS_FILL -> Color(0xFF8AB4F8)
        MiniPlayerStyle.MINIMAL_OLED -> Color.White
    }
    val coverShape = when (style) {
        MiniPlayerStyle.APPLE_MUSIC -> RoundedCornerShape(7.dp)
        MiniPlayerStyle.SPOTIFY_BAR -> RoundedCornerShape(5.dp)
        MiniPlayerStyle.YOUTUBE_MUSIC_BAR -> RoundedCornerShape(3.dp)
        else -> CircleShape
    }
    val orbShape = when (style) {
        MiniPlayerStyle.APPLE_MUSIC -> RoundedCornerShape(8.dp)
        MiniPlayerStyle.SPOTIFY_BAR -> RoundedCornerShape(6.dp)
        MiniPlayerStyle.YOUTUBE_MUSIC_BAR -> RoundedCornerShape(4.dp)
        else -> CircleShape
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = if (style == MiniPlayerStyle.YOUTUBE_MUSIC_BAR) 4.dp else 12.dp, vertical = 10.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
            // Miniature expanded Mini Player preview reflecting real shape & architecture
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (style == MiniPlayerStyle.DYNAMIC_ISLAND) 0.88f else 1f)
                    .height(44.dp)
                    .clip(pillShape)
                    .background(pillBg)
                    .border(1.dp, borderCol, pillShape),
            ) {
                if (style == MiniPlayerStyle.PROGRESS_FILL) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(0.62f)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        accentCol.copy(alpha = 0.16f),
                                        accentCol.copy(alpha = 0.34f),
                                    ),
                                ),
                            ),
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(coverShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(accentCol.copy(alpha = 0.85f), Color(0xFF2A2D36)),
                                ),
                            )
                            .border(0.8.dp, Color.White.copy(alpha = 0.30f), coverShape),
                    ) {
                        if (style == MiniPlayerStyle.VINYL_SPIN) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF12100E))
                                    .border(0.7.dp, Color(0xFFE6C27A), CircleShape),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.78f)
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.88f)),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.48f)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.42f)),
                        )
                    }
                    Icon(
                        painter = painterResource(R.drawable.pause),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                    Icon(
                        painter = painterResource(R.drawable.skip_next),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.82f),
                        modifier = Modifier.size(14.dp),
                    )
                }
                if (style != MiniPlayerStyle.PROGRESS_FILL && style != MiniPlayerStyle.APPLE_MUSIC) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(
                                horizontal = if (style == MiniPlayerStyle.YOUTUBE_MUSIC_BAR) 0.dp else 10.dp,
                                vertical = 1.dp,
                            )
                            .fillMaxWidth(0.58f)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(
                                if (style == MiniPlayerStyle.SPOTIFY_BAR) Color.White.copy(alpha = 0.92f)
                                else accentCol.copy(alpha = 0.92f),
                            ),
                    )
                }
            }

            // Miniature scroll-collapsed preview matching the REAL collapsed architecture of each style
            when (style.collapsedMode) {
                MiniCollapsedMode.THREE_PIECE_ORBS -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .drawBehind {
                                if (!style.usesColorOsArcs) return@drawBehind
                                val pillW = size.width * 0.56f
                                val pillH = 26.dp.toPx()
                                val left = (size.width - pillW) / 2f
                                val top = (size.height - pillH) / 2f
                                val r = pillH / 2f + 4.dp.toPx()
                                val cy = top + pillH / 2f
                                val arcSize = Size(r * 2f, r * 2f)
                                val stroke = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round)
                                val arcColor = Color.White.copy(alpha = 0.50f)
                                drawArc(arcColor, 156f, 48f, false, Offset(left + pillH / 2f - r, cy - r), arcSize, style = stroke)
                                drawArc(arcColor, -24f, 48f, false, Offset(left + pillW - pillH / 2f - r, cy - r), arcSize, style = stroke)
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(orbShape)
                                .background(Color.White.copy(alpha = 0.12f))
                                .border(0.8.dp, borderCol, orbShape),
                        )
                        Box(
                            modifier = Modifier
                                .width(100.dp)
                                .height(26.dp)
                                .clip(pillShape)
                                .background(pillBg)
                                .border(0.9.dp, borderCol, pillShape),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxSize().padding(horizontal = 5.dp),
                            ) {
                                Box(Modifier.size(16.dp).clip(coverShape).background(accentCol.copy(alpha = 0.80f)))
                                Box(Modifier.width(34.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.78f)))
                                Box(Modifier.size(14.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)))
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(orbShape)
                                .background(Color.White.copy(alpha = 0.12f))
                                .border(0.8.dp, borderCol, orbShape),
                        )
                    }
                }
                MiniCollapsedMode.TWO_PIECE_WIDE -> {
                    // Apple Music iOS 26 / Vinyl / Progress: compact left tab trigger + wide spacious bar
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(orbShape)
                                .background(Color.White.copy(alpha = 0.12f))
                                .border(0.8.dp, borderCol, orbShape),
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(26.dp)
                                .clip(pillShape)
                                .background(pillBg)
                                .border(0.9.dp, borderCol, pillShape),
                        ) {
                            if (style == MiniPlayerStyle.PROGRESS_FILL) {
                                Box(Modifier.fillMaxHeight().fillMaxWidth(0.62f).background(accentCol.copy(alpha = 0.28f)))
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                            ) {
                                Box(Modifier.size(16.dp).clip(coverShape).background(accentCol.copy(alpha = 0.80f)))
                                Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.78f)))
                                Icon(painterResource(R.drawable.pause), null, tint = Color.White, modifier = Modifier.size(11.dp))
                                Icon(painterResource(R.drawable.skip_next), null, tint = Color.White.copy(alpha = 0.80f), modifier = Modifier.size(11.dp))
                            }
                        }
                    }
                }
                MiniCollapsedMode.FULL_WIDTH_BAR, MiniCollapsedMode.EDGE_TO_EDGE_BAR -> {
                    // Spotify Full-Width / YouTube Music Edge-to-Edge: zero side orbs
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .clip(pillShape)
                            .background(pillBg)
                            .border(0.8.dp, borderCol, pillShape),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                        ) {
                            Box(Modifier.size(16.dp).clip(coverShape).background(accentCol.copy(alpha = 0.80f)))
                            Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.80f)))
                            Icon(painterResource(R.drawable.pause), null, tint = Color.White, modifier = Modifier.size(11.dp))
                            Icon(painterResource(R.drawable.skip_next), null, tint = Color.White.copy(alpha = 0.80f), modifier = Modifier.size(11.dp))
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth(0.58f)
                                .height(2.dp)
                                .background(if (style == MiniPlayerStyle.SPOTIFY_BAR) Color.White else accentCol),
                        )
                    }
                }
                MiniCollapsedMode.CENTERED_ISLAND -> {
                    // Dynamic Island / Minimal OLED: centered floating pill, zero side orbs
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (style == MiniPlayerStyle.DYNAMIC_ISLAND) 0.68f else 0.80f)
                            .height(26.dp)
                            .clip(pillShape)
                            .background(pillBg)
                            .border(0.9.dp, borderCol, pillShape),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                        ) {
                            Box(Modifier.size(16.dp).clip(CircleShape).background(accentCol.copy(alpha = 0.80f)))
                            Box(Modifier.width(36.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.78f)))
                            Icon(painterResource(R.drawable.pause), null, tint = Color.White, modifier = Modifier.size(11.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SegmentedChoiceStrip(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(4.dp),
    ) {
        options.forEachIndexed { idx, label ->
            val active = idx == selectedIndex
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (active) Color.White else Color.Transparent)
                    .then(
                        if (!active) Modifier.border(0.5.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                        else Modifier
                    )
                    .clickable { onSelect(idx) }
                    .padding(vertical = 8.dp, horizontal = 6.dp),
            ) {
                Text(
                    text = label,
                    color = if (active) Color.Black else Color.White.copy(alpha = 0.78f),
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Home & Sources customization card inside Customise > Home */
@Composable
internal fun HomeSourcesCustomiseCard(
    modifier: Modifier = Modifier,
) {
    val vi = customVi()
    val (defaultSourceId, setDefaultSourceId) = rememberPreference(DefaultHomeSourceKey, HomeViewModel.QuickHomeSource.YOUTUBE.id)
    val (showSwitcher, setShowSwitcher) = rememberPreference(ShowHomeSourceSwitcherKey, true)
    val (showRewrapBanner, setShowRewrapBanner) = rememberPreference(ShowHomeRewrapBannerKey, true)
    val (sourceAccent, setSourceAccent) = rememberPreference(HomeSourceAccentKey, true)
    val sources = HomeViewModel.QuickHomeSource.entries
    val selectedSourceIdx = sources.indexOfFirst { it.id == defaultSourceId }.coerceAtLeast(0)

    LabCard(padding = 18.dp, modifier = modifier) {
        Text(
            text = if (vi) "Trang chủ & Nguồn nhạc" else "Home & Sources",
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 19.sp,
            letterSpacing = (-0.02).em,
            color = LabColors.Primary,
        )
        Text(
            text = if (vi) {
                "Chọn tab mở mặc định, thanh chuyển nguồn, banner Rewrap và màu nhấn."
            } else {
                "Pick default startup tab, source switcher, Rewrap banner, and accent tint."
            },
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            color = LabColors.Secondary,
            modifier = Modifier.padding(top = 2.dp),
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = if (vi) "Tab mặc định khi mở app" else "Default startup tab",
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            color = LabColors.Primary,
        )
        Spacer(Modifier.height(8.dp))
        SegmentedChoiceStrip(
            options = sources.map { it.label },
            selectedIndex = selectedSourceIdx,
            onSelect = { idx -> setDefaultSourceId(sources[idx].id) },
        )
        Spacer(Modifier.height(10.dp))
        LabToggleRow(
            title = if (vi) "Hiện thanh chuyển YT / SoundCloud / Spotify" else "Show source switcher bar",
            checked = showSwitcher,
            onCheckedChange = setShowSwitcher,
        )
        LabToggleRow(
            title = if (vi) "Hiện banner Rewrap trên Trang chủ" else "Show Rewrap banner on Home",
            checked = showRewrapBanner,
            onCheckedChange = setShowRewrapBanner,
        )
        LabToggleRow(
            title = if (vi) "Màu nhấn theo từng nguồn nhạc" else "Color accents per source",
            checked = sourceAccent,
            onCheckedChange = setSourceAccent,
        )
    }
}

/** ColorOS 17 Mini Player & Capsule customization card inside Customise > Mini Player */
@Composable
internal fun MiniPlayerCustomiseCard(
    modifier: Modifier = Modifier,
) {
    val vi = customVi()
    val (capsuleSize, setCapsuleSize) = rememberEnumPreference(MiniCapsuleSizeKey, defaultValue = MiniCapsuleSize.MEDIUM)
    val (sideArcs, setSideArcs) = rememberPreference(MiniCapsuleSideArcsKey, true)
    val (glassLevel, setGlassLevel) = rememberEnumPreference(MiniCapsuleGlassKey, defaultValue = MiniCapsuleGlassLevel.BALANCED)
    val (showLike, setShowLike) = rememberPreference(MiniPlayerShowLikeKey, true)
    val (showNext, setShowNext) = rememberPreference(MiniPlayerShowNextKey, true)

    val sizes = MiniCapsuleSize.entries
    val glassLevels = MiniCapsuleGlassLevel.entries

    LabCard(padding = 18.dp, modifier = modifier) {
        Text(
            text = if (vi) "Chi tiết Mini Player & Capsule" else "Mini Player & Capsule Details",
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 19.sp,
            letterSpacing = (-0.02).em,
            color = LabColors.Primary,
        )
        Text(
            text = if (vi) {
                "Tùy chỉnh kích thước khi vuốt xuống, ngoặc cong, độ mờ kính và nút điều khiển."
            } else {
                "Customize scroll-collapsed capsule size, side arcs, frosted glass, and controls."
            },
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            color = LabColors.Secondary,
            modifier = Modifier.padding(top = 2.dp),
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = if (vi) "Kích thước khi vuốt xuống" else "Collapsed capsule size",
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            color = LabColors.Primary,
        )
        Spacer(Modifier.height(8.dp))
        SegmentedChoiceStrip(
            options = sizes.map(::miniCapsuleSizeLabel),
            selectedIndex = sizes.indexOf(capsuleSize).coerceAtLeast(0),
            onSelect = { setCapsuleSize(sizes[it]) },
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = if (vi) "Độ mờ kính & độ sáng viền" else "Frosted glass intensity",
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            color = LabColors.Primary,
        )
        Spacer(Modifier.height(8.dp))
        SegmentedChoiceStrip(
            options = glassLevels.map(::miniCapsuleGlassLabel),
            selectedIndex = glassLevels.indexOf(glassLevel).coerceAtLeast(0),
            onSelect = { setGlassLevel(glassLevels[it]) },
        )
        Spacer(Modifier.height(10.dp))
        LabToggleRow(
            title = if (vi) "Hiện 2 dấu ngoặc cong ( ) hai bên" else "Show side curve arcs ( )",
            checked = sideArcs,
            onCheckedChange = setSideArcs,
        )
        LabToggleRow(
            title = if (vi) "Hiện nút Tim trên Mini Player" else "Show Heart button on Mini Player",
            checked = showLike,
            onCheckedChange = setShowLike,
        )
        LabToggleRow(
            title = if (vi) "Hiện nút Chuyển bài trên Mini Player" else "Show Next button on Mini Player",
            checked = showNext,
            onCheckedChange = setShowNext,
        )
    }
}

/** Built-in Seasonal Effects switch, Google Calendar sync & mode picker inside Customise */
@Composable
internal fun SeasonalEffectsCustomiseCard(
    modifier: Modifier = Modifier,
) {
    val vi = customVi()
    val context = LocalContext.current
    val mode by com.mochyy.mochymusic.ui.holiday.HolidayEngine.mode.collectAsState()
    val effective by com.mochyy.mochymusic.ui.holiday.HolidayEngine.effectiveHoliday.collectAsState()
    val intensity by com.mochyy.mochymusic.ui.holiday.HolidayEngine.intensity.collectAsState()
    val calendarSyncEnabled by com.mochyy.mochymusic.ui.holiday.HolidayEngine.calendarSyncEnabled.collectAsState()
    val calendarSnapshot by com.mochyy.mochymusic.ui.holiday.HolidayEngine.calendarSnapshot.collectAsState()
    val pausedBySystem = com.mochyy.mochymusic.ui.holiday.isSeasonalPausedBySystem()
    val enabled = mode != com.mochyy.mochymusic.ui.holiday.HolidayMode.Off
    val hasCalendarPerm = com.mochyy.mochymusic.ui.holiday.GoogleCalendarHolidaySync.hasCalendarPermission(context)
    val todaySeason = remember(calendarSyncEnabled, calendarSnapshot) {
        val calHoliday = if (calendarSyncEnabled) calendarSnapshot?.activeHoliday else null
        com.mochyy.mochymusic.ui.holiday.HolidayResolver.resolve(
            com.mochyy.mochymusic.ui.holiday.HolidayMode.Auto,
            calendarHoliday = calHoliday,
        )
    }

    LaunchedEffect(calendarSyncEnabled, hasCalendarPerm) {
        if (calendarSyncEnabled && hasCalendarPerm) {
            com.mochyy.mochymusic.ui.holiday.HolidayEngine.refreshCalendar(context)
        }
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            com.mochyy.mochymusic.ui.holiday.HolidayEngine.setCalendarSyncEnabled(context, true)
        } else {
            com.mochyy.mochymusic.ui.holiday.HolidayEngine.setCalendarSyncEnabled(context, false)
        }
    }

    val selectedModeIndex = when (val currentMode = mode) {
        com.mochyy.mochymusic.ui.holiday.HolidayMode.Auto -> 0
        is com.mochyy.mochymusic.ui.holiday.HolidayMode.Force -> when (currentMode.holiday) {
            com.mochyy.mochymusic.ui.holiday.Holiday.CHRISTMAS -> 1
            com.mochyy.mochymusic.ui.holiday.Holiday.NEW_YEAR -> 2
            com.mochyy.mochymusic.ui.holiday.Holiday.TET -> 3
            else -> 0
        }
        com.mochyy.mochymusic.ui.holiday.HolidayMode.Off -> 0
    }

    val calendarSummary = remember(calendarSnapshot, vi) {
        com.mochyy.mochymusic.ui.holiday.GoogleCalendarHolidaySync.formatUpcomingSummary(calendarSnapshot, vi = vi)
    }

    val statusText = when {
        !enabled -> if (vi) "Đang tắt" else "Disabled"
        pausedBySystem -> if (vi) {
            "Đang tạm dừng do bật Tiết kiệm pin hoặc Giảm chuyển động"
        } else {
            "Paused while Battery Saver or Reduced Motion is enabled"
        }
        mode == com.mochyy.mochymusic.ui.holiday.HolidayMode.Auto -> if (vi) {
            val calTag = if (calendarSyncEnabled && calendarSnapshot?.activeEventTitle != null) {
                " · theo Google Lịch: ${calendarSnapshot?.activeEventTitle}"
            } else ""
            "Tự động (hôm nay: ${todaySeason.localizedName(true)}$calTag) · Noel 01/12–29/12 · Tết DL 30/12–02/01 · Tết ÂL 20/01–12/02"
        } else {
            val calTag = if (calendarSyncEnabled && calendarSnapshot?.activeEventTitle != null) {
                " · Google Calendar: ${calendarSnapshot?.activeEventTitle}"
            } else ""
            "Auto (today: ${todaySeason.localizedName(false)}$calTag) · Noel Dec 1–29 · New Year Dec 30–Jan 2 · Tet Jan 20–Feb 12"
        }
        else -> if (vi) {
            "Đang xem thử: ${effective.localizedName(true)} · Noel 01/12–29/12 · Tết DL 30/12–02/01 · Tết ÂL 20/01–12/02"
        } else {
            "Previewing: ${effective.localizedName(false)} · Noel Dec 1–29 · New Year Dec 30–Jan 2 · Tet Jan 20–Feb 12"
        }
    }

    val calendarToggleSubtitle = when {
        calendarSyncEnabled && hasCalendarPerm && calendarSummary != null ->
            if (vi) "Google Lịch: $calendarSummary" else "Google Calendar: $calendarSummary"
        calendarSyncEnabled && hasCalendarPerm ->
            if (vi) "Đã kết nối Google Lịch (không có ngày lễ trong 45 ngày tới)" else "Connected to Google Calendar (no holidays in next 45 days)"
        else ->
            if (vi) "Đọc trực tiếp ngày lễ từ app Google Lịch trên máy (Đêm giao thừa, Tết DL, Tết ÂL, Noel…)" else "Read holiday events directly from your device's Google Calendar app"
    }

    LabCard(padding = 18.dp, modifier = modifier) {
        Text(
            text = if (vi) "Hiệu ứng theo mùa" else "Seasonal effects",
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 19.sp,
            letterSpacing = (-0.02).em,
            color = LabColors.Primary,
        )
        Text(
            text = statusText,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            color = LabColors.Secondary,
            modifier = Modifier.padding(top = 2.dp),
        )
        Spacer(Modifier.height(10.dp))
        LabToggleRow(
            title = if (vi) "Bật hiệu ứng theo mùa (tự đổi theo ngày)" else "Enable seasonal effects (auto by date)",
            checked = enabled,
            onCheckedChange = { on ->
                com.mochyy.mochymusic.ui.holiday.HolidayEngine.setMode(
                    context,
                    if (on) com.mochyy.mochymusic.ui.holiday.HolidayMode.Auto
                    else com.mochyy.mochymusic.ui.holiday.HolidayMode.Off,
                )
            },
        )
        if (enabled) {
            LabToggleRow(
                title = if (vi) "Kết nối Google Lịch" else "Sync with Google Calendar",
                subtitle = calendarToggleSubtitle,
                checked = calendarSyncEnabled && hasCalendarPerm,
                onCheckedChange = { turnOn ->
                    if (!turnOn) {
                        com.mochyy.mochymusic.ui.holiday.HolidayEngine.setCalendarSyncEnabled(context, false)
                    } else if (com.mochyy.mochymusic.ui.holiday.GoogleCalendarHolidaySync.hasCalendarPermission(context)) {
                        com.mochyy.mochymusic.ui.holiday.HolidayEngine.setCalendarSyncEnabled(context, true)
                    } else {
                        calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                    }
                },
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (vi) "Chế độ mùa" else "Season mode",
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = LabColors.Primary,
            )
            Spacer(Modifier.height(8.dp))
            SegmentedChoiceStrip(
                options = if (vi) listOf("Tự động", "Noel", "Tết DL", "Tết ÂL") else listOf("Auto", "Noel", "New Year", "Tet"),
                selectedIndex = selectedModeIndex,
                onSelect = { idx ->
                    val next = when (idx) {
                        1 -> com.mochyy.mochymusic.ui.holiday.HolidayMode.Force(com.mochyy.mochymusic.ui.holiday.Holiday.CHRISTMAS)
                        2 -> com.mochyy.mochymusic.ui.holiday.HolidayMode.Force(com.mochyy.mochymusic.ui.holiday.Holiday.NEW_YEAR)
                        3 -> com.mochyy.mochymusic.ui.holiday.HolidayMode.Force(com.mochyy.mochymusic.ui.holiday.Holiday.TET)
                        else -> com.mochyy.mochymusic.ui.holiday.HolidayMode.Auto
                    }
                    com.mochyy.mochymusic.ui.holiday.HolidayEngine.setMode(context, next)
                },
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (vi) "Mật độ hiệu ứng" else "Effect density",
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = LabColors.Primary,
            )
            Spacer(Modifier.height(8.dp))
            val levels = com.mochyy.mochymusic.ui.holiday.HolidayIntensity.entries
            SegmentedChoiceStrip(
                options = levels.map { it.label(vi) },
                selectedIndex = levels.indexOf(intensity).coerceAtLeast(0),
                onSelect = { idx ->
                    com.mochyy.mochymusic.ui.holiday.HolidayEngine.setIntensity(context, levels[idx])
                },
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (vi) {
                    "Noel: giữ trên mép tuyết để vo & lăn cầu tuyết, ném mạnh vỡ tung hoặc chồng 2 quả thành người tuyết.\nTết DL: pháo hoa giao thừa & năm mới rực rỡ, chạm vùng trống bắn thêm pháo hoa.\nTết ÂL: hoa mai, hoa đào & lá lộc non đọng trên mép ngoài — vuốt qua hất bay lên, chạm vùng trống bắn pháo hoa nhỏ."
                } else {
                    "Noel: hold snow to roll a snowball, throw fast to shatter, or stack 2 balls into a snowman.\nNew Year: festive fireworks across the sky; tap empty space for extra bursts.\nTet: Path-drawn blossoms & spring leaves perch on top rims — swipe to lift, tap empty space for mini fireworks."
                },
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = LabColors.Secondary,
            )
        }
    }
}
