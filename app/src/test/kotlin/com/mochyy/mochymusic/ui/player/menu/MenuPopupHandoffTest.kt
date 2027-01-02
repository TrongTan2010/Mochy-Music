// MenuPopupHandoffTest.kt

package com.mochyy.mochymusic.ui.player.menu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MenuPopupHandoffTest {

    @Test
    fun `floating popup hides without dismissing parent when child bottom sheet opens, then dismisses parent when child closes`() {
        val handoff = PopupSheetHandoff(baseSheetCount = 0)
        assertTrue(handoff.shouldForwardPopupClosed(disposed = false))

        // Child bottom sheet (e.g. PlaybackSpeedSheet, SleepTimerSheet, DeviceOutputSheet) mounts
        assertEquals(PopupHandoffAction.HIDE_POPUP, handoff.onActiveSheetCount(1))
        assertTrue(handoff.handedOff)
        // Popup exit finishing must NOT dismiss parent menu while child bottom sheet is open
        assertFalse(handoff.shouldForwardPopupClosed(disposed = false))

        // Repeated recompositions while child stays open are no-ops
        assertEquals(PopupHandoffAction.NONE, handoff.onActiveSheetCount(1))

        // Child bottom sheet finishes closing -> dismiss parent cleanly
        assertEquals(PopupHandoffAction.DISMISS_PARENT, handoff.onActiveSheetCount(0))
        assertFalse(handoff.handedOff)
    }

    @Test
    fun `popup opened on top of an already-open bottom sheet does not falsely self-hide`() {
        // e.g. StreamInfoSheet (count=1) opens a child popup AboutSourceSheet
        val handoff = PopupSheetHandoff(baseSheetCount = 1)
        assertEquals(PopupHandoffAction.NONE, handoff.onActiveSheetCount(1))
        assertFalse(handoff.handedOff)
        assertTrue(handoff.shouldForwardPopupClosed(disposed = false))

        // Only a NEW bottom sheet above baseSheetCount triggers handoff
        assertEquals(PopupHandoffAction.HIDE_POPUP, handoff.onActiveSheetCount(2))
        assertFalse(handoff.shouldForwardPopupClosed(disposed = false))
        assertEquals(PopupHandoffAction.DISMISS_PARENT, handoff.onActiveSheetCount(1))
    }

    @Test
    fun `disposed popup never forwards onClosed`() {
        val handoff = PopupSheetHandoff(baseSheetCount = 0)
        assertFalse(handoff.shouldForwardPopupClosed(disposed = true))
    }
}
