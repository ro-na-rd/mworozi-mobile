package rw.mworozi.mobile.net

import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart

// The system administrator's platform settings: administrators, national organisations, value chains and their actors,
// veterinarians and their professional categories. Listing administrators, suspending and reactivating them, and the
// associations are in MworoziHttpApi itself (administrators(), suspendAdministrator(), adminAssociations()…).

private fun part(value: String): String = value.encodeURLPathPart()

// ---------- administrators ----------

/** Makes them administrator of another association too. */
internal suspend fun MworoziHttpApi.addAdministratorAssociation(userId: String, association: String): AdministratorDto =
    http.post(url("admin/administrators/${part(userId)}/associations")) {
        contentType(ContentType.Application.Json)
        setBody(SystemAddAssociationDto(association))
    }.body()

/** Stops them administering an association (not their only role). */
internal suspend fun MworoziHttpApi.removeAdministratorAssociation(userId: String, association: String): AdministratorDto =
    http.delete(url("admin/administrators/${part(userId)}/associations/${part(association)}")).body()

/** Gives them a national role for an organisation (e.g. RAB), ADMIN or VIEWER. */
internal suspend fun MworoziHttpApi.addAdministratorOrganisation(userId: String, organisation: String, access: String): AdministratorDto =
    http.post(url("admin/administrators/${part(userId)}/organisations")) {
        contentType(ContentType.Application.Json)
        setBody(SystemAddOrganisationRoleDto(organisation, access))
    }.body()

/** Takes their national role away (not their only role). */
internal suspend fun MworoziHttpApi.removeAdministratorOrganisation(userId: String, organisation: String): AdministratorDto =
    http.delete(url("admin/administrators/${part(userId)}/organisations/${part(organisation)}")).body()

/** Moves them from one association to another. */
internal suspend fun MworoziHttpApi.transferAdministrator(userId: String, from: String, to: String): AdministratorDto =
    http.post(url("admin/administrators/${part(userId)}/transfer")) {
        contentType(ContentType.Application.Json)
        setBody(SystemTransferDto(from, to))
    }.body()

/** Takes every administrator role away; the account is deleted, closed, or kept as a farmer, business or vet. */
internal suspend fun MworoziHttpApi.deleteAdministrator(userId: String): SystemDeletedDto =
    http.delete(url("admin/administrators/${part(userId)}")).body()

// ---------- national organisations ----------

internal suspend fun MworoziHttpApi.systemOrganisations(): List<OrganisationRowDto> =
    http.get(url("admin/organisations")).body()

internal suspend fun MworoziHttpApi.addSystemOrganisation(body: SystemAddOrganisationDto): OrganisationRowDto =
    http.post(url("admin/organisations")) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()

internal suspend fun MworoziHttpApi.updateSystemOrganisation(code: String, body: SystemUpdateOrganisationDto): OrganisationRowDto =
    http.patch(url("admin/organisations/${part(code)}")) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()

/** Only one nobody has a national role for; otherwise the server answers 409. */
internal suspend fun MworoziHttpApi.deleteSystemOrganisation(code: String) {
    http.delete(url("admin/organisations/${part(code)}"))
}

// ---------- value chains and their actors ----------

internal suspend fun MworoziHttpApi.systemCategories(): List<SystemCategoryDto> =
    http.get(url("admin/categories")).body()

internal suspend fun MworoziHttpApi.updateSystemCategory(category: String, body: SystemUpdateCategoryDto): SystemCategoryDto =
    http.patch(url("admin/categories/${part(category)}")) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()

internal suspend fun MworoziHttpApi.updateSystemCategoryRole(category: String, role: String, body: SystemUpdateRoleDto): SystemCategoryRoleDto =
    http.patch(url("admin/categories/${part(category)}/roles/${part(role)}")) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()

/** Only when nothing uses it; otherwise the server answers 409. */
internal suspend fun MworoziHttpApi.deleteSystemCategory(category: String) {
    http.delete(url("admin/categories/${part(category)}"))
}

/** Only when no registration uses it; otherwise the server answers 409. */
internal suspend fun MworoziHttpApi.deleteSystemCategoryRole(category: String, role: String) {
    http.delete(url("admin/categories/${part(category)}/roles/${part(role)}"))
}

// ---------- veterinarians ----------

internal suspend fun MworoziHttpApi.systemVets(): List<SystemVetDto> = http.get(url("admin/vets")).body()

internal suspend fun MworoziHttpApi.systemVet(id: String): SystemVetDto = http.get(url("admin/vets/${part(id)}")).body()

/** Adds a veterinarian and sends their activation link (also returned once here). */
internal suspend fun MworoziHttpApi.addSystemVet(body: SystemSaveVetDto): SystemVetInvitedDto =
    http.post(url("admin/vets")) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()

internal suspend fun MworoziHttpApi.updateSystemVet(id: String, body: SystemSaveVetDto): SystemVetDto =
    http.put(url("admin/vets/${part(id)}")) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()

/** A new activation link, only before they activate; earlier links stop working. */
internal suspend fun MworoziHttpApi.resendSystemVetInvitation(id: String): SystemVetInvitationDto =
    http.post(url("admin/vets/${part(id)}/invitation")).body()

/** The licence's status: ACTIVE, SUSPENDED or REMOVED. */
internal suspend fun MworoziHttpApi.setSystemVetLicence(id: String, status: String): SystemVetDto =
    http.put(url("admin/vets/${part(id)}/licence")) {
        contentType(ContentType.Application.Json)
        setBody(SystemLicenceChangeDto(status))
    }.body()

// ---------- vets' professional categories ----------

internal suspend fun MworoziHttpApi.systemVetCategories(): List<SystemVetCategoryDto> =
    http.get(url("admin/vet-categories")).body()

internal suspend fun MworoziHttpApi.addSystemVetCategory(body: SystemNewVetCategoryDto): SystemVetCategoryDto =
    http.post(url("admin/vet-categories")) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()

internal suspend fun MworoziHttpApi.updateSystemVetCategory(code: String, body: SystemUpdateVetCategoryDto): SystemVetCategoryDto =
    http.patch(url("admin/vet-categories/${part(code)}")) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()

/** Only one no vet is in; otherwise the server answers 409. */
internal suspend fun MworoziHttpApi.deleteSystemVetCategory(code: String) {
    http.delete(url("admin/vet-categories/${part(code)}"))
}
