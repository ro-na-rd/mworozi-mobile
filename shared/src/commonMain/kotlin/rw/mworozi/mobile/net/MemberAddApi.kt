package rw.mworozi.mobile.net

import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.serialization.Serializable
import rw.mworozi.mobile.data.MemberRow
import rw.mworozi.mobile.data.memberWorkbook

// Adding one member typed on the phone, through the association's Excel import (which the live server has): the
// member becomes a one-row file made like the template, checked first, then imported with the person's consent.

@Serializable
data class ImportActorTypeDto(
    /** The role code, e.g. farmer or hatchery. */
    val role: String = "",
    val title: String = "",
)

/** Either the import's result, or why the server would not add the member (nothing is saved then). */
data class AddMemberOutcome(val result: ImportResultDto?, val issues: List<AssociationImportRowDto>)

/** The actor types of the association's value chain (Farmer, Hatchery…), as the template's second sheet lists them. */
suspend fun MworoziHttpApi.associationActorTypes(): List<ImportActorTypeDto> =
    http.get(url("admin/association/import/actor-types")).body()

/**
 * Checks [row] as the import does and, when it is ready, adds the member: approved, with an activation link emailed
 * to them. [consent]: the person agreed to be registered by the association.
 */
suspend fun MworoziHttpApi.addMemberByHand(row: MemberRow, consent: Boolean): AddMemberOutcome {
    val fileName = "member-" + "${row.firstName}-${row.lastName}".lowercase()
        .replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "added" } + ".xlsx"
    val bytes = memberWorkbook(listOf(row))
    val check = associationMemberImportCheck(fileName, bytes)
    if (check.ready < 1) return AddMemberOutcome(null, check.issues)
    return AddMemberOutcome(importAssociationMembers(fileName, bytes, consent), emptyList())
}
