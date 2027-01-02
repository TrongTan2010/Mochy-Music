// DeviceAudioProfilesTest.kt

package com.mochyy.mochymusic.eq

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceAudioProfilesTest {

    @Test
    fun `matches popular Bluetooth headsets, IEMs, and USB DACs to curated Harman curves`() {
        assertEquals("harman_airpods_pro", CuratedHeadphoneProfiles.match("AirPods Pro (2nd Gen)", "BLUETOOTH")?.id)
        assertEquals("harman_airpods_open", CuratedHeadphoneProfiles.match("Tan's AirPods 3", "BLUETOOTH")?.id)
        assertEquals("harman_airpods_max", CuratedHeadphoneProfiles.match("AirPods Max", "BLUETOOTH")?.id)
        assertEquals("harman_oppo_enco", CuratedHeadphoneProfiles.match("OPPO Enco Air3 Pro", "BLUETOOTH")?.id)
        assertEquals("harman_redmi_buds", CuratedHeadphoneProfiles.match("Redmi Buds 5 Pro", "BLUETOOTH")?.id)
        assertEquals("harman_sony_wf", CuratedHeadphoneProfiles.match("WF-1000XM5", "BLUETOOTH")?.id)
        assertEquals("harman_sony_wh", CuratedHeadphoneProfiles.match("WH-1000XM4", "BLUETOOTH")?.id)
        assertEquals("harman_galaxy_buds", CuratedHeadphoneProfiles.match("Galaxy Buds2 Pro", "BLUETOOTH")?.id)
        assertEquals("harman_kz_iem", CuratedHeadphoneProfiles.match("KZ ZS10 Pro", "WIRED")?.id)
        assertEquals("harman_moondrop", CuratedHeadphoneProfiles.match("MOONDROP Space Travel", "BLUETOOTH")?.id)
        assertEquals("harman_moondrop", CuratedHeadphoneProfiles.match("MOONDROP Dawn Pro", "USB")?.id)
        assertEquals("harman_usb_dac", CuratedHeadphoneProfiles.match("FiiO KA13", "USB")?.id)
        // Generic unknown USB DAC still falls back to clean Reference USB DAC profile
        assertEquals("harman_usb_dac", CuratedHeadphoneProfiles.match("Generic USB-C Audio", "USB")?.id)
    }

    @Test
    fun `phone speaker does not auto-force headphone EQ`() {
        assertNull(CuratedHeadphoneProfiles.match("", "PHONE"))
        assertNull(CuratedHeadphoneProfiles.match("Phone Speaker", "PHONE"))
    }

    @Test
    fun `device keys stay stable across reconnects and punctuation differences`() {
        assertEquals("bt:oppo_enco_air3_pro", CuratedHeadphoneProfiles.deviceKeyOf("OPPO Enco Air3 Pro", "BLUETOOTH"))
        assertEquals("bt:oppo_enco_air3_pro", CuratedHeadphoneProfiles.deviceKeyOf("  oppo-enco  air3 pro ", "bluetooth"))
        assertEquals("usb:moondrop_dawn_pro", CuratedHeadphoneProfiles.deviceKeyOf("MOONDROP Dawn Pro", "USB"))
        assertEquals("phone:speaker", CuratedHeadphoneProfiles.deviceKeyOf("Speaker", "PHONE"))
        assertEquals("wired:default", CuratedHeadphoneProfiles.deviceKeyOf("", "WIRED"))
    }

    @Test
    fun `all curated Harman profiles produce valid parametric corrections with safe headroom`() {
        assertTrue(CuratedHeadphoneProfiles.All.size >= 12)
        for (profile in CuratedHeadphoneProfiles.All) {
            val correction = profile.toAutoEqCorrection()
            assertTrue("${profile.id} must have bands", correction.filters.isNotEmpty())
            assertTrue("${profile.id} path must be curated", correction.path.startsWith(CuratedHeadphoneProfile.CuratedPathPrefix))
            assertTrue("${profile.id} preamp must not boost positively", correction.preamp <= 0.0)
            assertNotNull(CuratedHeadphoneProfiles.byId(profile.id))
        }
    }
}
