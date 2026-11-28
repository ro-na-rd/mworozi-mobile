package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import rw.mworozi.mobile.data.FarmActionType
import rw.mworozi.mobile.data.FarmOutboxSync
import rw.mworozi.mobile.data.KeyValueStore
import rw.mworozi.mobile.data.OfflineFarmQueue
import rw.mworozi.mobile.data.QueuedFarmAction
import rw.mworozi.mobile.data.RegistrationQueueStatus
import rw.mworozi.mobile.data.cached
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

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun SharedFarmerManagement(
    api: MworoziHttpApi,
    store: KeyValueStore,
    farmQueue: OfflineFarmQueue,
    onBack: () -> Unit,
) {
    val json = remember { Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true } }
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
        if (signedIn) {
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

    Scaffold { insets ->
        Column(
            modifier = Modifier.fillMaxWidth().padding(insets).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (signedIn) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onBack) { Text("Back") }
                    Text("Farmer management", style = MaterialTheme.typography.headlineSmall)
                }
            } else {
                // The first page after the splash, as on Android: sign in, or register.
                Text("Welcome back", style = MaterialTheme.typography.headlineMedium)
                Text("Sign in to mworozi Farmer Associations.", style = MaterialTheme.typography.bodyLarge)
            }
            message?.let { ManagementNotice(it) }
            if (!signedIn) {
                if (twoStep == null) {
                    OutlinedTextField(
                        value = identifier,
                        onValueChange = { identifier = it },
                        label = { Text("Email or phone") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    PasswordTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = "Password",
                    )
                } else {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it },
                        label = { Text("Verification code") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Button(
                    onClick = {
                        scope.launch {
                            loading = true
                            formError = null
                            try {
                                val pendingStep = twoStep
                                if (pendingStep == null) {
                                    val result = api.signIn(SignInDto(identifier.trim(), password))
                                    if (result.statusCode == 202) {
                                        twoStep = json.decodeFromString(TwoStepDto.serializer(), result.body)
                                        message = "Enter the code sent by ${twoStep?.method?.lowercase() ?: "email"}."
                                    } else {
                                        signedIn = true
                                        password = ""
                                        message = "Signed in."
                                    }
                                } else {
                                    api.verifySignIn(VerifySignInDto(pendingStep.token, code.trim()))
                                    twoStep = null
                                    code = ""
                                    password = ""
                                    signedIn = true
                                    message = "Signed in."
                                }
                            } catch (e: ResponseException) {
                                formError = e.message ?: "Sign-in failed. Check your details and try again."
                            } catch (e: IOException) {
                                formError = e.message ?: "No connection. Sign-in requires internet access."
                            } finally {
                                loading = false
                            }
                        }
                    },
                    enabled = !loading && if (twoStep == null) identifier.isNotBlank() && password.isNotBlank() else code.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (loading) CircularProgressIndicator() else Text(if (twoStep == null) "Sign in" else "Verify code")
                }
                formError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (twoStep == null) {
                    Text("New to mworozi?", style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Register") }
                }
            } else if (selectedFarm == null) {
                Text("Your farms", style = MaterialTheme.typography.titleLarge)
                if (loading) CircularProgressIndicator()
                farms.forEach { farm ->
                    Card(
                        onClick = { selectedFarm = farm },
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
                OutlinedButton(
                    onClick = {
                        session.save(null)
                        signedIn = false
                        farms = emptyList()
                        message = "Signed out."
                    },
                ) { Text("Sign out") }
            } else {
                val farm = selectedFarm!!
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
