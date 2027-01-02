// DeviceAudioProfiles.kt

package com.mochyy.mochymusic.eq

import com.mochyy.mochymusic.eq.autoeq.HeadphoneForm
import com.mochyy.mochymusic.eq.data.FilterType
import com.mochyy.mochymusic.eq.data.ParametricEQBand
import kotlinx.serialization.Serializable
import java.util.Locale

/** Live output device snapshot exposed to Audio Lab & Equalizer UI. */
data class ActiveAudioDevice(
    val key: String,
    val name: String,
    val kind: String, // "BLUETOOTH", "USB", "WIRED", "PHONE", "HDMI"
)

/** Saved per-device audio profile (AutoEQ correction + StudioFX + safe max volume cap). */
@Serializable
data class DeviceAudioProfile(
    val deviceKey: String,
    val deviceName: String,
    val kind: String,
    /** Built-in curated Harman profile id (e.g. "harman_oppo_enco"), or null if custom / none. */
    val curatedId: String? = null,
    val eqEnabled: Boolean = false,
    val correctionEnabled: Boolean = true,
    /** Full parametric correction (either from curated Harman library or online AutoEQ database). */
    val correction: AutoEqCorrection? = null,
    val studioFx: StudioFxSettings = StudioFxSettings(),
    /** Safe max output volume multiplier for this device (0.2f..1.0f; 1.0f = uncapped). */
    val maxVolumeCap: Float = 1.0f,
    val userEdited: Boolean = false,
)

/** Persisted Per-Device AutoEQ preferences & per-device profile map. */
@Serializable
data class DeviceAutoEqSettings(
    val enabled: Boolean = true,
    /** Automatically apply a matching offline Harman curve the first time a Bluetooth/USB headset connects. */
    val autoMatchCurated: Boolean = true,
    /** Show a subtle banner when switching profiles upon headset/DAC plug-in. */
    val announceSwitch: Boolean = true,
    val profiles: Map<String, DeviceAudioProfile> = emptyMap(),
)

/** One built-in offline Harman-target parametric EQ profile. */
data class CuratedHeadphoneProfile(
    val id: String,
    val shortName: String,
    val displayName: String,
    val form: HeadphoneForm,
    val preamp: Double,
    val bands: List<ParametricEQBand>,
    val matchRegex: Regex?,
    val recommendedMaxCap: Float = 1.0f,
) {
    fun toAutoEqCorrection(): AutoEqCorrection = AutoEqCorrection(
        model = displayName,
        source = "Harman Preset",
        rig = "Curated",
        path = "$CuratedPathPrefix$id",
        form = form,
        filters = bands,
        preamp = preamp,
    )

    companion object {
        const val CuratedPathPrefix = "curated/"
    }
}

/**
 * Offline Harman-target AutoEQ presets for popular Bluetooth earbuds, over-ears, IEMs, USB DACs,
 * and phone speakers, plus stable device-key normalization across Android Bluetooth/USB reconnects.
 */
object CuratedHeadphoneProfiles {
    private fun pk(freq: Double, gain: Double, q: Double) =
        ParametricEQBand(frequency = freq, gain = gain, q = q, filterType = FilterType.PK)

    private fun lsc(freq: Double, gain: Double, q: Double = 0.71) =
        ParametricEQBand(frequency = freq, gain = gain, q = q, filterType = FilterType.LSC)

    private fun hsc(freq: Double, gain: Double, q: Double = 0.71) =
        ParametricEQBand(frequency = freq, gain = gain, q = q, filterType = FilterType.HSC)

    val All: List<CuratedHeadphoneProfile> = listOf(
        CuratedHeadphoneProfile(
            id = "harman_airpods_pro",
            shortName = "AirPods Pro",
            displayName = "AirPods Pro (Harman)",
            form = HeadphoneForm.InEar,
            preamp = -2.2,
            bands = listOf(
                lsc(55.0, 1.8),
                pk(160.0, -1.6, 1.2),
                pk(1100.0, -0.8, 1.6),
                pk(2800.0, 2.0, 1.8),
                pk(6200.0, -1.5, 2.5),
                hsc(10500.0, 1.2),
            ),
            matchRegex = Regex("""airpods\s*pro""", RegexOption.IGNORE_CASE),
        ),
        CuratedHeadphoneProfile(
            id = "harman_airpods_max",
            shortName = "AirPods Max",
            displayName = "AirPods Max (Harman OE)",
            form = HeadphoneForm.OverEar,
            preamp = -3.0,
            bands = listOf(
                lsc(65.0, 1.5),
                pk(130.0, -2.0, 1.1),
                pk(3000.0, 3.0, 1.6),
                pk(6000.0, 1.8, 2.2),
                hsc(11000.0, -1.0),
            ),
            matchRegex = Regex("""airpods\s*max""", RegexOption.IGNORE_CASE),
        ),
        CuratedHeadphoneProfile(
            id = "harman_airpods_open",
            shortName = "AirPods",
            displayName = "AirPods Open (Harman)",
            form = HeadphoneForm.Earbud,
            preamp = -3.5,
            bands = listOf(
                lsc(65.0, 3.5),
                pk(220.0, -1.5, 1.3),
                pk(3200.0, 1.6, 1.8),
                pk(7000.0, -1.8, 2.4),
            ),
            matchRegex = Regex("""\bairpods\b""", RegexOption.IGNORE_CASE),
        ),
        CuratedHeadphoneProfile(
            id = "harman_oppo_enco",
            shortName = "OPPO Enco",
            displayName = "OPPO Enco (Harman)",
            form = HeadphoneForm.InEar,
            preamp = -2.2,
            bands = listOf(
                lsc(55.0, 1.5),
                pk(190.0, -2.2, 1.1),
                pk(1400.0, 1.0, 1.5),
                pk(3200.0, 1.8, 1.9),
                pk(6800.0, -1.6, 2.6),
                hsc(11000.0, 1.2),
            ),
            matchRegex = Regex("""oppo\s*enco|enco\s*(?:air|free|buds|x|w|m|q)|\benco\b|oneplus\s*buds""", RegexOption.IGNORE_CASE),
        ),
        CuratedHeadphoneProfile(
            id = "harman_redmi_buds",
            shortName = "Redmi Buds",
            displayName = "Redmi / Xiaomi Buds (Harman)",
            form = HeadphoneForm.InEar,
            preamp = -2.5,
            bands = listOf(
                lsc(50.0, 1.2),
                pk(145.0, -3.0, 1.0),
                pk(1500.0, 1.8, 1.4),
                pk(3400.0, 1.5, 2.0),
                pk(6200.0, -2.4, 2.4),
                hsc(10500.0, 1.0),
            ),
            matchRegex = Regex("""redmi\s*buds|xiaomi\s*buds|mi\s*true|poco\s*buds""", RegexOption.IGNORE_CASE),
        ),
        CuratedHeadphoneProfile(
            id = "harman_sony_wf",
            shortName = "Sony WF",
            displayName = "Sony WF / LinkBuds (Harman)",
            form = HeadphoneForm.InEar,
            preamp = -2.4,
            bands = listOf(
                lsc(55.0, 1.0),
                pk(180.0, -2.6, 1.1),
                pk(1800.0, 1.2, 1.6),
                pk(3500.0, 2.2, 1.8),
                pk(7500.0, 1.4, 2.2),
            ),
            matchRegex = Regex("""wf-?1000|wf-?c\d+|linkbuds""", RegexOption.IGNORE_CASE),
        ),
        CuratedHeadphoneProfile(
            id = "harman_sony_wh",
            shortName = "Sony WH",
            displayName = "Sony WH Over-Ear (Harman)",
            form = HeadphoneForm.OverEar,
            preamp = -2.5,
            bands = listOf(
                lsc(60.0, 0.8),
                pk(160.0, -3.6, 0.9),
                pk(420.0, -1.2, 1.4),
                pk(2600.0, 2.4, 1.6),
                pk(8000.0, 1.8, 2.0),
            ),
            matchRegex = Regex("""wh-?1000|wh-?ch\d+|wh-?xb\d+|ult\s*wear|\bsony\b""", RegexOption.IGNORE_CASE),
        ),
        CuratedHeadphoneProfile(
            id = "harman_galaxy_buds",
            shortName = "Galaxy Buds",
            displayName = "Galaxy Buds (Harman)",
            form = HeadphoneForm.InEar,
            preamp = -1.6,
            bands = listOf(
                lsc(50.0, 1.4),
                pk(200.0, -1.0, 1.3),
                pk(3000.0, -0.8, 2.0),
                pk(5800.0, -1.6, 2.8),
                hsc(11000.0, 1.0),
            ),
            matchRegex = Regex("""galaxy\s*buds|buds\s*(?:live|fe|pro|2|3)""", RegexOption.IGNORE_CASE),
        ),
        CuratedHeadphoneProfile(
            id = "harman_kz_iem",
            shortName = "KZ / CCA",
            displayName = "KZ / CCA IEM (Harman Smooth)",
            form = HeadphoneForm.InEar,
            preamp = -2.0,
            bands = listOf(
                lsc(60.0, 1.0),
                pk(210.0, -2.5, 1.1),
                pk(1200.0, 1.8, 1.4),
                pk(4600.0, -3.4, 2.2),
                pk(8200.0, -3.0, 2.8),
                hsc(12000.0, 1.0),
            ),
            matchRegex = Regex("""\bkz\b|\bcca\b|zsn|zs10|castor|\bedx\b""", RegexOption.IGNORE_CASE),
            recommendedMaxCap = 0.85f, // High-sensitivity IEMs protect ears on hot sources
        ),
        CuratedHeadphoneProfile(
            id = "harman_moondrop",
            shortName = "Moondrop",
            displayName = "Moondrop (Harman Light)",
            form = HeadphoneForm.InEar,
            preamp = -2.0,
            bands = listOf(
                lsc(55.0, 2.0),
                pk(180.0, -0.6, 1.4),
                pk(3000.0, -1.2, 2.2),
                hsc(11500.0, 0.8),
            ),
            matchRegex = Regex("""moondrop|space\s*travel|blessing|\bchu\b|\baria\b|\bkato\b|dawn\s*pro|may\s*dsp""", RegexOption.IGNORE_CASE),
            recommendedMaxCap = 0.90f,
        ),
        CuratedHeadphoneProfile(
            id = "harman_jbl_beats",
            shortName = "JBL / Beats",
            displayName = "JBL / Beats / Soundcore (Harman)",
            form = HeadphoneForm.InEar,
            preamp = -2.0,
            bands = listOf(
                pk(110.0, -2.8, 1.0),
                pk(250.0, -1.4, 1.4),
                pk(2400.0, 1.8, 1.6),
                pk(6500.0, -1.2, 2.4),
                hsc(10500.0, 1.0),
            ),
            matchRegex = Regex("""\bjbl\b|marshall|beats|powerbeats|soundcore|anker|baseus|qcy|edifier|sennheiser|bose""", RegexOption.IGNORE_CASE),
        ),
        CuratedHeadphoneProfile(
            id = "harman_usb_dac",
            shortName = "USB DAC",
            displayName = "USB DAC / Wired IEM (Reference)",
            form = HeadphoneForm.InEar,
            preamp = -1.5,
            bands = listOf(
                lsc(55.0, 1.4),
                pk(250.0, -0.6, 1.3),
                pk(3200.0, 0.6, 2.0),
                hsc(12000.0, 0.8),
            ),
            matchRegex = Regex("""fiio|hiby|shanling|ibasso|qudelix|topping|ifi|jcally|abigail|cx31993|alc5686|cs43131|es9\d{3}|dac|dongle""", RegexOption.IGNORE_CASE),
            recommendedMaxCap = 0.90f,
        ),
        CuratedHeadphoneProfile(
            id = "harman_speaker_clarity",
            shortName = "Phone Speaker",
            displayName = "Phone Speaker (Clarity)",
            form = HeadphoneForm.OverEar,
            preamp = -1.8,
            bands = listOf(
                ParametricEQBand(frequency = 85.0, gain = 0.0, q = 0.71, filterType = FilterType.HPQ),
                pk(240.0, 1.5, 1.2),
                pk(1800.0, 1.8, 1.5),
                pk(5500.0, -1.6, 2.2),
            ),
            matchRegex = null,
        ),
    )

    fun byId(id: String?): CuratedHeadphoneProfile? = id?.let { target -> All.firstOrNull { it.id == target } }

    /**
     * Matches a connected Bluetooth / USB / Wired audio output device against the curated Harman library.
     * Phone speakers return null on auto-match so headphone EQ turns off cleanly instead of muddying speakers.
     */
    fun match(deviceName: String, kind: String): CuratedHeadphoneProfile? {
        val cleanName = deviceName.trim()
        if (cleanName.isNotEmpty()) {
            All.firstOrNull { it.matchRegex?.containsMatchIn(cleanName) == true }?.let { return it }
        }
        return when (kind.uppercase(Locale.ROOT)) {
            "USB" -> byId("harman_usb_dac")
            else -> null
        }
    }

    /**
     * Builds a stable persistence key for an output device that survives Android Bluetooth/USB reconnects.
     */
    fun deviceKeyOf(deviceName: String, kind: String): String {
        val k = kind.trim().uppercase(Locale.ROOT).ifBlank { "PHONE" }
        val normalized = deviceName.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("""[^a-z0-9]+"""), "_")
            .trim('_')
        return when (k) {
            "PHONE" -> "phone:speaker"
            "WIRED" -> if (normalized.isNotEmpty()) "wired:$normalized" else "wired:default"
            "USB" -> if (normalized.isNotEmpty()) "usb:$normalized" else "usb:default"
            "BLUETOOTH" -> if (normalized.isNotEmpty()) "bt:$normalized" else "bt:default"
            "HDMI" -> if (normalized.isNotEmpty()) "hdmi:$normalized" else "hdmi:default"
            else -> "${k.lowercase(Locale.ROOT)}:${normalized.ifEmpty { "default" }}"
        }
    }
}
