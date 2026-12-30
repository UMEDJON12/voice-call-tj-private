package com.umedjon.voicecalltj.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.umedjon.voicecalltj.data.PrefsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * Distinct synthesized audio cues for Voice Call TJ:
 * - START: bright ascending 2-note chime (recording started, speak now)
 * - STOP: soft descending 2-note chime (recording finished, recognizing)
 * - NO_SPEECH: muted low double-pulse (no speech detected)
 * - NOT_FOUND: distinct 3-note descending cadence (contact not found)
 * - FOUND: uplifting ascending 4-note major arpeggio (contact found)
 */
object SoundFeedback {
    enum class Cue {
        START,
        STOP,
        NO_SPEECH,
        NOT_FOUND,
        FOUND,
    }

    internal data class ToneSegment(
        val freqHz: Double,
        val durationMs: Int,
        val gain: Double = 0.42,
        val harmonic: Double = 0.14,
    )

    internal const val SAMPLE_RATE = 44_100
    private val generation = AtomicLong(0L)
    @Volatile private var activeTrack: AudioTrack? = null
    @Volatile private var initialized = false

    private val pcmCache: Map<Cue, ShortArray> by lazy {
        Cue.entries.associateWith { cue -> synthesize(segmentsFor(cue)) }
    }

    fun init(@Suppress("UNUSED_PARAMETER") context: Context) {
        if (!initialized) {
            initialized = true
            // Warm up PCM buffers lazily in background on first need, not blocking app start.
        }
    }

    internal fun segmentsFor(cue: Cue): List<ToneSegment> = when (cue) {
        // Ascending crisp pair: C5 -> G5 (165 ms)
        Cue.START -> listOf(
            ToneSegment(freqHz = 523.25, durationMs = 70, gain = 0.44, harmonic = 0.16),
            ToneSegment(freqHz = 0.0, durationMs = 15, gain = 0.0, harmonic = 0.0),
            ToneSegment(freqHz = 783.99, durationMs = 80, gain = 0.48, harmonic = 0.16),
        )
        // Soft descending pair: G5 -> D5 (170 ms)
        Cue.STOP -> listOf(
            ToneSegment(freqHz = 783.99, durationMs = 70, gain = 0.40, harmonic = 0.10),
            ToneSegment(freqHz = 0.0, durationMs = 20, gain = 0.0, harmonic = 0.0),
            ToneSegment(freqHz = 587.33, durationMs = 80, gain = 0.36, harmonic = 0.08),
        )
        // Muted low double pulse: A3 -> pause -> G3 (255 ms)
        Cue.NO_SPEECH -> listOf(
            ToneSegment(freqHz = 220.0, durationMs = 85, gain = 0.38, harmonic = 0.06),
            ToneSegment(freqHz = 0.0, durationMs = 85, gain = 0.0, harmonic = 0.0),
            ToneSegment(freqHz = 196.0, durationMs = 85, gain = 0.34, harmonic = 0.06),
        )
        // Distinct 3-note descending "not found": E4 -> C#4 -> A3 (335 ms)
        Cue.NOT_FOUND -> listOf(
            ToneSegment(freqHz = 329.63, durationMs = 95, gain = 0.44, harmonic = 0.18),
            ToneSegment(freqHz = 0.0, durationMs = 20, gain = 0.0, harmonic = 0.0),
            ToneSegment(freqHz = 277.18, durationMs = 95, gain = 0.42, harmonic = 0.18),
            ToneSegment(freqHz = 0.0, durationMs = 20, gain = 0.0, harmonic = 0.0),
            ToneSegment(freqHz = 220.0, durationMs = 105, gain = 0.40, harmonic = 0.16),
        )
        // Bright ascending major arpeggio: C5 -> E5 -> G5 -> C6 (275 ms)
        Cue.FOUND -> listOf(
            ToneSegment(freqHz = 523.25, durationMs = 55, gain = 0.40, harmonic = 0.14),
            ToneSegment(freqHz = 0.0, durationMs = 10, gain = 0.0, harmonic = 0.0),
            ToneSegment(freqHz = 659.25, durationMs = 55, gain = 0.42, harmonic = 0.14),
            ToneSegment(freqHz = 0.0, durationMs = 10, gain = 0.0, harmonic = 0.0),
            ToneSegment(freqHz = 783.99, durationMs = 55, gain = 0.44, harmonic = 0.14),
            ToneSegment(freqHz = 0.0, durationMs = 10, gain = 0.0, harmonic = 0.0),
            ToneSegment(freqHz = 1046.50, durationMs = 80, gain = 0.48, harmonic = 0.12),
        )
    }

    internal fun synthesize(segments: List<ToneSegment>, sampleRate: Int = SAMPLE_RATE): ShortArray {
        val totalSamples = segments.sumOf { (it.durationMs * sampleRate) / 1000 }
        val out = ShortArray(totalSamples)
        var cursor = 0
        for (seg in segments) {
            val count = (seg.durationMs * sampleRate) / 1000
            if (count <= 0) continue
            if (seg.freqHz <= 0.0 || seg.gain <= 0.0) {
                cursor += count
                continue
            }
            val attackSamples = min(count / 4, (sampleRate * 0.008).toInt().coerceAtLeast(1))
            val releaseSamples = min(count / 2, (sampleRate * 0.025).toInt().coerceAtLeast(1))
            val twoPiF = 2.0 * PI * seg.freqHz / sampleRate
            for (i in 0 until count) {
                val env = when {
                    i < attackSamples -> i.toDouble() / attackSamples
                    i >= count - releaseSamples -> (count - 1 - i).toDouble() / releaseSamples
                    else -> 1.0
                }.coerceIn(0.0, 1.0)
                val fundamental = sin(twoPiF * i)
                val overtone = sin(twoPiF * 2.0 * i) * seg.harmonic
                val sample = (fundamental + overtone) * seg.gain * env
                val clamped = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                out[cursor + i] = clamped.toShort()
            }
            cursor += count
        }
        return out
    }

    private fun durationMsOf(cue: Cue): Long =
        segmentsFor(cue).sumOf { it.durationMs.toLong() }

    /**
     * Plays the start chime and suspends briefly until it finishes so the microphone
     * does not capture the chime itself as user speech.
     */
    suspend fun playStartAndWait() {
        if (!PrefsStore.settings.value.soundEffectsEnabled) return
        withContext(Dispatchers.IO) {
            playBlocking(Cue.START)
        }
        // Small acoustic tail so room echo settles before AudioRecord starts.
        delay(45L)
    }

    fun playStart(force: Boolean = false) = playAsync(Cue.START, force)
    fun playStop(force: Boolean = false) = playAsync(Cue.STOP, force)
    fun playNoSpeech(force: Boolean = false) = playAsync(Cue.NO_SPEECH, force)
    fun playNotFound(force: Boolean = false) = playAsync(Cue.NOT_FOUND, force)
    fun playFound(force: Boolean = false) = playAsync(Cue.FOUND, force)

    fun play(cue: Cue, force: Boolean = false) = playAsync(cue, force)

    private fun playAsync(cue: Cue, force: Boolean) {
        if (!force && !PrefsStore.settings.value.soundEffectsEnabled) return
        val gen = generation.incrementAndGet()
        Thread({
            playBlocking(cue, gen)
        }, "VoiceCallTJ-Sound-${cue.name}").apply {
            isDaemon = true
            start()
        }
    }

    private fun playBlocking(cue: Cue, expectedGen: Long = generation.incrementAndGet()) {
        stopActive()
        if (generation.get() != expectedGen) return
        val pcm = pcmCache[cue] ?: return
        val byteLen = pcm.size * 2
        if (byteLen <= 0) return

        var track: AudioTrack? = null
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            track = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(byteLen)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            if (track.state != AudioTrack.STATE_INITIALIZED) return
            if (track.write(pcm, 0, pcm.size) <= 0) return
            if (generation.get() != expectedGen) return
            activeTrack = track
            track.play()
            val sleepMs = durationMsOf(cue) + 35L
            val step = 15L
            var waited = 0L
            while (waited < sleepMs && generation.get() == expectedGen) {
                try {
                    Thread.sleep(step)
                } catch (_: InterruptedException) {
                    break
                }
                waited += step
            }
        } catch (_: Throwable) {
            // Audio cues are best-effort feedback and must never crash calling flow.
        } finally {
            if (track != null) {
                if (activeTrack === track) activeTrack = null
                runCatching {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.stop()
                }
                runCatching { track.release() }
            }
        }
    }

    private fun stopActive() {
        val prev = activeTrack ?: return
        activeTrack = null
        runCatching { prev.pause() }
        runCatching { prev.flush() }
    }
}
