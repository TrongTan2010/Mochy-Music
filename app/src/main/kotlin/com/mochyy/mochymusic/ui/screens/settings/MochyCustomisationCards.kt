// MochyCustomisationCards.kt

package com.mochyy.mochymusic.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.constants.DefaultHomeSourceKey
import com.mochyy.mochymusic.constants.HomeSourceAccentKey
import com.mochyy.mochymusic.constants.MiniCapsuleGlassKey
import com.mochyy.mochymusic.constants.MiniCapsuleGlassLevel
import com.mochyy.mochymusic.constants.MiniCapsuleSideArcsKey
import com.mochyy.mochymusic.constants.MiniCapsuleSize
import com.mochyy.mochymusic.constants.MiniCapsuleSizeKey
import com.mochyy.mochymusic.constants.MiniPlayerShowLikeKey
import com.mochyy.mochymusic.constants.MiniPlayerShowNextKey
import com.mochyy.mochymusic.constants.ShowHomeRewrapBannerKey
import com.mochyy.mochymusic.constants.ShowHomeSourceSwitcherKey
import com.mochyy.mochymusic.ui.screens.audiolab.LabCard
import com.mochyy.mochymusic.ui.screens.audiolab.LabColors
import com.mochyy.mochymusic.ui.screens.audiolab.LabToggleRow
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference
import com.mochyy.mochymusic.viewmodels.HomeViewModel
import java.util.Locale

internal fun customVi(): Boolean = Locale.getDefault().language.equals("vi", ignoreCase = true)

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

/** Home & Sources customization card used in Customise > Home and Edit Home sheet */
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

/** ColorOS 17 Mini Player & Capsule customization card used in Customise > Bottom Bar */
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
            text = if (vi) "Mini Player & Capsule ColorOS 17" else "Mini Player & ColorOS 17 Capsule",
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
