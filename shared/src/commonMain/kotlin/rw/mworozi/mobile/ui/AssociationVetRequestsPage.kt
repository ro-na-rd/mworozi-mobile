package rw.mworozi.mobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import rw.mworozi.mobile.net.AssignAssociationVetDto
import rw.mworozi.mobile.net.AssociationAskedRequestDto
import rw.mworozi.mobile.net.AssociationVetCandidateDto
import rw.mworozi.mobile.net.MworoziHttpApi

private val VetPageInk = Color(0xFF09090B)
private val VetPageMuted = Color(0xFF71717A)
private val VetPageLine = Color(0xFFE4E4E7)
private val VetPageBlue = Color(0xFF0789CF)

@Composable
internal fun AssociationVetRequestsPage(
    api: MworoziHttpApi,
    canManage: Boolean,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var requests by remember { mutableStateOf<List<AssociationAskedRequestDto>>(emptyList()) }
    var needsVets by remember { mutableStateOf(0) }
    var openRequests by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var expandedId by remember { mutableStateOf<String?>(null) }
    var candidates by remember { mutableStateOf<List<AssociationVetCandidateDto>>(emptyList()) }
    var selectedVetId by remember { mutableStateOf<String?>(null) }
    var assignmentNote by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        scope.launch {
            loading = true
            error = null
            try {
                val result = api.associationVetRequests()
                requests = result.requests
                needsVets = result.needsVets
                openRequests = result.open
            } catch (e: ResponseException) {
                error = "Could not load vet requests (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                error = "No connection. Reconnect and try again."
            } catch (e: SerializationException) {
                error = "The server returned vet-request data the app could not read."
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(api) { refresh() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(onClick = onBack) { Text("Back") }
                TextButton(onClick = { refresh() }, enabled = !loading) { Text("Refresh") }
            }
            Text("Veterinary requests", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = VetPageInk)
            Text(
                "Review member requests and assign an available vet.",
                fontSize = 14.sp,
                color = VetPageMuted,
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryCard("Need a vet", needsVets.toString(), Modifier.weight(1f))
                SummaryCard("Open requests", openRequests.toString(), Modifier.weight(1f))
            }
        }
        message?.let { text ->
            item { Text(text, color = VetPageBlue, fontSize = 14.sp) }
        }
        error?.let { text ->
            item {
                Card(shape = RoundedCornerShape(10.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Text(text, color = Color(0xFFB91C1C), fontSize = 14.sp)
                        TextButton(onClick = { refresh() }) { Text("Try again") }
                    }
                }
            }
        }
        if (loading && requests.isEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalArrangement = Arrangement.Center,
                ) { CircularProgressIndicator(modifier = Modifier.size(28.dp)) }
            }
        } else if (requests.isEmpty() && error == null) {
            item { Text("There are no vet requests to show.", color = VetPageMuted) }
        }
        items(requests, key = { it.id }) { request ->
            VetRequestCard(
                request = request,
                expanded = expandedId == request.id,
                candidates = if (expandedId == request.id) candidates else emptyList(),
                selectedVetId = selectedVetId,
                note = assignmentNote,
                busy = busyId == request.id,
                canManage = canManage,
                onAssignClick = {
                    scope.launch {
                        busyId = request.id
                        error = null
                        message = null
                        expandedId = request.id
                        candidates = emptyList()
                        selectedVetId = null
                        assignmentNote = ""
                        try {
                            candidates = api.associationVetCandidates(request.id)
                            if (candidates.isEmpty()) {
                                message = "No eligible vets are available for this request yet."
                            }
                        } catch (e: ResponseException) {
                            error = "Could not load eligible vets (HTTP ${e.response.status.value})."
                            expandedId = null
                        } catch (e: IOException) {
                            error = "No connection. Reconnect and try again."
                            expandedId = null
                        } catch (e: SerializationException) {
                            error = "The server returned vet data the app could not read."
                            expandedId = null
                        } finally {
                            busyId = null
                        }
                    }
                },
                onSelectVet = { selectedVetId = it },
                onNoteChange = { assignmentNote = it },
                onCancelAssign = {
                    expandedId = null
                    selectedVetId = null
                    candidates = emptyList()
                },
                onAssign = {
                    val vetId = selectedVetId ?: return@VetRequestCard
                    scope.launch {
                        busyId = request.id
                        error = null
                        message = null
                        try {
                            api.assignAssociationVet(
                                request.id,
                                AssignAssociationVetDto(listOf(vetId), assignmentNote.trim()),
                            )
                            message = "Vet assigned to ${request.code}."
                            expandedId = null
                            selectedVetId = null
                            candidates = emptyList()
                            val result = api.associationVetRequests()
                            requests = result.requests
                            needsVets = result.needsVets
                            openRequests = result.open
                        } catch (e: ResponseException) {
                            error = "Could not assign the vet (HTTP ${e.response.status.value})."
                        } catch (e: IOException) {
                            error = "No connection. Reconnect and try again."
                        } catch (e: SerializationException) {
                            error = "The server returned vet-request data the app could not read."
                        } finally {
                            busyId = null
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun SummaryCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, shape = RoundedCornerShape(10.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(label, fontSize = 13.sp, color = VetPageMuted)
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = VetPageInk)
        }
    }
}

@Composable
private fun VetRequestCard(
    request: AssociationAskedRequestDto,
    expanded: Boolean,
    candidates: List<AssociationVetCandidateDto>,
    selectedVetId: String?,
    note: String,
    busy: Boolean,
    canManage: Boolean,
    onAssignClick: () -> Unit,
    onSelectVet: (String) -> Unit,
    onNoteChange: (String) -> Unit,
    onCancelAssign: () -> Unit,
    onAssign: () -> Unit,
) {
    Card(shape = RoundedCornerShape(10.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(request.code, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = VetPageInk)
                Text(request.state.replace('_', ' '), fontSize = 12.sp, color = VetPageMuted)
            }
            Text(request.reason.replace('_', ' '), fontSize = 15.sp, color = VetPageInk)
            val farm = request.farm
            if (farm != null) {
                Text(
                    listOfNotNull(farm.name.takeIf(String::isNotBlank), farm.farmer, farm.district, farm.sector)
                        .joinToString(" · "),
                    fontSize = 13.sp,
                    color = VetPageMuted,
                )
            }
            Text(
                "Urgency: ${request.urgency.replace('_', ' ')}" +
                    (request.preferredOn?.let { " · Preferred date: $it" } ?: ""),
                fontSize = 13.sp,
                color = VetPageMuted,
            )
            request.details?.takeIf(String::isNotBlank)?.let {
                Text(it, fontSize = 14.sp, color = VetPageInk)
            }
            if (request.proposals.isNotEmpty()) {
                Text(
                    "Proposed: ${request.proposals.joinToString { it.name }}",
                    fontSize = 13.sp,
                    color = VetPageMuted,
                )
            }
            if (canManage && request.state in setOf("NEEDS_VETS", "FARMER_CHOOSING", "VET_CHOSEN")) {
                OutlinedButton(
                    onClick = onAssignClick,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (busy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text(if (expanded) "Reload eligible vets" else "Assign a vet")
                }
            }
            if (expanded) {
                HorizontalDivider(color = VetPageLine)
                if (candidates.isEmpty() && !busy) {
                    Text("No eligible vets found for this farm.", fontSize = 13.sp, color = VetPageMuted)
                }
                candidates.forEach { candidate ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onSelectVet(candidate.id) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selectedVetId == candidate.id,
                            onClick = { onSelectVet(candidate.id) },
                        )
                        Column(Modifier.weight(1f)) {
                            Text(candidate.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = VetPageInk)
                            Text(
                                listOfNotNull(
                                    candidate.categoryName,
                                    candidate.status.takeIf(String::isNotBlank),
                                    "${candidate.workload} active jobs",
                                    candidate.distanceKm?.let { "${it.toInt()} km" },
                                ).joinToString(" · "),
                                fontSize = 12.sp,
                                color = VetPageMuted,
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = onNoteChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Note to the farmer and vet (optional)") },
                    enabled = !busy,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onCancelAssign, enabled = !busy) { Text("Cancel") }
                    Button(onClick = onAssign, enabled = selectedVetId != null && !busy) {
                        if (busy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Text("Assign selected vet")
                    }
                }
            }
        }
    }
}
