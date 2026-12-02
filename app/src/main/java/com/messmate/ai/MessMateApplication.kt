package com.messmate.ai

import android.app.Application
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.messmate.ai.data.AdminHandoverWorker
import java.util.concurrent.TimeUnit

class MessMateApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Firestore persistent cache is enabled by default on Android. Room is the app's
        // explicit snapshot cache and pending-operation store.
        val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val handoverWork = PeriodicWorkRequestBuilder<AdminHandoverWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "messmate-admin-month-handover", ExistingPeriodicWorkPolicy.UPDATE, handoverWork
        )
    }
}
