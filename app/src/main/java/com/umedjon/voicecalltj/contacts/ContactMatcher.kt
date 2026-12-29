package com.umedjon.voicecalltj.contacts

import com.umedjon.voicecalltj.data.ContactMatch
import com.umedjon.voicecalltj.data.DeviceContact
import com.umedjon.voicecalltj.data.FavoriteContact
import com.umedjon.voicecalltj.data.SearchScope
import com.umedjon.voicecalltj.data.SimChoice
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin offline contact matcher tailored for Tajik, Russian, and Latin names,
 * plus spoken last-4-digits queries.
 */
object ContactMatcher {

    private val FILLER_WORDS = setOf(
        "позвони", "позвонить", "набери", "набрать", "вызов", "вызови", "звонок",
        "звони", "звонить", "контакт", "контакту", "найди", "найти", "покажи",
        "занг", "занги", "зан", "занзадан", "бизан", "бизанед", "биёб", "ёб", "пайдо", "кун",
        "call", "dial", "phone", "find", "show",
        "да", "ба", "к", "ко", "на", "по", "в", "у", "и", "а", "бо", "аз", "дар", "то",
    )

    private val DIGIT_WORDS = mapOf(
        // Russian
        "ноль" to "0", "нуль" to "0", "один" to "1", "одна" to "1", "два" to "2", "две" to "2",
        "три" to "3", "четыре" to "4", "пять" to "5", "шесть" to "6", "семь" to "7",
        "восемь" to "8", "девять" to "9",
        // Tajik
        "сифр" to "0", "нол" to "0", "як" to "1", "ду" to "2", "се" to "3", "чор" to "4",
        "панч" to "5", "панҷ" to "5", "шаш" to "6", "хафт" to "7", "ҳафт" to "7",
        "хашт" to "8", "ҳашт" to "8", "нух" to "9", "нӯҳ" to "9", "нуҳ" to "9",
        // English
        "zero" to "0", "oh" to "0", "one" to "1", "two" to "2", "three" to "3", "four" to "4",
        "five" to "5", "six" to "6", "seven" to "7", "eight" to "8", "nine" to "9",
    )

    fun search(
        queries: List<String>,
        favorites: List<FavoriteContact>,
        contacts: List<DeviceContact>,
        scope: SearchScope = SearchScope.BOTH,
        limit: Int = 6,
    ): List<ContactMatch> {
        val cleanQueries = queries.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanQueries.isEmpty()) return emptyList()

        val candidates = buildCandidates(favorites, contacts, scope)
        val results = ArrayList<ContactMatch>()

        for (c in candidates) {
            var bestScore = 0
            var bestReason = "name"
            for (q in cleanQueries) {
                val (s, r) = scoreCandidate(q, c)
                if (s > bestScore) {
                    bestScore = s
                    bestReason = r
                }
            }
            if (bestScore >= 52) {
                val boosted = if (c.isFavorite) (bestScore + 4).coerceAtMost(100) else bestScore
                results.add(
                    ContactMatch(
                        id = c.id,
                        name = c.name,
                        phone = c.phone,
                        aliases = c.aliases,
                        isFavorite = c.isFavorite,
                        score = boosted,
                        matchedBy = bestReason,
                        preferredSim = c.preferredSim,
                    )
                )
            }
        }

        return results
            .sortedWith(
                compareByDescending<ContactMatch> { it.score }
                    .thenByDescending { it.isFavorite }
                    .thenBy { it.name.lowercase() }
            )
            .take(limit)
    }

    private data class Candidate(
        val id: String,
        val name: String,
        val phone: String,
        val phoneDigits: String,
        val aliases: String,
        val aliasList: List<String>,
        val isFavorite: Boolean,
        val preferredSim: SimChoice,
    )

    private fun buildCandidates(
        favorites: List<FavoriteContact>,
        contacts: List<DeviceContact>,
        scope: SearchScope,
    ): List<Candidate> {
        val out = ArrayList<Candidate>()
        val seenPhones = HashSet<String>()

        if (scope == SearchScope.BOTH || scope == SearchScope.FAVORITES) {
            for (f in favorites) {
                val d = digitsOnly(f.phone)
                val key = if (d.length >= 7) d.takeLast(9) else "${f.name.lowercase()}|$d"
                seenPhones.add(key)
                out.add(
                    Candidate(
                        id = "fav:${f.id}",
                        name = f.name,
                        phone = f.phone,
                        phoneDigits = d,
                        aliases = f.aliases,
                        aliasList = splitAliases(f.aliases),
                        isFavorite = true,
                        preferredSim = f.preferredSim,
                    )
                )
            }
        }

        if (scope == SearchScope.BOTH || scope == SearchScope.PHONEBOOK) {
            for (c in contacts) {
                val d = digitsOnly(c.phone)
                val key = if (d.length >= 7) d.takeLast(9) else "${c.name.lowercase()}|$d"
                if (!seenPhones.add(key)) continue
                out.add(
                    Candidate(
                        id = "ph:${c.id}:$key",
                        name = c.name,
                        phone = c.phone,
                        phoneDigits = d,
                        aliases = "",
                        aliasList = emptyList(),
                        isFavorite = false,
                        preferredSim = SimChoice.ASK,
                    )
                )
            }
        }
        return out
    }

    private fun scoreCandidate(rawQuery: String, c: Candidate): Pair<Int, String> {
        // 1. Check digits query (typed or spoken, e.g., "4512" or "четыре пять один два")
        val extractedDigits = extractDigits(rawQuery)
        var bestScore = 0
        var bestReason = "name"

        if (extractedDigits.length >= 3 && c.phoneDigits.isNotEmpty()) {
            if (c.phoneDigits.endsWith(extractedDigits)) {
                bestScore = (92 + extractedDigits.length.coerceAtMost(8)).coerceAtMost(100)
                bestReason = "digits"
            } else if (c.phoneDigits.contains(extractedDigits)) {
                bestScore = 82
                bestReason = "digits"
            } else if (extractedDigits.length >= 4 && c.phoneDigits.length >= 4) {
                val tail = c.phoneDigits.takeLast(extractedDigits.length)
                val sim = similarity(extractedDigits, tail)
                if (sim >= 0.75) {
                    val s = (sim * 80).toInt()
                    if (s > bestScore) {
                        bestScore = s
                        bestReason = "digits"
                    }
                }
            }
        }

        // 2. Clean text query (remove filler verbs like "позвони" / "занг зан")
        val query = stripFillerWords(rawQuery)
        if (query.isEmpty()) return bestScore to bestReason

        // Score against name
        val nameScore = scorePhrase(query, c.name)
        if (nameScore > bestScore) {
            bestScore = nameScore
            bestReason = "name"
        }

        // Score against voice aliases
        for (alias in c.aliasList) {
            val s = scorePhrase(query, alias)
            if (s > bestScore) {
                bestScore = s
                bestReason = "alias"
            }
        }

        return bestScore to bestReason
    }

    private fun scorePhrase(query: String, target: String): Int {
        val qNorm = normalizeCyrillic(query)
        val tNorm = normalizeCyrillic(target)
        if (qNorm.isEmpty() || tNorm.isEmpty()) return 0

        if (qNorm == tNorm) return 100

        val qLat = translitToLatin(qNorm)
        val tLat = translitToLatin(tNorm)
        if (qLat == tLat && qLat.isNotEmpty()) return 98

        val qCompact = qLat.replace(" ", "")
        val tCompact = tLat.replace(" ", "")
        if (qCompact == tCompact && qCompact.isNotEmpty()) return 96

        val qSkel = phoneticSkeleton(qLat)
        val tSkel = phoneticSkeleton(tLat)

        // Substring / prefix match
        var score = 0
        if (tNorm.startsWith(qNorm) || tLat.startsWith(qLat)) {
            val ratio = qCompact.length.toDouble() / max(1, tCompact.length)
            score = max(score, (78 + ratio * 18).toInt().coerceAtMost(95))
        } else if (tNorm.contains(qNorm) || tLat.contains(qLat)) {
            score = max(score, 84)
        }

        // Full-string similarity (normal + compact + phonetic)
        val simLat = similarity(qLat, tLat)
        val simCompact = similarity(qCompact, tCompact)
        val simSkel = similarity(qSkel, tSkel)
        score = max(score, (simLat * 96).toInt())
        score = max(score, (simCompact * 94).toInt())
        score = max(score, (simSkel * 88).toInt())

        // Token-by-token best match (e.g., query "Умеджон" against contact "Умеджон Каримов")
        val qTokens = qLat.split(' ').filter { it.length >= 2 }
        val tTokens = tLat.split(' ').filter { it.length >= 2 }
        if (qTokens.isNotEmpty() && tTokens.isNotEmpty()) {
            var sum = 0.0
            for (qt in qTokens) {
                val qs = phoneticSkeleton(qt)
                var bestTok = 0.0
                for (tt in tTokens) {
                    if (qt == tt) {
                        bestTok = 1.0
                        break
                    }
                    if (tt.startsWith(qt) && qt.length >= 3) {
                        bestTok = max(bestTok, 0.90)
                    }
                    val d1 = similarity(qt, tt)
                    val d2 = similarity(qs, phoneticSkeleton(tt)) * 0.92
                    bestTok = max(bestTok, max(d1, d2))
                }
                sum += bestTok
            }
            val avg = sum / qTokens.size
            val tokenScore = (avg * 93).toInt()
            score = max(score, tokenScore)
        }

        return score.coerceIn(0, 100)
    }

    fun normalizeCyrillic(input: String): String {
        val sb = StringBuilder(input.length)
        for (raw in input.lowercase()) {
            when (raw) {
                'ӣ', 'й' -> sb.append('и')
                'ӯ' -> sb.append('у')
                'қ' -> sb.append('к')
                'ҳ' -> sb.append('х')
                'ғ' -> sb.append('г')
                'ҷ' -> sb.append("дж")
                'ё' -> sb.append('е')
                'э' -> sb.append('е')
                'щ' -> sb.append('ш')
                'ъ', 'ь' -> Unit
                else -> {
                    if (raw.isLetterOrDigit()) sb.append(raw)
                    else sb.append(' ')
                }
            }
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    fun translitToLatin(input: String): String {
        val sb = StringBuilder(input.length * 2)
        for (ch in input.lowercase()) {
            when (ch) {
                'а' -> sb.append('a')
                'б' -> sb.append('b')
                'в' -> sb.append('v')
                'г', 'ғ' -> sb.append('g')
                'д' -> sb.append('d')
                'е', 'ё', 'э' -> sb.append('e')
                'ж' -> sb.append("zh")
                'з' -> sb.append('z')
                'и', 'ӣ', 'й' -> sb.append('i')
                'к', 'қ' -> sb.append('k')
                'л' -> sb.append('l')
                'м' -> sb.append('m')
                'н' -> sb.append('n')
                'о' -> sb.append('o')
                'п' -> sb.append('p')
                'р' -> sb.append('r')
                'с' -> sb.append('s')
                'т' -> sb.append('t')
                'у', 'ӯ' -> sb.append('u')
                'ф' -> sb.append('f')
                'х', 'ҳ' -> sb.append('h')
                'ц' -> sb.append("ts")
                'ч' -> sb.append("ch")
                'ҷ' -> sb.append("j")
                'ш', 'щ' -> sb.append("sh")
                'ы' -> sb.append('i')
                'ю' -> sb.append("yu")
                'я' -> sb.append("ya")
                'ъ', 'ь' -> Unit
                'j' -> sb.append("j")
                else -> {
                    if (ch in 'a'..'z' || ch.isDigit()) sb.append(ch)
                    else sb.append(' ')
                }
            }
        }
        return sb.toString()
            .replace("dzh", "j")
            .replace("dj", "j")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /**
     * Collapses common Tajik/Russian ASR confusions (vowels, voiced/unvoiced stops,
     * repeated consonants) so slight transcription slips still rank the right contact.
     */
    fun phoneticSkeleton(latin: String): String {
        val s = latin.lowercase()
            .replace("zh", "j")
            .replace("ch", "j")
            .replace("sh", "s")
            .replace("kh", "h")
            .replace("gh", "g")
            .replace("q", "k")
            .replace("w", "v")
            .replace("c", "k")
            .replace("y", "i")
            .replace("o", "a")
            .replace("e", "i")
            .replace("p", "b")
            .replace("t", "d")
            .replace("f", "v")
            .replace("z", "s")
            .replace("g", "k")
            .replace(" ", "")
        val sb = StringBuilder(s.length)
        var prev = '\u0000'
        for (ch in s) {
            if (ch != prev) {
                sb.append(ch)
                prev = ch
            }
        }
        return sb.toString()
    }

    private fun stripFillerWords(raw: String): String {
        val norm = normalizeCyrillic(raw)
        val tokens = norm.split(' ').filter { it.isNotEmpty() }
        val filtered = tokens.filterNot { it in FILLER_WORDS }
        return if (filtered.isNotEmpty()) filtered.joinToString(" ") else norm
    }

    fun extractDigits(raw: String): String {
        val sb = StringBuilder()
        val lower = raw.lowercase()
        val tokens = lower.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        for (tok in tokens) {
            if (tok.all { it.isDigit() }) {
                sb.append(tok)
            } else {
                val mapped = DIGIT_WORDS[tok]
                if (mapped != null) sb.append(mapped)
            }
        }
        return sb.toString()
    }

    private fun splitAliases(raw: String): List<String> =
        raw.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }

    private fun digitsOnly(s: String): String = s.filter { it.isDigit() }

    fun similarity(a: String, b: String): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        val dist = levenshtein(a, b)
        val maxLen = max(a.length, b.length)
        return (1.0 - dist.toDouble() / maxLen).coerceIn(0.0, 1.0)
    }

    fun levenshtein(a: String, b: String): Int {
        val n = a.length
        val m = b.length
        if (n == 0) return m
        if (m == 0) return n
        var prev = IntArray(m + 1) { it }
        var cur = IntArray(m + 1)
        for (i in 1..n) {
            cur[0] = i
            val ca = a[i - 1]
            for (j in 1..m) {
                val cost = if (ca == b[j - 1]) 0 else 1
                cur[j] = min(min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            val tmp = prev
            prev = cur
            cur = tmp
        }
        return prev[m]
    }
}
