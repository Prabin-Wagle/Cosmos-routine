package com.example.widget

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.GroupPreferences
import com.example.data.RoutineRepository
import com.example.domain.RoutineCalculator
import com.example.model.StudentGroup
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object WidgetUpdateScheduler {

    private const val UNIQUE_BOUNDARY_WORK = "routine_next_boundary_work"
    private const val UNIQUE_PERIODIC_WORK = "routine_periodic_safety_net"
    private const val UNIQUE_IMMEDIATE_WORK = "routine_immediate_refresh_work"

    suspend fun scheduleNextBoundary(context: Context) {
        val appContext = context.applicationContext
        val routine = RoutineRepository.getRoutine(appContext)
        val group = GroupPreferences.getGroup(appContext)
        val delayMs = computeNextBoundaryDelayMillis(
            now = ZonedDateTime.now(RoutineCalculator.KATHMANDU_ZONE),
            group = group,
            routine = routine,
        )

        val request = OneTimeWorkRequestBuilder<RoutineWidgetWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()

        WorkManager.getInstance(appContext).enqueueUniqueWork(
            UNIQUE_BOUNDARY_WORK,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun computeNextBoundaryDelayMillis(
        now: ZonedDateTime,
        group: StudentGroup,
        routine: com.example.model.RoutineConfig,
    ): Long {
        val nextBoundary = RoutineCalculator.getNextBoundaryTime(now, group, routine)
        // Add a 1.5s buffer so the worker executes strictly after the boundary timestamp.
        return Duration.between(now, nextBoundary).toMillis().coerceAtLeast(1_000L) + 1_500L
    }

    fun ensurePeriodicSafetyNet(context: Context) {
        val request = PeriodicWorkRequestBuilder<RoutineWidgetWorker>(15, TimeUnit.MINUTES)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun enqueueImmediateRefresh(context: Context) {
        val request = OneTimeWorkRequestBuilder<RoutineWidgetWorker>().build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            UNIQUE_IMMEDIATE_WORK,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }
}
