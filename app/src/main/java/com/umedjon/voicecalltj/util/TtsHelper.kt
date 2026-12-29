package com.umedjon.voicecalltj.util

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import com.umedjon.voicecalltj.data.PrefsStore

/**
 * Feedback helper strictly using Android's standard accessibility announcement channel
 * so ONLY the user's screen reader (Jieshuo+ or TalkBack) speaks — never an overlapping voice.
 */
object TtsHelper {
    private lateinit var appContext: Context
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var lastAnnounceAt = 0L
    @Volatile private var lastAnnounceText = ""

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun speak(text: String, delayMs: Long = 0L, interrupt: Boolean = true, force: Boolean = false) {
        if (!::appContext.isInitialized || text.isBlank()) return
        if (!force && !PrefsStore.settings.value.ttsAnnouncements) return
        val run = {
            val now = System.currentTimeMillis()
            if (text != lastAnnounceText || now - lastAnnounceAt > 600L) {
                lastAnnounceText = text
                lastAnnounceAt = now
                announceViaScreenReader(text)
            }
        }
        if (delayMs > 0L) mainHandler.postDelayed(run, delayMs) else mainHandler.post(run)
    }

    private fun announceViaScreenReader(text: String) {
        try {
            val am = appContext.getSystemService(AccessibilityManager::class.java) ?: return
            if (!am.isEnabled) return
            val ev = if (Build.VERSION.SDK_INT >= 30) {
                AccessibilityEvent(AccessibilityEvent.TYPE_ANNOUNCEMENT)
            } else {
                @Suppress("DEPRECATION")
                AccessibilityEvent.obtain(AccessibilityEvent.TYPE_ANNOUNCEMENT)
            }
            ev.apply {
                packageName = appContext.packageName
                className = "com.umedjon.voicecalltj.MainActivity"
                this.text.add(text)
            }
            am.sendAccessibilityEvent(ev)
        } catch (_: Throwable) {
            toast(text, long = true)
        }
    }

    fun toast(text: String, long: Boolean = false) {
        if (!::appContext.isInitialized || text.isBlank()) return
        mainHandler.post {
            runCatching {
                Toast.makeText(appContext, text, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun vibrate(ms: Long) {
        if (!::appContext.isInitialized || !PrefsStore.settings.value.vibrationEnabled) return
        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= 31) {
                appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vib != null && vib.hasVibrator()) {
                vib.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }

    fun isScreenReaderActive(): Boolean = runCatching {
        val am = appContext.getSystemService(AccessibilityManager::class.java)
        am != null && am.isEnabled && am.isTouchExplorationEnabled
    }.getOrDefault(false)
}
