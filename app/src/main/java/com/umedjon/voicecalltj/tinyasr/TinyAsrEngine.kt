package com.umedjon.voicecalltj.tinyasr

import com.umedjon.voicecalltj.data.AppLang
import com.umedjon.voicecalltj.data.VoiceRecognitionResult
import org.json.JSONArray

object TinyAsrEngine {
    private val lock = Any()
    private var mTg = 0L
    private var mEnRu = 0L
    private var activeThreads = 2

    fun ensureLoaded(needTg: Boolean = true, needEnRu: Boolean = true): Boolean = synchronized(lock) {
        if (!TinyAsrNative.loaded) {
            error("libtinyasr_jni.so not loaded: ${TinyAsrNative.loadError}")
        }
        val vadPath = TinyAsrModels.fileOf("silero_vad.onnx").absolutePath
        activeThreads = TinyAsrNative.bigCoreCount()

        if (needTg && mTg == 0L && TinyAsrModels.isReady("tg.tzf")) {
            mTg = TinyAsrNative.loadModel(
                TinyAsrModels.fileOf("tg.tzf").absolutePath,
                vadPath,
                "",
                activeThreads,
            )
        }
        if (needEnRu && mEnRu == 0L && TinyAsrModels.isReady("en-ru-uk.tzf")) {
            mEnRu = TinyAsrNative.loadModel(
                TinyAsrModels.fileOf("en-ru-uk.tzf").absolutePath,
                vadPath,
                "",
                activeThreads,
            )
        }
        val tgOk = !needTg || mTg != 0L
        val ruOk = !needEnRu || mEnRu != 0L
        tgOk && ruOk
    }

    /**
     * Recognizes a short contact-name utterance offline.
     * When [dualModel] is true, runs BOTH tg.tzf and en-ru-uk.tzf on the same audio
     * so Tajik and Russian/English names work reliably without fragile 1-word LID.
     */
    fun recognizeUtterance(
        pcm: FloatArray,
        durationMs: Long,
        dualModel: Boolean,
        preferredLang: AppLang,
        beam: Int,
    ): VoiceRecognitionResult = synchronized(lock) {
        if (pcm.isEmpty()) {
            return VoiceRecognitionResult(durationMs = durationMs, error = "empty_audio")
        }
        val t0 = System.currentTimeMillis()
        try {
            val needTg = dualModel || preferredLang == AppLang.TG
            val needEnRu = dualModel || preferredLang == AppLang.RU
            val ready = ensureLoaded(needTg = needTg, needEnRu = needEnRu)
            if (!ready && mTg == 0L && mEnRu == 0L) {
                return VoiceRecognitionResult(durationMs = durationMs, error = "models_not_ready")
            }
            val safeBeam = beam.coerceIn(1, 4)
            var tgText = ""
            var ruText = ""
            if (needTg && mTg != 0L) {
                val json = TinyAsrNative.transcribeFile(mTg, "tg", pcm, safeBeam)
                tgText = joinWords(json)
            }
            if (needEnRu && mEnRu != 0L) {
                val json = TinyAsrNative.transcribeFile(mEnRu, "ru", pcm, safeBeam)
                ruText = joinWords(json)
            }
            return VoiceRecognitionResult(
                tgText = tgText,
                ruText = ruText,
                durationMs = durationMs,
                inferenceMs = System.currentTimeMillis() - t0,
            )
        } catch (t: Throwable) {
            return VoiceRecognitionResult(
                durationMs = durationMs,
                inferenceMs = System.currentTimeMillis() - t0,
                error = t.message ?: t::class.java.simpleName,
            )
        }
    }

    fun unloadAll() = synchronized(lock) {
        if (mTg != 0L) {
            runCatching { TinyAsrNative.freeModel(mTg) }
            mTg = 0L
        }
        if (mEnRu != 0L) {
            runCatching { TinyAsrNative.freeModel(mEnRu) }
            mEnRu = 0L
        }
    }

    private fun joinWords(wordsJson: String): String {
        val arr = runCatching { JSONArray(wordsJson) }.getOrNull() ?: return ""
        val sb = StringBuilder()
        for (i in 0 until arr.length()) {
            val w = arr.optJSONObject(i) ?: continue
            val t = w.optString("text").trim()
            if (t.isEmpty() || t == "\n" || t == "\n\n") continue
            val join = w.optBoolean("join", false)
            if (sb.isNotEmpty() && !join) sb.append(' ')
            sb.append(t)
        }
        return sb.toString().trim()
    }
}
