package de.familiennetz.app.data

import android.content.Context
import de.familiennetz.core.schedule.Schedule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalTime

class ScheduleStore(context: Context) {
    private val prefs = context.getSharedPreferences("schedules", Context.MODE_PRIVATE)
    private val _schedules = MutableStateFlow(load())
    val schedules: StateFlow<List<Schedule>> = _schedules.asStateFlow()

    val current: List<Schedule> get() = _schedules.value

    @Synchronized
    fun upsert(schedule: Schedule) {
        val list = current.toMutableList()
        val index = list.indexOfFirst { it.id == schedule.id }
        if (index >= 0) list[index] = schedule else list += schedule
        save(list)
    }

    @Synchronized
    fun delete(id: String) = save(current.filterNot { it.id == id })

    private fun save(list: List<Schedule>) {
        val json = JSONArray(list.map { s ->
            JSONObject()
                .put("id", s.id)
                .put("name", s.name)
                .put("macs", JSONArray(s.deviceMacs.toList()))
                .put("days", JSONArray(s.days.map { it.value }))
                .put("start", s.start.toString())
                .put("end", s.end.toString())
                .put("enabled", s.enabled)
        })
        prefs.edit().putString(KEY, json.toString()).apply()
        _schedules.value = list
    }

    private fun load(): List<Schedule> {
        val json = JSONArray(prefs.getString(KEY, null) ?: "[]")
        return (0 until json.length()).map { i ->
            val o = json.getJSONObject(i)
            val macs = o.getJSONArray("macs")
            val days = o.getJSONArray("days")
            Schedule(
                id = o.getString("id"),
                name = o.getString("name"),
                deviceMacs = (0 until macs.length()).mapTo(mutableSetOf()) { macs.getString(it) },
                days = (0 until days.length()).mapTo(mutableSetOf()) { DayOfWeek.of(days.getInt(it)) },
                start = LocalTime.parse(o.getString("start")),
                end = LocalTime.parse(o.getString("end")),
                enabled = o.optBoolean("enabled", true),
            )
        }
    }

    private companion object {
        const val KEY = "schedules"
    }
}
