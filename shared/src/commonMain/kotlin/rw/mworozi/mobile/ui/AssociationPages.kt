package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ktor.client.plugins.ResponseException
import io.ktor.client.statement.bodyAsText
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.net.AuthMeDto
import rw.mworozi.mobile.net.MworoziJson

// The association portal's remaining pages (veterinarians, visit reports, anchor farmers' work, analytics), their entry
// points for the More tab, and the small parts they share.

internal val AssocRed = Color(0xFFB91C1C)
internal val AssocGreen = Color(0xFF087443)

/** What the role in use may change, as the server allows it (AuthInterceptor.mayChange). */
internal enum class AssociationArea { MEMBERS, VETS, ANCHORS, ACTIVATION, PROVIDERS }

/** Whether [me] may change [area]: full access always; membership officers members, vets and anchors; clerks activation links. */
internal fun associationMayChange(me: AuthMeDto, area: AssociationArea): Boolean = when (me.access) {
    null, "", "ADMIN" -> true
    "MEMBERSHIP" -> area != AssociationArea.PROVIDERS
    "DATA_CLERK" -> area == AssociationArea.ACTIVATION
    else -> false
}

/** The pages this file adds to an association administrator's More tab. */
internal fun associationMorePages(me: AuthMeDto): List<AdminPageLink> {
    if (me.adminRole != "ASSOCIATION_ADMIN") return emptyList()
    return listOf(
        AdminPageLink("vets", "Veterinarians", "Vets working with you: their work, pause or resume, add a vet."),
        AdminPageLink("vet-registrations", "Vet registrations", "Vets who asked to work with you: approve or turn down."),
        AdminPageLink("vet-reports", "Visit reports", "What vets found and did on your members' farms."),
        AdminPageLink("anchor-work", "Anchor farmers' work", "Each anchor farmer's area, reviews and visits, and their concerns."),
        AdminPageLink("analytics", "Analytics", "Membership and production trends, by district and actor type."),
    )
}

/**
 * Every one of an association administrator's actions (the same destinations as the More tab's own list), for a
 * "Pages" shortcut shown right on the Dashboard tab — the prototype and the web keep these in a sidebar that is
 * always on screen beside the dashboard; a phone has no room for that sidebar, so the dashboard links to them instead.
 */
internal fun associationQuickActions(me: AuthMeDto): List<AdminPageLink> {
    if (me.adminRole != "ASSOCIATION_ADMIN") return emptyList()
    val canChange = me.access != "VIEWER"
    val isOwner = me.access == "ADMIN"
    return associationMorePages(me) + listOfNotNull(
        AdminPageLink("invitations", "Invitations", "Invite an administrator, resend or revoke an invitation."),
        AdminPageLink("member-import", "Import members", "Download, check and import an Excel member list.").takeIf { canChange },
        AdminPageLink("services", "Services & extension", "Service delivery, veterinary providers, coverage gaps and materials."),
        AdminPageLink("vet-requests", "Veterinary requests", "Review member requests and assign an eligible vet."),
        AdminPageLink("trainings", "Extension & trainings", "Schedule training sessions and review registrations."),
        AdminPageLink("communication", "Communication", "Send messages to selected association member groups."),
        AdminPageLink("association-settings", "Association settings", "Manage association lists and production rules.").takeIf { isOwner },
        AdminPageLink("association-users", "Association users & roles", "Invite colleagues and manage their access to association records.").takeIf { isOwner },
    )
}

/**
 * Renders a page of [associationMorePages]. [onOpenPage] opens another of them (e.g. the vet registrations from the
 * vets page). [onOpenMember], when given, opens a member's registration by its reference (from an anchor farmer's
 * reviews and visits, or a concern).
 */
@Composable
internal fun AssociationPage(
    context: AdminContext,
    me: AuthMeDto,
    page: String,
    onOpenPage: (String) -> Unit,
    onBack: () -> Unit,
    onOpenMember: ((String) -> Unit)? = null,
) {
    when (page) {
        "vets" -> AssociationVetsPage(context, me, onBack = onBack, onOpenRegistrations = { onOpenPage("vet-registrations") })
        "vet-registrations" -> AssociationVetRegistrationsPage(context, me, onBack = onBack)
        "vet-reports" -> AssociationVetReportsPage(context, me, onBack = onBack)
        "anchor-work" -> AssociationAnchorWorkPage(context, me, onBack = onBack, onOpenMember = onOpenMember)
        "analytics" -> AssociationAnalyticsPage(context, me, onBack = onBack)
        else -> AdminList {
            item { BackButton(onBack) }
            item { MutedText("This page is not available in the app yet.") }
        }
    }
}

// ---------- writing to the server ----------

/** The server's reason ("message": "…" or ["…", "…"]), without a leading "field: ", or null. */
internal suspend fun associationServerReason(e: ResponseException): String? {
    val body = runCatching { e.response.bodyAsText() }.getOrNull() ?: return null
    val message = runCatching { (MworoziJson.parseToJsonElement(body) as? JsonObject)?.get("message") }.getOrNull()
    val parts = when (message) {
        is JsonPrimitive -> listOf(message.content)
        is JsonArray -> message.mapNotNull { (it as? JsonPrimitive)?.content }
        else -> emptyList()
    }
    return parts.map { it.replace(Regex("^[A-Za-z.\\[\\]0-9]+: "), "") }
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .ifBlank { null }
}

/**
 * Runs a write and returns null when it worked, else what to tell the person: 401 ends the session, 403 says the access
 * level cannot, other refusals give the server's reason; without a connection, that.
 */
internal suspend fun associationWrite(onSessionEnded: () -> Unit, block: suspend () -> Unit): String? = try {
    block()
    null
} catch (e: ResponseException) {
    when (e.response.status.value) {
        401 -> {
            onSessionEnded()
            "Your session has ended. Sign in again."
        }
        403 -> associationServerReason(e) ?: "Your access level cannot do this."
        404 -> associationServerReason(e) ?: "This is not in your association, or no longer exists."
        in 400..499 -> associationServerReason(e) ?: "That did not work. Check the details and try again."
        else -> "The server is not available. Try again later."
    }
} catch (e: IOException) {
    "No connection. Connect to the internet and try again."
} catch (e: SerializationException) {
    "The server sent an answer the app does not understand."
}

// ---------- dates (no clock or date library in the shared code) ----------

/** Days since 1970-01-01 of a civil date. */
private fun daysFromCivil(year: Int, month: Int, day: Int): Long {
    val y = if (month <= 2) year - 1 else year
    val era = (if (y >= 0) y else y - 399) / 400
    val yoe = y - era * 400
    val doy = (153 * (month + (if (month > 2) -3 else 9)) + 2) / 5 + day - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era * 146097L + doe - 719468L
}

/** "2026-12-05" shifted by [days] ("2026-11-06" for -29). Null when [isoDay] is not a yyyy-mm-dd date. */
internal fun shiftIsoDay(isoDay: String, days: Int): String? {
    val parts = isoDay.take(10).split('-')
    if (parts.size != 3) return null
    val (y, m, d) = parts.map { it.toIntOrNull() ?: return null }
    val z = daysFromCivil(y, m, d) + days + 719468L
    val era = (if (z >= 0) z else z - 146096) / 146097
    val doe = z - era * 146097
    val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val day = doy - (153 * mp + 2) / 5 + 1
    val month = if (mp < 10) mp + 3 else mp - 9
    val year = yoe + era * 400 + (if (month <= 2) 1 else 0)
    return "$year-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"
}

/** Whether [value] is a yyyy-mm-dd date. */
internal fun isIsoDay(value: String): Boolean =
    Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(value) && shiftIsoDay(value, 0) == value

// ---------- small parts ----------

/** What happened after an action: green when it worked, red when not. */
@Composable
internal fun ActionNote(text: String, error: Boolean) {
    Text(text, fontSize = 14.sp, color = if (error) AssocRed else AssocGreen)
}

/** A text field with the shared look. */
@Composable
internal fun AssocField(
    value: String,
    label: String,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    keyboard: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** One choice among [options] (value to label), as chips. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AssocChoices(options: List<Pair<String, String>>, selected: String?, enabled: Boolean = true, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(
                selected = selected == value,
                onClick = { onSelect(value) },
                enabled = enabled,
                label = { Text(label, fontSize = 13.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = AdminBlue.copy(alpha = 0.10f),
                    selectedLabelColor = AdminBlue,
                    labelColor = AdminInk,
                ),
            )
        }
    }
}

/** A full-width button for the page's main action. */
@Composable
internal fun AssocButton(text: String, enabled: Boolean = true, color: Color = AdminBlue, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(text, fontWeight = FontWeight.SemiBold, color = if (enabled) color else AdminMuted)
    }
}

/** Asks before a destructive action. */
@Composable
internal fun AssocConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    busy: Boolean,
    error: String? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text, fontSize = 14.sp, color = AdminInk)
                error?.let { ActionNote(it, error = true) }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !busy) {
                Text(if (busy) "Saving…" else confirm, color = AssocRed, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } },
    )
}

/** Asks for a reason before an action the person is told about (turn down, suspend, reject a farm…). */
@Composable
internal fun AssocReasonDialog(
    title: String,
    text: String,
    label: String,
    confirm: String,
    busy: Boolean,
    error: String? = null,
    minLength: Int = 3,
    destructive: Boolean = true,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text, fontSize = 14.sp, color = AdminInk)
                AssocField(reason, label, enabled = !busy, singleLine = false) { reason = it.take(500) }
                error?.let { ActionNote(it, error = true) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(reason.trim()) }, enabled = !busy && reason.trim().length >= minLength) {
                Text(if (busy) "Saving…" else confirm, color = if (destructive) AssocRed else AdminBlue, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } },
    )
}

/** "1 farm" or "3 farms". */
internal fun countOf(n: Int, one: String, many: String): String = if (n == 1) "1 $one" else "$n $many"

/** A code as words: "UNDER_WAY" → "Under way". */
internal fun wordsOf(code: String?): String =
    code.orEmpty().replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
