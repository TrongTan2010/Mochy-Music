// CustomisationEffects.kt

package com.mochyy.mochymusic.ui.screens.gesture

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.AnimationSpeedKey
import androidx.compose.ui.res.stringResource
import com.mochyy.mochymusic.constants.BlurQuality
import com.mochyy.mochymusic.constants.BlurQualityKey
import com.mochyy.mochymusic.constants.BlurStrengthPxKey
import com.mochyy.mochymusic.constants.BounceIntensity
import com.mochyy.mochymusic.constants.BounceIntensityKey
import com.mochyy.mochymusic.constants.DisableBlurKey
import com.mochyy.mochymusic.constants.ElementBlurKey
import com.mochyy.mochymusic.constants.EnableElementBlurAnimatorKey
import com.mochyy.mochymusic.constants.EnableProgressiveBlurKey
import com.mochyy.mochymusic.constants.LyricsMotionStyle
import com.mochyy.mochymusic.constants.LyricsMotionStyleKey
import com.mochyy.mochymusic.constants.NativeGlassBlurKey
import com.mochyy.mochymusic.constants.NativeGlassButtonsKey
import com.mochyy.mochymusic.constants.NativeGlassControlsKey
import com.mochyy.mochymusic.constants.NativeGlassPopupsKey
import com.mochyy.mochymusic.constants.NativeGlassRefractionKey
import com.mochyy.mochymusic.constants.NativeLiquidGlassKey
import com.mochyy.mochymusic.constants.NativePopupGrowKey
import com.mochyy.mochymusic.constants.PlayerNavBarDefault
import com.mochyy.mochymusic.constants.PlayerNavBarKey
import com.mochyy.mochymusic.constants.PlayerStatusBarDefault
import com.mochyy.mochymusic.constants.PlayerStatusBarKey
import com.mochyy.mochymusic.modules.skin.NativePearLook
import com.mochyy.mochymusic.modules.skin.PopupGrow
import com.mochyy.mochymusic.ui.component.LiquidGlassPreset
import com.mochyy.mochymusic.ui.component.AppSwitch
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.screens.audiolab.LabColors
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.squarable
import com.mochyy.mochymusic.ui.utils.AnimationSpeeds
import com.mochyy.mochymusic.ui.utils.animationSpeedLabel
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference
import kotlin.math.roundToInt

private const val MinBlurStrength = 10f
private const val MaxBlurStrength = 50f

// the glass's strength until someone moves the slider, and where the reset puts it back
private const val DefaultBlurStrength = 25f

// the blur card leaves this much room for its preview, narrower than a style card's so the switches fit beside it
private val BlurPreviewWidth = 104.dp

private val PillShape by squarable { RoundedCornerShape(14.dp) }
private val PillTextStyleCache = com.mochyy.mochymusic.ui.theme.globalTextStyle(
    TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = (-0.02).em),
)
private val PillTextStyle: TextStyle get() = PillTextStyleCache.current()

// glass blur: on or off, progressive or flat bars, low, medium or high quality, and how strong, with the app's own glass as the preview
@Composable
internal fun BlurSection(modifier: Modifier = Modifier) {
    val (disableBlur, onDisableBlur) = rememberPreference(DisableBlurKey, defaultValue = false)
    val (progressive, onProgressive) = rememberPreference(EnableProgressiveBlurKey, defaultValue = true)
    val (quality, onQuality) = rememberEnumPreference(BlurQualityKey, com.mochyy.mochymusic.ui.component.DefaultBlurQuality)
    val (strength, onStrength) = rememberPreference(BlurStrengthPxKey, defaultValue = DefaultBlurStrength)
    val haptic = LocalHapticFeedback.current
    var lastTick by remember { mutableIntStateOf((strength / 5f).roundToInt()) }
    val blurOn = !disableBlur
    val defaultQuality = com.mochyy.mochymusic.ui.component.DefaultBlurQuality
    val changed = disableBlur || !progressive || quality != defaultQuality || kotlin.math.abs(strength - DefaultBlurStrength) >= 0.5f

    Column(modifier.fillMaxWidth()) {
        EffectCard(
            title = stringResource(R.string.appearance_blur),
            checked = blurOn,
            onCheckedChange = { onDisableBlur(!it) },
            canReset = changed,
            onReset = {
                onDisableBlur(false)
                onProgressive(true)
                onQuality(defaultQuality)
                onStrength(DefaultBlurStrength)
                lastTick = (DefaultBlurStrength / 5f).roundToInt()
            },
            preview = { BlurPreview() },
            previewWidth = BlurPreviewWidth,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.graphicsLayer { alpha = if (blurOn) 1f else 0.45f },
            ) {
                PillSwitchRow(
                    title = stringResource(R.string.appearance_progressive_blur),
                    checked = progressive,
                    onCheckedChange = onProgressive,
                    enabled = blurOn,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PillShape)
                        .background(LabColors.Row)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    Text(stringResource(R.string.appearance_blur_quality), style = PillTextStyle, color = Color.White)
                    Spacer(Modifier.height(7.dp))
                    MiniSegmented(
                        options = listOf(stringResource(R.string.appearance_low), stringResource(R.string.appearance_medium), stringResource(R.string.appearance_high)),
                        selectedIndex = quality.ordinal,
                        onSelect = { onQuality(BlurQuality.entries[it]) },
                        enabled = blurOn,
                    )
                }
            }
        }
        Spacer(Modifier.height(11.dp))
        CustomiseSliderCard(
            title = stringResource(R.string.appearance_blur_strength),
            valueText = stringResource(R.string.customise_px, strength.roundToInt()),
            startLabel = stringResource(R.string.customise_px, MinBlurStrength.roundToInt()),
            endLabel = stringResource(R.string.customise_px, MaxBlurStrength.roundToInt()),
            fraction = (strength - MinBlurStrength) / (MaxBlurStrength - MinBlurStrength),
            onFractionChange = { f ->
                val next = MinBlurStrength + f * (MaxBlurStrength - MinBlurStrength)
                val tick = (next / 5f).roundToInt()
                if (tick != lastTick) {
                    lastTick = tick
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
                onStrength(next)
            },
            enabled = blurOn,
        )
    }
}

internal const val LiquidGlassHighlightKey = "Liquid glass"
internal const val GlassPopupsHighlightKey = "Drop-of-glass popups"
internal const val GlassControlsHighlightKey = "Glass lens controls"

// built-in iOS 26-inspired optical liquid glass, presets, refraction/blur sliders, lens controls & drop-of-glass popups
@Composable
internal fun LiquidGlassSection(modifier: Modifier = Modifier) {
    val (disableBlur) = rememberPreference(DisableBlurKey, defaultValue = false)
    val (liquidOn, setLiquidOn) = rememberPreference(NativeLiquidGlassKey, defaultValue = NativePearLook.DefaultLiquidGlass)
    val (refraction, setRefraction) = rememberPreference(NativeGlassRefractionKey, defaultValue = NativePearLook.DefaultRefraction)
    val (glassBlur, setGlassBlur) = rememberPreference(NativeGlassBlurKey, defaultValue = NativePearLook.DefaultBlur)
    val (glassButtons, setGlassButtons) = rememberPreference(NativeGlassButtonsKey, defaultValue = NativePearLook.DefaultGlassButtons)
    val (glassControls, setGlassControls) = rememberPreference(NativeGlassControlsKey, defaultValue = NativePearLook.DefaultGlassControls)
    val (glassPopups, setGlassPopups) = rememberPreference(NativeGlassPopupsKey, defaultValue = NativePearLook.DefaultGlassPopups)
    val (popupGrowRaw, setPopupGrowRaw) = rememberPreference(NativePopupGrowKey, defaultValue = "source")

    val popupGrow = remember(popupGrowRaw) { NativePearLook.parsePopupGrow(popupGrowRaw) }
    val growOptions = listOf("source", "scale", "fade")
    val growSelectedIndex = growOptions.indexOf(popupGrowRaw.lowercase()).coerceAtLeast(0)
    val matchedPreset = remember(refraction, glassBlur) { LiquidGlassPreset.matching(refraction, glassBlur) }
    val haptic = LocalHapticFeedback.current
    var lastRefTick by remember { mutableIntStateOf((refraction * 20f).roundToInt()) }
    var lastBlurTick by remember { mutableIntStateOf((glassBlur * 20f).roundToInt()) }

    val glassChanged = liquidOn != NativePearLook.DefaultLiquidGlass ||
        glassButtons != NativePearLook.DefaultGlassButtons ||
        glassControls != NativePearLook.DefaultGlassControls ||
        kotlin.math.abs(refraction - NativePearLook.DefaultRefraction) >= 0.02f ||
        kotlin.math.abs(glassBlur - NativePearLook.DefaultBlur) >= 0.02f
    val popupsChanged = glassPopups != NativePearLook.DefaultGlassPopups || popupGrow != NativePearLook.DefaultPopupGrow
    val glassActive = liquidOn && !disableBlur

    Column(modifier.fillMaxWidth()) {
        EffectCard(
            title = stringResource(R.string.customise_liquid_glass),
            checked = liquidOn,
            onCheckedChange = setLiquidOn,
            canReset = glassChanged,
            onReset = {
                setLiquidOn(NativePearLook.DefaultLiquidGlass)
                setRefraction(NativePearLook.DefaultRefraction)
                setGlassBlur(NativePearLook.DefaultBlur)
                setGlassButtons(NativePearLook.DefaultGlassButtons)
                setGlassControls(NativePearLook.DefaultGlassControls)
                lastRefTick = (NativePearLook.DefaultRefraction * 20f).roundToInt()
                lastBlurTick = (NativePearLook.DefaultBlur * 20f).roundToInt()
            },
            preview = { LiquidGlassPreview(enabled = glassActive, refraction = refraction, blur = glassBlur) },
            previewWidth = BlurPreviewWidth,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.graphicsLayer { alpha = if (glassActive) 1f else 0.45f }) {
                    PillSwitchRow(
                        title = stringResource(R.string.customise_glass_buttons),
                        checked = glassButtons,
                        onCheckedChange = setGlassButtons,
                        enabled = glassActive,
                    )
                }
                PillSwitchRow(
                    title = stringResource(R.string.customise_glass_controls),
                    checked = glassControls,
                    onCheckedChange = setGlassControls,
                    enabled = true,
                )
            }
        }
        Spacer(Modifier.height(11.dp))
        // quick optical presets: Frosted / Balanced / Crystal
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = if (glassActive) 1f else 0.45f }
                .clip(SliderCardShape)
                .background(LabColors.Card)
                .padding(horizontal = 16.dp, vertical = 13.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.customise_glass_preset),
                    style = PillTextStyle.copy(fontSize = 12.sp),
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                if (matchedPreset == null) {
                    Text(
                        text = stringResource(R.string.customise_glass_preset_custom),
                        style = PillTextStyle,
                        color = Color.White.copy(alpha = 0.50f),
                    )
                }
            }
            Spacer(Modifier.height(9.dp))
            GlassPresetRow(
                selected = matchedPreset,
                enabled = glassActive,
                onSelect = { preset ->
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    setRefraction(preset.refraction)
                    setGlassBlur(preset.blur)
                    lastRefTick = (preset.refraction * 20f).roundToInt()
                    lastBlurTick = (preset.blur * 20f).roundToInt()
                },
            )
        }
        Spacer(Modifier.height(11.dp))
        CustomiseSliderCard(
            title = stringResource(R.string.customise_glass_refraction),
            valueText = "${(refraction * 100f).roundToInt()}%",
            startLabel = stringResource(R.string.customise_glass_flat),
            endLabel = stringResource(R.string.customise_glass_lens),
            fraction = refraction.coerceIn(0f, 1f),
            onFractionChange = { f ->
                val clamped = f.coerceIn(0f, 1f)
                val tick = (clamped * 20f).roundToInt()
                if (tick != lastRefTick) {
                    lastRefTick = tick
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
                setRefraction(clamped)
            },
            enabled = glassActive,
        )
        Spacer(Modifier.height(11.dp))
        CustomiseSliderCard(
            title = stringResource(R.string.customise_glass_blur),
            valueText = "${(glassBlur * 100f).roundToInt()}%",
            startLabel = stringResource(R.string.customise_crystal),
            endLabel = stringResource(R.string.customise_frosted),
            fraction = glassBlur.coerceIn(0f, 1f),
            onFractionChange = { f ->
                val clamped = f.coerceIn(0f, 1f)
                val tick = (clamped * 20f).roundToInt()
                if (tick != lastBlurTick) {
                    lastBlurTick = tick
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
                setGlassBlur(clamped)
            },
            enabled = glassActive,
        )
        Spacer(Modifier.height(11.dp))
        EffectCard(
            title = stringResource(R.string.customise_glass_popups),
            checked = glassPopups,
            onCheckedChange = setGlassPopups,
            canReset = popupsChanged,
            onReset = {
                setGlassPopups(NativePearLook.DefaultGlassPopups)
                setPopupGrowRaw("source")
            },
            preview = { GlassPopupPreview(enabled = glassPopups, grow = popupGrow) },
            previewWidth = BlurPreviewWidth,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = if (glassPopups) 1f else 0.45f }
                    .clip(PillShape)
                    .background(LabColors.Row)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
                Text(stringResource(R.string.customise_popup_anim), style = PillTextStyle, color = Color.White)
                Spacer(Modifier.height(7.dp))
                MiniSegmented(
                    options = listOf(
                        stringResource(R.string.customise_popup_source),
                        stringResource(R.string.customise_popup_scale),
                        stringResource(R.string.customise_popup_fade),
                    ),
                    selectedIndex = growSelectedIndex,
                    onSelect = { setPopupGrowRaw(growOptions[it]) },
                    enabled = glassPopups,
                )
            }
        }
    }
}

@Composable
private fun GlassPresetRow(
    selected: LiquidGlassPreset?,
    enabled: Boolean,
    onSelect: (LiquidGlassPreset) -> Unit,
) {
    val labels = listOf(
        LiquidGlassPreset.FROSTED to stringResource(R.string.customise_glass_preset_frosted),
        LiquidGlassPreset.BALANCED to stringResource(R.string.customise_glass_preset_balanced),
        LiquidGlassPreset.CRYSTAL to stringResource(R.string.customise_glass_preset_crystal),
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(LabColors.Row)
            .padding(3.dp),
    ) {
        labels.forEach { (preset, label) ->
            val active = selected == preset
            val bg by animateColorAsState(
                if (active) Color.White else Color.Transparent,
                MotionGroup.TABS.tween(180),
                label = "glassPresetBg",
            )
            val ink by animateColorAsState(
                if (active) Color.Black else Color.White.copy(alpha = 0.85f),
                MotionGroup.TABS.tween(180),
                label = "glassPresetInk",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(11.dp))
                    .background(bg)
                    .clickable(remember { MutableInteractionSource() }, null, enabled = enabled) {
                        onSelect(preset)
                    },
            ) {
                Text(label, style = PillTextStyle.copy(fontSize = 11.5.sp), color = ink, maxLines = 1, softWrap = false)
            }
        }
    }
}

// blur on things themselves, apart from the glass: lyric lines, the cover zooming away, title morphs, menus, page wipes
@Composable
internal fun ElementBlurSection(modifier: Modifier = Modifier) {
    val (elementBlur, onElementBlur) = rememberPreference(ElementBlurKey, defaultValue = true)
    EffectCard(
        title = stringResource(R.string.customise_element_blur),
        checked = elementBlur,
        onCheckedChange = onElementBlur,
        preview = { ElementBlurPreview() },
        modifier = modifier,
    ) {
        Text(
            text = stringResource(R.string.customise_element_blur_desc),
            style = CaptionStyle,
            color = Color.White.copy(alpha = 0.5f),
        )
    }
}

// every animation in the app: off stops them all, the speed sits on top of android's own animation scale
@Composable
internal fun AnimationSection(onOpenCurves: () -> Unit, modifier: Modifier = Modifier) {
    val (enabled, onEnabled) = rememberPreference(EnableElementBlurAnimatorKey, defaultValue = true)
    val (speed, onSpeed) = rememberPreference(AnimationSpeedKey, defaultValue = 1f)
    val haptic = LocalHapticFeedback.current
    val stops = AnimationSpeeds
    val index = stops.indexOfFirst { it >= speed - 0.01f }.takeIf { it >= 0 } ?: stops.lastIndex

    Column(modifier.fillMaxWidth()) {
        EffectCard(
            title = stringResource(R.string.appearance_animation),
            checked = enabled,
            onCheckedChange = onEnabled,
            value = if (enabled) animationSpeedLabel(speed) else stringResource(R.string.customise_off),
            preview = { AnimationPreview() },
        ) {
            Text(
                text = stringResource(if (speed == 1f) R.string.customise_animation_follows else R.string.customise_animation_on_top),
                style = CaptionStyle,
                color = Color.White.copy(alpha = 0.5f),
            )
        }
        Spacer(Modifier.height(11.dp))
        CustomiseSliderCard(
            title = stringResource(R.string.customise_animation_speed),
            valueText = animationSpeedLabel(speed),
            startLabel = stringResource(R.string.customise_slower),
            endLabel = stringResource(R.string.customise_faster),
            fraction = index / stops.lastIndex.toFloat(),
            onFractionChange = { f ->
                val next = stops[(f * stops.lastIndex).roundToInt()]
                if (next != speed) {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onSpeed(next)
                }
            },
            enabled = enabled,
        )
        Spacer(Modifier.height(11.dp))
        MotionCurvesCard(onClick = onOpenCurves)
    }
}

internal const val BounceHighlightKey = "Bounce effect"

private fun bounceIntensityLabelRes(intensity: BounceIntensity): Int = when (intensity) {
    BounceIntensity.OFF -> R.string.customise_bounce_off
    BounceIntensity.LIGHT -> R.string.customise_bounce_light
    BounceIntensity.MEDIUM -> R.string.customise_bounce_medium
    BounceIntensity.STRONG -> R.string.customise_bounce_strong
}

// elastic overscroll bounce & tactile spring press feedback: off, light, medium (default) or strong
@Composable
internal fun BounceSection(modifier: Modifier = Modifier) {
    val (globalAnimEnabled) = rememberPreference(EnableElementBlurAnimatorKey, defaultValue = true)
    val (intensity, onIntensity) = rememberEnumPreference(BounceIntensityKey, defaultValue = BounceIntensity.MEDIUM)
    val haptic = LocalHapticFeedback.current
    var lastEnabled by remember { androidx.compose.runtime.mutableStateOf(if (intensity == BounceIntensity.OFF) BounceIntensity.MEDIUM else intensity) }
    if (intensity != BounceIntensity.OFF) lastEnabled = intensity

    val effective = if (globalAnimEnabled) intensity else BounceIntensity.OFF
    val isOn = effective != BounceIntensity.OFF
    val levels = BounceIntensity.entries
    val selectedIdx = levels.indexOf(intensity).coerceAtLeast(0)
    val optionLabels = levels.map { stringResource(bounceIntensityLabelRes(it)) }

    Column(modifier.fillMaxWidth()) {
        EffectCard(
            title = stringResource(R.string.customise_bounce_title),
            checked = isOn,
            onCheckedChange = { checked ->
                if (!globalAnimEnabled) return@EffectCard
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onIntensity(if (checked) lastEnabled else BounceIntensity.OFF)
            },
            value = stringResource(bounceIntensityLabelRes(effective)),
            canReset = intensity != BounceIntensity.MEDIUM,
            onReset = {
                onIntensity(BounceIntensity.MEDIUM)
                lastEnabled = BounceIntensity.MEDIUM
            },
            preview = { BouncePreview(effective) },
        ) {
            Text(
                text = stringResource(R.string.customise_bounce_desc),
                style = CaptionStyle,
                color = Color.White.copy(alpha = 0.5f),
            )
        }
        Spacer(Modifier.height(11.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SliderCardShape)
                .background(LabColors.Card)
                .graphicsLayer { alpha = if (globalAnimEnabled) 1f else 0.45f }
                .padding(start = CardTextInset, end = CardTextInset, top = 16.dp, bottom = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.customise_bounce_level),
                    style = PillTextStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(bounceIntensityLabelRes(effective)),
                    style = PillTextStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    color = Color.White.copy(alpha = 0.7f),
                )
            }
            Spacer(Modifier.height(10.dp))
            BounceLevelSegmented(
                options = optionLabels,
                selectedIndex = selectedIdx,
                enabled = globalAnimEnabled,
                onSelect = { idx ->
                    val next = levels[idx]
                    if (next != intensity) {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onIntensity(next)
                    }
                },
            )
        }
    }
}

@Composable
private fun BounceLevelSegmented(
    options: List<String>,
    selectedIndex: Int,
    enabled: Boolean,
    onSelect: (Int) -> Unit,
) {
    val count = options.size.coerceAtLeast(1)
    val slide = animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 420f),
        label = "bounceSegment",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(LabColors.Row)
            .padding(3.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth(1f / count)
                .fillMaxHeight()
                .graphicsLayer { translationX = slide.value * size.width }
                .clip(RoundedCornerShape(11.dp))
                .background(Color.White),
        )
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { index, label ->
                val color by animateColorAsState(
                    if (index == selectedIndex) Color.Black else Color.White.copy(alpha = 0.85f),
                    tween(160),
                    label = "bounceSegmentText",
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(remember { MutableInteractionSource() }, null, enabled = enabled) {
                            onSelect(index)
                        },
                ) {
                    Text(
                        text = label,
                        style = PillTextStyle.copy(fontSize = 12.sp),
                        color = color,
                    )
                }
            }
        }
    }
}

// the four lyric styles to swipe through, each singing on its card as it really would, with the readings and the translation they're drawn with under them
@Composable
internal fun LyricsStyleSection(modifier: Modifier = Modifier) {
    val (style, onStyle) = rememberEnumPreference(LyricsMotionStyleKey, defaultValue = LyricsMotionStyle.MOTION)
    val names = LyricsMotionStyle.entries.associateWith { stringResource(lyricStyleNameRes(it)) }
    Column(modifier.fillMaxWidth()) {
        StylePagerSection(
            category = stringResource(R.string.customise_lyrics_animation),
            styles = LyricsMotionStyle.entries,
            selected = style,
            nameOf = { names.getValue(it) },
            onSelect = onStyle,
        ) { LyricsStylePreview(it) }
        Spacer(Modifier.height(11.dp))
        LyricsReadingToggles(Modifier.padding(horizontal = CustomisePageMargin))
    }
}

// romanisation, the romanisation as the line itself and translation, what every style draws under and over its words, plus the lyrics floating over other apps
@Composable
private fun LyricsReadingToggles(modifier: Modifier = Modifier) {
    val languages = com.mochyy.mochymusic.ui.player.RomanizeLanguageKeys.map { rememberPreference(it, defaultValue = com.mochyy.mochymusic.constants.defaultRomanize(it)) }
    val romanize = languages.any { it.value }
    val (asMain, onAsMain) = rememberPreference(com.mochyy.mochymusic.constants.LyricsRomanizeAsMainKey, defaultValue = false)
    val (translate, onTranslate) = rememberPreference(com.mochyy.mochymusic.constants.TranslateLyricsKey, defaultValue = false)
    val (floating, onFloating) = com.mochyy.mochymusic.floating.rememberFloatingLyricsSwitch()
    com.mochyy.mochymusic.ui.screens.audiolab.LabCard(padding = 20.dp, modifier = modifier) {
        com.mochyy.mochymusic.ui.screens.audiolab.LabToggleRow(
            title = stringResource(R.string.customise_lyrics_romanisation),
            checked = romanize,
            // on puts each language back to its default, so korean stays without romanisation for someone using the app in korean
            onCheckedChange = { on ->
                com.mochyy.mochymusic.ui.player.RomanizeLanguageKeys.zip(languages).forEach { (key, state) ->
                    state.value = on && com.mochyy.mochymusic.constants.defaultRomanize(key)
                }
            },
        )
        com.mochyy.mochymusic.ui.screens.audiolab.LabToggleRow(
            title = stringResource(R.string.settings_romanize_as_main),
            checked = asMain,
            onCheckedChange = onAsMain,
            enabled = romanize,
        )
        val (readingScript, onReadingScript) = rememberPreference(
            com.mochyy.mochymusic.constants.LyricsReadingScriptKey,
            defaultValue = com.mochyy.mochymusic.constants.defaultReadingScript(),
        )
        com.mochyy.mochymusic.ui.screens.audiolab.LabToggleRow(
            title = stringResource(R.string.settings_reading_in_hangul),
            checked = readingScript == "hangul",
            onCheckedChange = { onReadingScript(if (it) "hangul" else "latin") },
            enabled = romanize,
        )
        com.mochyy.mochymusic.ui.screens.audiolab.LabToggleRow(
            title = stringResource(R.string.customise_lyrics_translation),
            checked = translate,
            onCheckedChange = { on ->
                onTranslate(on)
                // takes effect on the song playing now, not only from the next one
                if (on) com.mochyy.mochymusic.lyrics.LyricsTranslationHelper.triggerManualTranslation() else com.mochyy.mochymusic.lyrics.LyricsTranslationHelper.triggerClearTranslations()
            },
        )
        com.mochyy.mochymusic.ui.screens.audiolab.LabToggleRow(
            title = stringResource(R.string.settings_floating_lyrics),
            checked = floating,
            onCheckedChange = onFloating,
        )
    }
}

// a lyric style's name in the app's language
private fun lyricStyleNameRes(style: LyricsMotionStyle): Int = when (style) {
    LyricsMotionStyle.MOTION -> R.string.appearance_style_1
    LyricsMotionStyle.LEGACY -> R.string.appearance_style_2
    LyricsMotionStyle.BORING -> R.string.customise_style_boring
    LyricsMotionStyle.PLAIN -> R.string.customise_style_plain
}

// the phone's status bar over the open player
@Composable
internal fun TopBarSection(modifier: Modifier = Modifier) {
    val (shown, onShown) = rememberPreference(PlayerStatusBarKey, defaultValue = PlayerStatusBarDefault)
    Column(modifier.fillMaxWidth()) {
        EffectCard(
            title = stringResource(R.string.customise_top_bar),
            checked = shown,
            onCheckedChange = onShown,
            preview = { StatusBarPreview(shown) },
        ) {
            Text(
                text = stringResource(R.string.customise_top_bar_desc),
                style = CaptionStyle,
                color = Color.White.copy(alpha = 0.5f),
            )
        }
    }
}

// the phone's navigation bar under the open player
@Composable
internal fun BottomBarSection(modifier: Modifier = Modifier) {
    val (shown, onShown) = rememberPreference(PlayerNavBarKey, defaultValue = PlayerNavBarDefault)
    EffectCard(
        title = stringResource(R.string.customise_bottom_bar),
        checked = shown,
        onCheckedChange = onShown,
        floatingPreview = true,
        preview = { NavBarPreview(shown) },
        modifier = modifier,
    ) {
        Text(
            text = stringResource(R.string.customise_bottom_bar_desc),
            style = CaptionStyle,
            color = Color.White.copy(alpha = 0.5f),
        )
    }
}

// a card with a switch in its corner, what it controls on the left and a live preview peeking up on the right
@Composable
internal fun EffectCard(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    previewWidth: androidx.compose.ui.unit.Dp = PreviewWidth,
    floatingPreview: Boolean = false,
    canReset: Boolean = false,
    onReset: (() -> Unit)? = null,
    preview: @Composable BoxScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(StyleCardHeight)
            .clip(CardShape)
            .background(LabColors.Card),
    ) {
        PreviewFrame(
            modifier = Modifier.align(Alignment.BottomEnd),
            width = previewWidth,
            top = 58.dp,
            floating = floatingPreview,
            content = preview,
        )
        CardTitle(title = title, canReset = canReset, onReset = onReset)
        AppSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 16.dp, end = 18.dp),
        )
        Column(
            modifier = Modifier.padding(
                start = CardTextInset,
                top = 52.dp,
                end = previewWidth + 30.dp,
            ),
            content = content,
        )
        if (value != null) {
            BasicText(
                text = value,
                style = CardValueStyle,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = CardTextInset, bottom = 24.dp),
            )
        }
    }
}

// a dark pill with a small label and a shrunken switch, for a setting inside a card
@Composable
private fun PillSwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(PillShape)
            .background(LabColors.Row)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
    ) {
        Text(title, style = PillTextStyle, color = Color.White, modifier = Modifier.weight(1f))
        Box(Modifier.size(width = 38.dp, height = 24.dp), contentAlignment = Alignment.Center) {
            AppSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                modifier = Modifier.requiredSize(52.dp, 32.dp).scale(0.72f),
            )
        }
    }
}

// a small two-way picker with a white pill sliding to the chosen side
@Composable
internal fun MiniSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    enabled: Boolean,
    height: Dp = 24.dp,
    track: Color = LabColors.Card,
) {
    val count = options.size.coerceAtLeast(1)
    val slide = animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = MotionGroup.TABS.spring(dampingRatio = 0.82f, stiffness = 520f),
        label = "miniSegment",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(MiniSegmentTrackShape)
            .background(track)
            .padding(2.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth(1f / count)
                .fillMaxHeight()
                .graphicsLayer { translationX = slide.value * size.width }
                .clip(MiniSegmentThumbShape)
                .background(Color.White),
        )
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { index, label ->
                val color by animateColorAsState(
                    if (index == selectedIndex) Color.Black else Color.White,
                    MotionGroup.TABS.tween(160),
                    label = "miniSegmentText",
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(remember { MutableInteractionSource() }, null, enabled = enabled) { onSelect(index) },
                ) {
                    Text(label, style = PillTextStyle, color = color, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

private val MiniSegmentTrackShape by squarable { RoundedCornerShape(50) }
private val MiniSegmentThumbShape by squarable { RoundedCornerShape(50) }
