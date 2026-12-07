package rw.mworozi.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import rw.mworozi.mobile.i18n.Text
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import rw.mworozi.mobile.data.FarmActionType
import rw.mworozi.mobile.data.FarmOutboxSync
import rw.mworozi.mobile.data.KeyValueStore
import rw.mworozi.mobile.data.OfflineFarmQueue
import rw.mworozi.mobile.data.QueuedFarmAction
import rw.mworozi.mobile.data.RegistrationQueueStatus
import rw.mworozi.mobile.data.cached
import rw.mworozi.mobile.net.AnchorRoleDto
import rw.mworozi.mobile.net.anchorRoles
import rw.mworozi.mobile.net.AuthMeDto
import rw.mworozi.mobile.net.AuthUserDto
import rw.mworozi.mobile.net.FarmDto
import rw.mworozi.mobile.net.FarmRecordDto
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.NewBatchDto
import rw.mworozi.mobile.net.NewRecordDto
import rw.mworozi.mobile.net.SignInDto
import rw.mworozi.mobile.net.TwoStepDto
import rw.mworozi.mobile.net.VerifySignInDto
import rw.mworozi.mobile.net.MworoziSessionCookie
import rw.mworozi.mobile.platform.currentTimestampMillis
import rw.mworozi.mobile.platform.newIdentifier
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.clickable
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun SharedFarmerManagement(
    api: MworoziHttpApi,
    store: KeyValueStore,
    farmQueue: OfflineFarmQueue,
    onBack: () -> Unit,
    onContinueDraft: () -> Unit,
) {
    val json = rw.mworozi.mobile.net.MworoziJson
    val session = remember { MworoziSessionCookie(store) }
    val sync = remember { FarmOutboxSync(farmQueue, api, json) }
    val scope = rememberCoroutineScope()
    var signedIn by remember { mutableStateOf(session.read() != null) }
    var identifier by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var twoStep by remember { mutableStateOf<TwoStepDto?>(null) }
    var code by remember { mutableStateOf("") }
    var farms by remember { mutableStateOf<List<FarmDto>>(emptyList()) }
    var selectedFarm by remember { mutableStateOf<FarmDto?>(null) }
    // An open farm shows its dashboard first; its daily records are one tap away.
    var showRecords by remember { mutableStateOf(false) }
    var records by remember { mutableStateOf<List<FarmRecordDto>>(emptyList()) }
    var pending by remember { mutableStateOf<List<QueuedFarmAction>>(emptyList()) }
    var recordType by remember { mutableStateOf("MORTALITY") }
    var recordDate by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var house by remember { mutableStateOf("1") }
    var hatchery by remember { mutableStateOf("") }
    var chicks by remember { mutableStateOf("") }
    var placedOn by remember { mutableStateOf("") }
    var batchBreed by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }
    // Who is signed in (GET /auth/me); known once it has been read from the server or the copy on this phone.
    var me by remember { mutableStateOf<AuthMeDto?>(null) }
    var roleKnown by remember { mutableStateOf(false) }
    // Some farmers are also an anchor farmer for their association, with a second view of their area (web's
    // ViewSwitch). Empty when the signed-in person is not one.
    var anchorRoles by remember { mutableStateOf<List<AnchorRoleDto>>(emptyList()) }
    var anchorView by remember { mutableStateOf(false) }

    suspend fun loadFarms() {
        val result = cached(
            key = "farmer.farms",
            serializer = ListSerializer(FarmDto.serializer()),
            store = store,
            json = json,
        ) { api.farms() }
        farms = result.value
        message = result.warning
    }

    suspend fun loadRecords(farm: FarmDto) {
        val result = cached(
            key = "farmer.records.${farm.id}",
            serializer = ListSerializer(FarmRecordDto.serializer()),
            store = store,
            json = json,
        ) { api.farmRecords(farm.id) }
        records = result.value
        pending = farmQueue.forFarm(farm.id)
        if (result.fromCache) message = result.warning
    }

    LaunchedEffect(signedIn) {
        if (!signedIn) {
            me = null
            roleKnown = false
            return@LaunchedEffect
        }
        // Who is signed in decides the home: administrators get the admin screens, farmers their farms. The answer is
        // saved, so the right home opens offline too.
        roleKnown = false
        loading = true
        val who = try {
            loadSignedInPerson(api, store, json).value
        } catch (e: ResponseException) {
            if (e.response.status.value == 401) {
                // Signed in a moment ago but the server does not know the session: say so, rather than silently
                // showing the sign-in page again.
                val hadCookie = session.read() != null
                session.save(null)
                clearAdminCache(store)
                loading = false
                signedIn = false
                message = if (hadCookie) {
                    "Your session ended. Sign in again."
                } else {
                    "You signed in, but this phone did not receive the session from mworozi.rw. Sign in again."
                }
                return@LaunchedEffect
            }
            null
        } catch (e: IOException) {
            null
        } catch (e: SerializationException) {
            null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // An answer the app could not read: carry on with the copy saved on this phone, if any.
            null
        }
        me = who
        roleKnown = true
        if (who?.adminRole != null) {
            loading = false
            return@LaunchedEffect
        }
        try {
            anchorRoles = cached(
                key = "farmer.anchorRoles",
                serializer = ListSerializer(AnchorRoleDto.serializer()),
                store = store,
                json = json,
            ) { api.anchorRoles() }.value
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            // Not an anchor farmer, or offline with nothing saved yet: no second view, not an error worth showing.
        }
        run {
            loading = true
            try {
                loadFarms()
            } catch (e: ResponseException) {
                if (e.response.status.value == 401) {
                    session.save(null)
                    signedIn = false
                    message = "Your session ended. Sign in again to see your farms."
                } else {
                    message = e.message ?: "Could not load farms."
                }
            } catch (e: IOException) {
                message = e.message ?: "No connection and no farms are saved on this device yet."
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(selectedFarm?.id) {
        val farm = selectedFarm ?: return@LaunchedEffect
        loading = true
        try {
            loadRecords(farm)
        } catch (e: ResponseException) {
            if (e.response.status.value == 401) {
                session.save(null)
                signedIn = false
                selectedFarm = null
                message = "Your session ended. Sign in again to see farm records."
            } else {
                message = e.message ?: "Could not load this farm's records."
            }
        } catch (e: IOException) {
            message = e.message ?: "No connection and no records are saved for this farm."
        } finally {
            loading = false
        }
    }

    // Signed out: the sign-in page (the first page after the splash). Register goes to the farm registration.
    if (!signedIn) {
        SharedSignInPage(
            api = api,
            json = json,
            onSignedIn = { signedIn = true; message = "Signed in." },
            onRegister = onBack,
            onContinueDraft = onContinueDraft,
            message = message?.takeIf { it != "Signed in." && it != "Signed out." },
        )
        return
    }

    // Signed in: wait for who it is (from the server, or the copy saved on this phone).
    if (!roleKnown) {
        Box(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Color(0xFF0789CF))
        }
        return
    }

    // An administrator: the admin screens instead of the farms.
    val admin = me
    if (admin?.adminRole != null) {
        SharedAdminHome(
            api = api,
            store = store,
            json = json,
            me = admin,
            onMeChanged = { me = it },
            onSessionEnded = {
                session.save(null)
                clearAdminCache(store)
                signedIn = false
                message = "Your session ended. Sign in again."
            },
            onSignOut = {
                session.save(null)
                clearAdminCache(store)
                signedIn = false
                message = "Signed out."
            },
        )
        return
    }

    // An anchor farmer's second view: their association's area, instead of their own farms.
    val anchorRole = anchorRoles.firstOrNull()
    if (anchorView && anchorRole != null) {
        AnchorFarmerPortal(
            api = api,
            store = store,
            json = json,
            role = anchorRole,
            onSessionEnded = {
                session.save(null)
                clearAdminCache(store)
                signedIn = false
                anchorView = false
                message = "Your session ended. Sign in again."
            },
            onBack = { anchorView = false },
        )
        return
    }

    // An open farm: its dashboard (design D5…), with the daily records one tap away.
    val openFarm = selectedFarm
    if (openFarm != null && !showRecords) {
        androidx.compose.foundation.layout.Column(
            Modifier
                .fillMaxSize()
                .background(Color.White)
                .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.safeDrawing),
        ) {
            FarmViewSwitch(records = false, onDashboard = {}, onRecords = { showRecords = true })
            Box(Modifier.weight(1f).fillMaxWidth()) {
                FarmerDashboardScreen(
                    api = api,
                    store = store,
                    json = json,
                    farm = openFarm,
                    firstName = me?.firstName.orEmpty(),
                    onBack = { selectedFarm = null },
                    onSessionEnded = {
                        session.save(null)
                        clearAdminCache(store)
                        signedIn = false
                        selectedFarm = null
                        message = "Your session ended. Sign in again."
                    },
                )
            }
        }
        return
    }

    Scaffold { insets ->
        Column(
            modifier = Modifier.fillMaxWidth().padding(insets).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onBack) { Text("Back") }
                Text(if (selectedFarm == null) "My farms" else "Daily records", style = MaterialTheme.typography.headlineSmall)
            }
            message?.let { ManagementNotice(it) }
            if (selectedFarm == null) {
                Text("Your farms", style = MaterialTheme.typography.titleLarge)
                if (loading) CircularProgressIndicator()
                farms.forEach { farm ->
                    Card(
                        onClick = { selectedFarm = farm; showRecords = false },
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(farm.name, style = MaterialTheme.typography.titleMedium)
                            Text("${farm.category.orEmpty()} · ${farm.role.orEmpty()}")
                            Text(
                                farm.status ?: if (farm.approved) "APPROVED" else "PENDING",
                                color = if (farm.approved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                            )
                            farm.decisionNote?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
                if (farms.isEmpty() && !loading) Text("No farms are linked to this account yet.")
                if (anchorRoles.isNotEmpty()) {
                    OutlinedButton(onClick = { anchorView = true }) { Text("My anchor area") }
                }
                OutlinedButton(
                    onClick = {
                        session.save(null)
                        clearAdminCache(store)
                        signedIn = false
                        farms = emptyList()
                        message = "Signed out."
                    },
                ) { Text("Sign out") }
            } else {
                val farm = selectedFarm!!
                FarmViewSwitch(records = true, onDashboard = { showRecords = false }, onRecords = {})
                TextButtonRow(farm.name) { selectedFarm = null }
                Text(
                    if (farm.approved) "Farm management is available for this approved farm."
                    else "This farm is waiting for approval. You can view saved data but cannot send new records yet.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text("Recent records", style = MaterialTheme.typography.titleLarge)
                records.take(12).forEach { record ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(record.type, style = MaterialTheme.typography.titleSmall)
                            Text("${record.recordedOn} · ${record.quantity ?: "—"}")
                            record.note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
                pending.forEach { action ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(action.label, style = MaterialTheme.typography.titleSmall)
                            Text(action.lastError ?: action.status.name)
                        }
                    }
                }
                if (!farm.approved) {
                    OutlinedButton(onClick = { selectedFarm = null }) { Text("Choose another farm") }
                } else {
                    Text("Add a daily record", style = MaterialTheme.typography.titleLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("MORTALITY", "FEED", "WATER", "WEIGHT", "EGGS", "TEMPERATURE").forEach { type ->
                            FilterChip(recordType == type, onClick = { recordType = type }, label = { Text(type) })
                        }
                    }
                    OutlinedTextField(
                        value = recordDate,
                        onValueChange = { recordDate = it },
                        label = { Text("Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = quantity,
                        onValueChange = { quantity = it },
                        label = { Text(if (recordType == "MORTALITY") "Birds lost" else "Quantity") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Note (optional)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    formError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Button(
                        onClick = {
                            val amount = quantity.trim().replace(",", "").toDoubleOrNull()
                            formError = when {
                                !Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(recordDate) -> "Enter the date as YYYY-MM-DD."
                                amount == null || amount < 0 || amount.isNaN() || amount.isInfinite() -> "Enter a valid non-negative quantity."
                                recordType in setOf("MORTALITY", "EGGS") && amount % 1.0 != 0.0 -> "Enter a whole number."
                                note.length > 500 -> "Notes must be 500 characters or fewer."
                                else -> null
                            }
                            if (formError == null) {
                                scope.launch {
                                    loading = true
                                    try {
                                        val body = NewRecordDto(
                                            type = recordType,
                                            recordedOn = recordDate.trim(),
                                            quantity = amount,
                                            note = note.trim().ifBlank { null },
                                        )
                                        farmQueue.enqueue(
                                            QueuedFarmAction(
                                                id = newIdentifier(),
                                                farmId = farm.id,
                                                farmName = farm.name,
                                                type = FarmActionType.RECORD,
                                                label = "$recordType · $amount",
                                                payload = json.encodeToString(NewRecordDto.serializer(), body),
                                                createdAt = currentTimestampMillis(),
                                            ),
                                        )
                                        pending = farmQueue.forFarm(farm.id)
                                        sync.syncPending()
                                        pending = farmQueue.forFarm(farm.id)
                                        message = "Record saved on this device and will sync when connected."
                                        quantity = ""
                                        note = ""
                                    } catch (e: IllegalArgumentException) {
                                        formError = e.message ?: "The record could not be saved."
                                    } finally {
                                        loading = false
                                    }
                                }
                            }
                        },
                        enabled = farm.approved && !loading,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (loading) "Saving…" else "Save daily record")
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                loading = true
                                try {
                                    val sent = sync.syncPending()
                                    pending = farmQueue.forFarm(farm.id)
                                    message = if (sent > 0) "$sent farm entries synced." else "Saved entries are waiting for a connection."
                                } finally {
                                    loading = false
                                }
                            }
                        },
                        enabled = !loading && pending.any { it.status == RegistrationQueueStatus.PENDING },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Sync saved farm entries") }
                }
            }
        }
    }
}

@Composable
private fun ManagementNotice(text: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Text(text, modifier = Modifier.padding(12.dp))
    }
}

@Composable
private fun TextButtonRow(title: String, onBack: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onBack) { Text("Back to farms") }
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
    }
}

/** Dashboard or daily records, for the open farm. */
@Composable
private fun FarmViewSwitch(records: Boolean, onDashboard: () -> Unit, onRecords: () -> Unit) {
    Row(
        Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .background(Color(0xFFF4F4F5), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
            .padding(3.dp),
    ) {
        listOf(false to "Dashboard", true to "Daily records").forEach { (isRecords, label) ->
            val on = isRecords == records
            Box(
                Modifier
                    .background(if (on) Color.White else Color.Transparent, androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                    .clickable { if (isRecords) onRecords() else onDashboard() }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (on) Color(0xFF09090B) else Color(0xFF52525B))
            }
        }
    }
}
