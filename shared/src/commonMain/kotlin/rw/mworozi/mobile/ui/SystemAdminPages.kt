package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ktor.client.plugins.ResponseException
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.net.AuthMeDto
import rw.mworozi.mobile.net.MworoziJson

// The system administrator's platform pages, as the web's SYSTEM_ADMIN menu has them: Administrators, national
// organisations, Value chains & actors and Veterinarians. SharedAdmin.kt lists them on the More tab
// (systemMorePages) and opens them (SystemPage).

internal const val SYSTEM_PAGE_ADMINISTRATORS = "administrators"
internal const val SYSTEM_PAGE_ORGANISATIONS = "organisations"
internal const val SYSTEM_PAGE_VALUE_CHAINS = "value-chains"
internal const val SYSTEM_PAGE_VETS = "vets"

internal val SystemDanger = Color(0xFFB91C1C)
internal val SystemSuccess = Color(0xFF15803D)

/** The system administrator's pages for the More tab. Empty for any other administrator. */
internal fun systemMorePages(me: AuthMeDto): List<AdminPageLink> {
    if (me.adminRole != "SYSTEM_ADMIN") return emptyList()
    return listOf(
        AdminPageLink(
            SYSTEM_PAGE_ADMINISTRATORS,
            "Administrators",
            "Every administrator and their roles: add or remove an association or national role, transfer, suspend or delete.",
        ),
        AdminPageLink(
            SYSTEM_PAGE_ORGANISATIONS,
            "National organisations",
            "Government bodies such as RAB and MINAGRI: add, edit, turn off or delete.",
        ),
        AdminPageLink(
            SYSTEM_PAGE_VALUE_CHAINS,
            "Value chains & actors",
            "The value chains people register in and the roles in each.",
        ),
        AdminPageLink(
            SYSTEM_PAGE_VETS,
            "Veterinarians",
            "Add and edit veterinarians, send activation links, set licences and professional categories.",
        ),
    )
}

/**
 * Every one of a system administrator's actions (the same destinations as the More tab's own list plus the
 * platform-wide ones it adds inline), for a "Pages" shortcut shown right on the Dashboard tab — the prototype and the
 * web keep these in a sidebar that is always on screen beside the dashboard; a phone has no room for that sidebar, so
 * the dashboard links to them instead.
 */
internal fun systemQuickActions(me: AuthMeDto): List<AdminPageLink> {
    if (me.adminRole != "SYSTEM_ADMIN") return emptyList()
    return systemMorePages(me) + listOf(
        AdminPageLink("invitations", "Invitations", "Invite an administrator, resend or revoke an invitation."),
        AdminPageLink("cooperatives", "Associations & cooperatives", "Add, edit, turn off or remove associations, unions and cooperatives."),
        AdminPageLink("reports", "Reports", "Reports made from the records each period: read, acknowledge, sign and share them."),
        AdminPageLink("report-runs", "Report runs", "Check the automatic report runs and generate reports for a period."),
    )
}

/** Opens one of the pages of [systemMorePages] by its id. */
@Composable
internal fun SystemPage(context: AdminContext, me: AuthMeDto, page: String, onBack: () -> Unit) {
    when (page) {
        SYSTEM_PAGE_ADMINISTRATORS -> SystemAdministratorsPage(context, me, onBack)
        SYSTEM_PAGE_ORGANISATIONS -> SystemOrganisationsPage(context, me, onBack)
        SYSTEM_PAGE_VALUE_CHAINS -> SystemCategoriesPage(context, me, onBack)
        SYSTEM_PAGE_VETS -> SystemVetsPage(context, me, onBack)
        else -> AdminList {
            item { BackButton(onBack) }
            item { MutedText("This page is not in the app yet.") }
        }
    }
}

// ---------- writing to the server ----------

/** The server's reasons ("message": "…" or ["field: …", …]), without the field names, else [fallback]. */
internal suspend fun systemReason(e: ResponseException, fallback: String): String {
    val body = runCatching { e.response.bodyAsText() }.getOrNull() ?: return fallback
    return systemReasonsIn(body).joinToString(" ").ifBlank { fallback }
}

/** The messages of an error body from the server, each without its "field: " prefix. */
internal fun systemReasonsIn(body: String): List<String> {
    val json = runCatching { MworoziJson.parseToJsonElement(body) }.getOrNull() as? JsonObject ?: return emptyList()
    val messages = when (val message = json["message"]) {
        is JsonArray -> message.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        is JsonPrimitive -> listOfNotNull(message.contentOrNull)
        else -> emptyList()
    }
    return messages.map { it.replace(Regex("^[A-Za-z]+(\\[\\d+])?(\\.[A-Za-z]+)*: "), "") }.filter { it.isNotBlank() }
}

/**
 * Runs one change on the server at a time: [busy] while it runs, then [done] (what changed) or [error] (why not).
 * Changes need a connection; a 401 ends the session.
 */
internal class SystemWriter(private val context: AdminContext, private val scope: CoroutineScope) {
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
    var done by mutableStateOf<String?>(null)

    fun clear() {
        error = null
        done = null
    }

    /** Runs [action]; what it returns is shown as done. [onDone] runs after a success (to close a form). */
    fun run(failure: String, onDone: () -> Unit = {}, action: suspend () -> String?) {
        if (busy) return
        busy = true
        error = null
        done = null
        scope.launch {
            try {
                done = action()
                onDone()
            } catch (e: ResponseException) {
                when (e.response.status.value) {
                    401 -> context.onSessionEnded()
                    403 -> error = "Your role may not do this."
                    else -> error = systemReason(e, failure)
                }
            } catch (e: IOException) {
                error = "No connection. Connect to the internet and try again."
            } catch (e: SerializationException) {
                error = "The server sent an answer the app does not understand. Refresh to see the change."
            } finally {
                busy = false
            }
        }
    }
}

@Composable
internal fun rememberSystemWriter(context: AdminContext): SystemWriter {
    val scope = rememberCoroutineScope()
    return remember(context) { SystemWriter(context, scope) }
}

/** What the last change did, or why it did not work. */
@Composable
internal fun SystemWriterNote(writer: SystemWriter) {
    writer.error?.let { Text(it, fontSize = 14.sp, color = SystemDanger) }
    writer.done?.let { Text(it, fontSize = 14.sp, color = SystemSuccess) }
}

/** A list's state when there is nothing to show yet: loading, not allowed, or why not. */
@Composable
internal fun <T> SystemLoadNote(state: LoadState<T>) {
    when {
        state.notAllowed -> MutedText("Your role cannot see this.")
        state.value == null -> LoadingOrMessage(state)
        state.fromCache -> SavedNote()
        state.message != null -> MutedText(state.message)
    }
}

// ---------- small pieces ----------

/** Back and Refresh above a page's title. */
@Composable
internal fun SystemTopBar(onBack: () -> Unit, loading: Boolean, onRefresh: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        BackButton(onBack)
        TextButton(onClick = onRefresh, enabled = !loading) {
            Text(if (loading) "Loading…" else "Refresh", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AdminBlue)
        }
    }
}

/** A filled button for a page's main action. */
@Composable
internal fun SystemPrimaryButton(text: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    androidx.compose.material3.Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(containerColor = AdminBlue, contentColor = Color.White),
    ) { Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
}

/** An outlined red button for deleting or suspending. */
@Composable
internal fun SystemDangerButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (enabled) SystemDanger else AdminLine),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = SystemDanger, disabledContentColor = AdminMuted),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 6.dp),
    ) { Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
}

/** Buttons that wrap onto more lines when they do not fit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SystemButtonRow(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
}

/** One choice of a few, as chips. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SystemChoiceChips(
    options: List<Pair<String, String>>,
    selected: String?,
    enabled: Boolean = true,
    onSelect: (String) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(
                selected = selected == value,
                onClick = { onSelect(value) },
                enabled = enabled,
                label = { Text(label, fontSize = 13.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = AdminBlue.copy(alpha = 0.12f),
                    selectedLabelColor = AdminBlue,
                ),
            )
        }
    }
}

/** A text field with its label. */
@Composable
internal fun SystemField(
    label: String,
    value: String,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    keyboard: KeyboardType = KeyboardType.Text,
    hint: String? = null,
    error: String? = null,
    onChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(label) },
            enabled = enabled,
            singleLine = singleLine,
            isError = error != null,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            modifier = Modifier.fillMaxWidth(),
        )
        when {
            error != null -> Text(error, fontSize = 12.sp, color = SystemDanger)
            hint != null -> Text(hint, fontSize = 12.sp, color = AdminMuted)
        }
    }
}

/** A checkbox with its label. */
@Composable
internal fun SystemCheckRow(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange, enabled = enabled)
        Text(label, fontSize = 14.sp, color = AdminInk)
    }
}

/** Asks before a change that cannot be undone, or that locks someone out. */
@Composable
internal fun SystemConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    busy: Boolean,
    destructive: Boolean = true,
    error: String? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = AdminInk) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text, fontSize = 14.sp, color = AdminInk)
                error?.let { Text(it, fontSize = 14.sp, color = SystemDanger) }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !busy) {
                Text(if (busy) "Working…" else confirm, color = if (destructive) SystemDanger else AdminBlue, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel", color = AdminInk) } },
    )
}

/** A change waiting for the administrator to confirm it: what the dialog says, and the change itself. */
internal class SystemConfirmRequest(
    val title: String,
    val text: String,
    val confirm: String,
    val failure: String,
    val destructive: Boolean = true,
    val afterDone: () -> Unit = {},
    val action: suspend () -> String?,
)

/** Shows [request] as a confirmation; confirming runs it with [writer]; [onClose] when done or cancelled. */
@Composable
internal fun SystemConfirmHost(request: SystemConfirmRequest?, writer: SystemWriter, onClose: () -> Unit) {
    if (request == null) return
    SystemConfirmDialog(
        title = request.title,
        text = request.text,
        confirm = request.confirm,
        busy = writer.busy,
        destructive = request.destructive,
        error = writer.error,
        onConfirm = {
            writer.run(request.failure, onDone = { onClose(); request.afterDone() }, action = request.action)
        },
        onDismiss = { writer.error = null; onClose() },
    )
}

/** A form in a dialog: scrolls when it is taller than the screen; [error] shows above the fields. */
@Composable
internal fun SystemFormDialog(
    title: String,
    intro: String?,
    submit: String,
    busy: Boolean,
    error: String?,
    submitEnabled: Boolean = true,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = AdminInk) },
        text = {
            Column(
                Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                intro?.let { MutedText(it) }
                error?.let { Text(it, fontSize = 14.sp, color = SystemDanger) }
                content()
            }
        },
        confirmButton = {
            TextButton(onClick = onSubmit, enabled = !busy && submitEnabled) {
                Text(if (busy) "Saving…" else submit, color = AdminBlue, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel", color = AdminInk) } },
    )
}

/** A search box over a list. */
@Composable
internal fun SystemSearchField(value: String, placeholder: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(placeholder, fontSize = 14.sp, color = AdminMuted) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** "1 registration", "3 registrations". */
internal fun systemCount(n: Int, one: String, many: String): String = "$n ${if (n == 1) one else many}"
