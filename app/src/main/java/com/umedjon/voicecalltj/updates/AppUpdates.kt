package com.umedjon.voicecalltj.updates

import android.app.Activity
import android.app.AlertDialog
import android.app.Application
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import com.android.apksig.ApkVerifier
import com.umedjon.voicecalltj.BuildConfig
import com.umedjon.voicecalltj.util.TtsHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.lang.ref.WeakReference
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Collections
import java.util.IdentityHashMap
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Full SmartVoice TJ update manager (exact popup/progress/resume/verify/install UX),
 * intentionally WITHOUT push notifications or "update available" system notifications.
 */
object AppUpdates {
    const val PREFS = "voice_call_tj_updates"
    const val AUTO = "updates_auto_check"
    const val DEFAULT_AUTO = true
    const val STORAGE_PERMISSION = 1002
    const val NOTIF_PERMISSION = 1003

    private const val POLL_MS = 60_000L
    private const val CACHE_MS = 86_400_000L
    private const val KEY_CACHED_JSON = "updates_cached_json"
    private const val KEY_CACHED_AT = "updates_cached_at"
    private const val KEY_LAST_CHECK = "updates_last_check_ms"

    private val worker = Executors.newSingleThreadExecutor()
    private val checker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val checking = AtomicBoolean(false)
    private val downloading = AtomicBoolean(false)
    private val installing = AtomicBoolean(false)
    private val transport = UpdateTransport()

    @Volatile private var downloadCancel = AtomicBoolean(false)
    @Volatile private var transferCancel: UpdateTransport.Cancel? = null
    @Volatile private var checkCancel: UpdateTransport.Cancel? = null
    @Volatile private var checkSerial = 0L
    @Volatile private var manualWait = false
    @Volatile private var autoFailures = 0

    private var host = WeakReference<Activity>(null)
    private var progressDialog: AlertDialog? = null
    private var progressBar: ProgressBar? = null
    private var progressMessageView: TextView? = null
    private var checkDialog: AlertDialog? = null
    private var updateDialog: AlertDialog? = null

    private var awaitingInstallPermission = false
    private var awaitingStorage: UpdateInfo? = null
    private var downloadSpec: UpdateInfo? = null
    private var inBackground = false
    private var visits: Visits? = null

    @Volatile private var received = 0L
    @Volatile private var elapsed = 0L
    @Volatile private var transferred = 0L
    @Volatile private var progressPhase = "Подключение к серверу…"

    private val _autoCheckEnabled = MutableStateFlow(DEFAULT_AUTO)
    val autoCheckEnabled: StateFlow<Boolean> = _autoCheckEnabled.asStateFlow()

    private val _activeDownloadUi = MutableStateFlow<Boolean>(false)
    val activeDownloadUi: StateFlow<Boolean> = _activeDownloadUi.asStateFlow()

    private val _inBackgroundUi = MutableStateFlow(false)
    val inBackgroundUi: StateFlow<Boolean> = _inBackgroundUi.asStateFlow()

    private val _downloadPercentUi = MutableStateFlow(0)
    val downloadPercentUi: StateFlow<Int> = _downloadPercentUi.asStateFlow()

    private val _hasPendingUpdate = MutableStateFlow(false)
    val hasPendingUpdate: StateFlow<Boolean> = _hasPendingUpdate.asStateFlow()

    private val _uiStatusText = MutableStateFlow("")
    val uiStatusText: StateFlow<String> = _uiStatusText.asStateFlow()

    private sealed interface BackgroundResult {
        data class ReadyToInstall(val file: File) : BackgroundResult
        data object SavedOnly : BackgroundResult
        data class Cancelled(val kept: Boolean) : BackgroundResult
        data class Error(val spec: UpdateInfo, val message: String, val kept: Boolean) : BackgroundResult
    }

    @Volatile private var pendingBackgroundResult: BackgroundResult? = null
    @Volatile private var suppressAutoOffer: () -> Boolean = { false }

    fun setSuppressAutoOffer(provider: () -> Boolean) {
        suppressAutoOffer = provider
    }

    fun refreshPendingState(c: Context) {
        val p = prefs(c)
        val pendingCode = p.getLong("updates_pending_code", 0L)
        val hasUri = !p.getString("updates_pending_uri", "").isNullOrEmpty() ||
            !p.getString("updates_pending_path", "").isNullOrEmpty()
        _hasPendingUpdate.value = hasUri && pendingCode > installedVersionCode(c)
    }

    private val pollRunnable = Runnable {
        val a = host.get()
        if (!foreground(a) || !prefs(a!!).getBoolean(AUTO, DEFAULT_AUTO)) return@Runnable
        if (!downloading.get() && !awaitingInstallPermission && awaitingStorage == null) {
            check(a, manual = false)
        }
        schedulePoll(POLL_MS)
    }

    private fun prefs(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun alive(a: Activity?): Boolean = a != null && !a.isFinishing && !a.isDestroyed
    private fun foreground(a: Activity?): Boolean =
        alive(a) && (visits == null || visits!!.visible.contains(a))

    private fun installedVersionCode(c: Context): Long {
        val info = c.packageManager.getPackageInfo(c.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode
        else @Suppress("DEPRECATION") info.versionCode.toLong()
    }

    private fun installedVersionName(c: Context): String =
        c.packageManager.getPackageInfo(c.packageName, 0).versionName.orEmpty().ifBlank { BuildConfig.VERSION_NAME }

    fun isAutoCheckEnabled(c: Context): Boolean = prefs(c).getBoolean(AUTO, DEFAULT_AUTO)

    fun setAutoCheckEnabled(c: Context, enabled: Boolean) {
        prefs(c).edit().putBoolean(AUTO, enabled).apply()
        _autoCheckEnabled.value = enabled
        main.post {
            val a = host.get()
            if (foreground(a) && enabled) {
                offerCached(a!!)
                check(a, manual = false)
                schedulePoll(POLL_MS)
            } else {
                main.removeCallbacks(pollRunnable)
            }
        }
    }

    private fun schedulePoll(delayMs: Long) {
        main.removeCallbacks(pollRunnable)
        val a = host.get()
        if (foreground(a) && prefs(a!!).getBoolean(AUTO, DEFAULT_AUTO)) {
            main.postDelayed(pollRunnable, delayMs)
        }
    }

    private fun dismissCheck() {
        runCatching { checkDialog?.dismiss() }
        checkDialog = null
    }

    private fun dismissProgress() {
        runCatching { progressDialog?.dismiss() }
        progressDialog = null
        progressBar = null
        progressMessageView = null
    }

    private fun dp(c: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), c.resources.displayMetrics).toInt()

    private fun message(a: Activity?, title: String, text: String) {
        if (!alive(a)) return
        AlertDialog.Builder(a)
            .setTitle(title)
            .setMessage(text)
            .setPositiveButton("Хорошо") { _, _ ->
                if (a is UpdateActionActivity) a.finish()
            }
            .show()
    }

    private fun showCheck(a: Activity) {
        if (!alive(a) || checkDialog != null) return
        val row = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(a, 24), dp(a, 16), dp(a, 24), dp(a, 8))
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        val spinner = ProgressBar(a)
        val label = TextView(a).apply {
            text = "Проверяем наличие новой версии…"
            setPadding(dp(a, 16), 0, 0, 0)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        }
        row.addView(spinner)
        row.addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        checkDialog = AlertDialog.Builder(a)
            .setTitle("Обновления Голосовой вызов TJ")
            .setView(row)
            .setCancelable(true)
            .setOnCancelListener {
                manualWait = false
                checkCancel?.cancel()
            }
            .setNegativeButton("Отмена") { _, _ ->
                manualWait = false
                checkCancel?.cancel()
            }
            .create()
            .apply {
                setCanceledOnTouchOutside(false)
                show()
            }
    }

    fun detach(a: Activity) {
        if (host.get() === a) {
            dismissProgress()
            dismissCheck()
            runCatching { updateDialog?.dismiss() }
            updateDialog = null
            host.clear()
        }
    }

    /** Tracks the whole app so rotation/navigation doesn't count as reopening it. */
    private class Visits(initial: Activity) : Application.ActivityLifecycleCallbacks {
        val visible: MutableSet<Activity> = Collections.newSetFromMap(IdentityHashMap())
        var visit = 1L
        var claimed = 0L
        var offeredVisit = 0L
        var offeredCode = 0L
        var changing = false

        init {
            visible.add(initial)
            initial.application.registerActivityLifecycleCallbacks(this)
        }

        fun claim(): Boolean {
            if (claimed == visit) return false
            claimed = visit
            return true
        }

        override fun onActivityStarted(a: Activity) {
            if (visible.isEmpty() && !changing) visit++
            visible.add(a)
            changing = false
        }

        override fun onActivityStopped(a: Activity) {
            changing = a.isChangingConfigurations
            visible.remove(a)
            if (visible.isEmpty()) main.removeCallbacks(pollRunnable)
        }

        override fun onActivityCreated(a: Activity, b: Bundle?) {}
        override fun onActivityResumed(a: Activity) {}
        override fun onActivityPaused(a: Activity) {}
        override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
        override fun onActivityDestroyed(a: Activity) {
            visible.remove(a)
        }
    }

    fun resumed(a: Activity) {
        host = WeakReference(a)
        if (visits == null) visits = Visits(a)
        else visits!!.visible.add(a)
        _autoCheckEnabled.value = isAutoCheckEnabled(a)
        refreshPendingState(a)
        worker.execute {
            cleanupInstalled(a.applicationContext)
            refreshPendingState(a.applicationContext)
        }

        val bgResult = pendingBackgroundResult
        if (bgResult != null && !downloading.get()) {
            pendingBackgroundResult = null
            visits?.claim()
            presentBackgroundResult(a, bgResult)
            return
        }

        if (awaitingInstallPermission) {
            visits?.claim()
            awaitingInstallPermission = false
            if (Build.VERSION.SDK_INT < 26 || a.packageManager.canRequestPackageInstalls()) {
                installSaved(a)
            }
            return
        }
        if (awaitingStorage != null) {
            visits?.claim()
            return
        }
        if (downloading.get()) {
            visits?.claim()
            if (!inBackground) showProgress(a, downloadSpec)
            return
        }
        schedulePoll(POLL_MS)
        if (!prefs(a).getBoolean(AUTO, DEFAULT_AUTO)) return
        offerCached(a)
        if (visits?.claim() == true) check(a, manual = false)
    }

    private fun presentBackgroundResult(a: Activity, result: BackgroundResult) {
        when (result) {
            is BackgroundResult.ReadyToInstall -> offerInstall(a, result.file)
            is BackgroundResult.SavedOnly -> message(
                a,
                "APK сохранён",
                "Файл находится в ${PublicUpdateFiles.FOLDER}. Установить его можно позже в разделе «Обновления».",
            )
            is BackgroundResult.Cancelled -> message(
                a,
                "Скачивание отменено",
                if (result.kept) "Неполный файл сохранён. Вы сможете продолжить скачивание позже."
                else "Вы сможете повторить скачивание позже.",
            )
            is BackgroundResult.Error -> downloadError(a, result.spec, result.message, result.kept)
        }
    }

    private fun progressText(spec: UpdateInfo): String {
        val text = UpdateProgress.describe(received, spec.size, elapsed, transferred)
        return if (progressPhase.isEmpty()) text else "$progressPhase\n$text"
    }

    private fun cancelDownload() {
        downloadCancel.set(true)
        transferCancel?.cancel()
    }

    fun downloadActive(): Boolean = downloading.get()
    fun activeDownload(): UpdateInfo? = downloadSpec
    fun downloadPercent(): Int {
        val s = downloadSpec ?: return 0
        return ((received * 100L) / s.size).toInt().coerceIn(0, 100)
    }

    fun downloadDescription(): String {
        val s = downloadSpec ?: return "Завершаем скачивание…"
        return progressText(s)
    }

    fun cancelActiveDownload() = cancelDownload()

    fun reopenProgress(a: Activity) {
        if (downloading.get() && downloadSpec != null) {
            inBackground = false
            _inBackgroundUi.value = false
            showProgress(a, downloadSpec)
        }
    }

    fun backgroundUnavailable() {
        main.post {
            inBackground = false
            _inBackgroundUi.value = false
            val a = host.get()
            if (alive(a)) {
                showProgress(a!!, downloadSpec)
                message(a, "Фоновое скачивание недоступно", "Продолжите скачивание в открытом окне приложения.")
            }
        }
    }

    fun notificationReturned(a: Activity) {
        if (awaitingInstallPermission) resumed(a)
    }

    fun notificationAction(a: Activity, install: Boolean) {
        host = WeakReference(a)
        if (visits == null) visits = Visits(a) else visits!!.visible.add(a)
        visits?.claim()
        if (awaitingInstallPermission) {
            resumed(a)
            return
        }
        if (downloading.get()) {
            inBackground = false
            _inBackgroundUi.value = false
            showProgress(a, downloadSpec)
            return
        }
        if (install) installSaved(a)
        else message(
            a,
            "Обновления Голосовой вызов TJ",
            "Загрузка завершена. Установить скачанный APK или повторить скачивание можно в разделе «Обновления».",
        )
    }

    private fun background(a: Activity) {
        if (!downloading.get()) return
        if (inBackground) {
            dismissProgress()
            if (a is UpdateActionActivity) a.finish()
            return
        }
        // Without notification prompts or push notifications: start the quiet dataSync
        // foreground service directly so download continues reliably in the background.
        runCatching {
            inBackground = true
            _inBackgroundUi.value = true
            UpdateDownloadService.start(a)
            dismissProgress()
            if (a is UpdateActionActivity) a.finish()
        }.onFailure {
            inBackground = false
            _inBackgroundUi.value = false
            message(a, "Фоновое скачивание недоступно", "Продолжите скачивание в открытом окне приложения.")
        }
    }

    fun notificationPermissionResult(a: Activity) {
        if (downloading.get()) background(a)
    }

    private fun downloadError(a: Activity?, spec: UpdateInfo, text: String, kept: Boolean) {
        if (!alive(a)) return
        val extra = if (kept) "\nНеполный файл сохранён. При повторе попробуем продолжить скачивание." else ""
        AlertDialog.Builder(a)
            .setTitle("Не удалось скачать обновление")
            .setMessage(text + extra)
            .setPositiveButton("Повторить") { _, _ -> download(a!!, spec) }
            .setNegativeButton("Позже", null)
            .show()
    }

    fun cachedSpec(c: Context): UpdateInfo? = runCatching {
        val p = prefs(c)
        val age = System.currentTimeMillis() - p.getLong(KEY_CACHED_AT, 0L)
        if (age < 0L || age > CACHE_MS) return@runCatching null
        val json = p.getString(KEY_CACHED_JSON, "").orEmpty()
        if (json.isEmpty()) return@runCatching null
        UpdateInfo.parse(json, installedVersionCode(c), Build.VERSION.SDK_INT)
    }.getOrNull()

    private fun offerCached(a: Activity, manual: Boolean = false): Boolean {
        val spec = cachedSpec(a) ?: return false
        offer(a, spec, manual)
        return true
    }

    private fun hasPendingFor(c: Context, spec: UpdateInfo): Boolean {
        val p = prefs(c)
        return p.getLong("updates_pending_code", 0L) == spec.versionCode &&
            spec.sha256.equals(p.getString("updates_pending_hash", ""), ignoreCase = true)
    }

    private fun offer(current: Activity, spec: UpdateInfo, manual: Boolean) {
        if (!foreground(current) || downloading.get()) return
        if (!manual && suppressAutoOffer()) return
        if (!manual && visits != null && visits!!.offeredVisit == visits!!.visit && visits!!.offeredCode == spec.versionCode) return
        if (updateDialog?.isShowing == true) return
        visits?.let {
            it.offeredVisit = it.visit
            it.offeredCode = spec.versionCode
        }
        val alreadySaved = hasPendingFor(current, spec)
        val positiveLabel = if (alreadySaved) "Установить скачанное"
        else "Скачать обновление (${UpdateProgress.formatSize(spec.size)})"

        updateDialog = AlertDialog.Builder(current)
            .setTitle("Доступна новая версия: ${spec.versionName}")
            .setMessage(spec.notes())
            .setPositiveButton(positiveLabel) { _, _ ->
                if (hasPendingFor(current, spec)) installSaved(current)
                else download(current, spec)
            }
            .setNegativeButton("Позже", null)
            .show()
        if (manual) {
            TtsHelper.speak("Доступна новая версия ${spec.versionName}")
        }
    }

    fun check(a: Activity, manual: Boolean) {
        if (!alive(a)) return
        host = WeakReference(a)
        if (visits == null) visits = Visits(a)
        if (downloading.get()) {
            if (manual) {
                inBackground = false
                _inBackgroundUi.value = false
                showProgress(a, downloadSpec)
            }
            return
        }
        if (!manual && !prefs(a).getBoolean(AUTO, DEFAULT_AUTO)) return
        if (offerCached(a, manual)) {
            if (manual) {
                manualWait = false
                dismissCheck()
            }
        } else if (manual) {
            manualWait = true
            showCheck(a)
        }
        if (!checking.compareAndSet(false, true)) return
        val cancel = UpdateTransport.Cancel()
        checkCancel = cancel
        val app = a.applicationContext
        val serial = ++checkSerial
        prefs(app).edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()

        checker.execute {
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
                val listener = object : UpdateTransport.Listener {
                    override fun phase(text: String) {}
                    override fun progress(stored: Long, size: Long, transferred: Long, elapsedMs: Long) {}
                }
                val bytes = transport.metadata(UPDATE_JSON_URL, cancel, listener)
                var candidate: UpdateInfo? = null
                var text: String
                if (bytes == null) {
                    text = "Новая версия Голосовой вызов TJ пока не опубликована."
                    prefs(app).edit().remove(KEY_CACHED_JSON).remove(KEY_CACHED_AT).apply()
                } else {
                    val json = String(bytes, StandardCharsets.UTF_8)
                    val curCode = installedVersionCode(app)
                    candidate = UpdateInfo.parse(json, curCode, Int.MAX_VALUE)
                    text = "У вас установлена версия ${installedVersionName(app)}. Более новая версия пока не опубликована."
                    if (candidate != null && !hasPendingFor(app, candidate)) {
                        transport.probe(candidate, cancel, listener)
                    }
                    cancel.check()
                    prefs(app).edit()
                        .putString(KEY_CACHED_JSON, json)
                        .putLong(KEY_CACHED_AT, System.currentTimeMillis())
                        .apply()
                }
                if (candidate != null && candidate.minSdk > Build.VERSION.SDK_INT) {
                    text = "Для версии ${candidate.versionName} требуется Android API ${candidate.minSdk} или новее."
                    candidate = null
                }
                val spec = candidate
                val resultText = text
                Updates.publish(if (spec != null) UpdateState.Available(spec) else UpdateState.UpToDate(installedVersionName(app)))
                _uiStatusText.value = if (spec != null) "Доступна версия ${spec.versionName}" else resultText

                main.post {
                    if (serial != checkSerial) return@post
                    val wasManual = manualWait
                    manualWait = false
                    dismissCheck()
                    autoFailures = 0
                    val current = host.get()
                    if (!foreground(current) || cancel.get() || (!wasManual && !prefs(current!!).getBoolean(AUTO, DEFAULT_AUTO))) {
                        return@post
                    }
                    if (spec != null) offer(current!!, spec, wasManual)
                    else if (wasManual && !downloading.get()) {
                        TtsHelper.speak(resultText)
                        message(current, "Обновления Голосовой вызов TJ", resultText)
                    }
                    schedulePoll(POLL_MS)
                }
            } catch (e: Exception) {
                main.post {
                    if (serial != checkSerial) return@post
                    val wasManual = manualWait
                    manualWait = false
                    dismissCheck()
                    if (cancel.get()) return@post
                    val err = UpdateTransport.explain(e)
                    _uiStatusText.value = err
                    if (wasManual) {
                        TtsHelper.speak("Не удалось проверить обновления")
                        message(host.get(), "Не удалось проверить доступность обновления", err)
                    }
                    autoFailures++
                    schedulePoll(if (autoFailures <= 2) 5_000L else POLL_MS)
                }
            } finally {
                checking.set(false)
                if (checkCancel === cancel) checkCancel = null
            }
        }
    }

    /** Silent cache refresh for WorkManager/JobScheduler (never posts notifications). */
    fun silentCacheRefreshIfDue(app: Context) {
        val last = prefs(app).getLong(KEY_LAST_CHECK, 0L)
        if (System.currentTimeMillis() - last < CACHE_MS) return
        if (!checking.compareAndSet(false, true)) return
        checker.execute {
            try {
                silentCacheCheck(app)
            } finally {
                checking.set(false)
            }
        }
    }

    fun silentCacheCheck(app: Context): UpdateState {
        return try {
            val listener = object : UpdateTransport.Listener {
                override fun phase(text: String) {}
                override fun progress(stored: Long, size: Long, transferred: Long, elapsedMs: Long) {}
            }
            prefs(app).edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
            val bytes = transport.metadata(UPDATE_JSON_URL, UpdateTransport.Cancel(), listener)
            if (bytes == null) {
                prefs(app).edit().remove(KEY_CACHED_JSON).remove(KEY_CACHED_AT).apply()
                UpdateState.UpToDate(installedVersionName(app))
            } else {
                val json = String(bytes, StandardCharsets.UTF_8)
                val spec = UpdateInfo.parse(json, installedVersionCode(app), Build.VERSION.SDK_INT)
                prefs(app).edit()
                    .putString(KEY_CACHED_JSON, json)
                    .putLong(KEY_CACHED_AT, System.currentTimeMillis())
                    .apply()
                if (spec != null) UpdateState.Available(spec) else UpdateState.UpToDate(installedVersionName(app))
            }
        } catch (_: Exception) {
            UpdateState.Failed("check", cachedSpec(app))
        }
    }

    private fun showProgress(a: Activity, spec: UpdateInfo?) {
        if (!alive(a) || spec == null || progressDialog != null) return
        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(a, 24), dp(a, 14), dp(a, 24), dp(a, 8))
        }
        val msgView = TextView(a).apply {
            text = progressText(spec)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(0, 0, 0, dp(a, 12))
        }
        val bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = false
            max = 100
            progress = ((received * 100L) / spec.size).toInt().coerceIn(0, 100)
        }
        box.addView(msgView)
        box.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val dialog = AlertDialog.Builder(a)
            .setTitle("Скачивание Голосовой вызов TJ ${spec.versionName}")
            .setView(box)
            .setCancelable(true)
            .setOnCancelListener { cancelDownload() }
            .setNegativeButton("Отмена") { _, _ -> cancelDownload() }
            .setNeutralButton("Продолжить загрузку в фоне", null)
            .create()
        dialog.setCanceledOnTouchOutside(false)
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.setOnClickListener {
            background(a)
        }
        progressDialog = dialog
        progressMessageView = msgView
        progressBar = bar
    }

    private fun updateProgressDialog(spec: UpdateInfo) {
        if (downloadSpec !== spec) return
        val pct = ((received * 100L) / spec.size).toInt().coerceIn(0, 100)
        val desc = progressText(spec)
        _downloadPercentUi.value = pct
        _uiStatusText.value = desc
        progressBar?.progress = pct
        progressMessageView?.text = desc
    }

    fun download(a: Activity, spec: UpdateInfo) {
        if (PublicUpdateFiles.needsPermission(a)) {
            awaitingStorage = spec
            runCatching {
                a.requestPermissions(arrayOf(android.Manifest.permission.WRITE_EXTERNAL_STORAGE), STORAGE_PERMISSION)
            }.onFailure {
                awaitingStorage = null
                message(a, "Не удалось открыть загрузки", it.message.orEmpty())
            }
            return
        }
        if (!downloading.compareAndSet(false, true)) {
            Toast.makeText(a, "Обновление уже скачивается", Toast.LENGTH_SHORT).show()
            return
        }
        host = WeakReference(a)
        downloadSpec = spec
        inBackground = false
        _inBackgroundUi.value = false
        _downloadPercentUi.value = 0
        pendingBackgroundResult = null
        val cancel = AtomicBoolean(false)
        downloadCancel = cancel
        val networkCancel = UpdateTransport.Cancel()
        transferCancel = networkCancel
        received = 0L
        elapsed = 0L
        transferred = 0L
        progressPhase = "Подключение к серверу…"
        _activeDownloadUi.value = true
        _uiStatusText.value = progressText(spec)
        Updates.publish(UpdateState.Downloading(spec, UpdateStage.PREPARING, -1))
        showProgress(a, spec)
        TtsHelper.speak("Начинаю загрузку обновления ${spec.versionName}")

        val app = a.applicationContext
        worker.execute {
            var part: File? = null
            var file: File? = null
            var saved = false
            var lastSpeakMark = 0
            try {
                val partialDir = File(app.cacheDir, "app-update-download")
                if (!partialDir.isDirectory && !partialDir.mkdirs()) {
                    throw IOException("Не удалось подготовить скачивание")
                }
                part = File(partialDir, "${spec.versionCode}-${spec.sha256}.part")
                partialDir.listFiles()?.forEach { old ->
                    if (old != part && old.isFile && old.name.matches(Regex("[0-9]+-[a-f0-9]{64}\\.part"))) {
                        old.delete()
                    }
                }

                transport.download(
                    spec,
                    part,
                    networkCancel,
                    object : UpdateTransport.Listener {
                        private var lastPost = -1000L

                        override fun phase(text: String) {
                            progressPhase = text
                            main.post { updateProgressDialog(spec) }
                        }

                        override fun progress(stored: Long, size: Long, netTransferred: Long, elapsedMs: Long) {
                            received = stored
                            elapsed = elapsedMs
                            transferred = netTransferred
                            progressPhase = ""
                            val pct = ((stored * 100L) / size).toInt().coerceIn(0, 100)
                            val mark = (pct / 25) * 25
                            if (mark in 25..75 && mark > lastSpeakMark) {
                                lastSpeakMark = mark
                                TtsHelper.speak("Обновление: $mark процентов", interrupt = false)
                            }
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastPost >= 1000L || stored == size) {
                                lastPost = now
                                main.post {
                                    Updates.publish(UpdateState.Downloading(spec, UpdateStage.DOWNLOADING, pct))
                                    updateProgressDialog(spec)
                                }
                            }
                        }
                    },
                )

                main.post {
                    progressPhase = "Проверяем подпись APK и сохраняем в ${PublicUpdateFiles.FOLDER}…"
                    Updates.publish(UpdateState.Downloading(spec, UpdateStage.VERIFYING, 100))
                    updateProgressDialog(spec)
                }
                TtsHelper.speak("Проверка подписи и целостности обновления")
                try {
                    verify(app, part, spec.versionCode, spec.sha256, spec.size)
                } catch (invalid: Exception) {
                    part.delete()
                    throw UpdateTransport.Failure(invalid.message ?: "Ошибка проверки APK", retry = false, discard = true)
                }
                if (cancel.get()) throw InterruptedIOException("Скачивание отменено")

                val dir = File(File(app.cacheDir, "app-update-share"), UUID.randomUUID().toString())
                if (!dir.mkdirs()) throw IOException("Не удалось подготовить проверенный APK")
                file = File(dir, "VoiceCallTJ-update.apk")
                if (!part.renameTo(file)) {
                    part.copyTo(file, overwrite = true)
                    part.delete()
                }
                part = null

                val publicFile = PublicUpdateFiles.save(
                    app,
                    file,
                    UpdateProgress.filename(spec.versionName, spec.versionCode),
                    cancel,
                )
                val committed = prefs(app).edit()
                    .putString("updates_pending_uri", publicFile.uri.toString())
                    .putString("updates_pending_name", publicFile.name)
                    .putString("updates_pending_path", file.absolutePath)
                    .putString("updates_pending_hash", spec.sha256)
                    .putLong("updates_pending_code", spec.versionCode)
                    .putLong("updates_pending_size", spec.size)
                    .commit()
                if (!committed) {
                    throw IOException("APK сохранён в ${PublicUpdateFiles.FOLDER}, но не удалось запомнить установку")
                }
                saved = true
                _hasPendingUpdate.value = true
                val verified = file
                main.post {
                    if (downloadCancel !== cancel) return@post
                    dismissProgress()
                    _downloadPercentUi.value = 100
                    _uiStatusText.value = "Обновление ${spec.versionName} скачано и проверено."
                    val current = host.get()
                    val wasBackground = inBackground
                    inBackground = false
                    _inBackgroundUi.value = false
                    if (wasBackground) {
                        UpdateDownloadService.finished(app, success = true, cancelled = false, detail = "")
                        if (foreground(current)) {
                            if (cancel.get()) presentBackgroundResult(current!!, BackgroundResult.SavedOnly)
                            else presentBackgroundResult(current!!, BackgroundResult.ReadyToInstall(verified))
                        } else {
                            pendingBackgroundResult = if (cancel.get()) BackgroundResult.SavedOnly
                            else BackgroundResult.ReadyToInstall(verified)
                        }
                    } else if (alive(current)) {
                        if (cancel.get()) {
                            presentBackgroundResult(current!!, BackgroundResult.SavedOnly)
                        } else {
                            TtsHelper.speak("Обновление скачано и проверено")
                            offerInstall(current!!, verified)
                        }
                    }
                }
            } catch (e: Exception) {
                val kept = part != null && part.isFile && part.length() > 0L
                val error = UpdateTransport.explain(e)
                main.post {
                    if (downloadCancel !== cancel) return@post
                    dismissProgress()
                    val current = host.get()
                    val wasBackground = inBackground
                    inBackground = false
                    _inBackgroundUi.value = false
                    if (wasBackground) {
                        UpdateDownloadService.finished(
                            app,
                            success = false,
                            cancelled = cancel.get(),
                            detail = if (cancel.get()) {
                                "Неполный файл сохранён. Скачивание можно продолжить в разделе «Обновления»."
                            } else error,
                        )
                        val result = if (cancel.get()) BackgroundResult.Cancelled(kept)
                        else BackgroundResult.Error(spec, error, kept)
                        if (foreground(current)) presentBackgroundResult(current!!, result)
                        else pendingBackgroundResult = result
                    } else if (cancel.get()) {
                        TtsHelper.speak("Скачивание отменено")
                        _uiStatusText.value = "Скачивание отменено"
                        message(
                            current,
                            "Скачивание отменено",
                            if (kept) "Неполный файл сохранён. Вы сможете продолжить скачивание позже."
                            else "Вы сможете повторить скачивание позже.",
                        )
                    } else {
                        TtsHelper.speak("Не удалось скачать обновление")
                        _uiStatusText.value = error
                        downloadError(current, spec, error, kept)
                    }
                }
            } finally {
                if (!saved && file != null) {
                    file.delete()
                    file.parentFile?.delete()
                }
                downloading.set(false)
                downloadSpec = null
                transferCancel = null
                _activeDownloadUi.value = false
                _inBackgroundUi.value = false
            }
        }
    }

    fun storagePermissionResult(a: Activity) {
        val spec = awaitingStorage
        awaitingStorage = null
        if (spec == null) return
        if (PublicUpdateFiles.needsPermission(a)) {
            message(
                a,
                "Сохранение APK",
                "Без разрешения записи не удалось сохранить APK в ${PublicUpdateFiles.FOLDER}. Вы сможете повторить скачивание позже.",
            )
            return
        }
        download(a, spec)
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun verify(c: Context, file: File, code: Long, hash: String, size: Long) {
        if (!file.isFile || file.length() != size) {
            throw IOException("Проверенный APK недоступен")
        }
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { inp ->
            val b = ByteArray(65_536)
            while (true) {
                val n = inp.read(b)
                if (n < 0) break
                md.update(b, 0, n)
            }
        }
        val fileHash = md.digest().joinToString("") { "%02x".format(it) }
        if (!fileHash.equals(hash, ignoreCase = true)) {
            throw IOException("APK изменился после скачивания")
        }

        val pm = c.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
        else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        val apk = pm.getPackageArchiveInfo(file.absolutePath, flags)
            ?: throw IOException("APK не является новым обновлением Голосовой вызов TJ")
        val apkCode = if (Build.VERSION.SDK_INT >= 28) apk.longVersionCode
        else @Suppress("DEPRECATION") apk.versionCode.toLong()
        if (apk.packageName != c.packageName || apkCode != code || code <= installedVersionCode(c)) {
            throw IOException("APK не является новым обновлением Голосовой вызов TJ")
        }

        val verifier = ApkVerifier.Builder(file)
            .setMinCheckedPlatformVersion(26)
            .setMaxCheckedPlatformVersion(Build.VERSION.SDK_INT)
            .build()
            .verify()
        if (!verifier.isVerified) throw IOException("Подпись APK не прошла проверку")
        val apkSigner = verifier.signerCertificates.singleOrNull()?.encoded
            ?: throw IOException("Подпись APK не совпадает с установленным приложением")
        val installedSigners = if (Build.VERSION.SDK_INT >= 28) {
            pm.getPackageInfo(c.packageName, flags).signingInfo?.apkContentsSigners?.map { it.toByteArray() }.orEmpty()
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(c.packageName, flags).signatures?.map { it.toByteArray() }.orEmpty()
        }
        if (installedSigners.size != 1 ||
            !installedSigners[0].contentEquals(apkSigner) ||
            !sha256Hex(apkSigner).equals(UPDATE_CERT_SHA256, ignoreCase = true)
        ) {
            throw IOException("Подпись APK не совпадает с установленным приложением")
        }
    }

    private fun forgetPending(c: Context) {
        runCatching {
            val p = prefs(c)
            deletePrivate(c, p.getString("updates_pending_path", "").orEmpty())
            val e = p.edit()
            for (key in p.all.keys) {
                if (key.startsWith("updates_pending_")) e.remove(key)
            }
            e.commit()
            _hasPendingUpdate.value = false
        }
    }

    private fun deletePrivate(c: Context, path: String) {
        if (path.isEmpty()) return
        val base = File(c.cacheDir, "app-update-share").canonicalFile
        val file = File(path).canonicalFile
        if (file.path.startsWith(base.path + File.separator) && file.name == "VoiceCallTJ-update.apk") {
            file.delete()
            file.parentFile?.delete()
        }
    }

    fun cleanupInstalled(c: Context) {
        runCatching {
            val p = prefs(c)
            val pending = p.getLong("updates_pending_code", 0L)
            if (pending <= 0L || pending > installedVersionCode(c) || downloading.get()) return
            deletePrivate(c, p.getString("updates_pending_path", "").orEmpty())
            val e = p.edit()
            for (key in p.all.keys) {
                if (key.startsWith("updates_pending_")) e.remove(key)
            }
            e.commit()
            _hasPendingUpdate.value = false
        }
    }

    fun installSaved(a: Activity) {
        host = WeakReference(a)
        val app = a.applicationContext
        val p = prefs(app)
        val uri = p.getString("updates_pending_uri", "").orEmpty()
        val old = p.getString("updates_pending_path", "").orEmpty()
        if (uri.isEmpty() && old.isEmpty()) {
            message(a, "Обновления Голосовой вызов TJ", "Скачанного обновления пока нет. Нажмите «Проверить обновления».")
            return
        }
        if (!installing.compareAndSet(false, true)) {
            Toast.makeText(a, "Установка уже подготавливается", Toast.LENGTH_SHORT).show()
            return
        }
        worker.execute {
            var file: File? = null
            try {
                val pendingCode = p.getLong("updates_pending_code", 0L)
                val pendingHash = p.getString("updates_pending_hash", "").orEmpty()
                val pendingSize = p.getLong("updates_pending_size", 0L)
                if (pendingCode <= installedVersionCode(app)) {
                    cleanupInstalled(app)
                    main.post {
                        message(
                            host.get(),
                            "Обновление уже установлено",
                            "Скачанный APK остаётся в ${PublicUpdateFiles.FOLDER}. Его можно удалить самостоятельно.",
                        )
                    }
                    return@execute
                }
                file = if (uri.isNotEmpty()) {
                    PublicUpdateFiles.snapshot(app, uri, pendingSize)
                } else {
                    val base = File(app.cacheDir, "app-update-share").canonicalFile
                    File(old).canonicalFile.also {
                        if (!it.path.startsWith(base.path + File.separator)) {
                            throw IOException("Недопустимый путь APK")
                        }
                    }
                }
                verify(app, file, pendingCode, pendingHash, pendingSize)
                val previous = p.getString("updates_pending_path", "").orEmpty()
                p.edit().putString("updates_pending_path", file.absolutePath).commit()
                if (file.absolutePath != previous) deletePrivate(app, previous)
                val verified = file
                main.post { offerInstall(host.get(), verified) }
            } catch (e: Exception) {
                if (file != null && file.path != old) {
                    runCatching { deletePrivate(app, file.path) }
                }
                forgetPending(app)
                main.post {
                    message(host.get(), "Не удалось открыть обновление", e.message.orEmpty())
                }
            } finally {
                installing.set(false)
            }
        }
    }

    private fun offerInstall(a: Activity?, file: File) {
        if (!alive(a) || (visits != null && !visits!!.visible.contains(a))) return
        if (Build.VERSION.SDK_INT >= 26 && !a!!.packageManager.canRequestPackageInstalls()) {
            AlertDialog.Builder(a)
                .setTitle("Разрешить установку обновления")
                .setMessage("APK сохранён в ${PublicUpdateFiles.FOLDER}. Разрешите приложению «Голосовой вызов TJ» устанавливать приложения. После возвращения откроется системное окно установки.")
                .setPositiveButton("Открыть настройки") { _, _ ->
                    runCatching {
                        awaitingInstallPermission = true
                        a.startActivity(
                            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${a.packageName}")),
                        )
                    }.onFailure {
                        awaitingInstallPermission = false
                        message(a, "Не удалось открыть настройки", it.message.orEmpty())
                    }
                }
                .setNegativeButton("Позже", null)
                .show()
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(a!!, "${a.packageName}.fileprovider", file)
            val install = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newRawUri("Обновление Голосовой вызов TJ", uri)
            }
            TtsHelper.speak("Запускаю установку обновления")
            a.startActivity(install)
            if (a is UpdateActionActivity) a.finish()
        }.onFailure {
            message(a, "Не удалось открыть установку", it.message.orEmpty())
        }
    }
}
