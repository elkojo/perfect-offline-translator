package app.offlinetranslator.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.offlinetranslator.TranslatorUiState
import app.offlinetranslator.TranslatorViewModel
import app.offlinetranslator.engine.DeviceTier
import app.offlinetranslator.engine.SttModelCatalog
import app.offlinetranslator.engine.EngineMode
import app.offlinetranslator.engine.LanguageCatalog
import app.offlinetranslator.engine.TtsVoiceCatalog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineTranslatorScreen(vm: TranslatorViewModel) {
    val state by vm.ui.collectAsState()
    val s = remember(state.uiLang) { AppStringsCatalog.resolve(state.uiLang) }
    val extras = LocalAppThemeExtras.current
    var activeTab by remember { mutableIntStateOf(0) }
    var langMenuOpen by remember { mutableStateOf(false) }
    var showDonateDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    if (state.showThemeOnboarding) {
        ThemeOnboardingDialog(
            currentTheme = state.themeMode,
            s = s,
            onSelectTheme = { vm.setThemeMode(it) },
            onConfirm = { vm.confirmThemeOnboarding() },
        )
    }

    if (showSettingsDialog) {
        SettingsDialog(
            state = state,
            s = s,
            onSelectTheme = { vm.setThemeMode(it) },
            onToggleNetworkLockdown = vm::setNetworkLockdown,
            onSelectUiLang = vm::setUiLang,
            onOpenDonate = { showDonateDialog = true },
            onDismiss = { showSettingsDialog = false },
        )
    }

    if (showDonateDialog) {
        DonateDialog(s = s, onDismiss = { showDonateDialog = false })
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                "Perfect Offline Translator",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = when {
                                    state.networkLockdown -> s.networkLockActiveBadge
                                    state.engineMode == EngineMode.ON_DEVICE_GGUF -> s.subtitleOffline
                                    else -> s.subtitleLan
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.statusGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    actions = {
                        AssistChip(
                            onClick = { showDonateDialog = true },
                            label = { Text(s.donateBtn, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Bolt,
                                    contentDescription = s.donateBtn,
                                    tint = extras.donateAccent,
                                    modifier = Modifier.size(15.dp),
                                )
                            },
                            border = BorderStroke(1.dp, extras.cardBorder),
                        )
                        Box {
                            IconButton(onClick = { langMenuOpen = true }) {
                                Icon(Icons.Default.Language, contentDescription = "UI Language")
                            }
                            DropdownMenu(expanded = langMenuOpen, onDismissRequest = { langMenuOpen = false }) {
                                AppStringsCatalog.supportedUiLangs.forEach { (code, label) ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (state.uiLang == code) "✓ $label" else label,
                                                fontWeight = if (state.uiLang == code) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        },
                                        onClick = {
                                            langMenuOpen = false
                                            vm.setUiLang(code)
                                        },
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { showSettingsDialog = true }) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = s.settingsTitle,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        actionIconContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )
                HorizontalDivider(color = extras.cardBorder, thickness = 1.dp)
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider(color = extras.cardBorder, thickness = 1.dp)
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    NavigationBarItem(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        icon = { Icon(Icons.Default.Translate, contentDescription = null) },
                        label = { Text(s.navTranslate, maxLines = 1) },
                    )
                    NavigationBarItem(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        icon = { Icon(Icons.Default.Description, contentDescription = null) },
                        label = { Text(s.navDocuments, maxLines = 1) },
                    )
                    NavigationBarItem(
                        selected = activeTab == 2,
                        onClick = { activeTab = 2 },
                        icon = { Icon(Icons.Default.Book, contentDescription = null) },
                        label = { Text(s.navGlossary, maxLines = 1) },
                    )
                    NavigationBarItem(
                        selected = activeTab == 3,
                        onClick = { activeTab = 3 },
                        icon = { Icon(Icons.Default.History, contentDescription = null) },
                        label = { Text(s.navHistory, maxLines = 1) },
                    )
                    NavigationBarItem(
                        selected = activeTab == 4,
                        onClick = { activeTab = 4 },
                        icon = { Icon(Icons.Default.Memory, contentDescription = null) },
                        label = { Text(s.navModels, maxLines = 1) },
                    )
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (activeTab) {
                0 -> TranslateTab(state, s, vm, onOpenModels = { activeTab = 4 })
                1 -> DocumentsTab(state, s, vm, onOpenModels = { activeTab = 4 })
                2 -> GlossaryTab(state, s, vm)
                3 -> HistoryTab(state, s, vm, onOpenTranslate = { activeTab = 0 })
                4 -> ModelsTab(state, s, vm, onOpenDonate = { showDonateDialog = true })
            }
        }
    }

    state.pendingVoicePrompt?.let { prompt ->
        val langInfo = LanguageCatalog.find(prompt.langCode)
        val langDisplay = if (s.code == "sk") langInfo.nameSk else langInfo.nameEn
        AlertDialog(
            onDismissRequest = vm::dismissVoicePrompt,
            title = { Text(s.voicePromptTitle, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    s.voicePromptBody.format(langDisplay, prompt.pack.title, prompt.pack.sizeLabel),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(onClick = vm::confirmDownloadPendingVoice) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${s.voicePromptDownloadBtn} (${prompt.pack.sizeLabel})")
                }
            },
            dismissButton = {
                TextButton(onClick = vm::dismissVoicePrompt) {
                    Text(s.cancelBtn)
                }
            },
        )
    }

    state.pendingSttPrompt?.let { sttPrompt ->
        AlertDialog(
            onDismissRequest = vm::dismissSttPrompt,
            title = { Text(s.sttPromptTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s.sttPromptBody, style = MaterialTheme.typography.bodySmall)
                    SttModelCatalog.models.forEach { pack ->
                        val isRec = pack.id == sttPrompt.recommended.id
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isRec) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { vm.confirmDownloadPendingStt(pack) },
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    pack.engineBadge + " (${pack.sizeLabel})" + if (isRec) " ★" else "",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    if (s.code == "sk") pack.descriptionSk else pack.descriptionEn,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { vm.confirmDownloadPendingStt(sttPrompt.recommended) }) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${sttPrompt.recommended.engineBadge} (${sttPrompt.recommended.sizeLabel})")
                }
            },
            dismissButton = {
                TextButton(onClick = vm::dismissSttPrompt) {
                    Text(s.cancelBtn)
                }
            },
        )
    }
}

@Composable
private fun TranslateTab(
    state: TranslatorUiState,
    s: UiStrings,
    vm: TranslatorViewModel,
    onOpenModels: () -> Unit,
) {
    val context = LocalContext.current
    var showContext by remember { mutableStateOf(false) }
    var pendingMicAction by remember { mutableStateOf<String?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingMicAction
        pendingMicAction = null
        if (granted) {
            when (action) {
                "dictate" -> vm.startDictate()
                "live" -> vm.toggleLiveTranslation()
            }
        } else {
            Toast.makeText(context, s.micPermissionNeeded, Toast.LENGTH_LONG).show()
        }
    }

    fun requestMicThen(action: String) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            when (action) {
                "dictate" -> vm.startDictate()
                "live" -> vm.toggleLiveTranslation()
            }
        } else {
            pendingMicAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.downloadingModelId != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        if (state.isAutoDownload) s.autoPrepTitle else s.downloadingModelTitle,
                        fontWeight = FontWeight.Bold,
                    )
                    state.deviceReport?.let { rep ->
                        Text(
                            rep.summaryFor(s.code),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Text(state.downloadLabel, style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(
                        progress = { state.downloadProgress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            s.llamaBundledHint,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = vm::cancelDownload) { Text(s.pauseBtn) }
                        TextButton(onClick = onOpenModels) { Text(s.modelsBtn) }
                    }
                }
            }
        } else if (state.engineMode == EngineMode.ON_DEVICE_GGUF && state.isLoadingModel) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text(s.loadingModel, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                }
            }
        } else if (state.engineMode == EngineMode.ON_DEVICE_GGUF && state.installedModels.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.modelReadyToDownload, fontWeight = FontWeight.Bold)
                        Text(
                            "${s.recommendedForPhone} (%.1f GB RAM): %s".format(state.deviceRamGb, state.recommendedAutoTitle),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = onOpenModels) { Text(s.modelsBtn) }
                }
            }
        }

        if (state.downloadingSttId != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "🎤 ${state.sttDownloadLabel}",
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = vm::cancelSttDownload) { Text(s.cancelBtn) }
                    }
                    LinearProgressIndicator(
                        progress = { state.sttDownloadProgress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (state.downloadingVoiceId != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "🔊 ${state.voiceDownloadLabel}",
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = vm::cancelVoiceDownload) { Text(s.cancelBtn) }
                    }
                    LinearProgressIndicator(
                        progress = { state.voiceDownloadProgress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        state.errorMessage?.let { err ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(
                    err,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        val extras = LocalAppThemeExtras.current
        Card(
            shape = RoundedCornerShape(extras.cardRadiusDp.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, extras.cardBorder),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                LanguageDropdown(
                    selectedCode = state.sourceLang,
                    includeAuto = true,
                    detectedCode = state.detectedLang,
                    s = s,
                    onSelected = vm::setSourceLang,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = vm::swapLanguages) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = s.swapLanguages)
                }
                LanguageDropdown(
                    selectedCode = state.targetLang,
                    includeAuto = false,
                    detectedCode = null,
                    s = s,
                    onSelected = vm::setTargetLang,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.isLiveTranslating) {
                Button(
                    onClick = vm::stopLiveTranslation,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.stopLiveBtn, fontWeight = FontWeight.Bold)
                }
            } else {
                FilledTonalButton(
                    onClick = { requestMicThen("live") },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${s.liveBtn} (100% Offline)", fontWeight = FontWeight.SemiBold)
                }
            }
            if (state.isDictating) {
                Button(
                    onClick = vm::stopDictate,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(s.stopBtn)
                }
            } else {
                OutlinedButton(
                    onClick = { requestMicThen("dictate") },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(s.dictateBtn)
                }
            }
        }

        if (state.isLiveTranslating || state.liveTurns.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (state.isLiveTranslating)
                        MaterialTheme.colorScheme.primaryContainer
                    else
                        MaterialTheme.colorScheme.surfaceVariant
                ),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(s.liveTitle, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                        if (state.liveTurns.isNotEmpty()) {
                            TextButton(
                                onClick = vm::clearLiveTurns,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            ) {
                                Text(s.clearDesc, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    if (state.isLiveTranslating) {
                        Text(
                            state.liveStatusText.ifBlank { s.liveListening },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (state.liveSpeechDetected) Color(0xFF16A34A) else MaterialTheme.colorScheme.primary,
                        )
                        LinearProgressIndicator(
                            progress = { state.liveMicLevel.coerceIn(0.05f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = if (state.liveSpeechDetected) Color(0xFF16A34A) else MaterialTheme.colorScheme.primary,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = state.liveAutoSpeak,
                            onClick = vm::toggleLiveAutoSpeak,
                            label = { Text("🔊 ${s.liveAutoSpeak}") },
                        )
                        FilterChip(
                            selected = state.liveTwoWay,
                            onClick = vm::toggleLiveTwoWay,
                            label = { Text("⇄ ${s.liveTwoWay}") },
                        )
                    }
                    if (state.liveTurns.isEmpty()) {
                        Text(
                            s.liveEmptyHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        state.liveTurns.take(6).forEach { turn ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            "${turn.sourceLang.uppercase()} → ${turn.targetLang.uppercase()} • ${turn.asrMs + turn.translateMs}ms",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Row {
                                            IconButton(
                                                onClick = { vm.speakText(turn.translatedText, turn.targetLang, "live_${turn.id}") },
                                                modifier = Modifier.size(28.dp),
                                            ) {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.VolumeUp,
                                                    contentDescription = s.speakBtn,
                                                    modifier = Modifier.size(16.dp),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    cm.setPrimaryClip(ClipData.newPlainText("translation", turn.translatedText))
                                                    Toast.makeText(context, s.copiedToast, Toast.LENGTH_SHORT).show()
                                                },
                                                modifier = Modifier.size(28.dp),
                                            ) {
                                                Icon(
                                                    Icons.Default.ContentCopy,
                                                    contentDescription = s.copyDesc,
                                                    modifier = Modifier.size(16.dp),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                    }
                                    Text(turn.sourceText, style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        turn.translatedText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LanguageCatalog.tones.forEach { tone ->
                FilterChip(
                    selected = state.toneId == tone.id,
                    onClick = { vm.setTone(tone.id) },
                    label = { Text(AppStringsCatalog.toneLabel(s, tone.id)) },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = { showContext = !showContext }) {
                Text(
                    if (state.contextNote.isNotBlank()) s.contextActive
                    else if (showContext) s.hideContext
                    else s.addContext
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.preserveCode, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.width(6.dp))
                Switch(checked = state.preserveCode, onCheckedChange = vm::setPreserveCode)
            }
        }

        if (showContext) {
            Card(shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        LanguageCatalog.presets.forEach { p ->
                            AssistChip(
                                onClick = { vm.applyPreset(p.toneId, p.displayNote(s.code)) },
                                label = { Text(p.displayName(s.code)) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = state.contextNote,
                        onValueChange = vm::setContextNote,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(s.contextPlaceholder) },
                        singleLine = false,
                        maxLines = 3,
                    )
                }
            }
        }

        // Responsive Fold / Tablet split pane (>= 680dp side-by-side)
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val wideScreen = maxWidth >= 680.dp
            if (wideScreen) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    SourceEditorCard(state, s, vm, onDictateClick = { requestMicThen("dictate") }, modifier = Modifier.weight(1f), minHeightDp = 240)
                    TargetOutputCard(state, s, vm, context, modifier = Modifier.weight(1f), minHeightDp = 240)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SourceEditorCard(state, s, vm, onDictateClick = { requestMicThen("dictate") }, modifier = Modifier.fillMaxWidth(), minHeightDp = 150)
                    TargetOutputCard(state, s, vm, context, modifier = Modifier.fillMaxWidth(), minHeightDp = 150)
                }
            }
        }

        if (state.isLoadingAlternatives) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(s.analyzingAlternatives, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (state.alternatives.isNotEmpty() || state.nuances.isNotEmpty()) {
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s.alternativesTitle, fontWeight = FontWeight.Bold)
                    state.alternatives.forEach { alt ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth().clickable { vm.adoptAlternative(alt.translation) },
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(alt.style, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text(alt.translation, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    state.nuances.forEach { n ->
                        Text(
                            "• ${n.sourcePhrase}: ${n.explanation}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceEditorCard(
    state: TranslatorUiState,
    s: UiStrings,
    vm: TranslatorViewModel,
    onDictateClick: () -> Unit,
    modifier: Modifier = Modifier,
    minHeightDp: Int = 150,
) {
    val extras = LocalAppThemeExtras.current
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(extras.cardRadiusDp.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, extras.cardBorder),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            OutlinedTextField(
                value = state.sourceText,
                onValueChange = vm::onSourceTextChange,
                modifier = Modifier.fillMaxWidth().height(minHeightDp.dp),
                placeholder = { Text(s.sourcePlaceholder) },
            )
            if (state.isDictating) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { state.liveMicLevel.coerceIn(0.05f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(5.dp),
                    color = if (state.liveSpeechDetected) Color(0xFF16A34A) else MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "${state.sourceText.length} ${s.charsLabel}" +
                        if (state.appliedGlossaryCount > 0) " • ${s.glossaryBadge}: ${state.appliedGlossaryCount}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDictateClick) {
                        Icon(
                            if (state.isDictating) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = if (state.isDictating) s.stopDictateBtn else s.dictateBtn,
                            tint = if (state.isDictating) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (state.sourceText.isNotBlank()) {
                        val speakingSource = state.isSpeaking && state.speakingTag == "source"
                        IconButton(
                            onClick = { vm.speakText(state.sourceText, state.sourceLang, "source") },
                        ) {
                            Icon(
                                if (speakingSource) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (speakingSource) s.stopAudioBtn else s.speakBtn,
                                tint = if (speakingSource) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(onClick = vm::clearEditor) {
                            Icon(Icons.Default.Clear, contentDescription = s.clearDesc)
                        }
                    }
                    if (state.isTranslating) {
                        Button(
                            onClick = vm::cancelTranslation,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(s.stopBtn)
                        }
                    } else {
                        Button(
                            onClick = vm::translate,
                            enabled = state.sourceText.isNotBlank() &&
                                (state.activeModelPath != null || state.installedModels.isNotEmpty() || state.engineMode == EngineMode.PRIVATE_LAN_PC),
                        ) {
                            Text(s.translateBtn)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TargetOutputCard(
    state: TranslatorUiState,
    s: UiStrings,
    vm: TranslatorViewModel,
    context: Context,
    modifier: Modifier = Modifier,
    minHeightDp: Int = 150,
) {
    val extras = LocalAppThemeExtras.current
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(extras.cardRadiusDp.dp),
        colors = CardDefaults.cardColors(containerColor = extras.subtleSurface),
        border = BorderStroke(
            width = if (state.translatedText.isNotBlank()) 1.25.dp else 1.dp,
            color = if (state.translatedText.isNotBlank()) extras.accentBorder.copy(alpha = 0.45f) else extras.cardBorder,
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Box(modifier = Modifier.fillMaxWidth().height(minHeightDp.dp).verticalScroll(rememberScrollState())) {
                Text(
                    text = state.translatedText.ifBlank { s.outputPlaceholder },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (state.translatedText.isBlank())
                        MaterialTheme.colorScheme.onSurfaceVariant
                    else
                        MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(10.dp))
            if (state.translatedText.isNotBlank()) {
                val speakingTarget = state.isSpeaking && state.speakingTag == "target"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalButton(
                        onClick = { vm.speakText(state.translatedText, state.targetLang, "target") },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = if (speakingTarget) {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        } else {
                            ButtonDefaults.filledTonalButtonColors()
                        },
                    ) {
                        Icon(
                            if (speakingTarget) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (speakingTarget) s.stopAudioBtn else s.speakBtn)
                    }
                    FilledTonalButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Perfect Offline Translator", state.translatedText))
                            Toast.makeText(context, s.copiedToast, Toast.LENGTH_SHORT).show()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(s.copyBtnLabel)
                    }
                    Spacer(Modifier.weight(1f))
                    if (state.lastHistoryId != null) {
                        IconButton(onClick = vm::toggleCurrentFavorite, modifier = Modifier.size(36.dp)) {
                            Icon(
                                if (state.lastIsFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = s.favoriteDesc,
                                tint = if (state.lastIsFavorite) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (state.engineMode == EngineMode.ON_DEVICE_GGUF) {
                        IconButton(
                            onClick = vm::analyzeAlternatives,
                            enabled = !state.isLoadingAlternatives,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = s.alternativesDesc)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            Text(
                state.statusLine.ifBlank { s.readyOffline },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun LanguageDropdown(
    selectedCode: String,
    includeAuto: Boolean,
    detectedCode: String?,
    s: UiStrings,
    onSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val label = if (selectedCode == "auto") {
        val detName = detectedCode?.let { LanguageCatalog.displayName(LanguageCatalog.find(it), s.code) }
        if (detName != null) "${s.autoPrefix} ($detName)" else s.autoDetect
    } else {
        LanguageCatalog.displayName(LanguageCatalog.find(selectedCode), s.code)
    }

    Box(modifier = modifier) {
        TextButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (includeAuto) {
                DropdownMenuItem(
                    text = { Text(s.autoDetect) },
                    onClick = {
                        expanded = false
                        onSelected("auto")
                    },
                )
            }
            LanguageCatalog.languages.forEach { lang ->
                val disp = LanguageCatalog.displayName(lang, s.code)
                DropdownMenuItem(
                    text = { Text("$disp (${lang.code})") },
                    onClick = {
                        expanded = false
                        onSelected(lang.code)
                    },
                )
            }
        }
    }
}

@Composable
private fun DocumentsTab(
    state: TranslatorUiState,
    s: UiStrings,
    vm: TranslatorViewModel,
    onOpenModels: () -> Unit,
) {
    val context = LocalContext.current

    val openDocPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.pickDocument(uri)
    }

    val saveDocPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri != null) {
            vm.saveTranslatedDocumentTo(uri) { _, msg ->
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(s.docTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            s.docSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        val extras = LocalAppThemeExtras.current
        Card(
            shape = RoundedCornerShape(extras.cardRadiusDp.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, extras.cardBorder),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                LanguageDropdown(
                    selectedCode = state.sourceLang,
                    includeAuto = true,
                    detectedCode = null,
                    s = s,
                    onSelected = vm::setSourceLang,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = vm::swapLanguages) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = s.swapLanguages)
                }
                LanguageDropdown(
                    selectedCode = state.targetLang,
                    includeAuto = false,
                    detectedCode = null,
                    s = s,
                    onSelected = vm::setTargetLang,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (state.engineMode == EngineMode.ON_DEVICE_GGUF && state.installedModels.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        if (state.downloadingModelId != null)
                            "${s.docDownloadingWait} (${(state.downloadProgress * 100).toInt()}%)..."
                        else
                            s.docNeedModel,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onOpenModels) { Text(s.modelsBtn) }
                }
            }
        }

        state.docError?.let { err ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(
                    err,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        Card(
            shape = RoundedCornerShape(extras.cardRadiusDp.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, extras.cardBorder),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    Icons.Default.Description,
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    if (state.selectedDocName.isNotBlank()) state.selectedDocName else s.docPickPrompt,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    s.ocrBadgeNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.statusGreen,
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        enabled = !state.isTranslatingDoc && !state.isExtractingReaderDoc,
                        onClick = {
                            openDocPicker.launch(
                                arrayOf(
                                    "application/epub+zip",
                                    "application/pdf",
                                    "image/*",
                                    "application/vnd.oasis.opendocument.text",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                    "text/plain",
                                    "text/markdown",
                                    "*/*",
                                )
                            )
                        },
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(s.docUploadBtn)
                    }

                    if (state.selectedDocUri != null || state.isTranslatingDoc) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (state.selectedDocUri != null) {
                                FilledTonalButton(
                                    onClick = vm::startReadDocumentAloud,
                                    enabled = !state.isExtractingReaderDoc,
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(s.docReadAloudBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }

                            if (state.isTranslatingDoc) {
                                Button(
                                    onClick = vm::cancelDocumentTranslation,
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                ) {
                                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(s.stopBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            } else if (state.selectedDocUri != null) {
                                Button(
                                    onClick = vm::startDocumentTranslation,
                                    enabled = state.activeModelPath != null || state.installedModels.isNotEmpty() || state.engineMode == EngineMode.PRIVATE_LAN_PC,
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                ) {
                                    Text(s.docTranslateBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.isExtractingReaderDoc || state.readerSections.isNotEmpty() || state.readerError != null) {
            DocumentAudioReaderCard(state = state, s = s, vm = vm)
        }

        if (state.isTranslatingDoc || state.docProgressLabel.isNotBlank()) {
            Card(shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(state.docProgressLabel, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(progress = { state.docProgress }, modifier = Modifier.fillMaxWidth())
                }
            }
        }

        state.docResult?.let { res ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(s.docDoneTitle, fontWeight = FontWeight.Bold)
                            Text(
                                "${res.outputFilename} • ${res.unitsTranslated} ${s.docUnits} (${res.sourceLang.uppercase()} → ${res.targetLang.uppercase()})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilledTonalButton(
                                onClick = vm::startReadTranslatedDocument,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(s.speakBtn)
                            }
                            OutlinedButton(
                                onClick = {
                                    val fullText = try {
                                        if (res.outputFilename.endsWith(".txt", true) || res.outputFilename.endsWith(".md", true)) {
                                            res.outputFile.readText(Charsets.UTF_8)
                                        } else {
                                            res.previewText
                                        }
                                    } catch (_: Throwable) {
                                        res.previewText
                                    }
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Translated document", fullText))
                                    Toast.makeText(context, s.copiedToast, Toast.LENGTH_SHORT).show()
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(s.copyBtnLabel)
                            }
                            Button(
                                onClick = { saveDocPicker.launch(res.outputFilename) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(s.docSaveBtn)
                            }
                        }
                    }
                    if (res.previewTruncated) {
                        Text(
                            if (s.code == "sk") {
                                "Zobrazených prvých %,d z %,d znakov — kompletný dokument uložte cez tlačidlo Uložiť.".format(res.previewText.length, res.totalChars)
                            } else {
                                "Showing first %,d of %,d characters — tap Save for the complete document.".format(res.previewText.length, res.totalChars)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        SelectionContainer {
                            Text(
                                res.previewText.ifBlank { "—" },
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DocumentAudioReaderCard(
    state: TranslatorUiState,
    s: UiStrings,
    vm: TranslatorViewModel,
) {
    val context = LocalContext.current
    val extras = LocalAppThemeExtras.current
    val listState = rememberLazyListState()
    var voiceMenuOpen by remember { mutableStateOf(false) }

    val saveWavPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/wav")) { uri ->
        if (uri != null) {
            vm.exportReaderWavTo(uri) { _, msg ->
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    LaunchedEffect(state.readerIndex, state.readerSections.size) {
        if (state.readerSections.isNotEmpty() && state.readerIndex in state.readerSections.indices) {
            listState.animateScrollToItem(state.readerIndex)
        }
    }

    Card(
        shape = RoundedCornerShape(extras.cardRadiusDp.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (state.readerIsPlaying) 1.5.dp else 1.dp,
            color = if (state.readerIsPlaying) MaterialTheme.colorScheme.primary else extras.cardBorder,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column {
                        Text(
                            s.docReaderTitle,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall,
                        )
                        val subtitleParts = buildList {
                            if (state.readerDocName.isNotBlank()) add(state.readerDocName)
                            if (state.readerEngineLabel.isNotBlank()) add(state.readerEngineLabel)
                        }
                        if (subtitleParts.isNotEmpty()) {
                            Text(
                                subtitleParts.joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                IconButton(onClick = vm::closeDocumentReader) {
                    Icon(Icons.Default.Close, contentDescription = s.closeBtn)
                }
            }

            if (state.isExtractingReaderDoc) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                if (state.readerExtractLabel.isNotBlank()) {
                    Text(
                        state.readerExtractLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            state.readerError?.let { err ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        err,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            if (state.readerSections.isNotEmpty()) {
                // Voice language selector + explicit Installed Voice picker + Speed chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "${s.docReaderVoiceLabel}:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LanguageDropdown(
                        selectedCode = state.readerLang,
                        includeAuto = false,
                        detectedCode = null,
                        s = s,
                        onSelected = vm::setReaderLang,
                        modifier = Modifier.weight(1f),
                    )
                }

                // Explicit Installed Neural Voice Picker (lets user pick Lili, Coqui SK, Jirka ♂, Artur ♂, Kokoro directly!)
                val installedVoicePacks = remember(state.installedVoiceIds) {
                    TtsVoiceCatalog.voices.filter { it.id in state.installedVoiceIds }
                }
                if (installedVoicePacks.isNotEmpty()) {
                    val activePackTitle = state.readerVoiceId
                        ?.let { id -> installedVoicePacks.firstOrNull { it.id == id }?.title }
                        ?: s.docReaderAutoVoice
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "${s.docReaderInstalledVoiceLabel}:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedButton(
                                onClick = { voiceMenuOpen = true },
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    activePackTitle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                            DropdownMenu(
                                expanded = voiceMenuOpen,
                                onDismissRequest = { voiceMenuOpen = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(s.docReaderAutoVoice) },
                                    onClick = {
                                        voiceMenuOpen = false
                                        vm.setReaderVoiceId(null)
                                    },
                                )
                                installedVoicePacks.forEach { pack ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (pack.id == state.readerVoiceId) "✓ ${pack.title}" else pack.title,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        onClick = {
                                            voiceMenuOpen = false
                                            vm.setReaderVoiceId(pack.id)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "${s.docReaderSpeedLabel}:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    listOf(
                        0.8f to "0.8×",
                        1.0f to "1.0×",
                        1.25f to "1.25×",
                        1.5f to "1.5×",
                        1.75f to "1.75×",
                        2.0f to "2.0×",
                    ).forEach { (spd, label) ->
                        FilterChip(
                            selected = kotlin.math.abs(state.readerSpeed - spd) < 0.05f,
                            onClick = { vm.setReaderSpeed(spd) },
                            label = { Text(label) },
                        )
                    }
                }

                // Progress bar + section counter
                val total = state.readerSections.size
                val currentDisplay = (state.readerIndex + 1).coerceIn(1, total)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            s.docReaderParagraphsHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "$currentDisplay / $total",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (currentDisplay.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Transport controls: Prev / Play-Pause / Next / Stop
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = vm::readerPrev,
                        enabled = state.readerIndex > 0,
                    ) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Previous")
                    }
                    Spacer(Modifier.width(4.dp))
                    Button(
                        onClick = vm::toggleReaderPlayPause,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            if (state.readerIsPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.readerIsPlaying) s.docReaderPauseBtn else s.docReaderPlayBtn)
                    }
                    Spacer(Modifier.width(4.dp))
                    IconButton(
                        onClick = vm::readerNext,
                        enabled = state.readerIndex < state.readerSections.lastIndex,
                    ) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Next")
                    }
                    IconButton(
                        onClick = vm::stopReaderPlayback,
                        enabled = state.readerIsPlaying,
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = s.stopAudioBtn)
                    }
                }

                // Offline .wav Audiobook Export Row
                if (state.isExportingReaderWav) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                state.readerExportLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = vm::cancelReaderWavExport) {
                                Text(s.cancelBtn)
                            }
                        }
                        LinearProgressIndicator(
                            progress = { state.readerExportProgress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = { saveWavPicker.launch(vm.defaultReaderWavFilename()) },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(s.docReaderSaveWavBtn)
                    }
                }

                // Scrollable paragraph list (click any paragraph to jump)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth().height(220.dp),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(state.readerSections) { idx, paragraph ->
                            val isActive = idx == state.readerIndex
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = if (isActive) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                } else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { vm.readerJumpTo(idx) },
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        "${idx + 1}.",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isActive) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                    Text(
                                        paragraph,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isActive) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlossaryTab(state: TranslatorUiState, s: UiStrings, vm: TranslatorViewModel) {
    var srcTerm by remember { mutableStateOf("") }
    var tgtTerm by remember { mutableStateOf("") }

    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(s.glossaryTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            s.glossarySubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = srcTerm,
                onValueChange = { srcTerm = it },
                label = { Text(s.sourceTermLabel) },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            OutlinedTextField(
                value = tgtTerm,
                onValueChange = { tgtTerm = it },
                label = { Text(s.targetTermLabel) },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            Button(
                onClick = {
                    if (srcTerm.isNotBlank() && tgtTerm.isNotBlank()) {
                        vm.addGlossary("*", "*", srcTerm, tgtTerm)
                        srcTerm = ""
                        tgtTerm = ""
                    }
                },
                contentPadding = PaddingValues(12.dp),
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.glossary, key = { it.id }) { item ->
                Card(shape = RoundedCornerShape(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = item.enabled, onCheckedChange = { vm.toggleGlossary(item.id, it) })
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${item.sourceTerm} → ${item.targetTerm}", fontWeight = FontWeight.SemiBold)
                            Text("${item.sourceLang} → ${item.targetLang}", style = MaterialTheme.typography.labelSmall)
                        }
                        IconButton(onClick = { vm.deleteGlossary(item.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = null)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryTab(
    state: TranslatorUiState,
    s: UiStrings,
    vm: TranslatorViewModel,
    onOpenTranslate: () -> Unit,
) {
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = state.historyQuery,
                onValueChange = { vm.setHistoryFilter(it, state.historyFavoritesOnly) },
                placeholder = { Text(s.historySearch) },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            FilterChip(
                selected = state.historyFavoritesOnly,
                onClick = { vm.setHistoryFilter(state.historyQuery, !state.historyFavoritesOnly) },
                label = { Text("★") },
            )
        }

        var showClearHistoryDialog by remember { mutableStateOf(false) }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = {
                    vm.clearTranslationMemory { msg ->
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
                },
            ) {
                Text(s.clearCacheBtn)
            }
            if (state.history.isNotEmpty()) {
                TextButton(
                    onClick = { showClearHistoryDialog = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(s.clearHistoryBtn)
                }
            }
        }

        if (showClearHistoryDialog) {
            AlertDialog(
                onDismissRequest = { showClearHistoryDialog = false },
                title = { Text(s.clearHistoryDialogTitle) },
                text = { Text(s.clearHistoryDialogBody) },
                confirmButton = {
                    Button(
                        onClick = {
                            showClearHistoryDialog = false
                            vm.clearAllHistory(keepFavorites = true) { msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        },
                    ) {
                        Text(s.clearHistoryKeepFavBtn)
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = { showClearHistoryDialog = false }) {
                            Text(s.cancelBtn)
                        }
                        TextButton(
                            onClick = {
                                showClearHistoryDialog = false
                                vm.clearAllHistory(keepFavorites = false) { msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                }
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        ) {
                            Text(s.clearHistoryAllBtn)
                        }
                    }
                },
            )
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.history, key = { it.id }) { item ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().clickable {
                        vm.restoreFromHistory(item)
                        onOpenTranslate()
                    },
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${item.sourceLang.uppercase()} → ${item.targetLang.uppercase()} • ${AppStringsCatalog.toneLabel(s, item.tone)} • ${item.createdAt}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row {
                                val histTag = "hist_${item.id}"
                                val speakingHist = state.isSpeaking && state.speakingTag == histTag
                                IconButton(
                                    onClick = { vm.speakText(item.translatedText, item.targetLang, histTag) },
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Icon(
                                        if (speakingHist) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = s.speakBtn,
                                        tint = if (speakingHist) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Perfect Offline Translator", item.translatedText))
                                        Toast.makeText(context, s.copiedToast, Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Icon(
                                        Icons.Default.ContentCopy,
                                        contentDescription = s.copyDesc,
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                                IconButton(onClick = { vm.toggleHistoryFavorite(item.id) }, modifier = Modifier.size(30.dp)) {
                                    Icon(
                                        if (item.favorite) Icons.Default.Star else Icons.Default.StarBorder,
                                        contentDescription = null,
                                        tint = if (item.favorite) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { vm.deleteHistoryItem(item.id) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = null)
                                }
                            }
                        }
                        Text(item.sourceText, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            item.translatedText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelsTab(
    state: TranslatorUiState,
    s: UiStrings,
    vm: TranslatorViewModel,
    onOpenDonate: () -> Unit,
) {
    val context = LocalContext.current
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importLocalGguf(uri)
    }
    var lanUrl by remember(state.lanServerUrl) { mutableStateOf(state.lanServerUrl) }
    var lanModel by remember(state.lanModelName) { mutableStateOf(state.lanModelName) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(s.engineModeTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = state.engineMode == EngineMode.ON_DEVICE_GGUF,
                onClick = { vm.setEngineMode(EngineMode.ON_DEVICE_GGUF) },
                label = { Text(s.modeOnDevice) },
            )
            FilterChip(
                selected = state.engineMode == EngineMode.PRIVATE_LAN_PC,
                onClick = { vm.setEngineMode(EngineMode.PRIVATE_LAN_PC) },
                label = { Text(s.modeLanPc) },
            )
        }

        if (state.engineMode == EngineMode.PRIVATE_LAN_PC) {
            Card(shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s.lanCardTitle, fontWeight = FontWeight.Bold)
                    Text(
                        s.lanCardDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = lanUrl,
                        onValueChange = { lanUrl = it },
                        label = { Text(s.lanUrlLabel) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = lanModel,
                        onValueChange = { lanModel = it },
                        label = { Text(s.lanModelLabel) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    Button(onClick = { vm.updateLanSettings(lanUrl, lanModel) }) {
                        Text(s.saveLanBtn)
                    }
                }
            }
        }

        if (state.downloadingModelId != null) {
            Card(shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(state.downloadLabel, fontWeight = FontWeight.SemiBold)
                    LinearProgressIndicator(progress = { state.downloadProgress }, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = vm::cancelDownload) { Text(s.pauseBtn) }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(s.installedModelsTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = { filePicker.launch(arrayOf("*/*")) }) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.importGgufBtn)
            }
        }

        if (state.installedModels.isEmpty()) {
            Text(
                s.noInstalledModels,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val hasMultipleModels = state.installedModels.size > 1
            state.installedModels.forEach { file ->
                val isActive = state.activeModelPath == file.path
                val isSoleAuto = !hasMultipleModels
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isActive || isSoleAuto) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                    ),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(file.name, fontWeight = FontWeight.Bold)
                            Text("${file.sizeLabel} • ${file.profile}", style = MaterialTheme.typography.labelSmall)
                        }
                        when {
                            isActive -> {
                                Text(s.activeLabel, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                            isSoleAuto -> {
                                // Single downloaded model is ALWAYS auto-loaded (no manual Load button needed)
                                if (state.isLoadingModel) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Text(s.autoLoadingLabel, style = MaterialTheme.typography.labelSmall)
                                    }
                                } else {
                                    Text(s.activeLabel, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                }
                            }
                            else -> {
                                // Multiple models installed -> show 'Switch' to explicitly switch model
                                Button(onClick = { vm.switchToModel(file) }, enabled = !state.isLoadingModel) {
                                    Text(s.switchBtn)
                                }
                            }
                        }
                        IconButton(onClick = { vm.deleteInstalledModel(file) }) {
                            Icon(Icons.Default.Delete, contentDescription = null)
                        }
                    }
                }
            }
        }

        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(s.deviceEvalTitle, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                state.deviceReport?.let { rep ->
                    Text(rep.summaryFor(s.code), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    Text(rep.reasonFor(s.code), style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    s.llamaEngineNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }

        Text(s.recommendedModelsTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        val installedNames = state.installedModels.map { it.name }.toSet()
        val autoId = state.deviceReport?.recommendedModel?.id
        val visibleSpecs = LanguageCatalog.recommendedModelsForDevice(
            state.deviceReport?.socName.orEmpty(),
            android.os.Build.MODEL.orEmpty(),
        )
        visibleSpecs.forEach { spec ->
            val alreadyInstalled = spec.filename in installedNames
            val isRecommendedForThisPhone = spec.id == autoId
            val formatBadge = when {
                spec.profile == "litert_translategemma" -> "🏆 LiteRT GPU • Dedicated TranslateGemma"
                spec.profile == "litert_hymt3" -> "🏆 LiteRT GPU • Dedicated MT (int8)"
                spec.profile == "litert_npu" -> "🚀 LiteRT Tensor NPU (Draft Speed)"
                spec.isLiteRt -> "⚡ LiteRT GPU"
                else -> when (spec.tier) {
                    DeviceTier.FLAGSHIP -> s.tierFlagship
                    DeviceTier.BALANCED -> s.tierBalanced
                    DeviceTier.LITE -> s.tierLite
                }
            }
            val desc = when {
                s.code == "sk" -> spec.descriptionSk
                spec.descriptionEn.isNotBlank() -> spec.descriptionEn
                spec.id == "translategemma-4b-q6" -> s.tierFlagshipDesc
                spec.id == "translategemma-4b-i1" -> s.tierBalancedDesc
                else -> s.qwen4bDesc
            }
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isRecommendedForThisPhone)
                        MaterialTheme.colorScheme.secondaryContainer
                    else
                        MaterialTheme.colorScheme.surface
                ),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(spec.title, fontWeight = FontWeight.Bold)
                            Text(
                                formatBadge + if (isRecommendedForThisPhone) "  ${s.recommendedForThisPhone}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Text(spec.sizeLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    Text(spec.ramHint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(
                        onClick = { vm.downloadRecommendedModel(spec) },
                        enabled = !alreadyInstalled && state.downloadingModelId == null,
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (alreadyInstalled) s.downloadedBtn else "${s.downloadBtn} (${spec.sizeLabel})")
                    }
                }
            }
        }

        // ---- Offline Speech Recognition (ASR • Sherpa-ONNX Parakeet-TDT & Whisper) ----
        Text(s.sttModelsTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            s.sttModelsSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (state.downloadingSttId != null) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(state.sttDownloadLabel, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(progress = { state.sttDownloadProgress }, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = vm::cancelSttDownload) { Text(s.cancelBtn) }
                }
            }
        }

        val activeSttPack = SttModelCatalog.pickInstalled(state.installedSttIds, state.preferredSttModelId, state.sourceLang)
        SttModelCatalog.models.forEach { pack ->
            val isInstalled = pack.id in state.installedSttIds
            val isActive = isInstalled && activeSttPack?.id == pack.id
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = when {
                        isActive -> MaterialTheme.colorScheme.primaryContainer
                        isInstalled -> MaterialTheme.colorScheme.surfaceVariant
                        pack.featured -> MaterialTheme.colorScheme.secondaryContainer
                        else -> MaterialTheme.colorScheme.surface
                    }
                ),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(pack.title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${pack.engineBadge} • ${pack.sizeLabel}" +
                                    when {
                                        isActive -> " • ${s.activeLabel}"
                                        isInstalled -> " • ${s.ttsInstalledBadge}"
                                        else -> ""
                                    },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (isInstalled) {
                            if (!isActive && state.installedSttIds.size > 1) {
                                OutlinedButton(
                                    onClick = { vm.selectPreferredSttModel(pack.id) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(s.switchBtn, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            IconButton(onClick = { vm.deleteSttModel(pack.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = null)
                            }
                        } else {
                            Button(
                                onClick = { vm.downloadSttModel(pack) },
                                enabled = state.downloadingSttId == null,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(pack.sizeLabel)
                            }
                        }
                    }
                    Text(
                        if (s.code == "sk") pack.descriptionSk else pack.descriptionEn,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // ---- Offline Neural Voices (TTS • Sherpa-ONNX Kokoro + Piper + Coqui/MMS) ----
        var voiceQuery by remember { mutableStateOf("") }
        Text(s.ttsVoicesTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            s.ttsVoicesSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (state.downloadingSttId != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "🎤 ${state.sttDownloadLabel}",
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = vm::cancelSttDownload) { Text(s.cancelBtn) }
                    }
                    LinearProgressIndicator(
                        progress = { state.sttDownloadProgress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (state.downloadingVoiceId != null) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(state.voiceDownloadLabel, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(progress = { state.voiceDownloadProgress }, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = vm::cancelVoiceDownload) { Text(s.stopBtn) }
                }
            }
        }

        OutlinedTextField(
            value = voiceQuery,
            onValueChange = { voiceQuery = it },
            placeholder = { Text(s.ttsSearchPlaceholder) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        val activeLangSet = buildSet {
            add(state.targetLang)
            if (state.sourceLang != "auto") add(state.sourceLang)
            state.detectedLang?.let { add(it) }
            add(s.code)
        }
        val installedVoicePacks = remember(state.installedVoiceIds) {
            TtsVoiceCatalog.voices.filter { it.id in state.installedVoiceIds }
        }
        val filteredVoices = remember(voiceQuery, state.installedVoiceIds, state.targetLang, state.sourceLang, s.code) {
            val q = voiceQuery.trim().lowercase()
            val all = TtsVoiceCatalog.voices.filter { v ->
                q.isEmpty() ||
                    v.title.lowercase().contains(q) ||
                    v.engineBadge.lowercase().contains(q) ||
                    v.languages.any { it.lowercase().contains(q) }
            }
            all.sortedWith(
                compareByDescending<app.offlinetranslator.engine.TtsVoicePack> { it.id in state.installedVoiceIds }
                    .thenByDescending { it.id == "kokoro-multi-v1" }
                    .thenByDescending { it.languages.any { l -> l in activeLangSet } }
                    .thenByDescending { it.featured }
            )
        }
        val shownVoices = if (voiceQuery.isBlank()) filteredVoices.take(8) else filteredVoices
        shownVoices.forEach { pack ->
            val isInstalled = pack.id in state.installedVoiceIds
            val isForActive = pack.languages.any { it in activeLangSet }
            val overlappingLangs = if (isInstalled) {
                pack.languages.filter { lang ->
                    installedVoicePacks.any { other -> other.id != pack.id && lang in other.languages }
                }
            } else emptyList()
            val hasOverlap = overlappingLangs.isNotEmpty()
            val isSelectedForAllOverlaps = hasOverlap && overlappingLangs.all { lang ->
                TtsVoiceCatalog.pickInstalledForLanguage(lang, state.installedVoiceIds, state.preferredTtsVoices)?.id == pack.id
            }
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = when {
                        isInstalled && (!hasOverlap || isSelectedForAllOverlaps) -> MaterialTheme.colorScheme.primaryContainer
                        isInstalled -> MaterialTheme.colorScheme.surfaceVariant
                        pack.id == "kokoro-multi-v1" || isForActive -> MaterialTheme.colorScheme.secondaryContainer
                        else -> MaterialTheme.colorScheme.surface
                    }
                ),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(pack.title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${pack.engineBadge} • ${pack.sizeLabel}" +
                                when {
                                    isInstalled && (!hasOverlap || isSelectedForAllOverlaps) -> " • ${s.activeLabel}"
                                    isInstalled -> " • ${s.ttsInstalledBadge}"
                                    isForActive -> " • ${s.ttsSuggestedBadge}"
                                    else -> ""
                                },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (isInstalled) {
                        if (hasOverlap && !isSelectedForAllOverlaps) {
                            OutlinedButton(
                                onClick = { vm.selectPreferredTtsVoice(pack) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(s.switchBtn, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        IconButton(onClick = { vm.deleteVoicePack(pack.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = null)
                        }
                    } else {
                        Button(
                            onClick = { vm.downloadVoicePack(pack) },
                            enabled = state.downloadingVoiceId == null,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(pack.sizeLabel)
                        }
                    }
                }
            }
        }

        // Website, Open-Source & Donate Card
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Perfect Offline Translator v1.4.0", fontWeight = FontWeight.Bold)
                Text(
                    ProjectLinks.WEBSITE_URL,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { openExternalUrl(context, ProjectLinks.WEBSITE_URL) },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(onClick = onOpenDonate) {
                        Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(s.donateBtn)
                    }
                    OutlinedButton(onClick = { openExternalUrl(context, ProjectLinks.WEBSITE_URL) }) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Web")
                    }
                    OutlinedButton(onClick = { openExternalUrl(context, ProjectLinks.GITHUB_URL) }) {
                        Text("GitHub")
                    }
                }
            }
        }
    }
}
