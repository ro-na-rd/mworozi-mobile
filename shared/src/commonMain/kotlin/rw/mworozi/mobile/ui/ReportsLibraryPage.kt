package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ktor.client.plugins.ResponseException
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.net.MworoziJson
import rw.mworozi.mobile.net.ReportDetailDto
import rw.mworozi.mobile.net.ReportRowDto
import rw.mworozi.mobile.net.ReportsPageDto
import rw.mworozi.mobile.net.acknowledgeReport
import rw.mworozi.mobile.net.correctReport
import rw.mworozi.mobile.net.emailReport
import rw.mworozi.mobile.net.report
import rw.mworozi.mobile.net.reportFile
import rw.mworozi.mobile.net.reports
import rw.mworozi.mobile.net.signReport
import rw.mworozi.mobile.platform.EXCEL_MIME_TYPE
import rw.mworozi.mobile.platform.PDF_MIME_TYPE
import rw.mworozi.mobile.platform.SaveExcelFileButton

// The reports a person sends and receives, as the web's Reports pages (features/reports): farm, vet, association and
// national reports for a period. The recipient acknowledges them, an association or RAB signs its own, the sender
// corrects figures while the period is open, and anyone who sees one can email it or save it as PDF or Excel.

private const val REPORTS_PAGE_SIZE = 30

/** The reports list and a report's page. [onBack] leaves the list. */
@Composable
internal fun ReportsLibraryPage(context: AdminContext, readOnly: Boolean, onBack: () -> Unit) {
    var openId by remember { mutableStateOf<String?>(null) }
    val opened = openId
    if (opened != null) {
        ReportDetailScreen(context, opened, readOnly) { openId = null }
    } else {
        ReportsListScreen(context, onOpen = { openId = it }, onBack = onBack)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportsListScreen(context: AdminContext, onOpen: (String) -> Unit, onBack: () -> Unit) {
    var box by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var page by remember { mutableStateOf(0) }
    val load = rememberAdminLoad(
        context,
        "reports.list.${box ?: "-"}.${status ?: "-"}.$search.$page",
        ReportsPageDto.serializer(),
    ) { context.api.reports(box = box, status = status, query = search, page = page, size = REPORTS_PAGE_SIZE) }
    val state = load.state
    val data = state.value
    AdminList {
        item { BackButton(onBack) }
        item { ScreenTitle("Reports", "Reports made from the records, for each period. Open one to read, acknowledge or share it.") }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(null to "All", "RECEIVED" to "Received", "MINE" to "Sent for me").forEach { (value, label) ->
                    ReportChip(label, box == value) { box = value; page = 0 }
                }
            }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(null to "Any status", "SENT" to "Not opened", "RECEIVED" to "Opened", "ACKNOWLEDGED" to "Acknowledged")
                    .forEach { (value, label) -> ReportChip(label, status == value) { status = value; page = 0 } }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("Search code, farm, period…", fontSize = 14.sp) },
                )
                SecondaryButton("Search") { search = query.trim(); page = 0 }
            }
        }
        if (state.fromCache) item { SavedNote() }
        if (state.notAllowed) item { MutedText("Your role cannot see reports.") }
        if (data == null) {
            item { LoadingOrMessage(state) }
        } else {
            if (data.items.isEmpty()) {
                item { MutedText("No report matches.") }
            } else {
                item { MutedText("${data.total} report${if (data.total == 1) "" else "s"}") }
            }
            items(data.items, key = { it.id }) { row -> ReportRowCard(row) { onOpen(row.id) } }
            val pages = if (data.size > 0) (data.total + data.size - 1) / data.size else 1
            if (pages > 1) {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        SecondaryButton("Previous", enabled = page > 0 && !state.loading) { page -= 1 }
                        MutedText("Page ${page + 1} of $pages")
                        SecondaryButton("Next", enabled = page + 1 < pages && !state.loading) { page += 1 }
                    }
                }
            }
        }
        item { RefreshButton(state.loading) { load.refresh() } }
    }
}

@Composable
private fun ReportChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontSize = 13.sp) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = AdminBlue.copy(alpha = 0.10f),
            selectedLabelColor = AdminBlue,
            labelColor = AdminInk,
        ),
    )
}

@Composable
private fun ReportRowCard(row: ReportRowDto, onClick: () -> Unit) {
    AdminCard(onClick = onClick) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(row.code, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = AdminMuted)
            ReportStatusChip(row.status)
        }
        Text(row.type.ifBlank { row.typeKey }, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
        Text(listOf(row.period, row.subject).filter { it.isNotBlank() }.joinToString(" · "), fontSize = 14.sp, color = AdminInk)
        val facts = listOfNotNull(
            row.place,
            row.sentTo?.let { "To $it" },
            row.sentFor?.let { "For $it" },
            if (row.version > 1) "Version ${row.version}" else null,
        )
        if (facts.isNotEmpty()) MutedText(facts.joinToString(" · "))
    }
}

@Composable
private fun ReportStatusChip(status: String) {
    when (status.uppercase()) {
        "ACKNOWLEDGED" -> StatusChip("Acknowledged", ChipKind.OK)
        "RECEIVED" -> StatusChip("Opened", ChipKind.NEUTRAL)
        "SENT" -> StatusChip("Not opened", ChipKind.WAIT)
        else -> StatusChip(statusLabel(status), ChipKind.NEUTRAL)
    }
}

// ---------- one report ----------

private enum class ReportDialog { ACKNOWLEDGE, SIGN, CORRECT, EMAIL }

@Composable
private fun ReportDetailScreen(context: AdminContext, id: String, readOnly: Boolean, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val load = rememberAdminLoad(context, "reports.one.$id", ReportDetailDto.serializer()) { context.api.report(id) }
    // The report as the last action returned it, newer than the loaded copy.
    var updated by remember(id) { mutableStateOf<ReportDetailDto?>(null) }
    var busy by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<ReportDialog?>(null) }
    var done by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    // A downloaded file, ready to save: format to bytes.
    var file by remember(id) { mutableStateOf<Pair<String, ByteArray>?>(null) }

    val state = load.state
    val report = updated ?: state.value

    fun act(success: String, action: suspend () -> ReportDetailDto) {
        busy = true
        done = null
        error = null
        scope.launch {
            try {
                updated = action()
                done = success
                dialog = null
            } catch (e: Throwable) {
                error = adminFailureText(e, context)
            } finally {
                busy = false
            }
        }
    }

    fun download(format: String) {
        busy = true
        done = null
        error = null
        file = null
        scope.launch {
            try {
                file = format to context.api.reportFile(id, format)
            } catch (e: Throwable) {
                error = adminFailureText(e, context)
            } finally {
                busy = false
            }
        }
    }

    AdminList {
        item { BackButton(onBack) }
        if (report == null) {
            item { LoadingOrMessage(state) }
            if (state.notAllowed) item { MutedText("You cannot open this report.") }
            return@AdminList
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(report.code, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = AdminMuted)
                ScreenTitle(report.type.title.ifBlank { "Report" }, listOf(report.period, report.subject).filter { it.isNotBlank() }.joinToString(" · "))
                ReportStatusChip(report.status)
            }
        }
        if (state.fromCache && updated == null) item { SavedNote() }
        item {
            AdminCard {
                report.place?.let { LabelValue("Place", it) }
                report.valueChain?.let { LabelValue("Value chain", it) }
                report.sentTo?.let { LabelValue("Sent to", it) }
                LabelValue("Sent", dayOf(report.sentAt) + if (report.sentAutomatically) " (automatically)" else "")
                if (report.version > 1) LabelValue("Version", report.version.toString())
                report.receivedAt?.let { LabelValue("Opened", dayOf(it)) }
                report.acknowledgedAt?.let { at ->
                    LabelValue("Acknowledged", dayOf(at) + (report.acknowledgedBy?.let { " by $it" } ?: ""))
                }
                report.acknowledgedNote?.takeIf { it.isNotBlank() }?.let { LabelValue("Their note", it) }
                report.signedAt?.let { at -> LabelValue("Signed", dayOf(at) + (report.signedBy?.let { " by $it" } ?: "")) }
                if (report.closesOn.isNotBlank()) LabelValue("Can change until", dayOf(report.closesOn))
            }
        }
        val sender = report.sentBy.filterValues { !it.isNullOrBlank() }
        if (sender.isNotEmpty()) {
            item { SectionTitle("Sent for") }
            item { AdminCard { sender.forEach { (key, value) -> LabelValue(senderLabel(key), value.orEmpty()) } } }
        }

        // Actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                done?.let { Text(it, fontSize = 14.sp, color = Color(0xFF15803D)) }
                error?.let { Text(it, fontSize = 14.sp, color = Color(0xFFB91C1C)) }
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!readOnly && report.recipient && report.status.uppercase() != "ACKNOWLEDGED") {
                        SecondaryButton("Acknowledge", enabled = !busy) { dialog = ReportDialog.ACKNOWLEDGE }
                    }
                    if (!readOnly && report.canSign) {
                        SecondaryButton("Sign", enabled = !busy) { dialog = ReportDialog.SIGN }
                    }
                    if (!readOnly && report.canCorrect && report.content.figures.isNotEmpty()) {
                        SecondaryButton("Correct figures", enabled = !busy) { dialog = ReportDialog.CORRECT }
                    }
                    SecondaryButton("Email", enabled = !busy) { dialog = ReportDialog.EMAIL }
                    SecondaryButton("PDF", enabled = !busy) { download("pdf") }
                    SecondaryButton("Excel", enabled = !busy) { download("xlsx") }
                }
                file?.let { (format, bytes) ->
                    val pdf = format == "pdf"
                    SaveExcelFileButton(
                        label = if (pdf) "Save or share the PDF" else "Save or share the Excel file",
                        enabled = true,
                        fileName = "${report.code.ifBlank { "mworozi-report" }}.$format",
                        bytes = bytes,
                        onSaved = { done = "The file is ready." },
                        onError = { error = it },
                        mimeType = if (pdf) PDF_MIME_TYPE else EXCEL_MIME_TYPE,
                    )
                }
            }
        }

        // The content
        if (report.content.figures.isNotEmpty()) {
            item { SectionTitle("Summary") }
            item {
                AdminCard {
                    report.content.figures.forEachIndexed { index, figure ->
                        if (index > 0) HorizontalDivider(color = AdminLine)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(figure.label, fontSize = 14.sp, color = AdminInk, modifier = Modifier.weight(1f))
                            Text(
                                figure.value?.let { formatReportNumber(it) + (figure.unit?.let { u -> " $u" } ?: "") } ?: "—",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AdminInk,
                            )
                        }
                        figure.counted?.let { MutedText("Corrected; counted from the records: ${formatReportNumber(it)}") }
                        figure.note?.takeIf { it.isNotBlank() }?.let { MutedText(it) }
                    }
                }
            }
        }
        report.content.sections.forEach { section ->
            item { SectionTitle(section.title, section.note) }
            if (section.rows.isEmpty()) {
                item { MutedText("Nothing recorded.") }
            } else {
                items(section.rows) { row ->
                    AdminCard {
                        row.forEachIndexed { index, cell ->
                            val label = section.head.getOrNull(index).orEmpty()
                            val value = reportCell(cell)
                            if (index == 0) {
                                Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                            } else if (value.isNotBlank()) {
                                LabelValue(label, value)
                            }
                        }
                    }
                }
            }
        }
        if (report.content.notes.isNotEmpty()) {
            item { SectionTitle("Notes") }
            items(report.content.notes) { MutedText("• $it") }
        }
        if (report.versions.size > 1) {
            item { SectionTitle("Versions") }
            items(report.versions) { version ->
                AdminCard {
                    Text(
                        "Version ${version.version} · ${versionKind(version.kind)}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AdminInk,
                    )
                    MutedText(listOfNotNull(dayOf(version.at), version.by).joinToString(" · "))
                    version.reason?.takeIf { it.isNotBlank() }?.let { LabelValue("Reason", it) }
                    version.changes.forEach { change ->
                        MutedText("${change.label}: ${change.before?.let(::formatReportNumber) ?: "—"} → ${change.after?.let(::formatReportNumber) ?: "—"}")
                    }
                }
            }
        }
        if (report.events.isNotEmpty()) {
            item { SectionTitle("History") }
            item {
                AdminCard {
                    report.events.forEach { event ->
                        Text(
                            listOfNotNull(dayOf(event.at), eventKind(event.kind), event.by ?: "mworozi").joinToString(" · "),
                            fontSize = 13.sp,
                            color = AdminInk,
                        )
                        event.detail?.takeIf { it.isNotBlank() }?.let { MutedText(it) }
                    }
                }
            }
        }
        item { RefreshButton(state.loading) { updated = null; load.refresh() } }
    }

    when (dialog) {
        ReportDialog.ACKNOWLEDGE -> TextDialog(
            title = "Acknowledge this report",
            body = "The sender sees that you received it, with your note if you write one.",
            fieldLabel = "Note (optional)",
            confirm = "Acknowledge",
            required = false,
            busy = busy,
            onDismiss = { dialog = null },
        ) { note -> act("Acknowledged.") { context.api.acknowledgeReport(id, note) } }
        ReportDialog.SIGN -> AlertDialog(
            onDismissRequest = { if (!busy) dialog = null },
            title = { Text("Sign this report") },
            text = { Text("You sign this version of the report in your name.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = { act("Signed.") { context.api.signReport(id) } }) { Text("Sign") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { dialog = null }) { Text("Cancel") } },
        )
        ReportDialog.CORRECT -> if (report != null) {
            CorrectFiguresDialog(report, busy, onDismiss = { dialog = null }) { figures, reason ->
                act("Corrected. The recipient sees the new version.") { context.api.correctReport(id, figures, reason) }
            }
        }
        ReportDialog.EMAIL -> EmailReportDialog(busy, onDismiss = { dialog = null }) { to, message, format ->
            act("Sent by email.") { context.api.emailReport(id, to, message, format) }
        }
        null -> Unit
    }
}

@Composable
private fun TextDialog(
    title: String,
    body: String,
    fieldLabel: String,
    confirm: String,
    required: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(body, fontSize = 14.sp)
                OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text(fieldLabel) }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && (!required || text.isNotBlank()), onClick = { onConfirm(text) }) { Text(if (busy) "Sending…" else confirm) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun CorrectFiguresDialog(
    report: ReportDetailDto,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Map<String, Double>, String) -> Unit,
) {
    val values = remember(report.id) {
        mutableStateMapOf<String, String>().apply {
            report.content.figures.forEach { put(it.key, it.value?.let(::formatReportNumber).orEmpty()) }
        }
    }
    var reason by remember { mutableStateOf("") }
    val changed = report.content.figures.mapNotNull { figure ->
        val typed = values[figure.key]?.trim()?.replace(',', '.')?.toDoubleOrNull() ?: return@mapNotNull null
        if (figure.value == typed) null else figure.key to typed
    }.toMap()
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Correct figures") },
        text = {
            androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Text("Change the figures that are wrong and say why. The recipient sees both values.", fontSize = 14.sp) }
                items(report.content.figures) { figure ->
                    OutlinedTextField(
                        value = values[figure.key].orEmpty(),
                        onValueChange = { values[figure.key] = it },
                        label = { Text(figure.label + (figure.unit?.let { " ($it)" } ?: "")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason") }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && changed.isNotEmpty() && reason.isNotBlank(), onClick = { onConfirm(changed, reason) }) {
                Text(if (busy) "Saving…" else "Save correction")
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun EmailReportDialog(busy: Boolean, onDismiss: () -> Unit, onConfirm: (List<String>, String, String) -> Unit) {
    var to by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var format by remember { mutableStateOf("pdf") }
    val addresses = to.split(',', ';', ' ', '\n').map { it.trim() }.filter { it.isNotEmpty() }
    val valid = addresses.isNotEmpty() && addresses.size <= 10 && addresses.all { "@" in it && "." in it.substringAfter("@") }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Email this report") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = to,
                    onValueChange = { to = it },
                    label = { Text("Email addresses, separated by commas") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(value = message, onValueChange = { message = it }, label = { Text("Message (optional)") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReportChip("PDF", format == "pdf") { format = "pdf" }
                    ReportChip("Excel", format == "xlsx") { format = "xlsx" }
                }
                if (to.isNotBlank() && !valid) Text("Write 1 to 10 valid email addresses.", fontSize = 13.sp, color = Color(0xFFB91C1C))
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && valid, onClick = { onConfirm(addresses, message, format) }) { Text(if (busy) "Sending…" else "Send") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---------- small pieces ----------

/** What went wrong with an action, in words; a 401 ends the session. Rethrows anything that is not a server or connection problem. */
internal suspend fun adminFailureText(e: Throwable, context: AdminContext): String = when (e) {
    is ResponseException -> when (e.response.status.value) {
        401 -> {
            context.onSessionEnded()
            "Your session ended. Sign in again."
        }
        403 -> "Your role cannot do this."
        else -> runCatching {
            MworoziJson.parseToJsonElement(e.response.bodyAsText()).jsonObject["message"]?.jsonPrimitive?.contentOrNull
        }.getOrNull() ?: "The server refused this. Try again later."
    }
    is IOException -> "No connection. Connect to the internet and try again."
    is SerializationException -> "The server sent an answer the app does not understand."
    else -> throw e
}

/** 1200 → "1200", 12.5 → "12.5", 1.234 → "1.23". */
internal fun formatReportNumber(value: Double): String {
    if (value.isNaN() || value.isInfinite()) return ""
    val rounded = kotlin.math.round(value * 100) / 100
    val whole = rounded.toLong()
    return if (rounded == whole.toDouble()) whole.toString() else rounded.toString()
}

private fun reportCell(cell: kotlinx.serialization.json.JsonElement): String = when {
    cell is JsonPrimitive && !cell.isString -> cell.doubleOrNull?.let(::formatReportNumber) ?: cell.content
    else -> jsonText(cell)
}

private fun senderLabel(key: String): String = when (key) {
    "name" -> "Name"
    "role" -> "Role"
    "phone" -> "Phone"
    "email" -> "Email"
    "association" -> "Association"
    "farm" -> "Farm"
    "farmCode" -> "Farm code"
    "place" -> "Place"
    else -> key.replaceFirstChar { it.uppercase() }
}

private fun versionKind(kind: String): String = when (kind.uppercase()) {
    "GENERATED" -> "First version"
    "REVISED" -> "Revised (records added late)"
    "CORRECTED" -> "Corrected by the sender"
    else -> statusLabel(kind)
}

private fun eventKind(kind: String): String = when (kind.uppercase()) {
    "GENERATED" -> "Made"
    "SENT" -> "Sent"
    "REVISED" -> "Revised"
    "CORRECTED" -> "Corrected"
    "VIEWED" -> "Opened"
    "ACKNOWLEDGED" -> "Acknowledged"
    "SIGNED" -> "Signed"
    "DOWNLOADED" -> "Downloaded"
    "SHARED" -> "Shared"
    else -> statusLabel(kind)
}
