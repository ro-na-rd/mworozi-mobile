package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import rw.mworozi.mobile.net.AssociationMaterialDto
import rw.mworozi.mobile.net.AddExistingAssociationVetDto
import rw.mworozi.mobile.net.AssociationAudienceDto
import rw.mworozi.mobile.net.AssociationServiceAssignDto
import rw.mworozi.mobile.net.AssociationServiceDispatchDto
import rw.mworozi.mobile.net.AssociationServiceRequestDto
import rw.mworozi.mobile.net.AssociationServiceSendDto
import rw.mworozi.mobile.net.PauseAssociationVetDto
import rw.mworozi.mobile.net.AssociationServicesDto
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.ShareAssociationMaterialDto

private val ServicesInk = Color(0xFF09090B)
private val ServicesMuted = Color(0xFF71717A)

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun AssociationServicesPage(
    api: MworoziHttpApi,
    canManage: Boolean,
    onBack: () -> Unit,
    onOpenVetRequests: () -> Unit,
    onOpenTrainings: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var services by remember { mutableStateOf<AssociationServicesDto?>(null) }
    var materials by remember { mutableStateOf<List<AssociationMaterialDto>>(emptyList()) }
    var servicesLoading by remember { mutableStateOf(true) }
    var materialsLoading by remember { mutableStateOf(true) }
    var servicesError by remember { mutableStateOf<String?>(null) }
    var materialsError by remember { mutableStateOf<String?>(null) }
    var vetActionError by remember { mutableStateOf<String?>(null) }
    var vetActionMessage by remember { mutableStateOf<String?>(null) }
    var busyVetId by remember { mutableStateOf<String?>(null) }
    var pausingVetId by remember { mutableStateOf<String?>(null) }
    var pauseReason by remember { mutableStateOf("") }
    var pauseUntil by remember { mutableStateOf("") }
    var existingVetIdentifier by remember { mutableStateOf("") }
    var audiences by remember { mutableStateOf<List<AssociationAudienceDto>>(emptyList()) }
    var audiencesLoading by remember { mutableStateOf(false) }
    var audiencesError by remember { mutableStateOf<String?>(null) }
    var selectedMaterialId by remember { mutableStateOf<String?>(null) }
    var selectedAudience by remember { mutableStateOf("") }
    var sharingMaterialId by remember { mutableStateOf<String?>(null) }
    var shareMessage by remember { mutableStateOf<String?>(null) }
    var shareError by remember { mutableStateOf<String?>(null) }
    var dispatchRequestId by remember { mutableStateOf<String?>(null) }
    var dispatch by remember { mutableStateOf<AssociationServiceDispatchDto?>(null) }
    var dispatchLoading by remember { mutableStateOf(false) }
    var dispatchBusy by remember { mutableStateOf(false) }
    var dispatchError by remember { mutableStateOf<String?>(null) }
    var dispatchMessage by remember { mutableStateOf<String?>(null) }
    var selectedProviderSiteIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun refresh() {
        scope.launch {
            servicesLoading = true
            servicesError = null
            try {
                services = api.associationServices()
            } catch (e: ResponseException) {
                servicesError = "Could not load service delivery (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                servicesError = "No connection. Reconnect and try again."
            } catch (e: SerializationException) {
                servicesError = "The server returned service data the app could not read."
            } finally {
                servicesLoading = false
            }
        }
        scope.launch {
            materialsLoading = true
            materialsError = null
            try {
                materials = api.associationMaterials()
            } catch (e: ResponseException) {
                materialsError = "Could not load extension materials (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                materialsError = "No connection. Reconnect and try again."
            } catch (e: SerializationException) {
                materialsError = "The server returned material data the app could not read."
            } finally {
                materialsLoading = false
            }
        }
        if (canManage) {
            scope.launch {
                audiencesLoading = true
                audiencesError = null
                try {
                    audiences = api.associationCommunication().audiences
                    if (audiences.none { it.value == selectedAudience }) {
                        selectedAudience = audiences.firstOrNull()?.value.orEmpty()
                    }
                } catch (e: ResponseException) {
                    audiencesError = "Could not load sharing audiences (HTTP ${e.response.status.value})."
                } catch (e: IOException) {
                    audiencesError = "No connection. Reconnect and try again."
                } catch (e: SerializationException) {
                    audiencesError = "The server returned audience data the app could not read."
                } finally {
                    audiencesLoading = false
                }
            }
        }
    }

    fun performVetAction(vetId: String, successMessage: String, action: suspend () -> Unit) {
        scope.launch {
            busyVetId = vetId
            vetActionError = null
            vetActionMessage = null
            try {
                action()
                vetActionMessage = successMessage
                pausingVetId = null
                pauseReason = ""
                pauseUntil = ""
                refresh()
            } catch (e: ResponseException) {
                vetActionError = "Could not update the veterinary provider (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                vetActionError = "No connection. Reconnect and try again."
            } catch (e: SerializationException) {
                vetActionError = "The server returned provider data the app could not read."
            } finally {
                busyVetId = null
            }
        }
    }

    fun shareMaterial(materialId: String) {
        if (selectedAudience.isBlank()) {
            shareError = "Choose a member group before sharing this material."
            return
        }
        scope.launch {
            sharingMaterialId = materialId
            shareError = null
            shareMessage = null
            try {
                api.shareAssociationMaterial(
                    materialId,
                    ShareAssociationMaterialDto(selectedAudience),
                )
                shareMessage = "Material shared with the selected member group."
                selectedMaterialId = null
            } catch (e: ResponseException) {
                shareError = "Could not share this material (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                shareError = "No connection. Reconnect and try again."
            } catch (e: SerializationException) {
                shareError = "The server returned an unexpected response while sharing."
            } finally {
                sharingMaterialId = null
            }
        }
    }

    fun openServiceRequest(request: AssociationServiceRequestDto) {
        if (dispatchRequestId == request.id) {
            dispatchRequestId = null
            dispatch = null
            dispatchError = null
            dispatchMessage = null
            return
        }
        if (request.id.isBlank()) {
            dispatchError = "This service request has no ID in the server response. Refresh the list before trying again."
            return
        }
        dispatchRequestId = request.id
        dispatch = null
        dispatchLoading = true
        dispatchError = null
        dispatchMessage = null
        scope.launch {
            try {
                val response = api.associationServiceDispatch(request.id)
                dispatch = response
                selectedProviderSiteIds = response.vets.filter { it.sent }.map { it.siteId }.toSet()
            } catch (e: ResponseException) {
                dispatchError = "Eligible providers could not be loaded (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                dispatchError = "No connection. Reconnect and load providers again."
            } catch (e: SerializationException) {
                dispatchError = "The server returned provider data the app could not read."
            } finally {
                dispatchLoading = false
            }
        }
    }

    fun updateServiceRequest(assign: Boolean) {
        val requestId = dispatchRequestId ?: return
        val selected = selectedProviderSiteIds.toList()
        if (selected.isEmpty()) {
            dispatchError = "Choose at least one eligible provider."
            return
        }
        scope.launch {
            dispatchBusy = true
            dispatchError = null
            dispatchMessage = null
            try {
                val updated = if (assign) {
                    api.assignAssociationServiceRequest(
                        requestId,
                        AssociationServiceAssignDto(selected.first()),
                    )
                } else {
                    api.sendAssociationServiceRequest(
                        requestId,
                        AssociationServiceSendDto(selected),
                    )
                }
                dispatch = updated
                selectedProviderSiteIds = updated.vets.filter { it.sent }.map { it.siteId }.toSet()
                dispatchMessage = if (assign) "Provider assigned to the service request." else "Request sent to the selected providers."
                try {
                    services = api.associationServices()
                    servicesError = null
                } catch (e: ResponseException) {
                    servicesError = "The provider action was saved, but the service list could not be refreshed (HTTP ${e.response.status.value})."
                } catch (e: IOException) {
                    servicesError = "The provider action was saved, but the service list could not be refreshed."
                } catch (e: SerializationException) {
                    servicesError = "The provider action was saved, but the updated service list could not be read."
                }
            } catch (e: ResponseException) {
                dispatchError = "The service request could not be updated (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                dispatchError = "No connection. Refresh the service list before retrying."
            } catch (e: SerializationException) {
                dispatchError = "The server returned an unexpected dispatch response. Refresh the service list."
            } finally {
                dispatchBusy = false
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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onBack) { Text("Back") }
                TextButton(onClick = { refresh() }, enabled = !servicesLoading && !materialsLoading) { Text("Refresh") }
            }
            Text("Services & extension", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = ServicesInk)
            services?.period?.takeIf(String::isNotBlank)?.let {
                Text("Reporting period: $it", fontSize = 13.sp, color = ServicesMuted)
            }
        }
        if (canManage) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenVetRequests, modifier = Modifier.weight(1f)) {
                        Text("Vet requests")
                    }
                    OutlinedButton(onClick = onOpenTrainings, modifier = Modifier.weight(1f)) {
                        Text("Trainings")
                    }
                }
            }
        }
        servicesError?.let { item { ErrorLine(it) { refresh() } } }
        services?.let { result ->
            if (result.indicators.isNotEmpty()) {
                item { Text("Service delivery", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = ServicesInk) }
                items(result.indicators) { indicator ->
                    val detail = listOfNotNull(
                        indicator.pct?.let { "$it%" },
                        indicator.detail?.takeIf(String::isNotBlank),
                    ).joinToString(" · ")
                    InfoCard(indicator.label, detail)
                }
            }
            if (result.kpis.isNotEmpty()) {
                item { Text("Service delivery", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = ServicesInk) }
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        result.kpis.forEach { kpi ->
                            Card(modifier = Modifier.fillMaxWidth(0.48f), shape = RoundedCornerShape(10.dp)) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(kpi.label, fontSize = 12.sp, color = ServicesMuted)
                                    Text(kpi.value, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = ServicesInk)
                                    kpi.sub?.takeIf(String::isNotBlank)?.let { Text(it, fontSize = 12.sp, color = ServicesMuted) }
                                }
                            }
                        }
                    }
                }
            }
            if (result.charts.isNotEmpty()) {
                item { Text("Service trends", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = ServicesInk) }
                items(result.charts) { chart -> ChartCard(chart) }
            }
            if (result.gaps.isNotEmpty()) {
                item { Text("Uncovered areas", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = ServicesInk) }
                items(result.gaps) { gap ->
                    InfoCard(
                        gap.category.ifBlank { "Service gap" },
                        listOfNotNull(
                            gap.sector.takeIf(String::isNotBlank),
                            gap.district.takeIf(String::isNotBlank),
                            gap.area.takeIf(String::isNotBlank),
                            "${gap.farms} farms",
                        ).joinToString(" · "),
                    )
                }
            }
            item { Text("Veterinary providers", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = ServicesInk) }
            if (canManage) {
                item {
                    Card(shape = RoundedCornerShape(10.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Add an existing vet", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = ServicesInk)
                            Text("Use the vet's phone, email or licence number.", fontSize = 13.sp, color = ServicesMuted)
                            OutlinedTextField(
                                value = existingVetIdentifier,
                                onValueChange = { existingVetIdentifier = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Phone, email or licence number") },
                                singleLine = true,
                                enabled = busyVetId != "add",
                            )
                            OutlinedButton(
                                onClick = {
                                    if (existingVetIdentifier.isBlank()) {
                                        vetActionError = "Enter the vet's phone, email or licence number."
                                    } else {
                                        performVetAction("add", "Vet added; an activation link was sent.") {
                                            api.addExistingAssociationVet(
                                                AddExistingAssociationVetDto(existingVetIdentifier.trim()),
                                            )
                                            existingVetIdentifier = ""
                                        }
                                    }
                                },
                                enabled = busyVetId == null,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (busyVetId == "add") CircularProgressIndicator()
                                else Text("Add existing vet")
                            }
                        }
                    }
                }
            }
            if (result.vets.isEmpty()) {
                item { Text("No veterinary providers have been added yet.", fontSize = 14.sp, color = ServicesMuted) }
            }
            items(result.vets) { vet ->
                Card(shape = RoundedCornerShape(10.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Text(
                            listOf(vet.firstName, vet.lastName).filter(String::isNotBlank).joinToString(" ")
                                .ifBlank { "Veterinary provider" },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ServicesInk,
                        )
                        Text(
                            listOfNotNull(
                                vet.categoryName,
                                vet.status.takeIf(String::isNotBlank),
                                vet.phone,
                                vet.licenceValidUntil?.let { "Licence until $it" },
                            ).joinToString(" · "),
                            fontSize = 13.sp,
                            color = ServicesMuted,
                        )
                        if (canManage) {
                            when (vet.status) {
                                "ACTIVE" -> if (pausingVetId == vet.id) {
                                    OutlinedTextField(
                                        value = pauseReason,
                                        onValueChange = { pauseReason = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = { Text("Reason (required; shared with vet)") },
                                        enabled = busyVetId != vet.id,
                                    )
                                    OutlinedTextField(
                                        value = pauseUntil,
                                        onValueChange = { pauseUntil = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = { Text("Pause until (optional, YYYY-MM-DD)") },
                                        enabled = busyVetId != vet.id,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(
                                            onClick = {
                                                pausingVetId = null
                                                pauseReason = ""
                                                pauseUntil = ""
                                            },
                                            enabled = busyVetId != vet.id,
                                        ) { Text("Cancel") }
                                        Button(
                                            onClick = {
                                                when {
                                                    pauseReason.isBlank() -> vetActionError = "Enter a reason to pause this vet."
                                                    pauseUntil.isNotBlank() && !Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(pauseUntil) ->
                                                        vetActionError = "Enter the end date as YYYY-MM-DD."
                                                    else -> performVetAction(vet.id, "Veterinary provider access paused.") {
                                                        api.pauseAssociationVet(
                                                            vet.id,
                                                            PauseAssociationVetDto(
                                                                reason = pauseReason.trim(),
                                                                until = pauseUntil.trim().takeIf(String::isNotBlank),
                                                            ),
                                                        )
                                                    }
                                                }
                                            },
                                            enabled = busyVetId != vet.id,
                                        ) {
                                            if (busyVetId == vet.id) CircularProgressIndicator()
                                            else Text("Pause access")
                                        }
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            pausingVetId = vet.id
                                            pauseReason = ""
                                            pauseUntil = ""
                                            vetActionError = null
                                        },
                                        enabled = busyVetId == null,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) { Text("Pause access") }
                                }
                                "SUSPENDED" -> OutlinedButton(
                                    onClick = {
                                        performVetAction(vet.id, "Veterinary provider access resumed.") {
                                            api.resumeAssociationVet(vet.id)
                                        }
                                    },
                                    enabled = busyVetId == null,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    if (busyVetId == vet.id) CircularProgressIndicator()
                                    else Text("Resume access")
                                }
                                "INVITED" -> TextButton(
                                    onClick = {
                                        performVetAction(vet.id, "Activation invitation resent.") {
                                            api.resendAssociationVetInvitation(vet.id)
                                        }
                                    },
                                    enabled = busyVetId == null,
                                ) {
                                    if (busyVetId == vet.id) CircularProgressIndicator()
                                    else Text("Resend activation link")
                                }
                            }
                        }
                    }
                }
            }
            vetActionMessage?.let { item { Text(it, color = Color(0xFF087443), fontSize = 14.sp) } }
            vetActionError?.let { item { ErrorLine(it) { vetActionError = null } } }
            dispatchError?.let { item { ErrorLine(it) { dispatchError = null } } }
            if (result.requests.isNotEmpty()) {
                item { Text("Recent service requests", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = ServicesInk) }
                items(result.requests) { request ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        InfoCard(
                            listOfNotNull(
                                request.code.takeIf(String::isNotBlank),
                                request.service?.takeIf(String::isNotBlank) ?: request.category.takeIf(String::isNotBlank),
                                request.reason?.takeIf(String::isNotBlank) ?: request.details?.takeIf(String::isNotBlank),
                            ).joinToString(" · ").ifBlank { "Service request" },
                            listOfNotNull(
                                request.owner?.takeIf(String::isNotBlank) ?: request.member?.takeIf(String::isNotBlank),
                                request.farm.takeIf(String::isNotBlank),
                                request.sector,
                                request.district,
                                request.status.takeIf(String::isNotBlank) ?: request.state?.takeIf(String::isNotBlank),
                                request.provider,
                                request.on ?: request.submitted,
                                request.preferredOn?.let { "Preferred $it" },
                                request.urgency,
                                request.daysOpen?.let { "$it days open" },
                                if (request.uncovered) "Uncovered" else null,
                            ).joinToString(" · "),
                        )
                        if (canManage) {
                            if (request.id.isBlank()) {
                                Text(
                                    "Provider actions are unavailable because the server did not include this request's ID.",
                                    fontSize = 12.sp,
                                    color = Color(0xFFB91C1C),
                                )
                            } else {
                                OutlinedButton(
                                    onClick = { openServiceRequest(request) },
                                    enabled = !dispatchBusy && !dispatchLoading,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        if (dispatchRequestId == request.id) "Close provider options" else "Send or assign provider",
                                    )
                                }
                            }
                        }
                        if (dispatchRequestId == request.id) {
                            when {
                                dispatchLoading -> CircularProgressIndicator()
                                dispatch != null -> {
                                    Text("Select providers", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = ServicesInk)
                                    if (dispatch!!.vets.isEmpty()) {
                                        Text("No providers are available for this request.", fontSize = 13.sp, color = ServicesMuted)
                                    } else {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            dispatch!!.vets.forEach { vet ->
                                                FilterChip(
                                                    selected = vet.siteId in selectedProviderSiteIds,
                                                    onClick = {
                                                        selectedProviderSiteIds = if (vet.siteId in selectedProviderSiteIds) {
                                                            selectedProviderSiteIds - vet.siteId
                                                        } else {
                                                            selectedProviderSiteIds + vet.siteId
                                                        }
                                                    },
                                                    enabled = !dispatchBusy && !vet.ownFarm,
                                                    label = {
                                                        Text(
                                                            listOfNotNull(
                                                                vet.name.takeIf(String::isNotBlank),
                                                                vet.availability,
                                                                if (vet.ownFarm) "Own farm" else null,
                                                            ).joinToString(" · ").ifBlank { "Provider" },
                                                        )
                                                    },
                                                )
                                            }
                                        }
                                        dispatch!!.vets.filter { it.siteId in selectedProviderSiteIds }.forEach { vet ->
                                            Text(
                                                listOfNotNull(
                                                    vet.clinic,
                                                    vet.phone,
                                                    vet.sectors,
                                                    vet.note,
                                                    if (vet.openVisits > 0) "${vet.openVisits} open visits" else null,
                                                ).joinToString(" · "),
                                                fontSize = 12.sp,
                                                color = ServicesMuted,
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = { updateServiceRequest(assign = false) },
                                                enabled = !dispatchBusy && selectedProviderSiteIds.isNotEmpty(),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Text(if (dispatchBusy) "Saving…" else "Send")
                                            }
                                            Button(
                                                onClick = { updateServiceRequest(assign = true) },
                                                enabled = !dispatchBusy && selectedProviderSiteIds.isNotEmpty(),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Text(if (dispatchBusy) "Saving…" else "Assign")
                                            }
                                        }
                                    }
                                    dispatchMessage?.let { Text(it, fontSize = 13.sp, color = Color(0xFF087443)) }
                                    dispatchError?.let { ErrorLine(it) { dispatchError = null } }
                                }
                            }
                        }
                    }
                }
            }
            if (result.trainings.isNotEmpty()) {
                item { Text("Extension and training activity", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = ServicesInk) }
                items(result.trainings) { training ->
                    InfoCard(
                        listOfNotNull(training.title.takeIf(String::isNotBlank), training.code.takeIf(String::isNotBlank))
                            .joinToString(" · ").ifBlank { "Training activity" },
                        listOfNotNull(
                            training.on,
                            training.sector,
                            training.organiser,
                            training.district,
                            "${training.attended} attended / ${training.registered} registered",
                            training.status.takeIf(String::isNotBlank),
                        ).joinToString(" · "),
                    )
                }
            }
        }
        materialsError?.let { item { ErrorLine(it) { refresh() } } }
        item { Text("Extension materials", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = ServicesInk) }
        shareMessage?.let { item { Text(it, color = Color(0xFF087443), fontSize = 14.sp) } }
        shareError?.let {
            item {
                Column {
                    Text(it, fontSize = 13.sp, color = Color(0xFFB91C1C))
                    TextButton(onClick = { shareError = null }) { Text("Dismiss") }
                }
            }
        }
        audiencesError?.let { item { ErrorLine(it) { refresh() } } }
        if (materialsLoading && materials.isEmpty()) {
            item { CircularProgressIndicator() }
        } else if (materials.isEmpty() && materialsError == null) {
            item { Text("No extension materials are available.", fontSize = 14.sp, color = ServicesMuted) }
        }
        items(materials, key = { it.id }) { material ->
            Card(shape = RoundedCornerShape(10.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text(
                        material.title.ifBlank { material.topic.ifBlank { "Extension material" } },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ServicesInk,
                    )
                    Text(
                        listOfNotNull(
                            material.kind.takeIf(String::isNotBlank),
                            material.topic.takeIf(String::isNotBlank),
                            material.url.takeIf(String::isNotBlank),
                        ).joinToString(" · "),
                        fontSize = 13.sp,
                        color = ServicesMuted,
                    )
                    if (canManage) {
                        if (selectedMaterialId == material.id) {
                            if (audiencesLoading) {
                                CircularProgressIndicator()
                            } else if (audiences.isEmpty()) {
                                Text("No member groups are available to share with.", fontSize = 13.sp, color = ServicesMuted)
                            } else {
                                Text("Share with", fontSize = 13.sp, color = ServicesMuted)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    audiences.forEach { audience ->
                                        FilterChip(
                                            selected = selectedAudience == audience.value,
                                            onClick = { selectedAudience = audience.value },
                                            label = { Text("${audience.label} (${audience.members})") },
                                            enabled = sharingMaterialId != material.id,
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = { shareMaterial(material.id) },
                                    enabled = sharingMaterialId == null && selectedAudience.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    if (sharingMaterialId == material.id) CircularProgressIndicator()
                                    else Text("Send material")
                                }
                            }
                            TextButton(
                                onClick = {
                                    selectedMaterialId = null
                                    shareError = null
                                },
                                enabled = sharingMaterialId != material.id,
                            ) { Text("Cancel") }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    selectedMaterialId = material.id
                                    shareError = null
                                    shareMessage = null
                                },
                                enabled = sharingMaterialId == null,
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Share with members") }
                        }
                    }
                }
            }
        }
        if (servicesLoading && services == null) {
            item { CircularProgressIndicator() }
        }
    }
}

@Composable
private fun ChartCard(chart: JsonObject) {
    val title = chart["title"]?.toString()?.trim('"').orEmpty().ifBlank { "Service trend" }
    val meta = chart["meta"]?.toString()?.trim('"').orEmpty()
    val note = chart["note"]?.toString()?.trim('"').orEmpty()
    val labels = chart["labels"]?.toString()?.removeSurrounding("[", "]")?.replace("\"", "").orEmpty()
    val series = chart["series"]?.toString()?.removeSurrounding("[", "]")?.replace("\"", "").orEmpty()
    InfoCard(title, listOf(meta, note, labels, series).filter(String::isNotBlank).joinToString(" · "))
}

@Composable
private fun InfoCard(title: String, detail: String) {
    Card(shape = RoundedCornerShape(10.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = ServicesInk)
            if (detail.isNotBlank()) Text(detail, fontSize = 13.sp, color = ServicesMuted)
        }
    }
}

@Composable
private fun ErrorLine(text: String, onRetry: () -> Unit) {
    Card(shape = RoundedCornerShape(10.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(text, fontSize = 13.sp, color = Color(0xFFB91C1C))
            TextButton(onClick = onRetry) { Text("Try again") }
        }
    }
}
