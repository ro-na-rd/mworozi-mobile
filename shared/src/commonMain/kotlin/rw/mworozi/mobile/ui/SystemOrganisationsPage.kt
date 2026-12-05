package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.net.AuthMeDto
import rw.mworozi.mobile.net.OrganisationRowDto
import rw.mworozi.mobile.net.SystemAddOrganisationDto
import rw.mworozi.mobile.net.SystemUpdateOrganisationDto
import rw.mworozi.mobile.net.addSystemOrganisation
import rw.mworozi.mobile.net.deleteSystemOrganisation
import rw.mworozi.mobile.net.systemOrganisations
import rw.mworozi.mobile.net.updateSystemOrganisation

// The web's "National organisations" tab of Associations & Organisations (organisations-page.tsx): the government
// bodies of the national level (RAB, MINAGRI…). Their people follow every sector on the national dashboard. The
// Associations tab is AssociationCooperativesPage.kt.

private const val DEFAULT_SHOWN_AS = "Government · national"

private data class SystemOrganisationEditor(
    val organisation: OrganisationRowDto?,
    val name: String,
    val shortName: String,
    val description: String,
)

@Composable
internal fun SystemOrganisationsPage(context: AdminContext, me: AuthMeDto, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val load = rememberAdminLoad(context, "system.organisations", ListSerializer(OrganisationRowDto.serializer())) {
        context.api.systemOrganisations()
    }
    val writer = rememberSystemWriter(context)
    val canChange = me.access != "VIEWER"
    var editor by remember { mutableStateOf<SystemOrganisationEditor?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<SystemConfirmRequest?>(null) }
    val state = load.state
    val organisations = state.value.orEmpty()

    fun save(current: SystemOrganisationEditor) {
        val name = current.name.trim()
        val shortName = current.shortName.trim()
        val description = current.description.trim()
        problem = when {
            name.length !in 2..200 -> "Enter a full name of 2 to 200 characters."
            shortName.length > 20 -> "Keep the short name to 20 characters."
            description.length > 120 -> "Keep \"Shown as\" to 120 characters."
            else -> null
        }
        if (problem != null) return
        val existing = current.organisation
        writer.run("The organisation could not be saved.", onDone = { editor = null }) {
            if (existing == null) {
                context.api.addSystemOrganisation(
                    SystemAddOrganisationDto(
                        name = name,
                        shortName = shortName.ifEmpty { null },
                        description = description.ifEmpty { null },
                    ),
                )
            } else {
                // An empty short name or description removes it.
                context.api.updateSystemOrganisation(
                    existing.code,
                    SystemUpdateOrganisationDto(name = name, shortName = shortName, description = description),
                )
            }
            load.load()
            if (existing == null) "$name added. Invite its people from Invitations." else "Organisation saved."
        }
    }

    AdminList {
        item { SystemTopBar(onBack, state.loading) { scope.launch { load.load() } } }
        item {
            ScreenTitle(
                "National organisations",
                "Government bodies of the national level, such as RAB and MINAGRI. Their people follow every sector on the national dashboard and approve farmers who are not under an association.",
            )
        }
        item { SystemWriterNote(writer) }
        if (state.value != null) {
            item {
                TileGrid(
                    listOf(
                        "Active organisations" to "${organisations.count { it.active }} of ${organisations.size}",
                        "National users" to organisations.sumOf { it.people }.toString(),
                        "Pending invitations" to organisations.sumOf { it.pending }.toString(),
                    ),
                )
            }
        }
        if (canChange) {
            item {
                SystemPrimaryButton("Add organisation", enabled = !writer.busy) {
                    writer.clear()
                    problem = null
                    editor = SystemOrganisationEditor(null, "", "", DEFAULT_SHOWN_AS)
                }
            }
        }
        item { SystemLoadNote(state) }
        if (state.value != null && organisations.isEmpty()) item { MutedText("No organisation yet.") }
        items(organisations, key = { it.code }) { organisation ->
            AdminCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(organisation.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk, modifier = Modifier.weight(1f))
                    if (organisation.active) StatusChip("Active", ChipKind.OK) else StatusChip("Turned off", ChipKind.NEUTRAL)
                }
                organisation.shortName?.takeIf { it.isNotBlank() }?.let { LabelValue("Short name", it) }
                LabelValue("Shown as", organisation.description?.takeIf { it.isNotBlank() } ?: "—")
                LabelValue("National users", if (organisation.people > 0) organisation.people.toString() else "None yet")
                LabelValue("Pending invitations", organisation.pending.toString())
                if (canChange) {
                    SystemButtonRow {
                        SecondaryButton("Edit", enabled = !writer.busy) {
                            writer.clear()
                            problem = null
                            editor = SystemOrganisationEditor(
                                organisation,
                                organisation.name,
                                organisation.shortName.orEmpty(),
                                organisation.description.orEmpty(),
                            )
                        }
                        SecondaryButton(if (organisation.active) "Turn off" else "Turn on", enabled = !writer.busy) {
                            writer.run("The organisation could not be changed.") {
                                context.api.updateSystemOrganisation(organisation.code, SystemUpdateOrganisationDto(active = !organisation.active))
                                load.load()
                                if (organisation.active) "${organisation.name} turned off. Its people keep their access; no new invitations." else "${organisation.name} turned on."
                            }
                        }
                        if (organisation.people == 0) {
                            SystemDangerButton("Delete", enabled = !writer.busy) {
                                writer.clear()
                                confirm = SystemConfirmRequest(
                                    title = "Delete ${organisation.name}?",
                                    text = "Nobody has a national role for it yet. It is removed for good, with any invitations not yet accepted.",
                                    confirm = "Delete",
                                    failure = "${organisation.name} could not be deleted. Turn it off instead.",
                                ) {
                                    context.api.deleteSystemOrganisation(organisation.code)
                                    load.load()
                                    "${organisation.name} deleted."
                                }
                            }
                        }
                    }
                    if (organisation.people > 0) MutedText("It has national users, so it cannot be deleted. Turn it off instead.")
                }
            }
        }
    }

    SystemConfirmHost(confirm, writer) { confirm = null }

    editor?.let { current ->
        SystemFormDialog(
            title = if (current.organisation == null) "Add an organisation" else "Edit ${current.organisation.name}",
            intro = if (current.organisation == null) "Then invite its people as national users." else "Its people see the new name on the national dashboard.",
            submit = if (current.organisation == null) "Add organisation" else "Save changes",
            busy = writer.busy,
            error = problem ?: writer.error,
            onSubmit = { save(current) },
            onDismiss = { writer.error = null; editor = null },
        ) {
            SystemField(
                "Full name",
                current.name,
                enabled = !writer.busy,
                hint = "For example \"Rwanda Agriculture and Animal Resources Development Board\".",
            ) { editor = current.copy(name = it) }
            SystemField(
                "Short name (optional)",
                current.shortName,
                enabled = !writer.busy,
                hint = "For example RAB. Shown in the menu and headings.",
            ) { editor = current.copy(shortName = it) }
            SystemField(
                "Shown as (optional)",
                current.description,
                enabled = !writer.busy,
                hint = "Under the person's name.",
            ) { editor = current.copy(description = it) }
        }
    }
}
