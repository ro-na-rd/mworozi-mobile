package rw.mworozi.mobile.net

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

// The association portal's remaining pages, as the live API returns them: veterinarians (AssociationVetsController,
// AssociationVetRequestsController, VetFarmAssignmentsController), a member's farms and records, anchor farmers' work and
// concerns, analytics and the value-chain lists. Every field has a default, so a missing or null one never fails a read.

// ---------- veterinarians ----------

/** An area a vet works in: a district, sector, cell or village. */
@Serializable
data class VetAreaDto(
    val id: Int = 0,
    val name: String = "",
    /** DISTRICT, SECTOR, CELL or VILLAGE. */
    val level: String? = null,
    val within: String? = null,
    val district: String? = null,
)

@Serializable
data class VetValueChainDto(val code: String = "", val name: String = "")

/** An association a vet asked to work with, and its answer. */
@Serializable
data class VetAssociationDto(
    val code: String = "",
    val name: String = "",
    val category: String? = null,
    val categoryName: String? = null,
    /** PENDING, APPROVED or REJECTED. */
    val status: String = "",
    val note: String? = null,
    val requestedAt: String? = null,
    val decidedAt: String? = null,
    val decidedBy: String? = null,
    val paused: Boolean = false,
    val pausedAt: String? = null,
    val pausedUntil: String? = null,
    val pauseReason: String? = null,
    val pausedBy: String? = null,
)

@Serializable
data class AssociationVetDto(
    val id: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val phone: String? = null,
    val email: String? = null,
    val nationalId: String? = null,
    val category: String = "",
    val categoryName: String? = null,
    val licenceNumber: String? = null,
    val licenceValidUntil: String? = null,
    val licenceStatus: String? = null,
    val licenceExpired: Boolean = false,
    /** MANDATE_COMPANY, GOVERNMENT, PRIVATE_PRACTICE or ASSOCIATION. */
    val worksFor: String? = null,
    val employer: String? = null,
    val specialisation: String? = null,
    val yearsOfExperience: Int? = null,
    val areas: List<VetAreaDto> = emptyList(),
    val valueChains: List<VetValueChainDto> = emptyList(),
    /** ADMIN, SELF or ASSOCIATION. */
    val source: String? = null,
    val addedBy: String? = null,
    val associations: List<VetAssociationDto> = emptyList(),
    /** INVITED, ACTIVE or SUSPENDED. */
    val status: String = "",
    val photo: String? = null,
    val createdAt: String? = null,
)

/** GET /admin/association/vets (a list) and /vets/{id}: the vet and their request to the association. */
@Serializable
data class AssociationVetRequestDto(
    val vet: AssociationVetDto = AssociationVetDto(),
    val request: VetAssociationDto = VetAssociationDto(),
)

@Serializable
data class VetInvitationDto(val link: String = "", val expiresAt: String? = null)

/** POST /admin/association/vets: the vet added, and their activation link (emailed, and given here once). */
@Serializable
data class VetAddedDto(
    val request: AssociationVetRequestDto = AssociationVetRequestDto(),
    val invitation: VetInvitationDto? = null,
)

/** Body of POST /admin/association/vets. `valueChains` is not used for an association. */
@Serializable
data class NewAssociationVetDto(
    val firstName: String,
    val lastName: String,
    val phone: String,
    val email: String,
    val nationalId: String? = null,
    val category: String,
    val licenceNumber: String? = null,
    val licenceValidUntil: String? = null,
    val worksFor: String,
    val employer: String? = null,
    val specialisation: String? = null,
    val yearsOfExperience: Int? = null,
    val areaIds: List<Int>,
)

/** GET /vet-categories. */
@Serializable
data class VetCategoryDto(
    val code: String = "",
    val name: String = "",
    val requiresLicence: Boolean = false,
    val active: Boolean = true,
)

@Serializable
data class VetWorkingHoursDto(val weekday: Int = 0, val from: String = "", val to: String = "")

/** A vet's status now: AVAILABLE, BUSY or AWAY, where it comes from, and their workload. */
@Serializable
data class VetNowDto(
    val status: String = "",
    val statusFrom: String? = null,
    val statusNote: String? = null,
    val statusUntil: String? = null,
    val inWorkingHours: Boolean = false,
    val openRequests: Int = 0,
    val bookings: Int = 0,
    val hours: List<VetWorkingHoursDto> = emptyList(),
)

@Serializable
data class VetFiguresDto(
    val days: Int = 90,
    val visits: Int = 0,
    val farms: Int = 0,
    val asked: Int = 0,
    val accepted: Int = 0,
    val declined: Int = 0,
    val unanswered: Int = 0,
    val acceptMinutes: Int? = null,
    val rating: Double? = null,
    val ratings: Int = 0,
)

/** A member farmer's request still with the vet. state: TO_ANSWER, BOOKED, NO_DAY, PLANNED or UNDER_WAY. */
@Serializable
data class VetOpenJobDto(
    val id: String = "",
    val code: String = "",
    val farmId: String? = null,
    val farm: String = "",
    val farmer: String? = null,
    val farmerPhone: String? = null,
    val reason: String = "",
    val state: String = "",
    val plannedOn: String? = null,
    val plannedAt: String? = null,
    val slotStart: String? = null,
    val urgency: String? = null,
    val since: String? = null,
)

@Serializable
data class VetRatingDto(
    val code: String = "",
    val farm: String = "",
    val farmer: String? = null,
    val stars: Int = 0,
    val note: String? = null,
    val on: String? = null,
)

@Serializable
data class VetCoverageDto(val near: Int = 0, val inside: Int = 0, val total: Int = 0)

/** GET /admin/association/vets/{id}/work. */
@Serializable
data class VetWorkDto(
    val now: VetNowDto? = null,
    val figures: VetFiguresDto = VetFiguresDto(),
    val open: List<VetOpenJobDto> = emptyList(),
    val reports: List<VetReportRowDto> = emptyList(),
    val ratings: List<VetRatingDto> = emptyList(),
    val coverage: VetCoverageDto = VetCoverageDto(),
)

/** What the vet wrote when they finished a visit. */
@Serializable
data class VisitReportDto(
    val findings: String = "",
    val diagnosis: String? = null,
    val treatment: String? = null,
    val advice: String? = null,
    val animals: Int? = null,
    val vaccinations: Int? = null,
    val followUpOn: String? = null,
    val followUpCode: String? = null,
    val completedAt: String = "",
)

/** A finished vet visit of a member farm, with its report. */
@Serializable
data class VetReportRowDto(
    val id: String = "",
    val code: String = "",
    val farmId: String? = null,
    val farmCode: String? = null,
    val farm: String = "",
    val farmer: String? = null,
    val place: String? = null,
    val reason: String = "",
    val details: String? = null,
    val vet: String? = null,
    val ourVet: Boolean = false,
    val report: VisitReportDto = VisitReportDto(),
)

/** GET /admin/association/vet-reports. */
@Serializable
data class VetReportsDto(
    val reports: List<VetReportRowDto> = emptyList(),
    val total: Int = 0,
    val from: String? = null,
    val to: String? = null,
)

/** GET /admin/association/vet-reports/{requestId}/report: the visit as its report document. */
@Serializable
data class VisitReportDocDto(
    val code: String = "",
    val reason: String = "",
    val urgency: String? = null,
    val askedAt: String? = null,
    val details: String? = null,
    val farm: String = "",
    val farmCode: String? = null,
    val place: String? = null,
    val farmer: String? = null,
    val farmerPhone: String? = null,
    val vet: String? = null,
    val vetCategory: String? = null,
    val licence: String? = null,
    val worksFor: String? = null,
    val employer: String? = null,
    val vetPhone: String? = null,
    val visitedOn: String? = null,
    val visitedAt: String? = null,
    val startedAt: String? = null,
    val completedAt: String? = null,
    val findings: String? = null,
    val diagnosis: String? = null,
    val treatment: String? = null,
    val advice: String? = null,
    val animals: Int? = null,
    val vaccinations: Int? = null,
    val followUpOn: String? = null,
    val followUpCode: String? = null,
)

// ---------- the vets assigned to a member's farms ----------

@Serializable
data class MemberFarmDto(
    val id: String = "",
    val code: String? = null,
    val name: String = "",
    val farmer: String? = null,
    val farmerPhone: String? = null,
    val sector: String? = null,
    val district: String? = null,
)

@Serializable
data class AssignedFarmVetDto(
    /** The assignment, to end it. */
    val id: String = "",
    val vetId: String = "",
    val name: String = "",
    val phone: String? = null,
    val categoryName: String? = null,
    /** Approved and not paused: offered to the farmer. */
    val offered: Boolean = true,
    /** INSIDE or DISTRICT. */
    val covers: String? = null,
    val distanceKm: Double? = null,
    val assignedAt: String? = null,
    val assignedBy: String? = null,
)

/** GET /admin/association/members/{reference}/vets: one farm and the vets assigned to it. */
@Serializable
data class FarmVetsDto(
    val farm: MemberFarmDto = MemberFarmDto(),
    val vets: List<AssignedFarmVetDto> = emptyList(),
)

/** One of the association's vets, live (status now, workload, how far from the farm). */
@Serializable
data class VetAvailabilityDto(
    val id: String = "",
    val name: String = "",
    val photo: String? = null,
    val phone: String? = null,
    val category: String? = null,
    val categoryName: String? = null,
    val status: String = "",
    val statusFrom: String? = null,
    val statusNote: String? = null,
    val statusUntil: String? = null,
    val inWorkingHours: Boolean = false,
    val hours: List<VetWorkingHoursDto> = emptyList(),
    val areas: List<VetAreaDto> = emptyList(),
    val openRequests: Int = 0,
    val bookings: Int = 0,
    val workload: Int = 0,
    val clients: Int = 0,
    val farmsCovered: Int? = null,
    val covers: String? = null,
    val distanceKm: Double? = null,
)

@Serializable
data class AssignFarmVetDto(val farmId: String, val vetId: String)

// ---------- a member, for the association ----------

/** What an anchor farmer decided: FORWARDED (sent on to the association) or REJECTED. */
@Serializable
data class AnchorReviewDto(
    val decision: String? = null,
    val by: String? = null,
    val note: String? = null,
    val at: String? = null,
)

@Serializable
data class HistoryEntryDto(
    val on: String? = null,
    val by: String? = null,
    val event: String? = null,
    val detail: String? = null,
)

@Serializable
data class AreaAnchorDto(val name: String = "", val phone: String? = null)

@Serializable
data class AssociationMemberSiteDto(
    val id: String = "",
    val name: String = "",
    val upi: String? = null,
    val location: SiteLocationDto? = null,
    val answers: List<SiteAnswerDto> = emptyList(),
    /** PENDING, APPROVED or REJECTED. */
    val status: String = "",
    val decisionNote: String? = null,
    val anchorReview: AnchorReviewDto? = null,
    val areaAnchors: String? = null,
    val history: List<HistoryEntryDto> = emptyList(),
    val anchors: List<AreaAnchorDto> = emptyList(),
    val addedAt: String? = null,
)

@Serializable
data class RemovedSiteDto(
    val id: String = "",
    val name: String = "",
    val place: String? = null,
    val status: String? = null,
    val decisionNote: String? = null,
    val addedAt: String? = null,
    val removedAt: String? = null,
)

/** GET /admin/members/{reference}, with what the association needs beyond MemberDetailDto. */
@Serializable
data class AssociationMemberDetailDto(
    val reference: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val status: String = "",
    val role: MemberRoleDto? = null,
    val association: MemberAssociationDto? = null,
    val decidedAt: String? = null,
    val decisionNote: String? = null,
    val anchorReview: AnchorReviewDto? = null,
    val areaAnchors: String? = null,
    val siteDetails: List<AssociationMemberSiteDto> = emptyList(),
    val removedSites: List<RemovedSiteDto> = emptyList(),
)

@Serializable
data class AssociationMemberAccountDto(
    val userId: String? = null,
    /** PENDING (added by the association, not activated yet), ACTIVE or SUSPENDED. */
    val status: String? = null,
    val operational: String? = null,
    val anchor: Boolean = false,
    val createdAt: String? = null,
    val lastSignInAt: String? = null,
    val emailVerified: Boolean = false,
    val twoStep: Boolean = false,
    val team: List<TeamMateDto> = emptyList(),
    val history: List<HistoryEntryDto> = emptyList(),
)

/** GET /admin/members/{reference}/records, with the account's id and history. */
@Serializable
data class AssociationMemberRecordsDto(
    val account: AssociationMemberAccountDto? = null,
    val farms: List<FarmRecordsDto> = emptyList(),
    val activity: List<ActivityDto> = emptyList(),
)

/** POST /admin/association/members/{userId}/activation: the new link; emailed when [email] is set. */
@Serializable
data class MemberActivationDto(
    val name: String = "",
    val phone: String? = null,
    val email: String? = null,
    val link: String = "",
    val expiresAt: String? = null,
)

// ---------- anchor farmers ----------

@Serializable
data class AnchorAreaDto(val id: Int = 0, val name: String = "", val level: String? = null, val within: String? = null)

@Serializable
data class AnchorAreaScopeDto(val level: String? = null, val areas: List<AnchorAreaDto> = emptyList())

@Serializable
data class AnchorStatsDto(
    val farmers: Int = 0,
    val waiting: Int = 0,
    val forwarded: Int = 0,
    val rejected: Int = 0,
    val visits: Int = 0,
    val followUpsDue: Int = 0,
    val openFlags: Int = 0,
    val messages: Int = 0,
    val farmsWaiting: Int = 0,
)

/** GET /admin/association/anchors, with the area and figures the web shows. */
@Serializable
data class AssociationAnchorDto(
    val userId: String = "",
    val reference: String? = null,
    val farmerId: String? = null,
    val name: String = "",
    val phone: String? = null,
    val email: String? = null,
    val category: String? = null,
    val district: String? = null,
    val sector: String? = null,
    val farm: String? = null,
    val size: String? = null,
    /** ACTIVE or SUSPENDED. */
    val status: String? = null,
    val since: String? = null,
    val scope: AnchorAreaScopeDto = AnchorAreaScopeDto(),
    val stats: AnchorStatsDto = AnchorStatsDto(),
)

/** A registration an anchor farmer reviewed. */
@Serializable
data class AnchorReviewedMemberDto(
    val reference: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val phone: String? = null,
    val role: MemberRoleDto? = null,
    val status: String = "",
    val district: String? = null,
    val submittedAt: String? = null,
    val decidedAt: String? = null,
    val anchorReview: AnchorReviewDto? = null,
)

@Serializable
data class AnchorVisitDto(
    val id: String = "",
    val reference: String? = null,
    val farmer: String? = null,
    val visitedOn: String? = null,
    val purpose: String? = null,
    val notes: String? = null,
    val advice: String? = null,
    val followUpOn: String? = null,
    val followUpDone: Boolean = false,
    val by: String? = null,
    val createdAt: String? = null,
)

/** A concern an anchor farmer raised about a farmer: OPEN or RESOLVED. */
@Serializable
data class AnchorFlagDto(
    val id: String = "",
    val reference: String? = null,
    val farmer: String? = null,
    val reason: String = "",
    val details: String? = null,
    val status: String = "",
    val resolution: String? = null,
    val resolvedBy: String? = null,
    val resolvedAt: String? = null,
    val by: String? = null,
    val createdAt: String? = null,
)

@Serializable
data class AnchorMessageDto(
    val id: String = "",
    val title: String = "",
    val body: String = "",
    val recipients: Int = 0,
    val audience: String? = null,
    val createdAt: String? = null,
)

/** GET /admin/association/anchors/{userId}/work. */
@Serializable
data class AnchorWorkDto(
    val scope: AnchorAreaScopeDto = AnchorAreaScopeDto(),
    val stats: AnchorStatsDto = AnchorStatsDto(),
    val reviews: List<AnchorReviewedMemberDto> = emptyList(),
    val visits: List<AnchorVisitDto> = emptyList(),
    val flags: List<AnchorFlagDto> = emptyList(),
    val messages: List<AnchorMessageDto> = emptyList(),
)

@Serializable
data class ResolveFlagDto(val note: String)

// ---------- analytics ----------

@Serializable
data class AnalyticsBarDto(val label: String = "", val value: Double = 0.0)

@Serializable
data class AnalyticsChartDto(
    val key: String = "",
    val title: String = "",
    val meta: String? = null,
    val unit: String? = null,
    val bars: List<AnalyticsBarDto> = emptyList(),
    val note: String? = null,
)

@Serializable
data class AnalyticsKpiDto(val label: String = "", val value: String = "", val sub: String? = null)

@Serializable
data class ActorTypeDto(val role: String = "", val title: String = "")

/** GET /admin/association/analytics. */
@Serializable
data class AssociationAnalyticsDto(
    val months: Int = 12,
    val district: String? = null,
    val actor: String? = null,
    val districts: List<String> = emptyList(),
    val actors: List<ActorTypeDto> = emptyList(),
    val kpis: List<AnalyticsKpiDto> = emptyList(),
    val charts: List<AnalyticsChartDto> = emptyList(),
)

// ---------- value-chain lists ----------

@Serializable
data class OperationsColumnDto(
    val key: String = "",
    val title: String = "",
    val num: Boolean = false,
    val mono: Boolean = false,
    /** The key of a second, muted line under the value. */
    val sub: String? = null,
)

@Serializable
data class OperationsFilterDto(val key: String = "", val label: String = "")

@Serializable
data class OperationsRowDto(
    val userId: String? = null,
    val reference: String? = null,
    val siteId: String? = null,
    val suspended: Boolean = false,
    val pendingActivation: Boolean = false,
    val photo: String? = null,
    val values: JsonObject = JsonObject(emptyMap()),
)

/** GET /admin/association/sectors/{kind}, with its filters. */
@Serializable
data class AssociationOperationsDto(
    val kind: String = "",
    val title: String = "",
    val sub: String? = null,
    val columns: List<OperationsColumnDto> = emptyList(),
    val filters: List<OperationsFilterDto> = emptyList(),
    val rows: List<OperationsRowDto> = emptyList(),
    val foot: String? = null,
)

@Serializable
data class ProviderSectorDto(val id: Int = 0, val name: String = "", val district: String? = null)

/** GET /admin/association/providers/{siteId}/sectors: the sectors a veterinary provider serves. */
@Serializable
data class ProviderSectorsDto(
    val siteId: String = "",
    val name: String = "",
    val sectors: List<ProviderSectorDto> = emptyList(),
    /** Not set by the association: the sector of the provider's registered site. */
    val isDefault: Boolean = false,
)

@Serializable
data class ProviderSectorIdsDto(val sectorIds: List<Int>)
