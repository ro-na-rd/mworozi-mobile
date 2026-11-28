package rw.mworozi.mobile.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import retrofit2.HttpException
import rw.mworozi.mobile.db.CacheDao
import rw.mworozi.mobile.db.CacheEntry
import rw.mworozi.mobile.db.PendingBatch
import rw.mworozi.mobile.db.PendingBatchDao
import rw.mworozi.mobile.db.PendingRecord
import rw.mworozi.mobile.db.PendingRecordDao
import rw.mworozi.mobile.db.SyncStatus
import rw.mworozi.mobile.domain.RecordKind
import rw.mworozi.mobile.domain.RecordRules
import rw.mworozi.mobile.net.FarmDto
import rw.mworozi.mobile.net.BatchScheduleDto
import rw.mworozi.mobile.net.HealthConcernDto
import rw.mworozi.mobile.net.QuarterlyDto
import rw.mworozi.mobile.net.SalesDto
import rw.mworozi.mobile.net.VetRequestDto
import rw.mworozi.mobile.net.EggProductionDto
import rw.mworozi.mobile.net.FarmRecordDto
import rw.mworozi.mobile.net.FeedInventoryDto
import rw.mworozi.mobile.net.MworoziApi
import rw.mworozi.mobile.net.NewBatchDto
import rw.mworozi.mobile.net.NewRecordDto
import rw.mworozi.mobile.net.PoultryDashboardDto
import rw.mworozi.mobile.sync.SyncScheduler
import java.io.IOException
import java.util.UUID

/** Farms and daily records. Records are saved on the phone first and sent when it is online, as registrations are. */
class FarmRepository(
    private val api: MworoziApi,
    private val records: PendingRecordDao,
    private val cache: CacheDao,
    private val json: Json,
    private val context: Context,
    private val batches: PendingBatchDao,
) {

    /** A load: the server's answer, or the last one saved here when the phone is offline. */
    data class Loaded<T>(val value: T, val fromCache: Boolean)

    /** Records entered on this phone for one farm, newest first. */
    fun observePending(farmId: String): Flow<List<PendingRecord>> = records.observeForFarm(farmId)

    /** The farms of the signed-in person. Throws HttpException 401 when not signed in. */
    suspend fun loadFarms(): Loaded<List<FarmDto>> =
        load("farms", ListSerializer(FarmDto.serializer())) { api.farms() }

    suspend fun loadRecords(farmId: String): Loaded<List<FarmRecordDto>> =
        load("records:$farmId", ListSerializer(FarmRecordDto.serializer())) { api.farmRecords(farmId) }

    suspend fun loadFeed(farmId: String): Loaded<FeedInventoryDto> =
        load("feed:$farmId", FeedInventoryDto.serializer()) { api.feed(farmId) }

    suspend fun loadSales(farmId: String): Loaded<SalesDto> =
        load("sales:$farmId", SalesDto.serializer()) { api.sales(farmId) }

    suspend fun loadVaccinations(farmId: String): Loaded<List<BatchScheduleDto>> =
        load("vaccinations:$farmId", ListSerializer(BatchScheduleDto.serializer())) { api.vaccinations(farmId) }

    suspend fun loadConcerns(farmId: String): Loaded<List<HealthConcernDto>> =
        load("concerns:$farmId", ListSerializer(HealthConcernDto.serializer())) { api.concerns(farmId) }

    suspend fun loadVetRequests(farmId: String): Loaded<List<VetRequestDto>> =
        load("vets:$farmId", ListSerializer(VetRequestDto.serializer())) { api.vetRequests(farmId) }

    suspend fun loadQuarterly(farmId: String): Loaded<QuarterlyDto> =
        load("quarterly:$farmId", QuarterlyDto.serializer()) { api.quarterly(farmId) }

    suspend fun loadEggs(farmId: String): Loaded<EggProductionDto> =
        load("eggs:$farmId", EggProductionDto.serializer()) { api.eggs(farmId) }

    /** The batches and totals of a poultry farm. */
    suspend fun loadPoultry(farmId: String): Loaded<PoultryDashboardDto> =
        load("poultry:$farmId", PoultryDashboardDto.serializer()) { api.poultryDashboard(farmId) }

    private suspend fun <T> load(key: String, serializer: KSerializer<T>, fetch: suspend () -> T): Loaded<T> {
        return try {
            val value = fetch()
            cache.put(CacheEntry(key, json.encodeToString(serializer, value), System.currentTimeMillis()))
            Loaded(value, fromCache = false)
        } catch (e: IOException) {
            // No connection: show what was saved last time. If nothing was saved, the caller shows the error.
            val saved = cache.get(key) ?: throw e
            Loaded(json.decodeFromString(serializer, saved.json), fromCache = true)
        }
    }

    /** Saves a daily record in the outbox and asks for a sync. Works offline. */
    suspend fun enqueueRecord(
        farm: FarmDto,
        kind: RecordKind,
        batchId: String?,
        recordedOn: String,
        quantity: Double,
        note: String,
        details: JsonObject,
    ) {
        val body = NewRecordDto(
            type = kind.code,
            batchId = batchId,
            recordedOn = recordedOn,
            quantity = quantity,
            note = note.trim().ifEmpty { null },
            details = details.takeIf { it.isNotEmpty() },
        )
        val now = System.currentTimeMillis()
        records.insert(
            PendingRecord(
                id = UUID.randomUUID().toString(),
                farmId = farm.id,
                farmName = farm.name,
                type = kind.code,
                recordedOn = recordedOn,
                summary = RecordRules.summary(kind, quantity),
                payload = json.encodeToString(NewRecordDto.serializer(), body),
                status = SyncStatus.PENDING,
                attempts = 0,
                lastError = null,
                createdAt = now,
                updatedAt = now,
            ),
        )
        SyncScheduler.enqueue(context)
    }

    /** Batches waiting on this phone for one farm, newest first. */
    fun observePendingBatches(farmId: String): Flow<List<PendingBatch>> = batches.observeForFarm(farmId)

    /** Saves a new batch in the outbox and asks for a sync. Works offline. */
    suspend fun enqueueBatch(farm: FarmDto, body: NewBatchDto, label: String) {
        val now = System.currentTimeMillis()
        batches.insert(
            PendingBatch(
                id = UUID.randomUUID().toString(),
                farmId = farm.id,
                farmName = farm.name,
                label = label,
                payload = json.encodeToString(NewBatchDto.serializer(), body),
                status = SyncStatus.PENDING,
                attempts = 0,
                lastError = null,
                createdAt = now,
                updatedAt = now,
            ),
        )
        SyncScheduler.enqueue(context)
    }

    /** Puts a batch that was not accepted back in the queue, once it has been corrected. */
    suspend fun requeueBatch(id: String) {
        val item = batches.byId(id) ?: return
        if (item.status == SyncStatus.SENT) return
        batches.update(item.copy(status = SyncStatus.PENDING, attempts = 0, lastError = null, updatedAt = System.currentTimeMillis()))
        SyncScheduler.enqueue(context)
    }

    private suspend fun sendBatch(item: PendingBatch): SendOutcome {
        batches.update(item.copy(status = SyncStatus.SENDING, updatedAt = System.currentTimeMillis()))
        val attempts = item.attempts + 1
        return try {
            api.addBatch(item.farmId, json.decodeFromString(NewBatchDto.serializer(), item.payload))
            batches.update(item.copy(status = SyncStatus.SENT, attempts = attempts, lastError = null, updatedAt = System.currentTimeMillis()))
            SendOutcome.DONE
        } catch (e: HttpException) {
            val code = e.code()
            when {
                code == 401 -> {
                    batches.update(item.copy(status = SyncStatus.PENDING, attempts = attempts, lastError = "Sign in to send this batch.", updatedAt = System.currentTimeMillis()))
                    SendOutcome.DONE
                }
                code in 400..499 -> {
                    batches.update(item.copy(status = SyncStatus.FAILED, attempts = attempts, lastError = "The server did not accept this batch (error $code). Check the details.", updatedAt = System.currentTimeMillis()))
                    SendOutcome.DONE
                }
                else -> retryBatch(item, attempts, "The server is not available (error $code).")
            }
        } catch (e: IOException) {
            retryBatch(item, attempts, "Saved on this phone. It will be sent when there is a connection.")
        }
    }

    private suspend fun retryBatch(item: PendingBatch, attempts: Int, message: String): SendOutcome {
        val giveUp = attempts >= MAX_ATTEMPTS
        batches.update(
            item.copy(
                status = if (giveUp) SyncStatus.FAILED else SyncStatus.PENDING,
                attempts = attempts,
                lastError = if (giveUp) "Could not send after $MAX_ATTEMPTS tries. Try again later." else message,
                updatedAt = System.currentTimeMillis(),
            ),
        )
        return if (giveUp) SendOutcome.DONE else SendOutcome.RETRY
    }

    /** Asks for a sync now (for example after signing in, so records kept while signed out are sent). */
    fun requestSync() = SyncScheduler.enqueue(context)

    /** If the app stopped while a record was being sent, we do not know whether it arrived. Do not send it again. */
    suspend fun recoverInterrupted() {
        records.withStatus(SyncStatus.SENDING).forEach { item ->
            records.update(
                item.copy(
                    status = SyncStatus.NEEDS_CHECK,
                    lastError = "The app stopped while sending. Check the farm's records before entering it again.",
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
        batches.withStatus(SyncStatus.SENDING).forEach { item ->
            batches.update(
                item.copy(
                    status = SyncStatus.NEEDS_CHECK,
                    lastError = "The app stopped while sending. Check the farm's batches before sending it again.",
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    /** Sends the queued records. Returns true when some could not reach the server and should be tried again later. */
    suspend fun sendPending(): Boolean {
        var retryLater = false
        // Batches first in the same run: a record may refer to a batch that was just created.
        for (item in batches.withStatus(SyncStatus.PENDING)) {
            if (sendBatch(item) == SendOutcome.RETRY) retryLater = true
        }
        for (item in records.withStatus(SyncStatus.PENDING)) {
            if (send(item) == SendOutcome.RETRY) retryLater = true
        }
        return retryLater
    }

    private suspend fun send(item: PendingRecord): SendOutcome {
        records.update(item.copy(status = SyncStatus.SENDING, updatedAt = System.currentTimeMillis()))
        val attempts = item.attempts + 1
        return try {
            val body = json.decodeFromString(NewRecordDto.serializer(), item.payload)
            api.addRecord(item.farmId, body)
            records.update(item.copy(status = SyncStatus.SENT, attempts = attempts, lastError = null, updatedAt = System.currentTimeMillis()))
            SendOutcome.DONE
        } catch (e: HttpException) {
            val code = e.code()
            when {
                // Not signed in (or the session ended). Keep it; it is sent after signing in again.
                code == 401 -> {
                    records.update(item.copy(status = SyncStatus.PENDING, attempts = attempts, lastError = "Sign in to send this record.", updatedAt = System.currentTimeMillis()))
                    SendOutcome.DONE
                }
                // The server does not accept it (for example the farm is not approved yet). Sending again will not help.
                code in 400..499 -> {
                    records.update(item.copy(status = SyncStatus.FAILED, attempts = attempts, lastError = "The server did not accept this record (error $code). Check the farm's status.", updatedAt = System.currentTimeMillis()))
                    SendOutcome.DONE
                }
                else -> retryOrFail(item, attempts, "The server is not available (error $code).")
            }
        } catch (e: IOException) {
            retryOrFail(item, attempts, "No connection. It will be sent when the phone is online.")
        }
    }

    private suspend fun retryOrFail(item: PendingRecord, attempts: Int, message: String): SendOutcome {
        val giveUp = attempts >= MAX_ATTEMPTS
        records.update(
            item.copy(
                status = if (giveUp) SyncStatus.FAILED else SyncStatus.PENDING,
                attempts = attempts,
                lastError = if (giveUp) "Could not send after $MAX_ATTEMPTS tries. Try again later." else message,
                updatedAt = System.currentTimeMillis(),
            ),
        )
        return if (giveUp) SendOutcome.DONE else SendOutcome.RETRY
    }

    private companion object {
        const val MAX_ATTEMPTS = 10
    }
}
