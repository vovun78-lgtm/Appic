package com.example.appic.workers

import android.content.Context
import android.util.Log
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.example.appic.utils.cloud.CloudCredentials
import com.example.appic.utils.cloud.CloudSyncManager

class CloudSyncWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {

    override fun doWork(): Result {
        val ctx = applicationContext
        if (!CloudCredentials.isConfigured(ctx)) return Result.success()
        if (!CloudCredentials.isAutoSync(ctx)) return Result.success()
        return try {
            val ok = CloudSyncManager.syncNow(ctx, null)
            if (ok) Result.success() else Result.retry()
        } catch (e: Exception) {
            Log.w(TAG, "background sync failed", e)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "CloudSyncWorker"
        const val WORK_NAME = "appic_cloud_sync"
    }
}