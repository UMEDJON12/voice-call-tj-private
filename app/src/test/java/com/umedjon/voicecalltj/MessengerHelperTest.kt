package com.umedjon.voicecalltj

import com.umedjon.voicecalltj.contacts.ContactDataAction
import com.umedjon.voicecalltj.contacts.MessengerApp
import com.umedjon.voicecalltj.contacts.MessengerContactLinks
import com.umedjon.voicecalltj.contacts.MessengerHelper
import com.umedjon.voicecalltj.contacts.MessengerMimeSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessengerHelperTest {

    @Test
    fun normalizesPhoneNumbersForMessengers() {
        assertEquals("992919448949", MessengerHelper.normalizePhoneForMessenger("91 944 8949"))
        assertEquals("992550952797", MessengerHelper.normalizePhoneForMessenger("+992 55 095 2797"))
        assertEquals("992900112233", MessengerHelper.normalizePhoneForMessenger("00992900112233"))
        assertEquals("992919448949", MessengerHelper.normalizePhoneForMessenger("0919448949"))
        assertEquals("79991234567", MessengerHelper.normalizePhoneForMessenger("+7 (999) 123-45-67"))
        assertEquals("", MessengerHelper.normalizePhoneForMessenger("123"))
        assertEquals("", MessengerHelper.normalizePhoneForMessenger(""))
        assertEquals("", MessengerHelper.normalizePhoneForMessenger("   ---  "))
    }

    @Test
    fun checksHasCallActionsPerApp() {
        val empty = MessengerContactLinks()
        assertFalse(empty.hasCallActions(MessengerApp.WHATSAPP))
        assertFalse(empty.hasCallActions(MessengerApp.TELEGRAM))

        val waChatOnly = MessengerContactLinks(
            waChat = ContactDataAction(10L, MessengerHelper.MIME_WA_PROFILE),
        )
        assertFalse(waChatOnly.hasCallActions(MessengerApp.WHATSAPP))
        assertFalse(waChatOnly.hasCallActions(MessengerApp.TELEGRAM))

        val waAudio = MessengerContactLinks(
            waAudio = ContactDataAction(11L, MessengerHelper.MIME_WA_AUDIO),
        )
        assertTrue(waAudio.hasCallActions(MessengerApp.WHATSAPP))
        assertFalse(waAudio.hasCallActions(MessengerApp.TELEGRAM))

        val tgVideo = MessengerContactLinks(
            tgVideo = ContactDataAction(22L, MessengerHelper.MIME_TG_VIDEO),
        )
        assertFalse(tgVideo.hasCallActions(MessengerApp.WHATSAPP))
        assertTrue(tgVideo.hasCallActions(MessengerApp.TELEGRAM))
    }

    @Test
    fun classifiesOfficialAndForkMessengerMimes() {
        // Официальный WhatsApp
        assertEquals(
            MessengerMimeSlot.WA_CHAT,
            MessengerHelper.classifyMessengerMime("vnd.android.cursor.item/vnd.whatsapp.profile"),
        )
        assertEquals(
            MessengerMimeSlot.WA_AUDIO,
            MessengerHelper.classifyMessengerMime("vnd.android.cursor.item/vnd.whatsapp.voip.call"),
        )
        assertEquals(
            MessengerMimeSlot.WA_VIDEO,
            MessengerHelper.classifyMessengerMime("vnd.android.cursor.item/vnd.whatsapp.video.call"),
        )
        // WhatsApp Business
        assertEquals(
            MessengerMimeSlot.WA_AUDIO,
            MessengerHelper.classifyMessengerMime("vnd.android.cursor.item/vnd.whatsapp.w4b.voip.call"),
        )
        assertEquals(
            MessengerMimeSlot.WA_VIDEO,
            MessengerHelper.classifyMessengerMime("vnd.android.cursor.item/vnd.whatsapp.w4b.video.call"),
        )
        // Официальный Telegram
        assertEquals(
            MessengerMimeSlot.TG_CHAT,
            MessengerHelper.classifyMessengerMime("vnd.android.cursor.item/vnd.org.telegram.messenger.android.profile"),
        )
        assertEquals(
            MessengerMimeSlot.TG_AUDIO,
            MessengerHelper.classifyMessengerMime("vnd.android.cursor.item/vnd.org.telegram.messenger.android.call"),
        )
        assertEquals(
            MessengerMimeSlot.TG_VIDEO,
            MessengerHelper.classifyMessengerMime("vnd.android.cursor.item/vnd.org.telegram.messenger.android.call.video"),
        )
        // Форки Telegram: Plus, TJ Gram, Telegram X, blindGram
        assertEquals(
            MessengerMimeSlot.TG_AUDIO,
            MessengerHelper.classifyMessengerMime("vnd.android.cursor.item/vnd.org.telegram.plus.android.call"),
        )
        assertEquals(
            MessengerMimeSlot.TG_VIDEO,
            MessengerHelper.classifyMessengerMime("vnd.android.cursor.item/vnd.com.umedjon.tjgram.android.call.video"),
        )
        assertEquals(
            MessengerMimeSlot.TG_AUDIO,
            MessengerHelper.classifyMessengerMime("vnd.android.cursor.item/vnd.org.thunderdog.challegram.call"),
        )
        assertEquals(
            MessengerMimeSlot.TG_AUDIO,
            MessengerHelper.classifyMessengerMime("vnd.android.cursor.item/vnd.org.telegram.blindgram.android.call"),
        )
        // Регистронезависимость
        assertEquals(
            MessengerMimeSlot.WA_VIDEO,
            MessengerHelper.classifyMessengerMime("VND.ANDROID.CURSOR.ITEM/VND.WHATSAPP.VIDEO.CALL"),
        )
        // Посторонние MIME
        assertNull(MessengerHelper.classifyMessengerMime("vnd.android.cursor.item/phone_v2"))
        assertNull(MessengerHelper.classifyMessengerMime("vnd.android.cursor.item/email_v2"))
    }

    @Test
    fun matchesPhoneTailAccuratelyForJidAndFormattedNumbers() {
        assertTrue(MessengerHelper.matchesPhoneTail("992917455455@s.whatsapp.net", "917455455"))
        assertTrue(MessengerHelper.matchesPhoneTail("+992 91 745 5455", "917455455"))
        assertTrue(MessengerHelper.matchesPhoneTail("Позвонить +992917455455", "917455455"))
        assertFalse(MessengerHelper.matchesPhoneTail("+99291745545599", "917455455"))
        assertFalse(MessengerHelper.matchesPhoneTail("123456789", "917455455"))
        assertFalse(MessengerHelper.matchesPhoneTail(null, "917455455"))
        assertFalse(MessengerHelper.matchesPhoneTail("", "917455455"))
    }
}
