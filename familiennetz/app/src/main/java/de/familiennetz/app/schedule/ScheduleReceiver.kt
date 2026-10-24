package de.familiennetz.app.schedule

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import de.familiennetz.app.FamilienNetzApp
import kotlin.concurrent.thread

/** Fired by the schedule alarm: applies the transition right away, falling back to WorkManager on failure. */
class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as FamilienNetzApp
        val pending = goAsync()
        thread {
            try {
                if (app.scheduleRunner.catchUpRecordingErrors() != null) ScheduleWorker.enqueue(app)
            } finally {
                ScheduleAlarms.scheduleNext(app)
                pending.finish()
            }
        }
    }
}

/** Re-arms the alarm after reboot, app update, clock changes or a change of the exact-alarm permission. */
class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ScheduleWorker.enqueue(context)
        ScheduleAlarms.scheduleNext(context)
    }
}
