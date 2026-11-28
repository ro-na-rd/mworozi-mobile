package rw.mworozi.mobile.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import rw.mworozi.mobile.db.CacheDao
import rw.mworozi.mobile.db.CacheEntry
import rw.mworozi.mobile.db.DecisionAction
import rw.mworozi.mobile.db.PendingDecision
import rw.mworozi.mobile.db.PendingDecisionDao
import rw.mworozi.mobile.db.SyncStatus
import rw.mworozi.mobile.net.AdministratorDto
import rw.mworozi.mobile.net.DashboardDto
import rw.mworozi.mobile.net.AddMemberDto
import rw.mworozi.mobile.net.RevealRequestDto
import rw.mworozi.mobile.net.RevealedDto
import rw.mworozi.mobile.net.ImportResultDto
import rw.mworozi.mobile.net.InvitationDto
import rw.mworozi.mobile.net.MemberRecordsDto
import rw.mworozi.mobile.net.MemberDetailDto
import rw.mworozi.mobile.net.MemberDto
import rw.mworozi.mobile.net.MworoziApi
import rw.mworozi.mobile.net.RejectMemberDto
import rw.mworozi.mobile.sync.SyncScheduler
import java.io.IOException
import java.util.UUID

/**
 * Registrations to review, for administrators and associations. The list and each registration are kept on the
 * phone after the last good answer, so they can be read offline. A decision (approve or reject) is saved on the
 * phone first and sent when there is a connection, the same way farm records are.
 */
class AdminRepository(
    private val api: MworoziApi,
    private val decisions: PendingDecisionDao,
    private val cache: CacheDao,
    private val json: Json,
    private val context: Context,
) {

    /** A load: the server's answer, or the last one saved here when the phone is offline. */
    data class Loaded<T>(val value: T, val fromCache: Boolean)

    /** Every decision made on this phone, newest first. */
    fun observeDecisions(): Flow<List<PendingDecision>> = decisions.observeAll()

    /** Registrations with a status (SUBMITTED to review, APPROVED, REJECTED), or all of them for null. */
    suspend fun loadMembers(status: String?): Loaded<List<MemberDto>> =
        load("admin:members:${status ?: "ALL"}", ListSerializer(MemberDto.serializer())) { api.adminMembers(status) }

    suspend fun loadMember(reference: String): Loaded<MemberDetailDto> =
        load("admin:member:$reference", MemberDetailDto.serializer()) { api.adminMember(reference) }

    /** The dashboard numbers, kept on the phone after the last good answer. */
    suspend fun loadDashboard(): Loaded<DashboardDto> =
        load("admin:dashboard", DashboardDto.serializer()) { api.dashboard() }

    /** A registration's account, farms and records. */
    suspend fun loadRecords(reference: String): Loaded<MemberRecordsDto> =
        load("admin:records:$reference", MemberRecordsDto.serializer()) { api.memberRecords(reference) }

    /** The full national ID, after the administrator's password. Needs a connection. */
    suspend fun revealNationalId(reference: String, password: String): retrofit2.Response<RevealedDto> =
        api.revealNationalId(reference, RevealRequestDto(password))

    /** Adds one member by hand. Needs a connection: the server checks the fields and creates the account. */
    suspend fun addMember(form: AddMemberDto, consent: Boolean): retrofit2.Response<ImportResultDto> =
        api.addMember(form, consent)

    suspend fun loadInvitations(): Loaded<List<InvitationDto>> =
        load("admin:invitations", ListSerializer(InvitationDto.serializer())) { api.invitations() }

    /**
     * An association's dashboard, kept on the phone per [scope]: a role chosen with switch-role, or "view:<code>" for
     * a system administrator looking into [association], read-only.
     */
    suspend fun loadAssociationOverview(
        scope: String,
        association: String? = null,
        months: Int = 12,
    ): Loaded<rw.mworozi.mobile.net.AssociationOverviewDto> =
        load("admin:overview:$scope:$months", rw.mworozi.mobile.net.AssociationOverviewDto.serializer()) {
            api.associationOverview(months = months, association = association)
        }

    /** The association's anchor farmers, kept per scope. */
    suspend fun loadAnchors(scope: String, association: String? = null): Loaded<List<rw.mworozi.mobile.net.AnchorFarmerDto>> =
        load(
            "admin:anchors:$scope",
            kotlinx.serialization.builtins.ListSerializer(rw.mworozi.mobile.net.AnchorFarmerDto.serializer()),
        ) { api.associationAnchors(association) }

    /** One list of an association's operations (an overview tile's page), kept per scope and list. */
    suspend fun loadSectorPage(scope: String, kind: String, association: String? = null): Loaded<rw.mworozi.mobile.net.SectorPageDto> =
        load("admin:sector:$scope:$kind", rw.mworozi.mobile.net.SectorPageDto.serializer()) { api.sectorPage(kind, association) }

    /** The system administrator's dashboard (GET /admin/platform), kept on the phone. */
    suspend fun loadPlatform(): Loaded<rw.mworozi.mobile.net.PlatformOverviewDto> =
        load("admin:platform", rw.mworozi.mobile.net.PlatformOverviewDto.serializer()) { api.platform() }

    /** The national organisations, kept on the phone. */
    suspend fun loadOrganisations(): Loaded<List<rw.mworozi.mobile.net.OrganisationRowDto>> =
        load("admin:organisations", ListSerializer(rw.mworozi.mobile.net.OrganisationRowDto.serializer())) { api.organisations() }

    /** Every association on the platform, for system administrators. */
    suspend fun loadAdminAssociations(): Loaded<List<rw.mworozi.mobile.net.AdminAssociationRowDto>> =
        load("admin:associations", ListSerializer(rw.mworozi.mobile.net.AdminAssociationRowDto.serializer())) { api.adminAssociations() }

    suspend fun loadAdministrators(): Loaded<List<AdministratorDto>> =
        load("admin:administrators", ListSerializer(AdministratorDto.serializer())) { api.administrators() }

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

    /**
     * Saves a decision in the outbox and asks for a sync. [siteId] is set for a farm added after approval; null for
     * the registration itself. Returns false, and saves nothing, when a decision on the same target is not sent yet.
     */
    suspend fun decide(
        reference: String,
        siteId: String?,
        action: String,
        note: String?,
        label: String,
    ): Boolean = lock.withLock {
        if (decisions.openCount(reference, siteId) > 0) return@withLock false
        val now = System.currentTimeMillis()
        decisions.insert(
            PendingDecision(
                id = UUID.randomUUID().toString(),
                reference = reference,
                siteId = siteId,
                action = action,
                label = label,
                note = note?.trim()?.ifEmpty { null },
                status = SyncStatus.PENDING,
                attempts = 0,
                lastError = null,
                createdAt = now,
                updatedAt = now,
            ),
        )
        SyncScheduler.enqueue(context)
        true
    }

    /** Takes a finished decision (sent, or refused by the server) off the list. */
    suspend fun dismiss(id: String) = decisions.deleteFinished(id)

    /** Asks for a sync now, e.g. after signing in, so decisions made while signed out are sent. */
    fun requestSync() = SyncScheduler.enqueue(context)

    /** If the app stopped while a decision was being sent, we do not know whether it arrived. Do not send it again blindly. */
    suspend fun recoverInterrupted() {
        decisions.withStatus(SyncStatus.SENDING).forEach { item ->
            decisions.update(
                item.copy(
                    status = SyncStatus.NEEDS_CHECK,
                    lastError = "The app stopped while sending. Check this registration before deciding again.",
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    /** Sends the waiting decisions. Returns true when some could not reach the server and should be tried later. */
    suspend fun sendPending(): Boolean {
        var retryLater = false
        for (item in decisions.withStatus(SyncStatus.PENDING)) {
            if (send(item) == SendOutcome.RETRY) retryLater = true
        }
        return retryLater
    }

    private suspend fun send(item: PendingDecision): SendOutcome {
        decisions.update(item.copy(status = SyncStatus.SENDING, updatedAt = System.currentTimeMillis()))
        val attempts = item.attempts + 1
        val response = try {
            val note = RejectMemberDto(item.note.orEmpty())
            when {
                item.siteId == null && item.action == DecisionAction.APPROVE -> api.approveMember(item.reference)
                item.siteId == null -> api.rejectMember(item.reference, note)
                item.action == DecisionAction.APPROVE -> api.approveSite(item.reference, item.siteId)
                else -> api.rejectSite(item.reference, item.siteId, note)
            }
        } catch (e: IOException) {
            return retry(item, attempts, "No connection. It will be sent when the phone is online.")
        }

        val code = response.code()
        response.body()?.close()
        response.errorBody()?.close()
        return when {
            response.isSuccessful -> finish(item, SyncStatus.SENT, attempts, null)
            // Not signed in (or the session ended). Keep it; it is sent after signing in again.
            code == 401 -> pause(item, attempts, "Sign in to send this decision.")
            // Someone else decided first, or this decision reached the server before a lost reply. Refresh to see it.
            code == 409 -> finish(item, SyncStatus.FAILED, attempts, "Already decided. Refresh the list to see its status.")
            code == 403 -> finish(item, SyncStatus.FAILED, attempts, "Your account cannot decide on this registration.")
            code == 404 -> finish(item, SyncStatus.FAILED, attempts, "This registration is not in your area, or no longer exists.")
            code in 400..499 -> finish(item, SyncStatus.FAILED, attempts, "The server did not accept this decision (error $code).")
            else -> retry(item, attempts, "The server is not available (error $code).")
        }
    }

    private suspend fun finish(item: PendingDecision, status: String, attempts: Int, error: String?): SendOutcome {
        decisions.update(item.copy(status = status, attempts = attempts, lastError = error, updatedAt = System.currentTimeMillis()))
        return SendOutcome.DONE
    }

    private suspend fun pause(item: PendingDecision, attempts: Int, message: String): SendOutcome {
        decisions.update(item.copy(status = SyncStatus.PENDING, attempts = attempts, lastError = message, updatedAt = System.currentTimeMillis()))
        return SendOutcome.DONE
    }

    private suspend fun retry(item: PendingDecision, attempts: Int, message: String): SendOutcome {
        val giveUp = attempts >= MAX_ATTEMPTS
        decisions.update(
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
        /** Makes "is this target already waiting?" and the insert one step, so a double tap saves one decision. */
        val lock = Mutex()
    }
}
