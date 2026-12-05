package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.TextButton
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
import rw.mworozi.mobile.net.AnchorAreaScopeDto
import rw.mworozi.mobile.net.AnchorFlagDto
import rw.mworozi.mobile.net.AnchorStatsDto
import rw.mworozi.mobile.net.AnchorWorkDto
import rw.mworozi.mobile.net.AssociationAnchorDto
import rw.mworozi.mobile.net.AuthMeDto
import rw.mworozi.mobile.net.associationAnchorFlags
import rw.mworozi.mobile.net.associationAnchorList
import rw.mworozi.mobile.net.associationAnchorWork
import rw.mworozi.mobile.net.resolveAssociationAnchorFlag

// The web's anchor farmers pages for an association (anchor-farmers.tsx, anchor-work-page.tsx): each anchor farmer's
// area and figures, their work (registrations reviewed, visits, concerns, messages), and the concerns they raised,
// answered here. Adding an anchor farmer and changing their area stay on the anchor management screen.

private fun anchorRole(me: AuthMeDto) = me.activeRoleId ?: "own"

/** "2 sectors: Byumba, Rukomo" or "No area yet". */
private fun scopeText(scope: AnchorAreaScopeDto): String {
    if (scope.areas.isEmpty()) return "No area yet"
    val level = scope.level?.lowercase() ?: "area"
    val word = if (scope.areas.size == 1) level else if (level.endsWith("y")) level.dropLast(1) + "ies" else level + "s"
    return "${scope.areas.size} $word: ${scope.areas.joinToString(", ") { it.name }}"
}

/** The anchor farmers with their area and figures (a row opens their work), and the concerns they raised. */
@Composable
internal fun AssociationAnchorWorkPage(
    context: AdminContext,
    me: AuthMeDto,
    onBack: () -> Unit,
    onOpenMember: ((String) -> Unit)? = null,
) {
    val anchors = rememberAdminLoad(context, "assoc.anchors.list.${anchorRole(me)}", ListSerializer(AssociationAnchorDto.serializer())) {
        context.api.associationAnchorList()
    }
    var tab by remember { mutableStateOf("anchors") }
    var opened by remember { mutableStateOf<String?>(null) }
    val open = opened?.let { id -> anchors.state.value?.firstOrNull { it.userId == id } }
    if (open != null) {
        AnchorWorkScreen(
            context = context,
            me = me,
            anchor = open,
            onBack = { opened = null },
            onOpenMember = onOpenMember,
            onChanged = { anchors.refresh() },
            onRemoved = {
                opened = null
                anchors.refresh()
            },
        )
        return
    }
    val s = anchors.state
    val list = s.value
    val openConcerns = list.orEmpty().sumOf { it.stats.openFlags }
    AdminList {
        item { BackButton(onBack) }
        item { ScreenTitle("Anchor farmers' work", "Each anchor farmer's area and work, and the concerns they raised about farmers.") }
        item {
            AssocChoices(
                listOf("anchors" to "Anchor farmers", "concerns" to if (openConcerns > 0) "Concerns ($openConcerns open)" else "Concerns"),
                tab,
            ) { tab = it }
        }
        if (tab == "anchors") {
            if (s.fromCache) item { SavedNote() }
            if (s.notAllowed) item { MutedText("Your role cannot see the anchor farmers.") }
            if (list == null) {
                item { LoadingOrMessage(s) }
            } else {
                if (list.isEmpty()) item { MutedText("No anchor farmers yet. Add them from the anchor farmers screen of the dashboard.") }
                items(list, key = { it.userId }) { a -> AnchorRow(a) { opened = a.userId } }
            }
            item { RefreshButton(s.loading) { anchors.refresh() } }
        } else {
            item { ConcernsSection(context, me, onOpenMember = onOpenMember, onAnswered = { anchors.refresh() }) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnchorRow(a: AssociationAnchorDto, onOpen: () -> Unit) {
    AdminCard(onClick = onOpen) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(a.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk, modifier = Modifier.weight(1f))
            if (a.status == "SUSPENDED") StatusChip("Suspended", ChipKind.WAIT) else StatusChip("Active", ChipKind.OK)
        }
        MutedText(listOfNotNull(a.farmerId, a.category, a.district).filter { it.isNotBlank() }.joinToString(" · "))
        MutedText(scopeText(a.scope))
        MutedText(
            "${countOf(a.stats.farmers, "farmer", "farmers")} in the area · ${a.stats.waiting} to review · " +
                "${countOf(a.stats.visits, "visit", "visits")} in 30 days",
        )
        if (a.stats.openFlags > 0) {
            FlowRow { StatusChip("${a.stats.openFlags} open concern${if (a.stats.openFlags == 1) "" else "s"}", ChipKind.WAIT) }
        }
    }
}

@Composable
private fun AnchorStatTiles(stats: AnchorStatsDto) {
    TileGrid(
        listOf(
            "Farmers in the area" to stats.farmers.toString(),
            "Waiting for their review" to stats.waiting.toString(),
            "Sent on to you" to stats.forwarded.toString(),
            "Rejected by them" to stats.rejected.toString(),
            "Visits, last 30 days" to stats.visits.toString(),
            "Follow-ups due" to stats.followUpsDue.toString(),
            "Open concerns" to stats.openFlags.toString(),
            "Messages sent" to stats.messages.toString(),
        ),
    )
    if (stats.farmsWaiting > 0) MutedText("${countOf(stats.farmsWaiting, "member has", "members have")} farms added later, waiting for their review.")
}

/** One anchor farmer: their area, figures and work, with suspend, reactivate and switch back to a normal member. */
@Composable
private fun AnchorWorkScreen(
    context: AdminContext,
    me: AuthMeDto,
    anchor: AssociationAnchorDto,
    onBack: () -> Unit,
    onOpenMember: ((String) -> Unit)?,
    onChanged: () -> Unit,
    onRemoved: () -> Unit,
) {
    val work = rememberAdminLoad(context, "assoc.anchor.work.${anchor.userId}", AnchorWorkDto.serializer()) {
        context.api.associationAnchorWork(anchor.userId)
    }
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf("reviews") }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var dialogError by remember { mutableStateOf<String?>(null) }
    val mayChange = associationMayChange(me, AssociationArea.ANCHORS)
    val suspended = anchor.status == "SUSPENDED"

    fun act(success: String, removed: Boolean = false, block: suspend () -> Unit) {
        busy = true
        note = null
        dialogError = null
        scope.launch {
            val error = associationWrite(context.onSessionEnded, block)
            busy = false
            if (error == null) {
                dialog = null
                note = success to false
                if (removed) onRemoved() else {
                    work.refresh()
                    onChanged()
                }
            } else if (dialog != null) {
                dialogError = error
            } else {
                note = error to true
            }
        }
    }

    val s = work.state
    val w = s.value
    AdminList {
        item { BackButton(onBack) }
        item {
            ScreenTitle(
                anchor.name,
                listOfNotNull(
                    if (suspended) "Suspended" else "Active anchor farmer",
                    anchor.category,
                    anchor.farmerId,
                    anchor.since?.let { "since ${dayOf(it)}" },
                ).filter { it.isNotBlank() }.joinToString(" · "),
            )
        }
        note?.let { (text, error) -> item { ActionNote(text, error) } }
        if (suspended) {
            item {
                MutedText("Suspended: registrations of their area come to you alone, and they cannot visit, flag or message until reactivated.")
            }
        }
        if (mayChange) {
            item {
                androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (suspended) {
                        AssocButton("Reactivate", enabled = !busy) {
                            act("${anchor.name} is an active anchor farmer again.") { context.api.reactivateAnchor(anchor.userId) }
                        }
                    } else {
                        AssocButton("Suspend", enabled = !busy) { dialogError = null; dialog = "suspend" }
                    }
                    AssocButton("Switch back to a normal member", enabled = !busy, color = AssocRed) { dialogError = null; dialog = "remove" }
                }
            }
        }
        if (s.fromCache) item { SavedNote() }
        if (w == null) {
            item { LoadingOrMessage(s) }
        } else {
            if (w.scope.areas.isEmpty()) item { MutedText("No area yet: give them one so the registrations and farmers of it reach them.") }
            item { AnchorStatTiles(w.stats) }
            item {
                DetailSection("Area they look after") {
                    if (w.scope.areas.isEmpty()) MutedText("No area yet.")
                    w.scope.areas.forEach { a ->
                        Text(a.name + (a.within?.let { ", in $it" } ?: ""), fontSize = 14.sp, color = AdminInk)
                    }
                }
            }
            item {
                DetailSection("Contact and own farm") {
                    anchor.phone?.let { LabelValue("Phone", it) }
                    anchor.email?.let { LabelValue("Email", it) }
                    anchor.farm?.let { LabelValue("Their farm", it) }
                    listOfNotNull(anchor.sector?.let { "$it sector" }, anchor.district).takeIf { it.isNotEmpty() }
                        ?.let { LabelValue("Where they farm", it.joinToString(", ")) }
                }
            }
            item {
                AssocChoices(
                    listOf(
                        "reviews" to "Reviewed (${w.reviews.size})",
                        "visits" to "Visits (${w.visits.size})",
                        "concerns" to "Concerns (${w.flags.count { it.status == "OPEN" }} open)",
                        "messages" to "Messages (${w.messages.size})",
                    ),
                    tab,
                ) { tab = it }
            }
            when (tab) {
                "reviews" -> {
                    if (w.reviews.isEmpty()) item { MutedText("They have not reviewed any registration yet.") }
                    items(w.reviews) { m ->
                        AdminCard(onClick = onOpenMember?.let { open -> { open(m.reference) } }) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("${m.firstName} ${m.lastName}".trim().ifBlank { m.reference }, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk, modifier = Modifier.weight(1f))
                                StatusChip(statusLabel(m.status), statusKind(m.status))
                            }
                            MutedText(listOfNotNull(m.reference, m.role?.title, m.district).filter { it.isNotBlank() }.joinToString(" · "))
                            m.anchorReview?.let { r ->
                                MutedText(
                                    (if (r.decision == "FORWARDED") "Sent on to you" else "Rejected") +
                                        (r.at?.let { " on ${dayOf(it)}" } ?: "") + (r.note?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: ""),
                                )
                            }
                        }
                    }
                }
                "visits" -> {
                    if (w.visits.isEmpty()) item { MutedText("No visits recorded yet.") }
                    items(w.visits) { v ->
                        AdminCard(onClick = v.reference?.let { ref -> onOpenMember?.let { open -> { open(ref) } } }) {
                            Text(v.farmer ?: v.reference.orEmpty(), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                            MutedText(listOfNotNull(v.visitedOn, v.purpose).filter { it.isNotBlank() }.joinToString(" · "))
                            v.notes?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 13.sp, color = AdminInk) }
                            v.advice?.takeIf { it.isNotBlank() }?.let { LabelValue("Advice", it) }
                            v.followUpOn?.let { LabelValue("Follow-up", it + if (v.followUpDone) " · done" else "") }
                        }
                    }
                }
                "concerns" -> {
                    if (w.flags.isEmpty()) item { MutedText("No concerns raised yet.") }
                    items(w.flags) { f -> ConcernCard(f, onOpenMember, answer = null) }
                }
                else -> {
                    if (w.messages.isEmpty()) item { MutedText("They have not sent any message yet.") }
                    items(w.messages) { m ->
                        AdminCard {
                            Text(m.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                            Text(m.body, fontSize = 13.sp, color = AdminInk)
                            MutedText(
                                listOfNotNull(m.createdAt?.let(::dayOf), m.audience, countOf(m.recipients, "recipient", "recipients"))
                                    .filter { it.isNotBlank() }.joinToString(" · "),
                            )
                        }
                    }
                }
            }
        }
        item { RefreshButton(s.loading) { work.refresh() } }
    }

    when (dialog) {
        "suspend" -> AssocConfirmDialog(
            title = "Suspend ${anchor.name}?",
            text = "Registrations of their area come to you alone, and they cannot visit, flag or message until you reactivate them.",
            confirm = "Suspend",
            busy = busy,
            error = dialogError,
            onConfirm = { act("${anchor.name} is suspended as an anchor farmer.") { context.api.suspendAnchor(anchor.userId) } },
            onDismiss = { dialog = null },
        )
        "remove" -> AssocConfirmDialog(
            title = "Switch ${anchor.name} back to a normal member?",
            text = "They stop being an anchor farmer and stay a member of the association.",
            confirm = "Switch back",
            busy = busy,
            error = dialogError,
            onConfirm = { act("${anchor.name} is a normal member again.", removed = true) { context.api.removeAnchor(anchor.userId) } },
            onDismiss = { dialog = null },
        )
    }
}

/** A concern: who raised it about whom, why, and the answer; [answer] opens the answer dialog while it is open. */
@Composable
private fun ConcernCard(f: AnchorFlagDto, onOpenMember: ((String) -> Unit)?, answer: (() -> Unit)?) {
    AdminCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(f.reason, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk, modifier = Modifier.weight(1f))
            if (f.status == "OPEN") StatusChip("Open", ChipKind.WAIT) else StatusChip("Answered", ChipKind.OK)
        }
        MutedText(
            listOfNotNull(f.farmer, f.reference, f.by?.let { "raised by $it" }, f.createdAt?.let(::dayOf))
                .filter { it.isNotBlank() }.joinToString(" · "),
        )
        f.details?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 13.sp, color = AdminInk) }
        f.resolution?.takeIf { it.isNotBlank() }?.let {
            LabelValue(f.resolvedBy?.let { by -> "Answer by $by" } ?: "Answer", it)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val ref = f.reference
            if (ref != null && onOpenMember != null) {
                TextButton(onClick = { onOpenMember(ref) }) { Text("Open the farmer", color = AdminBlue) }
            }
            if (answer != null && f.status == "OPEN") {
                TextButton(onClick = answer) { Text("Answer", color = AdminBlue, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

/** The concerns of every anchor farmer, open or answered; answering one tells the anchor farmer. */
@Composable
private fun ConcernsSection(context: AdminContext, me: AuthMeDto, onOpenMember: ((String) -> Unit)?, onAnswered: () -> Unit) {
    var status by remember { mutableStateOf("OPEN") }
    val flags = rememberAdminLoad(context, "assoc.anchors.flags.${anchorRole(me)}.$status", ListSerializer(AnchorFlagDto.serializer())) {
        context.api.associationAnchorFlags(status.takeIf { it != "ALL" })
    }
    val scope = rememberCoroutineScope()
    var answering by remember { mutableStateOf<AnchorFlagDto?>(null) }
    var busy by remember { mutableStateOf(false) }
    var dialogError by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    val mayChange = associationMayChange(me, AssociationArea.ANCHORS)
    val s = flags.state
    androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AssocChoices(listOf("OPEN" to "Open", "RESOLVED" to "Answered", "ALL" to "All"), status) { status = it }
        note?.let { ActionNote(it, error = false) }
        if (s.fromCache) SavedNote()
        if (s.notAllowed) MutedText("Your role cannot see the concerns.")
        val list = s.value
        if (list == null) {
            LoadingOrMessage(s)
        } else {
            if (list.isEmpty()) MutedText(if (status == "OPEN") "No open concern." else "No concerns raised yet.")
            list.forEach { f ->
                ConcernCard(f, onOpenMember, answer = if (mayChange) ({ dialogError = null; answering = f }) else null)
            }
        }
        RefreshButton(s.loading) { flags.refresh() }
    }
    answering?.let { f ->
        AssocReasonDialog(
            title = "Answer the concern",
            text = "${f.reason}${f.farmer?.let { " · $it" } ?: ""}. The anchor farmer who raised it is told your answer.",
            label = "Your answer",
            confirm = "Send answer",
            busy = busy,
            error = dialogError,
            minLength = 1,
            destructive = false,
            onConfirm = { answer ->
                busy = true
                dialogError = null
                scope.launch {
                    val error = associationWrite(context.onSessionEnded) { context.api.resolveAssociationAnchorFlag(f.id, answer) }
                    busy = false
                    if (error == null) {
                        answering = null
                        note = "Answered. The anchor farmer is told."
                        flags.refresh()
                        onAnswered()
                    } else {
                        dialogError = error
                    }
                }
            },
            onDismiss = { answering = null },
        )
    }
}
