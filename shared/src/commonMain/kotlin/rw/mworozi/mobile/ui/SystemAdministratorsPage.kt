package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.net.AdminAssociationRowDto
import rw.mworozi.mobile.net.AdministratorDto
import rw.mworozi.mobile.net.AuthMeDto
import rw.mworozi.mobile.net.OrganisationRowDto
import rw.mworozi.mobile.net.addAdministratorAssociation
import rw.mworozi.mobile.net.addAdministratorOrganisation
import rw.mworozi.mobile.net.deleteAdministrator
import rw.mworozi.mobile.net.removeAdministratorAssociation
import rw.mworozi.mobile.net.removeAdministratorOrganisation
import rw.mworozi.mobile.net.systemOrganisations
import rw.mworozi.mobile.net.transferAdministrator

// The web's Administrators page (administrators-page.tsx, assign-association-dialog.tsx): everyone who runs the
// platform, follows the national level or manages an association, one card per person. Opening one shows their roles
// and every action the web has: add to an association, move to another, give a national role, remove a role,
// suspend or reactivate, delete.

private const val KIND_SYSTEM = "SYSTEM"
private const val KIND_NATIONAL = "NATIONAL"
private const val KIND_ASSOCIATION = "ASSOCIATION"

/** One place a person administers: the platform, an organisation (national role) or an association. */
private data class SystemAdminPlace(val kind: String, val code: String?, val name: String, val role: String)

private fun placesOf(admin: AdministratorDto): List<SystemAdminPlace> = admin.roles.map { r ->
    when {
        r.adminRole == "SYSTEM_ADMIN" -> SystemAdminPlace(KIND_SYSTEM, null, "System administrator", "Runs the platform")
        r.organisation != null -> SystemAdminPlace(
            KIND_NATIONAL,
            r.organisation.code,
            r.organisation.name,
            if (r.access == "VIEWER") "National · view only" else "National administrator",
        )
        else -> SystemAdminPlace(
            KIND_ASSOCIATION,
            r.association?.code,
            r.association?.name.orEmpty(),
            if (r.access != null && r.access != "ADMIN") accessName(r.access) else "Association administrator",
        )
    }
}

private fun fullName(admin: AdministratorDto): String = "${admin.firstName} ${admin.lastName}".trim().ifBlank { "Administrator" }

@Composable
internal fun SystemAdministratorsPage(context: AdminContext, me: AuthMeDto, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val load = rememberAdminLoad(context, "system.administrators", ListSerializer(AdministratorDto.serializer())) {
        context.api.administrators()
    }
    val associations = rememberAdminLoad(context, "admin.associations", ListSerializer(AdminAssociationRowDto.serializer())) {
        context.api.adminAssociations()
    }
    val organisations = rememberAdminLoad(context, "system.organisations", ListSerializer(OrganisationRowDto.serializer())) {
        context.api.systemOrganisations()
    }
    val writer = rememberSystemWriter(context)
    val canChange = me.access != "VIEWER"
    var openId by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf("ALL") }
    var search by remember { mutableStateOf("") }

    fun refresh() {
        scope.launch { load.load() }
        associations.refresh()
        organisations.refresh()
    }

    val state = load.state
    val all = state.value.orEmpty()
    val opened = openId?.let { id -> all.firstOrNull { it.id == id } }
    if (opened != null) {
        AdministratorDetail(
            context = context,
            me = me,
            admin = opened,
            canChange = canChange,
            associations = associations.state.value.orEmpty(),
            organisations = organisations.state.value.orEmpty(),
            writer = writer,
            reload = { load.load() },
            onDeleted = { openId = null },
            onBack = { writer.clear(); openId = null },
        )
        return
    }

    val kindsOf = { a: AdministratorDto -> placesOf(a).map { it.kind } }
    val count = { kind: String -> all.count { kind in kindsOf(it) } }
    val term = search.trim().lowercase()
    val shown = all.filter { a ->
        (filter == "ALL" || filter in kindsOf(a)) &&
            (term.isEmpty() || listOfNotNull(a.firstName, a.lastName, a.phone, a.email, *placesOf(a).map { it.name }.toTypedArray())
                .joinToString(" ").lowercase().contains(term))
    }

    AdminList {
        item { SystemTopBar(onBack, state.loading) { refresh() } }
        item { ScreenTitle("Administrators", "Everyone who runs the platform, follows the national level or manages an association.") }
        item { SystemWriterNote(writer) }
        item {
            SystemChoiceChips(
                options = listOf(
                    "ALL" to "All · ${all.size}",
                    KIND_SYSTEM to "System · ${count(KIND_SYSTEM)}",
                    KIND_NATIONAL to "National · ${count(KIND_NATIONAL)}",
                    KIND_ASSOCIATION to "Associations · ${count(KIND_ASSOCIATION)}",
                ),
                selected = filter,
                onSelect = { filter = it },
            )
        }
        item { SystemSearchField(search, "Name, phone, email or association") { search = it } }
        item { SystemLoadNote(state) }
        if (state.value != null && shown.isEmpty()) {
            item { MutedText(if (term.isNotEmpty()) "Nobody matches your search." else "Nobody here yet.") }
        }
        items(shown, key = { it.id }) { admin ->
            AdminCard(onClick = { writer.clear(); openId = admin.id }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (admin.id == me.id) "${fullName(admin)} (you)" else fullName(admin),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AdminInk,
                        modifier = Modifier.weight(1f),
                    )
                    AdministratorStatus(admin)
                }
                listOfNotNull(admin.phone, admin.email).filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }?.let {
                    MutedText(it.joinToString(" · "))
                }
                placesOf(admin).forEach { place ->
                    Text(
                        if (place.kind == KIND_SYSTEM) place.name else "${place.name} · ${place.role}",
                        fontSize = 14.sp,
                        color = AdminInk,
                    )
                }
                MutedText(admin.lastSignInAt?.let { "Last signed in ${dayOf(it)}" } ?: "Never signed in")
            }
        }
    }
}

@Composable
private fun AdministratorStatus(admin: AdministratorDto) {
    when (admin.status) {
        "SUSPENDED" -> StatusChip("Suspended", ChipKind.BAD)
        "PENDING" -> StatusChip("Pending", ChipKind.WAIT)
        else -> StatusChip("Active", ChipKind.OK)
    }
}

/** One administrator: their roles, and the actions on them. */
@Composable
private fun AdministratorDetail(
    context: AdminContext,
    me: AuthMeDto,
    admin: AdministratorDto,
    canChange: Boolean,
    associations: List<AdminAssociationRowDto>,
    organisations: List<OrganisationRowDto>,
    writer: SystemWriter,
    reload: suspend () -> Unit,
    onDeleted: () -> Unit,
    onBack: () -> Unit,
) {
    val name = fullName(admin)
    val places = placesOf(admin)
    val isMe = admin.id == me.id
    val ownAssociations = places.filter { it.kind == KIND_ASSOCIATION && it.code != null }
    // A person keeps at least one role: with one only, they are transferred or deleted instead.
    val leavable = if (places.size > 1) places.filter { it.kind != KIND_SYSTEM && it.code != null } else emptyList()
    var confirm by remember { mutableStateOf<SystemConfirmRequest?>(null) }
    var assignMode by remember { mutableStateOf<String?>(null) }
    var nationalOpen by remember { mutableStateOf(false) }

    AdminList {
        item { BackButton(onBack) }
        item { ScreenTitle(if (isMe) "$name (you)" else name, listOfNotNull(admin.phone, admin.email).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null }) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                AdministratorStatus(admin)
                MutedText(admin.lastSignInAt?.let { "Last signed in ${dayOf(it)}" } ?: "Never signed in")
            }
        }
        item { SystemWriterNote(writer) }
        item { SectionTitle("Roles", "What they administer. They switch between these dashboards from their account.") }
        items(places) { place ->
            AdminCard {
                Text(place.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                if (place.kind != KIND_SYSTEM) MutedText(place.role)
                if (canChange && place in leavable) {
                    SystemDangerButton("Remove from ${place.name}", enabled = !writer.busy) {
                        writer.clear()
                        val code = place.code.orEmpty()
                        confirm = SystemConfirmRequest(
                            title = "Remove $name from ${place.name}?",
                            text = if (place.kind == KIND_NATIONAL) "They lose their national role. Their other roles stay." else "They stop managing this association. Their other roles stay.",
                            confirm = "Remove",
                            failure = "The role could not be removed.",
                        ) {
                            if (place.kind == KIND_NATIONAL) context.api.removeAdministratorOrganisation(admin.id, code)
                            else context.api.removeAdministratorAssociation(admin.id, code)
                            reload()
                            "$name no longer administers ${place.name}."
                        }
                    }
                }
            }
        }
        if (canChange) {
            item { SectionTitle("Actions") }
            item {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Add to another association", enabled = !writer.busy) { writer.clear(); assignMode = "add" }
                    if (ownAssociations.isNotEmpty()) {
                        SecondaryButton("Move to another association", enabled = !writer.busy) { writer.clear(); assignMode = "transfer" }
                    }
                    SecondaryButton("Give a national role", enabled = !writer.busy) { writer.clear(); nationalOpen = true }
                    if (!isMe) {
                        if (admin.status == "SUSPENDED") {
                            SecondaryButton("Reactivate", enabled = !writer.busy) {
                                writer.run("$name could not be reactivated.") {
                                    context.api.reactivateAdministrator(admin.id)
                                    reload()
                                    "$name can sign in again."
                                }
                            }
                        } else {
                            SystemDangerButton("Suspend", enabled = !writer.busy) {
                                writer.clear()
                                confirm = SystemConfirmRequest(
                                    title = "Suspend $name?",
                                    text = "They are signed out and cannot sign in until you reactivate them.",
                                    confirm = "Suspend",
                                    failure = "$name could not be suspended.",
                                ) {
                                    context.api.suspendAdministrator(admin.id)
                                    reload()
                                    "$name is suspended."
                                }
                            }
                        }
                        SystemDangerButton("Delete", enabled = !writer.busy) {
                            writer.clear()
                            confirm = SystemConfirmRequest(
                                title = "Delete $name?",
                                text = "Every administrator role they hold goes. If they are also a farmer, a business or a vet, that account stays. This cannot be undone.",
                                confirm = "Delete",
                                failure = "$name could not be deleted.",
                                afterDone = onDeleted,
                            ) {
                                val outcome = context.api.deleteAdministrator(admin.id)
                                reload()
                                outcome.message.ifBlank { "$name is no longer an administrator." }
                            }
                        }
                    }
                }
            }
        }
    }

    SystemConfirmHost(confirm, writer) { confirm = null }

    assignMode?.let { mode ->
        SystemAssignAssociationDialog(
            name = name,
            transfer = mode == "transfer",
            own = ownAssociations,
            associations = associations,
            writer = writer,
            onAdd = { code, label ->
                writer.run("$name could not be added to $label.", onDone = { assignMode = null }) {
                    context.api.addAdministratorAssociation(admin.id, code)
                    reload()
                    "$name now manages $label too."
                }
            },
            onTransfer = { from, to, fromLabel, toLabel ->
                assignMode = null
                confirm = SystemConfirmRequest(
                    title = "Move $name to $toLabel?",
                    text = "They stop managing $fromLabel and start managing $toLabel. Their account and password stay the same.",
                    confirm = "Transfer",
                    failure = "$name could not be transferred.",
                ) {
                    context.api.transferAdministrator(admin.id, from, to)
                    reload()
                    "$name now manages $toLabel."
                }
            },
            onDismiss = { writer.error = null; assignMode = null },
        )
    }

    if (nationalOpen) {
        SystemNationalRoleDialog(
            name = name,
            organisations = organisations.filter { it.active },
            writer = writer,
            onSave = { code, label, access ->
                writer.run("The national role could not be given.", onDone = { nationalOpen = false }) {
                    context.api.addAdministratorOrganisation(admin.id, code, access)
                    reload()
                    "$name now has a national role for $label."
                }
            },
            onDismiss = { writer.error = null; nationalOpen = false },
        )
    }
}

/** Add an administrator to another association, or move them from one to another (the web's assign dialog). */
@Composable
private fun SystemAssignAssociationDialog(
    name: String,
    transfer: Boolean,
    own: List<SystemAdminPlace>,
    associations: List<AdminAssociationRowDto>,
    writer: SystemWriter,
    onAdd: (code: String, label: String) -> Unit,
    onTransfer: (from: String, to: String, fromLabel: String, toLabel: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val ownCodes = own.mapNotNull { it.code }.toSet()
    val toOptions = associations.filter { it.active && it.code !in ownCodes }
    var from by remember { mutableStateOf(own.singleOrNull()?.code) }
    var to by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    SystemFormDialog(
        title = if (transfer) "Transfer $name" else "Add $name to an association",
        intro = if (transfer) {
            "They stop managing one association and start managing another. Their account and password stay the same."
        } else {
            "They keep the associations they manage, and switch between the dashboards."
        },
        submit = if (transfer) "Transfer" else "Add",
        busy = writer.busy,
        error = problem ?: writer.error,
        submitEnabled = toOptions.isNotEmpty(),
        onSubmit = {
            val target = toOptions.firstOrNull { it.code == to }
            val source = own.firstOrNull { it.code == from }
            problem = when {
                transfer && source == null -> "Choose the association they leave."
                target == null -> "Choose an association."
                else -> null
            }
            if (problem == null && target != null) {
                if (transfer && source != null) onTransfer(source.code.orEmpty(), target.code, source.name, target.name)
                else onAdd(target.code, target.name)
            }
        },
        onDismiss = onDismiss,
    ) {
        if (associations.isEmpty()) MutedText("The associations have not loaded yet. Connect to the internet and refresh.")
        if (transfer) {
            Text("From", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = AdminMuted)
            SystemChoiceChips(own.map { it.code.orEmpty() to it.name }, from, enabled = !writer.busy && own.size > 1) { from = it; problem = null }
        }
        Text(if (transfer) "To" else "Association", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = AdminMuted)
        if (toOptions.isEmpty() && associations.isNotEmpty()) {
            MutedText("They already manage every active association.")
        } else {
            SystemChoiceChips(toOptions.map { it.code to it.name }, to, enabled = !writer.busy) { to = it; problem = null }
        }
    }
}

/** Give someone a national role for an organisation (e.g. RAB), as administrator or view only. */
@Composable
private fun SystemNationalRoleDialog(
    name: String,
    organisations: List<OrganisationRowDto>,
    writer: SystemWriter,
    onSave: (code: String, label: String, access: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var organisation by remember { mutableStateOf(organisations.singleOrNull()?.code) }
    var access by remember { mutableStateOf("ADMIN") }
    var problem by remember { mutableStateOf<String?>(null) }
    SystemFormDialog(
        title = "Give $name a national role",
        intro = "They keep their other roles.",
        submit = "Give national role",
        busy = writer.busy,
        error = problem ?: writer.error,
        submitEnabled = organisations.isNotEmpty(),
        onSubmit = {
            val chosen = organisations.firstOrNull { it.code == organisation }
            if (chosen == null) problem = "Choose an organisation." else onSave(chosen.code, chosen.name, access)
        },
        onDismiss = onDismiss,
    ) {
        Text("Organisation", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = AdminMuted)
        if (organisations.isEmpty()) {
            MutedText("No active organisation. Add one under National organisations, or connect and refresh.")
        } else {
            SystemChoiceChips(organisations.map { it.code to it.name }, organisation, enabled = !writer.busy) { organisation = it; problem = null }
        }
        Text("Access", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = AdminMuted)
        SystemChoiceChips(listOf("ADMIN" to "Administrator", "VIEWER" to "View only"), access, enabled = !writer.busy) { access = it }
    }
}
