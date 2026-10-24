package de.familiennetz.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.familiennetz.app.FamilienNetzApp
import de.familiennetz.app.data.RouterConfig
import de.familiennetz.app.schedule.ScheduleAlarms
import de.familiennetz.core.fritz.Host
import de.familiennetz.core.schedule.Schedule
import de.familiennetz.core.schedule.ScheduleEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

data class UiState(
    val config: RouterConfig? = null,
    val hosts: List<Host> = emptyList(),
    val loading: Boolean = false,
    /** Devices whose block state is currently being changed. */
    val pending: Set<String> = emptySet(),
    val message: String? = null,
    val scheduleError: String? = null,
    val exactAlarmsAllowed: Boolean = true,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as FamilienNetzApp

    private val _state = MutableStateFlow(UiState(config = app.settings.routerConfig()))
    val state: StateFlow<UiState> = _state.asStateFlow()
    val schedules: StateFlow<List<Schedule>> = app.schedules.schedules

    init {
        if (_state.value.config != null) refresh()
    }

    fun deviceNames(): Map<String, String> = app.settings.deviceNames()

    /** Re-reads status that may have changed in the background or in system settings. */
    fun onResume() = _state.update {
        it.copy(
            scheduleError = app.settings.lastScheduleError,
            exactAlarmsAllowed = ScheduleAlarms.canScheduleExact(app),
        )
    }

    fun refresh() {
        val config = _state.value.config ?: return
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            runCatching { withContext(Dispatchers.IO) { config.client().getHosts() } }
                .onSuccess { hosts ->
                    app.settings.rememberDeviceNames(hosts)
                    _state.update { it.copy(hosts = hosts.sortedWith(HOST_ORDER)) }
                }
                .onFailure { e -> showError(e) }
            _state.update { it.copy(loading = false) }
        }
    }

    fun setBlocked(host: Host, blocked: Boolean) {
        val config = _state.value.config ?: return
        val ip = host.ip ?: return
        viewModelScope.launch {
            _state.update { it.copy(pending = it.pending + host.mac) }
            runCatching {
                withContext(Dispatchers.IO) {
                    val client = config.client()
                    client.setInternetBlocked(ip, blocked)
                    client.isInternetBlocked(ip)
                }
            }
                .onSuccess { actual -> updateHost(host.mac) { it.copy(internetBlocked = actual) } }
                .onFailure { e -> showError(e) }
            _state.update { it.copy(pending = it.pending - host.mac) }
        }
    }

    /** Tests the connection and saves the settings if it works. Returns an error message otherwise. */
    suspend fun connect(config: RouterConfig): String? {
        val result = runCatching { withContext(Dispatchers.IO) { config.client().getHosts(withBlockState = false) } }
        result.exceptionOrNull()?.let { return it.message ?: "Verbindung fehlgeschlagen." }
        app.settings.saveRouterConfig(config)
        _state.update { it.copy(config = config) }
        refresh()
        return null
    }

    fun saveSchedule(schedule: Schedule) = changeSchedules { app.schedules.upsert(schedule) }

    fun deleteSchedule(schedule: Schedule) = changeSchedules { app.schedules.delete(schedule.id) }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    /**
     * Applies a change to the schedules. Only devices whose scheduled state *right now*
     * differs between before and after are switched, so manual changes stay untouched.
     */
    private fun changeSchedules(change: () -> Unit) {
        val now = LocalDateTime.now()
        val before = app.schedules.current
        change()
        val after = app.schedules.current
        ScheduleAlarms.scheduleNext(app)

        val macs = (before + after).flatMap { it.deviceMacs }.toSet()
        val desired = macs.associateWith { ScheduleEngine.shouldBlock(after, it, now) }
            .filter { (mac, block) -> ScheduleEngine.shouldBlock(before, mac, now) != block }
        if (desired.isEmpty()) return

        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { app.scheduleRunner.apply(desired) } }
                .onSuccess { unreachable ->
                    if (unreachable.isNotEmpty()) {
                        _state.update { it.copy(message = "Nicht im Netzwerk: ${unreachable.joinToString()}") }
                    }
                    refresh()
                }
                .onFailure { e -> showError(e) }
        }
    }

    private fun updateHost(mac: String, transform: (Host) -> Host) = _state.update { s ->
        s.copy(hosts = s.hosts.map { if (it.mac == mac) transform(it) else it })
    }

    private fun showError(e: Throwable) = _state.update { it.copy(message = e.message ?: "Unbekannter Fehler") }

    private companion object {
        val HOST_ORDER = compareByDescending<Host> { it.active }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
    }
}
