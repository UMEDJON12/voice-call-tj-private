package com.umedjon.voicecalltj

import com.umedjon.voicecalltj.audio.SoundFeedback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SoundFeedbackTest {
    @Test
    fun allFiveCuesSynthesizeDistinctValidPcmAndWav() {
        val cues = SoundFeedback.Cue.entries
        assertEquals(5, cues.size)

        val signatures = mutableSetOf<String>()
        for (cue in cues) {
            val segments = SoundFeedback.segmentsFor(cue)
            assertTrue("Empty segments for $cue", segments.isNotEmpty())
            val pcm = SoundFeedback.synthesize(segments)
            assertTrue("PCM too short for $cue", pcm.size > 10_000)

            var maxAmp = 0
            for (s in pcm) {
                val a = abs(s.toInt())
                if (a > maxAmp) maxAmp = a
            }
            assertTrue("PCM is too quiet for $cue: $maxAmp", maxAmp > 15_000)
            assertTrue("PCM clips for $cue: $maxAmp", maxAmp <= Short.MAX_VALUE)

            val wav = SoundFeedback.encodeWav(pcm)
            assertEquals(44 + pcm.size * 2, wav.size)
            assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
            assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
            assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))

            val sig = segments.joinToString(",") { "${it.freqHz.toInt()}:${it.durationMs}" }
            assertTrue("Duplicate sound pattern for $cue", signatures.add(sig))
        }

        val noSpeech = SoundFeedback.segmentsFor(SoundFeedback.Cue.NO_SPEECH)
        val notFound = SoundFeedback.segmentsFor(SoundFeedback.Cue.NOT_FOUND)
        assertNotEquals(noSpeech, notFound)
    }
}
