package com.messmate.ai.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.time.YearMonth

/** Periodically applies a month handover when the effective month has arrived. */
class AdminHandoverWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        val repository = FirebaseRepository(applicationContext)
        repository.flushPending()
        repository.applyDueHandover(YearMonth.now().toString())
        Result.success()
    } catch (_: Exception) {
        Result.retry()
    }
}
