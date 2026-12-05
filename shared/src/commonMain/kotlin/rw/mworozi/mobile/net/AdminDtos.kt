package rw.mworozi.mobile.net

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

// Reviewing registrations, for administrators and associations, as the live API documents them (GET /docs-json,
// tag "Admin members"). Dates are ISO-8601 strings. Every field has a default so a missing one never breaks a read.

/** GET /auth/me: who is signed in and the role in use. `adminRole` is null for a farmer. */
@Serializable
data class AuthMeDto(
    val id: String = "",
    val firstName: String = "",
    val lastName: String = "",
    /** SYSTEM_ADMIN, NATIONAL_ADMIN (e.g. RAB) or ASSOCIATION_ADMIN. Null for a farmer. */
    val adminRole: String? = null,
    val association: AdminAssociationDto? = null,
    val organisation: AdminOrganisationDto? = null,
    /** ADMIN, or for an association MEMBERSHIP, DATA_CLERK or VIEWER. */
    val access: String? = null,
    /** True until the administrator has chosen their own password (the first sign-in with an issued one). */
    val mustChangePassword: Boolean = false,
    /** Every role this person has (an administrator of two associations has two). */
    val roles: List<AuthRoleDto>? = null,
    /** The role in use: one of [roles]. */
    val activeRoleId: String? = null,
)

/** One of the signed-in person's roles, as GET /auth/me lists them. */
@Serializable
data class AuthRoleDto(
    val id: String = "",
    val adminRole: String? = null,
    val association: AdminAssociationDto? = null,
    val organisation: AdminOrganisationDto? = null,
    val access: String? = null,
)

/** Body of POST /auth/switch-role: the role to use from now on in this browser (or phone). */
@Serializable
data class SwitchRoleDto(val roleId: String)

/** GET /admin/association/overview: an association's dashboard, for its administrators. */
@Serializable
data class AssociationOverviewDto(
    val association: String = "",
    val category: String? = null,
    val membership: AssociationMembershipDto = AssociationMembershipDto(),
    val operations: List<OperationTileDto>? = null,
    val farms: List<AssociationFarmDto>? = null,
    /** e.g. "Pigs sold or slaughtered", and its unit, for the production trend of the last months. */
    val trendLabel: String? = null,
    val trendUnit: String? = null,
    val trend: List<TrendPointDto>? = null,
    val services: List<ServiceIndicatorDto>? = null,
    val districts: List<String>? = null,
    /** Every approved site of the members with a location, for GIS & mapping. */
    val locations: List<AssociationLocationDto>? = null,
)

@Serializable
data class TrendPointDto(val month: String = "", val value: Double = 0.0)

/** A service delivery indicator of the association dashboard: [pct] 0 to 100, null when there is nothing to count yet. */
@Serializable
data class ServiceIndicatorDto(val label: String = "", val pct: Int? = null, val detail: String? = null)

@Serializable
data class AssociationMembershipDto(
    val members: Int = 0,
    val newThisQuarter: Int = 0,
    val active: Int = 0,
    val activePct: Int = 0,
    val applicants: Int = 0,
    val pendingActivation: Int = 0,
)

@Serializable
data class OperationTileDto(
    val page: String? = null,
    val label: String = "",
    val value: String = "",
    val sub: String? = null,
)

/** One farm of the association's members, as the dashboard lists them. */
@Serializable
data class AssociationFarmDto(
    val siteId: String = "",
    val code: String? = null,
    val name: String = "",
    val owner: String? = null,
    val district: String? = null,
    val sector: String? = null,
    val size: String? = null,
    val production: String? = null,
    val animals: Int? = null,
    val animalsUnit: String? = null,
    val status: String? = null,
    val farmerId: String? = null,
    /** The farm's key figure, e.g. piglets born alive per sow per year, and its unit. */
    val kpi: Double? = null,
    val kpiUnit: String? = null,
)

/** A member's site with a recorded location (GIS & mapping on the dashboard): farms and businesses of every kind. */
@Serializable
data class AssociationLocationDto(
    val siteId: String = "",
    val code: String? = null,
    val name: String = "",
    val owner: String? = null,
    val role: String? = null,
    val roleTitle: String? = null,
    val production: String? = null,
    val district: String? = null,
    val sector: String? = null,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    /** ACTIVE, PENDING_ACTIVATION or SUSPENDED. */
    val status: String? = null,
)

/** GET /admin/association/anchors: an anchor farmer, an experienced member who supports others in their area. */
@Serializable
data class AnchorFarmerDto(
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
)

@Serializable
data class AnchorCandidateDto(
    val userId: String = "",
    val farmerId: String? = null,
    val name: String = "",
    val category: String? = null,
    val district: String? = null,
    val size: String? = null,
)

@Serializable
data class NewAnchorDto(
    val userId: String,
    val level: String,
    val areaIds: List<Int>,
)

@Serializable
data class AnchorScopeDto(
    val level: String,
    val areaIds: List<Int>,
)

@Serializable
data class AssociationVetRequestsDto(
    val requests: List<AssociationAskedRequestDto> = emptyList(),
    val needsVets: Int = 0,
    val open: Int = 0,
)

@Serializable
data class AssociationAskedRequestDto(
    val id: String = "",
    val code: String = "",
    val farm: AssociationRequestFarmDto? = null,
    val reason: String = "",
    val urgency: String = "",
    val preferredOn: String? = null,
    val details: String? = null,
    val askedAt: String? = null,
    val state: String = "",
    val proposals: List<AssociationVetProposalDto> = emptyList(),
    val chosenVet: String? = null,
    val vet: String? = null,
)

@Serializable
data class AssociationRequestFarmDto(
    val id: String = "",
    val code: String? = null,
    val name: String = "",
    val farmer: String? = null,
    val farmerPhone: String? = null,
    val sector: String? = null,
    val district: String? = null,
)

@Serializable
data class AssociationVetProposalDto(
    val vetId: String = "",
    val name: String = "",
    val phone: String? = null,
    val proposedAt: String? = null,
    val declined: Boolean = false,
)

@Serializable
data class AssociationVetCandidateDto(
    val id: String = "",
    val name: String = "",
    val phone: String? = null,
    val categoryName: String? = null,
    val status: String = "",
    val workload: Int = 0,
    val clients: Int = 0,
    val covers: String? = null,
    val distanceKm: Double? = null,
)

@Serializable
data class AssignAssociationVetDto(
    val vetIds: List<String>,
    val note: String = "",
)

@Serializable
data class AssociationTrainingDto(
    val id: String = "",
    val title: String = "",
    val valueChain: String = "",
    val topic: String = "",
    val heldOn: String = "",
    val place: String = "",
    val capacity: Int? = null,
    val registered: Int = 0,
)

@Serializable
data class NewAssociationTrainingDto(
    val title: String,
    val valueChain: String,
    val topic: String,
    val heldOn: String,
    val place: String,
    val capacity: Int? = null,
)

@Serializable
data class AssociationTrainingDetailDto(
    val training: AssociationTrainingDto,
    val registered: List<AssociationTraineeDto> = emptyList(),
    val cancelReason: String? = null,
)

@Serializable
data class AssociationTraineeDto(
    val userId: String = "",
    val name: String = "",
    val phone: String? = null,
    val district: String = "",
    val attended: Boolean = false,
)

@Serializable
data class AssociationTrainingMemberDto(
    val id: String = "",
    val name: String = "",
    val phone: String? = null,
    val category: String = "",
)

@Serializable
data class RegisterAssociationTrainingMembersDto(val userIds: List<String>)

@Serializable
data class RecordAssociationTrainingAttendanceDto(val attended: List<String>)

@Serializable
data class CancelAssociationTrainingDto(val reason: String)

@Serializable
data class AssociationCommunicationDto(
    val audiences: List<AssociationAudienceDto> = emptyList(),
    val messages: List<JsonObject> = emptyList(),
    val templates: List<AssociationMessageTemplateDto> = emptyList(),
    val sentToday: Int = 0,
    val perDay: Int = 0,
)

@Serializable
data class AssociationAudienceDto(
    val value: String = "",
    val label: String = "",
    val members: Int = 0,
)

@Serializable
data class AssociationMessageTemplateDto(
    val id: String = "",
    val name: String = "",
    val body: String = "",
    val used: Int = 0,
    val lastUsedAt: String? = null,
)

@Serializable
data class NewAssociationMessageDto(
    val title: String,
    val body: String,
    val references: List<String>,
)

@Serializable
data class AssociationServicesDto(
    val period: String = "",
    val kpis: List<AssociationServiceKpiDto> = emptyList(),
    val indicators: List<AssociationServiceIndicatorDto> = emptyList(),
    val charts: List<JsonObject> = emptyList(),
    val gaps: List<AssociationServiceGapDto> = emptyList(),
    val vets: List<AssociationServiceVetDto> = emptyList(),
    val requests: List<AssociationServiceRequestDto> = emptyList(),
    val trainings: List<AssociationServiceTrainingDto> = emptyList(),
)

@Serializable
data class AssociationServiceKpiDto(
    val label: String = "",
    val value: String = "",
    val sub: String? = null,
)

@Serializable
data class AssociationServiceIndicatorDto(
    val label: String = "",
    val pct: Int? = null,
    val detail: String? = null,
)

@Serializable
data class AssociationServiceGapDto(
    val category: String = "",
    val sector: String = "",
    val district: String = "",
    val area: String = "",
    val farms: Int = 0,
)

@Serializable
data class AssociationServiceVetDto(
    val id: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val categoryName: String? = null,
    val status: String = "",
    val licenceValidUntil: String? = null,
    val phone: String? = null,
)

@Serializable
data class PauseAssociationVetDto(
    val reason: String,
    val until: String? = null,
)

@Serializable
data class AddExistingAssociationVetDto(
    val identifier: String,
)

@Serializable
data class AssociationServiceRequestDto(
    val id: String = "",
    val code: String = "",
    val on: String? = null,
    val submitted: String? = null,
    val category: String = "",
    val sector: String? = null,
    val farm: String = "",
    val owner: String? = null,
    val member: String? = null,
    val district: String? = null,
    val area: String? = null,
    val service: String? = null,
    val reason: String? = null,
    val urgency: String? = null,
    val preferredOn: String? = null,
    val status: String = "",
    val provider: String? = null,
    val daysOpen: Int? = null,
    val uncovered: Boolean = false,
    val details: String? = null,
    val state: String? = null,
    val sentTo: List<String> = emptyList(),
    val outcome: String? = null,
)

@Serializable
data class AssociationServiceDispatchDto(
    val request: AssociationServiceRequestDto = AssociationServiceRequestDto(),
    val vets: List<AssociationServiceVetOptionDto> = emptyList(),
)

@Serializable
data class AssociationServiceVetOptionDto(
    val siteId: String = "",
    val name: String = "",
    val clinic: String? = null,
    val phone: String? = null,
    val sectors: String? = null,
    val servesSector: Boolean = false,
    val availability: String? = null,
    val until: String? = null,
    val note: String? = null,
    val openVisits: Int = 0,
    val sent: Boolean = false,
    val ownFarm: Boolean = false,
)

@Serializable
data class AssociationServiceSendDto(val providerSiteIds: List<String>)

@Serializable
data class AssociationServiceAssignDto(val providerSiteId: String)

@Serializable
data class AssociationServiceTrainingDto(
    val code: String = "",
    val on: String? = null,
    val kind: String = "",
    val title: String = "",
    val sector: String? = null,
    val organiser: String? = null,
    val district: String? = null,
    val registered: Int = 0,
    val attended: Int = 0,
    val status: String = "",
)

@Serializable
data class AssociationMaterialDto(
    val id: String = "",
    val title: String = "",
    val topic: String = "",
    val kind: String = "",
    val url: String = "",
)

@Serializable
data class ShareAssociationMaterialDto(val audience: String)

@Serializable
data class AdminReportRunDto(
    val id: String = "",
    val kind: String = "",
    val runDay: String = "",
    val startedAt: String? = null,
    val finishedAt: String? = null,
    val summary: List<AdminReportGenerationDto> = emptyList(),
    val error: String? = null,
    val by: String? = null,
)

@Serializable
data class AdminReportGenerationDto(
    val type: String = "",
    val period: String = "",
    val created: Int = 0,
    val revised: Int = 0,
    val unchanged: Int = 0,
    val locked: Int = 0,
)

@Serializable
data class GenerateAdminReportDto(
    val type: String,
    val period: String,
    val tell: Boolean = true,
)

@Serializable
data class MyNotificationsDto(
    val unread: Int = 0,
    val archived: Int = 0,
    val items: List<MyNotificationDto> = emptyList(),
)

@Serializable
data class MyNotificationDto(
    val id: String = "",
    val kind: String = "",
    val category: String = "",
    val title: String = "",
    val body: String = "",
    val link: String? = null,
    val read: Boolean = false,
    val createdAt: String = "",
    val archivedAt: String? = null,
)

@Serializable
data class AssociationUserDto(
    val userId: String = "",
    val invitationId: String? = null,
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val access: String = "",
    val role: String = "",
    val canDo: String = "",
    val lastActive: String? = null,
    val status: String = "",
    val you: Boolean = false,
)

@Serializable
data class NewAssociationUserDto(
    val firstName: String,
    val lastName: String,
    val phone: String,
    val email: String,
    val access: String,
)

@Serializable
data class ChangeAssociationAccessDto(val access: String)

/** Body of POST /admin/members/{reference}/reveal-national-id: the administrator's own password. */
@Serializable
data class RevealRequestDto(val password: String)

/** The full national ID, shown after the password is given. */
@Serializable
data class RevealedDto(val nationalId: String? = null)

/** The answer to adding one member: added, or the reasons it was not. */
/**
 * One member added by hand (the native Android admin screens; the shared app adds members through the import), as the import's columns. Dates are YYYY-MM-DD here; the server checks every field
 * with the same rules as an imported row.
 */
@Serializable
data class AddMemberDto(
    val firstName: String = "",
    val lastName: String = "",
    val phone: String = "",
    val nationalId: String = "",
    val district: String = "",
    val sector: String = "",
    val cell: String = "",
    val actorType: String = "",
    val village: String = "",
    val farmName: String = "",
    val sex: String = "",
    val dateOfBirth: String = "",
    val farmType: String = "",
    val email: String = "",
    val memberId: String = "",
)

@Serializable
data class ImportActivationDto(val name: String = "", val phone: String? = null, val email: String? = null, val link: String = "")

@Serializable
data class ImportResultDto(
    val added: Int = 0,
    val leftOut: Int = 0,
    val errors: Int = 0,
    val duplicates: Int = 0,
    val activations: List<ImportActivationDto> = emptyList(),
)

@Serializable
data class AssociationImportRowDto(
    val row: Int = 0,
    val name: String? = null,
    val phone: String? = null,
    val nationalId: String? = null,
    val district: String? = null,
    val sector: String? = null,
    val cell: String? = null,
    val actorType: String? = null,
    val check: String = "",
    val message: String? = null,
    val fields: List<String> = emptyList(),
)

@Serializable
data class AssociationImportCheckDto(
    val fileName: String? = null,
    val rows: Int = 0,
    val ready: Int = 0,
    val errors: Int = 0,
    val duplicates: Int = 0,
    val issues: List<AssociationImportRowDto> = emptyList(),
    val preview: List<AssociationImportRowDto> = emptyList(),
)

@Serializable
data class AssociationRecentImportDto(
    val fileName: String = "",
    val importedAt: String? = null,
    val by: String? = null,
    val rows: Int = 0,
    val added: Int = 0,
    val leftOut: Int = 0,
)

@Serializable
data class AssociationSettingOptionDto(
    val value: String = "",
    val label: String = "",
    val active: Boolean = true,
    val added: Boolean = false,
    val changed: Boolean = false,
    val labels: Map<String, String> = emptyMap(),
    val locked: Boolean = false,
    val colour: String? = null,
    val hint: String? = null,
)

@Serializable
data class AssociationSettingListDto(
    val name: String = "",
    val title: String = "",
    val description: String? = null,
    val fixed: Boolean = false,
    val colours: Boolean = false,
    val options: List<AssociationSettingOptionDto> = emptyList(),
)

@Serializable
data class AssociationSettingRuleDto(
    val name: String = "",
    val title: String = "",
    val description: String? = null,
    val unit: String? = null,
    val value: Double = 0.0,
    val defaultValue: Double = 0.0,
    val min: Double = 0.0,
    val max: Double = 0.0,
    val history: List<JsonObject> = emptyList(),
)

@Serializable
data class AssociationSettingsDto(
    val association: String = "",
    val lists: List<AssociationSettingListDto> = emptyList(),
    val rules: List<AssociationSettingRuleDto> = emptyList(),
)

@Serializable
data class NewAssociationSettingOptionDto(
    val label: String,
    val labels: Map<String, String> = emptyMap(),
    val colour: String? = null,
    val hint: String? = null,
)

@Serializable
data class ChangeAssociationSettingOptionDto(
    val label: String? = null,
    val active: Boolean? = null,
    val move: String? = null,
    val labels: Map<String, String>? = null,
    val colour: String? = null,
    val hint: String? = null,
)

@Serializable
data class ChangeAssociationSettingRuleDto(
    val value: Double,
    val reason: String,
)

/** Body of POST /auth/change-password. The new password: at least 12 characters, letters and a number. */
@Serializable
data class ChangePasswordDto(
    val currentPassword: String,
    val newPassword: String,
)

@Serializable
data class AdminAssociationDto(
    val code: String = "",
    val name: String = "",
    val shortName: String? = null,
    /** piggery, poultry or apiculture. */
    val category: String? = null,
)

@Serializable
data class AdminOrganisationDto(
    val code: String = "",
    val name: String = "",
    val shortName: String? = null,
)

/** One row of GET /admin/members. */
@Serializable
data class MemberDto(
    val reference: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val phone: String? = null,
    val category: String = "",
    val role: MemberRoleDto? = null,
    val association: MemberAssociationDto? = null,
    val associationName: String? = null,
    val memberId: String? = null,
    /** SUBMITTED, APPROVED or REJECTED. */
    val status: String = "",
    /** ASSOCIATION or RAB. */
    val approver: String? = null,
    val sites: Int = 0,
    /** Farms added after approval that wait for a decision. */
    val pendingSites: Int = 0,
    val district: String? = null,
    val submittedAt: String? = null,
    val decidedAt: String? = null,
    val decisionNote: String? = null,
    val areaAnchors: String? = null,
)

@Serializable
data class MemberRoleDto(
    val code: String = "",
    val title: String = "",
)

@Serializable
data class MemberAssociationDto(
    val code: String = "",
    val name: String = "",
)

/** GET /admin/members/{reference}: one registration in full, with its sites. */
@Serializable
data class MemberDetailDto(
    val reference: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val phone: String? = null,
    val category: String = "",
    val role: MemberRoleDto? = null,
    val association: MemberAssociationDto? = null,
    val associationName: String? = null,
    val memberId: String? = null,
    val status: String = "",
    /** ACTIVE, SUSPENDED or REMOVED association membership, when returned by the API. */
    val operational: String? = null,
    val approver: String? = null,
    val sites: Int = 0,
    val district: String? = null,
    val submittedAt: String? = null,
    val decidedAt: String? = null,
    val decisionNote: String? = null,
    val person: MemberPersonDto? = null,
    val rdbRegistered: Boolean = false,
    val tin: String? = null,
    val siteDetails: List<MemberSiteDto> = emptyList(),
    val areaAnchors: String? = null,
)

@Serializable
data class MemberPersonDto(
    val email: String? = null,
    val nationalId: String? = null,
    val gender: String? = null,
    val dateOfBirth: String? = null,
    val educationLevel: String? = null,
    val hasDisability: Boolean? = null,
)

@Serializable
data class MemberSiteDto(
    val id: String = "",
    val name: String = "",
    val upi: String? = null,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val location: SiteLocationDto? = null,
    val answers: List<SiteAnswerDto> = emptyList(),
    /** PENDING, APPROVED or REJECTED. A farm added after approval waits here. */
    val status: String = "",
    val decisionNote: String? = null,
    val addedAt: String? = null,
)

@Serializable
data class SiteLocationDto(
    val province: String? = null,
    val district: String? = null,
    val sector: String? = null,
    val cell: String? = null,
    val village: String? = null,
)

@Serializable
data class SiteAnswerDto(
    val key: String = "",
    val label: String = "",
    val value: String = "",
)

/** Body of reject calls. The API needs 3 to 500 characters: why, for the farmer. */
@Serializable
data class RejectMemberDto(
    val note: String,
)

@Serializable
data class OperationalChangeDto(
    val status: String,
    val reason: String? = null,
)

// ---------- the admin dashboard, a registration's records, invitations and administrators ----------

/** GET /admin/dashboard. PLATFORM for system administrators; ASSOCIATION numbers cover one association. */
@Serializable
data class DashboardDto(
    val scope: String = "",
    val association: AdminAssociationDto? = null,
    val users: DashUsersDto = DashUsersDto(),
    val registrations: DashRegistrationsDto = DashRegistrationsDto(),
    val invitations: DashInvitationsDto = DashInvitationsDto(),
    /** Platform only. */
    val associations: DashAssociationsDto? = null,
    /** Platform only: sign-ins in the last 24 hours. */
    val security: DashSecurityDto? = null,
)

@Serializable
data class DashSecurityDto(val signIns: Int = 0, val wrongPasswords: Int = 0)

@Serializable
data class DashUsersDto(val systemAdmins: Int = 0, val associationAdmins: Int = 0, val farmers: Int = 0)

@Serializable
data class DashRegistrationsDto(val submitted: Int = 0, val approved: Int = 0, val rejected: Int = 0)

@Serializable
data class DashInvitationsDto(val pending: Int = 0, val active: Int = 0, val expired: Int = 0, val revoked: Int = 0)

@Serializable
data class DashAssociationsDto(val active: Int = 0, val total: Int = 0)

/** GET /admin/members/{reference}/records: the member's account, farms and latest activity. Read only. */
@Serializable
data class MemberRecordsDto(
    val account: MemberAccountDto? = null,
    val farms: List<FarmRecordsDto> = emptyList(),
    val activity: List<ActivityDto> = emptyList(),
)

@Serializable
data class MemberAccountDto(
    val status: String? = null,
    val operational: String? = null,
    val lastSignInAt: String? = null,
    val emailVerified: Boolean = false,
    val twoStep: Boolean = false,
    val team: List<TeamMateDto> = emptyList(),
)

@Serializable
data class TeamMateDto(
    val name: String = "",
    val email: String? = null,
    val relationship: String? = null,
    val farm: String? = null,
    val status: String? = null,
)

@Serializable
data class FarmRecordsDto(
    val id: String = "",
    val code: String? = null,
    val name: String = "",
    val category: String? = null,
    val kind: String? = null,
    val status: String? = null,
    val location: String? = null,
    val lastRecordOn: String? = null,
    val stats: List<StatDto> = emptyList(),
    val tables: List<TableDto> = emptyList(),
)

@Serializable
data class StatDto(val label: String = "", val value: String = "", val sub: String? = null)

@Serializable
data class TableDto(
    val key: String = "",
    val title: String = "",
    val columns: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    val total: Int = 0,
)

@Serializable
data class ActivityDto(
    val on: String? = null,
    val farm: String? = null,
    val kind: String? = null,
    val text: String = "",
    val by: String? = null,
)

/** One row of GET /admin/invitations. */
@Serializable
data class InvitationDto(
    val id: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val email: String? = null,
    val phone: String? = null,
    /** SYSTEM_ADMIN, NATIONAL_ADMIN or ASSOCIATION_ADMIN. */
    val role: String? = null,
    val association: AdminAssociationDto? = null,
    val status: String? = null,
    val expiresAt: String? = null,
    val acceptedAt: String? = null,
)

/** One row of GET /admin/administrators (system administrators only). */
@Serializable
data class AdministratorDto(
    val id: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val email: String? = null,
    val phone: String? = null,
    /** PENDING, ACTIVE or SUSPENDED. */
    val status: String? = null,
    val lastSignInAt: String? = null,
    val roles: List<AdminRoleDto> = emptyList(),
)

@Serializable
data class AdminRoleDto(
    val adminRole: String? = null,
    val association: AdminAssociationDto? = null,
    val organisation: AdminOrganisationDto? = null,
    val access: String? = null,
)

/** One row of GET /admin/associations (system administrators): every association on the platform. */
@Serializable
data class AdminAssociationRowDto(
    val code: String = "",
    val name: String = "",
    val shortName: String? = null,
    /** poultry, piggery or apiculture. */
    val category: String = "",
    val members: Int = 0,
    val admins: Int = 0,
    val active: Boolean = true,
)

@Serializable
data class AddAdminAssociationDto(
    val name: String,
    val category: String,
    val shortName: String? = null,
    val code: String? = null,
    val sortOrder: Int? = null,
)

@Serializable
data class UpdateAdminAssociationDto(
    val name: String? = null,
    val category: String? = null,
    val shortName: String? = null,
    val sortOrder: Int? = null,
    val active: Boolean? = null,
)

/** GET /admin/association/sectors/{kind}: one list of the association's operations (broilers, slaughterhouses, beekeepers…). */
@Serializable
data class SectorPageDto(
    val kind: String = "",
    val title: String = "",
    val sub: String? = null,
    val columns: List<SectorColumnDto>? = null,
    val rows: List<SectorRowDto>? = null,
    val foot: String? = null,
)

@Serializable
data class SectorColumnDto(
    val key: String = "",
    val title: String = "",
    val num: Boolean = false,
)

@Serializable
data class SectorRowDto(
    val userId: String? = null,
    val reference: String? = null,
    val siteId: String? = null,
    val suspended: Boolean = false,
    val pendingActivation: Boolean = false,
    /** The values by column key: numbers, text, or null when not recorded. */
    val values: JsonObject = JsonObject(emptyMap()),
)

/** GET /admin/platform: the system administrator's dashboard on the web (administrators, what needs attention, the platform). */
@Serializable
data class PlatformOverviewDto(
    val administrators: PlatformAdministratorsDto = PlatformAdministratorsDto(),
    val invitations: PlatformInvitationsDto = PlatformInvitationsDto(),
    val coverage: PlatformCoverageDto = PlatformCoverageDto(),
    val vets: PlatformVetsDto = PlatformVetsDto(),
    val catalogue: PlatformCatalogueDto = PlatformCatalogueDto(),
    val accounts: PlatformAccountsDto = PlatformAccountsDto(),
)

@Serializable
data class PlatformAdministratorsDto(
    val system: Int = 0,
    val national: Int = 0,
    val association: Int = 0,
    val suspended: Int = 0,
    val neverSignedIn: Int = 0,
)

@Serializable
data class PlatformInvitationsDto(val pending: Int = 0, val expired: Int = 0)

@Serializable
data class CodeNameDto(val code: String = "", val name: String = "")

@Serializable
data class PlatformCoverageDto(
    val associations: Int = 0,
    val associationsActive: Int = 0,
    val associationsWithoutAdmin: List<CodeNameDto> = emptyList(),
    val organisationsActive: Int = 0,
    val organisationsWithoutAdmin: List<CodeNameDto> = emptyList(),
)

@Serializable
data class PlatformVetsDto(val active: Int = 0, val invited: Int = 0, val suspended: Int = 0, val licenceExpired: Int = 0)

@Serializable
data class PlatformCatalogueDto(val valueChains: Int = 0, val actorTypes: Int = 0)

@Serializable
data class PlatformAccountsDto(val farmersAndBusinesses: Int = 0, val signedInLast30Days: Int = 0)

/** One row of GET /admin/organisations: a national organisation (RAB, MINAGRI…). */
@Serializable
data class OrganisationRowDto(
    val code: String = "",
    val name: String = "",
    val shortName: String? = null,
    val description: String? = null,
    val people: Int = 0,
    val pending: Int = 0,
    val active: Boolean = true,
)
