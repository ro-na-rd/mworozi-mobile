package rw.mworozi.mobile.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import rw.mworozi.mobile.MworoziApp
import rw.mworozi.mobile.data.SendOutcome
import java.util.concurrent.TimeUnit

/** Sends the registrations waiting in the outbox. Runs only when the phone has a connection. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val registrations = (applicationContext as MworoziApp).container.registrations
        registrations.recoverInterrupted()

        var retryLater = false
        for (item in registrations.due()) {
            if (registrations.send(item) == SendOutcome.RETRY) retryLater = true
        }
        return if (retryLater) Result.retry() else Result.success()
    }
}

object SyncScheduler {
    private const val UNIQUE_NAME = "registration-sync"

    /** Asks WorkManager to sync once a connection is available. Safe to call many times. */
    fun enqueue(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }
}
