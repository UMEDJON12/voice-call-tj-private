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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VolumeUp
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.umedjon.voicecalltj.audio.SoundFeedback
import com.umedjon.voicecalltj.audio.VoiceRecorder
import com.umedjon.voicecalltj.contacts.ContactMatcher
import com.umedjon.voicecalltj.contacts.ContactsRepository
import com.umedjon.voicecalltj.contacts.SimHelper
import com.umedjon.voicecalltj.data.AppLang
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val AppBg = Color(0xFF0F172A)
private val CardBg = Color(0xFF1E293B)
private val CardHighlight = Color(0xFF134E4A)
private val TealAccent = Color(0xFF14B8A6)
private val TealDeep = Color(0xFF0F766E)
private val RedListen = Color(0xFFEF4444)
private val GoldStar = Color(0xFFFBBF24)
private val TextMuted = Color(0xFF94A3B8)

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
    private val deviceContacts = mutableStateOf<List<DeviceContact>>(emptyList())
    private val simSlots = mutableStateOf<List<SimSlotInfo>>(emptyList())
    private val hasMicPerm = mutableStateOf(false)
    private val hasContactsPerm = mutableStateOf(false)
    private val hasCallPerm = mutableStateOf(false)
    private val pendingAutoListen = mutableStateOf(false)

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshPermissionsAndData()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PrefsStore.init(this)
        TtsHelper.init(this)
        SoundFeedback.init(this)
        refreshPermissionsAndData()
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
                        sims = simSlots.value,
                        hasMicPerm = hasMicPerm.value,
                        hasContactsPerm = hasContactsPerm.value,
                        hasCallPerm = hasCallPerm.value,
                        pendingAutoListen = pendingAutoListen.value,
                        onConsumeAutoListen = { pendingAutoListen.value = false },
                        onRequestPermissions = { requestAllPermissions() },
                        onReloadContacts = { loadDeviceContactsAsync() },
                        onCheckUpdates = { AppUpdates.check(this, manual = true) },
                    )
                }
            }
        }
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
        AppUpdates.resumed(this)
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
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
        simSlots.value = SimHelper.listSims(this)
        if (hasContactsPerm.value) {
            loadDeviceContactsAsync()
        }
    }

    private fun loadDeviceContactsAsync() {
        Thread {
            val loaded = ContactsRepository.loadContacts(this)
            runOnUiThread { deviceContacts.value = loaded }
        }.start()
    }

    private fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun requestAllPermissions() {
        val list = arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE,
        )
        permLauncher.launch(list)
    }
}

@Composable
private fun VoiceCallScreen(
    activity: MainActivity,
    recorder: VoiceRecorder,
    contacts: List<DeviceContact>,
    sims: List<SimSlotInfo>,
    hasMicPerm: Boolean,
    hasContactsPerm: Boolean,
    hasCallPerm: Boolean,
    pendingAutoListen: Boolean,
    onConsumeAutoListen: () -> Unit,
    onRequestPermissions: () -> Unit,
    onReloadContacts: () -> Unit,
    onCheckUpdates: () -> Unit,
) {
    val settings by PrefsStore.settings.collectAsState()
    val favorites by PrefsStore.favorites.collectAsState()
    val modelsState by TinyAsrModels.state.collectAsState()
    val s = remember(settings.language) { stringsFor(settings.language) }
    val scope = rememberCoroutineScope()

    var currentTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var listenPhase by remember { mutableStateOf(ListenPhase.IDLE) }
    var amplitude by remember { mutableFloatStateOf(0f) }
    var lastResult by remember { mutableStateOf<VoiceRecognitionResult?>(null) }
    var matches by remember { mutableStateOf<List<ContactMatch>>(emptyList()) }
    var statusBanner by remember { mutableStateOf("") }
    var pendingCallTarget by remember { mutableStateOf<ContactMatch?>(null) }
    var editingFavorite by remember { mutableStateOf<FavoriteContact?>(null) }
    var showFavoriteDialog by remember { mutableStateOf(false) }
    var showPhonebookPicker by remember { mutableStateOf(false) }

    LaunchedEffect(listenPhase) {
        val busy = listenPhase != ListenPhase.IDLE
        AppUpdates.setSuppressAutoOffer { busy }
    }

    fun initiateCall(match: ContactMatch) {
        val chosen = when {
            match.preferredSim != SimChoice.ASK -> match.preferredSim
            settings.defaultSim != SimChoice.ASK -> settings.defaultSim
            sims.size == 1 -> SimChoice.SIM1
            sims.size >= 2 -> {
                pendingCallTarget = match
                return
            }
            else -> SimChoice.ASK
        }
        val simText = when (chosen) {
            SimChoice.SIM1 -> sims.getOrNull(0)?.displayName ?: s.sim1
            SimChoice.SIM2 -> sims.getOrNull(1)?.displayName ?: s.sim2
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
        val label = when (simChoice) {
            SimChoice.SIM1 -> sims.getOrNull(0)?.displayName ?: s.sim1
            SimChoice.SIM2 -> sims.getOrNull(1)?.displayName ?: s.sim2
            SimChoice.ASK -> ""
        }
        TtsHelper.speak(s.callingAnnounce(match.name, label))
        val direct = SimHelper.placeCall(activity, match.phone, simChoice)
        if (!direct) {
            TtsHelper.toast(s.dialerFallbackNote, long = true)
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
            contacts = contacts,
            scope = settings.searchScope,
            limit = 8,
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

            val found = ContactMatcher.search(
                queries = queries,
                favorites = favorites,
                contacts = contacts,
                scope = settings.searchScope,
                limit = 6,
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

    LaunchedEffect(pendingAutoListen, hasMicPerm) {
        if (pendingAutoListen) {
            onConsumeAutoListen()
            if (hasMicPerm) {
                currentTab = 0
                startVoiceRecognition()
            } else {
                onRequestPermissions()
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
                )

                1 -> FavoritesTab(
                    s = s,
                    favorites = favorites,
                    hasContactsPerm = hasContactsPerm,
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
                )

                2 -> SettingsTab(
                    activity = activity,
                    s = s,
                    modelsStatus = modelsState.statusText,
                    modelsReady = modelsState.ready,
                    modelsBusy = modelsState.busy,
                    modelsError = modelsState.error,
                    contactsCount = contacts.size,
                    onDownloadModels = { TinyAsrModels.downloadMissing() },
                    onCheckUpdates = onCheckUpdates,
                    onRequestPermissions = onRequestPermissions,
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
    onRequestPermissions: () -> Unit,
    onMicClick: () -> Unit,
    onSearchChange: (String) -> Unit,
    onClearResults: () -> Unit,
    onCallMatch: (ContactMatch) -> Unit,
    onCallFavorite: (FavoriteContact) -> Unit,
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
                MatchCard(s = s, match = m, onCall = { onCallMatch(m) })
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
                FavoriteQuickRow(s = s, fav = fav, onCall = { onCallFavorite(fav) })
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun MatchCard(
    s: UiStrings,
    match: ContactMatch,
    onCall: () -> Unit,
) {
    val reasonLabel = when (match.matchedBy) {
        "digits" -> s.byDigits
        "alias" -> s.byAlias
        else -> s.byName
    }
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (match.isFavorite) CardHighlight else CardBg
        ),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCall)
            .semantics {
                contentDescription = "${match.name}, ${match.phone}, ${s.matchScore(match.score)}, ${s.call}"
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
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
                            contentDescription = s.badgeFavorite,
                            tint = GoldStar,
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
                Spacer(Modifier.height(2.dp))
                Text(
                    text = match.phone,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color(0xFFCBD5E1),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${if (match.isFavorite) s.badgeFavorite else s.badgeContact} • ${s.matchedByPrefix}: ${s.matchScore(match.score)} ($reasonLabel)",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF99F6E4),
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
                Icon(Icons.Default.Call, contentDescription = s.call, modifier = Modifier.size(28.dp))
            }
        }
    }
}

@Composable
private fun FavoriteQuickRow(
    s: UiStrings,
    fav: FavoriteContact,
    onCall: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardBg),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCall),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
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
    }
}

@Composable
private fun FavoritesTab(
    s: UiStrings,
    favorites: List<FavoriteContact>,
    hasContactsPerm: Boolean,
    onAddManual: () -> Unit,
    onImportFromContacts: () -> Unit,
    onEdit: (FavoriteContact) -> Unit,
    onDelete: (FavoriteContact) -> Unit,
    onCall: (FavoriteContact) -> Unit,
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
    onDownloadModels: () -> Unit,
    onCheckUpdates: () -> Unit,
    onRequestPermissions: () -> Unit,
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
                Icon(Icons.Default.VolumeUp, contentDescription = null, tint = Color(0xFF5EEAD4), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.soundTestTitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = false,
                    onClick = { SoundFeedback.playStart(force = true) },
                    label = { Text(s.soundStart) },
                )
                FilterChip(
                    selected = false,
                    onClick = { SoundFeedback.playStop(force = true) },
                    label = { Text(s.soundStop) },
                )
                FilterChip(
                    selected = false,
                    onClick = { SoundFeedback.playNoSpeech(force = true) },
                    label = { Text(s.soundNoSpeech) },
                )
                FilterChip(
                    selected = false,
                    onClick = { SoundFeedback.playNotFound(force = true) },
                    label = { Text(s.soundNotFound) },
                )
                FilterChip(
                    selected = false,
                    onClick = { SoundFeedback.playFound(force = true) },
                    label = { Text(s.soundFound) },
                )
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
            .clickable { onChange(!checked) }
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
        Switch(checked = checked, onCheckedChange = onChange)
    }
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
