package com.parallax.player.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.parallax.player.data.repo.LibraryRepository
import com.parallax.player.data.repo.ScanState
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/** Keeps the index in sync with MediaStore when the app isn't open. */
@HiltWorker
class LibraryScanWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val library: LibraryRepository,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = when (library.scan()) {
        is ScanState.Failed -> Result.retry()
        else -> {
            WorkScheduler.enqueueProbe(applicationContext)
            Result.success()
        }
    }
}

/**
 * Reads codec, frame rate, HDR and track details in small batches. It never decodes frames, it
 * yields between batches and it stops when the system asks, so it stays light on battery.
 */
@HiltWorker
class MetadataProbeWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val library: LibraryRepository,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        var processed: Int
        var total = 0
        do {
            if (isStopped) return Result.success()
            processed = library.probePending(BATCH)
            total += processed
        } while (processed == BATCH && total < MAX_PER_RUN)
        // More left: continue in a fresh run rather than holding one forever.
        if (processed == BATCH) WorkScheduler.enqueueProbe(applicationContext, replace = false)
        return Result.success()
    }

    private companion object {
        const val BATCH = 20
        const val MAX_PER_RUN = 400
    }
}

object WorkScheduler {
    private const val SCAN_PERIODIC = "library-scan-periodic"
    private const val PROBE = "metadata-probe"

    fun schedulePeriodicScan(context: Context) {
        val request = PeriodicWorkRequestBuilder<LibraryScanWorker>(12, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(SCAN_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun enqueueProbe(context: Context, replace: Boolean = false) {
        val request = OneTimeWorkRequestBuilder<MetadataProbeWorker>()
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            PROBE,
            if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.APPEND_OR_REPLACE,
            request,
        )
    }
}
