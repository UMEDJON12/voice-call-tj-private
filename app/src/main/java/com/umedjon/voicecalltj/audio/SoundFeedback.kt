package com.umedjon.voicecalltj.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.umedjon.voicecalltj.data.AppLang
import com.umedjon.voicecalltj.data.PrefsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/**
 * Reliable synthesized audio cues for Voice Call TJ:
 * - START: bright ascending 2-note chime (recording started, speak now)
 * - STOP: soft descending 2-note chime (recording finished, recognizing)
 * - NO_SPEECH: muted low double-pulse (no speech detected)
 * - NOT_FOUND: distinct 3-note descending cadence (contact not found)
 * - FOUND: uplifting ascending 4-note major arpeggio (contact found)
 *
 * Uses STREAM_MUSIC (USAGE_MEDIA) with automatic fallback to USAGE_ASSISTANCE_ACCESSIBILITY
 * when media volume is 0, plus MediaPlayer (WAV) and ToneGenerator fallbacks so cues work
 * reliably across MIUI/HyperOS, Samsung, Pixel, Tecno/Infinix and other ROMs.
 */
object SoundFeedback {
    private const val TAG = "SoundFeedback"
    internal const val SAMPLE_RATE = 44_100
    private const val TAIL_SILENCE_MS = 140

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
        val gain: Double = 0.72,
        val harmonic: Double = 0.14,
    )

    private val mainHandler: Handler by lazy { Handler(Looper.getMainLooper()) }
    private val generation = AtomicLong(0L)
    @Volatile private var appContext: Context? = null
    @Volatile private var activeTrack: AudioTrack? = null
    @Volatile private var activePlayer: MediaPlayer? = null
    @Volatile private var activeTone: ToneGenerator? = null

    private val pcmCache: Map<Cue, ShortArray> by lazy {
        Cue.entries.associateWith { cue -> synthesize(segmentsFor(cue)) }
    }

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    internal fun segmentsFor(cue: Cue): List<ToneSegment> = when (cue) {
        // Ascending crisp pair: C5 -> G5 (190 ms active + tail)
        Cue.START -> listOf(
            ToneSegment(freqHz = 523.25, durationMs = 80, gain = 0.74, harmonic = 0.16),
            ToneSegment(freqHz = 0.0, durationMs = 18, gain = 0.0, harmonic = 0.0),
            ToneSegment(freqHz = 783.99, durationMs = 92, gain = 0.78, harmonic = 0.16),
        )
        // Soft descending pair: G5 -> D5 (195 ms active + tail)
        Cue.STOP -> listOf(
            ToneSegment(freqHz = 783.99, durationMs = 80, gain = 0.68, harmonic = 0.12),
            ToneSegment(freqHz = 0.0, durationMs = 22, gain = 0.0, harmonic = 0.0),
            ToneSegment(freqHz = 587.33, durationMs = 93, gain = 0.64, harmonic = 0.10),
        )
        // Muted low double pulse: A3 -> pause -> G3 (290 ms active + tail)
        Cue.NO_SPEECH -> listOf(
            ToneSegment(freqHz = 220.0, durationMs = 95, gain = 0.70, harmonic = 0.10),
            ToneSegment(freqHz = 0.0, durationMs = 100, gain = 0.0, harmonic = 0.0),
            ToneSegment(freqHz = 196.0, durationMs = 95, gain = 0.66, harmonic = 0.10),
        )
        // Distinct 3-note descending "not found": E4 -> C#4 -> A3 (380 ms active + tail)
        Cue.NOT_FOUND -> listOf(
            ToneSegment(freqHz = 329.63, durationMs = 105, gain = 0.74, harmonic = 0.18),
            ToneSegment(freqHz = 0.0, durationMs = 25, gain = 0.0, harmonic = 0.0),
            ToneSegment(freqHz = 277.18, durationMs = 105, gain = 0.72, harmonic = 0.18),
            ToneSegment(freqHz = 0.0, durationMs = 25, gain = 0.0, harmonic = 0.0),
            ToneSegment(freqHz = 220.0, durationMs = 120, gain = 0.70, harmonic = 0.16),
        )
        // Bright ascending major arpeggio: C5 -> E5 -> G5 -> C6 (310 ms active + tail)
        Cue.FOUND -> listOf(
            ToneSegment(freqHz = 523.25, durationMs = 60, gain = 0.68, harmonic = 0.15),
            ToneSegment(freqHz = 0.0, durationMs = 12, gain = 0.0, harmonic = 0.0),
            ToneSegment(freqHz = 659.25, durationMs = 60, gain = 0.70, harmonic = 0.15),
            ToneSegment(freqHz = 0.0, durationMs = 12, gain = 0.0, harmonic = 0.0),
            ToneSegment(freqHz = 783.99, durationMs = 60, gain = 0.72, harmonic = 0.15),
            ToneSegment(freqHz = 0.0, durationMs = 12, gain = 0.0, harmonic = 0.0),
            ToneSegment(freqHz = 1046.50, durationMs = 94, gain = 0.78, harmonic = 0.14),
        )
    }

    internal fun synthesize(
        segments: List<ToneSegment>,
        sampleRate: Int = SAMPLE_RATE,
        tailSilenceMs: Int = TAIL_SILENCE_MS,
    ): ShortArray {
        val activeSamples = segments.sumOf { (it.durationMs * sampleRate) / 1000 }
        val tailSamples = (tailSilenceMs * sampleRate) / 1000
        val raw = DoubleArray(activeSamples + tailSamples)
        var cursor = 0
        var peak = 0.0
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
                val v = (sin(twoPiF * i) + sin(twoPiF * 2.0 * i) * seg.harmonic) * seg.gain * env
                raw[cursor + i] = v
                val av = abs(v)
                if (av > peak) peak = av
            }
            cursor += count
        }
        // Normalize softly only if needed so peaks stay clean without clipping.
        val scale = if (peak > 0.90) 0.90 / peak else 1.0
        return ShortArray(raw.size) { idx ->
            val clamped = (raw[idx] * scale * Short.MAX_VALUE)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            clamped.toShort()
        }
    }

    internal fun encodeWav(pcm: ShortArray, sampleRate: Int = SAMPLE_RATE): ByteArray {
        val dataSize = pcm.size * 2
        val totalSize = 44 + dataSize
        val buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt(36 + dataSize)
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(16) // PCM chunk size
        buf.putShort(1) // PCM format
        buf.putShort(1) // Mono
        buf.putInt(sampleRate)
        buf.putInt(sampleRate * 2) // byte rate
        buf.putShort(2) // block align
        buf.putShort(16) // bits per sample
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(dataSize)
        for (sample in pcm) {
            buf.putShort(sample)
        }
        return buf.array()
    }

    private fun activeDurationMs(cue: Cue): Long =
        segmentsFor(cue).sumOf { it.durationMs.toLong() }

    /**
     * Plays the start chime and suspends until it finishes so the microphone
     * does not record the chime itself as speech.
     */
    suspend fun playStartAndWait() {
        if (!PrefsStore.settings.value.soundEffectsEnabled) return
        withContext(Dispatchers.IO) {
            playBlocking(Cue.START, generation.incrementAndGet(), showUserHint = false)
        }
        delay(60L)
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
        Thread(
            {
                playBlocking(cue, gen, showUserHint = force)
            },
            "VoiceCallTJ-Sound-${cue.name}",
        ).apply {
            isDaemon = true
            start()
        }
    }

    private fun chooseUsage(ctx: Context?): Pair<Int, Boolean> {
        val am = ctx?.getSystemService(AudioManager::class.java) ?: return AudioAttributes.USAGE_MEDIA to false
        val musicVol = runCatching { am.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(1)
        val a11yVol = runCatching { am.getStreamVolume(AudioManager.STREAM_ACCESSIBILITY) }.getOrDefault(0)
        return when {
            musicVol > 0 -> AudioAttributes.USAGE_MEDIA to false
            a11yVol > 0 -> AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY to false
            else -> AudioAttributes.USAGE_MEDIA to true
        }
    }

    private fun showHint(textRu: String, textTg: String) {
        val ctx = appContext ?: return
        val msg = if (PrefsStore.settings.value.language == AppLang.TG) textTg else textRu
        mainHandler.post {
            runCatching { Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show() }
        }
    }

    private fun playBlocking(cue: Cue, expectedGen: Long, showUserHint: Boolean) {
        stopActive()
        if (generation.get() != expectedGen) return
        val ctx = appContext
        val (usage, bothMuted) = chooseUsage(ctx)
        if (showUserHint && bothMuted) {
            showHint(
                "Громкость мультимедиа на нуле — прибавьте громкость",
                "Садои мултимедиа дар сифр аст — садоро зиёд кунед",
            )
        }

        val pcm = pcmCache[cue] ?: return
        var played = playViaAudioTrack(cue, pcm, usage, expectedGen)
        if (!played && generation.get() == expectedGen && ctx != null) {
            Log.w(TAG, "AudioTrack failed for $cue, trying MediaPlayer WAV fallback")
            played = playViaMediaPlayer(ctx, cue, pcm, usage, expectedGen)
        }
        if (!played && generation.get() == expectedGen) {
            Log.w(TAG, "MediaPlayer failed for $cue, trying ToneGenerator fallback")
            played = playViaToneGenerator(cue, expectedGen)
        }
        if (!played && showUserHint && generation.get() == expectedGen) {
            showHint(
                "Не удалось воспроизвести звуковой сигнал",
                "Овози ишоратӣ навохта нашуд",
            )
        }
    }

    private fun playViaAudioTrack(cue: Cue, pcm: ShortArray, usage: Int, expectedGen: Long): Boolean {
        var track: AudioTrack? = null
        return try {
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            val byteSize = maxOf(if (minBuf > 0) minBuf * 2 else 16_384, 16_384)
            val attrs = AudioAttributes.Builder()
                .setUsage(usage)
                .setContentType(
                    if (usage == AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY) {
                        AudioAttributes.CONTENT_TYPE_SONIFICATION
                    } else {
                        AudioAttributes.CONTENT_TYPE_MUSIC
                    },
                )
                .build()
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            track = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(byteSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            if (track.state != AudioTrack.STATE_INITIALIZED) {
                Log.w(TAG, "AudioTrack not initialized for $cue (state=${track.state}, usage=$usage)")
                return false
            }
            runCatching { track.setVolume(AudioTrack.getMaxVolume()) }
            activeTrack = track
            track.play()

            val chunkSize = 2_048
            var offset = 0
            while (offset < pcm.size && generation.get() == expectedGen) {
                val toWrite = min(chunkSize, pcm.size - offset)
                val written = track.write(pcm, offset, toWrite, AudioTrack.WRITE_BLOCKING)
                if (written < 0) {
                    Log.w(TAG, "AudioTrack write error=$written for $cue")
                    return false
                }
                if (written == 0) {
                    Thread.sleep(5L)
                } else {
                    offset += written
                }
            }
            if (generation.get() != expectedGen) return true

            val maxWaitMs = activeDurationMs(cue) + TAIL_SILENCE_MS + 350L
            val deadline = System.currentTimeMillis() + maxWaitMs
            while (generation.get() == expectedGen && System.currentTimeMillis() < deadline) {
                val head = runCatching { track.playbackHeadPosition }.getOrDefault(pcm.size)
                if (head >= pcm.size - 128) break
                Thread.sleep(15L)
            }
            // Extra safety drain so the last note never gets truncated by audio HAL.
            if (generation.get() == expectedGen) Thread.sleep(55L)
            true
        } catch (t: Throwable) {
            Log.e(TAG, "AudioTrack exception for $cue", t)
            false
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

    private fun wavFileFor(ctx: Context, cue: Cue, pcm: ShortArray): File {
        val dir = File(ctx.cacheDir, "sound_cues_v2")
        if (!dir.isDirectory) dir.mkdirs()
        val f = File(dir, "${cue.name.lowercase()}.wav")
        val expectedLen = 44L + pcm.size * 2L
        if (!f.isFile || f.length() != expectedLen) {
            val wav = encodeWav(pcm)
            FileOutputStream(f).use { out ->
                out.write(wav)
                out.flush()
            }
        }
        return f
    }

    private fun playViaMediaPlayer(ctx: Context, cue: Cue, pcm: ShortArray, usage: Int, expectedGen: Long): Boolean {
        var player: MediaPlayer? = null
        return try {
            val wavFile = wavFileFor(ctx, cue, pcm)
            val attrs = AudioAttributes.Builder()
                .setUsage(usage)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            player = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(wavFile.absolutePath)
                setVolume(1f, 1f)
                prepare()
            }
            if (generation.get() != expectedGen) return true
            activePlayer = player
            player.start()
            val maxWaitMs = activeDurationMs(cue) + TAIL_SILENCE_MS + 450L
            val deadline = System.currentTimeMillis() + maxWaitMs
            while (generation.get() == expectedGen && System.currentTimeMillis() < deadline) {
                val playing = runCatching { player.isPlaying }.getOrDefault(false)
                if (!playing) break
                Thread.sleep(20L)
            }
            true
        } catch (t: Throwable) {
            Log.e(TAG, "MediaPlayer exception for $cue", t)
            false
        } finally {
            if (player != null) {
                if (activePlayer === player) activePlayer = null
                runCatching {
                    if (player.isPlaying) player.stop()
                }
                runCatching { player.release() }
            }
        }
    }

    private fun playViaToneGenerator(cue: Cue, expectedGen: Long): Boolean {
        var tg: ToneGenerator? = null
        return try {
            tg = ToneGenerator(AudioManager.STREAM_MUSIC, 95)
            activeTone = tg
            val seq = when (cue) {
                Cue.START -> listOf(ToneGenerator.TONE_PROP_ACK to 90)
                Cue.STOP -> listOf(ToneGenerator.TONE_PROP_BEEP to 90)
                Cue.NO_SPEECH -> listOf(ToneGenerator.TONE_PROP_BEEP2 to 180)
                Cue.NOT_FOUND -> listOf(ToneGenerator.TONE_PROP_NACK to 220)
                Cue.FOUND -> listOf(ToneGenerator.TONE_PROP_PROMPT to 180)
            }
            for ((tone, dur) in seq) {
                if (generation.get() != expectedGen) break
                tg.startTone(tone, dur)
                Thread.sleep(dur + 80L)
            }
            true
        } catch (t: Throwable) {
            Log.e(TAG, "ToneGenerator exception for $cue", t)
            false
        } finally {
            if (tg != null) {
                if (activeTone === tg) activeTone = null
                runCatching { tg.stopTone() }
                runCatching { tg.release() }
            }
        }
    }

    private fun stopActive() {
        activeTrack?.let { prev ->
            activeTrack = null
            runCatching { prev.pause() }
            runCatching { prev.flush() }
        }
        activePlayer?.let { prev ->
            activePlayer = null
            runCatching {
                if (prev.isPlaying) prev.stop()
            }
        }
        activeTone?.let { prev ->
            activeTone = null
            runCatching { prev.stopTone() }
        }
    }
}
