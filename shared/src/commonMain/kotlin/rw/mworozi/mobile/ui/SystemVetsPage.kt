package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.net.AuthMeDto
import rw.mworozi.mobile.net.CategoryDto
import rw.mworozi.mobile.net.SystemNewVetCategoryDto
import rw.mworozi.mobile.net.SystemUpdateVetCategoryDto
import rw.mworozi.mobile.net.SystemVetAreaDto
import rw.mworozi.mobile.net.SystemVetCategoryDto
import rw.mworozi.mobile.net.SystemVetDto
import rw.mworozi.mobile.net.SystemVetInvitationDto
import rw.mworozi.mobile.net.addSystemVetCategory
import rw.mworozi.mobile.net.deleteSystemVetCategory
import rw.mworozi.mobile.net.resendSystemVetInvitation
import rw.mworozi.mobile.net.setSystemVetLicence
import rw.mworozi.mobile.net.systemVet
import rw.mworozi.mobile.net.systemVetCategories
import rw.mworozi.mobile.net.systemVets
import rw.mworozi.mobile.net.updateSystemVetCategory

// The web's Veterinarians page for national and system administrators (vets-page.tsx, vet-categories-panel.tsx):
// every vet, added here or registered themselves; add and edit one, send the activation link again, set the licence's
// status. The professional categories vets choose from are on the same page, as on the web.

internal val SYSTEM_VET_WORKS_FOR = listOf(
    "PRIVATE_PRACTICE" to "Private practice",
    "GOVERNMENT" to "Government office",
    "MANDATE_COMPANY" to "Mandate company",
    "ASSOCIATION" to "Employed by an association",
)

internal fun systemWorksForLabel(worksFor: String?): String =
    SYSTEM_VET_WORKS_FOR.firstOrNull { it.first == worksFor }?.second ?: worksFor.orEmpty()

internal fun systemVetName(vet: SystemVetDto): String = "${vet.firstName} ${vet.lastName}".trim().ifBlank { "Veterinarian" }

private fun vetCategoryLabel(vet: SystemVetDto, categories: List<SystemVetCategoryDto>): String =
    vet.categoryName?.takeIf { it.isNotBlank() }
        ?: categories.firstOrNull { it.code == vet.category }?.name
        ?: vet.category.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

/** "Gicumbi district", "Byumba sector". */
internal fun systemAreaLabel(area: SystemVetAreaDto): String =
    if (area.level.isBlank()) area.name else "${area.name} ${area.level.lowercase()}"

/** The first areas a vet covers, and how many more. */
private fun areaSummary(areas: List<SystemVetAreaDto>): String = when {
    areas.isEmpty() -> "—"
    areas.size <= 3 -> areas.joinToString(", ") { systemAreaLabel(it) }
    else -> areas.take(3).joinToString(", ") { systemAreaLabel(it) } + " and ${areas.size - 3} more"
}

@Composable
private fun VetStatusChips(vet: SystemVetDto) {
    SystemButtonRow {
        when (vet.status) {
            "INVITED" -> StatusChip("Invited", ChipKind.WAIT)
            "ACTIVE" -> StatusChip("Active", ChipKind.OK)
            "SUSPENDED" -> StatusChip("Suspended", ChipKind.BAD)
            else -> if (vet.status.isNotBlank()) StatusChip(statusLabel(vet.status), statusKind(vet.status))
        }
        when (vet.licenceStatus) {
            "SUSPENDED" -> StatusChip("Licence suspended", ChipKind.NEUTRAL)
            "REMOVED" -> StatusChip("Licence removed", ChipKind.NEUTRAL)
        }
        if (vet.licenceExpired) StatusChip("Licence expired", ChipKind.BAD)
    }
}

/** What the vet form edits: a new vet, or this one. */
private data class SystemVetFormTarget(val vet: SystemVetDto?)

@Composable
internal fun SystemVetsPage(context: AdminContext, me: AuthMeDto, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val vets = rememberAdminLoad(context, "system.vets", ListSerializer(SystemVetDto.serializer())) { context.api.systemVets() }
    val vetCategories = rememberAdminLoad(context, "system.vet-categories", ListSerializer(SystemVetCategoryDto.serializer())) {
        context.api.systemVetCategories()
    }
    val valueChains = rememberAdminLoad(context, "system.registration-categories", ListSerializer(CategoryDto.serializer())) {
        context.api.categories()
    }
    val writer = rememberSystemWriter(context)
    val canChange = me.access != "VIEWER"
    var section by remember { mutableStateOf("vets") }
    var openId by remember { mutableStateOf<String?>(null) }
    var form by remember { mutableStateOf<SystemVetFormTarget?>(null) }
    var invitation by remember { mutableStateOf<Pair<String, SystemVetInvitationDto>?>(null) }

    invitation?.let { (name, link) -> SystemInvitationLinkDialog(name, link) { invitation = null } }

    val editing = form
    if (editing != null) {
        SystemVetForm(
            context = context,
            vet = editing.vet,
            vetCategories = vetCategories.state.value.orEmpty(),
            valueChains = valueChains.state.value.orEmpty(),
            writer = writer,
            onSaved = { invited ->
                form = null
                scope.launch { vets.load() }
                if (invited != null) invitation = invited
            },
            onCancel = { writer.error = null; form = null },
        )
        return
    }

    val opened = openId
    if (opened != null) {
        SystemVetDetail(
            context = context,
            id = opened,
            canChange = canChange,
            vetCategories = vetCategories.state.value.orEmpty(),
            writer = writer,
            onListChanged = { vets.load() },
            onEdit = { writer.clear(); form = SystemVetFormTarget(it) },
            onInvitation = { invitation = it },
            onBack = { writer.clear(); openId = null },
        )
        return
    }

    when (section) {
        "categories" -> VetCategoriesSection(
            context = context,
            canChange = canChange,
            load = vetCategories,
            writer = writer,
            onSection = { section = it },
            onBack = onBack,
        )
        else -> VetListSection(
            context = context,
            canChange = canChange,
            load = vets,
            vetCategories = vetCategories.state.value.orEmpty(),
            writer = writer,
            onSection = { section = it },
            onAdd = {
                writer.clear()
                vetCategories.refresh()
                valueChains.refresh()
                form = SystemVetFormTarget(null)
            },
            onOpen = { writer.clear(); openId = it },
            onBack = onBack,
            onRefresh = {
                scope.launch { vets.load() }
                vetCategories.refresh()
            },
        )
    }
}

@Composable
private fun SystemVetSectionChips(section: String, onSection: (String) -> Unit) {
    SystemChoiceChips(
        options = listOf("vets" to "Veterinarians", "categories" to "Professional categories"),
        selected = section,
        onSelect = onSection,
    )
}

@Composable
private fun VetListSection(
    context: AdminContext,
    canChange: Boolean,
    load: AdminLoad<List<SystemVetDto>>,
    vetCategories: List<SystemVetCategoryDto>,
    writer: SystemWriter,
    onSection: (String) -> Unit,
    onAdd: () -> Unit,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
) {
    var search by remember { mutableStateOf("") }
    val state = load.state
    val all = state.value.orEmpty()
    val term = search.trim().lowercase()
    val shown = if (term.isEmpty()) all else all.filter { vet ->
        listOfNotNull(vet.firstName, vet.lastName, vet.phone, vet.email, vet.licenceNumber).joinToString(" ").lowercase().contains(term)
    }
    AdminList {
        item { SystemTopBar(onBack, state.loading, onRefresh) }
        item { ScreenTitle("Veterinarians", "Vets added here activate their account from the emailed link. Vets who registered themselves are approved by their associations.") }
        item { SystemVetSectionChips("vets", onSection) }
        item { SystemWriterNote(writer) }
        if (state.value != null) {
            item {
                TileGrid(
                    listOf(
                        "Active" to all.count { it.status == "ACTIVE" }.toString(),
                        "Invited" to all.count { it.status == "INVITED" }.toString(),
                        "Suspended" to all.count { it.status == "SUSPENDED" }.toString(),
                        "Licence expired" to all.count { it.licenceExpired }.toString(),
                    ),
                )
            }
        }
        if (canChange) item { SystemPrimaryButton("Add veterinarian", enabled = !writer.busy, onClick = onAdd) }
        item { SystemSearchField(search, "Name, phone, email or licence") { search = it } }
        item { SystemLoadNote(state) }
        if (state.value != null) item { SectionTitle("All veterinarians · ${all.size}") }
        if (state.value != null && shown.isEmpty()) {
            item { MutedText(if (term.isNotEmpty()) "No veterinarian matches your search." else "No veterinarians yet.") }
        }
        items(shown, key = { it.id }) { vet ->
            AdminCard(onClick = { onOpen(vet.id) }) {
                Text(systemVetName(vet), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                vet.phone?.takeIf { it.isNotBlank() }?.let { MutedText(it) }
                Text(
                    vetCategoryLabel(vet, vetCategories) + when (vet.source) {
                        "SELF" -> " · Registered themselves"
                        "ASSOCIATION" -> " · Added by ${vet.addedBy.orEmpty().uppercase()}"
                        else -> ""
                    },
                    fontSize = 14.sp,
                    color = AdminInk,
                )
                vet.licenceNumber?.takeIf { it.isNotBlank() }?.let { number ->
                    val until = vet.licenceValidUntil?.let { if (vet.licenceExpired) " · expired ${dayOf(it)}" else " · until ${dayOf(it)}" }.orEmpty()
                    MutedText("Licence $number$until")
                }
                vet.worksFor?.let { MutedText(listOfNotNull(systemWorksForLabel(it), vet.employer?.takeIf { e -> e.isNotBlank() }).joinToString(" · ")) }
                MutedText("Area: ${areaSummary(vet.areas)}")
                vet.valueChains.takeIf { it.isNotEmpty() }?.let { chains -> MutedText("Value chains: ${chains.joinToString(", ") { it.name }}") }
                val waiting = vet.associations.filter { it.status == "PENDING" }
                if (waiting.isNotEmpty()) Text("Waiting for ${waiting.joinToString(", ") { it.code.uppercase() }}", fontSize = 13.sp, color = androidx.compose.ui.graphics.Color(0xFFB45309))
                VetStatusChips(vet)
            }
        }
    }
}

/** One veterinarian, from GET /admin/vets/{id}, with the actions on them. */
@Composable
private fun SystemVetDetail(
    context: AdminContext,
    id: String,
    canChange: Boolean,
    vetCategories: List<SystemVetCategoryDto>,
    writer: SystemWriter,
    onListChanged: suspend () -> Unit,
    onEdit: (SystemVetDto) -> Unit,
    onInvitation: (Pair<String, SystemVetInvitationDto>) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val load = rememberAdminLoad(context, "system.vet.$id", SystemVetDto.serializer()) { context.api.systemVet(id) }
    var confirm by remember { mutableStateOf<SystemConfirmRequest?>(null) }
    val state = load.state
    val vet = state.value

    fun licence(vet: SystemVetDto, status: String) {
        val name = systemVetName(vet)
        writer.clear()
        confirm = SystemConfirmRequest(
            title = when (status) {
                "ACTIVE" -> "Make the licence of $name active again?"
                "SUSPENDED" -> "Suspend the licence of $name?"
                else -> "Mark the licence removed for $name?"
            },
            text = if (status == "ACTIVE") "They can sign in again." else "They are signed out and cannot sign in until the licence is active again.",
            confirm = when (status) {
                "ACTIVE" -> "Licence active again"
                "SUSPENDED" -> "Suspend licence"
                else -> "Licence removed"
            },
            failure = "The licence could not be changed.",
            destructive = status != "ACTIVE",
        ) {
            context.api.setSystemVetLicence(vet.id, status)
            load.load()
            onListChanged()
            when (status) {
                "ACTIVE" -> "$name: licence active."
                "SUSPENDED" -> "$name: licence suspended."
                else -> "$name: licence removed."
            }
        }
    }

    AdminList {
        item { SystemTopBar(onBack, state.loading) { scope.launch { load.load() } } }
        if (vet == null) {
            item { SystemLoadNote(state) }
            return@AdminList
        }
        item { ScreenTitle(systemVetName(vet), vetCategoryLabel(vet, vetCategories)) }
        item { VetStatusChips(vet) }
        item { SystemWriterNote(writer) }
        if (state.fromCache) item { SavedNote() }
        item {
            AdminCard {
                Text("Contact", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                LabelValue("Phone", vet.phone?.takeIf { it.isNotBlank() } ?: "—")
                LabelValue("Email", vet.email?.takeIf { it.isNotBlank() } ?: "—")
                LabelValue("National ID", vet.nationalId?.takeIf { it.isNotBlank() } ?: "—")
                LabelValue(
                    "Added",
                    when (vet.source) {
                        "SELF" -> "Registered themselves"
                        "ASSOCIATION" -> "By ${vet.addedBy.orEmpty().uppercase()}"
                        else -> "By an administrator"
                    } + (vet.createdAt?.let { " · ${dayOf(it)}" } ?: ""),
                )
            }
        }
        item {
            AdminCard {
                Text("Work", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                LabelValue("Category", vetCategoryLabel(vet, vetCategories))
                LabelValue("Licence", vet.licenceNumber?.takeIf { it.isNotBlank() } ?: "—")
                vet.licenceValidUntil?.let { LabelValue(if (vet.licenceExpired) "Expired" else "Valid until", dayOf(it)) }
                LabelValue("Works for", vet.worksFor?.let { systemWorksForLabel(it) } ?: "—")
                vet.employer?.takeIf { it.isNotBlank() }?.let { LabelValue("Employer", it) }
                vet.specialisation?.takeIf { it.isNotBlank() }?.let { LabelValue("Specialisation", it) }
                vet.yearsOfExperience?.let { LabelValue("Experience", systemCount(it, "year", "years")) }
                LabelValue("Value chains", vet.valueChains.joinToString(", ") { it.name }.ifBlank { "—" })
            }
        }
        item {
            AdminCard {
                Text("Where they work", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                if (vet.areas.isEmpty()) MutedText("No area yet.")
                vet.areas.forEach { area ->
                    Column {
                        Text(systemAreaLabel(area), fontSize = 14.sp, color = AdminInk)
                        listOfNotNull(area.within, area.district.takeIf { area.level != "DISTRICT" && area.level != "SECTOR" })
                            .filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }?.let { MutedText(it.joinToString(" · ")) }
                    }
                }
            }
        }
        if (vet.associations.isNotEmpty()) {
            item {
                AdminCard {
                    Text("Associations", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                    vet.associations.forEach { association ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(association.name.ifBlank { association.code.uppercase() }, fontSize = 14.sp, color = AdminInk, modifier = Modifier.weight(1f))
                            when {
                                association.paused -> StatusChip("Paused", ChipKind.WAIT)
                                association.status == "APPROVED" -> StatusChip("Approved", ChipKind.OK)
                                association.status == "REJECTED" -> StatusChip("Turned down", ChipKind.BAD)
                                else -> StatusChip("Waiting", ChipKind.WAIT)
                            }
                        }
                        association.note?.takeIf { it.isNotBlank() }?.let { MutedText(it) }
                    }
                }
            }
        }
        if (canChange) {
            item { SectionTitle("Actions") }
            item {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Edit details", enabled = !writer.busy) { onEdit(vet) }
                    if (vet.status == "INVITED") {
                        SecondaryButton("Send the activation link again", enabled = !writer.busy) {
                            writer.run("The activation link could not be sent.") {
                                val link = context.api.resendSystemVetInvitation(vet.id)
                                load.load()
                                onInvitation(systemVetName(vet) to link)
                                "A new activation link was sent to ${vet.email.orEmpty()}. Earlier links stop working."
                            }
                        }
                    }
                    if (vet.licenceStatus == "ACTIVE") {
                        SystemDangerButton("Suspend licence", enabled = !writer.busy) { licence(vet, "SUSPENDED") }
                        SystemDangerButton("Licence removed", enabled = !writer.busy) { licence(vet, "REMOVED") }
                    } else {
                        SecondaryButton("Licence active again", enabled = !writer.busy) { licence(vet, "ACTIVE") }
                    }
                }
            }
        }
    }

    SystemConfirmHost(confirm, writer) { confirm = null }
}

/** The activation link, given once: the vet also gets it by email. */
@Composable
internal fun SystemInvitationLinkDialog(name: String, invitation: SystemVetInvitationDto, onDone: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Activation link for $name", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = AdminInk) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MutedText("It was emailed to them. You can also send it yourself, for example by SMS. It is shown only now.")
                if (invitation.link.isNotBlank()) {
                    SelectionContainer { androidx.compose.material3.Text(invitation.link, fontSize = 13.sp, color = AdminInk) }
                }
                invitation.expiresAt?.let { MutedText("Works until ${dayOf(it)}.") }
                if (copied) Text("Copied.", fontSize = 13.sp, color = SystemSuccess)
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text("Done", color = AdminBlue, fontWeight = FontWeight.SemiBold) } },
        dismissButton = {
            if (invitation.link.isNotBlank()) {
                TextButton(onClick = { clipboard.setText(AnnotatedString(invitation.link)); copied = true }) {
                    Text("Copy link", color = AdminBlue)
                }
            }
        },
    )
}

/** The professional categories vets choose from (the web's VetCategoriesPanel). */
@Composable
private fun VetCategoriesSection(
    context: AdminContext,
    canChange: Boolean,
    load: AdminLoad<List<SystemVetCategoryDto>>,
    writer: SystemWriter,
    onSection: (String) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var licence by remember { mutableStateOf(false) }
    var nameError by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<Pair<SystemVetCategoryDto, String>?>(null) }
    var renameError by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<SystemConfirmRequest?>(null) }
    val state = load.state
    val list = state.value.orEmpty()

    fun update(category: SystemVetCategoryDto, body: SystemUpdateVetCategoryDto, done: String, onDone: () -> Unit = {}) {
        writer.run("${category.name} could not be changed.", onDone = onDone) {
            context.api.updateSystemVetCategory(category.code, body)
            load.load()
            done
        }
    }

    fun move(category: SystemVetCategoryDto, by: Int) {
        val index = list.indexOf(category)
        val other = list.getOrNull(index + by) ?: return
        // Swap places; the same number on both would leave them as they are.
        val mine = if (other.sortOrder == category.sortOrder) other.sortOrder + by else other.sortOrder
        writer.run("The order could not be changed.") {
            context.api.updateSystemVetCategory(category.code, SystemUpdateVetCategoryDto(sortOrder = mine))
            context.api.updateSystemVetCategory(other.code, SystemUpdateVetCategoryDto(sortOrder = category.sortOrder))
            load.load()
            "${category.name} moved ${if (by < 0) "up" else "down"}."
        }
    }

    AdminList {
        item { SystemTopBar(onBack, state.loading) { scope.launch { load.load() } } }
        item { ScreenTitle("Veterinarians", null) }
        item { SystemVetSectionChips("categories", onSection) }
        item {
            SectionTitle(
                "Professional categories · ${list.size}",
                "What vets and animal health workers choose when they register or are added. With \"Licence required\", they must give their licence number and the date it is valid until.",
            )
        }
        item { SystemWriterNote(writer) }
        item { SystemLoadNote(state) }
        if (state.value != null && list.isEmpty()) item { MutedText("No categories yet.") }
        items(list, key = { it.code }) { category ->
            val index = list.indexOf(category)
            AdminCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        category.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (category.active) AdminInk else AdminMuted,
                        modifier = Modifier.weight(1f),
                    )
                    if (category.active) StatusChip("On", ChipKind.OK) else StatusChip("Off · hidden from registration", ChipKind.NEUTRAL)
                }
                LabelValue("Vets", (category.vets ?: 0).toString())
                if (canChange) {
                    SystemCheckRow(
                        if (category.requiresLicence) "Licence required" else "Licence not asked",
                        category.requiresLicence,
                        enabled = !writer.busy,
                    ) { on ->
                        update(
                            category,
                            SystemUpdateVetCategoryDto(requiresLicence = on),
                            if (on) "${category.name}: licence required." else "${category.name}: no licence asked.",
                        )
                    }
                    SystemButtonRow {
                        SecondaryButton("Rename", enabled = !writer.busy) {
                            writer.clear()
                            renameError = null
                            renaming = category to category.name
                        }
                        SecondaryButton("Move up", enabled = !writer.busy && index > 0) { move(category, -1) }
                        SecondaryButton("Move down", enabled = !writer.busy && index < list.size - 1) { move(category, 1) }
                        SecondaryButton(if (category.active) "Turn off" else "Turn on", enabled = !writer.busy) {
                            update(
                                category,
                                SystemUpdateVetCategoryDto(active = !category.active),
                                if (category.active) "${category.name} turned off." else "${category.name} turned on.",
                            )
                        }
                        if ((category.vets ?: 0) == 0) {
                            SystemDangerButton("Delete", enabled = !writer.busy) {
                                writer.clear()
                                confirm = SystemConfirmRequest(
                                    title = "Delete ${category.name}?",
                                    text = "No vet is in it. It is removed from the list for good.",
                                    confirm = "Delete",
                                    failure = "${category.name} could not be deleted. Turn it off instead.",
                                ) {
                                    context.api.deleteSystemVetCategory(category.code)
                                    load.load()
                                    "${category.name} deleted."
                                }
                            }
                        }
                    }
                    if ((category.vets ?: 0) > 0) MutedText("In use: turn it off instead of deleting it.")
                } else {
                    LabelValue("Licence", if (category.requiresLicence) "Required" else "Not asked")
                }
            }
        }
        if (canChange) {
            item {
                AdminCard {
                    Text("Add a category", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                    SystemField("New category, e.g. Para-veterinarian", name, enabled = !writer.busy, error = nameError) {
                        name = it.take(80)
                        nameError = null
                    }
                    SystemCheckRow("Licence required", licence, enabled = !writer.busy) { licence = it }
                    SystemPrimaryButton("Add category", enabled = !writer.busy) {
                        val trimmed = name.trim().replace(Regex("\\s+"), " ")
                        if (trimmed.isEmpty()) {
                            nameError = "Enter the category's name."
                        } else {
                            writer.run("$trimmed could not be added.", onDone = { name = ""; licence = false }) {
                                context.api.addSystemVetCategory(SystemNewVetCategoryDto(name = trimmed, requiresLicence = licence))
                                load.load()
                                "$trimmed added."
                            }
                        }
                    }
                }
            }
        }
    }

    SystemConfirmHost(confirm, writer) { confirm = null }

    renaming?.let { (category, value) ->
        SystemFormDialog(
            title = "Rename ${category.name}",
            intro = null,
            submit = "Save",
            busy = writer.busy,
            error = renameError ?: writer.error,
            onSubmit = {
                val trimmed = value.trim()
                if (trimmed.isEmpty()) {
                    renameError = "Enter the category's name."
                } else {
                    update(category, SystemUpdateVetCategoryDto(name = trimmed), "Renamed $trimmed.") { renaming = null }
                }
            },
            onDismiss = { writer.error = null; renaming = null },
        ) {
            SystemField("Name", value, enabled = !writer.busy) { renaming = category to it.take(80); renameError = null }
        }
    }
}
