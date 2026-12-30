// brings a look's overlay into the app: loads its pictures, lays the see-through layer over the window and tells it where the bars are

package com.mochyy.mochymusic.ui.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.os.Build
import android.os.PowerManager
import android.view.ViewGroup
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.mochyy.mochymusic.constants.MiniPlayerStyle
import com.mochyy.mochymusic.constants.MiniPlayerStyleKey
import com.mochyy.mochymusic.modules.skin.ActiveSkin
import com.mochyy.mochymusic.modules.skin.SkinOverlay
import com.mochyy.mochymusic.ui.component.BottomSheetState
import com.mochyy.mochymusic.ui.component.ChromeScrollCollapseState
import com.mochyy.mochymusic.ui.component.HapticCue
import com.mochyy.mochymusic.ui.component.LocalMochyHaptics
import com.mochyy.mochymusic.ui.component.MiniPillFrame
import com.mochyy.mochymusic.ui.holiday.Holiday
import com.mochyy.mochymusic.ui.holiday.HolidayEngine
import com.mochyy.mochymusic.ui.holiday.isReducedMotionEnabled
import com.mochyy.mochymusic.ui.theme.LookShapes
import com.mochyy.mochymusic.ui.theme.rounded
import com.mochyy.mochymusic.ui.utils.AppMotion
import com.mochyy.mochymusic.utils.rememberEnumPreference
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun OverlayHost(
    sheet: BottomSheetState,
    miniPill: MiniPillFrame,
    /** the whole window */
    width: Dp,
    height: Dp,
    /** a look's bar can fold the mini player into itself or slide away with it, null while the wide bar is up */
    chrome: ChromeScrollCollapseState?,
    topBarBottom: Dp,
    /** something else is in front: a sheet or setup */
    quiet: () -> Boolean,
    /** the launch is still playing, so there are no bars to lie on yet */
    launching: () -> Boolean,
) {
    val activeSkinOverlay = ActiveSkin.overlay
    val activeHoliday by HolidayEngine.effectiveHoliday.collectAsState()
    val holidayIntensity by HolidayEngine.intensity.collectAsState()
    val saving by rememberBatterySaver()
    val context = LocalContext.current
    val reducedMotion = remember(context) { isReducedMotionEnabled(context) }

    val skinUsable = activeSkinOverlay != null && activeSkinOverlay.amount > 0f && AppMotion.enabled
    val seasonalNoelActive = !skinUsable &&
        activeHoliday == Holiday.CHRISTMAS &&
        AppMotion.enabled &&
        !saving &&
        !reducedMotion

    if (!skinUsable && !seasonalNoelActive) {
        // nothing left behind once the pack or seasonal effect is off (including battery saver / reduced motion)
        DisposableEffect(Unit) {
            Overlay.stage = null
            onDispose { }
        }
        return
    }

    if (skinUsable && activeSkinOverlay != null) {
        val art by produceState<OverlayArt?>(null, activeSkinOverlay.skin, activeSkinOverlay.overlay) {
            value = null
            value = withContext(Dispatchers.IO) { loadOverlayArt(activeSkinOverlay.skin, activeSkinOverlay.overlay) }
        }
        art?.let {
            RunningOverlay(
                overlayKey = activeSkinOverlay.skin,
                overlay = activeSkinOverlay.overlay,
                amount = activeSkinOverlay.amount,
                hands = activeSkinOverlay.hands,
                ballScale = 1f,
                overPlayerSetting = activeSkinOverlay.overPlayer,
                art = it,
                saving = saving,
                sheet = sheet,
                miniPill = miniPill,
                width = width,
                height = height,
                chrome = chrome,
                topBarBottom = topBarBottom,
                quiet = quiet,
                launching = launching,
            )
        }
    } else {
        val noelOverlay = remember(holidayIntensity) { buildSeasonalNoelOverlay(holidayIntensity) }
        val art by produceState<OverlayArt?>(null, SeasonalNoelOverlayKey) {
            value = withContext(Dispatchers.Default) { buildSeasonalNoelArt() }
        }
        art?.let {
            RunningOverlay(
                overlayKey = SeasonalNoelOverlayKey,
                overlay = noelOverlay,
                amount = noelOverlay.amount,
                hands = true,
                ballScale = 1.45f,
                overPlayerSetting = false,
                art = it,
                saving = saving,
                sheet = sheet,
                miniPill = miniPill,
                width = width,
                height = height,
                chrome = chrome,
                topBarBottom = topBarBottom,
                quiet = quiet,
                launching = launching,
            )
        }
    }
}

@Composable
private fun RunningOverlay(
    overlayKey: Any,
    overlay: SkinOverlay,
    amount: Float,
    hands: Boolean,
    ballScale: Float,
    overPlayerSetting: Boolean,
    art: OverlayArt,
    saving: Boolean,
    sheet: BottomSheetState,
    miniPill: MiniPillFrame,
    width: Dp,
    height: Dp,
    chrome: ChromeScrollCollapseState?,
    topBarBottom: Dp,
    quiet: () -> Boolean,
    launching: () -> Boolean,
) {
    val density = LocalDensity.current.density
    val activity = LocalActivity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val haptics = LocalMochyHaptics.current
    val (miniStyle) = rememberEnumPreference(MiniPlayerStyleKey, defaultValue = MiniPlayerStyle.COLOROS_CAPSULE)
    val currentSaving by rememberUpdatedState(saving)
    val currentQuiet by rememberUpdatedState(quiet)
    val currentLaunching by rememberUpdatedState(launching)
    val overPlayer by rememberUpdatedState(overPlayerSetting)
    // a canvas on its own surface needs android 8, older phones only get the piles
    val falls = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null
    val stage = remember(overlayKey, overlay, art, amount, hands, ballScale, density) {
        OverlayStage(overlay, art, density, amount, hands = hands && falls, ballScale = ballScale)
    }
    val surface = remember(stage) { if (falls && activity != null) OverlaySurface(activity, stage) else null }

    DisposableEffect(stage, surface) {
        Overlay.stage = stage
        val content = activity?.findViewById<ViewGroup>(android.R.id.content)
        if (surface != null) content?.addView(surface, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        stage.onStuck = { main.post { haptics.play(HapticCue.TICK) } }
        stage.onFell = { main.post { haptics.play(HapticCue.SKIP) } }
        StackHands.haptics = haptics::play
        StackHands.wake = { surface?.wake() }
        onDispose {
            StackHands.drop()
            StackHands.free = false
            if (Overlay.stage === stage) Overlay.stage = null
            if (surface != null) content?.removeView(surface)
        }
    }

    // where the mini player is: aligned with the active MiniPlayerStyle's exact horizontal insets and corner radius
    val effectiveStart = if (miniPill.merged) miniPill.start else miniStyle.expandedSideInsetDp.dp
    val effectiveEnd = if (miniPill.merged) miniPill.end else miniStyle.expandedSideInsetDp.dp
    val pillCornerDp = when {
        LookShapes.square -> 0f
        miniPill.merged -> miniPill.height.value / 2f
        else -> miniStyle.expandedCornerDp.dp.rounded().value
    }
    LaunchedEffect(stage, miniPill, effectiveStart, effectiveEnd, pillCornerDp, width, height, chrome) {
        snapshotFlow {
            val carried = (chrome?.carryMini?.invoke() ?: 0f) / density
            val folded = chrome != null && chrome.mergesMini && chrome.fold.value > 0.001f
            Pair((height - sheet.value).value + carried, sheet.progress <= PillGoneAt && !sheet.isDismissed && !currentLaunching() && !folded)
        }.collect { (top, there) ->
            // carried off the bottom there's nothing left to stand on
            stage.placePill(
                left = effectiveStart.value,
                top = top,
                right = (width - effectiveEnd).value,
                bottom = top + miniPill.height.value,
                solid = there && top < height.value,
                corner = pillCornerDp,
            )
            surface?.wake()
        }
    }

    LaunchedEffect(stage, topBarBottom, width, height) {
        snapshotFlow { sheet.progress <= PillGoneAt && !currentQuiet() && !currentLaunching() }.collect { free ->
            val lowest = height - sheet.collapsedBound
            StackHands.reach.set(0, (topBarBottom.value * density).toInt(), (width.value * density).toInt(), (lowest.value * density).toInt())
            StackHands.window.set(0, 0, (width.value * density).toInt(), (height.value * density).toInt())
            StackHands.free = free
            if (!free) StackHands.drop()
        }
    }

    LaunchedEffect(stage) {
        // stops with the app out of sight, and battery saver keeps the piles but stops what falls on them
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch {
                snapshotFlow { currentQuiet() }.collect {
                    stage.hidden = it
                    surface?.wake()
                }
            }
            launch {
                snapshotFlow {
                    when {
                        currentSaving || currentQuiet() -> 0f
                        sheet.progress > PillGoneAt -> if (overPlayer) OverPlayerAlpha else 0f
                        else -> 1f
                    }
                }.collect {
                    stage.wantedAlpha = it
                    surface?.wake()
                }
            }
            val screen = Rect()
            // nobody sees a pile lag behind a scroll, but a splash next to a cover it should have hit does look wrong
            val every = if (stage.gathers) SettleMillis else SplashMillis
            while (true) {
                delay(every)
                if (!stage.overlay.lands || currentQuiet() || currentLaunching()) continue
                screen.set(0, 0, (width.value * density).toInt(), (height.value * density).toInt())
                if (stage.hands && stage.followTabBar(screen)) surface?.wake()
                if (currentSaving) continue
                stage.settleCovers(every / 1_000f, playerOpen = sheet.progress > 0.5f, screen)
            }
        }
    }
}

@Composable
private fun rememberBatterySaver(): androidx.compose.runtime.State<Boolean> {
    val context = LocalContext.current
    val power = remember { context.getSystemService(Context.POWER_SERVICE) as PowerManager }
    val state = remember { mutableStateOf(power.isPowerSaveMode) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                state.value = power.isPowerSaveMode
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return state
}

// past this much of an open the pill is on its way up and nothing can stay standing on it
private const val PillGoneAt = 0.02f
private const val OverPlayerAlpha = 0.5f
private const val SettleMillis = 420L
private const val SplashMillis = 90L
