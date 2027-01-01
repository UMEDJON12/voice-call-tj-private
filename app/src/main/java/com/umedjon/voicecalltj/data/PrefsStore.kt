package com.umedjon.voicecalltj.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

object PrefsStore {
    private const val PREFS_NAME = "voice_call_tj_prefs"
    private const val KEY_FAVORITES = "favorites_json"
    private const val KEY_LANG = "app_lang"
    private const val KEY_DEFAULT_SIM = "default_sim"
    private const val KEY_SEARCH_SCOPE = "search_scope"
    private const val KEY_INCLUDE_CALL_LOG = "include_call_log"
    private const val KEY_AUTO_LISTEN = "auto_listen_on_start"
    private const val KEY_AUTO_STOP = "auto_stop_silence"
    private const val KEY_SILENCE_MS = "silence_hangover_ms"
    private const val KEY_BEAM = "beam_size"
    private const val KEY_DUAL_MODEL = "dual_model"
    private const val KEY_VIBRATION = "vibration_enabled"
    private const val KEY_TTS = "tts_announcements"
    private const val KEY_SOUND_EFFECTS = "sound_effects_enabled"
    private const val KEY_DEBUG = "show_debug_transcripts"
    private const val KEY_MESSENGER_BUTTONS = "show_messenger_buttons"

    private lateinit var prefs: SharedPreferences

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _favorites = MutableStateFlow<List<FavoriteContact>>(emptyList())
    val favorites: StateFlow<List<FavoriteContact>> = _favorites.asStateFlow()

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val systemLang = if (Locale.getDefault().language.lowercase(Locale.ROOT) == "tg") AppLang.TG else AppLang.RU
        _settings.value = AppSettings(
            language = AppLang.fromCode(prefs.getString(KEY_LANG, systemLang.code)),
            defaultSim = SimChoice.fromValue(prefs.getInt(KEY_DEFAULT_SIM, SimChoice.ASK.value)),
            searchScope = SearchScope.fromCode(prefs.getString(KEY_SEARCH_SCOPE, SearchScope.BOTH.code)),
            includeCallLog = prefs.getBoolean(KEY_INCLUDE_CALL_LOG, true),
            autoListenOnStart = prefs.getBoolean(KEY_AUTO_LISTEN, false),
            autoStopOnSilence = prefs.getBoolean(KEY_AUTO_STOP, true),
            silenceHangoverMs = prefs.getInt(KEY_SILENCE_MS, 900).coerceIn(500, 2000),
            beamSize = prefs.getInt(KEY_BEAM, 2).coerceIn(1, 4),
            dualModelRecognition = prefs.getBoolean(KEY_DUAL_MODEL, true),
            vibrationEnabled = prefs.getBoolean(KEY_VIBRATION, true),
            ttsAnnouncements = prefs.getBoolean(KEY_TTS, true),
            soundEffectsEnabled = prefs.getBoolean(KEY_SOUND_EFFECTS, true),
            showDebugTranscripts = prefs.getBoolean(KEY_DEBUG, true),
            showMessengerButtons = prefs.getBoolean(KEY_MESSENGER_BUTTONS, true),
        )
        _favorites.value = loadFavorites()
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        if (!::prefs.isInitialized) return
        prefs.edit()
            .putString(KEY_LANG, next.language.code)
            .putInt(KEY_DEFAULT_SIM, next.defaultSim.value)
            .putString(KEY_SEARCH_SCOPE, next.searchScope.code)
            .putBoolean(KEY_INCLUDE_CALL_LOG, next.includeCallLog)
            .putBoolean(KEY_AUTO_LISTEN, next.autoListenOnStart)
            .putBoolean(KEY_AUTO_STOP, next.autoStopOnSilence)
            .putInt(KEY_SILENCE_MS, next.silenceHangoverMs)
            .putInt(KEY_BEAM, next.beamSize)
            .putBoolean(KEY_DUAL_MODEL, next.dualModelRecognition)
            .putBoolean(KEY_VIBRATION, next.vibrationEnabled)
            .putBoolean(KEY_TTS, next.ttsAnnouncements)
            .putBoolean(KEY_SOUND_EFFECTS, next.soundEffectsEnabled)
            .putBoolean(KEY_DEBUG, next.showDebugTranscripts)
            .putBoolean(KEY_MESSENGER_BUTTONS, next.showMessengerButtons)
            .apply()
    }

    fun addOrUpdateFavorite(
        name: String,
        phone: String,
        aliases: String = "",
        preferredSim: SimChoice = SimChoice.ASK,
        existingId: String? = null,
    ): FavoriteContact {
        val cleanName = name.trim()
        val cleanPhone = phone.trim()
        val cleanAliases = aliases.trim()
        val id = existingId ?: UUID.randomUUID().toString()
        val entry = FavoriteContact(id, cleanName, cleanPhone, cleanAliases, preferredSim)
        val current = _favorites.value.toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx >= 0) {
            current[idx] = entry
        } else {
            val dupIdx = current.indexOfFirst {
                digitsOnly(it.phone).takeLast(9) == digitsOnly(cleanPhone).takeLast(9) &&
                    digitsOnly(cleanPhone).length >= 7
            }
            if (dupIdx >= 0) current[dupIdx] = entry.copy(id = current[dupIdx].id)
            else current.add(0, entry)
        }
        saveFavorites(current)
        return entry
    }

    fun deleteFavorite(id: String) {
        saveFavorites(_favorites.value.filterNot { it.id == id })
    }

    private fun digitsOnly(s: String): String = s.filter { it.isDigit() }

    private fun loadFavorites(): List<FavoriteContact> {
        val raw = prefs.getString(KEY_FAVORITES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").ifBlank { UUID.randomUUID().toString() }
                    val name = o.optString("name").trim()
                    val phone = o.optString("phone").trim()
                    if (name.isEmpty() || phone.isEmpty()) continue
                    add(
                        FavoriteContact(
                            id = id,
                            name = name,
                            phone = phone,
                            aliases = o.optString("aliases", "").trim(),
                            preferredSim = SimChoice.fromValue(o.optInt("preferredSim", 0)),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveFavorites(list: List<FavoriteContact>) {
        _favorites.value = list
        if (!::prefs.isInitialized) return
        val arr = JSONArray()
        for (c in list) {
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("name", c.name)
                    .put("phone", c.phone)
                    .put("aliases", c.aliases)
                    .put("preferredSim", c.preferredSim.value)
            )
        }
        prefs.edit().putString(KEY_FAVORITES, arr.toString()).apply()
    }
}
