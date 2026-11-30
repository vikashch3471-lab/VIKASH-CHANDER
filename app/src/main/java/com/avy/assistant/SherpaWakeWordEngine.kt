package com.avy.assistant

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** Offline Sherpa-ONNX wake-word detector. It owns the microphone only while waiting for Hey Vicky. */
class SherpaWakeWordEngine(
    private val service: AvyListeningService,
    private val onWakeWord: () -> Unit,
    private val onError: (String) -> Unit,
) {
    companion object {
        private const val TAG = "VICKY_SherpaKWS"
        private const val SAMPLE_RATE = 16_000
        private const val MODEL_DIR = "avy_kws_model"
    }

    private val running = AtomicBoolean(false)
    @Volatile private var recorder: AudioRecord? = null
    @Volatile private var worker: Thread? = null
    private var spotter: KeywordSpotter? = null
    private var stream: OnlineStream? = null

    @Synchronized
    fun start() {
        if (running.get()) return
        try {
            // Release a previous stream before creating a new one after wake-word handoff.
            try { stream?.release() } catch (_: Exception) {}
            stream = null
            if (spotter == null) {
                val model = OnlineModelConfig(
                    transducer = OnlineTransducerModelConfig(
                        encoder = "$MODEL_DIR/encoder-epoch-13-avg-2-chunk-16-left-64.int8.onnx",
                        decoder = "$MODEL_DIR/decoder-epoch-13-avg-2-chunk-16-left-64.onnx",
                        joiner = "$MODEL_DIR/joiner-epoch-13-avg-2-chunk-16-left-64.int8.onnx",
                    ),
                    tokens = "$MODEL_DIR/tokens.txt",
                    numThreads = 2,
                    debug = false,
                    provider = "cpu",
                    modelType = "zipformer2",
                    modelingUnit = "cjkchar",
                )
                val config = KeywordSpotterConfig(
                    featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
                    modelConfig = model,
                    maxActivePaths = 4,
                    keywordsFile = "$MODEL_DIR/keywords.txt",
                    keywordsScore = 1.0f,
                    keywordsThreshold = 0.25f,
                    numTrailingBlanks = 1,
                )
                spotter = KeywordSpotter(assetManager = service.assets, config = config)
            }
            stream = spotter!!.createStream()
            val minBytes = AudioRecord.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBytes <= 0) throw IllegalStateException("AudioRecord buffer unavailable: $minBytes")
            val bufferBytes = maxOf(minBytes * 2, SAMPLE_RATE / 5 * 2)
            val audio = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferBytes,
            )
            if (audio.state != AudioRecord.STATE_INITIALIZED) {
                audio.release()
                throw IllegalStateException("AudioRecord initialization failed")
            }
            recorder = audio
            running.set(true)
            audio.startRecording()
            worker = thread(name = "VICKY-Sherpa-KWS", isDaemon = true) { process(audio) }
            Log.i(TAG, "Sherpa KWS started (16 kHz mono)")
        } catch (e: Exception) {
            Log.e(TAG, "Sherpa KWS start failed", e)
            stop()
            onError(e.message ?: e.javaClass.simpleName)
        }
    }

    private fun process(audio: AudioRecord) {
        val buffer = ShortArray(1600) // 100 ms
        try {
            while (running.get()) {
                val count = audio.read(buffer, 0, buffer.size)
                if (count <= 0) continue
                val samples = FloatArray(count) { buffer[it] / 32768.0f }
                val current = stream ?: break
                val kws = spotter ?: break
                current.acceptWaveform(samples, SAMPLE_RATE)
                while (running.get() && kws.isReady(current)) {
                    kws.decode(current)
                    val detected = kws.getResult(current).keyword
                    if (detected.equals("@HEY_VICKY", ignoreCase = true) || detected.contains("HEY_VICKY", true)) {
                        Log.i(TAG, "Wake word detected: $detected")
                        running.set(false)
                        releaseRecorder()
                        service.onSherpaWakeWordDetected()
                        onWakeWord()
                        return
                    }
                }
            }
        } catch (e: Exception) {
            if (running.get()) {
                Log.e(TAG, "Sherpa KWS processing failed", e)
                onError(e.message ?: e.javaClass.simpleName)
            }
        } finally {
            releaseRecorder()
        }
    }

    fun isRunning(): Boolean = running.get()

    @Synchronized
    fun stop() {
        running.set(false)
        releaseRecorder()
        try { stream?.release() } catch (_: Exception) {}
        stream = null
    }

    @Synchronized
    private fun releaseRecorder() {
        val audio = recorder
        recorder = null
        try { if (audio?.recordingState == AudioRecord.RECORDSTATE_RECORDING) audio.stop() } catch (_: Exception) {}
        try { audio?.release() } catch (_: Exception) {}
    }

    @Synchronized
    fun release() {
        stop()
        try { spotter?.release() } catch (_: Exception) {}
        spotter = null
    }
}
