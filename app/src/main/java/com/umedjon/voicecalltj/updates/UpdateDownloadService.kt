package com.umedjon.voicecalltj.updates

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.ServiceCompat
import com.umedjon.voicecalltj.R

/**
 * Keeps a user-started APK download alive after the user taps "Continue in background".
 * Never sends "new update available" notifications.
 */
class UpdateDownloadService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            if (active !== this@UpdateDownloadService) return
            runCatching { manager(this@UpdateDownloadService).notify(RUNNING_ID, progressNotification(this@UpdateDownloadService)) }
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            AppUpdates.cancelActiveDownload()
            if (active == null) stopSelf()
            return START_NOT_STICKY
        }
        if (!AppUpdates.downloadActive()) {
            stopSelf()
            return START_NOT_STICKY
        }
        return try {
            ensureChannels(this)
            active = this
            ServiceCompat.startForeground(
                this,
                RUNNING_ID,
                progressNotification(this),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
            handler.removeCallbacks(tick)
            handler.postDelayed(tick, 1000L)
            START_NOT_STICKY
        } catch (_: RuntimeException) {
            active = null
            AppUpdates.backgroundUnavailable()
            stopSelf()
            START_NOT_STICKY
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        if (active === this) active = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_SHOW = "com.umedjon.voicecalltj.UPDATE_PROGRESS"
        const val ACTION_OPEN_INSTALL = "com.umedjon.voicecalltj.UPDATE_INSTALL"
        const val ACTION_CANCEL = "com.umedjon.voicecalltj.UPDATE_CANCEL"

        private const val CH_TRANSFER = "voice_call_tj_update_transfer"
        private const val CH_RESULT = "voice_call_tj_update_result"
        private const val RUNNING_ID = 523601
        private const val DONE_ID = 523602

        @Volatile private var active: UpdateDownloadService? = null

        private fun manager(c: Context): NotificationManager =
            c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        private fun ensureChannels(c: Context) {
            if (Build.VERSION.SDK_INT >= 26) {
                val m = manager(c)
                m.createNotificationChannel(
                    NotificationChannel(CH_TRANSFER, "Скачивание обновления", NotificationManager.IMPORTANCE_LOW).apply {
                        setSound(null, null)
                        enableVibration(false)
                    },
                )
                m.createNotificationChannel(
                    NotificationChannel(CH_RESULT, "Результат скачивания обновления", NotificationManager.IMPORTANCE_DEFAULT),
                )
            }
        }

        fun allowed(a: Activity): Boolean {
            if (Build.VERSION.SDK_INT >= 33 &&
                a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return false
            val m = manager(a)
            if (!m.areNotificationsEnabled()) return false
            if (Build.VERSION.SDK_INT >= 26) {
                val ch = m.getNotificationChannel(CH_TRANSFER)
                if (ch != null && ch.importance == NotificationManager.IMPORTANCE_NONE) return false
            }
            return true
        }

        fun start(a: Activity) {
            val intent = Intent(a, UpdateDownloadService::class.java)
            if (Build.VERSION.SDK_INT >= 26) a.startForegroundService(intent) else a.startService(intent)
        }

        private fun actionPendingIntent(c: Context, action: String): PendingIntent {
            val i = Intent(c, UpdateActionActivity::class.java).setAction(action)
            val reqCode = if (action == ACTION_OPEN_INSTALL) 2 else 1
            return PendingIntent.getActivity(
                c,
                reqCode,
                i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun progressNotification(c: Context): Notification {
            val spec = AppUpdates.activeDownload()
            val detail = AppUpdates.downloadDescription()
            val percent = if (spec == null) 0 else AppUpdates.downloadPercent()
            val cancelPi = PendingIntent.getService(
                c,
                3,
                Intent(c, UpdateDownloadService::class.java).setAction(ACTION_CANCEL),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return Notification.Builder(c, CH_TRANSFER)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(if (spec == null) "Скачивание обновления" else "Скачивание Голосовой вызов TJ ${spec.versionName}")
                .setContentText(detail)
                .setStyle(Notification.BigTextStyle().bigText(detail))
                .setProgress(100, percent, false)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(actionPendingIntent(c, ACTION_SHOW))
                .addAction(
                    Notification.Action.Builder(
                        null,
                        c.getString(R.string.cancel),
                        cancelPi,
                    ).build(),
                )
                .build()
        }

        fun finished(c: Context, success: Boolean, cancelled: Boolean, detail: String) {
            runCatching {
                ensureChannels(c)
                val title = when {
                    success -> "Обновление успешно скачано"
                    cancelled -> "Скачивание отменено"
                    else -> "Не удалось скачать обновление"
                }
                val text = if (success) "Нажмите для установки" else detail
                val bigText = if (success) {
                    "Обновление проверено и сохранено в ${PublicUpdateFiles.FOLDER}. Нажмите для установки."
                } else detail
                val n = Notification.Builder(c, CH_RESULT)
                    .setSmallIcon(if (success) android.R.drawable.stat_sys_download_done else android.R.drawable.stat_notify_error)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(Notification.BigTextStyle().bigText(bigText))
                    .setAutoCancel(true)
                    .setContentIntent(actionPendingIntent(c, if (success) ACTION_OPEN_INSTALL else ACTION_SHOW))
                    .build()
                manager(c).notify(DONE_ID, n)
            }
            val svc = active
            if (svc != null) {
                active = null
                svc.handler.removeCallbacks(svc.tick)
                svc.stopForeground(STOP_FOREGROUND_REMOVE)
                svc.stopSelf()
            } else {
                runCatching { manager(c).cancel(RUNNING_ID) }
            }
        }
    }
}
