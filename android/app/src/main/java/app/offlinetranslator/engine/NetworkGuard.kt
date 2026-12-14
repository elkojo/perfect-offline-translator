package app.offlinetranslator.engine

import android.content.Context

/**
 * In-app Offline Network Lockdown kill-switch.
 * When enabled by the user in Settings (after downloading desired offline models/TTS/ASR/OCR),
 * every outbound HTTP/HTTPS download and LAN request inside the app is hard-blocked before opening any socket.
 */
object NetworkGuard {
    private const val KEY_LOCKDOWN = "offline_network_lockdown"

    @Volatile
    private var lockdownEnabled: Boolean = false

    fun init(context: Context) {
        val prefs = AppRuntime.prefs(context)
        lockdownEnabled = prefs.getBoolean(KEY_LOCKDOWN, false)
    }

    fun isLockedDown(): Boolean = lockdownEnabled

    fun setLockedDown(context: Context, enabled: Boolean) {
        lockdownEnabled = enabled
        AppRuntime.prefs(context)
            .edit()
            .putBoolean(KEY_LOCKDOWN, enabled)
            .apply()
    }

    fun assertNetworkAllowed(action: String = "network request") {
        if (lockdownEnabled) {
            error("Offline Network Lockdown is ON — blocked $action. Disable Network Lockdown in Settings to download models.")
        }
    }
}
