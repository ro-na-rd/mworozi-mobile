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
    onBack: () -> Unit,
    onSignOut: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val visible = state.members.filter { m ->
        DecisionRules.matches(state.query, m.reference, "${m.firstName} ${m.lastName}", m.phone)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text(t("Back")) }
                TextButton(onClick = onSignOut) { Text(t("Sign out")) }
            }
        }
        item {
            Column {
                Text(t("Review registrations"), style = MaterialTheme.typography.headlineSmall)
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

        if (state.fromCache) {
            item {
                Text(
                    t("Showing the list saved on this phone. Connect to refresh it."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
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

        items(visible, key = { it.reference }) { member ->
            MemberCard(
                member = member,
                decisions = state.decisions.filter { it.reference == member.reference },
                onClick = { onOpen(member.reference) },
            )
        }
    }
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
fun AdminMemberScreen(viewModel: AdminMemberViewModel, onBack: () -> Unit) {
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
                }
                val (statusText, tone) = memberStatus(detail.status)
                StatusChip(statusText, tone)
            }
        }
        if (state.fromCache) {
            item {
                Text(
                    t("Showing the copy saved on this phone. Connect to refresh it."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        item { PersonCard(detail) }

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
                decisions = state.decisions.filter { it.siteId == site.id },
                onApprove = { viewModel.approveSite(site.id, site.name) },
                onReject = { rejecting = RejectTarget(site.id, site.name) },
                onDismiss = { id -> viewModel.dismiss(id) },
            )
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
private fun PersonCard(detail: MemberDetailDto) {
    SectionCard {
        Text(t("Details"), style = MaterialTheme.typography.titleSmall)
        InfoLine(t("Role"), detail.role?.title)
        InfoLine(t("Association"), detail.association?.name ?: detail.associationName ?: if (detail.approver == "RAB") t("Not in an association") else null)
        InfoLine(t("Member ID"), detail.memberId)
        InfoLine(t("Phone"), detail.phone)
        InfoLine(t("Email"), detail.person?.email)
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
    decisions: List<PendingDecision>,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onDismiss: (String) -> Unit,
) {
    val open = decisions.firstOrNull { it.status in OpenDecisionStatuses }
    val (statusText, tone) = when (site.status) {
        "PENDING" -> t("To review") to ChipTone.WAIT
        "APPROVED" -> t("Approved") to ChipTone.OK
        "REJECTED" -> t("Rejected") to ChipTone.BAD
        else -> site.status to ChipTone.NEUTRAL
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
