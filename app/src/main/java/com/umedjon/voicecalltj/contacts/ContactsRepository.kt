package com.umedjon.voicecalltj.contacts

import android.content.Context
import android.provider.ContactsContract
import com.umedjon.voicecalltj.data.DeviceContact

object ContactsRepository {
    fun loadContacts(context: Context): List<DeviceContact> {
        val out = ArrayList<DeviceContact>()
        val seen = HashSet<String>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.PHOTO_URI,
        )
        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE NOCASE ASC",
            )?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val photoIdx = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
                while (c.moveToNext()) {
                    val name = c.getString(nameIdx)?.trim().orEmpty()
                    val rawNum = c.getString(numIdx)?.trim().orEmpty()
                    if (name.isEmpty() || rawNum.isEmpty()) continue
                    val digits = rawNum.filter { it.isDigit() }
                    val key = "${name.lowercase()}|${digits.takeLast(9)}"
                    if (!seen.add(key)) continue
                    out.add(
                        DeviceContact(
                            id = c.getString(idIdx).orEmpty(),
                            name = name,
                            phone = rawNum,
                            photoUri = c.getString(photoIdx),
                        )
                    )
                }
            }
        }
        return out
    }
}
