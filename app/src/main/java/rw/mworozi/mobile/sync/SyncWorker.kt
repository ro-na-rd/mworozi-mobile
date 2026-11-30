package rw.mworozi.mobile.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import rw.mworozi.mobile.MworoziApp
import rw.mworozi.mobile.data.SendOutcome
import java.util.concurrent.TimeUnit

/** Sends what is waiting in the outbox (registrations and daily records). Runs only when the phone has a connection. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = SEND_LOCK.withLock {
        val container = (applicationContext as MworoziApp).container
        val registrations = container.registrations
        registrations.recoverInterrupted()
        container.farms.recoverInterrupted()
        container.admin.recoverInterrupted()

        // Each send finishes even if this run is replaced by a newer one (REPLACE below): otherwise the item in
        // flight would be left as "sending", and then marked for a manual check although it may never have left.
        var retryLater = false
        for (item in registrations.due()) {
            if (isStopped) break
            if (withContext(NonCancellable) { registrations.send(item) } == SendOutcome.RETRY) retryLater = true
        }
        if (!isStopped && withContext(NonCancellable) { container.farms.sendPending() }) retryLater = true
        if (!isStopped && withContext(NonCancellable) { container.admin.sendPending() }) retryLater = true
        // The immediate try does not retry by itself: the run that waits for a connection does that.
        if (retryLater && !inputData.getBoolean(KEY_ONCE, false)) Result.retry() else Result.success()
    }

    companion object {
        const val KEY_ONCE = "once"

        /**
         * One send at a time, so the immediate try, the waiting run and the send on pressing Submit never send the
         * same item twice.
         */
        val SEND_LOCK = Mutex()
    }
}

object SyncScheduler {
    private const val UNIQUE_NAME = "registration-sync"
    private const val NOW_NAME = "registration-sync-now"

    /**
     * Asks WorkManager to sync once a connection is available. Safe to call many times.
     *
     * Android waits for a network it has confirmed reaches the internet. Some Wi-Fi networks never get that mark
     * (captive portals, filtered or local networks) although they reach the server, so when the phone has any
     * network a send is also tried at once.
     */
    fun enqueue(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        val work = WorkManager.getInstance(context)
        // REPLACE, not APPEND: a fresh request resets the retry back-off, which otherwise can grow to hours
        // after a few failed attempts, so a saved registration would not be sent when the phone is online again.
        work.enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.REPLACE, request)
        if (hasAnyNetwork(context)) {
            val now = OneTimeWorkRequestBuilder<SyncWorker>().setInputData(workDataOf(SyncWorker.KEY_ONCE to true)).build()
            work.enqueueUniqueWork(NOW_NAME, ExistingWorkPolicy.KEEP, now)
        }
    }

    /** True when the phone is on some network (Wi-Fi or mobile data), confirmed by Android or not. */
    private fun hasAnyNetwork(context: Context): Boolean {
        val connectivity = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
