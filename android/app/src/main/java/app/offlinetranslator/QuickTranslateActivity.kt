package app.offlinetranslator

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import app.offlinetranslator.engine.AppRuntime
import app.offlinetranslator.engine.LanguageCatalog
import app.offlinetranslator.engine.LanguageDetector
import app.offlinetranslator.engine.PromptBuilder
import app.offlinetranslator.engine.PromptRequest
import app.offlinetranslator.engine.StreamEvent
import app.offlinetranslator.ui.AppStringsCatalog
import app.offlinetranslator.ui.AppThemeMode
import app.offlinetranslator.ui.OfflineTranslatorTheme
import app.offlinetranslator.ui.LocalAppThemeExtras

/**
 * Floating translucent Highlight-to-Translate popup Activity invoked directly from
 * Chrome, Brave, Firefox, PDF viewers, or any Android app's text selection bar ("Perfect Translate").
 * Shares AppRuntime's already-loaded GGUF model & TTS engine so translations stream instantaneously.
 */
class QuickTranslateActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppRuntime.ensureInit(this)

        val incomingText = extractIncomingText(intent)?.trim().orEmpty()
        if (incomingText.isBlank()) {
            finish()
            return
        }

        val prefs = AppRuntime.prefs(this)
        val themeMode = AppThemeMode.fromId(prefs.getString("theme_mode", null))
        val uiLang = prefs.getString("ui_lang", "auto") ?: "auto"
        val defaultTarget = prefs.getString(
            "target_lang",
            if (java.util.Locale.getDefault().language == "en") "sk" else "en",
        ) ?: "en"

        setContent {
            OfflineTranslatorTheme(themeMode = themeMode, applySystemBars = false) {
                QuickTranslateOverlay(
                    sourceText = incomingText,
                    initialTargetLang = defaultTarget,
                    uiLang = uiLang,
                    onOpenFullApp = { text ->
                        val open = Intent(this, MainActivity::class.java).apply {
                            action = Intent.ACTION_SEND
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        }
                        startActivity(open)
                        finish()
                    },
                    onDismiss = {
                        AppRuntime.ttsEngine.stop()
                        finish()
                    },
                )
            }
        }
    }

    private fun extractIncomingText(intent: Intent?): String? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            Intent.ACTION_TRANSLATE -> intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                ?: intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            else -> intent.getStringExtra(Intent.EXTRA_TEXT)
        }
    }

    override fun onDestroy() {
        AppRuntime.ttsEngine.stop()
        super.onDestroy()
    }
}

@Composable
private fun QuickTranslateOverlay(
    sourceText: String,
    initialTargetLang: String,
    uiLang: String,
    onOpenFullApp: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val extras = LocalAppThemeExtras.current
    val s = remember(uiLang) { AppStringsCatalog.resolve(uiLang) }
    val scope = rememberCoroutineScope()

    val detected = remember(sourceText) { LanguageDetector.detect(sourceText) }
    val smartInitialTarget = remember(detected, initialTargetLang) {
        if (detected.code.equals(initialTargetLang, ignoreCase = true)) {
            val deviceLang = java.util.Locale.getDefault().language.lowercase()
            if (!deviceLang.equals(detected.code, ignoreCase = true) && LanguageCatalog.findOrNull(deviceLang) != null) {
                deviceLang
            } else if (detected.code == "en") {
                "sk"
            } else {
                "en"
            }
        } else {
            initialTargetLang
        }
    }

    var targetLang by remember { mutableStateOf(smartInitialTarget) }
    var targetMenuOpen by remember { mutableStateOf(false) }
    var translatedText by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var statusText by remember { mutableStateOf(s.translatingLocal) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isSpeaking by remember { mutableStateOf(false) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    fun runTranslation(tgtCode: String) {
        activeJob?.cancel()
        isLoading = true
        errorMsg = null
        translatedText = ""
        statusText = s.translatingLocal
        activeJob = scope.launch {
            try {
                // Ensure offline LiteRT-LM or GGUF model is loaded in shared AppRuntime
                if (AppRuntime.inferenceEngine.currentLoadedPath == null) {
                    statusText = s.loadingModel
                    val installed = AppRuntime.modelManager.listInstalledModels()
                    val savedPath = AppRuntime.prefs(context).getString("active_model_path", null)
                    val picked = installed.firstOrNull { it.path == savedPath }
                        ?: installed.firstOrNull { it.profile == "translategemma" }
                        ?: installed.firstOrNull { it.profile == "litert_translategemma" }
                        ?: installed.firstOrNull { it.isLiteRt }
                        ?: installed.firstOrNull()
                        ?: error("No offline model installed yet. Open Perfect Offline Translator to download one.")
                    val ok = AppRuntime.modelLoadMutex.withLock {
                        if (AppRuntime.inferenceEngine.currentLoadedPath != null) {
                            true
                        } else {
                            AppRuntime.inferenceEngine.loadOnDeviceModel(picked.path, picked.profile)
                        }
                    }
                    if (!ok) error("Failed to load offline model.")
                }

                statusText = s.translatingLocal
                val srcLang = LanguageCatalog.find(detected.code)
                val tgtLang = LanguageCatalog.find(tgtCode)
                val glossary = PromptBuilder.relevantGlossary(
                    sourceText,
                    AppRuntime.db.activeGlossaryMap(srcLang.code, tgtLang.code),
                )
                val protected = PromptBuilder.protectInline(sourceText)
                val req = PromptRequest(
                    text = protected.masked,
                    sourceLang = srcLang,
                    targetLang = tgtLang,
                    tone = LanguageCatalog.findTone("neutral"),
                    glossary = glossary,
                    hasPlaceholders = protected.tokens.isNotEmpty(),
                )
                val acc = StringBuilder()
                AppRuntime.inferenceEngine.streamOnDevice(req).collect { ev ->
                    when (ev) {
                        is StreamEvent.Token -> {
                            acc.append(ev.text)
                            val live = PromptBuilder.cleanOutput(acc.toString())
                            translatedText = if (protected.tokens.isNotEmpty()) {
                                PromptBuilder.restoreInline(live, protected.tokens)
                            } else {
                                live
                            }
                        }
                        is StreamEvent.Done -> {
                            val finalOut = if (protected.tokens.isNotEmpty()) {
                                PromptBuilder.restoreInline(ev.fullText, protected.tokens)
                            } else {
                                ev.fullText
                            }
                            translatedText = finalOut
                            isLoading = false
                            val sec = "%.2f".format(ev.durationMs / 1000.0)
                            statusText = "⚡ 100% Offline • ${sec}s • ${"%.1f".format(ev.tokensPerSec)} tok/s"
                        }
                        is StreamEvent.Error -> {
                            errorMsg = ev.message
                            isLoading = false
                        }
                    }
                }
            } catch (t: Throwable) {
                if (t !is kotlinx.coroutines.CancellationException) {
                    errorMsg = t.message ?: "Offline translation failed."
                    isLoading = false
                }
            }
        }
    }

    LaunchedEffect(targetLang) {
        runTranslation(targetLang)
    }

    val shape = RoundedCornerShape(extras.cardRadiusDp.dp)

    // Scrim click dismisses straight back to Chrome/browser
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onDismiss,
            )
            .padding(horizontal = 16.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {}, // consume clicks inside card
                ),
            shape = shape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, extras.accentBorder.copy(alpha = 0.7f)),
            shadowElevation = 14.dp,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Header: Branding + Language switcher + Close
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "⚡ Perfect Offline Translator",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = LanguageCatalog.find(detected.code).nameEn,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text("→", color = extras.statusGreen, fontWeight = FontWeight.Bold)
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    border = BorderStroke(1.dp, extras.cardBorder),
                                    modifier = Modifier.clickable { targetMenuOpen = true },
                                ) {
                                    Text(
                                        text = "${LanguageCatalog.find(targetLang).nameEn} ▾",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                                DropdownMenu(expanded = targetMenuOpen, onDismissRequest = { targetMenuOpen = false }) {
                                    LanguageCatalog.languages.forEach { lang ->
                                        DropdownMenuItem(
                                            text = { Text("${LanguageCatalog.displayName(lang, s.code)} (${lang.code})") },
                                            onClick = {
                                                targetMenuOpen = false
                                                targetLang = lang.code
                                                AppRuntime.prefs(context)
                                                    .edit()
                                                    .putString("target_lang", lang.code)
                                                    .apply()
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = s.closeBtn)
                    }
                }

                // Compact source preview
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = extras.subtleSurface,
                    border = BorderStroke(1.dp, extras.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = sourceText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(10.dp),
                    )
                }

                // Live streaming translation output
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, extras.accentBorder.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 84.dp, max = 240.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                    ) {
                        when {
                            errorMsg != null -> Text(
                                text = errorMsg!!,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            translatedText.isBlank() && isLoading -> Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text(statusText, style = MaterialTheme.typography.bodyMedium)
                            }
                            else -> Text(
                                text = translatedText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.statusGreen,
                )

                HorizontalDivider(color = extras.cardBorder)

                // Action row: Listen, Copy, Open Full App
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            if (isSpeaking) {
                                AppRuntime.ttsEngine.stop()
                                isSpeaking = false
                            } else if (translatedText.isNotBlank()) {
                                isSpeaking = true
                                scope.launch {
                                    try {
                                        withContext(Dispatchers.IO) {
                                            AppRuntime.ttsEngine.speak(translatedText, targetLang, 1.0f)
                                        }
                                    } catch (_: Throwable) {
                                    } finally {
                                        isSpeaking = false
                                    }
                                }
                            }
                        },
                        enabled = translatedText.isNotBlank(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = if (isSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (isSpeaking) s.stopAudioBtn else s.speakBtn, maxLines = 1)
                    }

                    Button(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Translation", translatedText))
                            Toast.makeText(context, s.copiedToast, Toast.LENGTH_SHORT).show()
                        },
                        enabled = translatedText.isNotBlank(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(s.copyBtnLabel, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = { onOpenFullApp(sourceText) },
                        border = BorderStroke(1.dp, extras.cardBorder),
                    ) {
                        Icon(Icons.Default.OpenInFull, contentDescription = s.openFullAppBtn, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
