package com.umedjon.voicecalltj.updates

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Byte-based download status formatter matching SmartVoice TJ's UpdateProgress. */
object UpdateProgress {
    private fun lang(): String = Locale.getDefault().language.lowercase(Locale.ROOT)

    fun formatSize(bytes: Double): String {
        val units = when (lang()) {
            "en" -> arrayOf("B", "KB", "MB", "GB")
            else -> arrayOf("Б", "КБ", "МБ", "ГБ")
        }
        var value = max(0.0, bytes)
        var idx = 0
        while (value >= 1024.0 && idx < units.lastIndex) {
            value /= 1024.0
            idx++
        }
        return if (idx == 0) {
            "${value.toLong()} ${units[idx]}"
        } else {
            String.format(Locale.getDefault(), "%.1f %s", value, units[idx])
        }
    }

    fun formatSize(bytes: Long): String = formatSize(bytes.toDouble())

    fun describe(receivedRaw: Long, total: Long, elapsedMs: Long, transferred: Long = receivedRaw): String {
        val received = max(0L, receivedRaw)
        if (total <= 0L) return formatSize(received)
        val clamped = min(received, total)
        val remaining = total - clamped
        val wholePercent = if (remaining == 0L) 100 else min(99, ((100.0 * clamped) / total).toInt())
        val percent = NumberFormat.getPercentInstance(Locale.getDefault()).format(wholePercent / 100.0)
        val base = when (lang()) {
            "tg" -> "Боргирӣ ${formatSize(clamped)} аз ${formatSize(total)} — $percent\nБоқимонда: ${formatSize(remaining)}"
            "en" -> "Downloaded ${formatSize(clamped)} of ${formatSize(total)} — $percent\nRemaining ${formatSize(remaining)}"
            else -> "Скачано ${formatSize(clamped)} из ${formatSize(total)} — $percent\nОсталось ${formatSize(remaining)}"
        }
        if (transferred <= 0L || elapsedMs < 1500L || remaining == 0L) return base

        val speed = transferred * 1000.0 / elapsedMs
        val seconds = ceil(remaining / speed).toLong().coerceAtLeast(1L)
        val minutes = 1L + (seconds - 1L) / 60L
        val duration = when {
            seconds < 60L -> "$seconds ${if (lang() == "en") "s" else "с"}"
            else -> "$minutes ${if (lang() == "en") "min" else "мин"}"
        }
        val speedLine = when (lang()) {
            "tg" -> "Суръат ${formatSize(speed)}/с. Тақрибан $duration"
            "en" -> "Speed ${formatSize(speed)}/s. About $duration"
            else -> "Скорость ${formatSize(speed)}/с. Примерно $duration"
        }
        return "$base\n$speedLine"
    }

    fun filename(version: String, code: Long): String =
        "VoiceCallTJ-${version.replace(Regex("[^A-Za-z0-9._-]"), "_")}-$code.apk"
}
