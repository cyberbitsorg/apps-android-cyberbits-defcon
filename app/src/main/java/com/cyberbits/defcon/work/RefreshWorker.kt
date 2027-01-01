package com.cyberbits.defcon.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.cyberbits.defcon.DefconApp
import kotlinx.coroutines.CancellationException

class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as DefconApp
        return try {
            app.container.fetchCoordinator.runFetchCycle()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Without this a dead feed or DB failure retries forever, invisibly.
            Log.w(TAG, "background refresh failed", e)
            Result.retry()
        }
    }

    private companion object {
        const val TAG = "RefreshWorker"
    }
}
