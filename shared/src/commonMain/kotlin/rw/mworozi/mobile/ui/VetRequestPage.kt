package rw.mworozi.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ktor.client.plugins.ResponseException
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import rw.mworozi.mobile.data.KeyValueStore
import rw.mworozi.mobile.data.cachedList
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.i18n.t
import rw.mworozi.mobile.net.FarmDto
import rw.mworozi.mobile.net.FarmVetDto
import rw.mworozi.mobile.net.FarmerVetRequestDto
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.NewVetRequestDto
import rw.mworozi.mobile.net.VetReasonDto
import rw.mworozi.mobile.net.cancelVetRequest
import rw.mworozi.mobile.net.chooseVetAgain
import rw.mworozi.mobile.net.farmVetRequests
import rw.mworozi.mobile.net.farmVets
import rw.mworozi.mobile.net.rateVetVisit
import rw.mworozi.mobile.net.requestVet
import rw.mworozi.mobile.net.vetReasons

// The farmer's own "ask for a vet" flow (pig, poultry and bee farmers), for one farm: request, track, choose a
// vet/slot when one is offered, cancel, and rate once the visit is done. Matches the web's farmer vet-visits pages
// (features/farmer/components/vets). The association's side of vet requests is AssociationVetRequestsPage.kt; this
// file never touches it.

private enum class VetPageMode { LIST, NEW, CHOOSE, CANCEL, RATE }

/** A request waiting to be sent: kept on the phone until it reaches the server. */
@Serializable
private data class PendingVetRequest(val body: NewVetRequestDto, val label: String)

private val VetOpen = setOf("NEW", "ASSIGNED", "IN_PROGRESS")
private val URGENCY_OPTIONS = listOf("TODAY" to "Today · urgent", "THREE_DAYS" to "Within 3 days", "THIS_WEEK" to "This week")

private fun isOpenRequest(r: FarmerVetRequestDto) = r.status in VetOpen
private fun needsChoice(r: FarmerVetRequestDto) = r.status == "NEW" && r.waitingFor == "YOU"

private fun statusWord(status: String): String = when (status) {
    "NEW" -> t("Waiting for an answer")
    "ASSIGNED" -> t("Vet coming")
    "IN_PROGRESS" -> t("Vet on the farm")
    "COMPLETED" -> t("Done")
    "CANCELLED" -> t("Cancelled")
    else -> status
}

private fun statusTone(r: FarmerVetRequestDto): DashTone = when {
    r.status == "COMPLETED" -> DashTone.OK
    r.status == "CANCELLED" -> DashTone.PLAIN
    r.status == "ASSIGNED" || r.status == "IN_PROGRESS" -> DashTone.OK
    needsChoice(r) -> DashTone.WARN
    else -> DashTone.PLAIN
}

private fun statusLabel(r: FarmerVetRequestDto): String = when {
    r.status == "COMPLETED" -> t("Done")
    r.status == "CANCELLED" -> t("Cancelled")
    r.status == "IN_PROGRESS" -> t("Vet on the farm")
    r.status == "ASSIGNED" -> t("Vet coming")
    needsChoice(r) -> t("Choose a vet")
    else -> t("Waiting for an answer")
}

/** Who is coming and when, in a short line: the vet who took it, the chosen vet still to answer, the association, or the farmer to choose. */
private fun whoComesText(r: FarmerVetRequestDto): String {
    if (r.status == "CANCELLED") {
        return when (r.cancelledBy) {
            "FARMER" -> t("You cancelled it") + (r.cancelReason?.let { ": $it" } ?: "")
            "VET" -> "${r.chosenVetName ?: t("The vet")} ${t("could not come")}" + (r.cancelReason?.let { ": $it" } ?: "")
            "MWOROZI" -> r.cancelReason ?: t("Not confirmed in time")
            else -> r.cancelReason ?: t("Cancelled")
        }
    }
    r.vetName?.let { name ->
        return when (r.status) {
            "COMPLETED" -> "${t("By")} $name"
            "IN_PROGRESS" -> "$name ${t("is on the farm")}" + (r.vetPhone?.let { " ($it)" } ?: "")
            else -> {
                val when_ = r.plannedOn?.let { "$name ${t("comes on")} $it" + (r.plannedAt?.let { a -> " ${a.take(5)}" } ?: "") }
                    ?: "$name ${t("will call you to plan the visit")}"
                when_ + (r.vetPhone?.let { " ($it)" } ?: "")
            }
        }
    }
    if (r.slotStart != null && r.chosenVetName != null) return "${t("Booked")} ${r.slotStart}, ${t("waiting for")} ${r.chosenVetName} ${t("to confirm")}"
    if (r.waitingForChosen && r.chosenVetName != null) return "${t("Waiting for")} ${r.chosenVetName} ${t("to answer")}"
    if (r.waitingFor == "ASSOCIATION") return t("Your association is finding vets for you")
    if (r.waitingFor == "YOU") {
        r.declinedBy?.let { who ->
            val reason = r.declineReason?.let { ": $it" } ?: ""
            val next = if (r.proposals > 0) t("Choose another of the vets your association assigned.") else t("Choose another vet, or ask your association.")
            return "$who ${t("cannot come")}$reason. $next"
        }
        if (r.proposals > 0) return if (r.proposals == 1) t("Your association assigned a vet: choose them") else "${t("Your association assigned")} ${r.proposals} ${t("vets: choose one")}"
        return t("Choose a vet near your farm, or ask your association")
    }
    r.declineReason?.let { return "${t("Sent to every vet of your area: the vet you chose could not come")} ($it)" }
    return statusWord(r.status)
}

private fun categoryLabel(category: String): String = when (category) {
    "DOCTOR" -> t("Doctor")
    "TECHNICIAN" -> t("Technician")
    "LIVESTOCK_SPECIALIST" -> t("Livestock specialist")
    else -> category
}

private fun reasonLabel(reasons: List<VetReasonDto>, value: String): String =
    reasons.find { it.value == value }?.label ?: value.replace('_', ' ').lowercase()

/** "2026-11-28T08:00". */
private fun slotKey(date: String, start: String) = "${date}T${start.take(5)}"

/** "2026-11-28, 08:00". */
private fun slotText(slotStart: String) = "${slotStart.take(10)}, ${slotStart.takeLast(5)}"

private suspend fun serverMessage(e: ResponseException): String? =
    runCatching { e.response.bodyAsText() }.getOrNull()
        ?.let { Regex("\"message\"\\s*:\\s*\\[?\"([^\"]+)\"").find(it)?.groupValues?.get(1) }

/**
 * A farmer's own vet-visit requests for one farm: past and current requests, a form to ask for a vet, choosing an
 * offered vet/slot, cancelling, and rating a finished visit. Offline, a new request is kept on the phone and sent
 * once there is signal, like [PigAppScreen]'s records. Shared by Android and iOS.
 */
@Composable
fun VetRequestPage(
    api: MworoziHttpApi,
    store: KeyValueStore,
    json: Json,
    farm: FarmDto,
    onSessionEnded: () -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val pendingKey = "vet.pending.${farm.id}"
    val pendingSerializer = ListSerializer(PendingVetRequest.serializer())
    fun readPending(): List<PendingVetRequest> =
        store.getString(pendingKey)?.let { runCatching { json.decodeFromString(pendingSerializer, it) }.getOrNull() }.orEmpty()
    fun savePending(list: List<PendingVetRequest>) {
        if (list.isEmpty()) store.remove(pendingKey) else store.putString(pendingKey, json.encodeToString(pendingSerializer, list))
    }

    var mode by remember(farm.id) { mutableStateOf(VetPageMode.LIST) }
    var activeId by remember(farm.id) { mutableStateOf<String?>(null) }
    var requests by remember(farm.id) { mutableStateOf<List<FarmerVetRequestDto>?>(null) }
    var fromCache by remember(farm.id) { mutableStateOf(false) }
    var message by remember(farm.id) { mutableStateOf<String?>(null) }
    var loading by remember(farm.id) { mutableStateOf(true) }
    var pending by remember(farm.id) { mutableStateOf(readPending()) }
    var refresh by remember { mutableStateOf(0) }
    var reasons by remember(farm.id) { mutableStateOf<List<VetReasonDto>>(emptyList()) }
    var toast by remember { mutableStateOf<String?>(null) }

    suspend fun flush() {
        var left = readPending()
        while (left.isNotEmpty()) {
            val next = left.first()
            try {
                api.requestVet(farm.id, next.body)
                left = left.drop(1)
                pending = left
                savePending(left)
            } catch (e: IOException) {
                return
            } catch (e: ResponseException) {
                message = "${t("Not sent by the server")}: ${next.label}"
                left = left.drop(1)
                pending = left
                savePending(left)
            }
        }
    }

    LaunchedEffect(farm.id, refresh) {
        loading = true
        try {
            flush()
            val r = cachedList("vet.requests.${farm.id}", FarmerVetRequestDto.serializer(), store, json) { api.farmVetRequests(farm.id) }
            requests = r.value
            fromCache = r.fromCache
            message = r.warning
        } catch (e: ResponseException) {
            message = when (e.response.status.value) {
                401 -> { onSessionEnded(); null }
                403 -> t("This farm is waiting for approval. Vet visits open once it is approved.")
                else -> t("The server is not available. Try again later.")
            }
        } catch (e: IOException) {
            message = t("No connection, and nothing is saved on this phone yet. Connect once to load it.")
        } catch (e: SerializationException) {
            message = t("The server sent an answer the app does not understand.")
        }
        runCatching { reasons = api.vetReasons(farm.id) }
        loading = false
    }
    LaunchedEffect(toast) {
        if (toast != null) {
            kotlinx.coroutines.delay(2500)
            toast = null
        }
    }

    fun backToList() {
        mode = VetPageMode.LIST
        activeId = null
    }

    fun submitNewRequest(body: NewVetRequestDto, label: String, onDone: (String?) -> Unit) {
        scope.launch {
            try {
                api.requestVet(farm.id, body)
                toast = t("Vet request sent.")
                refresh++
                onDone(null)
                backToList()
            } catch (e: IOException) {
                savePending(readPending() + PendingVetRequest(body, label))
                pending = readPending()
                toast = t("Saved on this phone. Sends when you have signal.")
                onDone(null)
                backToList()
            } catch (e: ResponseException) {
                onDone(serverMessage(e) ?: t("The server did not accept this request. Check the details."))
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (mode == VetPageMode.LIST) "‹ ${t("Back")}" else "‹ ${t("Vet visits")}",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = D3Navy,
                    modifier = Modifier.clickable { if (mode == VetPageMode.LIST) onBack() else backToList() }.padding(vertical = 4.dp),
                )
                Text(t("Vet visits"), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = D3Ink)
                Text(farm.name, fontSize = 13.sp, color = D3Muted)
            }
        }
        message?.let { item { DashNote(it) } }
        if (pending.isNotEmpty()) item { DashNote("${pending.size} " + t("records waiting to be sent")) }

        when (mode) {
            VetPageMode.LIST -> vetRequestsList(
                requests = requests,
                loading = loading,
                reasons = reasons,
                onNew = { mode = VetPageMode.NEW },
                onChoose = { activeId = it; mode = VetPageMode.CHOOSE },
                onCancel = { activeId = it; mode = VetPageMode.CANCEL },
                onRate = { activeId = it; mode = VetPageMode.RATE },
            )
            VetPageMode.NEW -> item {
                NewVetRequestForm(
                    api = api,
                    farmId = farm.id,
                    reasons = reasons,
                    onSubmit = { body, label, onDone -> submitNewRequest(body, label, onDone) },
                    onCancel = ::backToList,
                )
            }
            VetPageMode.CHOOSE -> {
                val r = requests?.find { it.id == activeId }
                item {
                    if (r == null || !needsChoice(r)) {
                        DashNote(t("This request no longer needs you to choose a vet."))
                    } else {
                        ChooseVetAgainForm(
                            api = api,
                            farmId = farm.id,
                            request = r,
                            onDone = { err ->
                                if (err == null) { toast = t("Sent."); refresh++; backToList() } else message = err
                            },
                            onCancel = ::backToList,
                        )
                    }
                }
            }
            VetPageMode.CANCEL -> {
                val r = requests?.find { it.id == activeId }
                item {
                    if (r == null) DashNote(t("No such request"))
                    else CancelRequestForm(
                        api = api,
                        farmId = farm.id,
                        request = r,
                        onDone = { err -> if (err == null) { toast = t("Request cancelled."); refresh++; backToList() } else message = err },
                        onKeep = ::backToList,
                    )
                }
            }
            VetPageMode.RATE -> {
                val r = requests?.find { it.id == activeId }
                item {
                    if (r == null) DashNote(t("No such request"))
                    else RateVisitForm(
                        api = api,
                        farmId = farm.id,
                        request = r,
                        onDone = { err -> if (err == null) { toast = t("Thank you for rating the visit."); refresh++; backToList() } else message = err },
                        onCancel = ::backToList,
                    )
                }
            }
        }
        toast?.let { item { DashNote(it) } }
    }
}

// ---------- list ----------

private fun androidx.compose.foundation.lazy.LazyListScope.vetRequestsList(
    requests: List<FarmerVetRequestDto>?,
    loading: Boolean,
    reasons: List<VetReasonDto>,
    onNew: () -> Unit,
    onChoose: (String) -> Unit,
    onCancel: (String) -> Unit,
    onRate: (String) -> Unit,
) {
    item { DashButton(t("Request a vet"), enabled = true, onClick = onNew) }
    if (requests == null) {
        if (loading) item {
            Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) {
                CircularProgressIndicator(color = D3Navy)
            }
        }
        return
    }
    val open = requests.filter(::isOpenRequest).sortedWith(
        compareBy({ r -> if (needsChoice(r)) 0 else if (r.status == "IN_PROGRESS") 1 else if (r.status == "ASSIGNED") 2 else 3 }, { it.createdAt }),
    )
    val past = requests.filterNot(::isOpenRequest).sortedByDescending { it.createdAt }

    item {
        DashPanel("${t("Open requests")} · ${open.size}") {
            if (open.isEmpty()) DashMuted(t("No open request. Request a vet when you need one."))
            open.forEach { r -> RequestRow(r, reasons, onChoose, onCancel, onRate) }
        }
    }
    item {
        DashPanel("${t("Past visits")} · ${past.size}") {
            if (past.isEmpty()) DashMuted(t("No past visit yet."))
            past.forEach { r -> RequestRow(r, reasons, onChoose, onCancel, onRate) }
        }
    }
}

@Composable
private fun RequestRow(
    r: FarmerVetRequestDto,
    reasons: List<VetReasonDto>,
    onChoose: (String) -> Unit,
    onCancel: (String) -> Unit,
    onRate: (String) -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().border(BorderStroke(1.dp, D3Line), RoundedCornerShape(10.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(reasonLabel(reasons, r.reason), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = D3Ink, modifier = Modifier.weight(1f))
            DashBadge(statusLabel(r), statusTone(r))
        }
        DashIdTag(r.code)
        Text(whoComesText(r), fontSize = 12.sp, color = D3Muted)
        if (r.details.isNotBlank()) Text(r.details, fontSize = 13.sp, color = D3Ink)
        if (r.status == "COMPLETED" && r.rating != null) Text("${t("You rated it")} ${r.rating}/5", fontSize = 12.sp, color = D3Muted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (needsChoice(r)) DashLink(t("Choose a vet")) { onChoose(r.id) }
            if (r.status == "NEW" || r.status == "ASSIGNED") DashLink(t("Cancel")) { onCancel(r.id) }
            if (r.status == "COMPLETED" && r.vetName != null && r.rating == null) DashLink(t("Rate the visit")) { onRate(r.id) }
        }
    }
}

// ---------- vet picker, shared by a new request and choosing again ----------

@Composable
private fun VetPicker(
    vets: List<FarmVetDto>,
    loading: Boolean,
    canAskAssociation: Boolean,
    vetId: String?,
    association: Boolean,
    slotStart: String?,
    onPick: (vetId: String?, association: Boolean) -> Unit,
    onSlot: (String?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (loading) {
            DashMuted(t("Loading vets…"))
        } else if (vets.isEmpty() && !canAskAssociation) {
            DashMuted(t("No vet works near this farm yet."))
        }
        vets.forEach { v ->
            val selected = !association && vetId == v.id
            Row(
                Modifier.fillMaxWidth().clickable { onPick(v.id, false) }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = selected, onClick = { onPick(v.id, false) })
                Column(Modifier.weight(1f)) {
                    Text(v.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Ink)
                    Text(
                        listOfNotNull(
                            categoryLabel(v.category),
                            if (v.distanceMetres > 0) "${v.distanceMetres} m" else null,
                            if (v.availability == "AVAILABLE") t("Available") else t("Busy"),
                            v.rating?.let { "★ $it (${v.ratings})" },
                        ).joinToString(" · "),
                        fontSize = 12.sp,
                        color = D3Muted,
                    )
                }
            }
        }
        if (canAskAssociation) {
            Row(
                Modifier.fillMaxWidth().clickable { onPick(null, true) }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = association, onClick = { onPick(null, true) })
                Column(Modifier.weight(1f)) {
                    Text(t("None of these suits me: ask my association"), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Ink)
                    Text(t("Your association assigns vets to this request, and you choose one of them. It takes longer."), fontSize = 12.sp, color = D3Muted)
                }
            }
        }
        val chosen = vets.find { it.id == vetId }
        if (!association && chosen != null && chosen.takesBookings && chosen.slots.isNotEmpty()) {
            Text(t("Book a time (optional)"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = D3Ink)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DashBadge(t("No set time"), if (slotStart == null) DashTone.OK else DashTone.PLAIN)
            }
            chosen.slots.take(8).forEach { s ->
                val key = slotKey(s.date, s.start)
                Row(
                    Modifier.fillMaxWidth().clickable { onSlot(if (slotStart == key) null else key) }.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = slotStart == key, onClick = { onSlot(if (slotStart == key) null else key) })
                    Text(slotText(key), fontSize = 13.sp, color = D3Ink)
                }
            }
        }
    }
}

// ---------- new request ----------

@Composable
private fun NewVetRequestForm(
    api: MworoziHttpApi,
    farmId: String,
    reasons: List<VetReasonDto>,
    onSubmit: (NewVetRequestDto, String, (String?) -> Unit) -> Unit,
    onCancel: () -> Unit,
) {
    var vets by remember { mutableStateOf<List<FarmVetDto>>(emptyList()) }
    var loadingVets by remember { mutableStateOf(true) }
    var reason by remember { mutableStateOf(reasons.firstOrNull()?.value.orEmpty()) }
    var urgency by remember { mutableStateOf("THREE_DAYS") }
    var details by remember { mutableStateOf("") }
    var vetId by remember { mutableStateOf<String?>(null) }
    var association by remember { mutableStateOf(false) }
    var slotStart by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }

    LaunchedEffect(farmId) {
        loadingVets = true
        vets = runCatching { api.farmVets(farmId) }.getOrDefault(emptyList())
        if (vets.isEmpty()) association = true
        loadingVets = false
    }

    DashPanel(t("Request a vet"), t("Choose a vet near your farm, then say what is happening.")) {
        Text(t("Reason"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = D3Ink)
        if (reasons.isEmpty()) DashMuted(t("Loading…"))
        reasons.forEach { opt ->
            Row(Modifier.fillMaxWidth().clickable { reason = opt.value }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = reason == opt.value, onClick = { reason = opt.value })
                Text(opt.label, fontSize = 14.sp, color = D3Ink)
            }
        }
        Text(t("How soon"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = D3Ink)
        URGENCY_OPTIONS.forEach { (value, label) ->
            Row(Modifier.fillMaxWidth().clickable { urgency = value }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = urgency == value, onClick = { urgency = value })
                Text(t(label), fontSize = 14.sp, color = D3Ink)
            }
        }
        OutlinedTextField(
            value = details,
            onValueChange = { details = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(t("What is happening")) },
            minLines = 3,
            enabled = !sending,
        )
        Text(t("Vet"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = D3Ink)
        VetPicker(
            vets = vets,
            loading = loadingVets,
            canAskAssociation = true,
            vetId = vetId,
            association = association,
            slotStart = slotStart,
            onPick = { id, assoc -> vetId = id; association = assoc; slotStart = null },
            onSlot = { slotStart = it },
        )
        error?.let { Text(it, fontSize = 13.sp, color = DashDanger) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DashButton(t("Cancel"), enabled = !sending, onClick = onCancel)
            DashButton(
                if (sending) t("Sending…") else if (association) t("Send to my association") else t("Send to the vet"),
                enabled = !sending && reason.isNotBlank() && details.trim().length >= 5 && (vetId != null || association),
            ) {
                error = null
                if (reason.isBlank()) { error = t("Choose the reason."); return@DashButton }
                if (details.trim().length < 5) { error = t("Say what is happening, at least 5 characters."); return@DashButton }
                if (vetId == null && !association) { error = t("Choose a vet, or ask your association."); return@DashButton }
                sending = true
                val body = NewVetRequestDto(
                    reason = reason,
                    urgency = urgency,
                    details = details.trim(),
                    vetId = if (association) null else vetId,
                    slotStart = if (association) null else slotStart,
                )
                onSubmit(body, reasonLabel(reasons, reason)) { err -> sending = false; if (err != null) error = err else { /* handled by caller */ } }
            }
        }
        Text(t("Works without internet. Sends when you have signal."), fontSize = 12.sp, color = D3Muted)
    }
}

// ---------- choosing a vet again ----------

@Composable
private fun ChooseVetAgainForm(
    api: MworoziHttpApi,
    farmId: String,
    request: FarmerVetRequestDto,
    onDone: (String?) -> Unit,
    onCancel: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var vets by remember { mutableStateOf<List<FarmVetDto>>(emptyList()) }
    var loadingVets by remember { mutableStateOf(true) }
    var vetId by remember { mutableStateOf<String?>(null) }
    var association by remember { mutableStateOf(false) }
    var slotStart by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    val proposed = request.proposals > 0

    LaunchedEffect(farmId, request.id) {
        loadingVets = true
        vets = runCatching { api.farmVets(farmId, request.id) }.getOrDefault(emptyList())
        loadingVets = false
    }

    DashPanel("${t("Choose a vet for")} ${request.code}", request.details) {
        request.declinedBy?.let {
            DashNote("$it ${t("cannot come")}" + (request.declineReason?.let { r -> ": $r" } ?: ""))
        }
        VetPicker(
            vets = vets,
            loading = loadingVets,
            canAskAssociation = !proposed,
            vetId = vetId,
            association = association,
            slotStart = slotStart,
            onPick = { id, assoc -> vetId = id; association = assoc; slotStart = null },
            onSlot = { slotStart = it },
        )
        error?.let { Text(it, fontSize = 13.sp, color = DashDanger) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DashButton(t("Cancel"), enabled = !sending, onClick = onCancel)
            DashButton(
                if (sending) t("Sending…") else t("Send"),
                enabled = !sending && (vetId != null || association),
            ) {
                error = null
                if (vetId == null && !association) { error = t("Choose a vet, or ask your association."); return@DashButton }
                sending = true
                scope.launch {
                    try {
                        api.chooseVetAgain(farmId, request.id, if (association) null else vetId, if (association) null else slotStart)
                        onDone(null)
                    } catch (e: ResponseException) {
                        sending = false
                        error = serverMessage(e) ?: t("The server did not accept this choice.")
                    } catch (e: IOException) {
                        sending = false
                        error = t("No connection. Try again once you have signal.")
                    }
                }
            }
        }
    }
}

// ---------- cancelling ----------

@Composable
private fun CancelRequestForm(
    api: MworoziHttpApi,
    farmId: String,
    request: FarmerVetRequestDto,
    onDone: (String?) -> Unit,
    onKeep: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var reason by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    DashPanel("${t("Cancel")} ${request.code}") {
        Text(t("The vet is told."), fontSize = 13.sp, color = D3Muted)
        OutlinedTextField(
            value = reason,
            onValueChange = { reason = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(t("Why (optional)")) },
            enabled = !sending,
        )
        error?.let { Text(it, fontSize = 13.sp, color = DashDanger) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DashButton(t("Keep the request"), enabled = !sending, onClick = onKeep)
            DashButton(if (sending) t("Sending…") else t("Cancel the request"), enabled = !sending) {
                sending = true
                scope.launch {
                    try {
                        api.cancelVetRequest(farmId, request.id, reason)
                        onDone(null)
                    } catch (e: ResponseException) {
                        sending = false
                        error = serverMessage(e) ?: t("The server did not accept this.")
                    } catch (e: IOException) {
                        sending = false
                        error = t("No connection. Try again once you have signal.")
                    }
                }
            }
        }
    }
}

// ---------- rating ----------

@Composable
private fun RateVisitForm(
    api: MworoziHttpApi,
    farmId: String,
    request: FarmerVetRequestDto,
    onDone: (String?) -> Unit,
    onCancel: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var stars by remember { mutableStateOf(5) }
    var note by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    DashPanel("${t("Rate the visit")} · ${request.vetName.orEmpty()}") {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..5).forEach { n ->
                Text(
                    if (n <= stars) "★" else "☆",
                    fontSize = 28.sp,
                    color = if (n <= stars) DashStar else D3Muted,
                    modifier = Modifier.clickable { stars = n },
                )
            }
        }
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(t("Note (optional)")) },
            enabled = !sending,
        )
        error?.let { Text(it, fontSize = 13.sp, color = DashDanger) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DashButton(t("Cancel"), enabled = !sending, onClick = onCancel)
            DashButton(if (sending) t("Sending…") else t("Send rating"), enabled = !sending && stars in 1..5) {
                sending = true
                scope.launch {
                    try {
                        api.rateVetVisit(farmId, request.id, stars, note)
                        onDone(null)
                    } catch (e: ResponseException) {
                        sending = false
                        error = serverMessage(e) ?: t("The server did not accept this rating.")
                    } catch (e: IOException) {
                        sending = false
                        error = t("No connection. Try again once you have signal.")
                    }
                }
            }
        }
    }
}

private val DashDanger = androidx.compose.ui.graphics.Color(0xFFB42323)
private val DashStar = androidx.compose.ui.graphics.Color(0xFFF59E0B)
