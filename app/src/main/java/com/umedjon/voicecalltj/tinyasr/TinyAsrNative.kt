package com.umedjon.voicecalltj.tinyasr

import java.io.File

object TinyAsrNative {
    @Volatile
    var loaded: Boolean = false
        private set

    @Volatile
    var loadError: String = ""
        private set

    init {
        loaded = try {
            System.loadLibrary("tinyasr_jni")
            loadError = ""
            true
        } catch (t: Throwable) {
            loadError = "${t::class.java.simpleName}:${t.message ?: "unknown"}"
            false
        }
    }

    external fun version(): Int
    external fun loadModel(asrPath: String, vadPath: String, paraPath: String, threads: Int): Long
    external fun freeModel(handle: Long)
    external fun modelLangs(handle: Long): String

    external fun loadLid(lidPath: String, vadPath: String, threads: Int): Long
    external fun freeLid(handle: Long)
    external fun detectLanguage(lidHandle: Long, pcm: FloatArray, candidates: String): String

    external fun createSession(modelHandle: Long, lang: String, beam: Int, lowCpu: Boolean): Long
    external fun pushSession(sessionHandle: Long, pcm: FloatArray): String
    external fun finishSession(sessionHandle: Long): String
    external fun freeSession(sessionHandle: Long)

    external fun transcribeFile(modelHandle: Long, lang: String, pcm: FloatArray, beam: Int): String

    /** Detect count of high-capacity ARM64 cores (matching include/tinyasr.h recommendation). */
    fun bigCoreCount(): Int {
        return runCatching {
            val caps = mutableListOf<Int>()
            var i = 0
            while (i < 16) {
                val f = File("/sys/devices/system/cpu/cpu$i/cpu_capacity")
                if (!f.exists()) break
                val v = f.readText().trim().toIntOrNull() ?: 0
                caps.add(v)
                i++
            }
            val max = caps.maxOrNull() ?: 0
            if (max <= 0) return@runCatching 2
            val big = caps.count { it * 100 >= max * 65 }
            if (caps.size >= 4) big.coerceIn(2, 4) else big.coerceIn(1, 2)
        }.getOrDefault(2)
    }
}
