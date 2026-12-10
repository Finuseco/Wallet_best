package com.example.util

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.CashPayApplication

/** Vérifie périodiquement les nouvelles notifications même quand l'application est fermée. */
class NotificationSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            CashPayApplication.instance.notificationSyncManager.syncNowAndWait()
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
