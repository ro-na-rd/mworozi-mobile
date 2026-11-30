package rw.mworozi.mobile.data

import android.content.Context
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import rw.mworozi.mobile.sync.SyncWorker
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import rw.mworozi.mobile.db.PendingRegistration
import rw.mworozi.mobile.db.PendingRegistrationDao
import rw.mworozi.mobile.db.SyncStatus
import rw.mworozi.mobile.data.LocationRepository
import rw.mworozi.mobile.net.AddRegistrationDto
import rw.mworozi.mobile.net.CreateRegistrationDto
import rw.mworozi.mobile.net.PersonalDetailsDto
import rw.mworozi.mobile.net.QueuedSite
import rw.mworozi.mobile.net.MworoziApi
import rw.mworozi.mobile.net.QueuedRegistration
import rw.mworozi.mobile.net.SiteDto
import rw.mworozi.mobile.sync.SyncScheduler
import java.io.IOException
import java.util.UUID

/** Result of one send attempt, used by the sync worker to decide whether to retry later. */
enum class SendOutcome { DONE, RETRY }

/** What happened to a registration sent while the person waits on the review page. */
sealed interface SubmitResult {
    /** The server has it: it is with the association (or RAB) for approval. */
    data class Sent(val reference: String?) : SubmitResult

    /** No connection, or the server is down: it is kept on this phone and sent as soon as possible. */
    data object Saved : SubmitResult

    /** The server refused it, saying why (e.g. the phone number is already registered). Nothing is kept. */
    data class Refused(val reasons: List<String>) : SubmitResult
}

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

    /**
     * Saves the registration and sends it at once, so the person learns on the review page whether the server took
     * it. A refusal (the phone, email or national ID is already registered, or a detail is wrong) is answered there
     * with the server's reasons and nothing is kept, so they correct it and submit again; before, the app said
     * "submitted" and the refusal only showed later on the home list, while the association never received it.
     * Without a connection it stays saved and is sent later, as before.
     */
    suspend fun submit(queued: QueuedRegistration, displayName: String): SubmitResult {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        dao.insert(
            PendingRegistration(
                id = id,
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
        // Under the worker's lock, and to the end even if the person leaves the page meanwhile.
        val after = withContext(NonCancellable) {
            SyncWorker.SEND_LOCK.withLock {
                dao.byId(id)?.takeIf { it.status == SyncStatus.PENDING }?.let { item ->
                    try {
                        send(item)
                    } catch (e: Exception) {
                        // Anything unexpected: it stays saved and the worker sends it later.
                        dao.update(item.copy(status = SyncStatus.PENDING, updatedAt = System.currentTimeMillis()))
                    }
                }
                dao.byId(id)
            }
        }
        return when (after?.status) {
            SyncStatus.SENT -> SubmitResult.Sent(after.reference)
            SyncStatus.FAILED, SyncStatus.NEEDS_CHECK -> {
                dao.delete(id)
                SubmitResult.Refused(
                    after.lastError?.lines()?.filter { it.isNotBlank() }.orEmpty()
                        .ifEmpty { listOf("The server did not accept the registration. Check the details and try again.") },
                )
            }
            else -> {
                SyncScheduler.enqueue(context)
                SubmitResult.Saved
            }
        }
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
            val queued = json.decodeFromString(QueuedRegistration.serializer(), item.payload)
            val result = if (queued.addToAccount) {
                api.addRegistration(toAddRequest(queued))
            } else {
                api.createRegistration(toRequest(queued))
            }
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
                // Not signed in (for another registration on an account). Keep it; it is sent after signing in.
                code == 401 -> {
                    dao.update(
                        item.copy(
                            status = SyncStatus.PENDING,
                            attempts = attempts,
                            lastError = "Sign in to send this registration.",
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                    SendOutcome.DONE
                }
                // The person is already registered. Probably this exact registration went through before.
                // The server says what is already registered (e.g. "Someone is already registered with this phone number.").
                code == 409 -> {
                    markNeedsCheck(
                        item,
                        attempts,
                        serverReasons(e.response()?.errorBody()?.string())
                            ?: "This person is already registered. Check the portal before sending again.",
                    )
                    SendOutcome.DONE
                }
                // The data was rejected. Sending it again will not help until it is fixed.
                code in 400..499 -> {
                    // The server says which fields are wrong (e.g. "person.phone: …"); show those, so the fix is clear.
                    val reasons = serverReasons(e.response()?.errorBody()?.string())
                    dao.update(
                        item.copy(
                            status = SyncStatus.FAILED,
                            attempts = attempts,
                            lastError = reasons ?: "The server rejected the registration (error $code). Check the details and try again.",
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                    SendOutcome.DONE
                }
                // Server trouble: keep it and retry later, up to a limit.
                else -> retryOrFail(item, attempts, "The server is not available (error $code).")
            }
        } catch (e: IOException) {
            retryOrFail(item, attempts, "Saved on this phone. It will be sent when there is a connection.")
        }
    }

    /**
     * The server's reasons for a rejected registration, one per line, as the form would show them:
     * "sites[0].villageId: …" becomes "Farm 1 · Village: …". Null when the answer has no readable reasons.
     */
    private fun serverReasons(body: String?): String? = try {
        val messages = (Json.parseToJsonElement(body.orEmpty()) as? kotlinx.serialization.json.JsonObject)?.get("message")
        val lines = when (messages) {
            is kotlinx.serialization.json.JsonArray -> messages.map { it.toString().trim('"') }
            is kotlinx.serialization.json.JsonPrimitive -> listOf(messages.content)
            else -> emptyList()
        }
        lines.map { line ->
            val field = line.substringBefore(": ", "")
            val text = line.substringAfter(": ", line)
            if (field.isBlank()) text else "${humanField(field)}: $text"
        }.filter { it.isNotBlank() }.joinToString("\n").ifBlank { null }
    } catch (e: Exception) {
        null
    }

    /** "sites[0].villageId" → "Farm 1 · village"; "person.phone" → "Phone". Unknown fields keep their name. */
    private fun humanField(field: String): String {
        val site = Regex("sites\\[(\\d+)\\]\\.(.+)").find(field)
        if (site != null) return "Farm ${site.groupValues[1].toInt() + 1} · ${humanField(site.groupValues[2])}"
        return when (field.substringAfterLast('.')) {
            "phone" -> "Phone"
            "email" -> "Email"
            "nationalId" -> "National ID"
            "password" -> "Password"
            "firstName" -> "First name"
            "lastName" -> "Last name"
            "villageId" -> "Village"
            "latitude", "longitude" -> "GPS point"
            "tin" -> "TIN"
            "association" -> "Association"
            "associationMemberId" -> "Member ID"
            "memberCheckToken" -> "Member check"
            "dateOfBirth" -> "Date of birth"
            "educationLevel" -> "Education level"
            "hasDisability" -> "Disability question"
            "gender" -> "Gender"
            else -> field
        }
    }

    /** Fills in each site's village from its GPS point when the outbox did not have it (the phone was offline). */
    private suspend fun toRequest(queued: QueuedRegistration): CreateRegistrationDto =
        CreateRegistrationDto(
            category = queued.category,
            role = queued.role,
            person = queued.person,
            membership = queued.membership,
            sites = toSites(queued),
            dataManagers = queued.dataManagers,
            declaration = queued.declaration,
            language = queued.language,
        )

    private suspend fun toAddRequest(queued: QueuedRegistration): AddRegistrationDto {
        val p = queued.person
        return AddRegistrationDto(
            category = queued.category,
            role = queued.role,
            // Only the personal details the account does not have yet. Farmers only.
            person = p.nationalId?.let { _ ->
                PersonalDetailsDto(p.nationalId, p.gender, p.dateOfBirth, p.educationLevel, p.hasDisability)
            },
            membership = queued.membership,
            sites = toSites(queued),
            dataManagers = queued.dataManagers,
            declaration = queued.declaration,
        )
    }

    private suspend fun toSites(queued: QueuedRegistration): List<SiteDto> =
        queued.sites.map { site ->
            val villageId = site.villageId ?: villageFromGps(site)
            SiteDto(
                name = site.name,
                villageId = villageId,
                upi = site.upi,
                latitude = site.latitude,
                longitude = site.longitude,
                answers = site.answers,
            )
        }

    /**
     * Finds the village from the site's GPS point. Needs the server. The farmer can avoid this by choosing the
     * village from the list, which works offline.
     */
    private suspend fun villageFromGps(site: QueuedSite): Int {
        val match = try {
            locations.villageAt(site.latitude, site.longitude)
        } catch (e: HttpException) {
            if (e.code() == 404) {
                throw VillageNotFound(
                    "The GPS point of \"${site.name}\" is not inside Rwanda. Choose the village from the list, or move the point, then send again.",
                )
            }
            throw e
        }
        return match?.village?.id
            ?: throw VillageNotFound("No village was found at the GPS point of \"${site.name}\". Choose the village from the list, then send again.")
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
