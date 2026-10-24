package de.familiennetz.core.schedule

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Blocks internet access for [deviceMacs] from [start] to [end] on each of [days].
 * If [end] is not after [start], the block runs past midnight into the next day
 * (e.g. 21:00–07:00); [days] are the days on which the block *starts*.
 */
data class Schedule(
    val id: String,
    val name: String,
    val deviceMacs: Set<String>,
    val days: Set<DayOfWeek>,
    val start: LocalTime,
    val end: LocalTime,
    val enabled: Boolean = true,
)

object ScheduleEngine {
    private const val LOOKAHEAD_DAYS = 8L

    /** Block intervals (start inclusive, end exclusive) that overlap [from, to]. */
    internal fun intervals(
        schedule: Schedule,
        from: LocalDateTime,
        to: LocalDateTime,
    ): List<ClosedRange<LocalDateTime>> {
        val result = mutableListOf<ClosedRange<LocalDateTime>>()
        var date = from.toLocalDate().minusDays(1)
        while (!date.isAfter(to.toLocalDate())) {
            if (date.dayOfWeek in schedule.days) {
                val start = date.atTime(schedule.start)
                val end = if (schedule.end.isAfter(schedule.start)) date.atTime(schedule.end)
                else date.plusDays(1).atTime(schedule.end)
                if (end.isAfter(from) && !start.isAfter(to)) result += start..end
            }
            date = date.plusDays(1)
        }
        return result
    }

    fun isActive(schedule: Schedule, at: LocalDateTime): Boolean =
        schedule.enabled && intervals(schedule, at, at).any { !at.isBefore(it.start) && at.isBefore(it.endInclusive) }

    /** Whether any enabled schedule wants [mac] blocked at [at]. */
    fun shouldBlock(schedules: Collection<Schedule>, mac: String, at: LocalDateTime): Boolean =
        schedules.any { mac in it.deviceMacs && isActive(it, at) }

    /** The next moment after [after] at which some enabled schedule starts or ends, if any. */
    fun nextTransition(schedules: Collection<Schedule>, after: LocalDateTime): LocalDateTime? =
        schedules.filter { it.enabled && it.deviceMacs.isNotEmpty() }
            .flatMap { intervals(it, after, after.plusDays(LOOKAHEAD_DAYS)) }
            .flatMap { listOf(it.start, it.endInclusive) }
            .filter { it.isAfter(after) }
            .minOrNull()

    /** Devices of schedules that started or ended in (fromExclusive, toInclusive]. */
    fun devicesWithTransitions(
        schedules: Collection<Schedule>,
        fromExclusive: LocalDateTime,
        toInclusive: LocalDateTime,
    ): Set<String> =
        schedules.filter { it.enabled }
            .filter { s ->
                intervals(s, fromExclusive, toInclusive).any { r ->
                    listOf(r.start, r.endInclusive).any { it.isAfter(fromExclusive) && !it.isAfter(toInclusive) }
                }
            }
            .flatMapTo(mutableSetOf()) { it.deviceMacs }
}
