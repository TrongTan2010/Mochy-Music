// NativePearLook.kt
// Built-in optical Liquid Glass, drop-of-glass popups, and glass-lens controls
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
import com.mochyy.mochymusic.constants.NativeGlassBlurKey
import com.mochyy.mochymusic.constants.NativeGlassButtonsKey
import com.mochyy.mochymusic.constants.NativeGlassControlsKey
import com.mochyy.mochymusic.constants.NativeGlassPopupsKey
import com.mochyy.mochymusic.constants.NativeGlassRefractionKey
import com.mochyy.mochymusic.constants.NativeLiquidGlassKey
import com.mochyy.mochymusic.constants.NativeLiquidnessKey
import com.mochyy.mochymusic.constants.NativePopupGrowKey
import com.mochyy.mochymusic.ui.component.LiquidGlassEngine
import kotlin.math.abs

internal object NativePearLook {
    const val DefaultLiquidGlass = true
    const val DefaultRefraction = LiquidGlassEngine.DefaultRefraction
    const val DefaultBlur = LiquidGlassEngine.DefaultBlur
    const val DefaultGlassButtons = true
    const val DefaultGlassPopups = true
    val DefaultPopupGrow = PopupGrow.Source
    const val DefaultGlassControls = true

    var liquidGlass by mutableStateOf(DefaultLiquidGlass)
        private set
    var refraction by mutableFloatStateOf(DefaultRefraction)
        private set
    var glassBlur by mutableFloatStateOf(DefaultBlur)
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

    private var cachedSwitch: SkinSwitch by mutableStateOf(buildSwitch(DefaultRefraction))
    private var cachedSlider: SkinSlider by mutableStateOf(buildSlider(DefaultRefraction))
    private var cachedSegments: SkinSegments by mutableStateOf(buildSegments(DefaultRefraction))
    private var cachedPress: GlassPress by mutableStateOf(buildPress(DefaultRefraction))
    private var cachedSheet: ActiveSheet? by mutableStateOf(buildSheet(DefaultGlassPopups, DefaultPopupGrow, DefaultRefraction, DefaultBlur))

    val sheet: ActiveSheet? get() = cachedSheet
    val press: GlassPress? get() = if (liquidGlass && (glassButtons || glassPopups)) cachedPress else null
    val switch: SkinSwitch? get() = if (glassControls) cachedSwitch else null
    val slider: SkinSlider? get() = if (glassControls) cachedSlider else null
    val segments: SkinSegments? get() = if (glassControls) cachedSegments else null

    fun sync(prefs: Preferences) {
        val nextLiquid = prefs[NativeLiquidGlassKey] ?: DefaultLiquidGlass
        val legacy = prefs[NativeLiquidnessKey]
        val nextRefraction = (prefs[NativeGlassRefractionKey] ?: legacy ?: DefaultRefraction).coerceIn(0f, 1f)
        val nextBlur = (prefs[NativeGlassBlurKey] ?: legacy?.let { migrateLegacyBlur(it) } ?: DefaultBlur).coerceIn(0f, 1f)
        val nextButtons = prefs[NativeGlassButtonsKey] ?: DefaultGlassButtons
        val nextPopups = prefs[NativeGlassPopupsKey] ?: DefaultGlassPopups
        val nextGrow = parsePopupGrow(prefs[NativePopupGrowKey])
        val nextControls = prefs[NativeGlassControlsKey] ?: DefaultGlassControls

        val refChanged = abs(nextRefraction - refraction) > 0.01f
        val blurChanged = abs(nextBlur - glassBlur) > 0.01f
        val sheetChanged = nextPopups != glassPopups || nextGrow != popupGrow || refChanged || blurChanged

        liquidGlass = nextLiquid
        refraction = nextRefraction
        glassBlur = nextBlur
        glassButtons = nextButtons
        glassPopups = nextPopups
        popupGrow = nextGrow
        glassControls = nextControls

        if (refChanged) {
            cachedSwitch = buildSwitch(nextRefraction)
            cachedSlider = buildSlider(nextRefraction)
            cachedSegments = buildSegments(nextRefraction)
            cachedPress = buildPress(nextRefraction)
        }
        if (sheetChanged) {
            cachedSheet = buildSheet(nextPopups, nextGrow, nextRefraction, nextBlur)
        }
    }

    internal fun migrateLegacyBlur(legacyLiquidness: Float): Float =
        (1f - legacyLiquidness.coerceIn(0f, 1f) * 0.82f).coerceIn(0.10f, 0.90f)

    fun parsePopupGrow(raw: String?): PopupGrow = when (raw?.lowercase()) {
        "scale" -> PopupGrow.Scale
        "fade" -> PopupGrow.Fade
        else -> PopupGrow.Source
    }

    private fun buildPress(ref: Float): GlassPress {
        val t = ref.coerceIn(0f, 1f)
        return GlassPress(
            swell = 0.09f + 0.09f * t,
            light = 0.34f + 0.24f * t,
            lamp = 0.11f + 0.09f * t,
            condition = null,
        )
    }

    private fun buildSwitch(ref: Float): SkinSwitch {
        val t = ref.coerceIn(0f, 1f)
        return SkinSwitch(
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
            swell = 1.24f + 0.30f * t,
            clear = 0.65f + 0.35f * t,
            lens = true,
            mark = SwitchMark.Line,
            stiffness = 420f,
            damping = 0.72f,
        )
    }

    private fun buildSlider(ref: Float): SkinSlider {
        val t = ref.coerceIn(0f, 1f)
        return SkinSlider(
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
            swell = 1.18f + 0.20f * t,
            clear = 0.50f + 0.32f * t,
        )
    }

    private fun buildSegments(ref: Float): SkinSegments {
        val t = ref.coerceIn(0f, 1f)
        return SkinSegments(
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
            borderColor = SkinColor.Fixed(Color(0x28FFFFFF)),
            shadow = 0.22f + 0.12f * t,
            lens = true,
        )
    }

    private fun buildSheet(enabled: Boolean, grow: PopupGrow, ref: Float, blur: Float): ActiveSheet? {
        if (!enabled) return null
        val r = ref.coerceIn(0f, 1f)
        val b = blur.coerceIn(0f, 1f)
        val blurDp = 10f + 18f * b
        val stretch = 0.24f + 0.62f * r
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
            rim = SkinColor.Fixed(Color(0x22FFFFFF)),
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
