package com.umedjon.voicecalltj.contacts

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

enum class MessengerApp {
    WHATSAPP,
    TELEGRAM,
}

data class MessengerContactLinks(
    val waChatDataId: Long? = null,
    val waAudioDataId: Long? = null,
    val waVideoDataId: Long? = null,
    val tgChatDataId: Long? = null,
    val tgAudioDataId: Long? = null,
    val tgVideoDataId: Long? = null,
) {
    fun hasCallActions(app: MessengerApp): Boolean = when (app) {
        MessengerApp.WHATSAPP -> waAudioDataId != null || waVideoDataId != null
        MessengerApp.TELEGRAM -> tgAudioDataId != null || tgVideoDataId != null
    }
}

object MessengerHelper {
    const val MIME_WA_PROFILE = "vnd.android.cursor.item/vnd.whatsapp.profile"
    const val MIME_WA_AUDIO = "vnd.android.cursor.item/vnd.whatsapp.voip.call"
    const val MIME_WA_VIDEO = "vnd.android.cursor.item/vnd.whatsapp.video.call"
    const val MIME_TG_PROFILE = "vnd.android.cursor.item/vnd.org.telegram.messenger.android.profile"
    const val MIME_TG_AUDIO = "vnd.android.cursor.item/vnd.org.telegram.messenger.android.call"
    const val MIME_TG_VIDEO = "vnd.android.cursor.item/vnd.org.telegram.messenger.android.call.video"

    private const val PKG_WHATSAPP = "com.whatsapp"
    private const val PKG_WHATSAPP_BUSINESS = "com.whatsapp.w4b"

    private val ALL_MIMES = arrayOf(
        MIME_WA_PROFILE,
        MIME_WA_AUDIO,
        MIME_WA_VIDEO,
        MIME_TG_PROFILE,
        MIME_TG_AUDIO,
        MIME_TG_VIDEO,
    )

    fun normalizePhoneForMessenger(rawPhone: String, defaultCountryCode: String = "992"): String {
        var digits = rawPhone.filter { it.isDigit() }
        if (digits.startsWith("00")) {
            digits = digits.drop(2)
        }
        digits = when {
            digits.length == 9 -> defaultCountryCode + digits
            digits.length == 10 && digits.startsWith('0') -> defaultCountryCode + digits.drop(1)
            else -> digits
        }
        return if (digits.length < 7) "" else digits
    }

    fun isWhatsAppInstalled(context: Context): Boolean =
        installedWhatsAppPackages(context).isNotEmpty()

    fun isTelegramInstalled(context: Context): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("tg://resolve?phone=992000000000"))
        queryActivitiesCount(context.packageManager, intent) > 0
    }.getOrDefault(false)

    fun resolveContactLinks(context: Context, phone: String): MessengerContactLinks {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted || phone.isBlank()) return MessengerContactLinks()

        return runCatching {
            val resolver = context.contentResolver
            val contactIds = LinkedHashSet<String>()
            val lookupUri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phone.trim()),
            )
            resolver.query(
                lookupUri,
                arrayOf(ContactsContract.PhoneLookup.CONTACT_ID),
                null,
                null,
                null,
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.CONTACT_ID)
                while (cursor.moveToNext()) {
                    if (idIdx >= 0) {
                        val id = cursor.getString(idIdx)
                        if (!id.isNullOrBlank()) contactIds.add(id)
                    }
                }
            }

            if (contactIds.isEmpty()) return@runCatching MessengerContactLinks()

            val ids = contactIds.take(50)
            val idPlaceholders = ids.joinToString(",") { "?" }
            val mimePlaceholders = ALL_MIMES.joinToString(",") { "?" }
            val selection = "${ContactsContract.Data.CONTACT_ID} IN ($idPlaceholders) AND " +
                "${ContactsContract.Data.MIMETYPE} IN ($mimePlaceholders)"
            val selectionArgs = (ids + ALL_MIMES).toTypedArray()

            var waChat: Long? = null
            var waAudio: Long? = null
            var waVideo: Long? = null
            var tgChat: Long? = null
            var tgAudio: Long? = null
            var tgVideo: Long? = null

            resolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data._ID, ContactsContract.Data.MIMETYPE),
                selection,
                selectionArgs,
                null,
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.Data._ID)
                val mimeIdx = cursor.getColumnIndex(ContactsContract.Data.MIMETYPE)
                while (cursor.moveToNext()) {
                    if (idIdx < 0 || mimeIdx < 0) continue
                    val dataId = cursor.getLong(idIdx)
                    when (cursor.getString(mimeIdx)) {
                        MIME_WA_PROFILE -> if (waChat == null) waChat = dataId
                        MIME_WA_AUDIO -> if (waAudio == null) waAudio = dataId
                        MIME_WA_VIDEO -> if (waVideo == null) waVideo = dataId
                        MIME_TG_PROFILE -> if (tgChat == null) tgChat = dataId
                        MIME_TG_AUDIO -> if (tgAudio == null) tgAudio = dataId
                        MIME_TG_VIDEO -> if (tgVideo == null) tgVideo = dataId
                    }
                }
            }

            MessengerContactLinks(
                waChatDataId = waChat,
                waAudioDataId = waAudio,
                waVideoDataId = waVideo,
                tgChatDataId = tgChat,
                tgAudioDataId = tgAudio,
                tgVideoDataId = tgVideo,
            )
        }.getOrDefault(MessengerContactLinks())
    }

    fun openWhatsAppChat(context: Context, phone: String, chatDataId: Long?): Boolean {
        if (chatDataId != null) {
            val openedByData = runCatching {
                val uri = ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, chatDataId)
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, MIME_WA_PROFILE)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (openedByData) return true
        }

        val digits = normalizePhoneForMessenger(phone)
        if (digits.isEmpty()) return false

        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val installed = installedWhatsAppPackages(context)
        return runCatching {
            when (installed.size) {
                1 -> {
                    intent.setPackage(installed.first())
                    context.startActivity(intent)
                }
                else -> {
                    val chooser = Intent.createChooser(intent, "WhatsApp").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(chooser)
                }
            }
            true
        }.getOrDefault(false)
    }

    fun openTelegramChat(context: Context, phone: String, chooserTitle: String): Boolean {
        val digits = normalizePhoneForMessenger(phone)
        if (digits.isEmpty()) return false

        val pm = context.packageManager
        val tgIntent = Intent(Intent.ACTION_VIEW, Uri.parse("tg://resolve?phone=$digits"))
        val targetIntent = if (queryActivitiesCount(pm, tgIntent) > 0) {
            tgIntent
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/+$digits"))
        }

        return runCatching {
            val chooser = Intent.createChooser(targetIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun startContactDataAction(
        context: Context,
        dataId: Long,
        mimeType: String,
        chooserTitle: String? = null,
    ): Boolean = runCatching {
        val uri = ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, dataId)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val finalIntent = if (!chooserTitle.isNullOrBlank() && queryActivitiesCount(context.packageManager, intent) >= 1) {
            Intent.createChooser(intent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            intent
        }
        context.startActivity(finalIntent)
        true
    }.getOrDefault(false)

    private fun installedWhatsAppPackages(context: Context): List<String> {
        val pm = context.packageManager
        return listOf(PKG_WHATSAPP, PKG_WHATSAPP_BUSINESS).filter { pkg ->
            isPackageInstalled(pm, pkg)
        }
    }

    private fun isPackageInstalled(pm: PackageManager, packageName: String): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, 0)
        }
        true
    }.getOrDefault(false)

    private fun queryActivitiesCount(pm: PackageManager, intent: Intent): Int = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0)).size
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0).size
        }
    }.getOrDefault(0)
}
