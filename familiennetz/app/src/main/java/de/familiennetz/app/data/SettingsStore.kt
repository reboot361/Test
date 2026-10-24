package de.familiennetz.app.data

import android.content.Context
import de.familiennetz.core.fritz.FritzBoxClient
import de.familiennetz.core.fritz.Host
import org.json.JSONObject
import java.time.LocalDateTime

data class RouterConfig(val address: String, val user: String, val password: String) {
    fun client(timeoutMs: Int = 8_000) = FritzBoxClient(address, user, password, timeoutMs = timeoutMs)
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val cipher = SecretCipher()

    fun routerConfig(): RouterConfig? {
        val user = prefs.getString(KEY_USER, null) ?: return null
        val password = prefs.getString(KEY_PASSWORD, null)?.let(cipher::decrypt) ?: return null
        return RouterConfig(prefs.getString(KEY_ADDRESS, null) ?: DEFAULT_ADDRESS, user, password)
    }

    fun saveRouterConfig(config: RouterConfig) {
        prefs.edit()
            .putString(KEY_ADDRESS, config.address)
            .putString(KEY_USER, config.user)
            .putString(KEY_PASSWORD, cipher.encrypt(config.password))
            .apply()
    }

    /** Up to when schedule transitions have been applied. */
    var lastScheduleCheck: LocalDateTime?
        get() = prefs.getString(KEY_LAST_CHECK, null)?.let(LocalDateTime::parse)
        set(value) = prefs.edit().putString(KEY_LAST_CHECK, value?.toString()).apply()

    /** Problem from the last automatic schedule run, shown to the parent. */
    var lastScheduleError: String?
        get() = prefs.getString(KEY_LAST_ERROR, null)
        set(value) = prefs.edit().putString(KEY_LAST_ERROR, value).apply()

    /** Device names by MAC, so schedules can name devices before the host list is loaded. */
    fun deviceNames(): Map<String, String> {
        val json = JSONObject(prefs.getString(KEY_DEVICE_NAMES, null) ?: "{}")
        return json.keys().asSequence().associateWith { json.getString(it) }
    }

    fun rememberDeviceNames(hosts: List<Host>) {
        val json = JSONObject(deviceNames())
        hosts.forEach { json.put(it.mac, it.name) }
        prefs.edit().putString(KEY_DEVICE_NAMES, json.toString()).apply()
    }

    companion object {
        const val DEFAULT_ADDRESS = "fritz.box"
        private const val KEY_ADDRESS = "address"
        private const val KEY_USER = "user"
        private const val KEY_PASSWORD = "password"
        private const val KEY_LAST_CHECK = "last_schedule_check"
        private const val KEY_LAST_ERROR = "last_schedule_error"
        private const val KEY_DEVICE_NAMES = "device_names"
    }
}
