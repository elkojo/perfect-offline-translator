package sk.lingualocal.translator.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import sk.lingualocal.translator.MainActivity
import sk.lingualocal.translator.ui.AppStringsCatalog

data class DownloadNotifStrings(
    val channelName: String,
    val channelDesc: String,
    val startingTitle: String,
    val preparingPrefix: String,
    val downloadingPrefix: String,
    val lockScreenSuffix: String,
    val pauseAction: String,
    val doneTitle: String,
    val doneTextSuffix: String,
    val pausedTitle: String,
    val pausedTextPrefix: String,
    val interruptedPrefix: String,
    val networkError: String,
    val retryingTitlePrefix: String,
    val waitingNetPrefix: String,
    val attemptWord: String,
) {
    companion object {
        fun forCode(code: String): DownloadNotifStrings = when (code.lowercase()) {
            "sk" -> DownloadNotifStrings(
                channelName = "Sťahovanie offline modelov",
                channelDesc = "Umožňuje sťahovať offline GGUF modely aj na zamknutej obrazovke.",
                startingTitle = "Perfect Offline Translator sťahuje model",
                preparingPrefix = "Pripravujem",
                downloadingPrefix = "Sťahovanie:",
                lockScreenSuffix = "beží aj na zamknutej obrazovke",
                pauseAction = "Pozastaviť",
                doneTitle = "Offline model pripravený",
                doneTextSuffix = "je stiahnutý a funguje 100 % offline.",
                pausedTitle = "Sťahovanie pozastavené",
                pausedTextPrefix = "Otvorte Perfect Offline Translator pre pokračovanie",
                interruptedPrefix = "Sťahovanie prerušené (uložený postup sa nestratil):",
                networkError = "Chyba siete",
                retryingTitlePrefix = "Nadväzujem sťahovanie",
                waitingNetPrefix = "Čakám na sieť",
                attemptWord = "pokus",
            )
            "cs" -> DownloadNotifStrings(
                channelName = "Stahování offline modelů",
                channelDesc = "Umožňuje stahovat offline GGUF modely i při zamknuté obrazovce.",
                startingTitle = "Perfect Offline Translator stahuje model",
                preparingPrefix = "Připravuji",
                downloadingPrefix = "Stahování:",
                lockScreenSuffix = "běží i na zamknuté obrazovce",
                pauseAction = "Pozastavit",
                doneTitle = "Offline model připraven",
                doneTextSuffix = "je stažen a funguje 100 % offline.",
                pausedTitle = "Stahování pozastaveno",
                pausedTextPrefix = "Otevřete Perfect Offline Translator pro pokračování",
                interruptedPrefix = "Stahování přerušeno (uložený postup zůstal zachován):",
                networkError = "Chyba sítě",
                retryingTitlePrefix = "Navazuji stahování",
                waitingNetPrefix = "Čekám na síť",
                attemptWord = "pokus",
            )
            "de" -> DownloadNotifStrings(
                channelName = "Offline-Modell-Downloads",
                channelDesc = "Lädt Offline-GGUF-Modelle auch bei gesperrtem Bildschirm weiter.",
                startingTitle = "Perfect Offline Translator lädt Modell",
                preparingPrefix = "Vorbereitung von",
                downloadingPrefix = "Herunterladen:",
                lockScreenSuffix = "läuft auch bei gesperrtem Bildschirm",
                pauseAction = "Pausieren",
                doneTitle = "Offline-Modell bereit",
                doneTextSuffix = "wurde heruntergeladen und läuft 100 % offline.",
                pausedTitle = "Download pausiert",
                pausedTextPrefix = "Öffnen Sie Perfect Offline Translator zum Fortsetzen",
                interruptedPrefix = "Download unterbrochen (Fortschritt gespeichert):",
                networkError = "Netzwerkfehler",
                retryingTitlePrefix = "Download wird fortgesetzt",
                waitingNetPrefix = "Warte auf Netzwerk",
                attemptWord = "Versuch",
            )
            "es" -> DownloadNotifStrings(
                channelName = "Descargas de modelos offline",
                channelDesc = "Continúa descargando modelos GGUF offline con la pantalla bloqueada.",
                startingTitle = "Perfect Offline Translator descargando modelo",
                preparingPrefix = "Preparando",
                downloadingPrefix = "Descargando:",
                lockScreenSuffix = "continúa con la pantalla bloqueada",
                pauseAction = "Pausar",
                doneTitle = "Modelo offline listo",
                doneTextSuffix = "se descargó y funciona 100 % offline.",
                pausedTitle = "Descarga pausada",
                pausedTextPrefix = "Abre Perfect Offline Translator para continuar",
                interruptedPrefix = "Descarga interrumpida (progreso guardado):",
                networkError = "Error de red",
                retryingTitlePrefix = "Reanudando descarga",
                waitingNetPrefix = "Esperando red",
                attemptWord = "intento",
            )
            "fr" -> DownloadNotifStrings(
                channelName = "Téléchargements de modèles hors ligne",
                channelDesc = "Poursuit le téléchargement des modèles GGUF même écran verrouillé.",
                startingTitle = "Perfect Offline Translator télécharge le modèle",
                preparingPrefix = "Préparation de",
                downloadingPrefix = "Téléchargement :",
                lockScreenSuffix = "continue écran verrouillé",
                pauseAction = "Pause",
                doneTitle = "Modèle hors ligne prêt",
                doneTextSuffix = "est téléchargé et fonctionne 100 % hors ligne.",
                pausedTitle = "Téléchargement en pause",
                pausedTextPrefix = "Ouvrez Perfect Offline Translator pour reprendre",
                interruptedPrefix = "Téléchargement interrompu (progression enregistrée) :",
                networkError = "Erreur réseau",
                retryingTitlePrefix = "Reprise du téléchargement",
                waitingNetPrefix = "En attente du réseau",
                attemptWord = "essai",
            )
            "it" -> DownloadNotifStrings(
                channelName = "Download modelli offline",
                channelDesc = "Continua a scaricare i modelli GGUF offline anche a schermo bloccato.",
                startingTitle = "Perfect Offline Translator sta scaricando il modello",
                preparingPrefix = "Preparazione di",
                downloadingPrefix = "Download:",
                lockScreenSuffix = "continua a schermo bloccato",
                pauseAction = "Pausa",
                doneTitle = "Modello offline pronto",
                doneTextSuffix = "è stato scaricato e funziona al 100% offline.",
                pausedTitle = "Download in pausa",
                pausedTextPrefix = "Apri Perfect Offline Translator per riprendere",
                interruptedPrefix = "Download interrotto (progresso salvato):",
                networkError = "Errore di rete",
                retryingTitlePrefix = "Ripresa download",
                waitingNetPrefix = "In attesa della rete",
                attemptWord = "tentativo",
            )
            "pl" -> DownloadNotifStrings(
                channelName = "Pobieranie modeli offline",
                channelDesc = "Pobiera modele GGUF offline nawet przy zablokowanym ekranie.",
                startingTitle = "Perfect Offline Translator pobiera model",
                preparingPrefix = "Przygotowywanie",
                downloadingPrefix = "Pobieranie:",
                lockScreenSuffix = "działa także przy zablokowanym ekranie",
                pauseAction = "Wstrzymaj",
                doneTitle = "Model offline gotowy",
                doneTextSuffix = "został pobrany i działa w 100% offline.",
                pausedTitle = "Pobieranie wstrzymane",
                pausedTextPrefix = "Otwórz Perfect Offline Translator, aby wznowić",
                interruptedPrefix = "Pobieranie przerwane (postęp zapisany):",
                networkError = "Błąd sieci",
                retryingTitlePrefix = "Wznawianie pobierania",
                waitingNetPrefix = "Oczekiwanie na sieć",
                attemptWord = "próba",
            )
            "pt" -> DownloadNotifStrings(
                channelName = "Downloads de modelos offline",
                channelDesc = "Continua baixando modelos GGUF offline com a tela bloqueada.",
                startingTitle = "Perfect Offline Translator baixando modelo",
                preparingPrefix = "Preparando",
                downloadingPrefix = "Baixando:",
                lockScreenSuffix = "continua com a tela bloqueada",
                pauseAction = "Pausar",
                doneTitle = "Modelo offline pronto",
                doneTextSuffix = "foi baixado e funciona 100% offline.",
                pausedTitle = "Download pausado",
                pausedTextPrefix = "Abra o Perfect Offline Translator para retomar",
                interruptedPrefix = "Download interrompido (progresso salvo):",
                networkError = "Erro de rede",
                retryingTitlePrefix = "Retomando download",
                waitingNetPrefix = "Aguardando rede",
                attemptWord = "tentativa",
            )
            "uk" -> DownloadNotifStrings(
                channelName = "Завантаження офлайн-моделей",
                channelDesc = "Продовжує завантажувати офлайн-моделі GGUF навіть із заблокованим екраном.",
                startingTitle = "Perfect Offline Translator завантажує модель",
                preparingPrefix = "Підготовка",
                downloadingPrefix = "Завантаження:",
                lockScreenSuffix = "працює навіть із заблокованим екраном",
                pauseAction = "Пауза",
                doneTitle = "Офлайн-модель готова",
                doneTextSuffix = "завантажено — працює на 100% офлайн.",
                pausedTitle = "Завантаження призупинено",
                pausedTextPrefix = "Відкрийте Perfect Offline Translator, щоб продовжити",
                interruptedPrefix = "Завантаження перервано (прогрес збережено):",
                networkError = "Помилка мережі",
                retryingTitlePrefix = "Відновлення завантаження",
                waitingNetPrefix = "Очікування мережі",
                attemptWord = "спроба",
            )
            else -> DownloadNotifStrings(
                channelName = "Offline Model Downloads",
                channelDesc = "Keeps downloading offline GGUF models while the screen is locked.",
                startingTitle = "Perfect Offline Translator downloading model",
                preparingPrefix = "Preparing",
                downloadingPrefix = "Downloading:",
                lockScreenSuffix = "continues while screen is locked",
                pauseAction = "Pause",
                doneTitle = "Offline model ready",
                doneTextSuffix = "is downloaded and runs 100% offline.",
                pausedTitle = "Download paused",
                pausedTextPrefix = "Open Perfect Offline Translator to resume",
                interruptedPrefix = "Download interrupted (progress saved):",
                networkError = "Network error",
                retryingTitlePrefix = "Resuming download",
                waitingNetPrefix = "Waiting for network",
                attemptWord = "attempt",
            )
        }
    }
}

data class DownloadStatus(
    val active: Boolean = false,
    val modelId: String? = null,
    val isAuto: Boolean = false,
    val progress: Float = 0f,
    val label: String = "",
    val completedPath: String? = null,
    val error: String? = null,
)

object DownloadBus {
    private val _state = MutableStateFlow(DownloadStatus())
    val state: StateFlow<DownloadStatus> = _state.asStateFlow()

    fun update(status: DownloadStatus) {
        _state.value = status
    }

    fun clearCompletionAndError() {
        _state.value = _state.value.copy(completedPath = null, error = null)
    }
}

/**
 * Android Foreground Service (dataSync) with PARTIAL_WAKE_LOCK + WifiLock + HTTP Range Resume
 * + auto-retry, so large 2.5–7.3 GB GGUF models finish downloading reliably even when the phone is locked.
 */
class ModelDownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    private fun currentNotifStrings(): DownloadNotifStrings {
        val prefs = getSharedPreferences("lingualocal_prefs", Context.MODE_PRIVATE)
        val selected = prefs.getString("ui_lang", "auto") ?: "auto"
        val resolvedCode = AppStringsCatalog.resolve(selected).code
        return DownloadNotifStrings.forCode(resolvedCode)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                downloadJob?.cancel()
                DownloadBus.update(DownloadStatus(active = false))
                releaseLocks()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val modelId = intent.getStringExtra(EXTRA_MODEL_ID) ?: return START_NOT_STICKY
                val isAuto = intent.getBooleanExtra(EXTRA_IS_AUTO, false)
                val spec = LanguageCatalog.recommendedGgufs.firstOrNull { it.id == modelId }
                    ?: return START_NOT_STICKY

                if (downloadJob?.isActive == true && DownloadBus.state.value.modelId == modelId) {
                    return START_STICKY
                }

                ensureChannel()
                val ns = currentNotifStrings()
                startForegroundCompat(
                    buildNotification(
                        title = ns.startingTitle,
                        text = "${ns.preparingPrefix} ${spec.title}...",
                        percent = 0,
                        indeterminate = true,
                        pauseLabel = ns.pauseAction,
                    )
                )
                acquireLocks()
                launchDownload(spec, isAuto)
            }
        }
        return START_STICKY
    }

    private fun launchDownload(spec: RecommendedGguf, isAuto: Boolean) {
        downloadJob?.cancel()
        val manager = ModelManager(applicationContext)
        val ns = currentNotifStrings()

        DownloadBus.update(
            DownloadStatus(
                active = true,
                modelId = spec.id,
                isAuto = isAuto,
                progress = 0f,
                label = "${ns.downloadingPrefix} ${spec.title} (${spec.sizeLabel})...",
            )
        )

        downloadJob = scope.launch {
            var attempt = 0
            val maxAttempts = 6
            var lastNotifyMs = 0L

            while (attempt < maxAttempts) {
                attempt++
                val s = currentNotifStrings()
                try {
                    val file = manager.downloadModel(spec) { got, total ->
                        val pct = if (total > 0) (got.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                        val pctInt = (pct * 100).toInt()
                        val gotMb = got / (1024 * 1024)
                        val totMb = if (total > 0) total / (1024 * 1024) else (spec.sizeBytesEstimate / (1024 * 1024))
                        val label = "${spec.title}: $gotMb / $totMb MB ($pctInt%)"

                        DownloadBus.update(
                            DownloadStatus(
                                active = true,
                                modelId = spec.id,
                                isAuto = isAuto,
                                progress = pct,
                                label = label,
                            )
                        )

                        val now = System.currentTimeMillis()
                        if (now - lastNotifyMs > 800) {
                            lastNotifyMs = now
                            val curS = currentNotifStrings()
                            updateNotification(
                                buildNotification(
                                    title = "${curS.downloadingPrefix} ${spec.title}",
                                    text = "$gotMb / $totMb MB ($pctInt%) • ${curS.lockScreenSuffix}",
                                    percent = pctInt,
                                    indeterminate = false,
                                    pauseLabel = curS.pauseAction,
                                )
                            )
                        }
                    }

                    DownloadBus.update(
                        DownloadStatus(
                            active = false,
                            modelId = null,
                            progress = 1f,
                            completedPath = file.absolutePath,
                        )
                    )
                    showFinishedNotification(s.doneTitle, "${spec.title} ${s.doneTextSuffix}")
                    releaseLocks()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return@launch
                } catch (ce: CancellationException) {
                    DownloadBus.update(DownloadStatus(active = false))
                    releaseLocks()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return@launch
                } catch (t: Throwable) {
                    val msg = t.message ?: s.networkError
                    // Don't retry fatal storage errors
                    if (msg.contains("Nedostatok voľného miesta", ignoreCase = true) ||
                        msg.contains("Not enough free space", ignoreCase = true) ||
                        attempt >= maxAttempts
                    ) {
                        DownloadBus.update(
                            DownloadStatus(
                                active = false,
                                error = "${s.interruptedPrefix} $msg",
                            )
                        )
                        showFinishedNotification(s.pausedTitle, "${s.pausedTextPrefix} (${spec.title}).")
                        releaseLocks()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return@launch
                    }
                    val waitSec = (attempt * 3).coerceAtMost(15)
                    DownloadBus.update(
                        DownloadStatus(
                            active = true,
                            modelId = spec.id,
                            isAuto = isAuto,
                            progress = DownloadBus.state.value.progress,
                            label = "${s.waitingNetPrefix} (${waitSec}s • ${s.attemptWord} $attempt/$maxAttempts)...",
                        )
                    )
                    updateNotification(
                        buildNotification(
                            title = "${s.retryingTitlePrefix} (${spec.title})",
                            text = "${s.waitingNetPrefix} — ${s.attemptWord} $attempt/$maxAttempts...",
                            percent = (DownloadBus.state.value.progress * 100).toInt(),
                            indeterminate = true,
                            pauseLabel = s.pauseAction,
                        )
                    )
                    delay(waitSec * 1000L)
                }
            }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIF_ID_PROGRESS,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NOTIF_ID_PROGRESS, notification)
        }
    }

    private fun acquireLocks() {
        try {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LinguaLocal::ModelDownload").apply {
                    setReferenceCounted(false)
                    acquire(45 * 60 * 1000L) // up to 45 min safety timeout
                }
            }
            if (wifiLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm.createWifiLock(mode, "LinguaLocal::WifiDownload").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun releaseLocks() {
        try {
            wakeLock?.let { if (it.isHeld) it.release() }
            wakeLock = null
        } catch (_: Throwable) {
        }
        try {
            wifiLock?.let { if (it.isHeld) it.release() }
            wifiLock = null
        } catch (_: Throwable) {
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val s = currentNotifStrings()
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                s.channelName,
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = s.channelDesc
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(
        title: String,
        text: String,
        percent: Int,
        indeterminate: Boolean,
        pauseLabel: String,
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val cancelIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ModelDownloadService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, percent, indeterminate)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, pauseLabel, cancelIntent)
            .build()
    }

    private fun updateNotification(notification: Notification) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID_PROGRESS, notification)
    }

    private fun showFinishedNotification(title: String, text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val openIntent = PendingIntent.getActivity(
            this,
            2,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
        nm.notify(NOTIF_ID_DONE, n)
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        downloadJob?.cancel()
        releaseLocks()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        releaseLocks()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "offlinetranslator_downloads"
        private const val NOTIF_ID_PROGRESS = 4101
        private const val NOTIF_ID_DONE = 4102
        private const val ACTION_START = "app.offlinetranslator.action.START_DOWNLOAD"
        private const val ACTION_CANCEL = "app.offlinetranslator.action.CANCEL_DOWNLOAD"
        private const val EXTRA_MODEL_ID = "model_id"
        private const val EXTRA_IS_AUTO = "is_auto"

        fun start(context: Context, modelId: String, isAuto: Boolean) {
            val intent = Intent(context, ModelDownloadService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_MODEL_ID, modelId)
                putExtra(EXTRA_IS_AUTO, isAuto)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun cancel(context: Context) {
            val intent = Intent(context, ModelDownloadService::class.java).apply {
                action = ACTION_CANCEL
            }
            context.startService(intent)
        }
    }
}
