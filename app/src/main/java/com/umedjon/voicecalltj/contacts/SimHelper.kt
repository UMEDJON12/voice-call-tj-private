package com.umedjon.voicecalltj.contacts

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.umedjon.voicecalltj.data.SimChoice
import com.umedjon.voicecalltj.data.SimSlotInfo

object SimHelper {

    @SuppressLint("MissingPermission")
    fun listSims(context: Context): List<SimSlotInfo> {
        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPhoneState) return emptyList()

        return runCatching {
            val tm = context.getSystemService(TelecomManager::class.java) ?: return emptyList()
            val sm = context.getSystemService(SubscriptionManager::class.java)
            val subs = sm?.activeSubscriptionInfoList.orEmpty().sortedBy { it.simSlotIndex }
            val handles = tm.callCapablePhoneAccounts.orEmpty()
            if (handles.isEmpty()) return emptyList()
            handles.mapIndexed { idx, handle ->
                val sub = subs.getOrNull(idx)
                val carrier = sub?.carrierName?.toString()?.trim().orEmpty()
                val slotNum = (sub?.simSlotIndex ?: idx) + 1
                val display = if (carrier.isNotEmpty()) "SIM $slotNum ($carrier)" else "SIM $slotNum"
                SimSlotInfo(
                    slotIndex = idx,
                    displayName = display,
                    carrierName = carrier,
                    handleId = handle.id.orEmpty(),
                )
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Places a call directly with the requested SIM slot handle if permitted,
     * otherwise gracefully opens the system dialer with the number filled in.
     * Returns true when direct CALL_PHONE succeeded, false when fell back to dialer.
     */
    @SuppressLint("MissingPermission")
    fun placeCall(context: Context, phone: String, simChoice: SimChoice): Boolean {
        val cleanPhone = phone.trim()
        if (cleanPhone.isEmpty()) return false
        val uri = Uri.fromParts("tel", cleanPhone, null)

        val hasCall = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasCall) {
            val dial = Intent(Intent.ACTION_DIAL, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(dial)
            return false
        }

        val handle = resolvePhoneAccount(context, simChoice)
        val callIntent = Intent(Intent.ACTION_CALL, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (handle != null) {
                putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
                putExtra("com.android.phone.extra.slot", simChoice.value - 1)
                putExtra("simSlot", simChoice.value - 1)
            }
        }
        return runCatching {
            val tm = context.getSystemService(TelecomManager::class.java)
            if (tm != null && handle != null) {
                val extras = Bundle().apply {
                    putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
                }
                tm.placeCall(uri, extras)
            } else {
                context.startActivity(callIntent)
            }
            true
        }.getOrElse {
            context.startActivity(
                Intent(Intent.ACTION_CALL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            true
        }
    }

    @SuppressLint("MissingPermission")
    private fun resolvePhoneAccount(context: Context, simChoice: SimChoice): PhoneAccountHandle? {
        if (simChoice == SimChoice.ASK) return null
        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPhoneState) return null
        return runCatching {
            val tm = context.getSystemService(TelecomManager::class.java) ?: return null
            val handles = tm.callCapablePhoneAccounts.orEmpty()
            val idx = simChoice.value - 1
            handles.getOrNull(idx)
        }.getOrNull()
    }
}
