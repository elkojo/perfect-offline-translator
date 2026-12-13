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

                startForegroundCompat(
                    buildNotification(
                        title = "Perfect Offline Translator sťahuje model",
                        text = "Pripravujem ${spec.title}...",
                        percent = 0,
                        indeterminate = true,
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

        DownloadBus.update(
            DownloadStatus(
                active = true,
                modelId = spec.id,
                isAuto = isAuto,
                progress = 0f,
                label = "Sťahujem ${spec.title} (${spec.sizeLabel})...",
            )
        )

        downloadJob = scope.launch {
            var attempt = 0
            val maxAttempts = 6
            var lastNotifyMs = 0L

            while (attempt < maxAttempts) {
                attempt++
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
                            updateNotification(
                                buildNotification(
                                    title = "Sťahovanie: ${spec.title}",
                                    text = "$gotMb / $totMb MB ($pctInt%) • beží aj na zamknutej obrazovke",
                                    percent = pctInt,
                                    indeterminate = false,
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
                    showFinishedNotification("Offline model pripravený", "${spec.title} je stiahnutý a funguje 100% offline.")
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
                    val msg = t.message ?: "Chyba siete"
                    // Don't retry fatal storage errors
                    if (msg.contains("Nedostatok voľného miesta", ignoreCase = true) || attempt >= maxAttempts) {
                        DownloadBus.update(
                            DownloadStatus(
                                active = false,
                                error = "Sťahovanie prerušené (uložený postup sa nestratil): $msg",
                            )
                        )
                        showFinishedNotification("Sťahovanie pozastavené", "Otvorte Perfect Offline Translator pre pokračovanie (${spec.title}).")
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
                            label = "Výpadok siete, nadväzujem o ${waitSec}s (pokus $attempt/$maxAttempts)...",
                        )
                    )
                    updateNotification(
                        buildNotification(
                            title = "Nadväzujem sťahovanie (${spec.title})",
                            text = "Čakám na sieť — pokus $attempt/$maxAttempts...",
                            percent = (DownloadBus.state.value.progress * 100).toInt(),
                            indeterminate = true,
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
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Sťahovanie offline modelov",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Umožňuje sťahovať offline GGUF modely aj na zamknutej obrazovke."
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
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Pozastaviť", cancelIntent)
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
