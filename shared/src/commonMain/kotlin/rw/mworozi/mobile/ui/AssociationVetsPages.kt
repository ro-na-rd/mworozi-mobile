package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.builtins.ListSerializer
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.net.AdminAreaDto
import rw.mworozi.mobile.net.AssociationVetDto
import rw.mworozi.mobile.net.AssociationVetRequestDto
import rw.mworozi.mobile.net.AuthMeDto
import rw.mworozi.mobile.net.NewAssociationVetDto
import rw.mworozi.mobile.net.PauseAssociationVetDto
import rw.mworozi.mobile.net.VetAreaDto
import rw.mworozi.mobile.net.VetAssociationDto
import rw.mworozi.mobile.net.VetCategoryDto
import rw.mworozi.mobile.net.VetOpenJobDto
import rw.mworozi.mobile.net.VetReportRowDto
import rw.mworozi.mobile.net.VetReportsDto
import rw.mworozi.mobile.net.VetWorkDto
import rw.mworozi.mobile.net.VetWorkingHoursDto
import rw.mworozi.mobile.net.VisitReportDocDto
import rw.mworozi.mobile.net.VisitReportDto
import rw.mworozi.mobile.net.addAssociationVet
import rw.mworozi.mobile.net.addExistingAssociationVetFound
import rw.mworozi.mobile.net.approveAssociationVet
import rw.mworozi.mobile.net.associationVet
import rw.mworozi.mobile.net.associationVetReport
import rw.mworozi.mobile.net.associationVetReports
import rw.mworozi.mobile.net.associationVetWork
import rw.mworozi.mobile.net.associationVets
import rw.mworozi.mobile.net.rejectAssociationVet
import rw.mworozi.mobile.net.vetCategories

// The web's Veterinarians section for associations: the vets working with you, pending registrations, one vet's page
// with their work, adding a vet (new, or already on mworozi), and the vets' visit reports on the member farms.

private fun roleKey(me: AuthMeDto) = me.activeRoleId ?: "own"

private fun vetName(v: AssociationVetDto) = "${v.firstName} ${v.lastName}".trim().ifBlank { v.email.orEmpty() }

private fun categoryOf(v: AssociationVetDto) =
    v.categoryName?.takeIf { it.isNotBlank() } ?: wordsOf(v.category)

private val WORKS_FOR = listOf(
    "PRIVATE_PRACTICE" to "Private practice",
    "GOVERNMENT" to "Government office",
    "MANDATE_COMPANY" to "Mandate company",
    "ASSOCIATION" to "Employed by an association",
)

private fun worksForLabel(code: String?) = WORKS_FOR.firstOrNull { it.first == code }?.second ?: wordsOf(code)

/** "Gicumbi district · Gasabo: Remera, Kimironko". */
private fun areaSummary(areas: List<VetAreaDto>): String =
    areas.groupBy { it.district ?: it.name }.map { (district, list) ->
        if (list.any { it.level == "DISTRICT" }) "$district district" else "$district: ${list.joinToString(", ") { it.name }}"
    }.joinToString(" · ")

/** How they came: registered themselves, added by this association, another one, or the national level. */
private fun howOf(v: AssociationVetDto, mine: String?): String = when (v.source) {
    "SELF" -> "Registered themselves"
    "ASSOCIATION" -> if (v.addedBy != null && v.addedBy == mine) "Added by you" else "Added by ${v.addedBy.orEmpty().uppercase()}"
    else -> "Added by the national level"
}

@Composable
private fun LicenceChip(v: AssociationVetDto) {
    when {
        v.licenceNumber.isNullOrBlank() -> StatusChip("No licence needed", ChipKind.NEUTRAL)
        v.licenceExpired -> StatusChip("Licence expired", ChipKind.BAD)
        v.licenceValidUntil != null -> StatusChip("Licence valid to ${dayOf(v.licenceValidUntil)}", ChipKind.OK)
        else -> StatusChip("Licence given", ChipKind.OK)
    }
}

@Composable
private fun AccountChip(r: AssociationVetRequestDto) {
    when {
        r.request.paused -> StatusChip(r.request.pausedUntil?.let { "Paused until ${dayOf(it)}" } ?: "Paused", ChipKind.WAIT)
        r.vet.status == "INVITED" -> StatusChip("Not activated yet", ChipKind.WAIT)
        r.vet.status == "SUSPENDED" -> StatusChip("Suspended", ChipKind.BAD)
        else -> StatusChip("Active", ChipKind.OK)
    }
}

@Composable
private fun AnswerChip(a: VetAssociationDto) {
    when {
        a.status == "APPROVED" && a.paused -> StatusChip("Paused", ChipKind.WAIT)
        a.status == "APPROVED" -> StatusChip("Approved", ChipKind.OK)
        a.status == "REJECTED" -> StatusChip("Turned down", ChipKind.BAD)
        else -> StatusChip("Waiting", ChipKind.WAIT)
    }
}

private fun matches(r: AssociationVetRequestDto, term: String): Boolean {
    if (term.isBlank()) return true
    val v = r.vet
    return listOfNotNull(v.firstName, v.lastName, v.phone, v.email, v.licenceNumber).joinToString(" ").lowercase().contains(term.trim().lowercase())
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VetRow(r: AssociationVetRequestDto, mine: String?, showHow: Boolean, onOpen: () -> Unit) {
    val v = r.vet
    AdminCard(onClick = onOpen) {
        Text(vetName(v), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
        MutedText(listOfNotNull(categoryOf(v), v.phone).filter { it.isNotBlank() }.joinToString(" · "))
        areaSummary(v.areas).takeIf { it.isNotBlank() }?.let { MutedText(it) }
        if (showHow) MutedText(howOf(v, mine))
        if (r.request.status == "REJECTED") r.request.note?.takeIf { it.isNotBlank() }?.let { MutedText("Reason: $it") }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when (r.request.status) {
                "APPROVED" -> AccountChip(r)
                "REJECTED" -> StatusChip("Turned down", ChipKind.BAD)
                else -> StatusChip("Waiting · asked ${r.request.requestedAt?.let(::dayOf).orEmpty()}", ChipKind.WAIT)
            }
            LicenceChip(v)
        }
    }
}

// ---------- working with you ----------

/** The vets working with the association; a row opens their page. "Add a veterinarian" for those who may. */
@Composable
internal fun AssociationVetsPage(
    context: AdminContext,
    me: AuthMeDto,
    onBack: () -> Unit,
    onOpenRegistrations: () -> Unit,
) {
    val list = rememberAdminLoad(context, "assoc.vets.${roleKey(me)}", ListSerializer(AssociationVetRequestDto.serializer())) {
        context.api.associationVets()
    }
    var openVet by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var added by remember { mutableStateOf<String?>(null) }
    var search by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("ALL") }
    val mayChange = associationMayChange(me, AssociationArea.VETS)
    val opened = openVet

    when {
        adding -> AddVetScreen(context, me, onBack = { adding = false }) { text ->
            adding = false
            added = text
            list.refresh()
        }
        opened != null -> AssociationVetDetail(context, me, opened, onBack = { openVet = null }, onChanged = { list.refresh() })
        else -> {
            val s = list.state
            val all = s.value.orEmpty()
            val working = all.filter { it.request.status == "APPROVED" }
            val waiting = all.count { it.request.status == "PENDING" }
            val categories = working.map { it.vet.category to categoryOf(it.vet) }.distinct()
            val shown = working.filter { (category == "ALL" || it.vet.category == category) && matches(it, search) }
            AdminList {
                item { BackButton(onBack) }
                item { ScreenTitle("Vets working with you", "The vets and animal health workers working with your association.") }
                if (mayChange) item { AssocButton("Add a veterinarian") { added = null; adding = true } }
                added?.let { item { ActionNote(it, error = false) } }
                if (s.fromCache) item { SavedNote() }
                if (s.notAllowed) item { MutedText("Your role cannot see the veterinarians.") }
                if (s.value == null) {
                    item { LoadingOrMessage(s) }
                } else {
                    item {
                        TileGrid(
                            listOf(
                                "Working with you" to working.size.toString(),
                                "Paused" to working.count { it.request.paused }.toString(),
                                "Not activated yet" to working.count { it.vet.status == "INVITED" }.toString(),
                                "Licence expired" to working.count { it.vet.licenceExpired }.toString(),
                            ),
                        )
                    }
                    if (waiting > 0) {
                        item {
                            AdminCard(onClick = onOpenRegistrations) {
                                Text(
                                    if (waiting == 1) "1 veterinarian is waiting for your answer." else "$waiting veterinarians are waiting for your answer.",
                                    fontSize = 14.sp,
                                    color = AdminInk,
                                )
                                Text("Open vet registrations ›", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = AdminBlue)
                            }
                        }
                    }
                    item { AssocField(search, "Name, phone, email or licence") { search = it } }
                    if (categories.size > 1) {
                        item { AssocChoices(listOf("ALL" to "All") + categories, category) { category = it } }
                    }
                    if (shown.isEmpty()) {
                        item {
                            MutedText(
                                if (search.isNotBlank() || category != "ALL") "No veterinarian matches."
                                else "No veterinarian works with your association yet. Add one, or answer the registrations.",
                            )
                        }
                    }
                    items(shown, key = { it.vet.id }) { r -> VetRow(r, me.association?.code, showHow = true) { openVet = r.vet.id } }
                }
                item { RefreshButton(s.loading) { list.refresh() } }
            }
        }
    }
}

// ---------- pending registrations ----------

/** Vets who asked to work with the association, waiting or turned down. A row opens the application to answer it. */
@Composable
internal fun AssociationVetRegistrationsPage(context: AdminContext, me: AuthMeDto, onBack: () -> Unit) {
    val list = rememberAdminLoad(context, "assoc.vets.${roleKey(me)}", ListSerializer(AssociationVetRequestDto.serializer())) {
        context.api.associationVets()
    }
    var openVet by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf("PENDING") }
    var search by remember { mutableStateOf("") }
    val opened = openVet
    if (opened != null) {
        AssociationVetDetail(context, me, opened, onBack = { openVet = null }, onChanged = { list.refresh() })
        return
    }
    val s = list.state
    val all = s.value.orEmpty().filter { it.request.status != "APPROVED" }
    val pending = all.filter { it.request.status == "PENDING" }.sortedBy { it.request.requestedAt.orEmpty() }
    val rejected = all.filter { it.request.status == "REJECTED" }
    val shown = when (filter) {
        "PENDING" -> pending
        "REJECTED" -> rejected
        else -> pending + rejected
    }.filter { matches(it, search) }
    AdminList {
        item { BackButton(onBack) }
        item {
            ScreenTitle(
                "Vet registrations",
                "Vets who asked to work with your association. Open one to check it, then answer: they are told straight away.",
            )
        }
        if (s.fromCache) item { SavedNote() }
        if (s.notAllowed) item { MutedText("Your role cannot see the veterinarians.") }
        if (s.value == null) {
            item { LoadingOrMessage(s) }
        } else {
            item {
                TileGrid(
                    listOf(
                        "Waiting for your answer" to pending.size.toString(),
                        "Turned down" to rejected.size.toString(),
                        "Licence expired, waiting" to pending.count { it.vet.licenceExpired }.toString(),
                    ),
                )
            }
            item {
                AssocChoices(
                    listOf("PENDING" to "Waiting (${pending.size})", "REJECTED" to "Turned down (${rejected.size})", "ALL" to "All"),
                    filter,
                ) { filter = it }
            }
            item { AssocField(search, "Name, phone, email or licence") { search = it } }
            if (shown.isEmpty()) {
                item {
                    MutedText(
                        when {
                            search.isNotBlank() -> "No registration matches your search."
                            filter == "PENDING" -> "All caught up: no veterinarian is waiting for your answer."
                            else -> "None turned down."
                        },
                    )
                }
            }
            items(shown, key = { it.vet.id }) { r -> VetRow(r, me.association?.code, showHow = false) { openVet = r.vet.id } }
        }
        item { RefreshButton(s.loading) { list.refresh() } }
    }
}

// ---------- one vet ----------

/** One vet: who they are, their work with the members (when they work with you), and what can be done. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssociationVetDetail(
    context: AdminContext,
    me: AuthMeDto,
    vetId: String,
    onBack: () -> Unit,
    onChanged: () -> Unit,
) {
    val load = rememberAdminLoad(context, "assoc.vet.$vetId", AssociationVetRequestDto.serializer()) { context.api.associationVet(vetId) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var dialogError by remember { mutableStateOf<String?>(null) }
    val mayChange = associationMayChange(me, AssociationArea.VETS)

    fun act(success: String, block: suspend () -> Unit) {
        busy = true
        note = null
        dialogError = null
        scope.launch {
            val error = associationWrite(context.onSessionEnded, block)
            busy = false
            if (error == null) {
                dialog = null
                note = success to false
                load.refresh()
                onChanged()
            } else if (dialog != null) {
                dialogError = error
            } else {
                note = error to true
            }
        }
    }

    val s = load.state
    val r = s.value
    AdminList {
        item { BackButton(onBack) }
        if (r == null) {
            item { ScreenTitle("Veterinarian", null) }
            if (s.notAllowed) item { MutedText("Your role cannot see this veterinarian.") }
            item { LoadingOrMessage(s) }
            return@AdminList
        }
        val v = r.vet
        val status = r.request.status
        val paused = status == "APPROVED" && r.request.paused
        val name = vetName(v)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ScreenTitle(name, listOfNotNull(categoryOf(v), v.specialisation).filter { it.isNotBlank() }.joinToString(" · "))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    when {
                        paused -> StatusChip(r.request.pausedUntil?.let { "Paused until ${dayOf(it)}" } ?: "Paused", ChipKind.WAIT)
                        status == "APPROVED" -> StatusChip("Works with you", ChipKind.OK)
                        status == "REJECTED" -> StatusChip("Turned down", ChipKind.BAD)
                        else -> StatusChip("Waiting for your answer", ChipKind.WAIT)
                    }
                    LicenceChip(v)
                    if (status == "APPROVED") AccountChip(r.copy(request = r.request.copy(paused = false)))
                }
                listOfNotNull(v.phone, v.email).filter { it.isNotBlank() }.forEach { Text(it, fontSize = 14.sp, color = AdminInk) }
            }
        }
        if (s.fromCache) item { SavedNote() }
        note?.let { (text, error) -> item { ActionNote(text, error) } }
        if (paused) {
            item {
                AdminCard {
                    Text(
                        r.request.pausedUntil?.let { "Access paused until ${dayOf(it)}" } ?: "Access paused until you resume it",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AdminInk,
                    )
                    r.request.pauseReason?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 14.sp, color = AdminInk) }
                    MutedText("Meanwhile they do not get your value chain's workspace and you cannot assign them; visits they already took stay theirs.")
                }
            }
        }
        if (status == "REJECTED") {
            r.request.note?.takeIf { it.isNotBlank() }?.let { reason ->
                item {
                    AdminCard {
                        Text("Turned down", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AssocRed)
                        Text(reason, fontSize = 14.sp, color = AdminInk)
                        MutedText(listOfNotNull(r.request.decidedAt?.let(::dayOf), r.request.decidedBy).joinToString(" · "))
                    }
                }
            }
        }
        if (mayChange) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (status != "APPROVED") {
                        AssocButton(if (busy) "Saving…" else if (status == "REJECTED") "Approve after all" else "Approve", enabled = !busy) {
                            act("$name approved. They can now work with your members.") { context.api.approveAssociationVet(v.id) }
                        }
                    }
                    if (status == "APPROVED" && v.status == "INVITED" && v.addedBy != null && v.addedBy == me.association?.code) {
                        AssocButton("Send the activation link again", enabled = !busy) {
                            act("A new activation link was sent to ${v.email.orEmpty()}.") { context.api.resendAssociationVetInvitation(v.id) }
                        }
                    }
                    if (paused) {
                        AssocButton("Resume access", enabled = !busy) {
                            act("$name can work with your association again. They are told.") { context.api.resumeAssociationVet(v.id) }
                        }
                    } else if (status == "APPROVED") {
                        AssocButton("Pause access", enabled = !busy) { dialogError = null; dialog = "pause" }
                    }
                    if (status != "REJECTED") {
                        AssocButton(if (status == "APPROVED") "Remove from association" else "Turn down", enabled = !busy, color = AssocRed) {
                            dialogError = null
                            dialog = "reject"
                        }
                    }
                }
            }
        }
        if (status == "APPROVED") {
            item { VetWorkSections(context, v.id, paused) }
        }
        item {
            DetailSection("Licence & profession") {
                LabelValue("Category", categoryOf(v))
                LabelValue("Licence number", v.licenceNumber?.takeIf { it.isNotBlank() } ?: "Not needed for this category")
                v.licenceValidUntil?.let { LabelValue("Valid until", dayOf(it) + if (v.licenceExpired) " · expired" else "") }
                v.specialisation?.takeIf { it.isNotBlank() }?.let { LabelValue("Specialisation", it) }
                v.yearsOfExperience?.let { LabelValue("Experience", if (it == 1) "1 year" else "$it years") }
                LabelValue("Works for", listOfNotNull(worksForLabel(v.worksFor), v.employer).filter { it.isNotBlank() }.joinToString(" · "))
                LabelValue("National ID", v.nationalId ?: "—")
                if (status == "PENDING") {
                    MutedText("Compare their name and national ID with their ID card when you call or meet them, before you approve.")
                }
            }
        }
        item {
            DetailSection("Where they work") {
                if (v.areas.isEmpty()) MutedText("No area given.")
                v.areas.groupBy { it.district ?: it.name }.forEach { (district, list) ->
                    Text(district, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AdminInk)
                    MutedText(
                        list.joinToString(", ") { a ->
                            if (a.level == "DISTRICT") "Whole district" else listOfNotNull(a.name, a.within).joinToString(", ")
                        },
                    )
                }
                if (status != "APPROVED") MutedText("Your members' requests in these areas can reach them once they work with you.")
            }
        }
        item {
            DetailSection("History") {
                LabelValue(
                    if (v.source == "SELF") "Asked to work with you" else howOf(v, me.association?.code),
                    r.request.requestedAt?.let(::dayOf) ?: "—",
                )
                if (status != "PENDING") {
                    LabelValue(
                        if (status == "APPROVED") "Approved" else "Turned down",
                        listOfNotNull(r.request.decidedAt?.let(::dayOf), r.request.decidedBy).joinToString(" · ").ifBlank { "—" },
                    )
                }
                if (paused) {
                    LabelValue("Paused", listOfNotNull(r.request.pausedAt?.let(::dayOf), r.request.pausedBy).joinToString(" · ").ifBlank { "—" })
                }
                if (status == "APPROVED") {
                    if (v.status == "INVITED") MutedText("Account not activated yet. The link was emailed to ${v.email.orEmpty()}.")
                    else MutedText("Account active. Signs in with ${v.email.orEmpty()}.")
                }
            }
        }
        if (v.associations.isNotEmpty()) {
            item {
                DetailSection("Associations") {
                    v.associations.forEach { a ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(a.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AdminInk)
                                a.categoryName?.let { MutedText(it) }
                            }
                            AnswerChip(a)
                        }
                    }
                }
            }
        }
        item { RefreshButton(s.loading) { load.refresh() } }
    }

    when (dialog) {
        "pause" -> PauseVetDialog(
            name = vetName(r?.vet ?: AssociationVetDto()),
            busy = busy,
            error = dialogError,
            onConfirm = { reason, until ->
                val current = r ?: return@PauseVetDialog
                val id = current.vet.id
                act(
                    if (until != null) "${vetName(current.vet)} is paused until $until. They are told."
                    else "${vetName(current.vet)} is paused until you resume them. They are told.",
                ) { context.api.pauseAssociationVet(id, PauseAssociationVetDto(reason, until)) }
            },
            onDismiss = { dialog = null },
        )
        "reject" -> {
            val approved = r?.request?.status == "APPROVED"
            val name = vetName(r?.vet ?: AssociationVetDto())
            AssocReasonDialog(
                title = if (approved) "Remove $name from your association?" else "Turn down $name?",
                text = if (approved) {
                    "They stop working with your association and receiving your value chain's requests. They are told, with your reason."
                } else {
                    "They are told, with your reason, and can fix it and ask again."
                },
                label = "Reason",
                confirm = if (approved) "Remove" else "Turn down",
                busy = busy,
                error = dialogError,
                minLength = 1,
                onConfirm = { reason ->
                    val id = r?.vet?.id ?: return@AssocReasonDialog
                    act(if (approved) "$name was removed from your association." else "$name was turned down.") {
                        context.api.rejectAssociationVet(id, reason)
                    }
                },
                onDismiss = { dialog = null },
            )
        }
    }
}

@Composable
internal fun DetailSection(title: String, content: @Composable () -> Unit) {
    AdminCard {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
        content()
    }
}

/** Pausing a vet: the reason (they see it) and, optionally, the last day; else until the association resumes them. */
@Composable
private fun PauseVetDialog(name: String, busy: Boolean, error: String?, onConfirm: (String, String?) -> Unit, onDismiss: () -> Unit) {
    var reason by remember { mutableStateOf("") }
    var until by remember { mutableStateOf("") }
    val untilOk = until.isBlank() || isIsoDay(until.trim())
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Pause $name's access?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "They stay approved, but while paused they do not get your value chain's workspace or its farmers' requests, " +
                        "and you cannot assign them. Visits they already took stay theirs. They are told, with your reason.",
                    fontSize = 14.sp,
                    color = AdminInk,
                )
                AssocField(reason, "Reason", enabled = !busy, singleLine = false) { reason = it.take(500) }
                AssocField(until, "Paused until (YYYY-MM-DD, optional)", enabled = !busy) { until = it.take(10) }
                if (!untilOk) ActionNote("Enter the day as YYYY-MM-DD, or leave it empty.", error = true)
                MutedText("The last day paused: it resumes by itself the day after. Leave it empty to pause until you resume them.")
                error?.let { ActionNote(it, error = true) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(reason.trim(), until.trim().ifBlank { null }) },
                enabled = !busy && reason.isNotBlank() && untilOk,
            ) { Text(if (busy) "Saving…" else "Pause access", color = AssocRed, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } },
    )
}

// ---------- a vet's work with the member farms ----------

private fun duration(minutes: Int): String = when {
    minutes < 60 -> "${minutes.coerceAtLeast(1)} min"
    minutes < 48 * 60 -> "${(minutes + 30) / 60} h"
    else -> "${(minutes + 720) / 1440} days"
}

private val DAYS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

/** Working hours, days with the same hours together: "Mon–Fri 08:00–17:00". */
private fun hoursText(hours: List<VetWorkingHoursDto>): List<String> {
    val sorted = hours.sortedBy { (it.weekday + 6) % 7 }
    val groups = mutableListOf<IntArray>()
    val times = mutableListOf<Pair<String, String>>()
    sorted.forEach { h ->
        val last = groups.lastOrNull()
        if (last != null && times.last() == (h.from to h.to) && (last[1] + 1) % 7 == h.weekday) {
            last[1] = h.weekday
        } else {
            groups.add(intArrayOf(h.weekday, h.weekday))
            times.add(h.from to h.to)
        }
    }
    return groups.mapIndexed { i, g ->
        val days = DAYS.getOrElse(g[0]) { "" } + if (g[0] == g[1]) "" else "–" + DAYS.getOrElse(g[1]) { "" }
        "$days ${times[i].first}–${times[i].second}"
    }
}

private fun jobWhen(j: VetOpenJobDto): String = when {
    j.state == "UNDER_WAY" -> "Now"
    j.slotStart != null -> "${j.slotStart.take(10)} · ${j.slotStart.drop(11).take(5)}"
    j.plannedOn != null -> j.plannedOn + (j.plannedAt?.let { " · ${it.take(5)}" } ?: "")
    else -> "Asked ${j.since?.let(::dayOf).orEmpty()}"
}

private fun jobState(state: String): Pair<String, ChipKind> = when (state) {
    "UNDER_WAY" -> "At the farm" to ChipKind.OK
    "TO_ANSWER" -> "To answer" to ChipKind.WAIT
    "BOOKED" -> "Booked" to ChipKind.OK
    "PLANNED" -> "Planned" to ChipKind.OK
    "NO_DAY" -> "No day yet" to ChipKind.NEUTRAL
    else -> wordsOf(state) to ChipKind.NEUTRAL
}

/** The figures of the last 90 days, the requests still with them, their reports and ratings, and their status now. */
@Composable
private fun VetWorkSections(context: AdminContext, vetId: String, paused: Boolean) {
    val load = rememberAdminLoad(context, "assoc.vet.work.$vetId", VetWorkDto.serializer()) { context.api.associationVetWork(vetId) }
    var openReport by remember { mutableStateOf<String?>(null) }
    val s = load.state
    val w = s.value
    if (w == null) {
        LoadingOrMessage(s)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val f = w.figures
        val missed = f.declined + f.unanswered
        SectionTitle("Their work with your members", "The last ${f.days} days.")
        TileGrid(
            listOf(
                "Visits" to f.visits.toString(),
                "Rating" to (f.rating?.let { "${(it * 10).toInt() / 10.0} ★" } ?: "–"),
                "Usually accepts within" to (f.acceptMinutes?.let(::duration) ?: "–"),
                "Could not come" to (if (f.asked > 0) "$missed / ${f.asked}" else "–"),
            ),
        )
        MutedText(
            listOf(
                if (f.visits > 0) countOf(f.farms, "member farm visited", "member farms visited") else "No visit on your members' farms",
                if (f.ratings > 0) countOf(f.ratings, "rating", "ratings") else "No rating yet",
                "${f.declined} declined · ${f.unanswered} not answered",
            ).joinToString(" · "),
        )
        if (w.coverage.total > 0) {
            MutedText("Covers ${w.coverage.near} of your ${w.coverage.total} member farms within 5 km · ${w.coverage.inside} inside their areas.")
        }
        w.now?.let { now ->
            DetailSection("Right now") {
                if (paused) ActionNote("Paused by you: you cannot assign them until you resume them.", error = true)
                val (label, kind) = when (now.status) {
                    "AVAILABLE" -> "Available" to ChipKind.OK
                    "BUSY" -> "Busy" to ChipKind.WAIT
                    "AWAY" -> "Away" to ChipKind.NEUTRAL
                    else -> wordsOf(now.status) to ChipKind.NEUTRAL
                }
                StatusChip(label, kind)
                listOfNotNull(now.statusNote, now.statusUntil?.let { "until ${it.replace('T', ' ')}" })
                    .takeIf { it.isNotEmpty() }?.let { MutedText(it.joinToString(" · ")) }
                val hours = hoursText(now.hours)
                LabelValue("Hours", if (hours.isEmpty()) "Not set" else hours.joinToString(" · "))
                LabelValue(
                    "Workload",
                    "${countOf(now.openRequests, "visit to do", "visits to do")} · ${countOf(now.bookings, "booking to come", "bookings to come")}",
                )
                MutedText("All farms, yours and others'.")
            }
        }
        DetailSection("Open work · ${w.open.size}") {
            if (w.open.isEmpty()) MutedText("No member farmer is waiting for this vet.")
            w.open.forEach { j ->
                HorizontalDivider(color = AdminLine)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(j.farm, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AdminInk)
                        MutedText(listOfNotNull(j.farmer, j.farmerPhone).joinToString(" · "))
                        MutedText("${jobWhen(j)} · ${j.code}")
                        Text(j.reason + if (j.urgency == "TODAY") " · Urgent" else "", fontSize = 13.sp, color = AdminInk)
                    }
                    val (label, kind) = jobState(j.state)
                    StatusChip(label, kind)
                }
            }
        }
        DetailSection("Visit reports · latest ${w.reports.size}") {
            if (w.reports.isEmpty()) MutedText("No visit report on your members' farms yet.")
            w.reports.forEach { rep ->
                HorizontalDivider(color = AdminLine)
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text("${dayOf(rep.report.completedAt)} · ${rep.farm}", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AdminInk)
                    MutedText(listOfNotNull(rep.farmer, rep.reason).joinToString(" · "))
                    Text(rep.report.diagnosis ?: "No diagnosis given", fontSize = 13.sp, color = AdminInk)
                    TextButton(onClick = { openReport = if (openReport == rep.id) null else rep.id }) {
                        Text(if (openReport == rep.id) "Hide the report" else "Show the report", color = AdminBlue)
                    }
                    if (openReport == rep.id) {
                        rep.details?.takeIf { it.isNotBlank() }?.let { LabelValue("The farmer said", it) }
                        VisitReportLines(rep.report)
                    }
                }
            }
        }
        DetailSection("What farmers say") {
            if (w.ratings.isEmpty()) MutedText("No member farmer has rated a visit yet.")
            w.ratings.forEach { rating ->
                HorizontalDivider(color = AdminLine)
                Text("★".repeat(rating.stars.coerceIn(0, 5)) + "☆".repeat((5 - rating.stars).coerceIn(0, 5)), fontSize = 14.sp, color = AdminBlue)
                MutedText(listOfNotNull(rating.farmer, rating.farm, rating.on).joinToString(" · "))
                Text(rating.note?.takeIf { it.isNotBlank() } ?: "No comment", fontSize = 13.sp, color = AdminInk)
            }
        }
        if (s.fromCache) SavedNote()
    }
}

@Composable
private fun VisitReportLines(report: VisitReportDto) {
    LabelValue("Found", report.findings.ifBlank { "—" })
    report.diagnosis?.takeIf { it.isNotBlank() }?.let { LabelValue("Diagnosis", it) }
    report.treatment?.takeIf { it.isNotBlank() }?.let { LabelValue("Treatment", it) }
    report.advice?.takeIf { it.isNotBlank() }?.let { LabelValue("Advice", it) }
    report.animals?.let { LabelValue("Animals treated", it.toString()) }
    report.vaccinations?.let { LabelValue("Vaccinated", it.toString()) }
    report.followUpOn?.let { LabelValue("Next visit", listOfNotNull(it, report.followUpCode).joinToString(" · ")) }
}

// ---------- adding a vet ----------

/** Adding a vet: someone new gets the full form and an activation link; someone on mworozi is found by phone, email or licence. */
@Composable
private fun AddVetScreen(context: AdminContext, me: AuthMeDto, onBack: () -> Unit, onAdded: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val categories = rememberAdminLoad(context, "assoc.vet.categories", ListSerializer(VetCategoryDto.serializer())) {
        context.api.vetCategories()
    }
    var mode by remember { mutableStateOf("new") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var identifier by remember { mutableStateOf("") }
    var first by remember { mutableStateOf("") }
    var last by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var nationalId by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    var licence by remember { mutableStateOf("") }
    var licenceUntil by remember { mutableStateOf("") }
    var worksFor by remember { mutableStateOf<String?>(null) }
    var employer by remember { mutableStateOf("") }
    var specialisation by remember { mutableStateOf("") }
    var years by remember { mutableStateOf("") }
    var areas by remember { mutableStateOf<List<VetAreaDto>>(emptyList()) }
    val association = me.association?.name ?: "your association"

    val needsLicence = categories.state.value.orEmpty().firstOrNull { it.code == category }?.requiresLicence == true
    val needsEmployer = worksFor == "MANDATE_COMPANY" || worksFor == "GOVERNMENT"
    val problems = buildList {
        if (first.isBlank()) add("their first name")
        if (last.isBlank()) add("their last name")
        if (phone.isBlank()) add("their phone")
        if (!email.contains('@')) add("their email")
        if (nationalId.isNotBlank() && nationalId.length != 16) add("a 16-digit national ID")
        if (category == null) add("their category")
        if (needsLicence && licence.isBlank()) add("the licence number")
        if (licenceUntil.isNotBlank() && !isIsoDay(licenceUntil)) add("the licence end date as YYYY-MM-DD")
        if (worksFor == null) add("who they work for")
        if (needsEmployer && employer.isBlank()) add(if (worksFor == "GOVERNMENT") "the office" else "the company")
        if ((years.toIntOrNull() ?: 0) > 60) add("years of experience from 0 to 60")
        if (areas.isEmpty()) add("at least one area where they work")
    }

    fun submit() {
        busy = true
        error = null
        scope.launch {
            var text = ""
            val failed = associationWrite(context.onSessionEnded) {
                if (mode == "existing") {
                    val added = context.api.addExistingAssociationVetFound(identifier.trim())
                    text = "${vetName(added.vet)} now works with $association. They were told."
                } else {
                    context.api.addAssociationVet(
                        NewAssociationVetDto(
                            firstName = first.trim(),
                            lastName = last.trim(),
                            phone = phone.trim(),
                            email = email.trim(),
                            nationalId = nationalId.trim().ifBlank { null },
                            category = category.orEmpty(),
                            licenceNumber = licence.trim().ifBlank { null },
                            licenceValidUntil = licenceUntil.trim().ifBlank { null },
                            worksFor = worksFor.orEmpty(),
                            employer = employer.trim().ifBlank { null },
                            specialisation = specialisation.trim().ifBlank { null },
                            yearsOfExperience = years.toIntOrNull(),
                            areaIds = areas.map { it.id },
                        ),
                    )
                    text = "${first.trim()} ${last.trim()} added to $association. The activation link was sent to ${email.trim()}."
                }
            }
            busy = false
            if (failed == null) onAdded(text) else error = failed
        }
    }

    AdminList {
        item { BackButton(onBack) }
        item { ScreenTitle("Add a veterinarian", "They work in your value chain with $association.") }
        item { AssocChoices(listOf("new" to "New to mworozi", "existing" to "Already on mworozi"), mode, enabled = !busy) { mode = it; error = null } }
        if (mode == "existing") {
            item {
                MutedText(
                    "They registered themselves, or another association or the national level added them. Once added, they work " +
                        "with $association straight away; a request they sent is approved.",
                )
            }
            item { AssocField(identifier, "Phone number, email or licence number", enabled = !busy) { identifier = it.take(254) } }
            error?.let { item { ActionNote(it, error = true) } }
            item { AssocButton(if (busy) "Adding…" else "Add to my association", enabled = !busy && identifier.isNotBlank()) { submit() } }
        } else {
            item { AssocField(first, "First name", enabled = !busy) { first = it.take(100) } }
            item { AssocField(last, "Last name", enabled = !busy) { last = it.take(100) } }
            item { AssocField(phone, "Phone", enabled = !busy, keyboard = KeyboardType.Phone) { phone = it.filter { c -> c.isDigit() || c == '+' }.take(13) } }
            item { AssocField(email, "Email", enabled = !busy, keyboard = KeyboardType.Email) { email = it.trim() } }
            item { AssocField(nationalId, "National ID (optional)", enabled = !busy, keyboard = KeyboardType.Number) { nationalId = it.filter(Char::isDigit).take(16) } }
            item { SectionTitle("Category") }
            item {
                val list = categories.state.value
                if (list == null) LoadingOrMessage(categories.state)
                else AssocChoices(list.filter { it.active }.map { it.code to it.name }, category, enabled = !busy) { category = it }
            }
            item { AssocField(licence, if (needsLicence) "Licence number" else "Licence number (optional)", enabled = !busy) { licence = it.take(40) } }
            item { AssocField(licenceUntil, "Licence valid until (YYYY-MM-DD, optional)", enabled = !busy) { licenceUntil = it.take(10) } }
            item { SectionTitle("Works for") }
            item { AssocChoices(WORKS_FOR, worksFor, enabled = !busy) { worksFor = it } }
            item {
                AssocField(
                    employer,
                    when (worksFor) {
                        "GOVERNMENT" -> "Office"
                        "PRIVATE_PRACTICE" -> "Practice name (optional)"
                        "ASSOCIATION" -> "Association (optional)"
                        else -> "Company"
                    },
                    enabled = !busy,
                ) { employer = it.take(120) }
            }
            item { AssocField(specialisation, "Specialisation (optional), e.g. Poultry health", enabled = !busy) { specialisation = it.take(120) } }
            item { AssocField(years, "Years of experience (optional)", enabled = !busy, keyboard = KeyboardType.Number) { years = it.filter(Char::isDigit).take(2) } }
            item { SectionTitle("Where they work", "Add the districts or sectors they cover. Farmers near them find them.") }
            item { VetAreaPicker(context, areas, enabled = !busy) { areas = it } }
            if (problems.isNotEmpty()) item { MutedText("Still needed: ${problems.joinToString(", ")}.") }
            error?.let { item { ActionNote(it, error = true) } }
            item { AssocButton(if (busy) "Adding…" else "Add and send the link", enabled = !busy && problems.isEmpty()) { submit() } }
        }
    }
}

/** Choosing districts, or sectors of a district: province, then district, then the whole district or some of its sectors. */
@Composable
private fun VetAreaPicker(context: AdminContext, chosen: List<VetAreaDto>, enabled: Boolean, onChange: (List<VetAreaDto>) -> Unit) {
    var province by remember { mutableStateOf<AdminAreaDto?>(null) }
    var district by remember { mutableStateOf<AdminAreaDto?>(null) }
    var options by remember { mutableStateOf<List<AdminAreaDto>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(province?.id, district?.id) {
        loading = true
        problem = null
        options = try {
            val parent = district ?: province
            if (parent == null) context.api.provinces() else context.api.children(parent.id)
        } catch (e: ResponseException) {
            if (e.response.status.value == 401) context.onSessionEnded()
            problem = "The areas could not be loaded."
            emptyList()
        } catch (e: IOException) {
            problem = "Connect to the internet to choose an area."
            emptyList()
        }
        loading = false
    }
    fun toggle(area: VetAreaDto, on: Boolean) {
        onChange(if (on) chosen.filter { it.id != area.id } + area else chosen.filter { it.id != area.id })
    }
    AdminCard {
        if (chosen.isEmpty()) MutedText("No area chosen yet.")
        chosen.forEach { a ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (a.level == "DISTRICT") "${a.name} district" else "${a.name} sector · ${a.district.orEmpty()}",
                    fontSize = 14.sp,
                    color = AdminInk,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { toggle(a, false) }, enabled = enabled) { Text("Remove", color = AssocRed) }
            }
        }
        HorizontalDivider(color = AdminLine)
        val path = listOfNotNull(province?.name, district?.name)
        if (path.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(path.joinToString(" / "), fontSize = 13.sp, color = AdminMuted, modifier = Modifier.weight(1f))
                TextButton(onClick = { if (district != null) district = null else province = null }, enabled = enabled) { Text("Back up") }
            }
        }
        problem?.let { ActionNote(it, error = true) }
        when {
            loading -> Spinner()
            province == null -> {
                MutedText("Choose a province.")
                options.forEach { p -> AreaLine(p.name, onOpen = { province = p }) }
            }
            district == null -> {
                MutedText("Add a whole district, or open one to choose sectors.")
                options.forEach { d ->
                    val area = VetAreaDto(d.id, d.name, "DISTRICT", province?.name, d.name)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = chosen.any { it.id == d.id }, onCheckedChange = { toggle(area, it) }, enabled = enabled)
                        Text(d.name, fontSize = 14.sp, color = AdminInk, modifier = Modifier.weight(1f))
                        TextButton(onClick = { district = d }, enabled = enabled) { Text("Sectors ›", color = AdminBlue) }
                    }
                }
            }
            else -> {
                val d = district!!
                options.forEach { sector ->
                    val area = VetAreaDto(sector.id, sector.name, "SECTOR", d.name, d.name)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = chosen.any { it.id == sector.id }, onCheckedChange = { toggle(area, it) }, enabled = enabled)
                        Text(sector.name, fontSize = 14.sp, color = AdminInk)
                    }
                }
            }
        }
    }
}

@Composable
private fun AreaLine(name: String, onOpen: () -> Unit) {
    TextButton(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth()) { Text("$name ›", fontSize = 14.sp, color = AdminInk) }
    }
}

// ---------- visit reports ----------

private val PERIODS = listOf(30 to "30 days", 90 to "90 days", 365 to "12 months")

/** What vets found and did on the members' farms, by period, searchable; a report opens as the farmer reads it. */
@Composable
internal fun AssociationVetReportsPage(context: AdminContext, me: AuthMeDto, onBack: () -> Unit) {
    var period by remember { mutableStateOf(90) }
    // Today, as the server sees it (the end of its default period): the shared code has no clock.
    var today by remember { mutableStateOf<String?>(null) }
    var search by remember { mutableStateOf("") }
    var opened by remember { mutableStateOf<VetReportRowDto?>(null) }
    val base = today
    val load = rememberAdminLoad(context, "assoc.vetreports.${roleKey(me)}.$period.${base.orEmpty()}", VetReportsDto.serializer()) {
        if (period == 90 || base == null) context.api.associationVetReports()
        else context.api.associationVetReports(from = shiftIsoDay(base, -(period - 1)), to = base)
    }
    val s = load.state
    LaunchedEffect(s.value?.to) { if (today == null) s.value?.to?.let { today = it.take(10) } }
    val open = opened
    if (open != null) {
        VisitReportScreen(context, open) { opened = null }
        return
    }
    val rows = s.value?.reports.orEmpty()
    val q = search.trim().lowercase()
    val shown = if (q.isEmpty()) rows else rows.filter { r ->
        listOfNotNull(r.code, r.farm, r.farmCode, r.farmer, r.place, r.vet, r.reason, r.report.findings, r.report.diagnosis, r.report.treatment)
            .any { it.lowercase().contains(q) }
    }
    val label = PERIODS.first { it.first == period }.second
    AdminList {
        item { BackButton(onBack) }
        item { ScreenTitle("Visit reports", "What vets found and did on your members' farms: their report of each visit, as the farmer reads it.") }
        item { AssocChoices(PERIODS.map { it.first.toString() to it.second }, period.toString()) { period = it.toInt() } }
        item { AssocField(search, "Farm, farmer, vet or diagnosis") { search = it } }
        if (s.fromCache) item { SavedNote() }
        if (s.notAllowed) item { MutedText("Your role cannot see the visit reports.") }
        val data = s.value
        if (data == null) {
            item { LoadingOrMessage(s) }
        } else {
            item { MutedText("${shown.size} report${if (shown.size == 1) "" else "s"} · ${data.from.orEmpty()} to ${data.to.orEmpty()}") }
            if (shown.isEmpty()) {
                item { MutedText(if (q.isNotEmpty()) "No report matches your search." else "No vet finished a visit on your members' farms in the last $label.") }
            }
            items(shown, key = { it.id }) { r ->
                AdminCard(onClick = { opened = r }) {
                    Text(r.farm, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                    MutedText(listOfNotNull(dayOf(r.report.completedAt), r.code, r.farmer, r.place).filter { it.isNotBlank() }.joinToString(" · "))
                    Text(r.report.diagnosis ?: "No diagnosis given", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AdminInk)
                    MutedText(r.reason)
                    Text(r.report.findings, fontSize = 13.sp, color = AdminInk, maxLines = 2)
                    MutedText((r.vet ?: "–") + if (!r.ourVet) " · Not with you" else "")
                }
            }
        }
        item { RefreshButton(s.loading) { load.refresh() } }
    }
}

/** One finished visit: the request, the farm and farmer, the vet, and the report (GET …/vet-reports/{id}/report). */
@Composable
private fun VisitReportScreen(context: AdminContext, row: VetReportRowDto, onBack: () -> Unit) {
    val load = rememberAdminLoad(context, "assoc.vetreport.${row.id}", VisitReportDocDto.serializer()) {
        context.api.associationVetReport(row.id)
    }
    val s = load.state
    val d = s.value
    AdminList {
        item { BackButton(onBack) }
        item { ScreenTitle(row.reason, "${row.code} · Visited ${dayOf(row.report.completedAt)}") }
        if (s.fromCache) item { SavedNote() }
        item {
            DetailSection("Farm") {
                Text(listOfNotNull(row.farm, row.farmCode).joinToString(" · "), fontSize = 14.sp, color = AdminInk)
                MutedText(listOfNotNull(row.farmer, d?.farmerPhone, row.place).joinToString(" · "))
                row.details?.takeIf { it.isNotBlank() }?.let { LabelValue("The farmer said", it) }
            }
        }
        item {
            DetailSection("Vet") {
                Text(row.vet ?: "–", fontSize = 14.sp, color = AdminInk)
                if (!row.ourVet) MutedText("Not one of the vets working with you.")
                d?.let { doc ->
                    MutedText(
                        listOfNotNull(doc.vetCategory, doc.licence?.let { "Licence $it" }, doc.vetPhone, doc.employer)
                            .filter { it.isNotBlank() }.joinToString(" · "),
                    )
                }
            }
        }
        if (d == null) {
            item { LoadingOrMessage(s) }
            item { DetailSection("Report") { VisitReportLines(row.report) } }
        } else {
            item {
                DetailSection("The visit") {
                    d.urgency?.let { LabelValue("Urgency", wordsOf(it)) }
                    d.askedAt?.let { LabelValue("Asked", dayOf(it)) }
                    d.visitedOn?.let { LabelValue("Visited", it + (d.visitedAt?.let { t -> " · ${t.take(5)}" } ?: "")) }
                    d.completedAt?.let { LabelValue("Finished", dayOf(it)) }
                }
            }
            item {
                DetailSection("Report") {
                    LabelValue("Found", d.findings?.takeIf { it.isNotBlank() } ?: "—")
                    d.diagnosis?.takeIf { it.isNotBlank() }?.let { LabelValue("Diagnosis", it) }
                    d.treatment?.takeIf { it.isNotBlank() }?.let { LabelValue("Treatment", it) }
                    d.advice?.takeIf { it.isNotBlank() }?.let { LabelValue("Advice", it) }
                    d.animals?.let { LabelValue("Animals treated", it.toString()) }
                    d.vaccinations?.let { LabelValue("Vaccinated", it.toString()) }
                    d.followUpOn?.let { LabelValue("Next visit", listOfNotNull(it, d.followUpCode).joinToString(" · ")) }
                    MutedText("Written by ${d.vet ?: "the vet"} when they finished the visit.")
                }
            }
        }
        item { RefreshButton(s.loading) { load.refresh() } }
    }
}
