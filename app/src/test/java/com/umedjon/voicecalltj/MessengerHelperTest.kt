package com.umedjon.voicecalltj

import com.umedjon.voicecalltj.contacts.MessengerApp
import com.umedjon.voicecalltj.contacts.MessengerContactLinks
import com.umedjon.voicecalltj.contacts.MessengerHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

        val waChatOnly = MessengerContactLinks(waChatDataId = 10L)
        assertFalse(waChatOnly.hasCallActions(MessengerApp.WHATSAPP))
        assertFalse(waChatOnly.hasCallActions(MessengerApp.TELEGRAM))

        val waAudio = MessengerContactLinks(waAudioDataId = 11L)
        assertTrue(waAudio.hasCallActions(MessengerApp.WHATSAPP))
        assertFalse(waAudio.hasCallActions(MessengerApp.TELEGRAM))

        val tgVideo = MessengerContactLinks(tgVideoDataId = 22L)
        assertFalse(tgVideo.hasCallActions(MessengerApp.WHATSAPP))
        assertTrue(tgVideo.hasCallActions(MessengerApp.TELEGRAM))
    }
}
