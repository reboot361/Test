package de.familiennetz.app.schedule

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.familiennetz.app.FamilienNetzApp
import de.familiennetz.core.fritz.FritzBoxAuthException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Catches up on schedule transitions, retrying while the box is unreachable (e.g. phone not at home). */
class ScheduleWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext as FamilienNetzApp
        val error = app.scheduleRunner.catchUpRecordingErrors()
        ScheduleAlarms.scheduleNext(app)
        when {
            error == null -> Result.success()
            error is FritzBoxAuthException || runAttemptCount >= MAX_ATTEMPTS -> Result.failure()
            else -> Result.retry()
        }
    }

    companion object {
        private const val NAME = "schedule-catch-up"
        private const val MAX_ATTEMPTS = 12

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<ScheduleWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
