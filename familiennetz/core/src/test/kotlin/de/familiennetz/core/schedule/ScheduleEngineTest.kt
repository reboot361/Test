package de.familiennetz.core.schedule

import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScheduleEngineTest {
    // 2026-10-26 is a Monday.
    private fun at(day: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 10, day, h, m)

    private val bedtime = Schedule(
        id = "1", name = "Schlafenszeit", deviceMacs = setOf("A"),
        days = setOf(MONDAY), start = LocalTime.of(21, 0), end = LocalTime.of(7, 0),
    )
    private val homework = Schedule(
        id = "2", name = "Hausaufgaben", deviceMacs = setOf("A", "B"),
        days = setOf(MONDAY), start = LocalTime.of(15, 0), end = LocalTime.of(16, 30),
    )

    @Test
    fun `overnight block covers the next morning`() {
        assertFalse(ScheduleEngine.isActive(bedtime, at(26, 20, 59)))
        assertTrue(ScheduleEngine.isActive(bedtime, at(26, 21)))
        assertTrue(ScheduleEngine.isActive(bedtime, at(27, 6, 59)))
        assertFalse(ScheduleEngine.isActive(bedtime, at(27, 7)))
        // Tuesday evening is not a configured day.
        assertFalse(ScheduleEngine.isActive(bedtime, at(27, 22)))
    }

    @Test
    fun `disabled schedules never block`() {
        assertFalse(ScheduleEngine.isActive(bedtime.copy(enabled = false), at(26, 22)))
    }

    @Test
    fun `same start and end blocks the whole day`() {
        val allDay = bedtime.copy(start = LocalTime.MIDNIGHT, end = LocalTime.MIDNIGHT, days = setOf(SUNDAY))
        assertTrue(ScheduleEngine.isActive(allDay, at(25, 0)))
        assertTrue(ScheduleEngine.isActive(allDay, at(25, 23, 59)))
        assertFalse(ScheduleEngine.isActive(allDay, at(26, 0)))
    }

    @Test
    fun `device is blocked if any of its schedules is active`() {
        val all = listOf(bedtime, homework)
        assertTrue(ScheduleEngine.shouldBlock(all, "B", at(26, 15, 30)))
        assertFalse(ScheduleEngine.shouldBlock(all, "B", at(26, 21, 30)))
        assertTrue(ScheduleEngine.shouldBlock(all, "A", at(26, 21, 30)))
    }

    @Test
    fun `finds the next transition`() {
        val all = listOf(bedtime, homework)
        assertEquals(at(26, 15), ScheduleEngine.nextTransition(all, at(26, 12)))
        assertEquals(at(26, 16, 30), ScheduleEngine.nextTransition(all, at(26, 15)))
        assertEquals(at(27, 7), ScheduleEngine.nextTransition(all, at(26, 21)))
        // After Tuesday 07:00 the next one is the following Monday.
        assertEquals(at(26, 15).plusWeeks(1), ScheduleEngine.nextTransition(all, at(27, 7)))
    }

    @Test
    fun `no transition without enabled schedules or devices`() {
        assertNull(ScheduleEngine.nextTransition(listOf(bedtime.copy(enabled = false)), at(26, 12)))
        assertNull(ScheduleEngine.nextTransition(listOf(bedtime.copy(deviceMacs = emptySet())), at(26, 12)))
    }

    @Test
    fun `collects devices whose schedules changed state in a window`() {
        val all = listOf(bedtime, homework)
        assertEquals(setOf("A", "B"), ScheduleEngine.devicesWithTransitions(all, at(26, 14, 59), at(26, 15)))
        assertEquals(emptySet(), ScheduleEngine.devicesWithTransitions(all, at(26, 15), at(26, 16)))
        // A phone that was off overnight still catches the 21:00 and 07:00 transitions.
        assertEquals(setOf("A", "B"), ScheduleEngine.devicesWithTransitions(all, at(26, 12), at(27, 8)))
        assertEquals(setOf("A"), ScheduleEngine.devicesWithTransitions(all, at(26, 20), at(26, 21)))
    }

    @Test
    fun `weekend schedule across midnight from friday`() {
        val weekend = bedtime.copy(days = setOf(FRIDAY, SATURDAY), start = LocalTime.of(23, 0), end = LocalTime.of(9, 0))
        assertTrue(ScheduleEngine.isActive(weekend, at(31, 8))) // Saturday morning, from Friday
        assertFalse(ScheduleEngine.isActive(weekend, LocalDateTime.of(2026, 10, 29, 23, 30).also { assertEquals(THURSDAY, it.dayOfWeek) }))
    }
}
