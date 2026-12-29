package com.umedjon.voicecalltj

import com.umedjon.voicecalltj.contacts.ContactMatcher
import com.umedjon.voicecalltj.data.DeviceContact
import com.umedjon.voicecalltj.data.FavoriteContact
import com.umedjon.voicecalltj.data.SearchScope
import com.umedjon.voicecalltj.data.SimChoice
import org.junit.Assert.assertEquals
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
}
