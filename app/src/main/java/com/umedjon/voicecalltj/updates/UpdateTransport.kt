package com.umedjon.voicecalltj.updates

import com.umedjon.voicecalltj.BuildConfig
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.regex.Pattern
import javax.net.ssl.SSLException

/** Bounded, resumable, cancellable HTTPS transport ported from SmartVoice TJ's UpdateTransport. */
class UpdateTransport {
    interface Listener {
        fun phase(text: String)
        fun progress(stored: Long, size: Long, transferred: Long, elapsedMs: Long)
        fun event(stage: String, details: String) {}
    }

    class Cancel {
        private val cancelled = AtomicBoolean(false)
        @Volatile private var active: HttpURLConnection? = null

        fun get(): Boolean = cancelled.get()

        fun cancel() {
            cancelled.set(true)
            val c = active ?: return
            Thread({
                runCatching { c.disconnect() }
            }, "VoiceCallTJUpdateCancel").apply {
                isDaemon = true
                start()
            }
        }

        fun check() {
            if (get()) throw InterruptedIOException("Скачивание отменено")
        }

        fun bind(c: HttpURLConnection) {
            active = c
            if (get()) {
                c.disconnect()
                check()
            }
        }

        fun clear(c: HttpURLConnection) {
            if (active === c) active = null
        }
    }

    class Failure(
        message: String,
        val retry: Boolean,
        val discard: Boolean,
        val retrySeconds: Int = 0,
    ) : IOException(message)

    private fun allowed(u: URL): Boolean {
        val h = u.host.lowercase(Locale.ROOT)
        return u.protocol == "https" &&
            u.userInfo == null &&
            (u.port == -1 || u.port == 443) &&
            u.ref == null &&
            h in ALLOWED_HOSTS
    }

    private fun open(
        address: String,
        offset: Long,
        end: Long,
        cancel: Cancel,
        listener: Listener,
        connectMs: Int = CONNECT_MS,
        readMs: Int = READ_MS,
    ): HttpURLConnection {
        var url = URL(address)
        val start = System.nanoTime()
        for (redirects in 0 until 6) {
            cancel.check()
            if (!allowed(url)) throw Failure("Недопустимый сервер обновлений", retry = false, discard = false)
            val c = url.openConnection() as HttpURLConnection
            var returned = false
            try {
                c.connectTimeout = connectMs
                c.readTimeout = readMs
                c.instanceFollowRedirects = false
                c.useCaches = false
                c.setRequestProperty("User-Agent", "VoiceCallTJ-Android-Updater/${BuildConfig.VERSION_NAME}")
                c.setRequestProperty("Accept-Encoding", "identity")
                c.setRequestProperty("Cache-Control", "no-cache")
                if (offset >= 0L) {
                    val rangeEnd = if (end >= 0L) end.toString() else ""
                    c.setRequestProperty("Range", "bytes=$offset-$rangeEnd")
                }
                cancel.bind(c)
                listener.event("request", "host=${url.host} redirect=$redirects offset=$offset")
                val status = c.responseCode
                cancel.check()
                listener.event("response", "host=${url.host} status=$status redirect=$redirects waitMs=${millis(start)}")
                if (status in listOf(301, 302, 303, 307, 308)) {
                    val next = c.getHeaderField("Location")
                        ?: throw Failure("Сервер не сообщил адрес файла обновления", retry = false, discard = false)
                    url = URL(url, next)
                    continue
                }
                returned = true
                return c
            } finally {
                if (!returned) {
                    cancel.clear(c)
                    c.disconnect()
                }
            }
        }
        throw Failure("Слишком много перенаправлений обновления", retry = false, discard = false)
    }

    private fun millis(start: Long): Long = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(0L)

    private fun length(c: HttpURLConnection): Long =
        c.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L

    private fun range(c: HttpURLConnection): LongArray {
        val value = c.getHeaderField("Content-Range").orEmpty()
        val m = CONTENT_RANGE.matcher(value)
        if (!m.matches()) throw Failure("Сервер вернул неверный диапазон APK", retry = false, discard = true)
        return try {
            longArrayOf(m.group(1)!!.toLong(), m.group(2)!!.toLong(), m.group(3)!!.toLong())
        } catch (_: NumberFormatException) {
            throw Failure("Сервер вернул неверный диапазон APK", retry = false, discard = true)
        }
    }

    private fun identity(c: HttpURLConnection) {
        val v = c.getHeaderField("Content-Encoding")
        if (!v.isNullOrEmpty() && !v.equals("identity", ignoreCase = true)) {
            throw Failure("Сервер изменил формат APK при передаче", retry = false, discard = true)
        }
    }

    private fun http(c: HttpURLConnection, apk: Boolean): Failure {
        val code = c.responseCode
        val delay = c.getHeaderField("Retry-After")?.toIntOrNull()?.coerceIn(0, 10) ?: 0
        val retry = code in listOf(408, 429, 500, 502, 503, 504) || (apk && code == 404)
        val msg = if (code == 404) "Файл обновления временно недоступен на сервере" else "Сервер обновлений вернул код $code"
        return Failure(msg, retry = retry, discard = false, retrySeconds = delay)
    }

    private fun retryable(e: IOException): Boolean =
        if (e is Failure) e.retry else (e !is SSLException && e !is FileNotFoundException)

    private fun retry(e: IOException, attempt: Int, cancel: Cancel, listener: Listener) {
        cancel.check()
        listener.event("failure", "attempt=$attempt type=${e::class.java.simpleName} retryable=${retryable(e)}")
        if (attempt >= ATTEMPTS || !retryable(e)) throw e
        listener.phase("Связь прервана. Повторная попытка ${attempt + 1} из $ATTEMPTS…")
        val waitMs = if (e is Failure && e.retrySeconds > 0) e.retrySeconds * 1000L else if (attempt == 1) 1000L else 3000L
        var n = 0L
        while (n < waitMs) {
            cancel.check()
            try {
                Thread.sleep(minOf(100L, waitMs - n))
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                throw InterruptedIOException("Ожидание прервано")
            }
            n += 100L
        }
    }

    /** Returns null only for genuine HTTP 404 on metadata endpoint. */
    fun metadata(address: String, cancel: Cancel, listener: Listener, limit: Int = 256 * 1024): ByteArray? {
        var attempt = 1
        while (true) {
            var c: HttpURLConnection? = null
            try {
                listener.phase("Проверяем обновления…")
                c = open(address, -1L, -1L, cancel, listener, CONNECT_MS, READ_MS)
                val status = c.responseCode
                if (status == 404) return null
                if (status != 200) throw http(c, apk = false)
                val bytes = ByteArrayOutputStream()
                c.inputStream.use { inp ->
                    val block = ByteArray(8192)
                    while (true) {
                        val n = inp.read(block)
                        if (n < 0) break
                        cancel.check()
                        if (bytes.size() + n > limit) {
                            throw Failure("Описание обновления слишком большое", retry = false, discard = false)
                        }
                        bytes.write(block, 0, n)
                    }
                }
                cancel.check()
                return bytes.toByteArray()
            } catch (e: IOException) {
                retry(e, attempt, cancel, listener)
                attempt++
            } finally {
                if (c != null) {
                    cancel.clear(c)
                    c.disconnect()
                }
            }
        }
    }

    /** Public 1-byte readiness check before offering download dialog. */
    fun probe(spec: UpdateInfo, cancel: Cancel, listener: Listener) {
        var attempt = 1
        while (true) {
            var c: HttpURLConnection? = null
            try {
                c = open(spec.apkUrl, 0L, 0L, cancel, listener)
                val status = c.responseCode
                identity(c)
                when (status) {
                    206 -> {
                        val r = range(c)
                        if (r[0] != 0L || r[1] != 0L || r[2] != spec.size) {
                            throw Failure("Размер APK на сервере отличается от описания", retry = false, discard = true)
                        }
                    }
                    200 -> {
                        val len = length(c)
                        if (len >= 0L && len != spec.size) {
                            throw Failure("Размер APK на сервере отличается от описания", retry = false, discard = true)
                        }
                    }
                    else -> throw http(c, apk = true)
                }
                c.inputStream.use { inp ->
                    if (inp.read() < 0) throw EOFException("Сервер вернул пустой APK")
                }
                cancel.check()
                listener.event("ready", "code=${spec.versionCode} size=${spec.size}")
                return
            } catch (e: IOException) {
                retry(e, attempt, cancel, listener)
                attempt++
            } finally {
                if (c != null) {
                    cancel.clear(c)
                    c.disconnect()
                }
            }
        }
    }

    /** Resumable download into [part], verifying exact length and SHA-256 at the end. */
    fun download(spec: UpdateInfo, part: File, cancel: Cancel, listener: Listener) {
        val start = System.nanoTime()
        var transferred = 0L
        if (part.exists() && (!part.isFile || part.length() > spec.size)) discard(part)
        var attempt = 1
        while (true) {
            var c: HttpURLConnection? = null
            var offset = if (part.isFile) part.length() else 0L
            try {
                cancel.check()
                if (offset == spec.size) {
                    listener.phase("Проверяем скачанный APK…")
                    verifyHash(part, spec, cancel)
                    listener.progress(offset, spec.size, transferred, millis(start))
                    return
                }
                listener.phase(
                    if (offset > 0L) "Подключение к серверу. Продолжим с ${offset / 1_048_576L} МБ…"
                    else "Подключение к серверу…"
                )
                c = open(spec.apkUrl, if (offset > 0L) offset else -1L, -1L, cancel, listener)
                val status = c.responseCode
                identity(c)
                val remaining: Long
                when {
                    status == 206 -> {
                        val r = range(c)
                        if (r[0] != offset || r[1] != spec.size - 1L || r[2] != spec.size) {
                            throw Failure("Сервер вернул неверный диапазон APK", retry = false, discard = true)
                        }
                        remaining = spec.size - offset
                    }
                    status == 200 -> {
                        if (offset > 0L) offset = 0L
                        remaining = spec.size
                    }
                    status == 416 && offset > 0L -> {
                        discard(part)
                        throw Failure("Сервер не принял докачку. Начинаем заново", retry = true, discard = false)
                    }
                    else -> throw http(c, apk = true)
                }
                val len = length(c)
                if (len >= 0L && len != remaining) {
                    throw Failure("Размер APK на сервере отличается от описания", retry = false, discard = true)
                }
                val out = try {
                    FileOutputStream(part, offset > 0L)
                } catch (_: IOException) {
                    throw Failure("Не удалось сохранить APK. Проверьте свободное место", retry = false, discard = false)
                }
                var stored = offset
                listener.progress(stored, spec.size, transferred, millis(start))
                out.use { target ->
                    c.inputStream.use { inp ->
                        val block = ByteArray(131_072)
                        while (true) {
                            val n = inp.read(block)
                            if (n < 0) break
                            cancel.check()
                            if (stored + n > spec.size) {
                                throw Failure("Размер APK превышает указанный в описании", retry = false, discard = true)
                            }
                            try {
                                target.write(block, 0, n)
                            } catch (_: IOException) {
                                throw Failure("Не удалось сохранить APK. Проверьте свободное место", retry = false, discard = false)
                            }
                            stored += n
                            transferred += n
                            listener.progress(stored, spec.size, transferred, millis(start))
                        }
                        try {
                            target.fd.sync()
                        } catch (_: IOException) {
                            throw Failure("Не удалось завершить сохранение APK", retry = false, discard = false)
                        }
                    }
                }
                if (stored != spec.size) throw EOFException("Соединение прервано до конца APK")
                cancel.check()
                listener.phase("Проверяем скачанный APK…")
                verifyHash(part, spec, cancel)
                listener.event("complete", "size=$stored transferred=$transferred elapsedMs=${millis(start)}")
                return
            } catch (e: IOException) {
                if (e is Failure && e.discard) discard(part)
                retry(e, attempt, cancel, listener)
                attempt++
            } finally {
                if (c != null) {
                    cancel.clear(c)
                    c.disconnect()
                }
            }
        }
    }

    private fun verifyHash(part: File, spec: UpdateInfo, cancel: Cancel) {
        try {
            val md = MessageDigest.getInstance("SHA-256")
            part.inputStream().use { inp ->
                val b = ByteArray(131_072)
                while (true) {
                    val n = inp.read(b)
                    if (n < 0) break
                    cancel.check()
                    md.update(b, 0, n)
                }
            }
            val hex = md.digest().joinToString("") { "%02x".format(it) }
            if (part.length() != spec.size || !spec.sha256.equals(hex, ignoreCase = true)) {
                throw Failure("Контрольная сумма APK не совпадает. Файл не будет установлен", retry = false, discard = true)
            }
        } catch (_: NoSuchAlgorithmException) {
            throw Failure("Не удалось проверить контрольную сумму APK", retry = false, discard = true)
        }
    }

    private fun discard(part: File) {
        if (part.exists() && !part.delete()) {
            throw Failure("Не удалось удалить неполный APK", retry = false, discard = false)
        }
    }

    companion object {
        const val CONNECT_MS = 30_000
        const val READ_MS = 45_000
        const val ATTEMPTS = 3

        private val CONTENT_RANGE = Pattern.compile("bytes ([0-9]+)-([0-9]+)/([0-9]+)")
        private val ALLOWED_HOSTS = setOf(
            "github.com",
            "api.github.com",
            "raw.githubusercontent.com",
            "release-assets.githubusercontent.com",
            "objects.githubusercontent.com",
            "github-releases.githubusercontent.com",
        )

        fun explain(e: Exception): String = when (e) {
            is SocketTimeoutException -> "Сервер не ответил вовремя. Проверьте подключение и повторите скачивание."
            is UnknownHostException -> "Не удалось найти сервер обновлений. Проверьте подключение к интернету."
            is SSLException -> "Не удалось установить защищённое соединение с сервером обновлений."
            is Failure -> e.message ?: "Ошибка обновления"
            is EOFException, is SocketException -> "Соединение с сервером прервано. Повторите попытку."
            else -> e.message?.takeIf { it.isNotBlank() } ?: "Не удалось завершить загрузку. Проверьте подключение и свободное место."
        }
    }
}
