// Theme.kt

package com.mochyy.mochymusic.ui.theme

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.mochyy.mochymusic.constants.AppUiLook
import com.mochyy.mochymusic.constants.AppUiLookKey
import com.mochyy.mochymusic.constants.BounceIntensity
import com.mochyy.mochymusic.constants.BounceIntensityKey
import com.mochyy.mochymusic.utils.rememberEnumPreference
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.rememberDynamicColorScheme
import com.materialkolor.score.Score
import com.mochyy.mochymusic.modules.skin.ActiveSkin
import com.mochyy.mochymusic.modules.skin.ActiveTheme
import com.mochyy.mochymusic.ui.component.FlickerTap
import com.mochyy.mochymusic.ui.component.SpringOverscrollFactory
import com.mochyy.mochymusic.ui.component.SpringPressIndication
import com.mochyy.mochymusic.ui.utils.AppMotion

val DefaultThemeColor = Color(0xFF8E8E8E)

val LocalAppUiLook = compositionLocalOf { AppUiLook.MOCHY }

fun AppUiLook.accentColor(): Color = Color(accentHex)
fun AppUiLook.bgColor(): Color = Color(bgHex)
fun AppUiLook.surfaceColor(): Color = Color(surfaceHex)
fun AppUiLook.cardColor(): Color = Color(cardHex)

// mochy renders dark only, the light palette was never finished since large parts of the ui hardcode white text and dark glass so on a light mode phone the app looked broken rather than light, pinned here as one switch instead of being decided at every call site
const val ForceDarkTheme = true

// hoisted base palettes keep color scheme reference stability across recompositions
private val DarkBaseColorScheme = darkColorScheme(
    primary = Color(0xFFE0E0E0),
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF333333),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFB0B0B0),
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF2C2C2C),
    onSecondaryContainer = Color.White,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1A1A1A),
    onSurfaceVariant = Color.White,
    surfaceTint = Color.Black,
)

private val LightBaseColorScheme = lightColorScheme(
    primary = Color.Black,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E0E0),
    onPrimaryContainer = Color.Black,
    secondary = Color(0xFF333333),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCCCCC),
    onSecondaryContainer = Color.Black,
    background = Color.White,
    onBackground = Color.Black,
    surface = Color.White,
    onSurface = Color.Black,
    surfaceVariant = Color(0xFFF0F0F0),
    onSurfaceVariant = Color.Black,
    surfaceTint = Color.White,
)

@Composable
fun MochyTheme(
    darkTheme: Boolean = ForceDarkTheme,
    pureBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val uiLook by rememberEnumPreference(AppUiLookKey, defaultValue = AppUiLook.MOCHY)
    val baseColorScheme = if (darkTheme) DarkBaseColorScheme else LightBaseColorScheme

    val look = ActiveSkin.theme
    val colorScheme = remember(baseColorScheme, pureBlack, darkTheme, look, uiLook) {
        val looked = if (darkTheme) baseColorScheme.withAppUiLook(uiLook) else baseColorScheme
        if (darkTheme && pureBlack) {
            looked.pureBlack(true)
        } else {
            looked
        }.withLook(look)
    }

    val resolvedFonts = AppFonts.resolvedFonts()
    val typography = remember(resolvedFonts) { appTypography(resolvedFonts) }
    val bounceIntensity by rememberEnumPreference(BounceIntensityKey, defaultValue = BounceIntensity.MEDIUM)
    androidx.compose.runtime.LaunchedEffect(bounceIntensity) {
        AppMotion.bounceIntensity = bounceIntensity
    }
    val effectiveBounce = if (AppMotion.enabled) bounceIntensity else BounceIntensity.OFF
    val density = LocalDensity.current.density
    val defaultOverscrollFactory = LocalOverscrollFactory.current
    val overscrollFactory = remember(effectiveBounce, AppMotion.edgeBounce, density, defaultOverscrollFactory) {
        if (effectiveBounce != BounceIntensity.OFF && AppMotion.edgeBounce) {
            SpringOverscrollFactory(intensity = effectiveBounce, density = density)
        } else {
            defaultOverscrollFactory
        }
    }

    CompositionLocalProvider(
        LocalAppUiLook provides uiLook,
        LocalOverscrollFactory provides overscrollFactory,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = materialShapes(),
        ) {
            // material put its ripple here; look flicker wins first, then app-wide spring press bounce when enabled
            val indication = when {
                look?.flickerPress == true -> FlickerTap
                effectiveBounce != BounceIntensity.OFF -> SpringPressIndication
                else -> LocalIndication.current
            }
            CompositionLocalProvider(LocalIndication provides indication) {
                ProvideTextStyle(value = typography.bodyLarge, content = content)
            }
        }
    }
}

private fun ColorScheme.withAppUiLook(uiLook: AppUiLook): ColorScheme {
    if (uiLook == AppUiLook.MOCHY) return this
    val accent = uiLook.accentColor()
    val bg = uiLook.bgColor()
    val surf = uiLook.surfaceColor()
    val card = uiLook.cardColor()
    val onAccent = if (accent.luminance() > 0.55f) Color.Black else Color.White
    return copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = accent.copy(alpha = 0.22f).compositeOver(card),
        onPrimaryContainer = Color.White,
        secondary = accent.copy(alpha = 0.78f).compositeOver(Color.White),
        secondaryContainer = card,
        onSecondaryContainer = Color.White,
        background = bg,
        surface = surf,
        surfaceVariant = card,
        surfaceContainer = surf,
        surfaceContainerLow = bg,
        surfaceContainerHigh = card,
        surfaceContainerHighest = card,
    )
}

fun Bitmap.extractThemeColor(): Color {
    val colorsToPopulation = Palette.from(this)
        .maximumColorCount(8)
        .generate()
        .swatches
        .associate { it.rgb to it.population }
    val rankedColors = Score.score(colorsToPopulation)
    return Color(rankedColors.first())
}

fun Bitmap.extractGradientColors(): List<Color> {
    val extractedColors = Palette.from(this)
        .maximumColorCount(64)
        .generate()
        .swatches
        .associate { it.rgb to it.population }

    val orderedColors = Score.score(extractedColors, 2, 0xff4285f4.toInt(), true)
        .sortedByDescending { Color(it).luminance() }

    return if (orderedColors.size >= 2)
        listOf(Color(orderedColors[0]), Color(orderedColors[1]))
    else
        listOf(Color(0xFF595959), Color(0xFF0D0D0D))
}

private val DefaultShapes = Shapes()

// material's own cards, sheets, fields and dialogs, with the same rounding as mochy's
@Composable
private fun materialShapes(): Shapes {
    val by = LookShapes.roundness
    return remember(by) {
        if (by == 1f) return@remember DefaultShapes
        Shapes(
            extraSmall = RoundedCornerShape(4.dp),
            small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(12.dp),
            large = RoundedCornerShape(16.dp),
            extraLarge = RoundedCornerShape(28.dp),
        )
    }
}

// a look's theme colours laid over mochy's dark scheme, each one it leaves out stays mochy's
private fun ColorScheme.withLook(look: ActiveTheme?): ColorScheme {
    look ?: return this
    // the locals are named apart from the theme's colours, or the lambdas below would read a local instead of the theme
    val paper = look.color { background } ?: background
    val sheet = look.color { surface } ?: look.color { background } ?: surface
    val text = look.color { ink } ?: onSurface
    val soft = look.color { muted } ?: onSurfaceVariant
    val lit = look.color { accent } ?: primary
    val edge = look.color { line } ?: outline
    // containers stay pure surface when pure outline is on (no grey wash), or low-alpha ink over surface otherwise
    val pureOutline = look.theme.outline.value > 0f
    val container = if (pureOutline) sheet else text.copy(alpha = 0.16f).compositeOver(sheet)
    return copy(
        primary = lit,
        onPrimary = paper,
        primaryContainer = container,
        onPrimaryContainer = text,
        secondary = soft,
        onSecondary = paper,
        secondaryContainer = container,
        onSecondaryContainer = text,
        tertiary = lit,
        onTertiary = paper,
        background = paper,
        onBackground = text,
        surface = sheet,
        onSurface = text,
        surfaceVariant = sheet,
        onSurfaceVariant = soft,
        surfaceTint = sheet,
        surfaceContainerLowest = sheet,
        surfaceContainerLow = sheet,
        surfaceContainer = sheet,
        surfaceContainerHigh = container,
        surfaceContainerHighest = container,
        inverseSurface = text,
        inverseOnSurface = paper,
        outline = edge,
        outlineVariant = if (pureOutline) edge else soft,
    )
}

fun ColorScheme.pureBlack(apply: Boolean) =
    if (apply) copy(
        surface = Color.Black,
        background = Color.Black
    ) else this

val ColorSaver = object : Saver<Color, Int> {
    override fun restore(value: Int): Color = Color(value)
    override fun SaverScope.save(value: Color): Int = value.toArgb()
}
