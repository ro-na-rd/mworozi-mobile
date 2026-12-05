package rw.mworozi.mobile.net

import kotlinx.serialization.Serializable

// The system administrator's platform settings, as the backend writes them (AdministratorsController,
// OrganisationsService, CategoryDtos, VetDtos, VetCategoriesService). Every field read from the server has a default,
// so a missing or null field never stops a list from loading. Request bodies leave out what is null.
//
// Already in AdminDtos.kt and reused here: AdministratorDto (GET /admin/administrators) and OrganisationRowDto
// (GET /admin/organisations).

// ---------- administrators ----------

/** Body of POST /admin/administrators/{id}/associations: the association they administer too. */
@Serializable
data class SystemAddAssociationDto(val association: String)

/** Body of POST /admin/administrators/{id}/organisations: a national role, ADMIN or VIEWER. */
@Serializable
data class SystemAddOrganisationRoleDto(val organisation: String, val access: String? = null)

/** Body of POST /admin/administrators/{id}/transfer: from one association to another. */
@Serializable
data class SystemTransferDto(val from: String, val to: String)

/** Answer of DELETE /admin/administrators/{id}: ACCOUNT_DELETED, ACCOUNT_CLOSED or ROLES_REMOVED, and why. */
@Serializable
data class SystemDeletedDto(val outcome: String = "", val message: String = "")

// ---------- national organisations ----------

/** Body of POST /admin/organisations. The code is made from the short name or the name when left out. */
@Serializable
data class SystemAddOrganisationDto(
    val name: String,
    val shortName: String? = null,
    val description: String? = null,
    val code: String? = null,
)

/** Body of PATCH /admin/organisations/{code}: fields left out stay; an empty short name or description removes it. */
@Serializable
data class SystemUpdateOrganisationDto(
    val name: String? = null,
    val shortName: String? = null,
    val description: String? = null,
    val active: Boolean? = null,
)

// ---------- value chains and their actors (roles) ----------

/** A name (a role's title) and description in another language (rw, fr). */
@Serializable
data class SystemTranslationDto(val name: String? = null, val description: String? = null)

/** One row of GET /admin/categories: a value chain, turned off ones too, with every role. */
@Serializable
data class SystemCategoryDto(
    val code: String = "",
    val name: String = "",
    val description: String = "",
    val sortOrder: Int = 0,
    val active: Boolean = true,
    val translations: Map<String, SystemTranslationDto> = emptyMap(),
    /** Associations of this value chain. */
    val associations: Int = 0,
    /** Registrations saved to finish later in this value chain. */
    val drafts: Int = 0,
    val roles: List<SystemCategoryRoleDto> = emptyList(),
)

/** A role in a value chain (farmer, hatchery…). */
@Serializable
data class SystemCategoryRoleDto(
    val code: String = "",
    /** FARMER or BUSINESS. */
    val type: String = "",
    val title: String = "",
    val description: String = "",
    val sortOrder: Int = 0,
    val active: Boolean = true,
    val translations: Map<String, SystemTranslationDto> = emptyMap(),
    /** Registrations with this role, whatever their status. */
    val registrations: Int = 0,
    /** Registrations saved to finish later with this role. */
    val drafts: Int = 0,
)

/** Body of PATCH /admin/categories/{category}. */
@Serializable
data class SystemUpdateCategoryDto(
    val name: String? = null,
    val description: String? = null,
    val sortOrder: Int? = null,
    val active: Boolean? = null,
    val translations: Map<String, SystemTranslationDto>? = null,
)

/** Body of PATCH /admin/categories/{category}/roles/{role}. */
@Serializable
data class SystemUpdateRoleDto(
    val title: String? = null,
    val description: String? = null,
    val sortOrder: Int? = null,
    val active: Boolean? = null,
    val translations: Map<String, SystemTranslationDto>? = null,
)

// ---------- veterinarians ----------

/** GET /admin/vets and /admin/vets/{id}: one veterinarian. Dates are ISO-8601 strings. */
@Serializable
data class SystemVetDto(
    val id: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val phone: String? = null,
    val email: String? = null,
    val nationalId: String? = null,
    /** A professional category code (GET /admin/vet-categories), e.g. DOCTOR. */
    val category: String = "",
    val categoryName: String? = null,
    val licenceNumber: String? = null,
    val licenceValidUntil: String? = null,
    /** ACTIVE, SUSPENDED or REMOVED. */
    val licenceStatus: String = "ACTIVE",
    val licenceExpired: Boolean = false,
    /** MANDATE_COMPANY, GOVERNMENT, PRIVATE_PRACTICE or ASSOCIATION. */
    val worksFor: String? = null,
    val employer: String? = null,
    val specialisation: String? = null,
    val yearsOfExperience: Int? = null,
    val areas: List<SystemVetAreaDto> = emptyList(),
    val valueChains: List<SystemValueChainDto> = emptyList(),
    /** ADMIN, SELF or ASSOCIATION. */
    val source: String = "ADMIN",
    /** The association that added them (source ASSOCIATION). */
    val addedBy: String? = null,
    val associations: List<SystemVetAssociationDto> = emptyList(),
    /** INVITED, ACTIVE or SUSPENDED. */
    val status: String = "",
    val createdAt: String? = null,
)

/** An area a vet works in: a district, sector, cell or village. */
@Serializable
data class SystemVetAreaDto(
    val id: Int = 0,
    val name: String = "",
    /** DISTRICT, SECTOR, CELL or VILLAGE. */
    val level: String = "",
    val within: String? = null,
    val district: String? = null,
)

@Serializable
data class SystemValueChainDto(val code: String = "", val name: String = "")

/** An association a vet asked to work with, and its answer. */
@Serializable
data class SystemVetAssociationDto(
    val code: String = "",
    val name: String = "",
    val category: String? = null,
    val categoryName: String? = null,
    /** PENDING, APPROVED or REJECTED. */
    val status: String = "",
    val note: String? = null,
    val paused: Boolean = false,
)

/** Body of POST /admin/vets and PUT /admin/vets/{id}. */
@Serializable
data class SystemSaveVetDto(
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
    /** Not for a vet who registered themselves: their associations' approvals decide. */
    val valueChains: List<String>? = null,
)

/** The activation link: emailed to the vet, and given here once. */
@Serializable
data class SystemVetInvitationDto(val link: String = "", val expiresAt: String? = null)

/** Answer of POST /admin/vets: the vet and their activation link. */
@Serializable
data class SystemVetInvitedDto(val vet: SystemVetDto = SystemVetDto(), val invitation: SystemVetInvitationDto? = null)

/** Body of PUT /admin/vets/{id}/licence: ACTIVE, SUSPENDED or REMOVED. */
@Serializable
data class SystemLicenceChangeDto(val status: String)

/** One row of GET /admin/vet-categories: a professional category, with how many vets are in it. */
@Serializable
data class SystemVetCategoryDto(
    val code: String = "",
    val name: String = "",
    val requiresLicence: Boolean = false,
    val active: Boolean = true,
    val sortOrder: Int = 0,
    val vets: Int? = null,
)

/** Body of POST /admin/vet-categories. */
@Serializable
data class SystemNewVetCategoryDto(val name: String, val requiresLicence: Boolean? = null, val sortOrder: Int? = null)

/** Body of PATCH /admin/vet-categories/{code}. */
@Serializable
data class SystemUpdateVetCategoryDto(
    val name: String? = null,
    val requiresLicence: Boolean? = null,
    val active: Boolean? = null,
    val sortOrder: Int? = null,
)
