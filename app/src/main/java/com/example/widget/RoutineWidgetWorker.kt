package com.example.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class RoutineWidgetWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        pushWidgetStateAndRefresh(applicationContext)
        WidgetUpdateScheduler.scheduleNextBoundary(applicationContext)
        return Result.success()
    }
}
