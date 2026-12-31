package com.umedjon.voicecalltj

import com.umedjon.voicecalltj.contacts.ContactMatcher
import com.umedjon.voicecalltj.data.CallDirection
import com.umedjon.voicecalltj.data.CallLogEntry
import com.umedjon.voicecalltj.data.DeviceContact
import com.umedjon.voicecalltj.data.FavoriteContact
import com.umedjon.voicecalltj.data.SearchScope
import com.umedjon.voicecalltj.data.SimChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactMatcherTest {

    private val favorites = listOf(
        FavoriteContact("1", "Умеджон", "+992900112233", "умед, брат, ака", SimChoice.SIM1),
        FavoriteContact("2", "Равшан Каримов", "+992918445566", "ровшан, таго", SimChoice.ASK),
    )

    private val contacts = listOf(
        DeviceContact("10", "Umedjon Rustamov", "+992935001234"),
        DeviceContact("11", "Ҷамшед Саидов", "+992901994512"),
        DeviceContact("12", "Саидаҳмад", "+992917223344"),
        DeviceContact("13", "Александр Иванов", "+992988776655"),
    )

    @Test
    fun matchesExactAndFuzzyTajikNames() {
        val r1 = ContactMatcher.search(listOf("Умеджон"), favorites, contacts)
        assertEquals("Умеджон", r1.first().name)
        assertTrue(r1.first().isFavorite)

        val r2 = ContactMatcher.search(listOf("ров шан"), favorites, contacts)
        assertEquals("Равшан Каримов", r2.first().name)

        val r3 = ContactMatcher.search(listOf("Джамшед"), favorites, contacts)
        assertEquals("Ҷамшед Саидов", r3.first().name)

        val r4 = ContactMatcher.search(listOf("Саидахмад"), favorites, contacts)
        assertEquals("Саидаҳмад", r4.first().name)
    }

    @Test
    fun matchesTranslitLatinContactFromCyrillicVoice() {
        val r = ContactMatcher.search(listOf("Умеджон Рустамов"), emptyList(), contacts)
        assertEquals("Umedjon Rustamov", r.first().name)
    }

    @Test
    fun matchesDualTranscripts() {
        val r = ContactMatcher.search(listOf("уметь", "Умеджон"), favorites, contacts)
        assertEquals("Умеджон", r.first().name)
    }

    @Test
    fun matchesByAliasAndStripsFillerWords() {
        val r = ContactMatcher.search(listOf("позвони ака"), favorites, contacts)
        assertEquals("Умеджон", r.first().name)
        assertEquals("alias", r.first().matchedBy)
    }

    @Test
    fun matchesByTypedAndSpokenLast4Digits() {
        val typed = ContactMatcher.search(listOf("4512"), favorites, contacts)
        assertEquals("Ҷамшед Саидов", typed.first().name)
        assertEquals("digits", typed.first().matchedBy)

        val spokenRu = ContactMatcher.search(listOf("четыре пять один два"), favorites, contacts)
        assertEquals("Ҷамшед Саидов", spokenRu.first().name)
        assertEquals("digits", spokenRu.first().matchedBy)

        val spokenTj = ContactMatcher.search(listOf("чор панҷ як ду"), favorites, contacts)
        assertEquals("Ҷамшед Саидов", spokenTj.first().name)
    }

    @Test
    fun respectsSearchScope() {
        val favOnly = ContactMatcher.search(listOf("Александр"), favorites, contacts, scope = SearchScope.FAVORITES)
        assertTrue(favOnly.isEmpty())

        val phoneOnly = ContactMatcher.search(listOf("Александр"), favorites, contacts, scope = SearchScope.PHONEBOOK)
        assertEquals("Александр Иванов", phoneOnly.first().name)
    }

    @Test
    fun extractsCompoundFusedAndPhoneticTajikDigits() {
        assertEquals("5257", ContactMatcher.extractDigits("Панчоду, панчо гафт."))
        assertEquals("5257", ContactMatcher.extractDigits("пятьдесят два пятьдесят семь"))
        assertEquals("2145", ContactMatcher.extractDigits("бистуяк чилупанҷ"))
        assertEquals("6899", ContactMatcher.extractDigits("шасту ҳашт наваду нуҳ"))
        assertEquals("6799", ContactMatcher.extractDigits("шастугафт навадунух"))
        assertEquals("35", ContactMatcher.extractDigits("си панҷ"))
        assertEquals("", ContactMatcher.extractDigits("си"))
        assertEquals("1217", ContactMatcher.extractDigits("дувоздаҳ габдах"))
        assertEquals("1019", ContactMatcher.extractDigits("десять девятнадцать"))
    }

    @Test
    fun dualAsrTranscriptRanks5257FirstWithoutFalse527MiddleMatch() {
        val extraContacts = contacts + listOf(
            DeviceContact("20", "Фарҳод", "+992900115257"),
            DeviceContact("21", "Ложный Контакт", "+992550952797"),
        )
        val logs = listOf(
            CallLogEntry("l1", "", "+992550952797", 1_700_000_000_000L, CallDirection.INCOMING),
        )
        val res = ContactMatcher.search(
            queries = listOf("527.", "Панчоду, панчо гафт."),
            favorites = favorites,
            contacts = extraContacts,
            callLogs = logs,
            includeCallLog = true,
        )
        assertTrue(res.isNotEmpty())
        assertEquals("+992900115257", res.first().phone)
        assertEquals("digits", res.first().matchedBy)
        assertFalse(res.any { it.phone == "+992550952797" })
    }

    @Test
    fun hybridDigitPriorityBlocks3DigitMiddleAndRanksSuffixAbove4DigitMiddle() {
        val pool = listOf(
            DeviceContact("30", "Али", "+992900111527"),
            DeviceContact("31", "Бахром", "+992550952797"),
            DeviceContact("32", "Далер", "+992900110952"),
        )

        val threeDigit = ContactMatcher.search(listOf("527"), emptyList(), pool)
        assertEquals(1, threeDigit.size)
        assertEquals("Али", threeDigit.first().name)
        assertFalse(threeDigit.any { it.name == "Бахром" })

        val fourDigitMiddleAndTail = ContactMatcher.search(listOf("0952"), emptyList(), pool)
        assertEquals(2, fourDigitMiddleAndTail.size)
        assertEquals("Далер", fourDigitMiddleAndTail[0].name)
        assertEquals("Бахром", fourDigitMiddleAndTail[1].name)
        assertTrue(fourDigitMiddleAndTail[0].score > fourDigitMiddleAndTail[1].score)

        val fiveDigitMiddle = ContactMatcher.search(listOf("55095"), emptyList(), pool)
        assertEquals(1, fiveDigitMiddle.size)
        assertEquals("Бахром", fiveDigitMiddle.first().name)
        assertEquals("digits", fiveDigitMiddle.first().matchedBy)
    }

    @Test
    fun searchesContactsAndCallLogTogetherWithDeduplicationAndToggle() {
        val phonebook = listOf(
            DeviceContact("40", "Фирдавс", "+992901115257"),
            DeviceContact("41", "Совпадающий Номер", "+992935558899"),
        )
        val logs = listOf(
            CallLogEntry("log1", "", "+992987775257", 1_700_000_002_000L, CallDirection.INCOMING),
            CallLogEntry("log2", "Совпадающий из журнала", "+992935558899", 1_700_000_003_000L, CallDirection.OUTGOING),
        )

        // Different numbers with same 5257 ending -> both returned
        val both = ContactMatcher.search(
            queries = listOf("5257"),
            favorites = emptyList(),
            contacts = phonebook,
            callLogs = logs,
            includeCallLog = true,
        )
        assertEquals(2, both.size)
        assertTrue(both.any { it.phone == "+992901115257" && !it.isCallLog })
        assertTrue(both.any { it.phone == "+992987775257" && it.isCallLog && it.callDirection == CallDirection.INCOMING })

        // Same phone in contacts and call log -> no duplicate, contact card kept
        val dedup = ContactMatcher.search(
            queries = listOf("8899"),
            favorites = emptyList(),
            contacts = phonebook,
            callLogs = logs,
            includeCallLog = true,
        )
        assertEquals(1, dedup.size)
        assertEquals("Совпадающий Номер", dedup.first().name)
        assertFalse(dedup.first().isCallLog)

        // includeCallLog = false -> call log entries excluded
        val disabled = ContactMatcher.search(
            queries = listOf("5257"),
            favorites = emptyList(),
            contacts = phonebook,
            callLogs = logs,
            includeCallLog = false,
        )
        assertEquals(1, disabled.size)
        assertEquals("+992901115257", disabled.first().phone)
        assertFalse(disabled.first().isCallLog)
    }
}
