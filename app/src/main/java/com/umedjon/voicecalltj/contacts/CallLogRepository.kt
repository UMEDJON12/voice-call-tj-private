package com.umedjon.voicecalltj.contacts

import android.content.Context
import android.provider.CallLog
import com.umedjon.voicecalltj.data.CallDirection
import com.umedjon.voicecalltj.data.CallLogEntry

object CallLogRepository {
    fun loadRecentCalls(context: Context, limit: Int = 300): List<CallLogEntry> {
        if (limit <= 0) return emptyList()
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
        )
        return runCatching {
            val out = ArrayList<CallLogEntry>()
            val seen = HashSet<String>()
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC",
            )?.use { c ->
                val idIdx = c.getColumnIndex(CallLog.Calls._ID)
                val numIdx = c.getColumnIndex(CallLog.Calls.NUMBER)
                val nameIdx = c.getColumnIndex(CallLog.Calls.CACHED_NAME)
                val typeIdx = c.getColumnIndex(CallLog.Calls.TYPE)
                val dateIdx = c.getColumnIndex(CallLog.Calls.DATE)
                while (c.moveToNext() && out.size < limit) {
                    val rawNum = if (numIdx >= 0) c.getString(numIdx)?.trim().orEmpty() else ""
                    if (rawNum.isEmpty()) continue
                    val digits = rawNum.filter { it.isDigit() }
                    if (digits.length < 3) continue
                    val key = if (digits.length >= 7) digits.takeLast(9) else digits
                    if (!seen.add(key)) continue
                    val id = if (idIdx >= 0) c.getString(idIdx).orEmpty() else key
                    val cachedName = if (nameIdx >= 0) c.getString(nameIdx)?.trim().orEmpty() else ""
                    val rawType = if (typeIdx >= 0) c.getInt(typeIdx) else 0
                    val dateMillis = if (dateIdx >= 0) c.getLong(dateIdx) else 0L
                    val direction = when (rawType) {
                        CallLog.Calls.INCOMING_TYPE -> CallDirection.INCOMING
                        CallLog.Calls.OUTGOING_TYPE -> CallDirection.OUTGOING
                        CallLog.Calls.MISSED_TYPE,
                        CallLog.Calls.REJECTED_TYPE -> CallDirection.MISSED
                        else -> CallDirection.OTHER
                    }
                    out.add(
                        CallLogEntry(
                            id = id,
                            name = cachedName,
                            phone = rawNum,
                            dateMillis = dateMillis,
                            direction = direction,
                        )
                    )
                }
            }
            out
        }.getOrDefault(emptyList())
    }
}
