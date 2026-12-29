package com.mochyy.mochymusic.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.mochyy.mochymusic.modules.ModuleRegistry
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.viewmodels.ModulesViewModel
import kotlinx.coroutines.launch
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.CrossfadeDurationKey
import com.mochyy.mochymusic.constants.CrossfadeEnabledKey
import com.mochyy.mochymusic.constants.CrossfadeGaplessKey
import com.mochyy.mochymusic.constants.CrossmixEngineKey
import com.mochyy.mochymusic.constants.CrossmixLength
import com.mochyy.mochymusic.constants.CrossmixLengthKey
import com.mochyy.mochymusic.constants.CrossmixMode
import com.mochyy.mochymusic.constants.CrossmixModeKey
import com.mochyy.mochymusic.constants.CrossmixStuntsKey
import com.mochyy.mochymusic.constants.CrossmixStyleAuto
import com.mochyy.mochymusic.constants.CrossmixStyleKey
import com.mochyy.mochymusic.constants.CrossmixTempoMatch
import com.mochyy.mochymusic.constants.CrossmixTempoMatchKey
import com.mochyy.mochymusic.constants.CrossmixTestToolsKey
import com.mochyy.mochymusic.constants.DefaultTransitionMode
import com.mochyy.mochymusic.constants.CrossmixAlwaysMixKey
import com.mochyy.mochymusic.crossmix.CrossmixStyle
import com.mochyy.mochymusic.crossmix.StyleUse
import com.mochyy.mochymusic.ui.component.CrossmixEngineIcon
import com.mochyy.mochymusic.ui.component.SettingsGroup
import com.mochyy.mochymusic.ui.component.SettingsGroupStyle
import com.mochyy.mochymusic.ui.component.SubSettingsScaffold
import com.mochyy.mochymusic.ui.component.indexOfEngine
import com.mochyy.mochymusic.ui.component.rememberCrossmixEngines
import com.mochyy.mochymusic.ui.screens.audiolab.LabCard
import com.mochyy.mochymusic.ui.screens.audiolab.LabCollapsible
import com.mochyy.mochymusic.ui.screens.audiolab.LabColors
import com.mochyy.mochymusic.ui.screens.audiolab.LabSegmented
import com.mochyy.mochymusic.ui.screens.audiolab.LabSelect
import com.mochyy.mochymusic.ui.screens.audiolab.LabSlider
import com.mochyy.mochymusic.ui.screens.audiolab.LabToggleRow
import com.mochyy.mochymusic.ui.screens.audiolab.ListenToAudio
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference
import kotlin.math.roundToInt

private const val AutoCrossfadeDurationSeconds = 5f
private const val ManualMinSeconds = 1f
private const val ManualMaxSeconds = 20f
private val HeadingColor = Color.White.copy(alpha = 0.82f)

@Composable
fun CrossmixSettingsScreen(navController: NavController) {
    val (storedMode, onStoredModeChange) = rememberEnumPreference(
        CrossmixModeKey,
        defaultValue = DefaultTransitionMode,
    )
    val (crossfadeEnabled, onCrossfadeEnabledChange) = rememberPreference(
        CrossfadeEnabledKey,
        defaultValue = false,
    )
    val (crossfadeDuration, onCrossfadeDurationChange) = rememberPreference(
        CrossfadeDurationKey,
        defaultValue = AutoCrossfadeDurationSeconds,
    )
    val (disableForGapless, onDisableForGaplessChange) = rememberPreference(
        CrossfadeGaplessKey,
        defaultValue = true,
    )
    val (testTools, _) = rememberPreference(CrossmixTestToolsKey, defaultValue = false)

    // people upgrading from the old crossfade switch land on the equivalent manual mode
    val selectedMode = if (storedMode == CrossmixMode.OFF && crossfadeEnabled) CrossmixMode.MANUAL_CROSSFADE else storedMode

    fun selectMode(mode: CrossmixMode) {
        onStoredModeChange(mode)
        onCrossfadeEnabledChange(mode != CrossmixMode.OFF)
        if (mode == CrossmixMode.AUTO_CROSSFADE) {
            onCrossfadeDurationChange(AutoCrossfadeDurationSeconds)
        }
    }

    val crossmixTools = crossmixTestItems(isVisible = testTools && selectedMode == CrossmixMode.CROSSMIX)
    val manualSeconds = crossfadeDuration.coerceIn(ManualMinSeconds, ManualMaxSeconds)

    // the crossmix picture glows with the music
    ListenToAudio()

    SubSettingsScaffold(
        title = stringResource(R.string.transition_title),
        backLabel = stringResource(R.string.xmix_back),
        onBack = { navController.navigateUp() },
    ) {
        TransitionHeading(stringResource(R.string.transition_music_heading))
        LabCard(padding = 10.dp) {
            LabToggleRow(
                title = stringResource(R.string.transition_gapless),
                checked = selectedMode == CrossmixMode.OFF,
                // turning "off" off brings back the everyday mix
                onCheckedChange = { selectMode(if (it) CrossmixMode.OFF else DefaultTransitionMode) },
            )
        }
        Spacer(Modifier.height(10.dp))

        TransitionModeGrid(selected = selectedMode) { mode, opened ->
            val selected = mode == selectedMode
            when (mode) {
                CrossmixMode.AUTO_CROSSFADE -> TransitionModeCard(
                    title = stringResource(R.string.transition_auto),
                    selected = selected,
                    opened = opened,
                    onSelect = { selectMode(mode) },
                    picture = { TransitionPicture(TransitionStyle.Auto, overlap = 0.3f, active = selected) },
                )
                CrossmixMode.MANUAL_CROSSFADE -> TransitionModeCard(
                    title = stringResource(R.string.transition_manual),
                    selected = selected,
                    opened = opened,
                    onSelect = { selectMode(mode) },
                    picture = {
                        TransitionPicture(
                            TransitionStyle.Manual,
                            overlap = 0.08f + 0.42f * (manualSeconds - ManualMinSeconds) / (ManualMaxSeconds - ManualMinSeconds),
                            active = selected,
                        )
                    },
                ) {
                    ManualLength(manualSeconds) { onCrossfadeDurationChange(it) }
                }
                else -> TransitionModeCard(
                    title = stringResource(R.string.transition_crossmix),
                    selected = selected,
                    opened = opened,
                    onSelect = { selectMode(CrossmixMode.CROSSMIX) },
                    picture = { TransitionPicture(TransitionStyle.CrossMix, overlap = 0.42f, active = selected) },
                ) {
                    CrossmixControls()
                    LabCollapsible(crossmixTools.any { it.isVisible != false }) {
                        Spacer(Modifier.height(8.dp))
                        SettingsGroup(style = SettingsGroupStyle.Grouped, items = crossmixTools)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        LabCollapsible(selectedMode != CrossmixMode.OFF) {
            LabCard(padding = 10.dp) {
                LabToggleRow(
                    title = stringResource(R.string.xmix_gapless),
                    checked = disableForGapless,
                    onCheckedChange = onDisableForGaplessChange,
                )
            }
        }

        TransportFadeSection()
        Spacer(Modifier.height(120.dp))
    }
}

/** the soft heading over each group on the transition page */
@Composable
internal fun TransitionHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.2).sp,
        color = HeadingColor,
        modifier = modifier.padding(start = 4.dp, end = 16.dp, bottom = 10.dp),
    )
}

// the manual blend's length, from a quick one-second cut to a long twenty-second wash
@Composable
private fun ManualLength(seconds: Float, onSecondsChange: (Float) -> Unit) {
    Column(Modifier.padding(start = 6.dp, end = 6.dp, top = 10.dp)) {
        LabSlider(
            label = stringResource(R.string.transition_manual_length),
            valueText = stringResource(R.string.transition_seconds, seconds.roundToInt()),
            value = seconds,
            onValueChange = { onSecondsChange(it.roundToInt().toFloat()) },
            valueRange = ManualMinSeconds..ManualMaxSeconds,
            steps = (ManualMaxSeconds - ManualMinSeconds).toInt() - 1,
        )
        Row(Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.transition_seconds, ManualMinSeconds.toInt()),
                fontFamily = InterFontFamily, fontSize = 11.sp, color = LabColors.Secondary, modifier = Modifier.weight(1f),
            )
            Text(stringResource(R.string.transition_seconds, ManualMaxSeconds.toInt()), fontFamily = InterFontFamily, fontSize = 11.sp, color = LabColors.Secondary)
        }
    }
}

// the styles a listener can pin, grouped the way the planner thinks of them: everyday moves, then lifts, falls and the flavours it never picks by itself
private val PinnableStyles: List<CrossmixStyle> =
    listOf(StyleUse.Everyday, StyleUse.Lift, StyleUse.Fall, StyleUse.Flavour).flatMap { use -> CrossmixStyle.entries.filter { it.use == use } }

/** the listener's say over a mix: who hears the songs, which transition, how long, how far tempos bend to meet, and whether the stunts are in the pool */
@Composable
private fun CrossmixControls() {
    val (styleName, onStyleNameChange) = rememberPreference(CrossmixStyleKey, defaultValue = CrossmixStyleAuto)
    val (length, onLengthChange) = rememberEnumPreference(CrossmixLengthKey, defaultValue = CrossmixLength.MEDIUM)
    val (tempoMatch, onTempoMatchChange) = rememberEnumPreference(CrossmixTempoMatchKey, defaultValue = CrossmixTempoMatch.FULL)
    val (stunts, onStuntsChange) = rememberPreference(CrossmixStuntsKey, defaultValue = true)
    val (alwaysMix, onAlwaysMixChange) = rememberPreference(CrossmixAlwaysMixKey, defaultValue = true)
    val pinned = PinnableStyles.indexOfFirst { it.name == styleName }
    val (engineId, onEngineIdChange) = rememberPreference(CrossmixEngineKey, defaultValue = "")
    val engines = rememberCrossmixEngines(includeDisabled = true)
    val modulesViewModel: ModulesViewModel = hiltViewModel()

    // always show the Engine selector right inside CrossMix (auto-enabling an installed engine if picked while off)
    Spacer(Modifier.height(16.dp))
    ControlHeading(stringResource(R.string.crossmix_engine_title))
    Spacer(Modifier.height(12.dp))
    LabSelect(
        options = engines.map { it.name },
        selectedIndex = engines.indexOfEngine(engineId),
        onSelect = { index ->
            val picked = engines.getOrNull(index) ?: return@LabSelect
            if (picked.id.isNotEmpty() && !picked.enabled) {
                modulesViewModel.setEnabled(picked.id, true)
            }
            onEngineIdChange(picked.id)
        },
        contentDescription = stringResource(R.string.crossmix_engine_choose),
        mutedIndex = -1,
        leading = { index -> engines.getOrNull(index)?.let { CrossmixEngineIcon(it, 24.dp) } },
    )
    DeepMixInstallRow(
        modulesViewModel = modulesViewModel,
        onInstalled = {
            modulesViewModel.setEnabled("deepmix", true)
            onEngineIdChange("deepmix")
        },
    )
    Spacer(Modifier.height(16.dp))
    ControlHeading(stringResource(R.string.crossmix_style_title), stringResource(R.string.crossmix_style_desc))
    Spacer(Modifier.height(12.dp))
    LabSelect(
        options = listOf(stringResource(R.string.crossmix_style_auto)) + PinnableStyles.map { it.label },
        selectedIndex = pinned + 1,
        onSelect = { onStyleNameChange(if (it == 0) CrossmixStyleAuto else PinnableStyles[it - 1].name) },
        contentDescription = stringResource(R.string.crossmix_style_choose),
    )

    Spacer(Modifier.height(18.dp))
    ControlHeading(stringResource(R.string.crossmix_length_title), stringResource(R.string.crossmix_length_desc))
    Spacer(Modifier.height(12.dp))
    LabSegmented(
        options = listOf(
            stringResource(R.string.crossmix_length_short),
            stringResource(R.string.crossmix_length_medium),
            stringResource(R.string.crossmix_length_long),
        ),
        selectedIndex = length.ordinal,
        onSelect = { onLengthChange(CrossmixLength.entries[it]) },
        modifier = Modifier.padding(horizontal = 6.dp),
    )

    Spacer(Modifier.height(18.dp))
    ControlHeading(stringResource(R.string.crossmix_tempo_title), stringResource(R.string.crossmix_tempo_desc))
    Spacer(Modifier.height(12.dp))
    LabSegmented(
        options = listOf(
            stringResource(R.string.crossmix_tempo_off),
            stringResource(R.string.crossmix_tempo_gentle),
            stringResource(R.string.crossmix_tempo_full),
        ),
        selectedIndex = tempoMatch.ordinal,
        onSelect = { onTempoMatchChange(CrossmixTempoMatch.entries[it]) },
        modifier = Modifier.padding(horizontal = 6.dp),
    )

    Spacer(Modifier.height(10.dp))
    LabToggleRow(
        title = stringResource(R.string.crossmix_always_mix_title),
        checked = alwaysMix,
        onCheckedChange = onAlwaysMixChange,
    )
    LabToggleRow(
        title = stringResource(R.string.crossmix_stunts_title),
        checked = stunts,
        onCheckedChange = onStuntsChange,
    )
}

@Composable
private fun DeepMixInstallRow(
    onInstalled: () -> Unit,
    modulesViewModel: ModulesViewModel = hiltViewModel(),
) {
    val entries by modulesViewModel.entries.collectAsState()
    val hasDeepMix = remember(entries) {
        entries.any {
            it.id.equals("deepmix", ignoreCase = true) ||
                ((it.module as? com.mochyy.mochymusic.module.bridge.BridgedModule)?.supportsCrossmix == true)
        }
    }
    if (hasDeepMix) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val doneMsg = stringResource(R.string.crossmix_deepmix_done)
    val failMsg = stringResource(R.string.crossmix_deepmix_failed)

    Spacer(Modifier.height(14.dp))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(LabColors.Row)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.crossmix_deepmix_title),
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = LabColors.Primary,
            )
            Text(
                text = stringResource(R.string.crossmix_deepmix_desc),
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = LabColors.Secondary,
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (busy) Color.White.copy(alpha = 0.14f) else Color.White)
                .clickable(enabled = !busy) {
                    busy = true
                    scope.launch {
                        val result = runCatching {
                            modulesViewModel.check("https://github.com/realidkroo/mochy-deepmix/releases/tag/v1.0.0")
                        }.getOrNull()
                        var failDetail: String? = null
                        val ok = when (result) {
                            is ModuleRegistry.LinkCheck.ReadyPack -> {
                                modulesViewModel.installPack(result.prepared, result.prepared.index.modules) != null
                            }
                            is ModuleRegistry.LinkCheck.InvalidPack -> {
                                failDetail = result.reason
                                false
                            }
                            else -> false
                        }
                        busy = false
                        if (ok) {
                            onInstalled()
                            Toast.makeText(context, doneMsg, Toast.LENGTH_SHORT).show()
                        } else {
                            val msg = if (!failDetail.isNullOrBlank()) "$failMsg: $failDetail" else failMsg
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                }
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            if (busy) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 1.8.dp,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = stringResource(R.string.crossmix_deepmix_installing),
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = Color.White,
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.crossmix_deepmix_install),
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = Color.Black,
                )
            }
        }
    }
}

@Composable
private fun ControlHeading(title: String, detail: String? = null) {
    Column(Modifier.padding(horizontal = 6.dp)) {
        Text(title, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = LabColors.Primary)
        if (detail != null) Text(detail, fontFamily = InterFontFamily, fontSize = 12.sp, lineHeight = 15.sp, color = LabColors.Secondary)
    }
}
