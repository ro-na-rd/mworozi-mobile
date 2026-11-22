package rw.mworozi.mobile.net

import kotlinx.serialization.Serializable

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
)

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
