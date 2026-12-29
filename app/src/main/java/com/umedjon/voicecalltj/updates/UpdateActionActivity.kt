package com.umedjon.voicecalltj.updates

import android.app.Activity

/** Explicit, non-exported target of background update download notification PendingIntents. */
class UpdateActionActivity : Activity() {
    private var handled = false

    override fun onResume() {
        super.onResume()
        if (!handled) {
            handled = true
            AppUpdates.notificationAction(this, UpdateDownloadService.ACTION_OPEN_INSTALL == intent?.action)
        } else {
            AppUpdates.notificationReturned(this)
        }
    }

    override fun onDestroy() {
        AppUpdates.detach(this)
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == AppUpdates.NOTIF_PERMISSION) AppUpdates.notificationPermissionResult(this)
        if (requestCode == AppUpdates.STORAGE_PERMISSION) AppUpdates.storagePermissionResult(this)
    }
}
