// a player menu handed to the app's popups, for a look that opens menus out of the button instead of up from the bottom

package com.mochyy.mochymusic.ui.player.menu

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import com.mochyy.mochymusic.ui.component.LocalPopupMenu
import com.mochyy.mochymusic.ui.component.LocalSheetHandleRoom
import com.mochyy.mochymusic.ui.component.PopupOpening
import com.mochyy.mochymusic.ui.component.PopupSheetState

internal enum class PopupHandoffAction {
    NONE,
    HIDE_POPUP,
    DISMISS_PARENT,
}

/**
 * Pure state machine coordinating a floating [MenuSheetAsPopup] (drawn in the top MenuPopupLayer)
 * with child bottom-sheet [MenuSheetSurface]s (drawn underneath in the main content tree, such as
 * PlaybackSpeedSheet, SleepTimerSheet, and DeviceOutputSheet opened from PlayerActionMenu).
 */
internal class PopupSheetHandoff(private val baseSheetCount: Int) {
    var handedOff: Boolean = false
        private set

    fun onActiveSheetCount(activeSheetCount: Int): PopupHandoffAction {
        val coveredByChildSheet = activeSheetCount > baseSheetCount
        return when {
            coveredByChildSheet && !handedOff -> {
                handedOff = true
                PopupHandoffAction.HIDE_POPUP
            }
            !coveredByChildSheet && handedOff -> {
                handedOff = false
                PopupHandoffAction.DISMISS_PARENT
            }
            else -> PopupHandoffAction.NONE
        }
    }

    /** True only when closing the floating popup frame should dismiss the parent menu composable. */
    fun shouldForwardPopupClosed(disposed: Boolean): Boolean = !disposed && !handedOff
}

@Composable
internal fun MenuSheetAsPopup(
    popups: PopupSheetState,
    opening: PopupOpening,
    onDismiss: () -> Unit,
    dismissEnabled: Boolean,
    content: @Composable ColumnScope.(dragHandle: Modifier) -> Unit,
) {
    // the popup is drawn far from here, so it takes this place's locals (the player, the view models, the accent) along
    val locals by rememberUpdatedState(currentCompositionLocalContext)
    val currentContent by rememberUpdatedState(content)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val stack = LocalMenuSheetStack.current
    val baseSheetCount = remember(stack, opening) { stack?.entries?.count { !it.ghost } ?: 0 }
    val activeSheetCount = stack?.entries?.count { !it.ghost } ?: 0
    val handoff = remember(popups, opening, baseSheetCount) { PopupSheetHandoff(baseSheetCount) }
    val coveredByChildSheet = activeSheetCount > baseSheetCount

    // Mark handoff synchronously on the frame a child bottom sheet mounts so any backdrop tap cannot kill the child sheet.
    SideEffect {
        if (coveredByChildSheet && !handoff.handedOff) {
            if (handoff.onActiveSheetCount(activeSheetCount) == PopupHandoffAction.HIDE_POPUP) {
                popups.frames.lastOrNull { it.popup === opening }?.closing = true
            }
        }
    }

    LaunchedEffect(activeSheetCount, popups, opening) {
        when (handoff.onActiveSheetCount(activeSheetCount)) {
            PopupHandoffAction.HIDE_POPUP -> {
                popups.frames.lastOrNull { it.popup === opening }?.closing = true
            }
            PopupHandoffAction.DISMISS_PARENT -> {
                currentOnDismiss()
            }
            PopupHandoffAction.NONE -> Unit
        }
    }

    DisposableEffect(popups) {
        var gone = false
        val close: () -> Unit = { popups.frames.lastOrNull { it.popup === opening }?.closing = true }
        popups.showPopup(
            opening,
            locked = !dismissEnabled,
            onClosed = {
                if (handoff.shouldForwardPopupClosed(disposed = gone)) currentOnDismiss()
            },
        ) {
            val column = this
            val menu = LocalPopupMenu.current
            CompositionLocalProvider(locals) {
                CompositionLocalProvider(
                    LocalPopupMenu provides menu,
                    LocalSheetHandleRoom provides null,
                    LocalMenuSheetClose provides close,
                ) {
                    currentContent(column, Modifier)
                }
            }
        }
        // whoever opened it dropped it (a row was tapped), so it folds away by itself
        onDispose {
            gone = true
            close()
        }
    }
}
