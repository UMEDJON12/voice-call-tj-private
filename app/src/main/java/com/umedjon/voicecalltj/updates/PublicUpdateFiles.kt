package com.umedjon.voicecalltj.updates

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/** Public retained APKs in Download/VoiceCallTJ with private verified snapshots for installation. */
object PublicUpdateFiles {
    const val FOLDER = "Download/VoiceCallTJ"
    private const val SUBFOLDER = "VoiceCallTJ"

    data class Saved(val uri: Uri, val name: String)

    fun needsPermission(a: Activity): Boolean =
        Build.VERSION.SDK_INT in 23..28 &&
            a.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED

    private fun directory(): File {
        val base = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).canonicalFile
        val dir = File(base, SUBFOLDER)
        if (!dir.mkdirs() && !dir.isDirectory) throw IOException("Не удалось создать $FOLDER")
        if (dir.canonicalFile.parentFile != base) throw IOException("Недопустимая папка обновлений")
        return dir
    }

    fun save(c: Context, verified: File, name: String, cancel: AtomicBoolean): Saved {
        if (!name.matches(Regex("VoiceCallTJ-[A-Za-z0-9._-]+\\.apk"))) {
            throw IOException("Недопустимое имя APK")
        }
        if (Build.VERSION.SDK_INT >= 29) {
            val resolver = c.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/vnd.android.package-archive")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$SUBFOLDER")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Не удалось сохранить APK в загрузках")
            var complete = false
            try {
                FileInputStream(verified).use { inp ->
                    val out = resolver.openOutputStream(uri, "w") ?: throw IOException("Загрузки недоступны")
                    out.use { copy(inp, it, cancel, verified.length()) }
                }
                if (cancel.get()) throw InterruptedIOException("Скачивание отменено")
                val ready = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                if (resolver.update(uri, ready, null, null) != 1) {
                    throw IOException("Не удалось завершить сохранение APK")
                }
                complete = true
                var actual = name
                runCatching {
                    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) actual = cursor.getString(0) ?: name
                    }
                }
                return Saved(uri, actual)
            } finally {
                if (!complete) runCatching { resolver.delete(uri, null, null) }
            }
        }
        val dir = directory()
        var file = File(dir, name)
        var n = 2
        while (!file.createNewFile()) {
            file = File(dir, "${name.removeSuffix(".apk")}-${n++}.apk")
        }
        var complete = false
        try {
            FileInputStream(verified).use { inp ->
                FileOutputStream(file).use { out ->
                    copy(inp, out, cancel, verified.length())
                    out.fd.sync()
                }
            }
            complete = true
            return Saved(Uri.fromFile(file), file.name)
        } finally {
            if (!complete) file.delete()
        }
    }

    private fun copy(inp: InputStream, out: OutputStream, cancel: AtomicBoolean, expected: Long) {
        val buf = ByteArray(65_536)
        var total = 0L
        while (true) {
            val n = inp.read(buf)
            if (n < 0) break
            if (cancel.get()) throw InterruptedIOException("Скачивание отменено")
            total += n
            if (total > expected) throw IOException("Размер APK изменился")
            out.write(buf, 0, n)
        }
        if (total != expected) throw IOException("APK загружен не полностью")
    }

    fun snapshot(c: Context, address: String, size: Long): File {
        val uri = Uri.parse(address)
        val scheme = uri.scheme
        if (scheme != "content" && scheme != "file") throw IOException("Недопустимый адрес скачанного APK")
        if (scheme == "file") {
            val file = File(uri.path.orEmpty()).canonicalFile
            if (file.parentFile != directory()) throw IOException("Недопустимый путь APK")
        }
        val dir = File(File(c.cacheDir, "app-update-share"), UUID.randomUUID().toString())
        if (!dir.mkdirs()) throw IOException("Не удалось подготовить установку")
        val file = File(dir, "VoiceCallTJ-update.apk")
        var done = false
        try {
            val inp = c.contentResolver.openInputStream(uri)
                ?: throw FileNotFoundException("APK удалён. Скачайте обновление повторно.")
            inp.use { src ->
                FileOutputStream(file).use { out ->
                    copy(src, out, AtomicBoolean(false), size)
                    out.fd.sync()
                }
            }
            done = true
            return file
        } catch (_: FileNotFoundException) {
            throw FileNotFoundException("APK удалён или недоступен. Скачайте обновление повторно.")
        } finally {
            if (!done) {
                file.delete()
                dir.delete()
            }
        }
    }

    fun openFolder(a: Activity) {
        runCatching {
            val dir = DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents",
                "primary:${Environment.DIRECTORY_DOWNLOADS}/$SUBFOLDER",
            )
            val i = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(dir, "vnd.android.document/directory")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            a.startActivity(i)
            return
        }
        runCatching {
            a.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
            Toast.makeText(a, "Откройте папку $SUBFOLDER в загрузках", Toast.LENGTH_LONG).show()
        }.onFailure {
            AlertDialog.Builder(a)
                .setMessage("Откройте файловый менеджер: $FOLDER")
                .setPositiveButton("Хорошо", null)
                .show()
        }
    }
}
