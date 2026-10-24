package de.familiennetz.app.schedule

import de.familiennetz.app.data.ScheduleStore
import de.familiennetz.app.data.SettingsStore
import de.familiennetz.core.fritz.FritzBoxException
import de.familiennetz.core.schedule.ScheduleEngine
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Applies schedules to the FRITZ!Box.
 *
 * Schedules only act when they start or end, so a device the parent switched
 * by hand keeps that state until its next scheduled transition.
 */
class ScheduleRunner(
    private val settings: SettingsStore,
    private val schedules: ScheduleStore,
) {
    /** Applies every transition between the last run and [now]. Throws if the box cannot be reached. */
    @Synchronized
    fun catchUp(now: LocalDateTime = LocalDateTime.now()) {
        val last = settings.lastScheduleCheck
        if (last == null || last.isAfter(now)) {
            // First run, or the clock went backwards: start counting from now.
            settings.lastScheduleCheck = now
            return
        }
        val list = schedules.current
        val affected = ScheduleEngine.devicesWithTransitions(list, maxOf(last, now.minusDays(7)), now)
        val unreachable = apply(affected.associateWith { ScheduleEngine.shouldBlock(list, it, now) })
        settings.lastScheduleCheck = now
        settings.lastScheduleError = unreachable.takeIf { it.isNotEmpty() }?.let {
            "${now.format(TIME)}: Kein Netzwerk-Eintrag für ${it.joinToString()}"
        }
    }

    /** Like [catchUp], but records a failure for the parent instead of throwing. */
    fun catchUpRecordingErrors(): Exception? = try {
        catchUp()
        null
    } catch (e: Exception) {
        settings.lastScheduleError = "${LocalDateTime.now().format(TIME)}: ${e.message ?: e.javaClass.simpleName}"
        e
    }

    /**
     * Sets the given block states (by MAC) on the box.
     * @return names of devices that could not be switched because the box has no IP address for them.
     */
    @Synchronized
    fun apply(desired: Map<String, Boolean>): List<String> {
        if (desired.isEmpty()) return emptyList()
        val client = settings.routerConfig()?.client(timeoutMs = 5_000)
            ?: throw FritzBoxException("Die FRITZ!Box ist noch nicht eingerichtet.")
        val hosts = client.getHosts(withBlockState = false).associateBy { it.mac }
        val names = settings.deviceNames()
        val unreachable = mutableListOf<String>()
        for ((mac, blocked) in desired) {
            val ip = hosts[mac]?.ip
            if (ip == null) unreachable += names[mac] ?: mac
            else client.setInternetBlocked(ip, blocked)
        }
        return unreachable
    }

    private companion object {
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM. HH:mm")
    }
}
