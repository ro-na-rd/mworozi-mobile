package rw.mworozi.mobile.net

import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLPath
import kotlinx.serialization.Serializable

// A farmer's second view, when their association also made them an anchor farmer: the area given to them, its
// registrations waiting for review, its approved farmers, the visits they log, the concerns ("flags") they raise
// and the messages they send to the area's farmers. Live routes, all under /me/anchor (see mworozi-frontend's
// hooks/use-anchor.ts, the ground truth for these shapes).
//
// Several shapes here are exactly what the association's own anchor-management screens already use, so this file
// reuses those DTOs instead of duplicating them: AnchorStatsDto, AnchorAreaDto, AnchorAreaScopeDto (TS AnchorScope),
// AnchorVisitDto (TS Visit), AnchorFlagDto (TS Flag), AnchorMessageDto (TS AnchorMessage), MemberDto (TS Member),
// MemberDetailDto (TS MemberDetail) and MemberRecordsDto (TS MemberRecords) — see AssociationExtrasDtos.kt and
// AdminDtos.kt. Field names and defaults match, field for field.

/** GET /me/anchor: one of the associations the signed-in person is an anchor farmer of. Empty list for most farmers. */
@Serializable
data class AnchorRoleDto(
    val association: String = "",
    val associationName: String = "",
    val category: String = "",
    /** ACTIVE or SUSPENDED. */
    val status: String = "",
    val scope: AnchorAreaScopeDto = AnchorAreaScopeDto(),
    val stats: AnchorStatsDto = AnchorStatsDto(),
    val since: String = "",
)

/** GET /me/anchor/overview: the anchor farmer's home for their area. */
@Serializable
data class AnchorOverviewDto(
    val role: AnchorRoleDto = AnchorRoleDto(),
    /** Registrations waiting for this anchor farmer's review. */
    val waiting: List<MemberDto> = emptyList(),
    /** Members with farms added after approval, in the area, waiting for review. */
    val farms: List<MemberDto> = emptyList(),
    val followUps: List<AnchorVisitDto> = emptyList(),
    val recentVisits: List<AnchorVisitDto> = emptyList(),
    val openFlags: List<AnchorFlagDto> = emptyList(),
    /** Purposes already used for a visit, offered again to save typing. */
    val purposes: List<String> = emptyList(),
    /** Reasons already used for a flag, offered again to save typing. */
    val reasons: List<String> = emptyList(),
)

/** One of GET /me/anchor/farmers: an approved member of the anchor farmer's area. */
@Serializable
data class AreaFarmerDto(
    val reference: String = "",
    val name: String = "",
    val phone: String = "",
    val role: String = "",
    val district: String? = null,
    val sector: String? = null,
    val farms: Int = 0,
    /** ACTIVE or SUSPENDED. */
    val operational: String = "",
    val memberSince: String? = null,
    val lastVisit: String? = null,
    val nextFollowUp: String? = null,
    val openFlags: Int = 0,
    /** Their photo's address under the API (PersonAvatar), or null without one. */
    val photo: String? = null,
)

/** GET /me/anchor/farmers/{reference}: one area farmer, with their records, visits and flags. */
@Serializable
data class AreaFarmerDetailDto(
    val member: MemberDetailDto = MemberDetailDto(),
    val records: MemberRecordsDto? = null,
    val visits: List<AnchorVisitDto> = emptyList(),
    val flags: List<AnchorFlagDto> = emptyList(),
)

/** Body of the forward/reject calls: a note is optional, trimmed, and dropped when blank. */
@Serializable
data class AnchorReviewNoteDto(val note: String? = null)

/** Body of POST /me/anchor/visits. */
@Serializable
data class NewAnchorVisitDto(
    val reference: String,
    val visitedOn: String,
    val purpose: String,
    val notes: String,
    val advice: String? = null,
    val followUpOn: String? = null,
)

/** Body of POST /me/anchor/flags. */
@Serializable
data class NewAnchorFlagDto(
    val reference: String,
    val reason: String,
    val details: String,
)

/** Body of POST /me/anchor/messages. Every area farmer when [references] is left out. */
@Serializable
data class NewAnchorMessageDto(
    val title: String,
    val body: String,
    val references: List<String>? = null,
)

/** The associations the signed-in person is an anchor farmer of; empty for most farmers. Use this to decide whether to show a "My anchor area" entry point at all. */
suspend fun MworoziHttpApi.anchorRoles(): List<AnchorRoleDto> = http.get(url("me/anchor")).body()

/** The anchor farmer's home for their area: its figures, what waits for review, follow-ups and open flags. */
suspend fun MworoziHttpApi.anchorOverview(): AnchorOverviewDto = http.get(url("me/anchor/overview")).body()

/** [status] is WAITING, FORWARDED, DECIDED or FARMS (members with farms added after approval); null for all. */
suspend fun MworoziHttpApi.anchorApplications(status: String? = null, query: String? = null): List<MemberDto> =
    http.get(url("me/anchor/applications")) {
        status?.let { parameter("status", it) }
        query?.trim()?.takeIf { it.isNotBlank() }?.let { parameter("q", it) }
    }.body()

/** One registration, in full, for the anchor farmer to decide on. */
suspend fun MworoziHttpApi.anchorApplication(reference: String): MemberDetailDto =
    http.get(url("me/anchor/applications/${reference.encodeURLPath()}")).body()

/** Sends a registration on to the association ([forward] true) or rejects it, with an optional note. */
suspend fun MworoziHttpApi.reviewAnchorApplication(reference: String, forward: Boolean, note: String? = null): MemberDto =
    http.post(url("me/anchor/applications/${reference.encodeURLPath()}/${if (forward) "forward" else "reject"}")) {
        contentType(ContentType.Application.Json)
        setBody(AnchorReviewNoteDto(note?.trim()?.ifBlank { null }))
    }.body()

/** Reviews a farm a member added after approval: forwards it to the association, or rejects it. */
suspend fun MworoziHttpApi.reviewAnchorFarm(reference: String, siteId: String, forward: Boolean, note: String? = null): MemberDetailDto =
    http.post(
        url("me/anchor/applications/${reference.encodeURLPath()}/farms/${siteId.encodeURLPath()}/${if (forward) "forward" else "reject"}"),
    ) {
        contentType(ContentType.Application.Json)
        setBody(AnchorReviewNoteDto(note?.trim()?.ifBlank { null }))
    }.body()

/** The approved members of the anchor farmer's area, optionally matching [query]. */
suspend fun MworoziHttpApi.areaFarmers(query: String? = null): List<AreaFarmerDto> =
    http.get(url("me/anchor/farmers")) {
        query?.trim()?.takeIf { it.isNotBlank() }?.let { parameter("q", it) }
    }.body()

/** One area farmer: their member record, farm records, visits and flags. */
suspend fun MworoziHttpApi.areaFarmer(reference: String): AreaFarmerDetailDto =
    http.get(url("me/anchor/farmers/${reference.encodeURLPath()}")).body()

/** The anchor farmer's visits. [filter] is ALL or DUE (follow-ups still due). */
suspend fun MworoziHttpApi.anchorVisits(filter: String = "ALL"): List<AnchorVisitDto> =
    http.get(url("me/anchor/visits")) { parameter("filter", filter) }.body()

/** Logs a home visit. */
suspend fun MworoziHttpApi.addAnchorVisit(body: NewAnchorVisitDto): AnchorVisitDto =
    http.post(url("me/anchor/visits")) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()

/** Marks a visit's follow-up as done. */
suspend fun MworoziHttpApi.anchorVisitFollowUpDone(visitId: String): AnchorVisitDto =
    http.post(url("me/anchor/visits/${visitId.encodeURLPath()}/done")).body()

/** The concerns the anchor farmer has raised about area farmers. */
suspend fun MworoziHttpApi.anchorFlags(): List<AnchorFlagDto> = http.get(url("me/anchor/flags")).body()

/** Raises a concern about an area farmer. */
suspend fun MworoziHttpApi.addAnchorFlag(body: NewAnchorFlagDto): AnchorFlagDto =
    http.post(url("me/anchor/flags")) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()

/** Messages the anchor farmer sent to the area's farmers. */
suspend fun MworoziHttpApi.anchorMessages(): List<AnchorMessageDto> = http.get(url("me/anchor/messages")).body()

/** Sends a message to the area's farmers (or only [NewAnchorMessageDto.references], when given). */
suspend fun MworoziHttpApi.sendAnchorMessage(body: NewAnchorMessageDto): AnchorMessageDto =
    http.post(url("me/anchor/messages")) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()
