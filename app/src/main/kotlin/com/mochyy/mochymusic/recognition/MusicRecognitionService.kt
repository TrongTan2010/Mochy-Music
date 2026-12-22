// MusicRecognitionService.kt

package com.mochyy.mochymusic.recognition

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import com.mochyy.mochymusic.App
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.playback.audio.StreamPcmDecoder
import com.music.shazamkit.Shazam
import com.music.shazamkit.models.RecognitionResult
import com.music.shazamkit.models.RecognitionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap

object MusicRecognitionService {

    private const val RECORDING_SAMPLE_RATE = 44100
    private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
    private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT

    private const val RECORDING_DURATION_MS = 10000L
    private const val STREAM_DECODE_LIMIT_US = 21_000_000L
    private const val STREAM_SKIP_INTRO_US = 8_000_000L
    private const val STREAM_CAPTURE_WINDOW_US = 12_000_000L

    private val _recognitionStatus = MutableStateFlow<RecognitionStatus>(RecognitionStatus.Ready)
    val recognitionStatus: StateFlow<RecognitionStatus> = _recognitionStatus.asStateFlow()

    private val streamCache = ConcurrentHashMap<String, RecognitionResult>()

    fun cachedRecognition(mediaId: String): RecognitionResult? = streamCache[mediaId]

    /**
     * Recognizes the currently playing song directly from its decoded audio stream (zero mic permission,
     * works on headphones). Falls back to microphone capture if the stream is DRM-protected and mic
     * permission is already granted.
     */
    @OptIn(UnstableApi::class)
    suspend fun recognizeFromStream(
        context: Context,
        mediaId: String,
        factory: DataSource.Factory,
        uri: Uri,
        cacheKey: String,
        isDrm: Boolean,
        forceRefresh: Boolean = false,
    ): RecognitionStatus = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            streamCache[mediaId]?.let { return@withContext RecognitionStatus.Success(it) }
        }
        if (isDrm) {
            return@withContext if (hasRecordPermission(context)) {
                recognize(context).also { status ->
                    if (status is RecognitionStatus.Success) streamCache[mediaId] = status.result
                }
            } else {
                RecognitionStatus.NoMatch("DRM stream cannot be fingerprinted without microphone permission")
            }
        }
        try {
            val introBuf = ByteArrayOutputStream()
            val bodyBuf = ByteArrayOutputStream()
            var detectedSampleRate = 0
            var durationUs = 0L

            withTimeoutOrNull(14_000L) {
                StreamPcmDecoder.decode(
                    factory = factory,
                    uri = uri,
                    key = cacheKey,
                    limitUs = STREAM_DECODE_LIMIT_US,
                    onDuration = { durationUs = it },
                ) { pcm, channels, sampleRate, presentationUs ->
                    if (detectedSampleRate == 0) detectedSampleRate = sampleRate
                    val frames = pcm.remaining() / channels.coerceAtLeast(1)
                    if (frames <= 0) return@decode
                    val target = when {
                        presentationUs < STREAM_SKIP_INTRO_US -> introBuf
                        presentationUs < STREAM_SKIP_INTRO_US + STREAM_CAPTURE_WINDOW_US -> bodyBuf
                        else -> return@decode
                    }
                    // Mix down to mono 16-bit little-endian PCM
                    for (f in 0 until frames) {
                        var sum = 0
                        for (c in 0 until channels) {
                            sum += pcm.get().toInt()
                        }
                        val mono = (sum / channels).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        target.write(mono and 0xFF)
                        target.write((mono ushr 8) and 0xFF)
                    }
                }
            }

            if (detectedSampleRate <= 0) {
                return@withContext RecognitionStatus.NoMatch("Could not decode playing audio")
            }
            val bodyBytes = bodyBuf.toByteArray()
            val chosenBytes = if (bodyBytes.size >= detectedSampleRate * 2 * 4) {
                bodyBytes
            } else {
                val combined = ByteArrayOutputStream(introBuf.size() + bodyBytes.size)
                combined.write(introBuf.toByteArray())
                combined.write(bodyBytes)
                combined.toByteArray()
            }
            if (chosenBytes.size < detectedSampleRate * 2 * 3) {
                return@withContext RecognitionStatus.NoMatch("Not enough audio decoded for recognition")
            }
            val decodedAudio = DecodedAudio(
                data = chosenBytes,
                channelCount = 1,
                sampleRate = detectedSampleRate,
                pcmEncoding = AudioFormat.ENCODING_PCM_16BIT,
            )
            val resampled = AudioResampler.resample(decodedAudio, VibraSignature.REQUIRED_SAMPLE_RATE)
                .getOrElse { return@withContext RecognitionStatus.Error("Resample failed: ${it.message}") }
            val signature = VibraSignature.fromI16(resampled.data)
            val sampleDurationMs = (resampled.data.size / 2) * 1000L / VibraSignature.REQUIRED_SAMPLE_RATE
            val result = Shazam.recognize(signature, sampleDurationMs)
            result.fold(
                onSuccess = { rec ->
                    if (streamCache.size > 128) streamCache.clear()
                    streamCache[mediaId] = rec
                    RecognitionStatus.Success(rec)
                },
                onFailure = { err ->
                    val msg = err.message ?: "No match"
                    if (msg.contains("No match", ignoreCase = true)) {
                        RecognitionStatus.NoMatch(msg)
                    } else {
                        RecognitionStatus.Error(msg)
                    }
                },
            )
        } catch (e: Exception) {
            RecognitionStatus.Error(e.message ?: "Stream recognition failed")
        }
    }

    fun hasRecordPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    suspend fun recognize(context: Context): RecognitionStatus = withContext(Dispatchers.IO) {
        if (!hasRecordPermission(context)) {
            return@withContext RecognitionStatus.Error(context.getString(R.string.s3_recognition_mic_permission))
        }

        _recognitionStatus.value = RecognitionStatus.Listening

        try {

            val audioData = recordAudio()

            _recognitionStatus.value = RecognitionStatus.Processing

            val decodedAudio = DecodedAudio(
                data = audioData,
                channelCount = 1,
                sampleRate = RECORDING_SAMPLE_RATE,
                pcmEncoding = AUDIO_FORMAT
            )

            val resampledAudio = AudioResampler.resample(
                decodedAudio,
                VibraSignature.REQUIRED_SAMPLE_RATE
            ).getOrElse { error ->
                _recognitionStatus.value = RecognitionStatus.Error(
                    context.getString(R.string.s3_recognition_resample_failed, error.message.orEmpty()),
                )
                return@withContext _recognitionStatus.value
            }

            require(
                resampledAudio.channelCount == 1 &&
                resampledAudio.sampleRate == VibraSignature.REQUIRED_SAMPLE_RATE &&
                resampledAudio.pcmEncoding == AudioFormat.ENCODING_PCM_16BIT &&
                ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN &&
                resampledAudio.data.isNotEmpty() &&
                resampledAudio.data.size % 2 == 0
            ) { "Invalid audio format for fingerprint generation" }

            val signature = try {
                VibraSignature.fromI16(resampledAudio.data)
            } catch (e: Exception) {
                _recognitionStatus.value = RecognitionStatus.Error(
                    context.getString(R.string.s3_recognition_fingerprint_failed, e.message.orEmpty()),
                )
                return@withContext _recognitionStatus.value
            }

            val sampleDurationMs = (resampledAudio.data.size / 2) * 1000L / VibraSignature.REQUIRED_SAMPLE_RATE

            val result = Shazam.recognize(signature, sampleDurationMs)

            result.fold(
                onSuccess = { recognitionResult ->
                    _recognitionStatus.value = RecognitionStatus.Success(recognitionResult)
                },
                onFailure = { error ->
                    val message = error.message ?: context.getString(R.string.s3_unknown_error)
                    _recognitionStatus.value = if (message.contains("No match", ignoreCase = true)) {
                        RecognitionStatus.NoMatch(context.getString(R.string.s3_recognition_no_match))
                    } else {
                        RecognitionStatus.Error(message)
                    }
                }
            )

            _recognitionStatus.value
        } catch (e: Exception) {
            _recognitionStatus.value = RecognitionStatus.Error(e.message ?: context.getString(R.string.s3_recognition_failed))
            _recognitionStatus.value
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun recordAudio(): ByteArray = withContext(Dispatchers.IO) {
        val bufferSize = AudioRecord.getMinBufferSize(
            RECORDING_SAMPLE_RATE,
            CHANNEL_CONFIG,
            AUDIO_FORMAT
        )

        val audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            RECORDING_SAMPLE_RATE,
            CHANNEL_CONFIG,
            AUDIO_FORMAT,
            bufferSize
        )

        val outputStream = ByteArrayOutputStream()
        val buffer = ByteArray(bufferSize)
        val startTime = System.currentTimeMillis()

        try {
            if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
                error(App.string(R.string.s3_recognition_mic_unavailable))
            }
            audioRecord.startRecording()

            while (System.currentTimeMillis() - startTime < RECORDING_DURATION_MS && isActive) {
                val bytesRead = audioRecord.read(buffer, 0, bufferSize)
                if (bytesRead < 0) break
                if (bytesRead > 0) {
                    outputStream.write(buffer, 0, bytesRead)
                }
            }
        } finally {
            runCatching { audioRecord.stop() }
            audioRecord.release()
        }

        outputStream.toByteArray()
    }

    fun reset() {
        _recognitionStatus.value = RecognitionStatus.Ready
    }
}
