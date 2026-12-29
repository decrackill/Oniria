package com.example.sleep

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.OniriaApplication
import com.example.data.local.DreamDatabase
import com.example.data.preferences.SleepSoundRepository
import java.util.concurrent.TimeUnit

class SleepSoundCleanupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val repository = resolveRepository(applicationContext)
            repository.runAutoCleanup(System.currentTimeMillis())
            Result.success()
        } catch (_: Throwable) {
            Result.retry()
        }
    }

    private fun resolveRepository(context: Context): SleepSoundRepository {
        val app = context.applicationContext
        if (app is OniriaApplication) {
            return app.container.sleepSoundRepository
        }
        val db = DreamDatabase.getInstance(app)
        return SleepSoundRepository(context = app, dao = db.sleepSoundEventDao())
    }
}

object SleepSoundCleanupScheduler {
    const val UNIQUE_WORK_NAME = "oniria_sleep_sound_daily_cleanup"

    fun scheduleDailyCleanup(context: Context) {
        val request = PeriodicWorkRequestBuilder<SleepSoundCleanupWorker>(
            1L,
            TimeUnit.DAYS
        ).build()

        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
