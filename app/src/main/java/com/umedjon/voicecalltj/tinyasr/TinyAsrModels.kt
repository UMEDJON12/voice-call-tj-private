package com.umedjon.voicecalltj.tinyasr

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

data class TinyAsrModelSpec(
    val plainName: String,
    val url: String,
    val label: String,
    val minBytes: Long,
    val bundledAsset: String,
)

data class TinyAsrModelsState(
    val busy: Boolean = false,
    val ready: Boolean = false,
    val statusText: String = "",
    val progressPercent: Int = 0,
    val error: String = "",
)

object TinyAsrModels {
    private const val HF_BASE = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/"

    val SPECS = listOf(
        TinyAsrModelSpec(
            plainName = "silero_vad.onnx",
            url = HF_BASE + "silero_vad.onnx.gz",
            label = "Silero VAD",
            minBytes = 1_500_000L,
            bundledAsset = "tinyasr/silero_vad.onnx",
        ),
        TinyAsrModelSpec(
            plainName = "tg.tzf",
            url = HF_BASE + "tg.tzf.gz",
            label = "Таджикский (tg)",
            minBytes = 30_000_000L,
            bundledAsset = "tinyasr/tg.tzf.gzip",
        ),
        TinyAsrModelSpec(
            plainName = "en-ru-uk.tzf",
            url = HF_BASE + "en-ru-uk.tzf.gz",
            label = "Русский / Английский (en-ru-uk)",
            minBytes = 30_000_000L,
            bundledAsset = "tinyasr/en-ru-uk.tzf.gzip",
        ),
    )

    private lateinit var appContext: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(TinyAsrModelsState())
    val state: StateFlow<TinyAsrModelsState> = _state.asStateFlow()

    fun init(context: Context) {
        appContext = context.applicationContext
        refreshStatus()
        scope.launch {
            ensureBundledExtracted()
        }
    }

    fun modelsDir(): File = File(appContext.filesDir, "tinyasr_models").apply { mkdirs() }
    fun fileOf(plainName: String): File = File(modelsDir(), plainName)

    fun isReady(plainName: String): Boolean {
        val spec = SPECS.firstOrNull { it.plainName == plainName } ?: return false
        val f = fileOf(plainName)
        return f.exists() && f.length() >= spec.minBytes
    }

    fun allReady(): Boolean = SPECS.all { isReady(it.plainName) }

    suspend fun ensureBundledExtracted(): Boolean = mutex.withLock {
        val missing = SPECS.filter { !isReady(it.plainName) }
        if (missing.isEmpty()) {
            refreshStatus()
            return@withLock true
        }
        _state.value = _state.value.copy(busy = true, error = "", progressPercent = 5)
        try {
            missing.forEachIndexed { idx, spec ->
                val out = fileOf(spec.plainName)
                val tmp = File(modelsDir(), "${spec.plainName}.tmp")
                _state.value = _state.value.copy(
                    busy = true,
                    statusText = "${spec.label}…",
                    progressPercent = (idx * 100) / missing.size,
                )
                appContext.assets.open(spec.bundledAsset).use { raw ->
                    val input = if (spec.bundledAsset.endsWith(".gzip")) GZIPInputStream(raw) else raw
                    input.use { src ->
                        FileOutputStream(tmp).use { dst ->
                            src.copyTo(dst, bufferSize = 64 * 1024)
                        }
                    }
                }
                if (tmp.length() < spec.minBytes) {
                    tmp.delete()
                    error("Asset ${spec.bundledAsset} too small: ${tmp.length()}")
                }
                if (out.exists()) out.delete()
                if (!tmp.renameTo(out)) {
                    tmp.copyTo(out, overwrite = true)
                    tmp.delete()
                }
            }
            _state.value = _state.value.copy(busy = false, progressPercent = 100, error = "")
            refreshStatus()
            true
        } catch (t: Throwable) {
            _state.value = _state.value.copy(
                busy = false,
                error = t.message ?: t::class.java.simpleName,
            )
            refreshStatus()
            false
        }
    }

    fun downloadMissing() {
        if (_state.value.busy) return
        scope.launch {
            mutex.withLock {
                val missing = SPECS.filter { !isReady(it.plainName) }
                if (missing.isEmpty()) {
                    refreshStatus()
                    return@withLock
                }
                _state.value = _state.value.copy(busy = true, error = "", progressPercent = 0)
                try {
                    missing.forEachIndexed { idx, spec ->
                        _state.value = _state.value.copy(
                            busy = true,
                            statusText = spec.label,
                            progressPercent = (idx * 100) / missing.size,
                        )
                        val tmp = File(modelsDir(), "${spec.plainName}.tmp")
                        val out = fileOf(spec.plainName)
                        val req = Request.Builder().url(spec.url).build()
                        client.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) error("HTTP ${resp.code}: ${spec.plainName}")
                            val body = resp.body ?: error("Empty response: ${spec.plainName}")
                            GZIPInputStream(body.byteStream()).use { gz ->
                                FileOutputStream(tmp).use { fos ->
                                    gz.copyTo(fos, bufferSize = 64 * 1024)
                                }
                            }
                        }
                        if (tmp.length() < spec.minBytes) {
                            tmp.delete()
                            error("File ${spec.plainName} truncated")
                        }
                        if (out.exists()) out.delete()
                        if (!tmp.renameTo(out)) {
                            tmp.copyTo(out, overwrite = true)
                            tmp.delete()
                        }
                    }
                    _state.value = _state.value.copy(busy = false, progressPercent = 100, error = "")
                } catch (t: Throwable) {
                    _state.value = _state.value.copy(
                        busy = false,
                        error = t.message ?: t::class.java.simpleName,
                    )
                }
                refreshStatus()
            }
        }
    }

    fun refreshStatus() {
        var bytes = 0L
        var readyCount = 0
        val lines = mutableListOf<String>()
        for (spec in SPECS) {
            val f = fileOf(spec.plainName)
            if (f.exists() && f.length() >= spec.minBytes) {
                readyCount++
                bytes += f.length()
                lines.add("✓ ${spec.label} (${formatMb(f.length())})")
            } else {
                lines.add("✗ ${spec.label}")
            }
        }
        val ok = readyCount == SPECS.size
        _state.value = _state.value.copy(
            ready = ok,
            statusText = lines.joinToString("\n"),
            progressPercent = if (ok) 100 else _state.value.progressPercent,
        )
    }

    private fun formatMb(bytes: Long): String =
        String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}
