package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.net.AdminAreaDto
import rw.mworozi.mobile.net.AssociationOperationsDto
import rw.mworozi.mobile.net.AuthMeDto
import rw.mworozi.mobile.net.MemberActivationDto
import rw.mworozi.mobile.net.OperationalChangeDto
import rw.mworozi.mobile.net.OperationsRowDto
import rw.mworozi.mobile.net.ProviderSectorDto
import rw.mworozi.mobile.net.ProviderSectorsDto
import rw.mworozi.mobile.net.associationOperations
import rw.mworozi.mobile.net.newMemberActivationLink
import rw.mworozi.mobile.net.providerSectors
import rw.mworozi.mobile.net.setProviderSectors

// The web's value-chain list for an association (operations/[kind], sector-members.tsx): one kind of member with the
// page's columns, a search, the page's filters and each row's actions: view details, suspend or reactivate, send the
// activation link again, set the sectors a vet provider serves, and delete from the association's lists.

private const val NOT_RECORDED = "Not recorded"

private fun rowName(r: OperationsRowDto, page: AssociationOperationsDto): String =
    jsonText(r.values["name"]).ifBlank { page.columns.firstOrNull()?.let { jsonText(r.values[it.key]) }.orEmpty() }
        .ifBlank { r.reference.orEmpty() }

private sealed class OpsDialog {
    data class Suspend(val row: OperationsRowDto, val name: String) : OpsDialog()
    data class Delete(val row: OperationsRowDto, val name: String) : OpsDialog()
}

/**
 * One value-chain list (e.g. broilers, breeding farms, slaughterhouses, vets), to use in place of the read-only
 * SectorListScreen for an association administrator. [onOpenMember] opens a row's registration by its reference.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AssociationOperationsPage(
    context: AdminContext,
    me: AuthMeDto,
    kind: String,
    title: String,
    onBack: () -> Unit,
    onOpenMember: (String) -> Unit,
) {
    val load = rememberAdminLoad(context, "assoc.ops.${me.activeRoleId ?: "own"}.$kind", AssociationOperationsDto.serializer()) {
        context.api.associationOperations(kind)
    }
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var link by remember { mutableStateOf<MemberActivationDto?>(null) }
    var dialog by remember { mutableStateOf<OpsDialog?>(null) }
    var dialogError by remember { mutableStateOf<String?>(null) }
    var sectorsOf by remember { mutableStateOf<String?>(null) }
    val mayMembers = associationMayChange(me, AssociationArea.MEMBERS)
    val mayActivate = associationMayChange(me, AssociationArea.ACTIVATION)
    val mayProviders = associationMayChange(me, AssociationArea.PROVIDERS)

    fun act(success: String?, block: suspend () -> Unit) {
        busy = true
        note = null
        dialogError = null
        scope.launch {
            val error = associationWrite(context.onSessionEnded, block)
            busy = false
            if (error == null) {
                dialog = null
                success?.let { note = it to false }
                load.refresh()
            } else if (dialog != null) {
                dialogError = error
            } else {
                note = error to true
            }
        }
    }

    val site = sectorsOf
    if (site != null) {
        ProviderSectorsScreen(context, site, onBack = { sectorsOf = null }) { saved ->
            sectorsOf = null
            note = saved to false
            load.refresh()
        }
        return
    }

    val s = load.state
    val page = s.value
    AdminList {
        item { BackButton(onBack) }
        item { ScreenTitle(page?.title?.takeIf { it.isNotBlank() } ?: title, page?.sub?.takeIf { it.isNotBlank() }) }
        note?.let { (text, error) -> item { ActionNote(text, error) } }
        link?.let { item { ActivationLinkBox(it) } }
        if (s.fromCache) item { SavedNote() }
        if (s.notAllowed) item { MutedText("Your role cannot see this list.") }
        if (page == null) {
            item { LoadingOrMessage(s) }
        } else {
            item { AssocField(search, "Name, ID or district") { search = it } }
            page.filters.forEach { f ->
                val values = page.rows.map { jsonText(it.values[f.key]).ifBlank { NOT_RECORDED } }.distinct().sorted()
                if (values.size > 1) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(f.label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = AdminInk)
                            AssocChoices(listOf("" to "All") + values.map { it to it }, chosen[f.key].orEmpty()) { v ->
                                chosen = if (v.isEmpty()) chosen - f.key else chosen + (f.key to v)
                            }
                        }
                    }
                }
            }
            val q = search.trim().lowercase()
            val shown = page.rows.filter { r ->
                (q.isEmpty() || r.values.values.joinToString(" ") { jsonText(it) }.lowercase().contains(q) || r.reference.orEmpty().lowercase().contains(q)) &&
                    chosen.all { (key, value) -> jsonText(r.values[key]).ifBlank { NOT_RECORDED } == value }
            }
            item { MutedText("${shown.size} of ${page.rows.size}") }
            if (shown.isEmpty()) item { MutedText(if (page.rows.isEmpty()) "Nothing here yet." else "Nothing matches.") }
            items(shown) { r ->
                val name = rowName(r, page)
                AdminCard {
                    Text(name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                    page.columns.firstOrNull { it.key == "name" }?.sub?.let { sub ->
                        jsonText(r.values[sub]).takeIf { it.isNotBlank() }?.let { MutedText(it) }
                    }
                    page.columns.filter { it.key != "name" && it.key != "operational" }.forEach { c ->
                        val value = jsonText(r.values[c.key])
                        val sub = c.sub?.let { jsonText(r.values[it]) }.orEmpty()
                        LabelValue(c.title, value.ifBlank { NOT_RECORDED } + if (sub.isNotBlank()) " · $sub" else "")
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val operational = jsonText(r.values["operational"])
                        when {
                            r.suspended -> StatusChip("Suspended", ChipKind.WAIT)
                            r.pendingActivation -> StatusChip("Not yet activated", ChipKind.NEUTRAL)
                            operational.isNotBlank() -> StatusChip(operational, if (operational == "Active") ChipKind.OK else ChipKind.NEUTRAL)
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        val reference = r.reference
                        if (reference != null) {
                            TextButton(onClick = { onOpenMember(reference) }) { Text("View details", color = AdminBlue) }
                        }
                        if (mayMembers && reference != null) {
                            if (r.suspended) {
                                TextButton(onClick = {
                                    act("$name is active again.") {
                                        context.api.changeMemberOperational(reference, OperationalChangeDto(status = "ACTIVE"))
                                    }
                                }, enabled = !busy) { Text("Reactivate", color = AdminBlue) }
                            } else {
                                TextButton(onClick = { dialogError = null; dialog = OpsDialog.Suspend(r, name) }, enabled = !busy) {
                                    Text("Suspend", color = AdminBlue)
                                }
                            }
                        }
                        val userId = r.userId
                        if (mayActivate && r.pendingActivation && userId != null) {
                            TextButton(onClick = {
                                act(null) {
                                    val sent = context.api.newMemberActivationLink(userId)
                                    if (!sent.email.isNullOrBlank()) {
                                        link = null
                                        note = "Activation link sent to ${sent.email}." to false
                                    } else {
                                        link = sent
                                    }
                                }
                            }, enabled = !busy) { Text("Send activation link again", color = AdminBlue) }
                        }
                        val siteId = r.siteId
                        if (mayProviders && kind == "vets" && siteId != null) {
                            TextButton(onClick = { sectorsOf = siteId }, enabled = !busy) { Text("Set sectors served", color = AdminBlue) }
                        }
                        if (mayMembers && reference != null) {
                            TextButton(onClick = { dialogError = null; dialog = OpsDialog.Delete(r, name) }, enabled = !busy) {
                                Text("Delete", color = AssocRed)
                            }
                        }
                    }
                }
            }
            page.foot?.takeIf { it.isNotBlank() }?.let { item { MutedText(it) } }
        }
        item { RefreshButton(s.loading) { load.refresh() } }
    }

    when (val current = dialog) {
        is OpsDialog.Suspend -> AssocReasonDialog(
            title = "Suspend ${current.name}?",
            text = "They can still sign in and see their records, but cannot add new ones or get messages until you reactivate them. " +
                "They are told in the app and by email.",
            label = "Reason, e.g. Membership fees for 2026 not paid.",
            confirm = "Suspend",
            busy = busy,
            error = dialogError,
            onConfirm = { reason ->
                val reference = current.row.reference ?: return@AssocReasonDialog
                act("${current.name} is suspended and has been told why.") {
                    context.api.changeMemberOperational(reference, OperationalChangeDto(status = "SUSPENDED", reason = reason))
                }
            },
            onDismiss = { dialog = null },
        )
        is OpsDialog.Delete -> AssocConfirmDialog(
            title = "Delete ${current.name} from ${me.association?.name ?: "the association"}?",
            text = "They are no longer listed on the association's pages, dashboard or messages. Their registration and records are kept.",
            confirm = "Delete",
            busy = busy,
            error = dialogError,
            onConfirm = {
                val reference = current.row.reference ?: return@AssocConfirmDialog
                act("${current.name} was deleted from the association's lists.") {
                    context.api.changeMemberOperational(reference, OperationalChangeDto(status = "REMOVED"))
                }
            },
            onDismiss = { dialog = null },
        )
        null -> Unit
    }
}

/**
 * The sectors a veterinary provider serves: service requests from farms in them reach the provider. Sectors are picked
 * district by district; with none, the provider serves the sector of their registered site.
 */
@Composable
private fun ProviderSectorsScreen(context: AdminContext, siteId: String, onBack: () -> Unit, onSaved: (String) -> Unit) {
    val load = rememberAdminLoad(context, "assoc.provider.sectors.$siteId", ProviderSectorsDto.serializer()) {
        context.api.providerSectors(siteId)
    }
    val scope = rememberCoroutineScope()
    var chosen by remember { mutableStateOf<List<ProviderSectorDto>?>(null) }
    var province by remember { mutableStateOf<AdminAreaDto?>(null) }
    var district by remember { mutableStateOf<AdminAreaDto?>(null) }
    var options by remember { mutableStateOf<List<AdminAreaDto>>(emptyList()) }
    var loadingAreas by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(province?.id, district?.id) {
        loadingAreas = true
        options = try {
            val parent = district ?: province
            if (parent == null) context.api.provinces() else context.api.children(parent.id)
        } catch (e: ResponseException) {
            if (e.response.status.value == 401) context.onSessionEnded()
            error = "The areas could not be loaded."
            emptyList()
        } catch (e: IOException) {
            error = "Connect to the internet to choose sectors."
            emptyList()
        }
        loadingAreas = false
    }

    val current = load.state.value
    val list = chosen ?: current?.takeIf { !it.isDefault }?.sectors.orEmpty()
    fun toggle(sector: ProviderSectorDto, on: Boolean) {
        chosen = if (on) list.filter { it.id != sector.id } + sector else list.filter { it.id != sector.id }
    }

    AdminList {
        item { BackButton(onBack) }
        item {
            ScreenTitle(
                "Sectors served" + (current?.name?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                "Service requests from the farms of these sectors reach this provider; the first to accept takes a request. " +
                    "With no sector chosen, they serve the sector where they are registered.",
            )
        }
        if (current == null) item { LoadingOrMessage(load.state) }
        if (current != null && current.isDefault && chosen == null) {
            item { MutedText("Now serving their registered sector: ${current.sectors.joinToString(", ") { "${it.name} (${it.district.orEmpty()})" }}.") }
        }
        item {
            AdminCard {
                if (list.isEmpty()) MutedText("No sectors chosen.")
                list.forEach { sector ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${sector.name} · ${sector.district.orEmpty()}", fontSize = 14.sp, color = AdminInk, modifier = Modifier.weight(1f))
                        TextButton(onClick = { toggle(sector, false) }, enabled = !busy) { Text("Remove", color = AssocRed) }
                    }
                }
            }
        }
        item {
            AdminCard {
                val path = listOfNotNull(province?.name, district?.name)
                if (path.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(path.joinToString(" / "), fontSize = 13.sp, color = AdminMuted, modifier = Modifier.weight(1f))
                        TextButton(onClick = { if (district != null) district = null else province = null }, enabled = !busy) { Text("Back up") }
                    }
                }
                when {
                    loadingAreas -> Spinner()
                    province == null -> {
                        MutedText("Choose a province.")
                        options.forEach { p -> TextButton(onClick = { province = p }) { Text("${p.name} ›", color = AdminInk) } }
                    }
                    district == null -> {
                        MutedText("Choose a district.")
                        options.forEach { d -> TextButton(onClick = { district = d }) { Text("${d.name} ›", color = AdminInk) } }
                    }
                    else -> {
                        val districtName = district?.name.orEmpty()
                        options.forEach { a ->
                            val sector = ProviderSectorDto(a.id, a.name, districtName)
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = list.any { it.id == a.id }, onCheckedChange = { toggle(sector, it) }, enabled = !busy)
                                Text(a.name, fontSize = 14.sp, color = AdminInk)
                            }
                        }
                    }
                }
            }
        }
        error?.let { item { ActionNote(it, error = true) } }
        item {
            AssocButton(if (busy) "Saving…" else "Save sectors", enabled = !busy && current != null) {
                busy = true
                error = null
                scope.launch {
                    val failed = associationWrite(context.onSessionEnded) { context.api.setProviderSectors(siteId, list.map { it.id }) }
                    busy = false
                    if (failed == null) onSaved(if (list.isEmpty()) "Back to the registered sector." else "Sectors saved.") else error = failed
                }
            }
        }
    }
}
