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

/** Sends what is waiting in the outbox (registrations and daily records). Runs only when the phone has a connection. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as MworoziApp).container
        val registrations = container.registrations
        registrations.recoverInterrupted()
        container.farms.recoverInterrupted()
        container.admin.recoverInterrupted()

        var retryLater = false
        for (item in registrations.due()) {
            if (registrations.send(item) == SendOutcome.RETRY) retryLater = true
        }
        if (container.farms.sendPending()) retryLater = true
        if (container.admin.sendPending()) retryLater = true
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
            // REPLACE, not APPEND: a fresh request resets the retry back-off, which otherwise can grow to hours
            // after a few failed attempts, so a saved registration would not be sent when the phone is online again.
            .enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.REPLACE, request)
    }
}
