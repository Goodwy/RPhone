/*
 * AudioRecord DSP Call Recording Subsystem (GitHub & RuStore Flavors Only)
 *
 * Copyright (C) 2024–2027 Goodwy
 *
 * This file is part of Rill Phone (GitHub and RuStore distribution builds ONLY).
 * It is excluded from Google Play, F-Droid, and IzzyOnDroid builds due to
 * AccessibilityService distribution policies.
 *
 * Rill Phone is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Rill Phone is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Rill Phone. If not, see <https://www.gnu.org/licenses/>.
 */

package dev.goodwy.rphone.recorder

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.Process
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.tanh

/**
 * Low-level [AudioRecord] call recording engine for non-root, non-Shizuku Android 10–15+ devices.
 *
 * Pipeline stages:
 * 1. **Smart AudioSource fallback:** Tries `VOICE_RECOGNITION` -> `VOICE_COMMUNICATION` -> `MIC`
 *    at 44.1 kHz, 16-bit PCM, Mono.
 * 2. **Hardware/OS DSP effects:** Attaches [AutomaticGainControl] (AGC) and [NoiseSuppressor] (NS)
 *    directly to `audioRecord.audioSessionId`. (`AcousticEchoCanceler` is intentionally NOT
 *    attached because it cancels earpiece bleed and would erase the remote caller's voice.)
 * 3. **Software 16-bit PCM gain multiplier:** Applies a configurable amplitude boost (default 2.0x)
 *    with optional soft-knee limiting and strict clipping protection before encoding.
 * 4. **Real-time AAC-LC (`.m4a`) encoding & muxing:** Streams processed PCM into [MediaCodec] +
 *    [MediaMuxer] with monotonic sample-accurate presentation timestamps.
 * 5. **Scoped Storage persistence:** Writes directly to `Recordings/Call` via [MediaStore]
 *    using `IS_PENDING = 1` until finalization completes (falls back to `Music/CallRecordings`
 *    on API 29–30 where `DIRECTORY_RECORDINGS` is not a standard MediaStore root).
 *
 * **Distribution notice:** Included exclusively in the `github` and `rustore` product flavors
 * (excluded from Google Play, F-Droid, and IzzyOnDroid).
 */
class CallAudioEngine(private val context: Context) {

    data class Config(
        val sampleRate: Int = DEFAULT_SAMPLE_RATE,
        val channelConfig: Int = AudioFormat.CHANNEL_IN_MONO,
        val audioFormat: Int = AudioFormat.ENCODING_PCM_16BIT,
        val aacBitRate: Int = DEFAULT_AAC_BIT_RATE,
        val gainMultiplier: Float = DEFAULT_GAIN_MULTIPLIER,
        val enableSoftLimiter: Boolean = true,
        val enableAgc: Boolean = true,
        val enableNoiseSuppressor: Boolean = true,
    )

    sealed class RecordingState {
        data object Idle : RecordingState()

        data class Recording(
            val outputUri: Uri,
            val fileName: String,
            val audioSource: Int,
            val audioSourceName: String,
            val agcEnabled: Boolean,
            val noiseSuppressorEnabled: Boolean,
            val startedAtMillis: Long,
        ) : RecordingState()

        data class Completed(
            val outputUri: Uri,
            val fileName: String,
            val durationMs: Long,
        ) : RecordingState()

        data class Error(
            val message: String,
            val cause: Throwable? = null,
        ) : RecordingState()
    }

    companion object {
        private const val TAG = "CallAudioEngine"

        const val DEFAULT_SAMPLE_RATE = 44_100
        const val DEFAULT_AAC_BIT_RATE = 128_000
        const val DEFAULT_GAIN_MULTIPLIER = 2.0f

        private const val MIN_GAIN = 0.5f
        private const val MAX_GAIN = 6.0f
        private const val PCM_MAX_AMPLITUDE = 32_767f
        private const val PCM_MIN_AMPLITUDE = -32_768f
        private const val SOFT_KNEE_THRESHOLD = 0.80f // 80% full scale before smooth compression

        private const val CODEC_TIMEOUT_US = 10_000L
        private const val STOP_JOIN_TIMEOUT_MS = 4_000L
        private const val READ_CHUNK_BYTES = 4_096

        /**
         * Ordered AudioSource fallback chain for unattenuated dual-side acoustic capture
         * using standard Android APIs (no privileged `CAPTURE_AUDIO_OUTPUT`).
         */
        private val AUDIO_SOURCE_FALLBACK_ORDER = listOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.MIC,
        )

        private fun audioSourceName(source: Int): String = when (source) {
            MediaRecorder.AudioSource.VOICE_RECOGNITION -> "VOICE_RECOGNITION"
            MediaRecorder.AudioSource.VOICE_COMMUNICATION -> "VOICE_COMMUNICATION"
            MediaRecorder.AudioSource.MIC -> "MIC"
            else -> "UNKNOWN($source)"
        }

        /**
         * Applies a safe, zero-allocation in-place gain multiplier to 16-bit little-endian PCM bytes.
         *
         * When [softLimit] is enabled, samples above [SOFT_KNEE_THRESHOLD] of full scale are smoothly
         * compressed with a `tanh` curve before hard clamping to `[-32768, 32767]`, preventing harsh
         * digital crackling on loud local speech while boosting quiet remote caller audio.
         */
        internal fun applyPcmGain(
            buffer: ByteArray,
            bytesRead: Int,
            gain: Float,
            softLimit: Boolean,
        ) {
            val safeGain = gain.coerceIn(MIN_GAIN, MAX_GAIN)
            if (abs(safeGain - 1.0f) < 0.01f) return

            val evenLength = bytesRead and 1.inv()
            val knee = PCM_MAX_AMPLITUDE * SOFT_KNEE_THRESHOLD
            val headroom = PCM_MAX_AMPLITUDE - knee

            var i = 0
            while (i < evenLength) {
                val low = buffer[i].toInt() and 0xFF
                val high = buffer[i + 1].toInt()
                val sample = ((high shl 8) or low).toShort()

                var amplified = sample * safeGain
                if (softLimit) {
                    val magnitude = abs(amplified)
                    if (magnitude > knee) {
                        val sign = if (amplified >= 0f) 1f else -1f
                        val excess = (magnitude - knee) / headroom
                        amplified = sign * (knee + headroom * tanh(excess.toDouble()).toFloat())
                    }
                }

                val clamped = amplified
                    .coerceIn(PCM_MIN_AMPLITUDE, PCM_MAX_AMPLITUDE)
                    .toInt()

                buffer[i] = (clamped and 0xFF).toByte()
                buffer[i + 1] = ((clamped shr 8) and 0xFF).toByte()
                i += 2
            }
        }
    }

    private val _state = MutableStateFlow<RecordingState>(RecordingState.Idle)
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    private val isRecordingFlag = AtomicBoolean(false)
    val isRecording: Boolean get() = isRecordingFlag.get()

    @Volatile
    private var activeGainMultiplier: Float = DEFAULT_GAIN_MULTIPLIER

    @Volatile
    private var workerThread: Thread? = null

    @Volatile
    private var audioRecord: AudioRecord? = null

    private var agc: AutomaticGainControl? = null
    private var noiseSuppressor: NoiseSuppressor? = null

    private var mediaCodec: MediaCodec? = null
    private var mediaMuxer: MediaMuxer? = null
    private var outputPfd: ParcelFileDescriptor? = null
    private var outputUri: Uri? = null

    private var muxerTrackIndex: Int = -1
    private var muxerStarted: Boolean = false
    private var totalSamplesEncoded: Long = 0L
    private var totalEncodedBytes: Long = 0L

    /** Updates the software PCM gain multiplier live while recording. */
    fun setGainMultiplier(gain: Float) {
        activeGainMultiplier = gain.coerceIn(MIN_GAIN, MAX_GAIN)
    }

    /**
     * Starts capturing, DSP-processing, encoding, and writing call audio to `Recordings/Call`.
     *
     * @param phoneNumber Optional caller number used for the output filename.
     * @param direction Optional call direction tag (e.g., `"IN"`, `"OUT"`, `"CALL"`).
     * @param config Audio format, DSP, gain, and AAC encoding settings.
     * @return `true` if the recording pipeline was initialized and the worker thread started.
     */
    @Synchronized
    fun start(
        phoneNumber: String? = null,
        direction: String = "CALL",
        config: Config = Config(),
    ): Boolean {
        if (!isRecordingFlag.compareAndSet(false, true)) {
            Log.w(TAG, "start() ignored: recording is already active")
            return false
        }

        activeGainMultiplier = config.gainMultiplier.coerceIn(MIN_GAIN, MAX_GAIN)
        muxerTrackIndex = -1
        muxerStarted = false
        totalSamplesEncoded = 0L
        totalEncodedBytes = 0L

        val fileName = buildFileName(phoneNumber, direction)
        val startedAt = System.currentTimeMillis()

        try {
            // 1. Initialize AudioRecord with smart fallback chain
            val initResult = initAudioRecordWithFallback(config)
                ?: throw IOException("Failed to initialize AudioRecord with any fallback source")
            audioRecord = initResult.record
            val selectedSource = initResult.source
            val bufferSize = initResult.bufferSizeBytes

            // 2. Attach hardware/OS DSP effects directly to the AudioRecord session
            val sessionId = initResult.record.audioSessionId
            val agcEnabled = if (config.enableAgc) attachAgc(sessionId) else false
            val nsEnabled = if (config.enableNoiseSuppressor) attachNoiseSuppressor(sessionId) else false

            // 3. Create pending MediaStore entry in Recordings/Call
            val uri = createPendingMediaStoreEntry(fileName)
                ?: throw IOException("Failed to create MediaStore entry for $fileName")
            outputUri = uri

            val pfd = context.contentResolver.openFileDescriptor(uri, "rw")
                ?: throw IOException("Failed to open ParcelFileDescriptor for $uri")
            outputPfd = pfd

            // 4. Configure MediaCodec (AAC-LC) + MediaMuxer (MPEG-4 / .m4a)
            val codec = createAacEncoder(config)
            mediaCodec = codec
            mediaMuxer = MediaMuxer(
                pfd.fileDescriptor,
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4,
            )

            // 5. Start capturing audio
            initResult.record.startRecording()
            if (initResult.record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                throw IllegalStateException(
                    "AudioRecord failed to enter RECORDSTATE_RECORDING (source=${audioSourceName(selectedSource)})"
                )
            }
            codec.start()

            val sourceName = audioSourceName(selectedSource)
            _state.value = RecordingState.Recording(
                outputUri = uri,
                fileName = fileName,
                audioSource = selectedSource,
                audioSourceName = sourceName,
                agcEnabled = agcEnabled,
                noiseSuppressorEnabled = nsEnabled,
                startedAtMillis = startedAt,
            )

            Log.i(
                TAG,
                "Recording started: file=$fileName, source=$sourceName, " +
                    "rate=${config.sampleRate}Hz, agc=$agcEnabled, ns=$nsEnabled, " +
                    "gain=${activeGainMultiplier}x"
            )

            // 6. Launch dedicated high-priority encoding loop
            workerThread = Thread(
                {
                    Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
                    runCaptureLoop(
                        record = initResult.record,
                        codec = codec,
                        readBufferSize = max(READ_CHUNK_BYTES, bufferSize / 2),
                        config = config,
                        uri = uri,
                        fileName = fileName,
                        startedAt = startedAt,
                    )
                },
                "RPhone-CallAudioEngine",
            ).apply { start() }

            return true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to start CallAudioEngine: ${t.message}", t)
            isRecordingFlag.set(false)
            cleanupResources(finalizeSuccess = false)
            _state.value = RecordingState.Error(
                message = t.localizedMessage ?: "Failed to start call recording",
                cause = t,
            )
            return false
        }
    }

    /**
     * Signals the capture loop to stop, flushes EOS through [MediaCodec], finalizes the `.m4a`
     * container, and publishes the [MediaStore] entry.
     */
    fun stop() {
        val wasRunning = isRecordingFlag.getAndSet(false)
        val thread = workerThread
        if (!wasRunning && thread == null) return

        // Interrupt AudioRecord.read() promptly if it is blocked
        runCatching { audioRecord?.stop() }

        if (thread != null && Thread.currentThread() != thread) {
            runCatching { thread.join(STOP_JOIN_TIMEOUT_MS) }
            if (thread.isAlive) {
                Log.w(TAG, "Capture thread did not terminate within ${STOP_JOIN_TIMEOUT_MS}ms")
                runCatching { thread.interrupt() }
            }
        }
        workerThread = null
    }

    private data class AudioRecordInit(
        val record: AudioRecord,
        val source: Int,
        val bufferSizeBytes: Int,
    )

    @SuppressLint("MissingPermission")
    private fun initAudioRecordWithFallback(config: Config): AudioRecordInit? {
        val minBufferSize = AudioRecord.getMinBufferSize(
            config.sampleRate,
            config.channelConfig,
            config.audioFormat,
        )
        if (minBufferSize <= 0) {
            Log.e(TAG, "Invalid AudioRecord minBufferSize=$minBufferSize for ${config.sampleRate}Hz")
            return null
        }

        val bufferSize = max(minBufferSize * 2, READ_CHUNK_BYTES * 2)

        for (source in AUDIO_SOURCE_FALLBACK_ORDER) {
            var candidate: AudioRecord? = null
            try {
                candidate = AudioRecord(
                    source,
                    config.sampleRate,
                    config.channelConfig,
                    config.audioFormat,
                    bufferSize,
                )
                if (candidate.state == AudioRecord.STATE_INITIALIZED) {
                    Log.i(TAG, "Initialized AudioRecord with source=${audioSourceName(source)}, buf=$bufferSize")
                    return AudioRecordInit(candidate, source, bufferSize)
                }
                Log.w(TAG, "AudioRecord not initialized for source=${audioSourceName(source)}")
                candidate.release()
            } catch (e: Exception) {
                Log.w(TAG, "AudioRecord failed for source=${audioSourceName(source)}: ${e.message}")
                runCatching { candidate?.release() }
            }
        }
        return null
    }

    private fun attachAgc(audioSessionId: Int): Boolean {
        return try {
            if (!AutomaticGainControl.isAvailable()) {
                Log.i(TAG, "AutomaticGainControl is not available on this device")
                return false
            }
            val effect = AutomaticGainControl.create(audioSessionId) ?: run {
                Log.w(TAG, "AutomaticGainControl.create() returned null for session=$audioSessionId")
                return false
            }
            val status = effect.setEnabled(true)
            agc = effect
            val enabled = effect.enabled
            Log.i(TAG, "AGC attached (status=$status, enabled=$enabled, session=$audioSessionId)")
            enabled
        } catch (e: Exception) {
            Log.w(TAG, "Failed to attach AGC: ${e.message}")
            false
        }
    }

    private fun attachNoiseSuppressor(audioSessionId: Int): Boolean {
        return try {
            if (!NoiseSuppressor.isAvailable()) {
                Log.i(TAG, "NoiseSuppressor is not available on this device")
                return false
            }
            val effect = NoiseSuppressor.create(audioSessionId) ?: run {
                Log.w(TAG, "NoiseSuppressor.create() returned null for session=$audioSessionId")
                return false
            }
            val status = effect.setEnabled(true)
            noiseSuppressor = effect
            val enabled = effect.enabled
            Log.i(TAG, "NoiseSuppressor attached (status=$status, enabled=$enabled, session=$audioSessionId)")
            enabled
        } catch (e: Exception) {
            Log.w(TAG, "Failed to attach NoiseSuppressor: ${e.message}")
            false
        }
    }

    private fun createAacEncoder(config: Config): MediaCodec {
        val channelCount = if (config.channelConfig == AudioFormat.CHANNEL_IN_STEREO) 2 else 1
        val format = MediaFormat.createAudioFormat(
            MediaFormat.MIMETYPE_AUDIO_AAC,
            config.sampleRate,
            channelCount,
        ).apply {
            setInteger(
                MediaFormat.KEY_AAC_PROFILE,
                MediaCodecInfo.CodecProfileLevel.AACObjectLC,
            )
            setInteger(MediaFormat.KEY_BIT_RATE, config.aacBitRate)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, READ_CHUNK_BYTES * 4)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        return codec
    }

    private fun createPendingMediaStoreEntry(fileName: String): Uri? {
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val primaryPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            "${Environment.DIRECTORY_RECORDINGS}/Call"
        } else {
            "${Environment.DIRECTORY_MUSIC}/CallRecordings"
        }

        return insertMediaStoreRow(collection, fileName, primaryPath)
            ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Rare OEM fallback if Recordings/Call is rejected
                insertMediaStoreRow(collection, fileName, "${Environment.DIRECTORY_MUSIC}/CallRecordings")
            } else {
                null
            }
    }

    private fun insertMediaStoreRow(
        collection: Uri,
        fileName: String,
        relativePath: String,
    ): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
            put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
            put(MediaStore.Audio.Media.DATE_ADDED, System.currentTimeMillis() / 1000L)
        }
        return try {
            context.contentResolver.insert(collection, values)
        } catch (e: Exception) {
            Log.w(TAG, "MediaStore insert failed for relativePath=$relativePath: ${e.message}")
            null
        }
    }

    private fun runCaptureLoop(
        record: AudioRecord,
        codec: MediaCodec,
        readBufferSize: Int,
        config: Config,
        uri: Uri,
        fileName: String,
        startedAt: Long,
    ) {
        val pcmBuffer = ByteArray(readBufferSize)
        val bufferInfo = MediaCodec.BufferInfo()
        val channelCount = if (config.channelConfig == AudioFormat.CHANNEL_IN_STEREO) 2 else 1
        val bytesPerFrame = 2 * channelCount // 16-bit PCM = 2 bytes per sample per channel
        var completedNormally = false

        try {
            while (isRecordingFlag.get()) {
                val read = record.read(pcmBuffer, 0, pcmBuffer.size)
                when {
                    read > 0 -> {
                        val evenBytes = read and 1.inv()
                        if (evenBytes <= 0) continue

                        applyPcmGain(
                            buffer = pcmBuffer,
                            bytesRead = evenBytes,
                            gain = activeGainMultiplier,
                            softLimit = config.enableSoftLimiter,
                        )

                        queuePcmToEncoder(
                            codec = codec,
                            data = pcmBuffer,
                            length = evenBytes,
                            sampleRate = config.sampleRate,
                            bytesPerFrame = bytesPerFrame,
                        )
                        drainEncoder(codec, bufferInfo, endOfStream = false)
                    }
                    read == AudioRecord.ERROR_INVALID_OPERATION ||
                        read == AudioRecord.ERROR_BAD_VALUE ||
                        read == AudioRecord.ERROR_DEAD_OBJECT -> {
                        Log.e(TAG, "Fatal AudioRecord.read() error: $read")
                        break
                    }
                    else -> {
                        // Brief pause on transient 0-byte read
                        Thread.sleep(5L)
                    }
                }
            }

            // Signal end-of-stream and drain remaining encoded AAC frames
            sendEndOfStream(codec, config.sampleRate)
            drainEncoder(codec, bufferInfo, endOfStream = true)
            completedNormally = muxerStarted && totalEncodedBytes > 0L
        } catch (t: Throwable) {
            Log.e(TAG, "Error in capture/encoding loop: ${t.message}", t)
            _state.value = RecordingState.Error(
                message = t.localizedMessage ?: "Recording interrupted",
                cause = t,
            )
        } finally {
            isRecordingFlag.set(false)
            cleanupResources(finalizeSuccess = completedNormally)

            if (completedNormally) {
                val durationMs = System.currentTimeMillis() - startedAt
                Log.i(TAG, "Recording finalized: $fileName (${totalEncodedBytes} bytes, ${durationMs}ms)")
                _state.value = RecordingState.Completed(
                    outputUri = uri,
                    fileName = fileName,
                    durationMs = durationMs,
                )
            } else if (_state.value !is RecordingState.Error) {
                _state.value = RecordingState.Idle
            }
        }
    }

    private fun queuePcmToEncoder(
        codec: MediaCodec,
        data: ByteArray,
        length: Int,
        sampleRate: Int,
        bytesPerFrame: Int,
    ) {
        var offset = 0
        while (offset < length) {
            val inputIndex = codec.dequeueInputBuffer(CODEC_TIMEOUT_US)
            if (inputIndex < 0) {
                // Drain output briefly to free encoder input buffers
                drainEncoder(codec, MediaCodec.BufferInfo(), endOfStream = false)
                continue
            }

            val inputBuffer = codec.getInputBuffer(inputIndex) ?: return
            inputBuffer.clear()
            val chunkSize = minOf(length - offset, inputBuffer.remaining())
            inputBuffer.put(data, offset, chunkSize)

            // Monotonic PTS strictly derived from sample count (no clock drift)
            val presentationTimeUs = (totalSamplesEncoded * 1_000_000L) / sampleRate
            codec.queueInputBuffer(inputIndex, 0, chunkSize, presentationTimeUs, 0)

            offset += chunkSize
            totalSamplesEncoded += chunkSize / bytesPerFrame
        }
    }

    private fun sendEndOfStream(codec: MediaCodec, sampleRate: Int) {
        val presentationTimeUs = (totalSamplesEncoded * 1_000_000L) / sampleRate
        var attempts = 0
        while (attempts < 10) {
            val inputIndex = codec.dequeueInputBuffer(CODEC_TIMEOUT_US)
            if (inputIndex >= 0) {
                codec.queueInputBuffer(
                    inputIndex,
                    0,
                    0,
                    presentationTimeUs,
                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                )
                return
            }
            attempts++
        }
        Log.w(TAG, "Could not dequeue input buffer to send EOS marker")
    }

    private fun drainEncoder(
        codec: MediaCodec,
        bufferInfo: MediaCodec.BufferInfo,
        endOfStream: Boolean,
    ) {
        val muxer = mediaMuxer ?: return
        var retries = 0

        while (true) {
            val outputIndex = codec.dequeueOutputBuffer(bufferInfo, CODEC_TIMEOUT_US)
            when {
                outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream || ++retries > 20) break
                }
                outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (muxerStarted) {
                        Log.w(TAG, "MediaCodec output format changed twice; ignoring")
                    } else {
                        val outputFormat = codec.outputFormat
                        muxerTrackIndex = muxer.addTrack(outputFormat)
                        muxer.start()
                        muxerStarted = true
                        Log.d(TAG, "MediaMuxer started with format=$outputFormat")
                    }
                }
                outputIndex >= 0 -> {
                    val encodedData = codec.getOutputBuffer(outputIndex)
                    val isCodecConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0

                    if (!isCodecConfig && encodedData != null && bufferInfo.size > 0 && muxerStarted) {
                        encodedData.position(bufferInfo.offset)
                        encodedData.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(muxerTrackIndex, encodedData, bufferInfo)
                        totalEncodedBytes += bufferInfo.size
                    }

                    codec.releaseOutputBuffer(outputIndex, false)

                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
            }
        }
    }

    @Synchronized
    private fun cleanupResources(finalizeSuccess: Boolean) {
        runCatching { agc?.release() }
        agc = null

        runCatching { noiseSuppressor?.release() }
        noiseSuppressor = null

        runCatching {
            audioRecord?.let {
                if (it.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    it.stop()
                }
                it.release()
            }
        }
        audioRecord = null

        runCatching {
            mediaCodec?.let {
                it.stop()
                it.release()
            }
        }
        mediaCodec = null

        runCatching {
            mediaMuxer?.let {
                if (muxerStarted) {
                    it.stop()
                }
                it.release()
            }
        }
        mediaMuxer = null
        muxerStarted = false
        muxerTrackIndex = -1

        runCatching { outputPfd?.close() }
        outputPfd = null

        outputUri?.let { uri ->
            if (finalizeSuccess) {
                publishMediaStoreEntry(uri)
            } else {
                deletePendingMediaStoreEntry(uri)
            }
        }
        outputUri = null
    }

    private fun publishMediaStoreEntry(uri: Uri) {
        try {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.IS_PENDING, 0)
            }
            context.contentResolver.update(uri, values, null, null)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear IS_PENDING for $uri: ${e.message}")
        }
    }

    private fun deletePendingMediaStoreEntry(uri: Uri) {
        try {
            context.contentResolver.delete(uri, null, null)
            Log.d(TAG, "Deleted incomplete MediaStore entry: $uri")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to delete incomplete MediaStore entry $uri: ${e.message}")
        }
    }

    private fun buildFileName(phoneNumber: String?, direction: String): String {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeDirection = direction
            .uppercase(Locale.US)
            .replace(Regex("[^A-Z0-9_]"), "")
            .ifBlank { "CALL" }
        val safeNumber = phoneNumber
            ?.replace(Regex("[^0-9+]"), "")
            ?.take(20)
            ?.takeIf { it.isNotBlank() }
            ?: "Unknown"
        return "Call_${safeDirection}_${safeNumber}_${timestamp}.m4a"
    }
}
