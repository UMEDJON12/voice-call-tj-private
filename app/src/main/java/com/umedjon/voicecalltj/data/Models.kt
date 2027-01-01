package com.umedjon.voicecalltj.data

enum class AppLang(val code: String, val label: String) {
    RU("ru", "Русский"),
    TG("tg", "Тоҷикӣ");

    companion object {
        fun fromCode(code: String?): AppLang = entries.firstOrNull { it.code == code } ?: RU
    }
}

enum class SimChoice(val value: Int) {
    ASK(0),
    SIM1(1),
    SIM2(2);

    companion object {
        fun fromValue(value: Int): SimChoice = entries.firstOrNull { it.value == value } ?: ASK
    }
}

enum class SearchScope(val code: String) {
    BOTH("both"),
    FAVORITES("favorites"),
    PHONEBOOK("phonebook");

    companion object {
        fun fromCode(code: String?): SearchScope = entries.firstOrNull { it.code == code } ?: BOTH
    }
}

enum class CallDirection { INCOMING, OUTGOING, MISSED, OTHER }

data class CallLogEntry(
    val id: String,
    val name: String,
    val phone: String,
    val dateMillis: Long,
    val direction: CallDirection,
)

data class FavoriteContact(
    val id: String,
    val name: String,
    val phone: String,
    val aliases: String = "",
    val preferredSim: SimChoice = SimChoice.ASK,
)

data class DeviceContact(
    val id: String,
    val name: String,
    val phone: String,
    val photoUri: String? = null,
)

data class ContactMatch(
    val id: String,
    val name: String,
    val phone: String,
    val aliases: String,
    val isFavorite: Boolean,
    val score: Int,
    val matchedBy: String,
    val preferredSim: SimChoice = SimChoice.ASK,
    val isCallLog: Boolean = false,
    val callDirection: CallDirection? = null,
    val callDateMillis: Long = 0L,
)

data class SimSlotInfo(
    val slotIndex: Int,
    val displayName: String,
    val carrierName: String,
    val handleId: String,
)

data class AppSettings(
    val language: AppLang = AppLang.RU,
    val defaultSim: SimChoice = SimChoice.ASK,
    val searchScope: SearchScope = SearchScope.BOTH,
    val includeCallLog: Boolean = true,
    val autoListenOnStart: Boolean = false,
    val autoStopOnSilence: Boolean = true,
    val silenceHangoverMs: Int = 900,
    val beamSize: Int = 2,
    val dualModelRecognition: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val ttsAnnouncements: Boolean = true,
    val soundEffectsEnabled: Boolean = true,
    val showDebugTranscripts: Boolean = true,
    val showMessengerButtons: Boolean = true,
)

data class VoiceRecognitionResult(
    val tgText: String = "",
    val ruText: String = "",
    val durationMs: Long = 0L,
    val inferenceMs: Long = 0L,
    val error: String = "",
) {
    fun uniqueTexts(): List<String> = buildList {
        val tg = tgText.trim()
        val ru = ruText.trim()
        if (tg.isNotEmpty()) add(tg)
        if (ru.isNotEmpty() && !ru.equals(tg, ignoreCase = true)) add(ru)
    }
}
