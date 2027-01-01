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

data class ContactDataAction(
    val dataId: Long,
    val mimeType: String,
)

enum class MessengerMimeSlot {
    WA_CHAT,
    WA_AUDIO,
    WA_VIDEO,
    TG_CHAT,
    TG_AUDIO,
    TG_VIDEO,
}

data class MessengerContactLinks(
    val waChat: ContactDataAction? = null,
    val waAudio: ContactDataAction? = null,
    val waVideo: ContactDataAction? = null,
    val tgChat: ContactDataAction? = null,
    val tgAudio: ContactDataAction? = null,
    val tgVideo: ContactDataAction? = null,
) {
    fun hasCallActions(app: MessengerApp): Boolean = when (app) {
        MessengerApp.WHATSAPP -> waAudio != null || waVideo != null
        MessengerApp.TELEGRAM -> tgAudio != null || tgVideo != null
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

    private val MIME_LIKE_ARGS = arrayOf(
        "%whatsapp%",
        "%telegram%",
        "%tjgram%",
        "%challegram%",
        "%blindgram%",
    )

    private val MESSENGER_MIME_WHERE = MIME_LIKE_ARGS.joinToString(" OR ") {
        "${ContactsContract.Data.MIMETYPE} LIKE ?"
    }

    fun classifyMessengerMime(mimeType: String): MessengerMimeSlot? {
        val m = mimeType.lowercase()
        return when {
            "whatsapp" in m -> when {
                "video" in m -> MessengerMimeSlot.WA_VIDEO
                "voip" in m || "call" in m -> MessengerMimeSlot.WA_AUDIO
                "profile" in m -> MessengerMimeSlot.WA_CHAT
                else -> null
            }
            "telegram" in m || "tjgram" in m || "challegram" in m || "blindgram" in m -> when {
                "video" in m -> MessengerMimeSlot.TG_VIDEO
                "call" in m -> MessengerMimeSlot.TG_AUDIO
                "profile" in m -> MessengerMimeSlot.TG_CHAT
                else -> null
            }
            else -> null
        }
    }

    internal fun matchesPhoneTail(value: String?, tail: String): Boolean {
        if (value.isNullOrBlank() || tail.isEmpty()) return false
        val digits = value.substringBefore('@').filter { it.isDigit() }
        return digits.endsWith(tail)
    }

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
        val trimmedPhone = phone.trim()
        if (!granted || trimmedPhone.isEmpty()) return MessengerContactLinks()

        val resolver = context.contentResolver
        val normalized = normalizePhoneForMessenger(trimmedPhone)
        val tail9 = if (normalized.length >= 7) normalized.takeLast(9) else ""

        val lookupPhones = linkedSetOf(trimmedPhone)
        if (normalized.isNotEmpty()) {
            lookupPhones.add("+$normalized")
        }

        val contactIds = LinkedHashSet<String>()
        for (lookupPhone in lookupPhones) {
            runCatching {
                val lookupUri = Uri.withAppendedPath(
                    ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                    Uri.encode(lookupPhone),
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
            }
        }

        var waChat: ContactDataAction? = null
        var waAudio: ContactDataAction? = null
        var waVideo: ContactDataAction? = null
        var tgChat: ContactDataAction? = null
        var tgAudio: ContactDataAction? = null
        var tgVideo: ContactDataAction? = null

        fun fillSlot(dataId: Long, mime: String) {
            val action = ContactDataAction(dataId = dataId, mimeType = mime)
            when (classifyMessengerMime(mime)) {
                MessengerMimeSlot.WA_CHAT -> if (waChat == null) waChat = action
                MessengerMimeSlot.WA_AUDIO -> if (waAudio == null) waAudio = action
                MessengerMimeSlot.WA_VIDEO -> if (waVideo == null) waVideo = action
                MessengerMimeSlot.TG_CHAT -> if (tgChat == null) tgChat = action
                MessengerMimeSlot.TG_AUDIO -> if (tgAudio == null) tgAudio = action
                MessengerMimeSlot.TG_VIDEO -> if (tgVideo == null) tgVideo = action
                null -> Unit
            }
        }

        // Проход 1: по CONTACT_ID из PhoneLookup (включая все поддерживаемые MIME и форки).
        if (contactIds.isNotEmpty()) {
            runCatching {
                val ids = contactIds.take(50)
                val idPlaceholders = ids.joinToString(",") { "?" }
                val selection = "${ContactsContract.Data.CONTACT_ID} IN ($idPlaceholders) AND ($MESSENGER_MIME_WHERE)"
                val selectionArgs = (ids + MIME_LIKE_ARGS).toTypedArray()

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
                        val mime = cursor.getString(mimeIdx) ?: continue
                        fillSlot(dataId, mime)
                    }
                }
            }
        }

        // Проход 2: фолбэк для несклеенных RawContact по хвосту номера в DATA1/DATA3.
        val missingCallAction = waAudio == null || waVideo == null || tgAudio == null || tgVideo == null
        if (tail9.isNotEmpty() && missingCallAction) {
            runCatching {
                val selection = "($MESSENGER_MIME_WHERE) AND " +
                    "(${ContactsContract.Data.DATA1} LIKE ? OR ${ContactsContract.Data.DATA3} LIKE ?)"
                val selectionArgs = MIME_LIKE_ARGS + arrayOf("%$tail9%", "%$tail9%")

                resolver.query(
                    ContactsContract.Data.CONTENT_URI,
                    arrayOf(
                        ContactsContract.Data._ID,
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.Data.DATA1,
                        ContactsContract.Data.DATA3,
                    ),
                    selection,
                    selectionArgs,
                    null,
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(ContactsContract.Data._ID)
                    val mimeIdx = cursor.getColumnIndex(ContactsContract.Data.MIMETYPE)
                    val data1Idx = cursor.getColumnIndex(ContactsContract.Data.DATA1)
                    val data3Idx = cursor.getColumnIndex(ContactsContract.Data.DATA3)
                    while (cursor.moveToNext()) {
                        if (idIdx < 0 || mimeIdx < 0) continue
                        val data1 = if (data1Idx >= 0) cursor.getString(data1Idx) else null
                        val data3 = if (data3Idx >= 0) cursor.getString(data3Idx) else null
                        if (!matchesPhoneTail(data1, tail9) && !matchesPhoneTail(data3, tail9)) {
                            continue
                        }
                        val dataId = cursor.getLong(idIdx)
                        val mime = cursor.getString(mimeIdx) ?: continue
                        fillSlot(dataId, mime)
                    }
                }
            }
        }

        return MessengerContactLinks(
            waChat = waChat,
            waAudio = waAudio,
            waVideo = waVideo,
            tgChat = tgChat,
            tgAudio = tgAudio,
            tgVideo = tgVideo,
        )
    }

    fun openWhatsAppChat(context: Context, phone: String, chatAction: ContactDataAction?): Boolean {
        if (chatAction != null) {
            val openedByData = runCatching {
                val uri = ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, chatAction.dataId)
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, chatAction.mimeType)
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
        action: ContactDataAction,
        chooserTitle: String? = null,
    ): Boolean = runCatching {
        val uri = ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, action.dataId)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, action.mimeType)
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
