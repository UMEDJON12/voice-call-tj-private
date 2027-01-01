package com.umedjon.voicecalltj

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.umedjon.voicecalltj.audio.SoundFeedback
import com.umedjon.voicecalltj.audio.VoiceRecorder
import com.umedjon.voicecalltj.contacts.CallLogRepository
import com.umedjon.voicecalltj.contacts.ContactMatcher
import com.umedjon.voicecalltj.contacts.ContactsRepository
import com.umedjon.voicecalltj.contacts.MessengerApp
import com.umedjon.voicecalltj.contacts.MessengerContactLinks
import com.umedjon.voicecalltj.contacts.MessengerHelper
import com.umedjon.voicecalltj.contacts.SimHelper
import com.umedjon.voicecalltj.data.AppLang
import com.umedjon.voicecalltj.data.CallDirection
import com.umedjon.voicecalltj.data.CallLogEntry
import com.umedjon.voicecalltj.data.ContactMatch
import com.umedjon.voicecalltj.data.DeviceContact
import com.umedjon.voicecalltj.data.FavoriteContact
import com.umedjon.voicecalltj.data.PrefsStore
import com.umedjon.voicecalltj.data.SearchScope
import com.umedjon.voicecalltj.data.SimChoice
import com.umedjon.voicecalltj.data.SimSlotInfo
import com.umedjon.voicecalltj.data.UiStrings
import com.umedjon.voicecalltj.data.VoiceRecognitionResult
import com.umedjon.voicecalltj.data.stringsFor
import com.umedjon.voicecalltj.tinyasr.TinyAsrEngine
import com.umedjon.voicecalltj.tinyasr.TinyAsrModels
import com.umedjon.voicecalltj.updates.AppUpdates
import com.umedjon.voicecalltj.updates.PublicUpdateFiles
import com.umedjon.voicecalltj.util.TtsHelper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val AppBg = Color(0xFF0F172A)
private val CardBg = Color(0xFF1E293B)
private val CardHighlight = Color(0xFF134E4A)
private val TealAccent = Color(0xFF14B8A6)
private val TealDeep = Color(0xFF0F766E)
private val RedListen = Color(0xFFEF4444)
private val GoldStar = Color(0xFFFBBF24)
private val TextMuted = Color(0xFF94A3B8)
private val WhatsAppGreen = Color(0xFF15803D)
private val TelegramBlue = Color(0xFF0284C7)

private const val KEY_STARTUP_PERM_REQUESTED = "startup_perm_requested"

private val VoiceCallTheme = darkColorScheme(
    primary = TealAccent,
    onPrimary = Color(0xFF042F2E),
    secondary = Color(0xFF34D399),
    background = AppBg,
    surface = CardBg,
    onBackground = Color.White,
    onSurface = Color.White,
)

private enum class ListenPhase { IDLE, LISTENING, RECOGNIZING }

class MainActivity : ComponentActivity() {
    private val recorder = VoiceRecorder()
    private val dataScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val loadLock = Any()
    private val deviceContacts = mutableStateOf<List<DeviceContact>>(emptyList())
    private val callLogEntries = mutableStateOf<List<CallLogEntry>>(emptyList())
    private val simSlots = mutableStateOf<List<SimSlotInfo>>(emptyList())
    private val hasMicPerm = mutableStateOf(false)
    private val hasContactsPerm = mutableStateOf(false)
    private val hasCallPerm = mutableStateOf(false)
    private val hasCallLogPerm = mutableStateOf(false)
    private val hasWhatsApp = mutableStateOf(false)
    private val hasTelegram = mutableStateOf(false)
    private val waitingForStartupPerms = mutableStateOf(false)
    private var startupPermRequested = false
    private val pendingAutoListen = mutableStateOf(false)

    @Volatile
    private var contactsLoadDeferred: CompletableDeferred<List<DeviceContact>>? = null

    @Volatile
    private var callLogsLoadDeferred: CompletableDeferred<List<CallLogEntry>>? = null

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        waitingForStartupPerms.value = false
        refreshPermissionsAndData()
    }

    private val callLogPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCallLogPerm.value = granted || isGranted(Manifest.permission.READ_CALL_LOG)
        if (hasCallLogPerm.value && PrefsStore.settings.value.includeCallLog) {
            loadCallLogsAsync()
        } else if (!hasCallLogPerm.value) {
            callLogEntries.value = emptyList()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startupPermRequested = savedInstanceState?.getBoolean(KEY_STARTUP_PERM_REQUESTED, false) ?: false
        PrefsStore.init(this)
        TtsHelper.init(this)
        SoundFeedback.init(this)
        refreshPermissionsAndData()
        if (!startupPermRequested) {
            val missing = missingStartupPermissions()
            if (missing.isNotEmpty()) {
                startupPermRequested = true
                waitingForStartupPerms.value = true
                window.decorView.post { permLauncher.launch(missing) }
            }
        }
        if (shouldAutoListen(intent) || PrefsStore.settings.value.autoListenOnStart) {
            pendingAutoListen.value = true
        }

        setContent {
            MaterialTheme(colorScheme = VoiceCallTheme) {
                Surface(modifier = Modifier.fillMaxSize(), color = AppBg) {
                    VoiceCallScreen(
                        activity = this,
                        recorder = recorder,
                        contacts = deviceContacts.value,
                        callLogs = callLogEntries.value,
                        sims = simSlots.value,
                        hasMicPerm = hasMicPerm.value,
                        hasContactsPerm = hasContactsPerm.value,
                        hasCallPerm = hasCallPerm.value,
                        hasCallLogPerm = hasCallLogPerm.value,
                        hasWhatsApp = hasWhatsApp.value,
                        hasTelegram = hasTelegram.value,
                        waitingForStartupPerms = waitingForStartupPerms.value,
                        pendingAutoListen = pendingAutoListen.value,
                        onConsumeAutoListen = { pendingAutoListen.value = false },
                        onRequestPermissions = { requestAllPermissions() },
                        onRequestCallLogPermission = { requestCallLogPermission() },
                        onReloadContacts = { loadDeviceContactsAsync() },
                        onReloadCallLogs = { loadCallLogsAsync() },
                        onCheckUpdates = { AppUpdates.check(this, manual = true) },
                    )
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_STARTUP_PERM_REQUESTED, startupPermRequested)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (shouldAutoListen(intent)) {
            pendingAutoListen.value = true
        }
    }

    override fun onResume() {
        super.onResume()
        hasMicPerm.value = isGranted(Manifest.permission.RECORD_AUDIO)
        hasContactsPerm.value = isGranted(Manifest.permission.READ_CONTACTS)
        hasCallPerm.value = isGranted(Manifest.permission.CALL_PHONE)
        hasCallLogPerm.value = isGranted(Manifest.permission.READ_CALL_LOG)
        hasWhatsApp.value = MessengerHelper.isWhatsAppInstalled(this)
        hasTelegram.value = MessengerHelper.isTelegramInstalled(this)
        simSlots.value = SimHelper.listSims(this)
        if (hasContactsPerm.value && deviceContacts.value.isEmpty() && contactsLoadDeferred?.isActive != true) {
            loadDeviceContactsAsync()
        } else if (!hasContactsPerm.value) {
            deviceContacts.value = emptyList()
        }
        if (hasCallLogPerm.value && PrefsStore.settings.value.includeCallLog) {
            if (callLogsLoadDeferred?.isActive != true) {
                loadCallLogsAsync()
            }
        } else if (!hasCallLogPerm.value) {
            callLogEntries.value = emptyList()
        }
        AppUpdates.resumed(this)
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        @Suppress("DEPRECATION")
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == AppUpdates.NOTIF_PERMISSION) AppUpdates.notificationPermissionResult(this)
        if (requestCode == AppUpdates.STORAGE_PERMISSION) AppUpdates.storagePermissionResult(this)
    }

    override fun onDestroy() {
        AppUpdates.setSuppressAutoOffer { false }
        recorder.stop()
        dataScope.cancel()
        AppUpdates.detach(this)
        super.onDestroy()
    }

    private fun shouldAutoListen(i: Intent?): Boolean {
        return i?.action == "com.umedjon.voicecalltj.action.QUICK_VOICE_CALL" ||
            i?.getBooleanExtra("auto_listen", false) == true
    }

    private fun refreshPermissionsAndData() {
        hasMicPerm.value = isGranted(Manifest.permission.RECORD_AUDIO)
        hasContactsPerm.value = isGranted(Manifest.permission.READ_CONTACTS)
        hasCallPerm.value = isGranted(Manifest.permission.CALL_PHONE)
        hasCallLogPerm.value = isGranted(Manifest.permission.READ_CALL_LOG)
        hasWhatsApp.value = MessengerHelper.isWhatsAppInstalled(this)
        hasTelegram.value = MessengerHelper.isTelegramInstalled(this)
        simSlots.value = SimHelper.listSims(this)
        if (hasContactsPerm.value) {
            loadDeviceContactsAsync()
        } else {
            deviceContacts.value = emptyList()
        }
        if (hasCallLogPerm.value && PrefsStore.settings.value.includeCallLog) {
            loadCallLogsAsync()
        } else if (!hasCallLogPerm.value) {
            callLogEntries.value = emptyList()
        }
    }

    private fun loadDeviceContactsAsync(): CompletableDeferred<List<DeviceContact>> {
        val deferred = CompletableDeferred<List<DeviceContact>>()
        synchronized(loadLock) {
            contactsLoadDeferred = deferred
        }
        dataScope.launch {
            try {
                val loaded = runCatching { ContactsRepository.loadContacts(this@MainActivity) }
                    .getOrDefault(emptyList())
                withContext(Dispatchers.Main.immediate) {
                    if (contactsLoadDeferred === deferred) {
                        deviceContacts.value = loaded
                    }
                }
                deferred.complete(loaded)
            } finally {
                if (!deferred.isCompleted) {
                    deferred.cancel()
                }
            }
        }
        return deferred
    }

    private fun loadCallLogsAsync(): CompletableDeferred<List<CallLogEntry>> {
        val deferred = CompletableDeferred<List<CallLogEntry>>()
        synchronized(loadLock) {
            callLogsLoadDeferred = deferred
        }
        dataScope.launch {
            try {
                val loaded = runCatching { CallLogRepository.loadRecentCalls(this@MainActivity) }
                    .getOrDefault(emptyList())
                withContext(Dispatchers.Main.immediate) {
                    if (callLogsLoadDeferred === deferred) {
                        callLogEntries.value = loaded
                    }
                }
                deferred.complete(loaded)
            } finally {
                if (!deferred.isCompleted) {
                    deferred.cancel()
                }
            }
        }
        return deferred
    }

    suspend fun ensureDataReadyForSearch(
        includeCallLog: Boolean,
    ): Pair<List<DeviceContact>, List<CallLogEntry>> = withContext(Dispatchers.IO) {
        val contactsResult = if (hasContactsPerm.value) {
            val inFlight = synchronized(loadLock) { contactsLoadDeferred }
            when {
                inFlight != null && !inFlight.isCompleted -> runCatching { inFlight.await() }.getOrDefault(deviceContacts.value)
                deviceContacts.value.isNotEmpty() -> deviceContacts.value
                inFlight != null -> runCatching { inFlight.await() }.getOrDefault(deviceContacts.value)
                else -> runCatching { loadDeviceContactsAsync().await() }.getOrDefault(deviceContacts.value)
            }
        } else {
            emptyList()
        }

        val callLogsResult = if (includeCallLog && hasCallLogPerm.value) {
            val inFlight = synchronized(loadLock) { callLogsLoadDeferred }
            when {
                inFlight != null && !inFlight.isCompleted -> runCatching { inFlight.await() }.getOrDefault(callLogEntries.value)
                callLogEntries.value.isNotEmpty() -> callLogEntries.value
                inFlight != null -> runCatching { inFlight.await() }.getOrDefault(callLogEntries.value)
                else -> runCatching { loadCallLogsAsync().await() }.getOrDefault(callLogEntries.value)
            }
        } else {
            emptyList()
        }

        contactsResult to callLogsResult
    }

    private fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun missingStartupPermissions(): Array<String> {
        val required = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.READ_PHONE_STATE)
            if (PrefsStore.settings.value.includeCallLog) {
                add(Manifest.permission.READ_CALL_LOG)
            }
        }
        return required.filterNot { isGranted(it) }.toTypedArray()
    }

    private fun requestAllPermissions() {
        val list = arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CALL_LOG,
        )
        permLauncher.launch(list)
    }

    private fun requestCallLogPermission() {
        callLogPermLauncher.launch(Manifest.permission.READ_CALL_LOG)
    }
}

@Composable
private fun VoiceCallScreen(
    activity: MainActivity,
    recorder: VoiceRecorder,
    contacts: List<DeviceContact>,
    callLogs: List<CallLogEntry>,
    sims: List<SimSlotInfo>,
    hasMicPerm: Boolean,
    hasContactsPerm: Boolean,
    hasCallPerm: Boolean,
    hasCallLogPerm: Boolean,
    hasWhatsApp: Boolean,
    hasTelegram: Boolean,
    waitingForStartupPerms: Boolean,
    pendingAutoListen: Boolean,
    onConsumeAutoListen: () -> Unit,
    onRequestPermissions: () -> Unit,
    onRequestCallLogPermission: () -> Unit,
    onReloadContacts: () -> Unit,
    onReloadCallLogs: () -> Unit,
    onCheckUpdates: () -> Unit,
) {
    val settings by PrefsStore.settings.collectAsState()
    val favorites by PrefsStore.favorites.collectAsState()
    val modelsState by TinyAsrModels.state.collectAsState()
    val s = remember(settings.language) { stringsFor(settings.language) }
    val scope = rememberCoroutineScope()

    val latestContacts by rememberUpdatedState(contacts)
    val latestCallLogs by rememberUpdatedState(callLogs)
    val latestSims by rememberUpdatedState(sims)

    var currentTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var listenPhase by remember { mutableStateOf(ListenPhase.IDLE) }
    var amplitude by remember { mutableFloatStateOf(0f) }
    var lastResult by remember { mutableStateOf<VoiceRecognitionResult?>(null) }
    var matches by remember { mutableStateOf<List<ContactMatch>>(emptyList()) }
    var statusBanner by remember { mutableStateOf("") }
    var pendingCallTarget by remember { mutableStateOf<ContactMatch?>(null) }
    var pendingMessengerAction by remember { mutableStateOf<Triple<ContactMatch, MessengerApp, MessengerContactLinks>?>(null) }
    var resolvingMessenger by remember { mutableStateOf(false) }
    var editingFavorite by remember { mutableStateOf<FavoriteContact?>(null) }
    var showFavoriteDialog by remember { mutableStateOf(false) }
    var showPhonebookPicker by remember { mutableStateOf(false) }

    LaunchedEffect(listenPhase) {
        val busy = listenPhase != ListenPhase.IDLE
        AppUpdates.setSuppressAutoOffer { busy }
    }

    fun initiateCall(match: ContactMatch) {
        val currentSims = latestSims
        val chosen = when {
            match.preferredSim != SimChoice.ASK -> match.preferredSim
            settings.defaultSim != SimChoice.ASK -> settings.defaultSim
            currentSims.size == 1 -> SimChoice.SIM1
            currentSims.size >= 2 -> {
                pendingCallTarget = match
                return
            }
            else -> SimChoice.ASK
        }
        val simText = when (chosen) {
            SimChoice.SIM1 -> currentSims.getOrNull(0)?.displayName ?: s.sim1
            SimChoice.SIM2 -> currentSims.getOrNull(1)?.displayName ?: s.sim2
            SimChoice.ASK -> ""
        }
        TtsHelper.speak(s.callingAnnounce(match.name, simText))
        val direct = SimHelper.placeCall(activity, match.phone, chosen)
        if (!direct) {
            TtsHelper.toast(s.dialerFallbackNote, long = true)
        }
    }

    fun executeCallWithSim(match: ContactMatch, simChoice: SimChoice) {
        pendingCallTarget = null
        val currentSims = latestSims
        val label = when (simChoice) {
            SimChoice.SIM1 -> currentSims.getOrNull(0)?.displayName ?: s.sim1
            SimChoice.SIM2 -> currentSims.getOrNull(1)?.displayName ?: s.sim2
            SimChoice.ASK -> ""
        }
        TtsHelper.speak(s.callingAnnounce(match.name, label))
        val direct = SimHelper.placeCall(activity, match.phone, simChoice)
        if (!direct) {
            TtsHelper.toast(s.dialerFallbackNote, long = true)
        }
    }

    fun openMessenger(match: ContactMatch, app: MessengerApp) {
        if (resolvingMessenger) return
        resolvingMessenger = true
        scope.launch {
            try {
                val links = withContext(Dispatchers.IO) {
                    MessengerHelper.resolveContactLinks(activity, match.phone)
                }
                if (links.hasCallActions(app)) {
                    pendingMessengerAction = Triple(match, app, links)
                } else {
                    val opened = when (app) {
                        MessengerApp.WHATSAPP -> MessengerHelper.openWhatsAppChat(
                            activity,
                            match.phone,
                            links.waChatDataId,
                        )
                        MessengerApp.TELEGRAM -> MessengerHelper.openTelegramChat(
                            activity,
                            match.phone,
                            s.chooseTelegramApp,
                        )
                    }
                    if (!opened) {
                        TtsHelper.toast(s.messengerOpenFailed)
                    }
                }
            } finally {
                resolvingMessenger = false
            }
        }
    }

    fun runTextSearch(q: String) {
        searchQuery = q
        if (q.isBlank()) {
            if (lastResult == null) matches = emptyList()
            return
        }
        matches = ContactMatcher.search(
            queries = listOf(q),
            favorites = favorites,
            contacts = latestContacts,
            scope = settings.searchScope,
            limit = 8,
            callLogs = latestCallLogs,
            includeCallLog = settings.includeCallLog,
        )
    }

    fun startVoiceRecognition() {
        if (listenPhase == ListenPhase.LISTENING) {
            recorder.stop()
            return
        }
        if (listenPhase == ListenPhase.RECOGNIZING) return
        if (!hasMicPerm) {
            TtsHelper.toast(s.micPermissionRequired, long = true)
            onRequestPermissions()
            return
        }
        scope.launch {
            statusBanner = ""
            listenPhase = ListenPhase.LISTENING
            TtsHelper.vibrate(45L)
            TtsHelper.speak(s.listening)
            SoundFeedback.playStartAndWait()

            val recorded = recorder.recordUtterance(
                autoStopOnSilence = settings.autoStopOnSilence,
                silenceHangoverMs = settings.silenceHangoverMs,
                onAmplitude = { lvl -> amplitude = lvl },
            )
            if (!recorded.hadSpeech || recorded.pcm.size < 3_200) {
                listenPhase = ListenPhase.IDLE
                statusBanner = s.noSpeechDetected
                SoundFeedback.playNoSpeech()
                TtsHelper.speak(s.noSpeechDetected)
                return@launch
            }

            listenPhase = ListenPhase.RECOGNIZING
            SoundFeedback.playStop()
            TtsHelper.vibrate(30L)
            val ready = withContext(Dispatchers.IO) { TinyAsrModels.ensureBundledExtracted() }
            if (!ready) {
                listenPhase = ListenPhase.IDLE
                statusBanner = s.modelError
                TtsHelper.speak(s.modelError)
                return@launch
            }

            val result = withContext(Dispatchers.IO) {
                TinyAsrEngine.recognizeUtterance(
                    pcm = recorded.pcm,
                    durationMs = recorded.durationMs,
                    dualModel = settings.dualModelRecognition,
                    preferredLang = settings.language,
                    beam = settings.beamSize,
                )
            }
            lastResult = result
            listenPhase = ListenPhase.IDLE

            if (result.error.isNotBlank()) {
                statusBanner = "${s.modelError}: ${result.error}"
                TtsHelper.speak(s.modelError)
                return@launch
            }

            val queries = result.uniqueTexts()
            if (queries.isEmpty()) {
                matches = emptyList()
                statusBanner = s.noSpeechDetected
                SoundFeedback.playNoSpeech()
                TtsHelper.speak(s.noSpeechDetected)
                return@launch
            }

            val includeCallLog = settings.includeCallLog
            val (readyContacts, readyCallLogs) = activity.ensureDataReadyForSearch(includeCallLog)
            val searchContacts = readyContacts.ifEmpty { latestContacts }
            val searchCallLogs = if (includeCallLog) readyCallLogs.ifEmpty { latestCallLogs } else emptyList()

            val found = ContactMatcher.search(
                queries = queries,
                favorites = favorites,
                contacts = searchContacts,
                scope = settings.searchScope,
                limit = 6,
                callLogs = searchCallLogs,
                includeCallLog = includeCallLog,
            )
            matches = found
            if (found.isEmpty()) {
                statusBanner = s.noMatches
                SoundFeedback.playNotFound()
                TtsHelper.speak(s.noMatches)
            } else {
                statusBanner = ""
                TtsHelper.vibrate(60L)
                SoundFeedback.playFound()
                TtsHelper.speak(s.foundAnnounce(found.first().name, found.size))
            }
        }
    }

    LaunchedEffect(settings.includeCallLog, settings.searchScope, callLogs, contacts) {
        if (searchQuery.isNotBlank()) {
            runTextSearch(searchQuery)
        } else {
            val queries = lastResult?.uniqueTexts().orEmpty()
            if (queries.isNotEmpty()) {
                val updated = ContactMatcher.search(
                    queries = queries,
                    favorites = favorites,
                    contacts = latestContacts,
                    scope = settings.searchScope,
                    limit = 6,
                    callLogs = latestCallLogs,
                    includeCallLog = settings.includeCallLog,
                )
                matches = updated
                statusBanner = if (updated.isEmpty()) s.noMatches else ""
            }
        }
    }

    LaunchedEffect(pendingAutoListen, hasMicPerm, waitingForStartupPerms) {
        if (waitingForStartupPerms) return@LaunchedEffect
        if (pendingAutoListen) {
            onConsumeAutoListen()
            if (hasMicPerm) {
                currentTab = 0
                startVoiceRecognition()
            }
        }
    }

    Scaffold(
        containerColor = AppBg,
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF0B1120)) {
                NavigationBarItem(
                    selected = currentTab == 0,
                    onClick = { currentTab = 0 },
                    icon = { Icon(Icons.Default.Mic, contentDescription = s.tabSearch) },
                    label = { Text(s.tabSearch) },
                )
                NavigationBarItem(
                    selected = currentTab == 1,
                    onClick = { currentTab = 1 },
                    icon = { Icon(Icons.Default.Star, contentDescription = s.tabFavorites) },
                    label = { Text(s.tabFavorites) },
                )
                NavigationBarItem(
                    selected = currentTab == 2,
                    onClick = { currentTab = 2 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = s.tabSettings) },
                    label = { Text(s.tabSettings) },
                )
            }
        },
        floatingActionButton = {
            if (currentTab == 1) {
                FloatingActionButton(
                    onClick = {
                        editingFavorite = null
                        showFavoriteDialog = true
                    },
                    containerColor = TealAccent,
                    contentColor = Color(0xFF042F2E),
                    modifier = Modifier.semantics { contentDescription = s.addFavorite },
                ) {
                    Icon(Icons.Default.Add, contentDescription = s.addFavorite)
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                0 -> SearchTab(
                    s = s,
                    listenPhase = listenPhase,
                    amplitude = amplitude,
                    modelsReady = modelsState.ready,
                    modelsBusy = modelsState.busy,
                    searchQuery = searchQuery,
                    lastResult = lastResult,
                    showTranscripts = settings.showDebugTranscripts,
                    matches = matches,
                    favorites = favorites,
                    contactsCount = contacts.size,
                    statusBanner = statusBanner,
                    hasMicPerm = hasMicPerm,
                    hasContactsPerm = hasContactsPerm,
                    hasCallPerm = hasCallPerm,
                    showMessengerButtons = settings.showMessengerButtons,
                    hasWhatsApp = hasWhatsApp,
                    hasTelegram = hasTelegram,
                    onRequestPermissions = onRequestPermissions,
                    onMicClick = { startVoiceRecognition() },
                    onSearchChange = { runTextSearch(it) },
                    onClearResults = {
                        searchQuery = ""
                        lastResult = null
                        matches = emptyList()
                        statusBanner = ""
                    },
                    onCallMatch = { initiateCall(it) },
                    onMessengerMatch = { m, app -> openMessenger(m, app) },
                    onCallFavorite = { fav ->
                        initiateCall(
                            ContactMatch(
                                id = "fav:${fav.id}",
                                name = fav.name,
                                phone = fav.phone,
                                aliases = fav.aliases,
                                isFavorite = true,
                                score = 100,
                                matchedBy = "name",
                                preferredSim = fav.preferredSim,
                            )
                        )
                    },
                    onMessengerFavorite = { fav, app ->
                        openMessenger(
                            ContactMatch(
                                id = "fav:${fav.id}",
                                name = fav.name,
                                phone = fav.phone,
                                aliases = fav.aliases,
                                isFavorite = true,
                                score = 100,
                                matchedBy = "name",
                                preferredSim = fav.preferredSim,
                            ),
                            app,
                        )
                    },
                )

                1 -> FavoritesTab(
                    s = s,
                    favorites = favorites,
                    hasContactsPerm = hasContactsPerm,
                    showMessengerButtons = settings.showMessengerButtons,
                    hasWhatsApp = hasWhatsApp,
                    hasTelegram = hasTelegram,
                    onAddManual = {
                        editingFavorite = null
                        showFavoriteDialog = true
                    },
                    onImportFromContacts = {
                        if (!hasContactsPerm) {
                            onRequestPermissions()
                        } else {
                            onReloadContacts()
                            showPhonebookPicker = true
                        }
                    },
                    onEdit = { fav ->
                        editingFavorite = fav
                        showFavoriteDialog = true
                    },
                    onDelete = { fav -> PrefsStore.deleteFavorite(fav.id) },
                    onCall = { fav ->
                        initiateCall(
                            ContactMatch(
                                id = "fav:${fav.id}",
                                name = fav.name,
                                phone = fav.phone,
                                aliases = fav.aliases,
                                isFavorite = true,
                                score = 100,
                                matchedBy = "name",
                                preferredSim = fav.preferredSim,
                            )
                        )
                    },
                    onMessenger = { fav, app ->
                        openMessenger(
                            ContactMatch(
                                id = "fav:${fav.id}",
                                name = fav.name,
                                phone = fav.phone,
                                aliases = fav.aliases,
                                isFavorite = true,
                                score = 100,
                                matchedBy = "name",
                                preferredSim = fav.preferredSim,
                            ),
                            app,
                        )
                    },
                )

                2 -> SettingsTab(
                    activity = activity,
                    s = s,
                    modelsStatus = modelsState.statusText,
                    modelsReady = modelsState.ready,
                    modelsBusy = modelsState.busy,
                    modelsError = modelsState.error,
                    contactsCount = contacts.size,
                    hasCallLogPerm = hasCallLogPerm,
                    onDownloadModels = { TinyAsrModels.downloadMissing() },
                    onCheckUpdates = onCheckUpdates,
                    onRequestPermissions = onRequestPermissions,
                    onRequestCallLogPermission = onRequestCallLogPermission,
                    onReloadCallLogs = onReloadCallLogs,
                )
            }
        }
    }

    pendingCallTarget?.let { target ->
        SimPickerDialog(
            s = s,
            target = target,
            sims = sims,
            onDismiss = { pendingCallTarget = null },
            onPickSim = { simChoice -> executeCallWithSim(target, simChoice) },
        )
    }

    pendingMessengerAction?.let { (target, app, links) ->
        MessengerActionDialog(
            s = s,
            match = target,
            app = app,
            links = links,
            onDismiss = { pendingMessengerAction = null },
            onOpenChat = {
                pendingMessengerAction = null
                val opened = when (app) {
                    MessengerApp.WHATSAPP -> MessengerHelper.openWhatsAppChat(
                        activity,
                        target.phone,
                        links.waChatDataId,
                    )
                    MessengerApp.TELEGRAM -> MessengerHelper.openTelegramChat(
                        activity,
                        target.phone,
                        s.chooseTelegramApp,
                    )
                }
                if (!opened) {
                    TtsHelper.toast(s.messengerOpenFailed)
                }
            },
            onAudioCall = { dataId ->
                pendingMessengerAction = null
                val mime = if (app == MessengerApp.WHATSAPP) {
                    MessengerHelper.MIME_WA_AUDIO
                } else {
                    MessengerHelper.MIME_TG_AUDIO
                }
                val chooser = if (app == MessengerApp.TELEGRAM) s.chooseTelegramApp else null
                if (!MessengerHelper.startContactDataAction(activity, dataId, mime, chooser)) {
                    TtsHelper.toast(s.messengerOpenFailed)
                }
            },
            onVideoCall = { dataId ->
                pendingMessengerAction = null
                val mime = if (app == MessengerApp.WHATSAPP) {
                    MessengerHelper.MIME_WA_VIDEO
                } else {
                    MessengerHelper.MIME_TG_VIDEO
                }
                val chooser = if (app == MessengerApp.TELEGRAM) s.chooseTelegramApp else null
                if (!MessengerHelper.startContactDataAction(activity, dataId, mime, chooser)) {
                    TtsHelper.toast(s.messengerOpenFailed)
                }
            },
        )
    }

    if (showFavoriteDialog) {
        FavoriteEditorDialog(
            s = s,
            existing = editingFavorite,
            sims = sims,
            onDismiss = { showFavoriteDialog = false },
            onSave = { name, phone, aliases, sim ->
                PrefsStore.addOrUpdateFavorite(
                    name = name,
                    phone = phone,
                    aliases = aliases,
                    preferredSim = sim,
                    existingId = editingFavorite?.id,
                )
                showFavoriteDialog = false
            },
        )
    }

    if (showPhonebookPicker) {
        PhonebookPickerDialog(
            s = s,
            contacts = contacts,
            onDismiss = { showPhonebookPicker = false },
            onPick = { c ->
                showPhonebookPicker = false
                editingFavorite = FavoriteContact(
                    id = "",
                    name = c.name,
                    phone = c.phone,
                    aliases = "",
                    preferredSim = SimChoice.ASK,
                )
                showFavoriteDialog = true
            },
        )
    }
}

@Composable
private fun SearchTab(
    s: UiStrings,
    listenPhase: ListenPhase,
    amplitude: Float,
    modelsReady: Boolean,
    modelsBusy: Boolean,
    searchQuery: String,
    lastResult: VoiceRecognitionResult?,
    showTranscripts: Boolean,
    matches: List<ContactMatch>,
    favorites: List<FavoriteContact>,
    contactsCount: Int,
    statusBanner: String,
    hasMicPerm: Boolean,
    hasContactsPerm: Boolean,
    hasCallPerm: Boolean,
    showMessengerButtons: Boolean,
    hasWhatsApp: Boolean,
    hasTelegram: Boolean,
    onRequestPermissions: () -> Unit,
    onMicClick: () -> Unit,
    onSearchChange: (String) -> Unit,
    onClearResults: () -> Unit,
    onCallMatch: (ContactMatch) -> Unit,
    onMessengerMatch: (ContactMatch, MessengerApp) -> Unit,
    onCallFavorite: (FavoriteContact) -> Unit,
    onMessengerFavorite: (FavoriteContact, MessengerApp) -> Unit,
) {
    val pulseTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "pulseScale",
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = s.appName,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() },
                )
                Surface(
                    color = if (modelsReady) CardHighlight else CardBg,
                    shape = RoundedCornerShape(50),
                ) {
                    Text(
                        text = s.offlineBadge,
                        color = if (modelsReady) Color(0xFF5EEAD4) else TextMuted,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }

        if (!hasMicPerm || !hasContactsPerm || !hasCallPerm) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF3F2E1A)),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(s.permissionsNeeded, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = onRequestPermissions) {
                            Text(s.grantPermissions)
                        }
                    }
                }
            }
        }

        // Top-of-screen matched contacts (exact requirement from both voice messages!)
        if (matches.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = s.matchesTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF5EEAD4),
                        modifier = Modifier.semantics {
                            heading()
                            liveRegion = LiveRegionMode.Polite
                        },
                    )
                    TextButton(onClick = onClearResults) {
                        Text(s.clear)
                    }
                }
            }
            items(matches, key = { it.id }) { m ->
                MatchCard(
                    s = s,
                    match = m,
                    showMessengerButtons = showMessengerButtons,
                    hasWhatsApp = hasWhatsApp,
                    hasTelegram = hasTelegram,
                    onCall = { onCallMatch(m) },
                    onMessenger = { app -> onMessengerMatch(m, app) },
                )
            }
        }

        if (showTranscripts && lastResult != null && lastResult.uniqueTexts().isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardBg),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (lastResult.tgText.isNotBlank()) {
                            Text(
                                "${s.heardPrefix} (${s.tgLabel}): ${lastResult.tgText}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF5EEAD4),
                            )
                        }
                        if (lastResult.ruText.isNotBlank()) {
                            Text(
                                "${s.heardPrefix} (${s.ruLabel}): ${lastResult.ruText}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF93C5FD),
                            )
                        }
                    }
                }
            }
        }

        if (statusBanner.isNotBlank()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF3B1D24)),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(
                        text = statusBanner,
                        color = Color(0xFFFECACA),
                        modifier = Modifier
                            .padding(14.dp)
                            .semantics { liveRegion = LiveRegionMode.Assertive },
                    )
                }
            }
        }

        // Big accessible microphone button
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val active = listenPhase == ListenPhase.LISTENING
                val busy = listenPhase == ListenPhase.RECOGNIZING
                val micScale = if (active) pulseScale + amplitude * 0.08f else 1f
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(136.dp)
                        .scale(micScale)
                        .clip(CircleShape)
                        .background(if (active) RedListen else TealDeep)
                        .border(
                            width = 4.dp,
                            color = if (active) Color(0xFFFCA5A5) else TealAccent,
                            shape = CircleShape,
                        )
                        .clickable(enabled = !busy, onClick = onMicClick)
                        .semantics {
                            contentDescription = when (listenPhase) {
                                ListenPhase.IDLE -> s.tapToSpeak
                                ListenPhase.LISTENING -> s.listening
                                ListenPhase.RECOGNIZING -> s.recognizing
                            }
                        },
                ) {
                    when {
                        busy -> CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 4.dp,
                            modifier = Modifier.size(48.dp),
                        )
                        active -> Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = s.stop,
                            tint = Color.White,
                            modifier = Modifier.size(62.dp),
                        )
                        else -> Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = s.tapToSpeak,
                            tint = Color.White,
                            modifier = Modifier.size(64.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = when (listenPhase) {
                        ListenPhase.IDLE -> when {
                            modelsBusy -> s.modelPreparing
                            modelsReady -> s.tapToSpeak
                            else -> s.tapToSpeak
                        }
                        ListenPhase.LISTENING -> s.listening
                        ListenPhase.RECOGNIZING -> s.recognizing
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${s.contactsCount(contactsCount)} • ${if (modelsReady) s.modelReady else s.modelPreparing}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }

        // Manual search bar (supports name or last 4 digits)
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text(s.searchPlaceholder) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Default.Clear, contentDescription = s.clear)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Quick favorites below
        if (favorites.isNotEmpty() && matches.isEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = s.favoritesTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() },
                )
            }
            items(favorites.take(10), key = { "qf:${it.id}" }) { fav ->
                FavoriteQuickRow(
                    s = s,
                    fav = fav,
                    showMessengerButtons = showMessengerButtons,
                    hasWhatsApp = hasWhatsApp,
                    hasTelegram = hasTelegram,
                    onCall = { onCallFavorite(fav) },
                    onMessenger = { app -> onMessengerFavorite(fav, app) },
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

private fun formatCallDate(s: UiStrings, millis: Long): String {
    if (millis <= 0L) return ""
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    val now = Calendar.getInstance()
    val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))
    if (cal.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
        cal.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
    ) {
        return "${s.dateToday} $timeStr"
    }
    val yesterday = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    if (cal.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
        cal.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR)
    ) {
        return "${s.dateYesterday} $timeStr"
    }
    return SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(millis))
}

@Composable
private fun MessengerButtonsRow(
    s: UiStrings,
    contactName: String,
    hasWhatsApp: Boolean,
    hasTelegram: Boolean,
    onMessenger: (MessengerApp) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (hasWhatsApp) {
            val waDesc = "${s.whatsapp}, $contactName"
            Button(
                onClick = { onMessenger(MessengerApp.WHATSAPP) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = WhatsAppGreen,
                    contentColor = Color.White,
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clearAndSetSemantics {
                        role = Role.Button
                        contentDescription = waDesc
                    },
            ) {
                Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.whatsapp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (hasTelegram) {
            val tgDesc = "${s.telegram}, $contactName"
            Button(
                onClick = { onMessenger(MessengerApp.TELEGRAM) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = TelegramBlue,
                    contentColor = Color.White,
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clearAndSetSemantics {
                        role = Role.Button
                        contentDescription = tgDesc
                    },
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.telegram, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun MatchCard(
    s: UiStrings,
    match: ContactMatch,
    showMessengerButtons: Boolean,
    hasWhatsApp: Boolean,
    hasTelegram: Boolean,
    onCall: () -> Unit,
    onMessenger: (MessengerApp) -> Unit,
) {
    val reasonLabel = when (match.matchedBy) {
        "digits" -> s.byDigits
        "alias" -> s.byAlias
        else -> s.byName
    }
    val directionLabel = when (match.callDirection) {
        CallDirection.INCOMING -> s.callIncoming
        CallDirection.OUTGOING -> s.callOutgoing
        CallDirection.MISSED -> s.callMissed
        else -> ""
    }
    val dateLabel = if (match.isCallLog) formatCallDate(s, match.callDateMillis) else ""
    val sourceBadge = when {
        match.isFavorite -> s.badgeFavorite
        match.isCallLog -> {
            val details = listOf(directionLabel, dateLabel).filter { it.isNotBlank() }.joinToString(", ")
            if (details.isNotBlank()) "${s.badgeCallLog} ($details)" else s.badgeCallLog
        }
        else -> s.badgeContact
    }
    val sameNameAndPhone = match.name.trim() == match.phone.trim()
    val spokenDesc = buildList {
        add(sourceBadge)
        add(match.name)
        if (!sameNameAndPhone) add(match.phone)
        add("${s.matchedByPrefix} ${s.matchScore(match.score)} $reasonLabel")
        add(s.call)
    }.joinToString(", ")

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (match.isFavorite) CardHighlight else CardBg
        ),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onCall)
                    .clearAndSetSemantics {
                        role = Role.Button
                        contentDescription = spokenDesc
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (match.isFavorite) {
                            Icon(
                                Icons.Default.Star,
                                contentDescription = null,
                                tint = GoldStar,
                                modifier = Modifier.size(18.dp),
                            )
                        } else if (match.isCallLog) {
                            Icon(
                                Icons.Default.History,
                                contentDescription = null,
                                tint = Color(0xFF93C5FD),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Text(
                            text = match.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!sameNameAndPhone) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = match.phone,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color(0xFFCBD5E1),
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "$sourceBadge • ${s.matchedByPrefix}: ${s.matchScore(match.score)} ($reasonLabel)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (match.isCallLog) Color(0xFF93C5FD) else Color(0xFF99F6E4),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Button(
                    onClick = onCall,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = TealAccent, contentColor = Color(0xFF042F2E)),
                    modifier = Modifier.size(56.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                ) {
                    Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(28.dp))
                }
            }
            if (showMessengerButtons && (hasWhatsApp || hasTelegram)) {
                MessengerButtonsRow(
                    s = s,
                    contactName = match.name,
                    hasWhatsApp = hasWhatsApp,
                    hasTelegram = hasTelegram,
                    onMessenger = onMessenger,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun FavoriteQuickRow(
    s: UiStrings,
    fav: FavoriteContact,
    showMessengerButtons: Boolean,
    hasWhatsApp: Boolean,
    hasTelegram: Boolean,
    onCall: () -> Unit,
    onMessenger: (MessengerApp) -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardBg),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onCall)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Star, contentDescription = null, tint = GoldStar, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(fav.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = if (fav.aliases.isNotBlank()) "${fav.phone} • ${fav.aliases}" else fav.phone,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onCall) {
                    Icon(Icons.Default.Call, contentDescription = s.call, tint = TealAccent)
                }
            }
            if (showMessengerButtons && (hasWhatsApp || hasTelegram)) {
                MessengerButtonsRow(
                    s = s,
                    contactName = fav.name,
                    hasWhatsApp = hasWhatsApp,
                    hasTelegram = hasTelegram,
                    onMessenger = onMessenger,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun FavoritesTab(
    s: UiStrings,
    favorites: List<FavoriteContact>,
    hasContactsPerm: Boolean,
    showMessengerButtons: Boolean,
    hasWhatsApp: Boolean,
    hasTelegram: Boolean,
    onAddManual: () -> Unit,
    onImportFromContacts: () -> Unit,
    onEdit: (FavoriteContact) -> Unit,
    onDelete: (FavoriteContact) -> Unit,
    onCall: (FavoriteContact) -> Unit,
    onMessenger: (FavoriteContact, MessengerApp) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Spacer(Modifier.height(6.dp))
            Text(
                s.favoritesTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onAddManual, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(s.addFavorite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(onClick = onImportFromContacts, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(s.importFromContacts, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        if (favorites.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardBg),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (hasContactsPerm) s.favoritesEmpty else "${s.favoritesEmpty}\n\n${s.contactsPermissionRequired}",
                        color = TextMuted,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }
        } else {
            items(favorites, key = { it.id }) { fav ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardBg),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onCall(fav) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(fav.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(fav.phone, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFCBD5E1))
                                if (fav.aliases.isNotBlank()) {
                                    Text(
                                        "${s.byAlias}: ${fav.aliases}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF5EEAD4),
                                    )
                                }
                                if (fav.preferredSim != SimChoice.ASK) {
                                    Text(
                                        if (fav.preferredSim == SimChoice.SIM1) s.sim1 else s.sim2,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GoldStar,
                                    )
                                }
                            }
                            IconButton(onClick = { onEdit(fav) }) {
                                Icon(Icons.Default.Edit, contentDescription = s.editFavorite)
                            }
                            IconButton(onClick = { onDelete(fav) }) {
                                Icon(Icons.Default.Delete, contentDescription = s.delete, tint = Color(0xFFFCA5A5))
                            }
                            IconButton(onClick = { onCall(fav) }) {
                                Icon(Icons.Default.Call, contentDescription = s.call, tint = TealAccent)
                            }
                        }
                        if (showMessengerButtons && (hasWhatsApp || hasTelegram)) {
                            MessengerButtonsRow(
                                s = s,
                                contactName = fav.name,
                                hasWhatsApp = hasWhatsApp,
                                hasTelegram = hasTelegram,
                                onMessenger = { app -> onMessenger(fav, app) },
                                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsTab(
    activity: MainActivity,
    s: UiStrings,
    modelsStatus: String,
    modelsReady: Boolean,
    modelsBusy: Boolean,
    modelsError: String,
    contactsCount: Int,
    hasCallLogPerm: Boolean,
    onDownloadModels: () -> Unit,
    onCheckUpdates: () -> Unit,
    onRequestPermissions: () -> Unit,
    onRequestCallLogPermission: () -> Unit,
    onReloadCallLogs: () -> Unit,
) {
    val settings by PrefsStore.settings.collectAsState()
    val autoCheckUpdates by AppUpdates.autoCheckEnabled.collectAsState()
    val downloadingUpdate by AppUpdates.activeDownloadUi.collectAsState()
    val downloadPercent by AppUpdates.downloadPercentUi.collectAsState()
    val updateStatusText by AppUpdates.uiStatusText.collectAsState()
    val hasPendingUpdate by AppUpdates.hasPendingUpdate.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            s.settingsTitle,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )

        // Language RU / TG
        SectionCard(title = s.languageLabel) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppLang.entries.forEach { lang ->
                    FilterChip(
                        selected = settings.language == lang,
                        onClick = { PrefsStore.updateSettings { it.copy(language = lang) } },
                        label = { Text(lang.label) },
                    )
                }
            }
        }

        // Search scope
        SectionCard(title = s.searchScopeLabel) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    SearchScope.BOTH to s.scopeBoth,
                    SearchScope.FAVORITES to s.scopeFavorites,
                    SearchScope.PHONEBOOK to s.scopePhonebook,
                ).forEach { (scopeOpt, label) ->
                    FilterChip(
                        selected = settings.searchScope == scopeOpt,
                        onClick = { PrefsStore.updateSettings { it.copy(searchScope = scopeOpt) } },
                        label = { Text(label) },
                    )
                }
                HorizontalDivider(color = Color(0xFF334155), modifier = Modifier.padding(vertical = 4.dp))
                SwitchRow(
                    label = s.includeCallLogLabel,
                    subtitle = s.includeCallLogHint,
                    checked = settings.includeCallLog,
                    onChange = { v ->
                        PrefsStore.updateSettings { it.copy(includeCallLog = v) }
                        if (v) {
                            if (hasCallLogPerm) {
                                onReloadCallLogs()
                            } else {
                                onRequestCallLogPermission()
                            }
                        }
                    },
                )
                if (settings.includeCallLog && !hasCallLogPerm) {
                    OutlinedButton(
                        onClick = onRequestCallLogPermission,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(s.callLogPermissionMissing)
                    }
                }
                HorizontalDivider(color = Color(0xFF334155), modifier = Modifier.padding(vertical = 4.dp))
                SwitchRow(
                    label = s.messengerButtonsLabel,
                    subtitle = s.messengerButtonsHint,
                    checked = settings.showMessengerButtons,
                    onChange = { v -> PrefsStore.updateSettings { it.copy(showMessengerButtons = v) } },
                )
                Text(s.contactsCount(contactsCount), style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
        }

        // SIM preference
        SectionCard(title = s.defaultSimLabel) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    SimChoice.ASK to s.askEveryTime,
                    SimChoice.SIM1 to s.sim1,
                    SimChoice.SIM2 to s.sim2,
                ).forEach { (choice, label) ->
                    FilterChip(
                        selected = settings.defaultSim == choice,
                        onClick = { PrefsStore.updateSettings { it.copy(defaultSim = choice) } },
                        label = { Text(label) },
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(s.simRomNote, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }

        // Voice engine
        SectionCard(title = s.voiceSection) {
            SwitchRow(
                label = s.autoListenOnStart,
                checked = settings.autoListenOnStart,
                onChange = { v -> PrefsStore.updateSettings { it.copy(autoListenOnStart = v) } },
            )
            SwitchRow(
                label = s.autoStopOnSilence,
                checked = settings.autoStopOnSilence,
                onChange = { v -> PrefsStore.updateSettings { it.copy(autoStopOnSilence = v) } },
            )
            SwitchRow(
                label = s.dualModelLabel,
                subtitle = s.dualModelHint,
                checked = settings.dualModelRecognition,
                onChange = { v -> PrefsStore.updateSettings { it.copy(dualModelRecognition = v) } },
            )
            SwitchRow(
                label = s.showTranscripts,
                checked = settings.showDebugTranscripts,
                onChange = { v -> PrefsStore.updateSettings { it.copy(showDebugTranscripts = v) } },
            )
            Spacer(Modifier.height(4.dp))
            Text(s.beamLabel, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 3, 4).forEach { b ->
                    FilterChip(
                        selected = settings.beamSize == b,
                        onClick = { PrefsStore.updateSettings { it.copy(beamSize = b) } },
                        label = { Text("$b") },
                    )
                }
            }
        }

        // Accessibility
        SectionCard(title = s.accessibilitySection) {
            SwitchRow(
                label = s.soundEffectsLabel,
                subtitle = s.soundEffectsHint,
                checked = settings.soundEffectsEnabled,
                onChange = { v -> PrefsStore.updateSettings { it.copy(soundEffectsEnabled = v) } },
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = Color(0xFF5EEAD4), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.soundTestTitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedButton(onClick = { SoundFeedback.playStart(force = true) }) {
                    Text(s.soundStart)
                }
                OutlinedButton(onClick = { SoundFeedback.playStop(force = true) }) {
                    Text(s.soundStop)
                }
                OutlinedButton(onClick = { SoundFeedback.playNoSpeech(force = true) }) {
                    Text(s.soundNoSpeech)
                }
                OutlinedButton(onClick = { SoundFeedback.playNotFound(force = true) }) {
                    Text(s.soundNotFound)
                }
                OutlinedButton(onClick = { SoundFeedback.playFound(force = true) }) {
                    Text(s.soundFound)
                }
            }
            Spacer(Modifier.height(6.dp))
            SwitchRow(
                label = s.ttsAnnouncements,
                checked = settings.ttsAnnouncements,
                onChange = { v -> PrefsStore.updateSettings { it.copy(ttsAnnouncements = v) } },
            )
            SwitchRow(
                label = s.vibrationFeedback,
                checked = settings.vibrationEnabled,
                onChange = { v -> PrefsStore.updateSettings { it.copy(vibrationEnabled = v) } },
            )
        }

        // TinyASR offline models
        SectionCard(title = s.offlineModelsSection) {
            Text(
                text = modelsStatus.ifBlank { if (modelsReady) s.modelReady else s.modelPreparing },
                style = MaterialTheme.typography.bodySmall,
                color = if (modelsReady) Color(0xFF99F6E4) else TextMuted,
            )
            if (modelsError.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(modelsError, color = Color(0xFFFCA5A5), style = MaterialTheme.typography.bodySmall)
            }
            if (!modelsReady) {
                Spacer(Modifier.height(8.dp))
                Button(onClick = onDownloadModels, enabled = !modelsBusy) {
                    Text(s.downloadModels)
                }
            }
        }

        // Updates (SmartVoice TJ 1:1 implementation without notifications) & permissions
        SectionCard(title = s.updatesSection) {
            Text(
                s.versionLabel(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
            )
            Spacer(Modifier.height(4.dp))
            SwitchRow(
                label = s.autoCheckUpdates,
                subtitle = s.autoCheckUpdatesHint,
                checked = autoCheckUpdates,
                onChange = { v -> AppUpdates.setAutoCheckEnabled(activity, v) },
            )
            if (downloadingUpdate) {
                Spacer(Modifier.height(8.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardHighlight),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = updateStatusText.ifBlank { s.downloadingInBackground },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { (downloadPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { AppUpdates.reopenProgress(activity) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(s.showDownloadProgress, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(onClick = { AppUpdates.cancelActiveDownload() }) {
                                Text(s.cancel)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = onCheckUpdates, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.SystemUpdate, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(s.checkUpdates)
            }
            Spacer(Modifier.height(8.dp))
            if (hasPendingUpdate) {
                Button(
                    onClick = { AppUpdates.installSaved(activity) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7), contentColor = Color.White),
                ) {
                    Icon(Icons.Default.InstallMobile, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(s.installSavedUpdate)
                }
            } else {
                OutlinedButton(
                    onClick = { AppUpdates.installSaved(activity) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.InstallMobile, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(s.installSavedUpdate)
                }
            }
            Text(
                s.installSavedUpdateHint,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                modifier = Modifier.padding(top = 2.dp),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { PublicUpdateFiles.openFolder(activity) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(s.openUpdatesFolder)
            }
            Text(
                s.openUpdatesFolderHint,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                modifier = Modifier.padding(top = 2.dp),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = onRequestPermissions, modifier = Modifier.fillMaxWidth()) {
                Text(s.grantPermissions)
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardBg),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF5EEAD4),
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    subtitle: String? = null,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onChange,
            )
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun MessengerActionDialog(
    s: UiStrings,
    match: ContactMatch,
    app: MessengerApp,
    links: MessengerContactLinks,
    onDismiss: () -> Unit,
    onOpenChat: () -> Unit,
    onAudioCall: (Long) -> Unit,
    onVideoCall: (Long) -> Unit,
) {
    val appTitle = if (app == MessengerApp.WHATSAPP) s.whatsapp else s.telegram
    val accent = if (app == MessengerApp.WHATSAPP) WhatsAppGreen else TelegramBlue
    val audioDataId = if (app == MessengerApp.WHATSAPP) links.waAudioDataId else links.tgAudioDataId
    val videoDataId = if (app == MessengerApp.WHATSAPP) links.waVideoDataId else links.tgVideoDataId
    val sameNameAndPhone = match.name.trim() == match.phone.trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$appTitle\n${match.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!sameNameAndPhone) {
                    Text(match.phone, color = TextMuted)
                }
                Button(
                    onClick = onOpenChat,
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(
                        if (app == MessengerApp.WHATSAPP) Icons.AutoMirrored.Filled.Chat else Icons.AutoMirrored.Filled.Send,
                        contentDescription = null,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(s.openChat, style = MaterialTheme.typography.titleMedium)
                }
                if (audioDataId != null) {
                    Button(
                        onClick = { onAudioCall(audioDataId) },
                        colors = ButtonDefaults.buttonColors(containerColor = TealDeep, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) {
                        Icon(Icons.Default.Call, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(s.audioCall, style = MaterialTheme.typography.titleMedium)
                    }
                }
                if (videoDataId != null) {
                    Button(
                        onClick = { onVideoCall(videoDataId) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5), contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(s.videoCall, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        },
    )
}

@Composable
private fun SimPickerDialog(
    s: UiStrings,
    target: ContactMatch,
    sims: List<SimSlotInfo>,
    onDismiss: () -> Unit,
    onPickSim: (SimChoice) -> Unit,
) {
    val label1 = sims.getOrNull(0)?.displayName ?: s.sim1
    val label2 = sims.getOrNull(1)?.displayName ?: s.sim2
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${s.chooseSim}\n${target.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(target.phone, color = TextMuted)
                Button(
                    onClick = { onPickSim(SimChoice.SIM1) },
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                ) {
                    Icon(Icons.Default.Call, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(label1, style = MaterialTheme.typography.titleMedium)
                }
                Button(
                    onClick = { onPickSim(SimChoice.SIM2) },
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7), contentColor = Color.White),
                ) {
                    Icon(Icons.Default.Call, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(label2, style = MaterialTheme.typography.titleMedium)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        },
    )
}

@Composable
private fun FavoriteEditorDialog(
    s: UiStrings,
    existing: FavoriteContact?,
    sims: List<SimSlotInfo>,
    onDismiss: () -> Unit,
    onSave: (String, String, String, SimChoice) -> Unit,
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var phone by remember { mutableStateOf(existing?.phone.orEmpty()) }
    var aliases by remember { mutableStateOf(existing?.aliases.orEmpty()) }
    var sim by remember { mutableStateOf(existing?.preferredSim ?: SimChoice.ASK) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing?.id.isNullOrBlank()) s.addFavorite else s.editFavorite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(s.nameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(s.phoneLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = aliases,
                    onValueChange = { aliases = it },
                    label = { Text(s.aliasesLabel) },
                    placeholder = { Text(s.aliasesHint) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(s.preferredSimLabel, style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = sim == SimChoice.ASK,
                        onClick = { sim = SimChoice.ASK },
                        label = { Text("?") },
                    )
                    FilterChip(
                        selected = sim == SimChoice.SIM1,
                        onClick = { sim = SimChoice.SIM1 },
                        label = { Text(sims.getOrNull(0)?.displayName ?: s.sim1) },
                    )
                    FilterChip(
                        selected = sim == SimChoice.SIM2,
                        onClick = { sim = SimChoice.SIM2 },
                        label = { Text(sims.getOrNull(1)?.displayName ?: s.sim2) },
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, phone, aliases, sim) },
                enabled = name.isNotBlank() && phone.isNotBlank(),
            ) {
                Text(s.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        },
    )
}

@Composable
private fun PhonebookPickerDialog(
    s: UiStrings,
    contacts: List<DeviceContact>,
    onDismiss: () -> Unit,
    onPick: (DeviceContact) -> Unit,
) {
    var filter by remember { mutableStateOf("") }
    val filtered = remember(contacts, filter) {
        if (filter.isBlank()) contacts.take(100)
        else contacts.filter {
            it.name.contains(filter, ignoreCase = true) ||
                it.phone.contains(filter, ignoreCase = true)
        }.take(100)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.pickContactTitle) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    placeholder = { Text(s.filterContactsPlaceholder) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(filtered, key = { "${it.id}:${it.phone}" }) { c ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(c) }
                                .padding(vertical = 10.dp),
                        ) {
                            Text(c.name, fontWeight = FontWeight.SemiBold)
                            Text(c.phone, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }
                        HorizontalDivider(color = Color(0xFF334155))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        },
    )
}
