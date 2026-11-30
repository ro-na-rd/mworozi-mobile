package rw.mworozi.mobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import rw.mworozi.mobile.net.AddMemberDto
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import rw.mworozi.mobile.db.PendingDecision
import rw.mworozi.mobile.db.SyncStatus
import rw.mworozi.mobile.domain.DecisionRules
import rw.mworozi.mobile.i18n.t
import rw.mworozi.mobile.net.MemberDetailDto
import rw.mworozi.mobile.net.MemberDto
import rw.mworozi.mobile.net.MemberSiteDto

/** The list of registrations to review: to review, approved or rejected, searchable, and usable offline. */
@Composable
fun AdminListScreen(
    viewModel: AdminListViewModel,
    onOpen: (String) -> Unit,
    onBack: (() -> Unit)? = null,
    onSignOut: (() -> Unit)? = null,
    title: String = t("Review registrations"),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // The registry's filters, as the design: value chain and district, newest first, 20 to a page.
    var category by remember { mutableStateOf<String?>(null) }
    var district by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableIntStateOf(0) }
    var addingMember by remember { mutableStateOf(false) }
    if (addingMember) AddMemberDialog(viewModel = viewModel, onDismiss = { addingMember = false })
    val districts = remember(state.members) { state.members.mapNotNull { it.district?.takeIf { d -> d.isNotBlank() } }.distinct().sorted() }
    // Possible duplicates: registrations that share a phone number. Found among the registrations loaded here.
    val duplicatePhones = remember(state.members) {
        state.members.mapNotNull { it.phone?.takeIf { p -> p.isNotBlank() } }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
    }
    var onlyDuplicates by remember { mutableStateOf(false) }
    val visible = state.members
        .filter { m -> !onlyDuplicates || (m.phone != null && m.phone in duplicatePhones) }
        .filter { m -> DecisionRules.matches(state.query, m.reference, "${m.firstName} ${m.lastName}", m.phone) }
        .filter { m -> category == null || m.category.equals(category, ignoreCase = true) }
        .filter { m -> district == null || m.district == district }
        .sortedByDescending { it.submittedAt.orEmpty() }
    val pageCount = maxOf(1, (visible.size + PAGE_SIZE - 1) / PAGE_SIZE)
    val shownPage = page.coerceIn(0, pageCount - 1)
    val pageItems = visible.drop(shownPage * PAGE_SIZE).take(PAGE_SIZE)
    val filtersOn = category != null || district != null || onlyDuplicates || state.query.isNotBlank() || state.filter != AdminListState.FILTER_TO_REVIEW

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (onBack != null || onSignOut != null) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) TextButton(onClick = onBack) { Text(t("Back")) }
                    if (onSignOut != null) TextButton(onClick = onSignOut) { Text(t("Sign out")) }
                }
            }
        }
        item {
            Column {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                val who = listOfNotNull(state.adminName, state.scope).joinToString(" · ")
                if (who.isNotEmpty()) Text(who, style = MaterialTheme.typography.bodySmall)
            }
        }

        if (!state.isAdmin && !state.loading && !state.needsSignIn) {
            item {
                SectionCard {
                    Text(t("This account is not an administrator."), style = MaterialTheme.typography.titleSmall)
                    Text(
                        t("Registrations are reviewed by administrators and associations. Sign out, then sign in with an administrator's account."),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            return@LazyColumn
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(
                    listOf(
                        AdminListState.FILTER_TO_REVIEW to t("To review"),
                        "APPROVED" to t("Approved"),
                        "REJECTED" to t("Rejected"),
                        AdminListState.FILTER_ALL to t("All"),
                    ),
                ) { (value, label) ->
                    FilterChip(
                        selected = state.filter == value,
                        onClick = { viewModel.setFilter(value) },
                        label = { Text(label) },
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                label = { Text(t("Search by name, phone or reference")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                // Members are added by their association (the server allows only association administrators).
                if (state.adminRole == "ASSOCIATION_ADMIN") {
                    OutlinedButton(onClick = { addingMember = true }) { Text(t("Add a member")) }
                }
                if (duplicatePhones.isNotEmpty()) {
                    FilterChip(
                        selected = onlyDuplicates,
                        onClick = { onlyDuplicates = !onlyDuplicates; page = 0 },
                        label = { Text("${t("Possible duplicates")} (${duplicatePhones.size})") },
                    )
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(
                    listOf(null to t("All value chains"), "poultry" to t("Poultry"), "piggery" to t("Piggery"), "apiculture" to t("Apiculture")),
                ) { (value, label) ->
                    FilterChip(selected = category == value, onClick = { category = value; page = 0 }, label = { Text(label) })
                }
            }
        }

        if (districts.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf<String?>(null) + districts) { value ->
                        FilterChip(
                            selected = district == value,
                            onClick = { district = value; page = 0 },
                            label = { Text(value ?: t("All districts")) },
                        )
                    }
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${visible.size} ${t("registrations, newest first")}",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (filtersOn) {
                    TextButton(onClick = {
                        category = null
                        district = null
                        onlyDuplicates = false
                        page = 0
                        viewModel.setQuery("")
                        viewModel.setFilter(AdminListState.FILTER_TO_REVIEW)
                    }) { Text(t("Clear filters")) }
                }
            }
        }

        state.message?.let { message ->
            item { Text(message, style = MaterialTheme.typography.bodyMedium) }
        }

        item {
            OutlinedButton(onClick = viewModel::refresh, enabled = !state.loading) {
                Text(if (state.loading) t("Loading…") else t("Refresh"))
            }
        }

        if (state.loading && state.members.isEmpty()) {
            item { CircularProgressIndicator() }
        }
        if (!state.loading && visible.isEmpty() && state.message == null) {
            item { Text(t("No registrations here.")) }
        }

        items(pageItems, key = { it.reference }) { member ->
            MemberCard(
                member = member,
                decisions = state.decisions.filter { it.reference == member.reference },
                onClick = { onOpen(member.reference) },
            )
        }

        if (visible.size > PAGE_SIZE) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { page = shownPage - 1 }, enabled = shownPage > 0) { Text(t("Previous")) }
                    Text("${shownPage + 1} / $pageCount", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { page = shownPage + 1 }, enabled = shownPage < pageCount - 1) { Text(t("Next")) }
                }
            }
        }
    }
}

private const val PAGE_SIZE = 20

/**
 * Adds one member by hand. The fields are the import's columns; the server checks them, and the answer is shown
 * here: the activation link when the member is added, or each reason it was not.
 */
@Composable
private fun AddMemberDialog(viewModel: AdminListViewModel, onDismiss: () -> Unit) {
    val values = remember { mutableStateMapOf<String, String>() }
    var consent by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val added = t("Member added.")
    val fields = listOf(
        "firstName" to t("First name"),
        "lastName" to t("Last name"),
        "phone" to t("Phone (07…)"),
        "nationalId" to t("National ID (16 digits)"),
        "email" to t("Email (they get their activation link there)"),
        "sex" to t("Sex (Female or Male)"),
        "dateOfBirth" to t("Date of birth (YYYY-MM-DD)"),
        "district" to t("District"),
        "sector" to t("Sector"),
        "cell" to t("Cell"),
        "village" to t("Village"),
        "actorType" to t("Actor type (as in the template)"),
        "farmName" to t("Farm or business name"),
        "farmType" to t("Farm type (optional)"),
        "memberId" to t("Member ID (optional)"),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Add a member")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                fields.forEach { (key, label) ->
                    OutlinedTextField(
                        value = values[key].orEmpty(),
                        onValueChange = { values[key] = it },
                        label = { Text(label) },
                        singleLine = true,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = consent, onCheckedChange = { consent = it })
                    Text(t("This person agreed to be registered by the association."), style = MaterialTheme.typography.bodySmall)
                }
                message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (it.startsWith(added)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = consent && !busy && values["firstName"].orEmpty().isNotBlank() && values["lastName"].orEmpty().isNotBlank(),
                onClick = {
                    busy = true
                    viewModel.addMember(
                        AddMemberDto(
                            firstName = values["firstName"].orEmpty().trim(),
                            lastName = values["lastName"].orEmpty().trim(),
                            phone = values["phone"].orEmpty().trim(),
                            nationalId = values["nationalId"].orEmpty().trim(),
                            district = values["district"].orEmpty().trim(),
                            sector = values["sector"].orEmpty().trim(),
                            cell = values["cell"].orEmpty().trim(),
                            actorType = values["actorType"].orEmpty().trim(),
                            village = values["village"].orEmpty().trim(),
                            farmName = values["farmName"].orEmpty().trim(),
                            sex = values["sex"].orEmpty().trim(),
                            dateOfBirth = values["dateOfBirth"].orEmpty().trim(),
                            farmType = values["farmType"].orEmpty().trim(),
                            email = values["email"].orEmpty().trim(),
                            memberId = values["memberId"].orEmpty().trim(),
                        ),
                        consent,
                    ) { result ->
                        busy = false
                        message = result
                        if (result.startsWith(added)) onDismiss()
                    }
                },
            ) { Text(t("Add")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Cancel")) } },
    )
}

/** One registration in the list: who, what, and any decision still waiting on this phone. */
@Composable
private fun MemberCard(member: MemberDto, decisions: List<PendingDecision>, onClick: () -> Unit) {
    val (statusText, tone) = memberStatus(member.status)
    SectionCard(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${member.firstName} ${member.lastName}".trim(),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            StatusChip(statusText, tone)
        }
        Text(
            listOfNotNull(member.role?.title, associationLabel(member)).filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            "${member.reference} · ${t("Submitted")} ${member.submittedAt.day()}",
            style = MaterialTheme.typography.bodySmall,
        )
        if (member.pendingSites > 0) {
            Text(
                "${member.pendingSites} ${t("farm(s) waiting for a decision")}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        decisions.filter { it.status in OpenDecisionStatuses || it.status in RefusedDecisionStatuses }.forEach { d ->
            Text(decisionLine(d), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

/** The registration in full, with the decisions on it and on each farm. Approve and reject work offline. */
@Composable
fun AdminMemberScreen(viewModel: AdminMemberViewModel, onBack: () -> Unit, onRecords: () -> Unit = {}) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var rejecting by remember { mutableStateOf<RejectTarget?>(null) }
    val detail = state.detail

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { TextButton(onClick = onBack) { Text("← ${t("Back")}") } }

        if (detail == null) {
            item {
                if (state.loading) CircularProgressIndicator() else state.message?.let { Text(it) }
            }
            return@LazyColumn
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("${detail.firstName} ${detail.lastName}".trim(), style = MaterialTheme.typography.headlineSmall)
                    Text(detail.reference, style = MaterialTheme.typography.bodySmall)
                    // The profile header as the design shows it: where the farmer is, and who they are linked to.
                    val place = listOfNotNull(detail.district, detail.areaAnchors?.takeIf { it.isNotBlank() }).joinToString(", ")
                    if (place.isNotBlank()) {
                        Text(place, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val linked = listOfNotNull(detail.role?.title, detail.associationName).filter { it.isNotBlank() }.joinToString(" · ")
                    if (linked.isNotBlank()) Text(linked, style = MaterialTheme.typography.bodySmall)
                }
                val (statusText, tone) = memberStatus(detail.status)
                StatusChip(statusText, tone)
            }
        }

        item { PersonCard(detail, onReveal = viewModel::revealNationalId) }

        // The registration itself: approve, or reject with a reason.
        val registrationOpen = state.decisions.firstOrNull { it.siteId == null && it.status in OpenDecisionStatuses }
        if (detail.status == "SUBMITTED") {
            item {
                SectionCard {
                    Text(t("Decision"), style = MaterialTheme.typography.titleSmall)
                    if (registrationOpen != null) {
                        Text(decisionLine(registrationOpen), style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = viewModel::approve) { Text(t("Approve")) }
                            OutlinedButton(onClick = { rejecting = RejectTarget(null, "${detail.firstName} ${detail.lastName}".trim()) }) {
                                Text(t("Reject"))
                            }
                        }
                    }
                }
            }
        } else {
            detail.decisionNote?.let { note ->
                item { SectionCard { Text("${t("Note")}: $note", style = MaterialTheme.typography.bodyMedium) } }
            }
        }

        // Decisions on the registration that were not sent, or were refused.
        items(
            state.decisions.filter { it.siteId == null && it.status in RefusedDecisionStatuses },
            key = { it.id },
        ) { d ->
            DecisionFailure(d, onDismiss = { viewModel.dismiss(d.id) })
        }

        // Farms added after approval wait for their own decision.
        if (detail.siteDetails.isNotEmpty()) {
            item { Text(t("Farms"), style = MaterialTheme.typography.titleMedium) }
        }
        items(detail.siteDetails, key = { it.id }) { site ->
            SiteCard(
                site = site,
                registrationStatus = detail.status,
                decisions = state.decisions.filter { it.siteId == site.id },
                onApprove = { viewModel.approveSite(site.id, site.name) },
                onReject = { rejecting = RejectTarget(site.id, site.name) },
                onDismiss = { id -> viewModel.dismiss(id) },
            )
        }

        item {
            OutlinedButton(onClick = onRecords) { Text(t("Records and farms")) }
        }
        item {
            OutlinedButton(onClick = viewModel::load, enabled = !state.loading) {
                Text(if (state.loading) t("Loading…") else t("Refresh"))
            }
        }
        state.message?.let { message ->
            item { Text(message, style = MaterialTheme.typography.bodyMedium) }
        }
    }

    rejecting?.let { target ->
        RejectDialog(
            title = if (target.siteId == null) t("Why is it not approved?") else t("Why is this farm not approved?"),
            onConfirm = { note ->
                if (target.siteId == null) viewModel.reject(note) else viewModel.rejectSite(target.siteId, target.name, note)
                rejecting = null
            },
            onDismiss = { rejecting = null },
        )
    }
}

/** Which target a rejection is for: the registration (siteId null) or one farm. */
private data class RejectTarget(val siteId: String?, val name: String)

@Composable
private fun PersonCard(detail: MemberDetailDto, onReveal: (String, (String?, String?) -> Unit) -> Unit) {
    var revealed by remember { mutableStateOf<String?>(null) }
    var asking by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(t("Confirm it's you")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        t("Enter your password to see the full national ID. This view is recorded in the audit trail."),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(t("Password")) },
                        singleLine = true,
                        enabled = !busy,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    problem?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && password.isNotEmpty(), onClick = {
                    busy = true
                    onReveal(password) { id, message ->
                        busy = false
                        if (id != null) {
                            revealed = id
                            asking = false
                            password = ""
                            problem = null
                        } else {
                            problem = message
                        }
                    }
                }) { Text(t("Show")) }
            },
            dismissButton = { TextButton(onClick = { asking = false; password = ""; problem = null }) { Text(t("Cancel")) } },
        )
    }
    SectionCard {
        Text(t("Details"), style = MaterialTheme.typography.titleSmall)
        InfoLine(t("Role"), detail.role?.title)
        InfoLine(t("Association"), detail.association?.name ?: detail.associationName ?: if (detail.approver == "RAB") t("Not in an association") else null)
        InfoLine(t("Member ID"), detail.memberId)
        InfoLine(t("Phone"), detail.phone)
        InfoLine(t("Email"), detail.person?.email)
        // The full national ID is not shown here: the design asks for the password first. The first and last digits are enough to tell people apart.
        val masked = detail.person?.nationalId?.takeIf { it.length >= 8 }?.let { "${it.take(4)} •••• •••• ${it.takeLast(4)}" }
        InfoLine(t("National ID"), revealed ?: masked)
        if (revealed == null && masked != null) {
            OutlinedButton(onClick = { asking = true }) { Text(t("Show full ID")) }
        }
        InfoLine(t("Sex"), detail.person?.gender?.lowercase()?.replaceFirstChar { it.uppercase() })
        InfoLine(t("Date of birth"), detail.person?.dateOfBirth)
        InfoLine(t("District"), detail.district)
        InfoLine(t("Farms"), detail.sites.toString())
        InfoLine(t("Submitted"), detail.submittedAt.day())
        InfoLine(t("Decided"), detail.decidedAt.day().ifEmpty { null })
    }
}

@Composable
private fun InfoLine(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Text("$label: $value", style = MaterialTheme.typography.bodyMedium)
}

/** A farm added after approval: where it is, its answers, and its decision. */
@Composable
private fun SiteCard(
    site: MemberSiteDto,
    registrationStatus: String?,
    decisions: List<PendingDecision>,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onDismiss: (String) -> Unit,
) {
    val open = decisions.firstOrNull { it.status in OpenDecisionStatuses }
    val (statusText, tone) = when {
        // The farms registered with it are approved together with the registration: until then they wait with it.
        registrationStatus == "SUBMITTED" && site.status == "APPROVED" -> t("To review") to ChipTone.WAIT
        else -> when (site.status) {
        "PENDING" -> t("To review") to ChipTone.WAIT
        "APPROVED" -> t("Approved") to ChipTone.OK
        "REJECTED" -> t("Rejected") to ChipTone.BAD
        else -> site.status to ChipTone.NEUTRAL
        }
    }
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(site.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).padding(end = 8.dp))
            StatusChip(statusText, tone)
        }
        val place = site.location?.let { loc ->
            listOfNotNull(loc.village, loc.cell, loc.sector, loc.district, loc.province).filter { it.isNotBlank() }.joinToString(", ")
        }
        if (!place.isNullOrBlank()) Text(place, style = MaterialTheme.typography.bodySmall)
        site.upi?.takeIf { it.isNotBlank() }?.let { Text("UPI: $it", style = MaterialTheme.typography.bodySmall) }
        site.answers.forEach { answer ->
            Text("${answer.label}: ${answer.value}", style = MaterialTheme.typography.bodyMedium)
        }
        site.decisionNote?.let { Text("${t("Note")}: $it", style = MaterialTheme.typography.bodyMedium) }

        if (site.status == "PENDING") {
            if (open != null) {
                Text(decisionLine(open), style = MaterialTheme.typography.bodyMedium)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onApprove) { Text(t("Approve")) }
                    OutlinedButton(onClick = onReject) { Text(t("Reject")) }
                }
            }
        }
        decisions.filter { it.status in RefusedDecisionStatuses }.forEach { d ->
            DecisionFailure(d, onDismiss = { onDismiss(d.id) })
        }
    }
}

@Composable
private fun DecisionFailure(decision: PendingDecision, onDismiss: () -> Unit) {
    SectionCard {
        Text(decisionLine(decision), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        OutlinedButton(onClick = onDismiss) { Text(t("Remove")) }
    }
}

/** Asks for the reason of a rejection. The farmer reads it, so it is checked before it is saved. */
@Composable
private fun RejectDialog(title: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text(t("The farmer reads this note."), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = note,
                    onValueChange = {
                        note = it
                        error = null
                    },
                    label = { Text(t("Reason")) },
                    isError = error != null,
                    supportingText = { error?.let { Text(it) } },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val problem = DecisionRules.noteProblem(note)
                    if (problem != null) error = problem else onConfirm(note.trim())
                },
            ) { Text(t("Reject")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Cancel")) } },
    )
}

private fun memberStatus(status: String): Pair<String, ChipTone> = when (status) {
    "SUBMITTED" -> t("To review") to ChipTone.WAIT
    "APPROVED" -> t("Approved") to ChipTone.OK
    "REJECTED" -> t("Rejected") to ChipTone.BAD
    else -> status to ChipTone.NEUTRAL
}

private fun associationLabel(member: MemberDto): String =
    member.association?.name ?: member.associationName ?: if (member.approver == "RAB") t("Not in an association") else ""

/** What a decision on this phone says: waiting, sent later with a reason, or refused. */
private fun decisionLine(d: PendingDecision): String = when (d.status) {
    SyncStatus.PENDING, SyncStatus.SENDING -> "${d.label}: ${t("waiting to be sent")}"
    SyncStatus.NEEDS_CHECK -> "${d.label}: ${d.lastError ?: t("check before deciding again")}"
    SyncStatus.FAILED -> "${d.label}: ${d.lastError ?: t("not sent")}"
    else -> d.label
}

/** The date part of an ISO-8601 time ("2026-11-20T10:15:00Z" → "2026-11-20"). */
private fun String?.day(): String = this?.take(10).orEmpty()
