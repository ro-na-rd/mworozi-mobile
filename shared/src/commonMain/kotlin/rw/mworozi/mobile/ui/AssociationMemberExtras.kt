package rw.mworozi.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.net.AssociationMemberDetailDto
import rw.mworozi.mobile.net.AssociationMemberRecordsDto
import rw.mworozi.mobile.net.AssociationMemberSiteDto
import rw.mworozi.mobile.net.FarmVetsDto
import rw.mworozi.mobile.net.HistoryEntryDto
import rw.mworozi.mobile.net.MemberActivationDto
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.VetAvailabilityDto
import rw.mworozi.mobile.net.approveMemberSite
import rw.mworozi.mobile.net.assignMemberFarmVet
import rw.mworozi.mobile.net.associationMemberDetail
import rw.mworozi.mobile.net.associationMemberRecords
import rw.mworozi.mobile.net.memberFarmVetCandidates
import rw.mworozi.mobile.net.memberFarmVets
import rw.mworozi.mobile.net.newMemberActivationLink
import rw.mworozi.mobile.net.rejectMemberSite
import rw.mworozi.mobile.net.unassignMemberFarmVet

// What the web's member page has for an association beyond the registration itself (member-review-page.tsx,
// member-vets.tsx, member-records.tsx): the anchor farmer's review, deciding farms added after approval, the vets
// assigned to the farms, a new activation link, and the member's account, farm records and activity.

/** A farm-or-vet action waiting for confirmation in a dialog. */
private sealed class MemberDialog {
    data class RejectSite(val site: AssociationMemberSiteDto) : MemberDialog()
    data class Unassign(val farm: String, val assignmentId: String, val vet: String) : MemberDialog()
    data object ApproveAnyway : MemberDialog()
}

/**
 * The association's extra sections of a registration, shown under its farms in [MemberReviewScreen]. [version] changes
 * when the screen reloads the registration; [onChanged] asks it to reload after a change here. [canDecide] allows
 * deciding farms; [canManageMembers] (the association's own administrators) the vets, the activation link and
 * approving a registration the anchor farmer rejected.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AssociationMemberExtras(
    api: MworoziHttpApi,
    reference: String,
    version: Int,
    canDecide: Boolean,
    canManageMembers: Boolean,
    onSessionEnded: () -> Unit = {},
    onChanged: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var detail by remember(reference) { mutableStateOf<AssociationMemberDetailDto?>(null) }
    var records by remember(reference) { mutableStateOf<AssociationMemberRecordsDto?>(null) }
    var farmVets by remember(reference) { mutableStateOf<List<FarmVetsDto>?>(null) }
    var problem by remember(reference) { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var dialog by remember { mutableStateOf<MemberDialog?>(null) }
    var dialogError by remember { mutableStateOf<String?>(null) }
    var link by remember { mutableStateOf<MemberActivationDto?>(null) }
    var assigningFarm by remember { mutableStateOf<String?>(null) }
    var candidates by remember { mutableStateOf<List<VetAvailabilityDto>?>(null) }
    var chosenVet by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(reference, version, reload) {
        problem = null
        try {
            val d = api.associationMemberDetail(reference)
            detail = d
            if (d.status == "APPROVED") {
                records = runCatching { api.associationMemberRecords(reference) }.getOrNull()
                if (canManageMembers) farmVets = api.memberFarmVets(reference)
            }
        } catch (e: ResponseException) {
            when (e.response.status.value) {
                401 -> onSessionEnded()
                403 -> problem = "Your access level cannot see the vets of this member."
                else -> problem = associationServerReason(e) ?: "Some of this member's details could not be loaded."
            }
        } catch (e: IOException) {
            problem = "Connect to the internet to see this member's farms, vets and records."
        } catch (e: SerializationException) {
            problem = "The server sent an answer the app does not understand."
        }
    }

    LaunchedEffect(assigningFarm) {
        val farm = assigningFarm ?: return@LaunchedEffect
        candidates = null
        chosenVet = null
        candidates = try {
            api.memberFarmVetCandidates(reference, farm)
        } catch (e: ResponseException) {
            if (e.response.status.value == 401) onSessionEnded()
            note = (associationServerReason(e) ?: "The vets could not load.") to true
            emptyList()
        } catch (e: IOException) {
            note = "Connect to the internet to choose a vet." to true
            emptyList()
        }
    }

    fun act(success: String?, after: () -> Unit = {}, block: suspend () -> Unit) {
        busy = true
        note = null
        dialogError = null
        scope.launch {
            val error = associationWrite(onSessionEnded, block)
            busy = false
            if (error == null) {
                dialog = null
                success?.let { note = it to false }
                after()
                reload++
                onChanged()
            } else if (dialog != null) {
                dialogError = error
            } else {
                note = error to true
            }
        }
    }

    val d = detail
    if (d == null) {
        problem?.let { DashNote(it) }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        problem?.let { DashNote(it) }
        note?.let { (text, error) -> ActionNote(text, error) }

        // What the anchor farmer of the area did with the registration.
        val review = d.anchorReview
        if (d.status == "SUBMITTED" && review != null && review.decision == "FORWARDED") {
            DashNote(
                "${review.by ?: "The anchor farmer"} reviewed it on ${review.at?.let(::dayOf).orEmpty()} and sent it to you to decide" +
                    (review.note?.takeIf { it.isNotBlank() }?.let { ": \"$it\"" } ?: "."),
            )
        } else if (d.status == "SUBMITTED" && !d.areaAnchors.isNullOrBlank()) {
            DashNote("In the area of anchor farmer ${d.areaAnchors}, who has not reviewed it yet.")
        }
        if (d.status == "REJECTED" && review != null && review.decision == "REJECTED") {
            DashPanel("Rejected by the anchor farmer") {
                DashMuted(
                    listOfNotNull(review.by, review.at?.let(::dayOf), review.note ?: d.decisionNote)
                        .filter { it.isNotBlank() }.joinToString(" · "),
                )
                if (canManageMembers && canDecide) {
                    DashMuted("The association has the final say: you can still approve it.")
                    DashButton(if (busy) "Saving…" else "Approve anyway", enabled = !busy) {
                        dialogError = null
                        dialog = MemberDialog.ApproveAnyway
                    }
                }
            }
        }

        // Farms added after approval wait for their own decision.
        val waiting = d.siteDetails.filter { it.status == "PENDING" }
        val overruled = d.siteDetails.filter { it.status == "REJECTED" && it.anchorReview?.decision == "REJECTED" }
        if (d.status == "APPROVED" && (waiting.isNotEmpty() || overruled.isNotEmpty())) {
            DashPanel(
                "Farms waiting for a decision",
                if (waiting.isNotEmpty()) "Added after the registration was approved. The farmer cannot record on them until then." else null,
            ) {
                (waiting + overruled).forEach { site ->
                    SiteDecisionCard(site) {
                        if (canDecide) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DashButton(if (site.status == "PENDING") "Approve" else "Approve anyway", enabled = !busy) {
                                    act("${site.name} approved. ${d.firstName} can now record on it.") {
                                        api.approveMemberSite(reference, site.id)
                                    }
                                }
                                if (site.status == "PENDING") {
                                    DashButton("Reject", enabled = !busy) {
                                        dialogError = null
                                        dialog = MemberDialog.RejectSite(site)
                                    }
                                }
                            }
                        } else {
                            DashMuted("Your access is view only: you cannot decide farms.")
                        }
                    }
                }
            }
        }

        // The vets the association assigns to the member's farms: the farmer sees them first, under "Assigned to me".
        val vets = farmVets
        if (d.status == "APPROVED" && canManageMembers && vets != null) {
            DashPanel(
                "Vets assigned to this farmer",
                "When the farmer requests a vet, the vets you assign to a farm are listed first, under Assigned to me.",
            ) {
                if (vets.isEmpty()) DashMuted("This member has no approved farm yet.")
                vets.forEach { f ->
                    Column(
                        Modifier.fillMaxWidth().border(BorderStroke(1.dp, D3Line), RoundedCornerShape(8.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(listOfNotNull(f.farm.name, f.farm.code).joinToString(" · "), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Ink)
                        DashMuted(listOfNotNull(f.farm.sector, f.farm.district).joinToString(", "))
                        if (f.vets.isEmpty()) DashMuted("No vet assigned to this farm yet.")
                        f.vets.forEach { v ->
                            HorizontalDivider(color = D3Line)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(v.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Ink)
                                if (!v.offered) DashBadge("Paused: not offered", DashTone.WARN)
                            }
                            DashMuted(listOfNotNull(v.categoryName, v.phone).joinToString(" · "))
                            DashMuted(
                                when {
                                    v.covers == "INSIDE" -> "Works where the farm is"
                                    v.distanceKm != null -> "${kmText(v.distanceKm)} from the areas they work in"
                                    else -> "No longer works in the farm's district"
                                },
                            )
                            DashMuted(listOfNotNull(v.assignedAt?.let { "Assigned ${dayOf(it)}" }, v.assignedBy?.let { "by $it" }).joinToString(" "))
                            DashLink("Unassign") {
                                dialogError = null
                                dialog = MemberDialog.Unassign(f.farm.name, v.id, v.name)
                            }
                        }
                        if (assigningFarm == f.farm.id) {
                            HorizontalDivider(color = D3Line)
                            val list = candidates
                            when {
                                list == null -> Spinner()
                                list.isEmpty() -> DashMuted(
                                    "No other vet of yours works in ${f.farm.district.orEmpty()}. Approve or add a vet who works there.",
                                )
                                else -> {
                                    DashMuted("Your approved vets who work in the farm's district: those whose areas the farm is in first.")
                                    list.forEach { c ->
                                        Row(
                                            Modifier.fillMaxWidth().clickable { chosenVet = c.id },
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            RadioButton(selected = chosenVet == c.id, onClick = { chosenVet = c.id })
                                            Column(Modifier.weight(1f)) {
                                                Text(c.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Ink)
                                                DashMuted(
                                                    listOfNotNull(
                                                        c.categoryName,
                                                        c.phone,
                                                        wordsOf(c.status).takeIf { it.isNotBlank() },
                                                        if (c.covers == "INSIDE") "Works where the farm is" else c.distanceKm?.let { kmText(it) },
                                                        "${c.workload} to do",
                                                    ).joinToString(" · "),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DashButton(if (busy) "Saving…" else "Assign to the farm", enabled = !busy && chosenVet != null) {
                                    val vetId = chosenVet ?: return@DashButton
                                    act("Vet assigned to ${f.farm.name}. The vet and the farmer are told.", after = { assigningFarm = null }) {
                                        farmVets = api.assignMemberFarmVet(reference, f.farm.id, vetId)
                                    }
                                }
                                DashButton("Cancel", enabled = !busy) { assigningFarm = null }
                            }
                        } else {
                            DashLink("Assign a vet") { assigningFarm = f.farm.id }
                        }
                    }
                }
            }
        }

        // The member's account: activation, sign-in, the people recording for them, and what happened.
        val account = records?.account
        if (d.status == "APPROVED" && account != null) {
            DashPanel("Account") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    when (account.status) {
                        "PENDING" -> DashBadge("Not activated yet", DashTone.WARN)
                        "SUSPENDED" -> DashBadge("Account suspended", DashTone.WARN)
                        else -> DashBadge("Account active", DashTone.OK)
                    }
                    if (account.anchor) DashBadge("Anchor farmer", DashTone.PLAIN)
                    if (account.twoStep) DashBadge("Two-step sign-in", DashTone.PLAIN)
                }
                DashMuted(
                    listOfNotNull(
                        account.createdAt?.let { "Account since ${dayOf(it)}" },
                        account.lastSignInAt?.let { "Signed in ${dayOf(it)}" } ?: "Never signed in",
                        if (account.emailVerified) "Email confirmed" else "Email not confirmed",
                    ).joinToString(" · "),
                )
                val userId = account.userId
                if (account.status == "PENDING" && canManageMembers && userId != null) {
                    DashButton(if (busy) "Sending…" else "Send activation link again", enabled = !busy) {
                        act(null) {
                            val sent = api.newMemberActivationLink(userId)
                            if (!sent.email.isNullOrBlank()) {
                                note = "Activation link sent to ${sent.email}." to false
                                link = null
                            } else {
                                link = sent
                            }
                        }
                    }
                }
                link?.let { ActivationLinkBox(it) }
                if (account.team.isNotEmpty()) {
                    Text("Recording for them", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = D3Ink)
                    account.team.forEach { t ->
                        DashMuted(listOfNotNull(t.name, t.relationship, t.farm, t.status?.let(::wordsOf)).filter { it.isNotBlank() }.joinToString(" · "))
                    }
                }
                HistoryLines(account.history.take(8))
            }
        }

        // Each farm's figures and latest records, then the latest activity across them.
        val farms = records?.farms.orEmpty()
        if (farms.isNotEmpty()) {
            DashPanel("Farm records", "${farms.size}") {
                farms.forEach { farm ->
                    Column(
                        Modifier.fillMaxWidth().border(BorderStroke(1.dp, D3Line), RoundedCornerShape(8.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(listOfNotNull(farm.name, farm.code).joinToString(" · "), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Ink)
                        DashMuted(
                            listOfNotNull(farm.kind, farm.location, farm.status?.let(::wordsOf), farm.lastRecordOn?.let { "Last record $it" })
                                .filter { it.isNotBlank() }.joinToString(" · "),
                        )
                        farm.stats.forEach { st ->
                            DashMuted("${st.label}: ${st.value}" + (st.sub?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""))
                        }
                        farm.tables.forEach { table ->
                            Text(table.title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = D3Ink)
                            if (table.rows.isEmpty()) DashMuted("Nothing recorded yet.")
                            table.rows.take(5).forEach { row ->
                                DashMuted(
                                    row.mapIndexed { i, cell -> table.columns.getOrNull(i)?.let { "$it: $cell" } ?: cell }
                                        .filter { it.isNotBlank() }.joinToString(" · "),
                                )
                            }
                            val more = maxOf(table.total, table.rows.size) - minOf(table.rows.size, 5)
                            if (more > 0) DashMuted("and $more more")
                        }
                    }
                }
            }
        }
        val activity = records?.activity.orEmpty()
        if (activity.isNotEmpty()) {
            DashPanel("Activity") {
                activity.take(15).forEach { a ->
                    Text(a.text, fontSize = 13.sp, color = D3Ink)
                    DashMuted(listOfNotNull(a.on, a.farm, a.kind, a.by).filter { it.isNotBlank() }.joinToString(" · "))
                }
            }
        }
        if (d.removedSites.isNotEmpty()) {
            DashPanel("Farms the farmer removed") {
                d.removedSites.forEach { r ->
                    Text(r.name, fontSize = 13.sp, color = D3Ink)
                    DashMuted(listOfNotNull(r.place, r.status?.let(::wordsOf), r.removedAt?.let { "removed ${dayOf(it)}" }).joinToString(" · "))
                }
            }
        }
    }

    when (val current = dialog) {
        is MemberDialog.RejectSite -> AssocReasonDialog(
            title = "Reject ${current.site.name}?",
            text = "The farmer is told why and can change the farm to send it again.",
            label = "Why is it rejected?",
            confirm = "Reject farm",
            busy = busy,
            error = dialogError,
            onConfirm = { reason ->
                act("${current.site.name} rejected. The farmer is told why.") { api.rejectMemberSite(reference, current.site.id, reason) }
            },
            onDismiss = { dialog = null },
        )
        is MemberDialog.Unassign -> AssocConfirmDialog(
            title = "Unassign ${current.vet} from ${current.farm}?",
            text = "They leave Assigned to me for ${current.farm}. The farmer can still choose them among the available vets, or another vet.",
            confirm = "Unassign",
            busy = busy,
            error = dialogError,
            onConfirm = {
                act("${current.vet} is no longer assigned to ${current.farm}. The vet and the farmer are told.") {
                    farmVets = api.unassignMemberFarmVet(reference, current.assignmentId)
                }
            },
            onDismiss = { dialog = null },
        )
        MemberDialog.ApproveAnyway -> AssocConfirmDialog(
            title = "Approve ${d?.firstName.orEmpty()} ${d?.lastName.orEmpty()}?",
            text = "The anchor farmer rejected it, but the association has the final say. The registration becomes an approved member of your association.",
            confirm = "Yes, approve",
            busy = busy,
            error = dialogError,
            onConfirm = { act("Approved. The person is told by email.") { api.approveMember(reference) } },
            onDismiss = { dialog = null },
        )
        null -> Unit
    }
}

/** A farm waiting for a decision: where it is, what the anchor farmer did, the answers and what happened. */
@Composable
private fun SiteDecisionCard(site: AssociationMemberSiteDto, actions: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().border(BorderStroke(1.dp, D3Line), RoundedCornerShape(8.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(site.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Ink, modifier = Modifier.weight(1f))
            DashBadge(if (site.status == "PENDING") "Waiting" else "Rejected by the anchor farmer", DashTone.WARN)
        }
        DashMuted(
            listOfNotNull(site.location?.village, site.location?.cell, site.location?.sector, site.location?.district, site.addedAt?.let { "added ${dayOf(it)}" })
                .filter { it.isNotBlank() }.joinToString(" · "),
        )
        site.anchorReview?.let { r ->
            DashMuted(
                (if (r.decision == "FORWARDED") "Sent on to you by ${r.by.orEmpty()}" else "Rejected by ${r.by.orEmpty()}") +
                    (r.at?.let { " on ${dayOf(it)}" } ?: "") + (r.note?.takeIf { it.isNotBlank() }?.let { ": \"$it\"" } ?: ""),
            )
        } ?: site.areaAnchors?.takeIf { it.isNotBlank() }?.let { DashMuted("Anchor farmer of the area: $it, not reviewed yet.") }
        site.anchors.forEach { a -> DashMuted("Call ${a.name}" + (a.phone?.let { " · $it" } ?: "")) }
        site.decisionNote?.takeIf { it.isNotBlank() }?.let { DashMuted("Note: $it") }
        site.answers.take(6).forEach { a -> DashMuted("${a.label}: ${a.value}") }
        HistoryLines(site.history.take(4))
        actions()
    }
}

@Composable
private fun HistoryLines(history: List<HistoryEntryDto>) {
    if (history.isEmpty()) return
    Text("History", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = D3Ink)
    history.forEach { h ->
        DashMuted(
            listOfNotNull(h.on?.let(::dayOf), h.event, h.by, h.detail).filter { it.isNotBlank() }.joinToString(" · "),
        )
    }
}

/** The link of a member with no email on file, to give them: it works once, until it expires. */
@Composable
internal fun ActivationLinkBox(link: MemberActivationDto) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(link.link) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().border(BorderStroke(1.dp, D3Line), RoundedCornerShape(8.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("${link.name.ifBlank { "This member" }} has no email on file", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = D3Ink)
        DashMuted(
            "So the activation link could not be emailed. Give them this link: they add their email when activating. It works once" +
                (link.expiresAt?.let { ", until ${dayOf(it)}." } ?: "."),
        )
        Text(link.link, fontSize = 12.sp, color = D3Ink)
        DashLink(if (copied) "Copied" else "Copy link") {
            clipboard.setText(AnnotatedString(link.link))
            copied = true
        }
    }
}

/** "800 m" or "3.4 km". */
internal fun kmText(km: Double): String =
    if (km < 1) "${(km * 1000).toInt()} m" else "${(km * 10).toInt() / 10.0} km"
