package de.familiennetz.app.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import de.familiennetz.app.FamilienNetzApp
import de.familiennetz.core.schedule.ScheduleEngine
import java.time.LocalDateTime
import java.time.ZoneId

/** Arms a single alarm for the next moment at which a schedule starts or ends. */
object ScheduleAlarms {

    fun scheduleNext(context: Context) {
        val app = context.applicationContext as FamilienNetzApp
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ScheduleReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val next = ScheduleEngine.nextTransition(app.schedules.current, LocalDateTime.now())
        if (next == null) {
            alarmManager.cancel(intent)
            return
        }
        // A second late, so the transition itself lies within the catch-up window.
        val at = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() + 1_000
        if (canScheduleExact(context)) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        }
    }

    /** Without this permission (Android 12+) alarms may fire several minutes late. */
    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
}
