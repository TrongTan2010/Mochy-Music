package com.mochyy.mochymusic.ui.utils

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// a phone on its side is always wider than this, a phone held upright never is, and every tablet is
private const val WideMinWidthDp = 600

// minimum width for side-by-side landscape player so 50/50 phone split-screen (~390x375dp) stays crisp single-column
private const val LandscapePlayerMinWidthDp = 480f

@Immutable
data class MultiWindowMetrics(
    val inMultiWindow: Boolean = false,
    val widthDp: Float = 0f,
    val heightDp: Float = 0f,
    val isCompactHeight: Boolean = false,
    val isCompactWidth: Boolean = false,
    val hideNavLabels: Boolean = false,
    val navBarHeightDp: Float = 64f,
    val miniPlayerHeightDp: Float = 64f,
    val barSideInsetDp: Float = 12f,
    val compactOrbMaxDp: Float = 62f,
    val capsuleOrbGapDp: Float = 18f,
    val showCapsuleSideArcs: Boolean = true,
    val heroHeightFraction: Float = 0.6f,
    val heroMinHeightDp: Float = 0f,
    val heroMaxHeightDp: Float = 0f,
    val useLandscapePlayer: Boolean = false,
    val isWideWindow: Boolean = false,
)

/**
 * Pure adaptive window metrics for Floating Window (freeform) & Split-Screen multi-window modes.
 * Full-screen windows keep 100% of Mochy's original dimensions untouched.
 */
fun computeMultiWindowMetrics(
    inMultiWindow: Boolean,
    widthDp: Float,
    heightDp: Float,
): MultiWindowMetrics {
    val w = widthDp.coerceAtLeast(1f)
    val h = heightDp.coerceAtLeast(1f)
    val isWide = w >= WideMinWidthDp
    // Require >= 480dp width for 2-column landscape player so 50/50 vertical phone split-screen (~390x370dp)
    // doesn't crush the right control panel into <100dp.
    val landscapePlayer = w > h && w >= LandscapePlayerMinWidthDp

    if (!inMultiWindow) {
        return MultiWindowMetrics(
            inMultiWindow = false,
            widthDp = w,
            heightDp = h,
            isCompactHeight = h < 560f,
            isCompactWidth = w < 340f,
            hideNavLabels = false,
            navBarHeightDp = 64f,
            miniPlayerHeightDp = 64f,
            barSideInsetDp = 12f,
            compactOrbMaxDp = 62f,
            capsuleOrbGapDp = 18f,
            showCapsuleSideArcs = true,
            heroHeightFraction = 0.6f,
            heroMinHeightDp = 0f,
            heroMaxHeightDp = 0f,
            useLandscapePlayer = landscapePlayer,
            isWideWindow = isWide,
        )
    }

    val compactHeight = h < 580f
    val veryCompactHeight = h < 500f
    val compactWidth = w < 350f
    val narrowWidth = w < 340f

    return MultiWindowMetrics(
        inMultiWindow = true,
        widthDp = w,
        heightDp = h,
        isCompactHeight = compactHeight,
        isCompactWidth = compactWidth,
        hideNavLabels = narrowWidth,
        navBarHeightDp = when {
            veryCompactHeight -> 48f
            compactHeight -> 52f
            else -> 56f
        },
        miniPlayerHeightDp = when {
            veryCompactHeight -> 52f
            compactHeight -> 56f
            else -> 58f
        },
        barSideInsetDp = if (compactWidth) 8f else 10f,
        compactOrbMaxDp = when {
            narrowWidth -> 42f
            w < 380f -> 46f
            else -> 50f
        },
        capsuleOrbGapDp = if (narrowWidth) 10f else if (w < 380f) 13f else 16f,
        showCapsuleSideArcs = !narrowWidth,
        heroHeightFraction = if (compactHeight) 0.42f else 0.50f,
        heroMinHeightDp = 176f,
        heroMaxHeightDp = if (compactHeight) 290f else 360f,
        useLandscapePlayer = landscapePlayer,
        isWideWindow = isWide,
    )
}

val LocalMultiWindowMetrics = compositionLocalOf { MultiWindowMetrics() }

// the regular layout stays for a phone held upright; on its side or on a tablet the app gets the wide one
@Composable
@ReadOnlyComposable
fun isWideLayout(): Boolean {
    val mw = LocalMultiWindowMetrics.current
    if (mw.widthDp > 0f) return mw.isWideWindow
    return LocalConfiguration.current.screenWidthDp >= WideMinWidthDp
}

// the window is wider than it is tall with enough room for side-by-side panes, so 50/50 vertical phone split-screen stays crisp single-column
@Composable
@ReadOnlyComposable
fun isLandscapeWindow(): Boolean {
    val mw = LocalMultiWindowMetrics.current
    if (mw.widthDp > 0f && mw.heightDp > 0f) return mw.useLandscapePlayer
    val configuration = LocalConfiguration.current
    return configuration.screenWidthDp > configuration.screenHeightDp &&
        configuration.screenWidthDp >= LandscapePlayerMinWidthDp.toInt()
}

// a tv, watched from across the room: a square cover stretched over the whole screen there is one huge blurry crop
@Composable
@ReadOnlyComposable
fun isTvLayout(): Boolean =
    (LocalConfiguration.current.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION

// a phone or tablet on its side: pages split into a left pane and a right one, sheets float as cards; the tv keeps its own
@Composable
@ReadOnlyComposable
fun isLandscapeLayout(): Boolean = isWideLayout() && isLandscapeWindow() && !isTvLayout()

// the window as a page sees it with [taken] of its width given to something beside it, so its columns and halves are measured on what's left
@Composable
fun rememberNarrowed(taken: Dp): Configuration {
    val configuration = LocalConfiguration.current
    return remember(configuration, taken) {
        if (taken <= 0.dp) configuration else Configuration(configuration).apply { screenWidthDp = (screenWidthDp - taken.value.toInt()).coerceAtLeast(1) }
    }
}

// which way the window may turn: upright unless landscape is unlocked in Experimental (or in multi-window where the system owns freeform/split bounds), with any holds on top
object WindowTurning {
    private class Hold(val orientation: Int)

    private var base = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    private var inMultiWindow = false
    private val holds = mutableListOf<Hold>()

    // Experimental > Unlock landscape; off keeps the whole app upright whichever way the phone is held
    fun setUnlocked(activity: Activity, unlocked: Boolean) {
        base = if (unlocked) ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        inMultiWindow = activity.isInMultiWindowMode
        apply(activity)
    }

    fun setMultiWindow(activity: Activity, multiWindow: Boolean) {
        inMultiWindow = multiWindow
        apply(activity)
    }

    internal fun hold(activity: Activity, orientation: Int): Any {
        val hold = Hold(orientation)
        holds += hold
        apply(activity)
        return hold
    }

    internal fun release(activity: Activity, token: Any) {
        holds.remove(token)
        apply(activity)
    }

    private fun apply(activity: Activity) {
        if (inMultiWindow || activity.isInMultiWindowMode) {
            // Never fight ColorOS/MIUI/Android freeform or split-screen window managers with forced portrait orientation
            if (activity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            return
        }
        activity.requestedOrientation = holds.lastOrNull()?.orientation ?: base
    }
}

// holds the window one way round while active (the recap upright, the video sideways), then hands it back to the setting
@Composable
fun HoldOrientation(orientation: Int, active: Boolean) {
    val activity = LocalActivity.current ?: return
    // a tv never turns, and asking it to only confuses its launcher
    if (isTvLayout()) return
    DisposableEffect(activity, orientation, active) {
        if (!active) return@DisposableEffect onDispose { }
        val token = WindowTurning.hold(activity, orientation)
        onDispose { WindowTurning.release(activity, token) }
    }
}
