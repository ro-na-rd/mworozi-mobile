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
