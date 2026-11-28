package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import rw.mworozi.mobile.data.KeyValueStore
import rw.mworozi.mobile.data.OfflineRegistrationQueue
import rw.mworozi.mobile.data.OfflineFarmQueue
import rw.mworozi.mobile.data.RegistrationOutboxSync
import rw.mworozi.mobile.data.QueuedRegistrationItem
import rw.mworozi.mobile.data.RegistrationQueueStatus
import rw.mworozi.mobile.data.cached
import rw.mworozi.mobile.domain.RegistrationValidation
import rw.mworozi.mobile.net.AssociationDto
import rw.mworozi.mobile.net.AdminAreaDto
import rw.mworozi.mobile.net.CategoryDto
import rw.mworozi.mobile.net.MembershipDto
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.OptionDto
import rw.mworozi.mobile.net.OptionListDto
import rw.mworozi.mobile.net.PersonDto
import rw.mworozi.mobile.net.QuestionDto
import rw.mworozi.mobile.net.QueuedRegistration
import rw.mworozi.mobile.net.QueuedSite
import rw.mworozi.mobile.net.RoleDto
import rw.mworozi.mobile.platform.currentTimestampMillis
import rw.mworozi.mobile.platform.newIdentifier
import rw.mworozi.mobile.ui.theme.MworoziTheme

private enum class RegistrationStep(val title: String) {
    CATEGORY("Category and role"),
    PERSON("About you"),
    FARM("Farm or site"),
    REVIEW("Review and save"),
}

private data class SiteDraft(
    val id: String,
    val name: String = "",
    val village: AdminAreaDto? = null,
    val latitude: String = "",
    val longitude: String = "",
    val upi: String = "",
    val answers: Map<String, String> = emptyMap(),
)

@Composable
fun SharedRegistrationApp(
    api: MworoziHttpApi,
    registrations: OfflineRegistrationQueue,
    farmQueue: OfflineFarmQueue,
    store: KeyValueStore,
    onExit: (() -> Unit)? = null,
) {
    val json = remember {
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            encodeDefaults = true
        }
    }
    var step by remember { mutableStateOf<RegistrationStep?>(null) }
    var categories by remember { mutableStateOf<List<CategoryDto>>(emptyList()) }
    var category by remember { mutableStateOf<CategoryDto?>(null) }
    var role by remember { mutableStateOf<RoleDto?>(null) }
    var questions by remember { mutableStateOf<List<QuestionDto>>(emptyList()) }
    var associations by remember { mutableStateOf<List<AssociationDto>>(emptyList()) }
    var educationOptions by remember { mutableStateOf<List<OptionDto>>(emptyList()) }
    var queued by remember { mutableStateOf<List<QueuedRegistrationItem>>(emptyList()) }
    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var nationalId by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf<String?>(null) }
    var dateOfBirth by remember { mutableStateOf("") }
    var educationLevel by remember { mutableStateOf("") }
    var hasDisability by remember { mutableStateOf(false) }
    var isAssociationMember by remember { mutableStateOf(false) }
    var association by remember { mutableStateOf("") }
    var otherAssociation by remember { mutableStateOf("") }
    var memberId by remember { mutableStateOf("") }
    var rdbRegistered by remember { mutableStateOf(false) }
    var tin by remember { mutableStateOf("") }
    var sites by remember { mutableStateOf(listOf(SiteDraft(newIdentifier()))) }
    var declaration by remember { mutableStateOf(false) }
    // The app opens on sign-in (after the splash page); Register leads to the farm registration.
    var showManagement by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val outboxSync = remember { RegistrationOutboxSync(registrations, api, json) }

    suspend fun refreshOutbox() {
        queued = registrations.all()
    }

    LaunchedEffect(Unit) {
        refreshOutbox()
        if (queued.any { it.status == RegistrationQueueStatus.PENDING }) {
            outboxSync.syncPending()
            refreshOutbox()
        }
        try {
            val result = cached(
                key = "reference.categories",
                serializer = ListSerializer(CategoryDto.serializer()),
                store = store,
                json = json,
            ) { api.categories() }
            categories = result.value
            message = result.warning
        } catch (e: ResponseException) {
            message = e.message ?: "Could not load registration categories."
        } catch (e: IOException) {
            message = e.message ?: "Connect once to load registration categories for offline use."
        }
        try {
            val result = cached(
                key = "reference.options.education-levels",
                serializer = OptionListDto.serializer(),
                store = store,
                json = json,
            ) { api.options("education-levels") }
            educationOptions = result.value.options.orEmpty()
        } catch (_: ResponseException) {
            if (educationOptions.isEmpty()) message = "Could not load education choices. Connect before registering a farmer."
        } catch (_: IOException) {
            if (educationOptions.isEmpty()) message = "Connect once to load farmer education choices for offline use."
        }
    }

    // Sign-in and the farms are their own full screen: inside the scrolling column below, their own scrolling
    // column was measured with an endless height, which crashes the app on iOS.
    if (step == null && showManagement) {
        MworoziTheme {
            SharedFarmerManagement(api, store, farmQueue) { showManagement = false }
        }
        return
    }

    MworoziTheme {
        Scaffold { insets ->
            Column(
                modifier = Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("MWOROZI", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text("Farm registration", style = MaterialTheme.typography.headlineSmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${queued.count { it.status == RegistrationQueueStatus.PENDING }} saved offline")
                        onExit?.let { exit ->
                            TextButton(onClick = exit) { Text("Exit") }
                        }
                    }
                }

                if (step == null) {
                    Text(
                        "Register your farm in a few steps. Your progress is saved on this device before it is sent.",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    OutlinedButton(
                        onClick = { showManagement = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("My farms and records")
                    }
                    Button(
                        onClick = {
                            message = null
                            step = RegistrationStep.CATEGORY
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Start farm registration")
                    }
                    message?.let { NoticeCard(it) }
                    Text("Saved registrations", style = MaterialTheme.typography.titleLarge)
                    if (queued.isEmpty()) {
                        Text("No registrations saved on this phone yet.")
                    } else {
                        queued.forEach { item ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(item.displayName, style = MaterialTheme.typography.titleMedium)
                                    Text("${item.category} · ${item.role}")
                                    Text(item.lastError ?: item.status.name, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                busy = true
                                try {
                                    val result = outboxSync.syncPending()
                                    refreshOutbox()
                                    message = when {
                                        result.needsCheck > 0 -> "Some registrations may already be on the portal. Check before retrying."
                                        result.failed > 0 -> "Some registrations need corrections. Open each item to check its status."
                                        result.waiting > 0 -> "Still offline. Your registrations remain saved on this device."
                                        result.sent > 0 -> "Registrations sent successfully."
                                        else -> "There are no registrations waiting to send."
                                    }
                                } catch (e: IllegalStateException) {
                                    message = e.message ?: "Could not sync saved registrations."
                                } finally {
                                    busy = false
                                }
                            }
                        },
                        enabled = !busy && queued.any { it.status == RegistrationQueueStatus.PENDING },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (busy) "Syncing…" else "Sync saved registrations")
                    }
                } else {
                    val steps = RegistrationStep.entries
                    Text("Step ${steps.indexOf(step) + 1} of ${steps.size} · ${step?.title}")
                    LinearProgressIndicator(
                        progress = { (steps.indexOf(step) + 1).toFloat() / steps.size },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    message?.let { NoticeCard(it) }
                    when (step) {
                        RegistrationStep.CATEGORY -> CategoryStep(
                            categories = categories,
                            selectedCategory = category,
                            selectedRole = role,
                            onCategory = { selected ->
                                category = selected
                                role = null
                                questions = emptyList()
                                associations = emptyList()
                                message = null
                            },
                            onRole = { selected ->
                                role = selected
                                val chosenCategory = category
                                if (chosenCategory != null) {
                                    scope.launch {
                                        busy = true
                                        message = null
                                        try {
                                            val result = cached(
                                                key = "reference.questions.${chosenCategory.code}.${selected.code}",
                                                serializer = ListSerializer(QuestionDto.serializer()),
                                                store = store,
                                                json = json,
                                            ) { api.questions(chosenCategory.code, selected.code) }
                                            questions = result.value
                                            message = result.warning
                                        } catch (e: ResponseException) {
                                            message = e.message ?: "Could not load questions for this role."
                                        } catch (e: IOException) {
                                            message = e.message ?: "Connect once to load questions for this role."
                                        } finally {
                                            busy = false
                                        }
                                    }
                                }
                            },
                        )
                        RegistrationStep.PERSON -> PersonStep(
                            firstName, { firstName = it },
                            lastName, { lastName = it },
                            phone, { phone = it.filter { c -> c.isDigit() }.take(10) },
                            email, { email = it },
                            password, { password = it },
                            nationalId, { nationalId = it.filter { c -> c.isDigit() }.take(16) },
                            gender, { gender = it },
                            dateOfBirth, { dateOfBirth = it },
                            educationLevel, { educationLevel = it },
                            educationOptions,
                            hasDisability, { hasDisability = it },
                            isAssociationMember, { value ->
                                isAssociationMember = value
                                if (value && category != null) {
                                    scope.launch {
                                        val chosenCategory = category ?: return@launch
                                        try {
                                            val result = cached(
                                                key = "reference.associations.${chosenCategory.code}",
                                                serializer = ListSerializer(AssociationDto.serializer()),
                                                store = store,
                                                json = json,
                                            ) { api.associations(chosenCategory.code) }
                                            associations = result.value
                                            message = result.warning
                                        } catch (e: ResponseException) {
                                            message = e.message ?: "Could not load associations."
                                        } catch (e: IOException) {
                                            message = e.message ?: "Connect once to load association choices."
                                        }
                                    }
                                }
                            },
                            associations, association, { association = it },
                            otherAssociation, { otherAssociation = it },
                            memberId, { memberId = it },
                            rdbRegistered, { rdbRegistered = it },
                            tin, { tin = it },
                            isFarmer = role?.type == "FARMER",
                        )
                        RegistrationStep.FARM -> FarmStep(
                            api = api,
                            store = store,
                            json = json,
                            sites = sites,
                            onSites = { sites = it },
                            questions = questions,
                        )
                        RegistrationStep.REVIEW -> ReviewStep(
                            firstName = "$firstName $lastName".trim(),
                            category = category?.name.orEmpty(),
                            role = role?.title.orEmpty(),
                            sites = sites,
                            declaration = declaration,
                            onDeclaration = { declaration = it },
                        )
                        null -> Unit
                    }

                    message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                            onClick = {
                                message = null
                                step = when (step) {
                                    RegistrationStep.CATEGORY -> null
                                    RegistrationStep.PERSON -> RegistrationStep.CATEGORY
                                    RegistrationStep.FARM -> RegistrationStep.PERSON
                                    RegistrationStep.REVIEW -> RegistrationStep.FARM
                                    null -> null
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(if (step == RegistrationStep.CATEGORY) "Cancel" else "Back")
                        }
                        Button(
                            onClick = {
                                val current = step ?: return@Button
                                val problems = validateStep(
                                    current, category, role, firstName, lastName, phone, email, password,
                                    nationalId, gender, dateOfBirth, educationLevel, isAssociationMember,
                                    association, otherAssociation, rdbRegistered, tin,
                                    sites, questions, declaration,
                                )
                                if (problems.isNotEmpty()) {
                                    message = problems.joinToString("\n")
                                } else if (current == RegistrationStep.REVIEW) {
                                    scope.launch {
                                        busy = true
                                        try {
                                            val person = PersonDto(
                                                lastName = lastName.trim(),
                                                firstName = firstName.trim(),
                                                phone = RegistrationValidation.normalizePhone(phone) ?: phone.trim(),
                                                email = email.trim(),
                                                nationalId = nationalId.trim().ifBlank { null },
                                                gender = gender,
                                                dateOfBirth = dateOfBirth.trim().ifBlank { null },
                                                educationLevel = educationLevel.trim().ifBlank { null },
                                                hasDisability = if (role?.type == "FARMER") hasDisability else null,
                                                password = password,
                                            )
                                            val membership = MembershipDto(
                                                isAssociationMember = isAssociationMember,
                                                association = association.ifBlank { null },
                                                otherAssociationName = otherAssociation.ifBlank { null },
                                                associationMemberId = memberId.ifBlank { null },
                                                rdbRegistered = rdbRegistered,
                                                tin = tin.ifBlank { null },
                                            )
                                            val queuedRegistration = QueuedRegistration(
                                                category = category!!.code,
                                                role = role!!.code,
                                                person = person,
                                                membership = membership,
                                                sites = sites.map { site ->
                                                    QueuedSite(
                                                        name = site.name.trim(),
                                                        villageId = site.village?.id,
                                                        upi = site.upi.trim().ifBlank { null },
                                                        latitude = site.latitude.toDouble(),
                                                        longitude = site.longitude.toDouble(),
                                                        answers = buildAnswers(questions, site.answers),
                                                    )
                                                },
                                                declaration = true,
                                            )
                                            val now = currentTimestampMillis()
                                            val registrationId = newIdentifier()
                                            registrations.enqueue(
                                                QueuedRegistrationItem(
                                                    id = registrationId,
                                                    displayName = "${firstName.trim()} ${lastName.trim()}".trim(),
                                                    category = category!!.code,
                                                    role = role!!.code,
                                                    payload = json.encodeToString(QueuedRegistration.serializer(), queuedRegistration),
                                                    createdAt = now,
                                                ),
                                            )
                                            outboxSync.syncPending()
                                            queued = registrations.all()
                                            message = if (queued.firstOrNull { it.id == registrationId }?.status == RegistrationQueueStatus.SENT) {
                                                "Registration saved and sent."
                                            } else {
                                                "Registration saved on this device. It will sync when a connection is available."
                                            }
                                            step = null
                                            resetRegistration(
                                                onReset = {
                                                    category = null
                                                    role = null
                                                    questions = emptyList()
                                                    firstName = ""
                                                    lastName = ""
                                                    phone = ""
                                                    email = ""
                                                    password = ""
                                                    nationalId = ""
                                                    sites = listOf(SiteDraft(newIdentifier()))
                                                    declaration = false
                                                },
                                            )
                                        } catch (e: IllegalArgumentException) {
                                            message = e.message ?: "The registration could not be saved."
                                        } catch (e: IllegalStateException) {
                                            message = e.message ?: "The registration was saved but could not be sent."
                                        } finally {
                                            busy = false
                                        }
                                    }
                                } else {
                                    message = null
                                    step = when (current) {
                                        RegistrationStep.CATEGORY -> RegistrationStep.PERSON
                                        RegistrationStep.PERSON -> RegistrationStep.FARM
                                        RegistrationStep.FARM -> RegistrationStep.REVIEW
                                        RegistrationStep.REVIEW -> null
                                    }
                                }
                            },
                            enabled = !busy && (step != RegistrationStep.CATEGORY || !categories.isEmpty()),
                            modifier = Modifier.weight(1f),
                        ) {
                            if (busy) CircularProgressIndicator()
                            else Text(if (step == RegistrationStep.REVIEW) "Save offline" else "Continue")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryStep(
    categories: List<CategoryDto>,
    selectedCategory: CategoryDto?,
    selectedRole: RoleDto?,
    onCategory: (CategoryDto) -> Unit,
    onRole: (RoleDto) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Choose the type of farming, then your role.", style = MaterialTheme.typography.bodyLarge)
        categories.forEach { item ->
            SelectionCard(item.name, item.description, selectedCategory?.code == item.code) { onCategory(item) }
        }
        selectedCategory?.roles.orEmpty().forEach { item ->
            SelectionCard(item.title, item.description, selectedRole?.code == item.code) { onRole(item) }
        }
    }
}

@Composable
private fun PersonStep(
    firstName: String, onFirstName: (String) -> Unit,
    lastName: String, onLastName: (String) -> Unit,
    phone: String, onPhone: (String) -> Unit,
    email: String, onEmail: (String) -> Unit,
    password: String, onPassword: (String) -> Unit,
    nationalId: String, onNationalId: (String) -> Unit,
    gender: String?, onGender: (String?) -> Unit,
    dateOfBirth: String, onDateOfBirth: (String) -> Unit,
    educationLevel: String, onEducationLevel: (String) -> Unit,
    educationOptions: List<OptionDto>,
    hasDisability: Boolean, onDisability: (Boolean) -> Unit,
    isMember: Boolean, onMember: (Boolean) -> Unit,
    associations: List<AssociationDto>, association: String, onAssociation: (String) -> Unit,
    otherAssociation: String, onOtherAssociation: (String) -> Unit,
    memberId: String, onMemberId: (String) -> Unit,
    rdbRegistered: Boolean, onRdb: (Boolean) -> Unit,
    tin: String, onTin: (String) -> Unit,
    isFarmer: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Your details", style = MaterialTheme.typography.titleLarge)
        SharedField("First name", firstName, onFirstName)
        SharedField("Last name", lastName, onLastName)
        SharedField("Rwandan phone", phone, onPhone, KeyboardType.Phone)
        SharedField("Email", email, onEmail, KeyboardType.Email)
        SharedField("Password", password, onPassword, KeyboardType.Password, password = true)
        if (isFarmer) {
            SharedField("National ID (16 digits)", nationalId, onNationalId, KeyboardType.Number)
            Text("Gender")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("FEMALE", "MALE").forEach { value ->
                    FilterChip(gender == value, onClick = { onGender(value) }, label = { Text(value.lowercase().replaceFirstChar { it.uppercase() }) })
                }
            }
            SharedField("Date of birth (YYYY-MM-DD)", dateOfBirth, onDateOfBirth)
            if (educationOptions.isEmpty()) {
                SharedField("Education level", educationLevel, onEducationLevel)
            } else {
                Text("Education level")
                educationOptions.forEach { option ->
                    FilterChip(
                        selected = educationLevel == option.value,
                        onClick = { onEducationLevel(option.value) },
                        label = { Text(option.label) },
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(hasDisability, onCheckedChange = onDisability)
                Text("I have a disability")
            }
        }
        Text("Membership and business details", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(isMember, onCheckedChange = onMember)
            Text("I belong to an association")
        }
        if (isMember) {
            associations.forEach { item ->
                FilterChip(
                    selected = association == item.code,
                    onClick = { onAssociation(item.code) },
                    label = { Text(item.name) },
                )
            }
            SharedField("Other association name (if not listed)", otherAssociation, onOtherAssociation)
            SharedField("Association member ID", memberId, onMemberId)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(rdbRegistered, onCheckedChange = onRdb)
            Text("My business is registered with RDB")
        }
        if (rdbRegistered) SharedField("TIN", tin, onTin)
    }
}

@Composable
private fun FarmStep(
    api: MworoziHttpApi,
    store: KeyValueStore,
    json: Json,
    sites: List<SiteDraft>,
    onSites: (List<SiteDraft>) -> Unit,
    questions: List<QuestionDto>,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Farm and production sites", style = MaterialTheme.typography.titleLarge)
        sites.forEachIndexed { index, site ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(
                    Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Site ${index + 1}", style = MaterialTheme.typography.titleMedium)
                    SharedField(
                        "Farm/site name",
                        site.name,
                        onValue = { value -> onSites(sites.updated(index) { it.copy(name = value) }) },
                    )
                    key(site.id) {
                        VillagePicker(api, store, json, site.village) { value ->
                            onSites(sites.updated(index) { it.copy(village = value) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SharedField("Latitude", site.latitude, { value ->
                            onSites(sites.updated(index) { it.copy(latitude = value) })
                        }, KeyboardType.Decimal, Modifier.weight(1f))
                        SharedField("Longitude", site.longitude, { value ->
                            onSites(sites.updated(index) { it.copy(longitude = value) })
                        }, KeyboardType.Decimal, Modifier.weight(1f))
                    }
                    SharedField(
                        "UPI (optional)",
                        site.upi,
                        onValue = { value -> onSites(sites.updated(index) { it.copy(upi = value) }) },
                    )
                    val answers = answerElements(questions, site.answers)
                    questions.forEach { question ->
                        if (RegistrationValidation.isAsked(question, answers)) {
                            QuestionInput(question, site.answers[question.key].orEmpty()) { value ->
                                onSites(sites.updated(index) { draft ->
                                    draft.copy(answers = draft.answers + (question.key to value))
                                })
                            }
                        }
                    }
                    if (sites.size > 1) {
                        TextButton(onClick = { onSites(sites.filterIndexed { siteIndex, _ -> siteIndex != index }) }) {
                            Text("Remove site")
                        }
                    }
                }
            }
        }
        OutlinedButton(
            onClick = { onSites(sites + SiteDraft(newIdentifier())) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Add another site")
        }
    }
}

@Composable
private fun VillagePicker(
    api: MworoziHttpApi,
    store: KeyValueStore,
    json: Json,
    village: AdminAreaDto?,
    onVillage: (AdminAreaDto?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var path by remember { mutableStateOf<List<AdminAreaDto>>(emptyList()) }
    var options by remember { mutableStateOf<List<AdminAreaDto>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun loadChildren(parent: AdminAreaDto?) {
        scope.launch {
            loading = true
            error = null
            try {
                val result = if (parent == null) {
                    cached(
                        key = "reference.provinces",
                        serializer = ListSerializer(AdminAreaDto.serializer()),
                        store = store,
                        json = json,
                    ) { api.provinces() }
                } else {
                    cached(
                        key = "reference.children.${parent.id}",
                        serializer = ListSerializer(AdminAreaDto.serializer()),
                        store = store,
                        json = json,
                    ) { api.children(parent.id) }
                }
                options = result.value
                error = result.warning
            } catch (e: ResponseException) {
                options = emptyList()
                error = e.message ?: "Could not load villages."
            } catch (e: IOException) {
                options = emptyList()
                error = e.message ?: "Connect once to load village choices."
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        if (options.isEmpty()) loadChildren(null)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Village", style = MaterialTheme.typography.titleSmall)
        if (village != null) {
            SelectionCard(village.name, "Selected farm village", selected = true) {
                onVillage(village)
            }
            TextButton(
                onClick = {
                    onVillage(null)
                    path = emptyList()
                    loadChildren(null)
                },
            ) {
                Text("Choose a different village")
            }
        } else {
            if (path.isNotEmpty()) {
                Text(path.joinToString(" › ") { it.name }, style = MaterialTheme.typography.bodySmall)
                TextButton(
                    onClick = {
                        path = path.dropLast(1)
                        loadChildren(path.lastOrNull())
                    },
                ) {
                    Text("Back to previous area")
                }
            }
            if (loading) {
                CircularProgressIndicator()
            } else {
                options.forEach { area ->
                    OutlinedButton(
                        onClick = {
                            if (area.level.equals("VILLAGE", ignoreCase = true)) {
                                onVillage(area)
                            } else {
                                path = path + area
                                loadChildren(area)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(area.name)
                    }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun QuestionInput(question: QuestionDto, value: String, onValue: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(question.label + if (question.required) " *" else "", style = MaterialTheme.typography.titleSmall)
        val options = question.options.orEmpty()
        if (question.type == "choice" && options.isNotEmpty()) {
            options.forEach { option ->
                FilterChip(
                    selected = value == option.value,
                    onClick = { onValue(option.value) },
                    label = { Text(option.label) },
                )
            }
        } else {
            SharedField(
                question.placeholder ?: question.hint ?: if (question.type == "multi") "Enter values separated by commas" else question.label,
                value,
                onValue,
                if (question.type == "number") KeyboardType.Decimal else KeyboardType.Text,
            )
        }
    }
}

@Composable
private fun ReviewStep(
    firstName: String,
    category: String,
    role: String,
    sites: List<SiteDraft>,
    declaration: Boolean,
    onDeclaration: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Review your registration", style = MaterialTheme.typography.titleLarge)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(firstName, style = MaterialTheme.typography.titleMedium)
                Text("$category · $role")
                sites.forEachIndexed { index, site ->
                    Text("Site ${index + 1}: ${site.name}")
                    Text("Village: ${site.village?.name.orEmpty()}")
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(declaration, onCheckedChange = onDeclaration)
            Text("I confirm that the information is correct.")
        }
        Text("You can save this registration without internet. It will remain on this phone until it is sent.")
    }
}

@Composable
private fun SelectionCard(title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun SharedField(
    label: String,
    value: String,
    onValue: (String) -> Unit,
    keyboardType: KeyboardType = KeyboardType.Text,
    modifier: Modifier = Modifier.fillMaxWidth(),
    password: Boolean = false,
) {
    if (password) {
        PasswordTextField(value = value, onValueChange = onValue, label = label, modifier = modifier)
        return
    }
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = modifier,
    )
}

@Composable
private fun NoticeCard(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Text(message, modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

private fun validateStep(
    step: RegistrationStep,
    category: CategoryDto?,
    role: RoleDto?,
    firstName: String,
    lastName: String,
    phone: String,
    email: String,
    password: String,
    nationalId: String,
    gender: String?,
    dateOfBirth: String,
    educationLevel: String,
    isAssociationMember: Boolean,
    association: String,
    otherAssociation: String,
    rdbRegistered: Boolean,
    tin: String,
    sites: List<SiteDraft>,
    questions: List<QuestionDto>,
    declaration: Boolean,
): List<String> = when (step) {
    RegistrationStep.CATEGORY -> buildList {
        if (category == null) add("Choose a farming category.")
        if (role == null) add("Choose your role.")
    }
    RegistrationStep.PERSON -> buildList {
        if (firstName.isBlank()) add("Enter your first name.")
        if (lastName.isBlank()) add("Enter your last name.")
        RegistrationValidation.phoneProblem(phone)?.let(::add)
        RegistrationValidation.emailProblem(email)?.let(::add)
        RegistrationValidation.passwordProblem(password)?.let(::add)
        if (role?.type == "FARMER") {
            RegistrationValidation.nationalIdProblem(nationalId)?.let(::add)
            if (gender.isNullOrBlank()) add("Choose your gender.")
            RegistrationValidation.dateProblem(dateOfBirth)?.let(::add)
            if (educationLevel.isBlank()) add("Choose your education level.")
        }
        if (isAssociationMember && association.isBlank() && otherAssociation.isBlank()) {
            add("Choose your association or enter its name.")
        }
        if (rdbRegistered && tin.isBlank()) add("Enter your TIN.")
    }
    RegistrationStep.FARM -> buildList {
        if (sites.isEmpty()) add("Add at least one farm or production site.")
        sites.forEachIndexed { index, site ->
            val label = "Site ${index + 1}: "
            if (site.name.isBlank()) add("${label}enter the farm or site name.")
            if (site.village == null) add("${label}choose the farm's village.")
            val lat = site.latitude.toDoubleOrNull()
            val lng = site.longitude.toDoubleOrNull()
            if (lat == null || lat !in -90.0..90.0 || lng == null || lng !in -180.0..180.0) {
                add("${label}enter valid latitude and longitude.")
            }
            addAll(
                RegistrationValidation.answerProblems(questions, answerElements(questions, site.answers))
                    .map { "$label$it" },
            )
        }
    }
    RegistrationStep.REVIEW -> if (declaration) emptyList() else listOf("Confirm the declaration before saving.")
}

private fun answerElements(
    questions: List<QuestionDto>,
    answers: Map<String, String>,
): Map<String, JsonElement> = questions.mapNotNull { question ->
    val value = answers[question.key]?.trim().orEmpty()
    if (value.isEmpty()) return@mapNotNull null
    val answer = when (question.type) {
        "multi" -> JsonArray(value.split(',').map(String::trim).filter(String::isNotEmpty).map(::JsonPrimitive))
        "number" -> value.toDoubleOrNull()?.let(::JsonPrimitive) ?: JsonPrimitive(value)
        else -> JsonPrimitive(value)
    }
    question.key to answer
}.toMap()

private fun buildAnswers(questions: List<QuestionDto>, answers: Map<String, String>): JsonObject =
    buildJsonObject {
        answerElements(questions, answers).forEach { (key, value) -> put(key, value) }
    }

private fun List<SiteDraft>.updated(index: Int, transform: (SiteDraft) -> SiteDraft): List<SiteDraft> =
    mapIndexed { current, site -> if (current == index) transform(site) else site }

private fun resetRegistration(onReset: () -> Unit) = onReset()
