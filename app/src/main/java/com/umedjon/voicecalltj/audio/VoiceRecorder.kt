package com.umedjon.voicecalltj.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

data class RecordedAudio(
    val pcm: FloatArray,
    val durationMs: Long,
    val hadSpeech: Boolean,
)

class VoiceRecorder {
    companion object {
        const val SAMPLE_RATE = 16_000
        private const val MAX_DURATION_MS = 6_000L
        private const val INITIAL_SILENCE_TIMEOUT_MS = 4_200L
        private const val SPEECH_RMS_THRESHOLD = 0.018f
        private const val CHUNK_SAMPLES = 1_600 // 100 ms
    }

    private val running = AtomicBoolean(false)

    fun stop() {
        running.set(false)
    }

    @SuppressLint("MissingPermission")
    suspend fun recordUtterance(
        autoStopOnSilence: Boolean,
        silenceHangoverMs: Int,
        onAmplitude: (Float) -> Unit,
    ): RecordedAudio = withContext(Dispatchers.IO) {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(CHUNK_SAMPLES * 4)

        val audioRecord = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf,
        )
        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            audioRecord.release()
            return@withContext RecordedAudio(FloatArray(0), 0L, false)
        }

        val samples = ArrayList<Float>(SAMPLE_RATE * 4)
        val buf = ShortArray(CHUNK_SAMPLES)
        var speechDetected = false
        var silenceStartMs = 0L
        val t0 = System.currentTimeMillis()
        running.set(true)

        try {
            audioRecord.startRecording()
            while (running.get()) {
                val read = audioRecord.read(buf, 0, buf.size)
                if (read <= 0) continue
                var sumSq = 0.0
                for (i in 0 until read) {
                    val f = buf[i] / 32768f
                    samples.add(f)
                    sumSq += (f * f).toDouble()
                }
                val rms = sqrt(sumSq / read).toFloat()
                onAmplitude((rms * 8f).coerceIn(0f, 1f))
                val elapsed = System.currentTimeMillis() - t0
                if (rms >= SPEECH_RMS_THRESHOLD) {
                    speechDetected = true
                    silenceStartMs = 0L
                } else if (autoStopOnSilence) {
                    if (speechDetected) {
                        if (silenceStartMs == 0L) silenceStartMs = System.currentTimeMillis()
                        if (System.currentTimeMillis() - silenceStartMs >= silenceHangoverMs) {
                            break
                        }
                    } else if (elapsed >= INITIAL_SILENCE_TIMEOUT_MS) {
                        break
                    }
                }
                if (elapsed >= MAX_DURATION_MS) break
            }
        } finally {
            running.set(false)
            onAmplitude(0f)
            runCatching { audioRecord.stop() }
            runCatching { audioRecord.release() }
        }

        val durationMs = System.currentTimeMillis() - t0
        val pcm = FloatArray(samples.size) { samples[it] }
        RecordedAudio(pcm = pcm, durationMs = durationMs, hadSpeech = speechDetected || pcm.size >= SAMPLE_RATE / 2)
    }
}
