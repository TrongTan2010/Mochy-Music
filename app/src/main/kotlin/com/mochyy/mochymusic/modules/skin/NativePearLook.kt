// NativePearLook.kt
// Built-in Pearmochy-inspired visual & tactile upgrades (liquid glass, drop-of-glass popups, glass-lens controls)
// tuned strictly to Mochy's monochrome OLED design system. Any active external look module cleanly takes precedence.

package com.mochyy.mochymusic.modules.skin

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import com.mochyy.mochymusic.constants.NativeGlassButtonsKey
import com.mochyy.mochymusic.constants.NativeGlassControlsKey
import com.mochyy.mochymusic.constants.NativeGlassPopupsKey
import com.mochyy.mochymusic.constants.NativeLiquidGlassKey
import com.mochyy.mochymusic.constants.NativeLiquidnessKey
import com.mochyy.mochymusic.constants.NativePopupGrowKey

internal object NativePearLook {
    const val DefaultLiquidGlass = true
    const val DefaultLiquidness = 0.78f
    const val DefaultGlassButtons = true
    const val DefaultGlassPopups = true
    val DefaultPopupGrow = PopupGrow.Source
    const val DefaultGlassControls = true

    var liquidGlass by mutableStateOf(DefaultLiquidGlass)
        private set
    var liquidness by mutableFloatStateOf(DefaultLiquidness)
        private set
    var glassButtons by mutableStateOf(DefaultGlassButtons)
        private set
    var glassPopups by mutableStateOf(DefaultGlassPopups)
        private set
    var popupGrow by mutableStateOf(DefaultPopupGrow)
        private set
    var glassControls by mutableStateOf(DefaultGlassControls)
        private set

    private val nativeHostSkin = ModuleSkin(
        moduleId = "mochy-native-glass",
        moduleName = "Mochy",
        players = emptyList(),
        font = null,
        pages = emptyList(),
        files = null,
        base = null,
    )

    private val monochromeSwitch = SkinSwitch(
        width = 56.dp,
        height = 30.dp,
        thumbWidth = 32.dp,
        thumbHeight = 26.dp,
        inset = 2.dp,
        corner = null,
        thumbCorner = null,
        on = SkinColor.Fixed(Color(0xFF30D158)),
        off = SkinColor.Fixed(Color(0x38FFFFFF)),
        thumb = SkinColor.Fixed(Color.White),
        thumbOn = SkinColor.Fixed(Color.White),
        border = 0.dp,
        borderColor = null,
        borderOn = null,
        shadow = 0.32f,
        swell = 1.48f,
        clear = 1.0f,
        lens = true,
        mark = SwitchMark.Line,
        stiffness = 420f,
        damping = 0.72f,
    )

    private val monochromeSlider = SkinSlider(
        track = 6.dp,
        trackHeld = 10.dp,
        corner = null,
        on = SkinColor.Fixed(Color.White),
        off = SkinColor.Fixed(Color(0x33FFFFFF)),
        thumbWidth = 34.dp,
        thumbHeight = 22.dp,
        thumbCorner = null,
        thumb = SkinColor.Fixed(Color.White),
        shadow = 0.32f,
        swell = 1.32f,
        clear = 0.72f,
    )

    private val monochromeSegments = SkinSegments(
        height = 38.dp,
        corner = null,
        inset = 3.dp,
        fill = SkinColor.Fixed(Color(0x1CFFFFFF)),
        pill = SkinColor.Fixed(Color(0x30FFFFFF)),
        ink = SkinColor.Fixed(Color(0xB8FFFFFF)),
        inkOn = SkinColor.Fixed(Color.White),
        size = 14f,
        weight = FontWeight.Medium,
        weightOn = FontWeight.SemiBold,
        border = 0.5.dp,
        borderColor = SkinColor.Fixed(Color(0x24FFFFFF)),
        shadow = 0.25f,
        lens = true,
    )

    private val nativePress = GlassPress(
        swell = 0.14f,
        light = 0.48f,
        lamp = 0.14f,
        condition = null,
    )

    private var cachedSheet: ActiveSheet? by mutableStateOf(buildSheet(DefaultGlassPopups, DefaultPopupGrow, DefaultLiquidness))

    val sheet: ActiveSheet? get() = cachedSheet
    val press: GlassPress? get() = if (liquidGlass && (glassButtons || glassPopups)) nativePress else null
    val switch: SkinSwitch? get() = if (glassControls) monochromeSwitch else null
    val slider: SkinSlider? get() = if (glassControls) monochromeSlider else null
    val segments: SkinSegments? get() = if (glassControls) monochromeSegments else null

    fun sync(prefs: Preferences) {
        val nextLiquid = prefs[NativeLiquidGlassKey] ?: DefaultLiquidGlass
        val nextLevel = (prefs[NativeLiquidnessKey] ?: DefaultLiquidness).coerceIn(0f, 1f)
        val nextButtons = prefs[NativeGlassButtonsKey] ?: DefaultGlassButtons
        val nextPopups = prefs[NativeGlassPopupsKey] ?: DefaultGlassPopups
        val nextGrow = parsePopupGrow(prefs[NativePopupGrowKey])
        val nextControls = prefs[NativeGlassControlsKey] ?: DefaultGlassControls

        val sheetChanged = nextPopups != glassPopups || nextGrow != popupGrow || kotlin.math.abs(nextLevel - liquidness) > 0.01f
        liquidGlass = nextLiquid
        liquidness = nextLevel
        glassButtons = nextButtons
        glassPopups = nextPopups
        popupGrow = nextGrow
        glassControls = nextControls

        if (sheetChanged) {
            cachedSheet = buildSheet(nextPopups, nextGrow, nextLevel)
        }
    }

    fun parsePopupGrow(raw: String?): PopupGrow = when (raw?.lowercase()) {
        "scale" -> PopupGrow.Scale
        "fade" -> PopupGrow.Fade
        else -> PopupGrow.Source
    }

    private fun buildSheet(enabled: Boolean, grow: PopupGrow, level: Float): ActiveSheet? {
        if (!enabled) return null
        val t = level.coerceIn(0f, 1f)
        val blurDp = 24f - 8f * t
        val stretch = 0.30f + 0.52f * t
        val popup = SkinPopup(
            menus = PopupShow.Popup,
            pages = PopupShow.Sheet,
            width = 258.dp,
            pageWidth = 330.dp,
            maxHeight = 0.70f,
            corner = 30.dp,
            margin = 14.dp,
            cover = true,
            gap = 10.dp,
            dim = 0.34f,
            glass = blurDp,
            fill = SkinColor.Fixed(Color(0xCC161618)),
            rim = SkinColor.Fixed(Color(0x1FFFFFFF)),
            shadow = 22.dp,
            grow = grow,
            stiffness = 380f,
            damping = 0.74f,
            rows = SkinPopupRows(
                height = 38.dp,
                padding = 20.dp,
                corner = 18.dp,
                iconAtEnd = false,
                iconSize = 18.dp,
                gap = 12.dp,
                size = 15f,
                weight = FontWeight.Normal,
                ink = SkinColor.Fixed(Color.White),
                press = SkinColor.Fixed(Color(0x28FFFFFF)),
                line = SkinColor.Fixed(Color(0x1AFFFFFF)),
                lineRoom = 16.dp,
                tiles = PopupTiles.Tiles,
                header = PopupHeader.Compact,
                slide = true,
                tileHeight = 46.dp,
            ),
            liquid = stretch,
            held = SkinHeldCard(
                fill = SkinColor.Fixed(Color(0xFF18181A)),
                corner = 28.dp,
                gap = 14.dp,
                padding = 16.dp,
                cover = 88.dp,
                coverCorner = 14.dp,
                dim = 0.50f,
            ),
        )
        val style = SkinSheetStyle(
            surface = SkinColor.Fixed(Color(0xF0141416)),
            rowSurface = SkinColor.Fixed(Color(0xFF1E1E21)),
            ink = SkinColor.Fixed(Color.White),
            corner = 34.dp,
            rowCorner = 18.dp,
            dim = 0.44f,
        )
        return ActiveSheet(
            skin = nativeHostSkin,
            sheet = style,
            values = emptyMap(),
            directPopup = popup,
        )
    }
}
