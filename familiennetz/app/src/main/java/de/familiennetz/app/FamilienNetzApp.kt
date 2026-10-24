package de.familiennetz.app

import android.app.Application
import de.familiennetz.app.data.ScheduleStore
import de.familiennetz.app.data.SettingsStore
import de.familiennetz.app.schedule.ScheduleAlarms
import de.familiennetz.app.schedule.ScheduleRunner
import de.familiennetz.app.schedule.ScheduleWorker
import java.time.LocalDateTime

class FamilienNetzApp : Application() {
    lateinit var settings: SettingsStore
        private set
    lateinit var schedules: ScheduleStore
        private set
    lateinit var scheduleRunner: ScheduleRunner
        private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        schedules = ScheduleStore(this)
        scheduleRunner = ScheduleRunner(settings, schedules)

        if (settings.lastScheduleCheck == null) settings.lastScheduleCheck = LocalDateTime.now()
        // Catch up on anything missed while the app was not running, then arm the next alarm.
        ScheduleWorker.enqueue(this)
        ScheduleAlarms.scheduleNext(this)
    }
}
