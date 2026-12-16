package com.parallax.player.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.parallax.player.analysis.AnalysisRepository
import com.parallax.player.data.repo.LibraryRepository
import com.parallax.player.data.settings.SettingsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Opt-in background analysis. Runs only while charging with battery not low and the device idle,
 * analyses a few unanalysed videos per run, and stops as soon as the system asks.
 */
@HiltWorker
class AnalysisWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val library: LibraryRepository,
    private val analysis: AnalysisRepository,
    private val settings: SettingsRepository,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!settings.settings.first().analyzeInBackground) return Result.success()
        val done = analysis.analyzedIds.first().toSet()
        val todo = library.videos.first()
            .filter { it.id !in done && (it.facts.durationMs ?: 0L) > 0L }
            .sortedByDescending { it.entity.dateAddedMs }
            .take(PER_RUN)
        for (v in todo) {
            if (isStopped) break
            analysis.analyzeNow(v.id)
        }
        return Result.success()
    }

    private companion object {
        const val PER_RUN = 5
    }
}

object AnalysisScheduler {
    private const val NAME = "video-analysis-periodic"

    fun apply(context: Context, enabled: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) {
            wm.cancelUniqueWork(NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiresCharging(true)
            .setRequiresBatteryNotLow(true)
            .setRequiresDeviceIdle(true)
            .build()
        val request = PeriodicWorkRequestBuilder<AnalysisWorker>(6, TimeUnit.HOURS).setConstraints(constraints).build()
        wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
