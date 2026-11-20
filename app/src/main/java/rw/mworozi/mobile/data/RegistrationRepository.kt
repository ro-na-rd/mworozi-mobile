package rw.mworozi.mobile.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import rw.mworozi.mobile.db.PendingRegistration
import rw.mworozi.mobile.db.PendingRegistrationDao
import rw.mworozi.mobile.db.SyncStatus
import rw.mworozi.mobile.data.LocationRepository
import rw.mworozi.mobile.net.CreateRegistrationDto
import rw.mworozi.mobile.net.MworoziApi
import rw.mworozi.mobile.net.QueuedRegistration
import rw.mworozi.mobile.net.SiteDto
import rw.mworozi.mobile.sync.SyncScheduler
import java.io.IOException
import java.util.UUID

/** Result of one send attempt, used by the sync worker to decide whether to retry later. */
enum class SendOutcome { DONE, RETRY }

/** A site's GPS point is not inside any known village. Sending again will not help until the location is fixed. */
class VillageNotFound(message: String) : Exception(message)

/**
 * Offline-first registration: a submission is saved in the local outbox first, then sent when the phone is online.
 */
class RegistrationRepository(
    private val dao: PendingRegistrationDao,
    private val api: MworoziApi,
    private val locations: LocationRepository,
    private val json: Json,
    private val context: Context,
) {
    /** Newest first, for the home screen. */
    fun observe(): Flow<List<PendingRegistration>> = dao.observeAll()

    /** Saves the registration in the outbox and asks for a sync. Works offline. */
    suspend fun enqueue(queued: QueuedRegistration, displayName: String) {
        val now = System.currentTimeMillis()
        dao.insert(
            PendingRegistration(
                id = UUID.randomUUID().toString(),
                displayName = displayName,
                category = queued.category,
                role = queued.role,
                payload = json.encodeToString(QueuedRegistration.serializer(), queued),
                status = SyncStatus.PENDING,
                attempts = 0,
                lastError = null,
                reference = null,
                createdAt = now,
                updatedAt = now,
            ),
        )
        SyncScheduler.enqueue(context)
    }

    /** Puts a FAILED item back in the queue after the person has fixed it, or to try again. */
    suspend fun requeue(id: String) {
        val item = dao.byId(id) ?: return
        if (item.status == SyncStatus.SENT) return
        dao.update(item.copy(status = SyncStatus.PENDING, attempts = 0, lastError = null, updatedAt = System.currentTimeMillis()))
        SyncScheduler.enqueue(context)
    }

    /** Items the queue still has to send. */
    suspend fun due(): List<PendingRegistration> = dao.withStatus(SyncStatus.PENDING)

    /**
     * If the app was stopped while a send was in progress, we do not know whether the server got it.
     * Such items are not sent again automatically.
     */
    suspend fun recoverInterrupted() {
        dao.withStatus(SyncStatus.SENDING).forEach { item ->
            dao.update(
                item.copy(
                    status = SyncStatus.NEEDS_CHECK,
                    lastError = "The app stopped while sending. Check the portal before sending again.",
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun send(item: PendingRegistration): SendOutcome {
        dao.update(item.copy(status = SyncStatus.SENDING, updatedAt = System.currentTimeMillis()))
        val attempts = item.attempts + 1
        return try {
            val request = toRequest(json.decodeFromString(QueuedRegistration.serializer(), item.payload))
            val result = api.createRegistration(request)
            dao.update(
                item.copy(
                    status = SyncStatus.SENT,
                    reference = result.reference,
                    lastError = null,
                    attempts = attempts,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            SendOutcome.DONE
        } catch (e: VillageNotFound) {
            dao.update(
                item.copy(
                    status = SyncStatus.FAILED,
                    attempts = attempts,
                    lastError = e.message,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            SendOutcome.DONE
        } catch (e: HttpException) {
            val code = e.code()
            when {
                // The person is already registered. Probably this exact registration went through before.
                code == 409 -> {
                    markNeedsCheck(item, attempts, "This person is already registered. Check the portal before sending again.")
                    SendOutcome.DONE
                }
                // The data was rejected. Sending it again will not help until it is fixed.
                code in 400..499 -> {
                    dao.update(
                        item.copy(
                            status = SyncStatus.FAILED,
                            attempts = attempts,
                            lastError = "The server rejected the registration (error $code). Check the details and try again.",
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                    SendOutcome.DONE
                }
                // Server trouble: keep it and retry later, up to a limit.
                else -> retryOrFail(item, attempts, "The server is not available (error $code).")
            }
        } catch (e: IOException) {
            retryOrFail(item, attempts, "No connection. It will be sent when the phone is online.")
        }
    }

    /** Fills in each site's village from its GPS point when the outbox did not have it (the phone was offline). */
    private suspend fun toRequest(queued: QueuedRegistration): CreateRegistrationDto {
        val sites = queued.sites.map { site ->
            val villageId = site.villageId
                ?: locations.villageAt(site.latitude, site.longitude)?.village?.id
                ?: throw VillageNotFound("No village was found at the GPS point of \"${site.name}\". Move the point and send again.")
            SiteDto(
                name = site.name,
                villageId = villageId,
                upi = site.upi,
                latitude = site.latitude,
                longitude = site.longitude,
                answers = site.answers,
            )
        }
        return CreateRegistrationDto(
            category = queued.category,
            role = queued.role,
            person = queued.person,
            membership = queued.membership,
            sites = sites,
            declaration = queued.declaration,
        )
    }

    private suspend fun markNeedsCheck(item: PendingRegistration, attempts: Int, message: String) {
        dao.update(
            item.copy(
                status = SyncStatus.NEEDS_CHECK,
                attempts = attempts,
                lastError = message,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    private suspend fun retryOrFail(item: PendingRegistration, attempts: Int, message: String): SendOutcome {
        val giveUp = attempts >= MAX_ATTEMPTS
        dao.update(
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
