package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.net.AuthMeDto
import rw.mworozi.mobile.net.NationalApplicantDto
import rw.mworozi.mobile.net.NationalAssociationOptionDto
import rw.mworozi.mobile.net.NationalFarmerDto
import rw.mworozi.mobile.net.NationalFarmersDto
import rw.mworozi.mobile.net.NationalRegistrationsDto
import rw.mworozi.mobile.net.nationalApprove
import rw.mworozi.mobile.net.nationalFarmers
import rw.mworozi.mobile.net.nationalForward
import rw.mworozi.mobile.net.nationalReactivateFarmer
import rw.mworozi.mobile.net.nationalReject
import rw.mworozi.mobile.net.nationalRegistrations
import rw.mworozi.mobile.net.nationalRequestInfo
import rw.mworozi.mobile.net.nationalSuspendFarmer

// Registration approvals (farmers not under an association register directly and are decided here, or forwarded to
// the association they declare) and the independent farmers the national level approved.

private enum class NationalDecision { APPROVE, REJECT, INFO, FORWARD }

private fun isOpen(a: NationalApplicantDto) = a.status == "Pending review" || a.status == "More information requested"

private fun place(district: String?, province: String?) = listOfNotNull(district, province).filter { it.isNotBlank() }.joinToString(", ")

/** The Review tab of a national administrator: the registrations, and one opened with its decisions. */
@Composable
internal fun NationalRegistrationsScreen(context: AdminContext, me: AuthMeDto) {
    NationalRegistrationsContent(context, me, initialReference = null, onBack = null)
}

/** The registrations; [initialReference] opens one first (from the dashboard), [onBack] leaves the page. */
@Composable
internal fun NationalRegistrationsContent(context: AdminContext, me: AuthMeDto, initialReference: String?, onBack: (() -> Unit)?) {
    val load = rememberAdminLoad(context, "national.registrations", NationalRegistrationsDto.serializer()) { context.api.nationalRegistrations() }
    val write = rememberNationalWrite(context)
    var opened by remember { mutableStateOf(initialReference) }
    var fullRecord by remember { mutableStateOf<String?>(null) }
    var search by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var sector by remember { mutableStateOf<String?>(null) }
    var kind by remember { mutableStateOf<String?>(null) }
    val state = load.state
    val data = state.value

    val record = fullRecord
    if (record != null) {
        MemberReviewScreen(api = context.api, reference = record, canDecide = false, canManageMembers = false, onBack = { fullRecord = null }, onDecided = {}, onSessionEnded = context.onSessionEnded, decidedElsewhere = true)
        return
    }
    val chosen = opened?.let { ref -> data?.rows?.firstOrNull { it.reference == ref } }
    if (opened != null && (chosen != null || data == null)) {
        RegistrationDetail(
            context = context,
            me = me,
            reference = opened!!,
            applicant = chosen,
            associations = data?.associations.orEmpty(),
            loading = state.loading,
            write = write,
            onDecided = { load.refresh() },
            onFullRecord = { fullRecord = it },
            onBack = {
                write.done = null
                if (initialReference != null && onBack != null) {
                    onBack()
                } else {
                    opened = null
                }
            },
        )
        return
    }

    AdminList {
        nationalHeader(
            "Registration approvals",
            "Farmers who are not under an association register directly and are approved here. Applicants who declare membership of an association are forwarded to that association.",
            onBack,
        )
        write.done?.let { item { NationalBanner(it, ChipKind.OK) } }
        nationalLoadState(state)
        if (data != null) {
            item { NationalTiles(data.kpis) }
            if (!nationalMayDecide(me)) {
                item { NationalBanner("Your national role is view only: you can follow registrations, and an administrator decides on them.", ChipKind.NEUTRAL) }
            }
            item { NationalSearch(search, "Registration, name or phone") { search = it } }
            item { NationalChips(nationalFilterOptions(data.rows.map { it.status }, "All statuses"), status) { status = it } }
            item { NationalChips(nationalFilterOptions(data.rows.map { it.sector }, "All sectors"), sector) { sector = it } }
            item {
                NationalChips(
                    listOf(null to "Any association", "Not under an association" to "Not under an association", "Declares membership" to "Declares membership", "Forwarded" to "Forwarded"),
                    kind,
                ) { kind = it }
            }
            val shown = data.rows.filter { a ->
                (status == null || a.status == status) &&
                    (sector == null || a.sector == sector) &&
                    (kind == null || associationKind(a) == kind) &&
                    nationalMatches(search, a.reference, a.name, a.phone, a.farm, a.district)
            }
            item { MutedText("${data.rows.count(::isOpen)} open · ${shown.size} shown · farmers not under an association") }
            if (shown.isEmpty()) item { MutedText("No registrations match the search and filters.") }
            items(shown) { a -> ApplicantCard(a) { write.done = null; opened = a.reference } }
        }
        item { RefreshButton(state.loading) { load.refresh() } }
    }
}

private fun associationKind(a: NationalApplicantDto): String = when {
    a.declared != null -> "Declares membership"
    a.status == "Forwarded to association" -> "Forwarded"
    else -> "Not under an association"
}

@Composable
private fun ApplicantCard(a: NationalApplicantDto, onClick: () -> Unit) {
    AdminCard(onClick = onClick) {
        NationalCardTitle(a.name.ifBlank { a.reference }, a.status)
        if (a.phone.isNotBlank()) Text(a.phone, fontSize = 14.sp, color = AdminInk)
        MutedText("${a.sector} · ${a.role}")
        MutedText("${a.farm} · " + place(a.district, a.province).ifBlank { "Location not given" })
        MutedText(a.association)
        MutedText("${a.reference} · Submitted ${nationalDate(a.submitted)}")
        a.note?.takeIf { it.isNotBlank() }?.let { MutedText("Note: $it") }
    }
}

@Composable
private fun RegistrationDetail(
    context: AdminContext,
    me: AuthMeDto,
    reference: String,
    applicant: NationalApplicantDto?,
    associations: List<NationalAssociationOptionDto>,
    loading: Boolean,
    write: NationalWrite,
    onDecided: () -> Unit,
    onFullRecord: (String) -> Unit,
    onBack: () -> Unit,
) {
    var deciding by remember { mutableStateOf<NationalDecision?>(null) }
    AdminList {
        item { BackButton(onBack) }
        if (applicant == null) {
            item { ScreenTitle(reference, null) }
            item { if (loading) Spinner() else MutedText("This registration is not in the list any more.") }
            return@AdminList
        }
        val a = applicant
        item { MutedText("${a.sector} · ${a.role}") }
        item { ScreenTitle("${a.reference} · ${a.name}", null) }
        write.done?.let { item { NationalBanner(it, ChipKind.OK) } }
        item {
            AdminCard {
                NationalCardTitle("Status", a.status)
                LabelValue("Phone", a.phone.ifBlank { "—" })
                LabelValue("Farm (as declared)", a.farm.ifBlank { "—" })
                LabelValue("Location", place(a.district, a.province).ifBlank { "Not given" })
                LabelValue("Association", a.association.ifBlank { "—" })
                LabelValue("Submitted", nationalDate(a.submitted))
                LabelValue("Decided", a.decided?.let { nationalDate(it) } ?: "Not yet")
                LabelValue("Note", a.note?.takeIf { it.isNotBlank() } ?: "—")
            }
        }
        val forwardTo = associations.filter { it.category == a.category }
        if (isOpen(a)) {
            if (nationalMayDecide(me)) {
                item {
                    AdminCard {
                        Text("Decision", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { write.clear(); deciding = NationalDecision.APPROVE },
                                enabled = !write.busy,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = AdminBlue),
                            ) { Text("Approve registration") }
                            if (forwardTo.isNotEmpty()) {
                                OutlinedButton(onClick = { write.clear(); deciding = NationalDecision.FORWARD }, enabled = !write.busy, modifier = Modifier.fillMaxWidth()) {
                                    Text("Forward to the association", color = AdminBlue)
                                }
                            }
                            OutlinedButton(onClick = { write.clear(); deciding = NationalDecision.INFO }, enabled = !write.busy, modifier = Modifier.fillMaxWidth()) {
                                Text("Request more information", color = AdminBlue)
                            }
                            OutlinedButton(onClick = { write.clear(); deciding = NationalDecision.REJECT }, enabled = !write.busy, modifier = Modifier.fillMaxWidth()) {
                                Text("Reject registration", color = NationalRed)
                            }
                        }
                    }
                }
            } else {
                item { MutedText("Your national role is view only: an administrator decides on registrations.") }
            }
        }
        if (a.status != "Forwarded to association") {
            item { NationalLink("Open the full record (farms and map)") { onFullRecord(a.reference) } }
        }
        item { NationalHistory(a.history) }
    }

    val a = applicant ?: return
    val ref = a.reference
    when (deciding) {
        NationalDecision.APPROVE -> NationalTextDialog(
            title = "Approve $ref",
            intro = "${a.name} becomes an independent ${a.sector.lowercase()} farmer and is told by notification.",
            label = "Note (optional)",
            required = false,
            confirm = "Approve registration",
            write = write,
            onConfirm = { note ->
                write.run("$ref approved.", onSuccess = { deciding = null; onDecided() }) {
                    context.api.nationalApprove(ref, note.ifBlank { null })
                }
            },
            onDismiss = { deciding = null },
        )
        NationalDecision.REJECT -> NationalTextDialog(
            title = "Reject $ref",
            intro = "${a.name} is told the reason.",
            label = "Reason",
            required = true,
            confirm = "Reject registration",
            write = write,
            destructive = true,
            onConfirm = { reason ->
                write.run("$ref rejected.", onSuccess = { deciding = null; onDecided() }) { context.api.nationalReject(ref, reason) }
            },
            onDismiss = { deciding = null },
        )
        NationalDecision.INFO -> NationalTextDialog(
            title = "Ask ${a.name} for more information",
            intro = "The registration stays open; the applicant is told what to send.",
            label = "Message to the applicant",
            required = true,
            confirm = "Send request",
            write = write,
            hint = "For example “Send a photo of your farm and a copy of your national ID.”",
            onConfirm = { message ->
                write.run("Request sent to the applicant.", onSuccess = { deciding = null; onDecided() }) {
                    context.api.nationalRequestInfo(ref, message)
                }
            },
            onDismiss = { deciding = null },
        )
        NationalDecision.FORWARD -> {
            val options = associations.filter { it.category == a.category }
            val match = options.firstOrNull { o -> a.declared != null && o.name.equals(a.declared, ignoreCase = true) }
            var association by remember(ref) { mutableStateOf((match ?: options.firstOrNull())?.code) }
            NationalTextDialog(
                title = "Forward $ref to the association",
                intro = if (a.declared != null) {
                    "${a.name} declares membership of “${a.declared}”. The association decides from then on, and both it and the applicant are told."
                } else {
                    "The association decides from then on, and both it and the applicant are told."
                },
                label = "Note to the association (optional)",
                required = false,
                confirm = "Forward to the association",
                write = write,
                confirmEnabled = association != null,
                extra = {
                    Text("Association", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = AdminMuted)
                    NationalChips(options.map { it.code to it.name }, association ?: "") { association = it }
                },
                onConfirm = { note ->
                    val code = association ?: return@NationalTextDialog
                    val name = options.firstOrNull { it.code == code }?.name ?: code
                    write.run("$ref forwarded to $name.", onSuccess = { deciding = null; onDecided() }) {
                        context.api.nationalForward(ref, code, note.ifBlank { null })
                    }
                },
                onDismiss = { deciding = null },
            )
        }
        null -> Unit
    }
}

// ---------- independent farmers ----------

/** The Members tab of a national administrator: the independent farmers, with Suspend and Reactivate. */
@Composable
internal fun NationalFarmersScreen(context: AdminContext, me: AuthMeDto) {
    NationalFarmersContent(context, me, onBack = null)
}

@Composable
internal fun NationalFarmersContent(context: AdminContext, me: AuthMeDto, onBack: (() -> Unit)?) {
    val load = rememberAdminLoad(context, "national.farmers", NationalFarmersDto.serializer()) { context.api.nationalFarmers() }
    val write = rememberNationalWrite(context)
    var opened by remember { mutableStateOf<String?>(null) }
    var fullRecord by remember { mutableStateOf<String?>(null) }
    var search by remember { mutableStateOf("") }
    var sector by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var changing by remember { mutableStateOf<NationalFarmerDto?>(null) }
    val state = load.state
    val data = state.value
    val may = nationalMayDecide(me)

    val record = fullRecord
    if (record != null) {
        MemberReviewScreen(api = context.api, reference = record, canDecide = false, canManageMembers = false, onBack = { fullRecord = null }, onDecided = {}, onSessionEnded = context.onSessionEnded, decidedElsewhere = true)
        return
    }
    val chosen = opened?.let { ref -> data?.rows?.firstOrNull { it.reference == ref } }
    if (chosen != null) {
        AdminList {
            item { BackButton { write.done = null; opened = null } }
            item { MutedText("${chosen.sector} · ${chosen.role} · independent farmer") }
            item { ScreenTitle("${chosen.record} · ${chosen.name}", null) }
            write.done?.let { item { NationalBanner(it, ChipKind.OK) } }
            item {
                AdminCard {
                    NationalCardTitle("Status", chosen.status)
                    LabelValue("Registration", chosen.reference)
                    LabelValue("Phone", chosen.phone.ifBlank { "—" })
                    LabelValue("Location", place(chosen.district, chosen.province).ifBlank { "Not given" })
                    LabelValue("Approved", chosen.approved?.let { nationalDate(it) } ?: "—")
                    LabelValue("Last record", chosen.lastRecord?.let { nationalDate(it) } ?: "None yet")
                }
            }
            if (may) {
                item {
                    if (chosen.status == "Active") {
                        OutlinedButton(onClick = { write.clear(); changing = chosen }, enabled = !write.busy, modifier = Modifier.fillMaxWidth()) {
                            Text("Suspend farmer", color = NationalRed)
                        }
                    } else {
                        Button(
                            onClick = { write.clear(); changing = chosen },
                            enabled = !write.busy,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = AdminBlue),
                        ) { Text("Reactivate") }
                    }
                }
            }
            item { NationalLink("Open the full record (farms and map)") { fullRecord = chosen.reference } }
            item { NationalHistory(chosen.history) }
        }
    } else {
        AdminList {
            nationalHeader("Independent farmers", "Farmers not under an association, approved by the national level.", onBack)
            write.done?.let { item { NationalBanner(it, ChipKind.OK) } }
            nationalLoadState(state)
            if (data != null) {
                item { NationalTiles(data.kpis) }
                item { NationalSearch(search, "Farmer record, name or phone") { search = it } }
                item { NationalChips(nationalFilterOptions(data.rows.map { it.sector }, "All sectors"), sector) { sector = it } }
                item { NationalChips(nationalFilterOptions(data.rows.map { it.status }, "All statuses"), status) { status = it } }
                val shown = data.rows.filter { f ->
                    (sector == null || f.sector == sector) && (status == null || f.status == status) &&
                        nationalMatches(search, f.record, f.reference, f.name, f.phone)
                }
                item { MutedText("${shown.size} of ${data.rows.size} farmers") }
                if (shown.isEmpty()) item { MutedText("No farmers match the search and filters.") }
                items(shown) { f ->
                    AdminCard(onClick = { write.done = null; opened = f.reference }) {
                        NationalCardTitle(f.name.ifBlank { f.record }, f.status)
                        if (f.phone.isNotBlank()) Text(f.phone, fontSize = 14.sp, color = AdminInk)
                        MutedText("${f.record} · ${f.sector} · ${f.role}")
                        MutedText(place(f.district, f.province).ifBlank { "Location not given" })
                        MutedText(
                            "Approved ${f.approved?.let { nationalDate(it) } ?: "—"} · Last record ${f.lastRecord?.let { nationalDate(it) } ?: "none yet"}",
                        )
                        if (may) {
                            if (f.status == "Active") {
                                NationalLink("Suspend farmer") { write.clear(); changing = f }
                            } else {
                                NationalLink("Reactivate") { write.clear(); changing = f }
                            }
                        }
                    }
                }
            }
            item { RefreshButton(state.loading) { load.refresh() } }
        }
    }

    changing?.let { f ->
        if (f.status == "Active") {
            NationalTextDialog(
                title = "Suspend ${f.name}",
                intro = "They are told the reason and can no longer record until reactivated.",
                label = "Reason",
                required = true,
                confirm = "Suspend farmer",
                write = write,
                destructive = true,
                onConfirm = { reason ->
                    write.run("${f.name} suspended.", onSuccess = { changing = null; load.refresh() }) {
                        context.api.nationalSuspendFarmer(f.reference, reason)
                    }
                },
                onDismiss = { changing = null },
            )
        } else {
            NationalTextDialog(
                title = "Reactivate ${f.name}",
                intro = "They are told and can record again.",
                label = "Note (optional)",
                required = false,
                confirm = "Reactivate",
                write = write,
                onConfirm = { note ->
                    write.run("${f.name} reactivated.", onSuccess = { changing = null; load.refresh() }) {
                        context.api.nationalReactivateFarmer(f.reference, note.ifBlank { null })
                    }
                },
                onDismiss = { changing = null },
            )
        }
    }
}
