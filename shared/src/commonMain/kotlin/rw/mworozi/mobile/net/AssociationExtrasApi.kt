package rw.mworozi.mobile.net

import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLPath

// The association portal's remaining calls, the same the web makes (hooks/use-vets.ts, hooks/use-association.ts).
// Every route here answers on the live server (checked with OPTIONS). Writes need a connection.

private fun seg(value: String): String = value.encodeURLPath()

// ---------- veterinarians ----------

/** The vets working with the association or who asked to: waiting first, then those answered. */
suspend fun MworoziHttpApi.associationVets(): List<AssociationVetRequestDto> =
    http.get(url("admin/association/vets")).body()

suspend fun MworoziHttpApi.associationVet(vetId: String): AssociationVetRequestDto =
    http.get(url("admin/association/vets/${seg(vetId)}")).body()

suspend fun MworoziHttpApi.associationVetWork(vetId: String): VetWorkDto =
    http.get(url("admin/association/vets/${seg(vetId)}/work")).body()

/** Adds a new vet; their activation link is emailed (and returned once). */
suspend fun MworoziHttpApi.addAssociationVet(body: NewAssociationVetDto): VetAddedDto =
    http.post(url("admin/association/vets")) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()

/** Adds a vet already on mworozi by phone, email or licence number. */
suspend fun MworoziHttpApi.addExistingAssociationVetFound(identifier: String): AssociationVetRequestDto =
    http.post(url("admin/association/vets/existing")) {
        contentType(ContentType.Application.Json)
        setBody(AddExistingAssociationVetDto(identifier))
    }.body()

suspend fun MworoziHttpApi.approveAssociationVet(vetId: String): AssociationVetRequestDto =
    http.post(url("admin/association/vets/${seg(vetId)}/approve")).body()

/** Turns a vet down (or removes one who works with the association), with the reason they are told. */
suspend fun MworoziHttpApi.rejectAssociationVet(vetId: String, note: String): AssociationVetRequestDto =
    http.post(url("admin/association/vets/${seg(vetId)}/reject")) {
        contentType(ContentType.Application.Json)
        setBody(RejectMemberDto(note))
    }.body()

/** The professional categories of vets. */
suspend fun MworoziHttpApi.vetCategories(): List<VetCategoryDto> = http.get(url("vet-categories")).body()

/** Vets' visit reports on the member farms, from [from] (yyyy-mm-dd; the last 90 days without it). */
suspend fun MworoziHttpApi.associationVetReports(from: String? = null, to: String? = null): VetReportsDto =
    http.get(url("admin/association/vet-reports")) {
        from?.let { parameter("from", it) }
        to?.let { parameter("to", it) }
    }.body()

suspend fun MworoziHttpApi.associationVetReport(requestId: String): VisitReportDocDto =
    http.get(url("admin/association/vet-reports/${seg(requestId)}/report")).body()

// ---------- vets assigned to a member's farms ----------

suspend fun MworoziHttpApi.memberFarmVets(reference: String): List<FarmVetsDto> =
    http.get(url("admin/association/members/${seg(reference)}/vets")).body()

suspend fun MworoziHttpApi.memberFarmVetCandidates(reference: String, farmId: String): List<VetAvailabilityDto> =
    http.get(url("admin/association/members/${seg(reference)}/vets/candidates")) {
        parameter("farm", farmId)
    }.body()

suspend fun MworoziHttpApi.assignMemberFarmVet(reference: String, farmId: String, vetId: String): List<FarmVetsDto> =
    http.post(url("admin/association/members/${seg(reference)}/vets")) {
        contentType(ContentType.Application.Json)
        setBody(AssignFarmVetDto(farmId, vetId))
    }.body()

suspend fun MworoziHttpApi.unassignMemberFarmVet(reference: String, assignmentId: String): List<FarmVetsDto> =
    http.delete(url("admin/association/members/${seg(reference)}/vets/${seg(assignmentId)}")).body()

// ---------- a member ----------

suspend fun MworoziHttpApi.associationMemberDetail(reference: String): AssociationMemberDetailDto =
    http.get(url("admin/members/${seg(reference)}")).body()

suspend fun MworoziHttpApi.associationMemberRecords(reference: String): AssociationMemberRecordsDto =
    http.get(url("admin/members/${seg(reference)}/records")).body()

/** Approves a farm added after the registration was approved. */
suspend fun MworoziHttpApi.approveMemberSite(reference: String, siteId: String) {
    http.post(url("admin/members/${seg(reference)}/sites/${seg(siteId)}/approve"))
}

/** Rejects a farm added after approval, with the reason the farmer is told (3 to 500 characters). */
suspend fun MworoziHttpApi.rejectMemberSite(reference: String, siteId: String, note: String) {
    http.post(url("admin/members/${seg(reference)}/sites/${seg(siteId)}/reject")) {
        contentType(ContentType.Application.Json)
        setBody(RejectMemberDto(note))
    }
}

/** A new activation link for a member who has not activated yet; earlier links stop working. */
suspend fun MworoziHttpApi.newMemberActivationLink(userId: String): MemberActivationDto =
    http.post(url("admin/association/members/${seg(userId)}/activation")).body()

// ---------- anchor farmers ----------

suspend fun MworoziHttpApi.associationAnchorList(): List<AssociationAnchorDto> =
    http.get(url("admin/association/anchors")).body()

suspend fun MworoziHttpApi.associationAnchorWork(userId: String): AnchorWorkDto =
    http.get(url("admin/association/anchors/${seg(userId)}/work")).body()

/** The concerns the anchor farmers raised. [status]: OPEN, RESOLVED, or null for all. */
suspend fun MworoziHttpApi.associationAnchorFlags(status: String? = null): List<AnchorFlagDto> =
    http.get(url("admin/association/anchors/flags")) {
        status?.let { parameter("status", it) }
    }.body()

/** Answers a concern; the anchor farmer is told. */
suspend fun MworoziHttpApi.resolveAssociationAnchorFlag(flagId: String, note: String): AnchorFlagDto =
    http.post(url("admin/association/anchors/flags/${seg(flagId)}/resolve")) {
        contentType(ContentType.Application.Json)
        setBody(ResolveFlagDto(note))
    }.body()

// ---------- analytics ----------

/** Trends for the members: [months] 6 or 12, a district and an actor type (role code). */
suspend fun MworoziHttpApi.associationAnalytics(months: Int, district: String?, actor: String?): AssociationAnalyticsDto =
    http.get(url("admin/association/analytics")) {
        parameter("months", months)
        district?.takeIf { it.isNotBlank() }?.let { parameter("district", it) }
        actor?.takeIf { it.isNotBlank() }?.let { parameter("actor", it) }
    }.body()

// ---------- value-chain lists ----------

suspend fun MworoziHttpApi.associationOperations(kind: String): AssociationOperationsDto =
    http.get(url("admin/association/sectors/${seg(kind)}")).body()

suspend fun MworoziHttpApi.providerSectors(siteId: String): ProviderSectorsDto =
    http.get(url("admin/association/providers/${seg(siteId)}/sectors")).body()

/** Sets the sectors a veterinary provider serves; an empty list goes back to their registered site's sector. */
suspend fun MworoziHttpApi.setProviderSectors(siteId: String, sectorIds: List<Int>): ProviderSectorsDto =
    http.put(url("admin/association/providers/${seg(siteId)}/sectors")) {
        contentType(ContentType.Application.Json)
        setBody(ProviderSectorIdsDto(sectorIds))
    }.body()
