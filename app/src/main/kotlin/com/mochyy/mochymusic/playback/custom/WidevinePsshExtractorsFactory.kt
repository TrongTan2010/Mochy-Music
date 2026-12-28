package com.mochyy.mochymusic.playback.custom

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.DrmInitData
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.TrackOutput
import java.nio.ByteBuffer

/**
 * Injects out-of-band Widevine PSSH [DrmInitData] into extracted audio track formats when the
 * container itself (e.g. Spotify's progressive CENC MP4 files, whose PSSH lives in
 * `seektables.scdn.co`) omits an in-band `pssh` atom from `moov`.
 */
@UnstableApi
internal class WidevinePsshExtractorsFactory(
    private val delegate: ExtractorsFactory,
    widevineInitData: List<ByteArray>,
) : ExtractorsFactory {

    private val schemeDatas: List<DrmInitData.SchemeData> = widevineInitData
        .mapNotNull(::normalizeWidevinePssh)
        .map { pssh -> DrmInitData.SchemeData(C.WIDEVINE_UUID, MimeTypes.AUDIO_MP4, pssh) }

    override fun createExtractors(): Array<Extractor> =
        wrapExtractors(delegate.createExtractors())

    override fun createExtractors(
        uri: Uri,
        responseHeaders: Map<String, List<String>>,
    ): Array<Extractor> = wrapExtractors(delegate.createExtractors(uri, responseHeaders))

    private fun wrapExtractors(extractors: Array<Extractor>): Array<Extractor> {
        if (schemeDatas.isEmpty()) return extractors
        return Array(extractors.size) { index ->
            PsshExtractor(extractors[index], schemeDatas)
        }
    }

    private class PsshExtractor(
        private val delegate: Extractor,
        private val schemeDatas: List<DrmInitData.SchemeData>,
    ) : Extractor by delegate {
        override fun init(output: ExtractorOutput) {
            delegate.init(PsshExtractorOutput(output, schemeDatas))
        }
    }

    private class PsshExtractorOutput(
        private val delegate: ExtractorOutput,
        private val schemeDatas: List<DrmInitData.SchemeData>,
    ) : ExtractorOutput by delegate {
        override fun track(id: Int, type: Int): TrackOutput {
            val base = delegate.track(id, type)
            return if (type == C.TRACK_TYPE_AUDIO || type == C.TRACK_TYPE_UNKNOWN || type == C.TRACK_TYPE_DEFAULT) {
                PsshTrackOutput(base, schemeDatas)
            } else {
                base
            }
        }
    }

    private class PsshTrackOutput(
        private val delegate: TrackOutput,
        private val schemeDatas: List<DrmInitData.SchemeData>,
    ) : TrackOutput by delegate {
        override fun format(format: Format) {
            val merged = mergeWidevineSchemeDatas(format.drmInitData, schemeDatas)
            val updated = if (merged !== format.drmInitData) {
                format.buildUpon().setDrmInitData(merged).build()
            } else {
                format
            }
            delegate.format(updated)
        }
    }

    companion object {
        private val WidevineSystemId = byteArrayOf(
            0xed.toByte(), 0xef.toByte(), 0x8b.toByte(), 0xa9.toByte(),
            0x79, 0xd6.toByte(), 0x4a, 0xce.toByte(),
            0xa3.toByte(), 0xc8.toByte(), 0x27, 0xdc.toByte(),
            0xd5.toByte(), 0x1d, 0x21, 0xed.toByte(),
        )

        fun wrap(delegate: ExtractorsFactory, widevineInitData: List<ByteArray>): ExtractorsFactory =
            if (widevineInitData.isEmpty()) delegate else WidevinePsshExtractorsFactory(delegate, widevineInitData)

        /**
         * Returns [raw] unchanged when it already starts with a full ISO BMFF `pssh` atom;
         * otherwise wraps raw Widevine protobuf init data in a valid version-0 `pssh` box so
         * Media3's `FrameworkMediaDrm` and Android's CDM accept it on every API level.
         */
        internal fun normalizeWidevinePssh(raw: ByteArray): ByteArray? {
            if (raw.isEmpty()) return null
            if (isFullPsshAtom(raw)) return raw
            val size = 32 + raw.size
            return ByteBuffer.allocate(size)
                .putInt(size)
                .put('p'.code.toByte())
                .put('s'.code.toByte())
                .put('s'.code.toByte())
                .put('h'.code.toByte())
                .putInt(0)
                .put(WidevineSystemId)
                .putInt(raw.size)
                .put(raw)
                .array()
        }

        internal fun isFullPsshAtom(bytes: ByteArray): Boolean =
            bytes.size >= 32 &&
                bytes[4] == 'p'.code.toByte() &&
                bytes[5] == 's'.code.toByte() &&
                bytes[6] == 's'.code.toByte() &&
                bytes[7] == 'h'.code.toByte()

        internal fun mergeWidevineInitData(
            existing: DrmInitData?,
            widevineInitData: List<ByteArray>,
        ): DrmInitData? {
            val extra = widevineInitData
                .mapNotNull(::normalizeWidevinePssh)
                .map { pssh -> DrmInitData.SchemeData(C.WIDEVINE_UUID, MimeTypes.AUDIO_MP4, pssh) }
            return mergeWidevineSchemeDatas(existing, extra)
        }

        internal fun mergeWidevineSchemeDatas(
            existing: DrmInitData?,
            extra: List<DrmInitData.SchemeData>,
        ): DrmInitData? {
            if (extra.isEmpty()) return existing
            val alreadyHasWidevine = existing != null && (0 until existing.schemeDataCount).any { i ->
                val sd = existing.get(i)
                sd.matches(C.WIDEVINE_UUID) && sd.hasData()
            }
            if (alreadyHasWidevine) return existing
            val schemeType = existing?.schemeType ?: C.CENC_TYPE_cenc
            val combined = buildList {
                if (existing != null) {
                    for (i in 0 until existing.schemeDataCount) {
                        add(existing.get(i))
                    }
                }
                addAll(extra)
            }
            return DrmInitData(schemeType, combined)
        }
    }
}
