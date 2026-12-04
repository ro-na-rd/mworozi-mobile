package rw.mworozi.mobile.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import rw.mworozi.mobile.i18n.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import rw.mworozi.mobile.data.KeyValueStore
import rw.mworozi.mobile.data.OfflineFarmQueue
import rw.mworozi.mobile.data.OfflineRegistrationQueue
import rw.mworozi.mobile.data.QueuedRegistrationItem
import rw.mworozi.mobile.data.RegistrationDraftRepository
import rw.mworozi.mobile.data.RegistrationOutboxSync
import rw.mworozi.mobile.data.RegistrationQueueStatus
import rw.mworozi.mobile.data.cached
import rw.mworozi.mobile.domain.QuestionGroups
import rw.mworozi.mobile.domain.RegistrationValidation
import rw.mworozi.mobile.net.AdminAreaDto
import rw.mworozi.mobile.net.AssociationDto
import rw.mworozi.mobile.net.CategoryDto
import rw.mworozi.mobile.net.DataManagerDto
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

/** The four steps. Their titles and lines depend on the role, so they are in stepTitle and stepLead. */
private enum class RegistrationStep { ROLE, ABOUT, SITES, REVIEW }

/** What one farm is called: a farm, an apiary, or a business site (as the web's unitFor). */
private data class SiteUnit(val one: String, val title: String, val many: String)

private fun siteUnit(f: RegistrationForm): SiteUnit = when {
    f.role != null && !f.isFarmer -> SiteUnit("site", "Site", "business sites")
    f.isApiary -> SiteUnit("apiary", "Apiary", "apiaries")
    else -> SiteUnit("farm", "Farm", "farms")
}

/** The step's title, as the web and the design word it. */
private fun stepTitle(f: RegistrationForm): String = when (f.step) {
    RegistrationStep.ROLE -> "What do you do?"
    RegistrationStep.ABOUT -> "About you"
    RegistrationStep.SITES -> if (f.role != null && !f.isFarmer) "Your business sites" else "Your ${siteUnit(f).many}"
    RegistrationStep.REVIEW -> "Review and submit"
}

/** The line under the step title, as the web and the design word it. */
private fun stepLead(f: RegistrationForm): String = when (f.step) {
    RegistrationStep.ROLE -> "Choose your category and your role in its value chain. This decides which questions we ask next."
    RegistrationStep.ABOUT ->
        "Association members are approved by their national association. If you are not a member, RAB (Rwanda Agriculture and Animal Resources Development Board) approves your registration."
    RegistrationStep.SITES -> "Add each ${siteUnit(f).one}: its location down to the village, then pin it on the map."
    RegistrationStep.REVIEW -> "Check your answers. Nothing is sent until you press Submit for approval."
}

/** The name field of a farm card, as the web's placeNameLabel. */
private fun placeNameLabel(f: RegistrationForm): String = when {
    f.role == null || f.isFarmer -> if (f.isApiary) "Apiary name" else "Farm name"
    else -> when (f.role?.code) {
        "hatchery" -> "Hatchery name"
        "feed" -> "Feed mill name"
        "importer" -> "Company name"
        "vet" -> "Practice or clinic name"
        "breeder" -> "Farm or business name"
        "slaughter" -> "Slaughterhouse name"
        "processor" -> "Processing facility name"
        else -> "Business name"
    }
}

/** The village levels, from the top down. Each one is chosen from the list of the level above. */
private const val NOT_LISTED = "__not_listed"

private val LEVELS = listOf("PROVINCE", "DISTRICT", "SECTOR", "CELL", "VILLAGE")
private val LEVEL_NAMES = mapOf(
    "PROVINCE" to "Province",
    "DISTRICT" to "District",
    "SECTOR" to "Sector",
    "CELL" to "Cell",
    "VILLAGE" to "Village",
)

/** The land title number, e.g. 4/03/02/05/1187. Optional: an empty UPI is fine. */
private val UPI = Regex("""\d/\d{2}/\d{2}/\d{2}/\d+""")

private fun upiOk(raw: String): Boolean = raw.isBlank() || UPI.matches(raw.trim())

/** Which production types each kind of poultry can have, as the design's poultry screens. */
private val POULTRY_PRODUCTIONS = mapOf(
    "chicks" to setOf("layer", "broiler", "dual", "indigenous"),
    "other-poultry" to setOf("turkey", "duck"),
)

/** Who a data manager is, as the web labels it. */
private val RELATIONSHIP_LABELS = listOf(
    "FAMILY" to "Family member",
    "HIRED_HELPER" to "Hired helper",
    "COOPERATIVE_ASSISTANT" to "Cooperative assistant",
    "OTHER" to "Other",
)

/** What a data manager can record, by category code (the same levels as the web's registration). */
private val DATA_MANAGER_ACCESS = mapOf(
    "poultry" to listOf(
        "DAILY_RECORDS" to "Daily records only",
        "DAILY_FEED_HEALTH" to "Daily records, feed and health",
        "ALL_RECORDS" to "All records, including sales",
    ),
    "apiculture" to listOf(
        "INSPECTIONS_AND_HARVESTS" to "Inspections and harvests",
        "INSPECTIONS" to "Inspections only",
        "HARVESTS" to "Harvests only",
        "VIEW_ONLY" to "View only",
    ),
)

private data class SiteDraft(
    val id: String,
    val name: String = "",
    /** The chosen area for each level, keyed by PROVINCE, DISTRICT, SECTOR, CELL and VILLAGE. */
    val areas: Map<String, AdminAreaDto> = emptyMap(),
    val latitude: String = "",
    val longitude: String = "",
    val upi: String = "",
    /** Answers as typed; a question with several answers keeps them separated by commas. */
    val answers: Map<String, String> = emptyMap(),
) {
    val village: AdminAreaDto? get() = areas["VILLAGE"]
}

/** A data manager added on the review step (poultry farmers and beekeepers). */
private data class HelperDraft(
    val id: String,
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val relationship: String = "HIRED_HELPER",
    val access: String = "",
    /** Positions in the sites list they record for. Empty: all of them. */
    val sites: Set<Int> = emptySet(),
)

/** Everything typed into the registration. A new instance starts a new registration. */
private class RegistrationForm {
    var step by mutableStateOf(RegistrationStep.ROLE)
    var category by mutableStateOf<CategoryDto?>(null)
    var role by mutableStateOf<RoleDto?>(null)
    var questions by mutableStateOf<List<QuestionDto>>(emptyList())
    var associations by mutableStateOf<List<AssociationDto>>(emptyList())
    var loadingAssociations by mutableStateOf(false)
    var firstName by mutableStateOf("")
    var lastName by mutableStateOf("")
    var phone by mutableStateOf("")
    var email by mutableStateOf("")
    var password by mutableStateOf("")
    var passwordAgain by mutableStateOf("")
    var nationalId by mutableStateOf("")
    var gender by mutableStateOf<String?>(null)
    var dateOfBirth by mutableStateOf("")
    var educationLevel by mutableStateOf("")
    var hasDisability by mutableStateOf<Boolean?>(null)
    var isMember by mutableStateOf<Boolean?>(null)
    var association by mutableStateOf("")
    var otherAssociation by mutableStateOf("")
    /** "My association is not listed": its name is asked instead (as the web). */
    var associationNotListed by mutableStateOf(false)
    var memberId by mutableStateOf("")
    var rdbRegistered by mutableStateOf<Boolean?>(null)
    var tin by mutableStateOf("")
    var sites by mutableStateOf(listOf(SiteDraft(newIdentifier())))
    var helpers by mutableStateOf<List<HelperDraft>>(emptyList())
    var declaration by mutableStateOf(false)

    val isFarmer: Boolean get() = role?.type == "FARMER"

    /** Poultry farmers and beekeepers can add data managers (as on the web). */
    val supportsDataManagers: Boolean get() = isFarmer && category?.code in DATA_MANAGER_ACCESS.keys

    val isApiary: Boolean get() = category?.code == "apiculture"

    val fullName: String get() = "${firstName.trim()} ${lastName.trim()}".trim()
}

/** What the confirmation shows once the registration is saved. */
private data class SubmittedSummary(
    val name: String,
    val category: String,
    val role: String,
    val sites: Int,
    val approver: String,
    val sent: Boolean,
    val reference: String?,
    val isMember: Boolean = false,
    val email: String = "",
    val unitOne: String = "farm",
    val unitMany: String = "farms",
)

/**
 * The farm registration, as the design's onboarding and the Android app: the flag and the logo at the top, then four
 * steps (what you do, about you, farms or sites, review), each with its number, title and a short line, and a bar with
 * Back and Next at the bottom. The result is saved on the phone first and sent when there is a connection.
 */
@Composable
fun SharedRegistrationApp(
    api: MworoziHttpApi,
    registrations: OfflineRegistrationQueue,
    farmQueue: OfflineFarmQueue,
    store: KeyValueStore,
    onExit: (() -> Unit)? = null,
) {
    val json = rw.mworozi.mobile.net.MworoziJson
    var form by remember { mutableStateOf(RegistrationForm()) }
    var categories by remember { mutableStateOf<List<CategoryDto>>(emptyList()) }
    var loadingCategories by remember { mutableStateOf(false) }
    var categoryError by remember { mutableStateOf<String?>(null) }
    var educationOptions by remember { mutableStateOf<List<OptionDto>>(emptyList()) }
    var queued by remember { mutableStateOf<List<QueuedRegistrationItem>>(emptyList()) }
    // The app opens on sign-in (after the splash page); Register there leads to this registration.
    var showManagement by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var problems by remember { mutableStateOf<List<String>>(emptyList()) }
    var submitted by remember { mutableStateOf<SubmittedSummary?>(null) }
    var savingDraft by remember { mutableStateOf(false) }
    var draftAccessOpen by remember { mutableStateOf(false) }
    var draftEmail by remember { mutableStateOf("") }
    var draftPassword by remember { mutableStateOf("") }
    var draftAccessBusy by remember { mutableStateOf(false) }
    var draftAccessError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val outboxSync = remember { RegistrationOutboxSync(registrations, api, json) }
    val draftRepository = remember { RegistrationDraftRepository(api, json) }

    suspend fun refreshOutbox() {
        queued = registrations.all()
    }

    fun loadCategories() {
        scope.launch {
            loadingCategories = true
            categoryError = null
            try {
                val result = cached(
                    key = "reference.categories",
                    serializer = ListSerializer(CategoryDto.serializer()),
                    store = store,
                    json = json,
                ) { api.categories() }
                categories = result.value
                notice = result.warning
            } catch (e: ResponseException) {
                categoryError = "Could not load the categories. Try again."
            } catch (e: IOException) {
                categoryError = "No connection. Connect once to load the categories for offline use."
            } finally {
                loadingCategories = false
            }
        }
    }

    fun loadQuestions(f: RegistrationForm, category: CategoryDto, role: RoleDto) {
        scope.launch {
            busy = true
            try {
                val result = cached(
                    key = "reference.questions.${category.code}.${role.code}",
                    serializer = ListSerializer(QuestionDto.serializer()),
                    store = store,
                    json = json,
                ) { api.questions(category.code, role.code) }
                if (f.role?.code == role.code && f.category?.code == category.code) f.questions = result.value
                result.warning?.let { notice = it }
            } catch (e: ResponseException) {
                problems = listOf("Could not load the questions for this role. Try again.")
            } catch (e: IOException) {
                problems = listOf("No connection. Connect once to load the questions for this role.")
            } finally {
                busy = false
            }
        }
    }

    fun loadAssociations(f: RegistrationForm) {
        val category = f.category ?: return
        scope.launch {
            f.loadingAssociations = true
            try {
                val result = cached(
                    key = "reference.associations.${category.code}",
                    serializer = ListSerializer(AssociationDto.serializer()),
                    store = store,
                    json = json,
                ) { api.associations(category.code) }
                if (f.category?.code == category.code) f.associations = result.value
                result.warning?.let { notice = it }
            } catch (e: ResponseException) {
                notice = "Could not load the associations. You can type the name of yours."
            } catch (e: IOException) {
                notice = "No connection. Connect once to load the associations, or type the name of yours."
            } finally {
                f.loadingAssociations = false
            }
        }
    }

    fun sendNow() {
        scope.launch {
            busy = true
            try {
                val result = outboxSync.syncPending()
                refreshOutbox()
                notice = when {
                    result.needsCheck > 0 -> "Some registrations may already be on the portal. Check before retrying."
                    result.failed > 0 -> "Some registrations need corrections. Check the status of each one."
                    result.waiting > 0 -> "Still offline. Your registrations stay saved on this phone."
                    result.sent > 0 -> "Registrations sent."
                    else -> "There are no registrations waiting to be sent."
                }
            } catch (e: IllegalStateException) {
                notice = e.message ?: "Could not send the saved registrations."
            } finally {
                busy = false
            }
        }
    }

    fun saveDraft() {
        val f = form
        val email = f.email.trim()
        val password = f.password
        if (email.isBlank() || password.isBlank()) {
            notice = "To save for later, enter your email on About you and choose a password on the last step."
            return
        }
        scope.launch {
            savingDraft = true
            notice = null
            try {
                draftRepository.save(sharedDraftData(f), email, password)
                notice = "Saved. Finish it later from this phone or mworozi.rw with the same email and password."
            } catch (e: CancellationException) {
                throw e
            } catch (e: ResponseException) {
                notice = "The server did not save this registration (error ${e.response.status.value}). Try again."
            } catch (e: IOException) {
                notice = "No connection. Save this registration again when the phone is online."
            } catch (e: Exception) {
                notice = "Could not save this registration: ${e.message ?: "try again"}"
            } finally {
                savingDraft = false
            }
        }
    }

    fun continueDraft() {
        if (draftEmail.isBlank() || draftPassword.isBlank()) {
            draftAccessError = "Enter the email and password you saved with."
            return
        }
        scope.launch {
            draftAccessBusy = true
            draftAccessError = null
            try {
                val data = draftRepository.open(draftEmail, draftPassword)
                if (data == null) {
                    draftAccessError = "No saved registration was found."
                    return@launch
                }
                var availableCategories = categories
                if (availableCategories.isEmpty()) {
                    availableCategories = cached(
                        key = "reference.categories",
                        serializer = ListSerializer(CategoryDto.serializer()),
                        store = store,
                        json = json,
                    ) { api.categories() }.value
                    categories = availableCategories
                }
                val restored = restoreSharedDraft(data, availableCategories)
                form = restored
                val category = restored.category
                val role = restored.role
                if (category != null && role != null) {
                    loadQuestions(restored, category, role)
                }
                if (restored.isMember == true) loadAssociations(restored)
                submitted = null
                problems = emptyList()
                notice = "Opened your saved registration."
                draftAccessOpen = false
                draftEmail = ""
                draftPassword = ""
            } catch (e: CancellationException) {
                throw e
            } catch (e: ResponseException) {
                draftAccessError = when (e.response.status.value) {
                    400, 401, 404 -> "No saved registration matches this email and password."
                    else -> "The server could not open this registration (error ${e.response.status.value}). Try again."
                }
            } catch (e: IOException) {
                draftAccessError = "No connection. Open the saved registration when the phone is online."
            } catch (e: Exception) {
                draftAccessError = "Could not open this registration: ${e.message ?: "try again"}"
            } finally {
                draftAccessBusy = false
            }
        }
    }

    fun startOver() {
        form = RegistrationForm()
        submitted = null
        problems = emptyList()
        notice = null
    }

    fun submit() {
        val f = form
        val found = RegistrationStep.entries.flatMap { validate(it, f) }.distinct()
        if (found.isNotEmpty()) {
            problems = found
            return
        }
        val category = f.category ?: return
        val role = f.role ?: return
        scope.launch {
            busy = true
            try {
                val farmer = f.isFarmer
                val member = f.isMember == true
                val rdb = f.rdbRegistered == true
                val queuedRegistration = QueuedRegistration(
                    category = category.code,
                    role = role.code,
                    person = PersonDto(
                        lastName = f.lastName.trim(),
                        firstName = f.firstName.trim(),
                        phone = RegistrationValidation.normalizePhone(f.phone) ?: f.phone.trim(),
                        email = f.email.trim(),
                        nationalId = if (farmer) f.nationalId.trim().ifBlank { null } else null,
                        gender = if (farmer) f.gender else null,
                        dateOfBirth = if (farmer) f.dateOfBirth.trim().ifBlank { null } else null,
                        educationLevel = if (farmer) f.educationLevel.trim().ifBlank { null } else null,
                        hasDisability = if (farmer) f.hasDisability else null,
                        password = f.password,
                    ),
                    membership = MembershipDto(
                        isAssociationMember = member,
                        association = if (member && !f.associationNotListed) f.association.ifBlank { null } else null,
                        otherAssociationName = if (member && f.associationNotListed) f.otherAssociation.trim().ifBlank { null } else null,
                        associationMemberId = if (member) f.memberId.trim().ifBlank { null } else null,
                        rdbRegistered = rdb,
                        tin = if (rdb) f.tin.filter { it.isDigit() }.ifBlank { null } else null,
                    ),
                    sites = f.sites.map { site ->
                        QueuedSite(
                            name = site.name.trim(),
                            villageId = site.village?.id,
                            upi = site.upi.trim().ifBlank { null },
                            latitude = site.latitude.trim().toDouble(),
                            longitude = site.longitude.trim().toDouble(),
                            answers = buildAnswers(f.questions, site.answers),
                        )
                    },
                    dataManagers = if (f.supportsDataManagers) {
                        f.helpers.map { h ->
                            DataManagerDto(
                                name = h.name.trim(),
                                phone = RegistrationValidation.normalizePhone(h.phone) ?: h.phone.trim(),
                                email = h.email.trim(),
                                relationship = h.relationship,
                                access = h.access,
                                sites = h.sites.sorted().ifEmpty { null },
                            )
                        }.ifEmpty { null }
                    } else {
                        null
                    },
                    declaration = true,
                )
                val registrationId = newIdentifier()
                registrations.enqueue(
                    QueuedRegistrationItem(
                        id = registrationId,
                        displayName = f.fullName,
                        category = category.code,
                        role = role.code,
                        payload = json.encodeToString(QueuedRegistration.serializer(), queuedRegistration),
                        createdAt = currentTimestampMillis(),
                    ),
                )
                // Saved: from here on it is on the phone, whatever happens while sending.
                try {
                    outboxSync.syncPending()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Stays in the outbox and is sent later.
                }
                refreshOutbox()
                val item = queued.firstOrNull { it.id == registrationId }
                // Refused by the server (the phone, email or national ID is already registered, or a detail is
                // wrong): it did not reach the association, so the reasons are shown here to correct and submit again,
                // instead of "submitted". Nothing is kept for it.
                if (item?.status == RegistrationQueueStatus.FAILED || item?.status == RegistrationQueueStatus.NEEDS_CHECK) {
                    registrations.remove(registrationId)
                    refreshOutbox()
                    problems = listOf("The registration was not accepted:") +
                        (item.lastError?.lines()?.filter { it.isNotBlank() }.orEmpty()
                            .ifEmpty { listOf("Check the details and try again.") })
                    return@launch
                }
                val approver = if (member && f.association.isNotBlank()) {
                    f.associations.firstOrNull { it.code == f.association }?.name ?: "your association"
                } else {
                    "RAB"
                }
                submitted = SubmittedSummary(
                    name = f.fullName,
                    category = category.name,
                    role = role.title,
                    sites = f.sites.size,
                    approver = approver,
                    sent = item?.status == RegistrationQueueStatus.SENT,
                    reference = item?.reference?.takeIf { it.isNotBlank() },
                    // An association that is not listed has no one to approve: RAB does.
                    isMember = member && f.association.isNotBlank(),
                    email = f.email.trim(),
                    unitOne = siteUnit(f).one,
                    unitMany = siteUnit(f).many,
                )
                problems = emptyList()
            } catch (e: IllegalArgumentException) {
                problems = listOf(e.message ?: "The registration could not be saved.")
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(Unit) {
        refreshOutbox()
        if (queued.any { it.status == RegistrationQueueStatus.PENDING }) {
            try {
                outboxSync.syncPending()
            } catch (e: IllegalStateException) {
                // Stays saved; shown as waiting.
            }
            refreshOutbox()
        }
        loadCategories()
        try {
            val result = cached(
                key = "reference.options.education-levels",
                serializer = OptionListDto.serializer(),
                store = store,
                json = json,
            ) { api.options("education-levels") }
            educationOptions = result.value.options.orEmpty()
        } catch (_: ResponseException) {
            // The education level can then be typed.
        } catch (_: IOException) {
            // The education level can then be typed.
        }
    }

    // Sign-in and the farms are their own full screen: inside a scrolling column, their own scrolling column was
    // measured with an endless height, which crashes the app on iOS.
    if (showManagement) {
        MworoziTheme {
            SharedFarmerManagement(
                api = api,
                store = store,
                farmQueue = farmQueue,
                onBack = { showManagement = false },
                onContinueDraft = {
                    showManagement = false
                    draftAccessOpen = true
                    draftAccessError = null
                },
            )
        }
        return
    }

    MworoziTheme {
        Column(Modifier.fillMaxSize().background(Color.White).windowInsetsPadding(WindowInsets.safeDrawing)) {
            RegHeader(
                onSignIn = {
                    problems = emptyList()
                    if (submitted != null) startOver()
                    showManagement = true
                },
                onExit = onExit,
                chip = form.category?.let { c -> listOfNotNull(c.name, form.role?.title).joinToString(" · ") },
            )
            val done = submitted
            if (done != null) {
                SubmittedPanel(
                    summary = done,
                    modifier = Modifier.weight(1f),
                    onSignIn = {
                        startOver()
                        showManagement = true
                    },
                    onAnother = ::startOver,
                )
            } else {
                RegistrationSteps(
                    form = form,
                    problems = problems,
                    notice = notice,
                    busy = busy,
                    draftSaving = savingDraft,
                    categories = categories,
                    loadingCategories = loadingCategories,
                    categoryError = categoryError,
                    educationOptions = educationOptions,
                    queued = queued,
                    api = api,
                    store = store,
                    json = json,
                    onRetryCategories = ::loadCategories,
                    onLoadQuestions = ::loadQuestions,
                    onLoadAssociations = ::loadAssociations,
                    onSendNow = ::sendNow,
                    onSaveDraft = ::saveDraft,
                    onProblems = { problems = it },
                    onSubmit = ::submit,
                )
            }
        }
        if (draftAccessOpen) {
            ContinueDraftDialog(
                email = draftEmail,
                onEmail = { draftEmail = it },
                password = draftPassword,
                onPassword = { draftPassword = it },
                busy = draftAccessBusy,
                error = draftAccessError,
                onContinue = ::continueDraft,
                onDismiss = {
                    draftAccessOpen = false
                    draftAccessError = null
                },
            )
        }
    }
}

/** The page of the current step, and the bar with Back and Next under it. */
@Composable
private fun ColumnScope.RegistrationSteps(
    form: RegistrationForm,
    problems: List<String>,
    notice: String?,
    busy: Boolean,
    draftSaving: Boolean,
    categories: List<CategoryDto>,
    loadingCategories: Boolean,
    categoryError: String?,
    educationOptions: List<OptionDto>,
    queued: List<QueuedRegistrationItem>,
    api: MworoziHttpApi,
    store: KeyValueStore,
    json: Json,
    onRetryCategories: () -> Unit,
    onLoadQuestions: (RegistrationForm, CategoryDto, RoleDto) -> Unit,
    onLoadAssociations: (RegistrationForm) -> Unit,
    onSendNow: () -> Unit,
    onSaveDraft: () -> Unit,
    onProblems: (List<String>) -> Unit,
    onSubmit: () -> Unit,
) {
    val f = form
    val scroll = rememberScrollState()
    LaunchedEffect(f, f.step) { scroll.scrollTo(0) }
    LaunchedEffect(problems) { if (problems.isNotEmpty()) scroll.animateScrollTo(0) }
    // The only scrolling column on the page: the steps below never scroll on their own.
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RegStepHeading(f.step.ordinal, RegistrationStep.entries.size, stepTitle(f), stepLead(f))
        RegProblems(problems)
        notice?.let { RegNotice(it) }
        // Each step slides in from the side it comes from (forward: right, back: left).
        AnimatedContent(
            targetState = f.step,
            transitionSpec = {
                val forward = targetState.ordinal > initialState.ordinal
                (slideInHorizontally(tween(260)) { if (forward) it / 5 else -it / 5 } + fadeIn(tween(260))) togetherWith
                    (slideOutHorizontally(tween(260)) { if (forward) -it / 5 else it / 5 } + fadeOut(tween(180)))
            },
            label = "step",
        ) { target ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when (target) {
                    RegistrationStep.ROLE -> RoleStep(
                        form = f,
                        categories = categories,
                        loading = loadingCategories,
                        error = categoryError,
                        onRetry = onRetryCategories,
                        onCategory = { chosen ->
                            if (f.category?.code != chosen.code) {
                                val kept = f.role?.let { r -> chosen.roles.orEmpty().firstOrNull { it.code == r.code } }
                                f.category = chosen
                                f.role = kept
                                f.questions = emptyList()
                                if (kept != null) onLoadQuestions(f, chosen, kept)
                                f.associations = emptyList()
                                f.association = ""
                                f.helpers = emptyList()
                                f.sites = f.sites.map { it.copy(answers = emptyMap()) }
                                onProblems(emptyList())
                                if (f.isMember == true) onLoadAssociations(f)
                            }
                        },
                        onRole = { chosen ->
                            val chosenCategory = f.category
                            if (chosenCategory != null && f.role?.code != chosen.code) {
                                f.role = chosen
                                f.questions = emptyList()
                                onProblems(emptyList())
                                onLoadQuestions(f, chosenCategory, chosen)
                            }
                        },
                        queued = queued,
                        busy = busy,
                        onSendNow = onSendNow,
                    )
                    RegistrationStep.ABOUT -> AboutStep(
                        form = f,
                        educationOptions = educationOptions,
                        onMember = { value ->
                            f.isMember = value
                            if (value && f.associations.isEmpty()) onLoadAssociations(f)
                        },
                    )
                    RegistrationStep.SITES -> SitesStep(form = f, api = api, store = store, json = json)
                    RegistrationStep.REVIEW -> ReviewStep(
                        form = f,
                        educationOptions = educationOptions,
                        onGoTo = { step ->
                            onProblems(emptyList())
                            f.step = step
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    RegBottomBar(
        first = f.step == RegistrationStep.ROLE,
        last = f.step == RegistrationStep.REVIEW,
        busy = busy || draftSaving,
        onBack = {
            onProblems(emptyList())
            RegistrationStep.entries.getOrNull(f.step.ordinal - 1)?.let { f.step = it }
        },
        onNext = {
            if (f.step == RegistrationStep.REVIEW) {
                onSubmit()
            } else {
                val found = validate(f.step, f)
                onProblems(found)
                if (found.isEmpty()) {
                    val next = RegistrationStep.entries[f.step.ordinal + 1]
                    if (next == RegistrationStep.ABOUT && f.isMember == true && f.associations.isEmpty()) onLoadAssociations(f)
                    f.step = next
                }
            }
        },
        onSaveLater = onSaveDraft,
    )
}

// ---- Step 1: what do you do ----

@Composable
private fun RoleStep(
    form: RegistrationForm,
    categories: List<CategoryDto>,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onCategory: (CategoryDto) -> Unit,
    onRole: (RoleDto) -> Unit,
    queued: List<QueuedRegistrationItem>,
    busy: Boolean,
    onSendNow: () -> Unit,
) {
    if (loading && categories.isEmpty()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(18.dp), color = RegBlue, strokeWidth = 2.dp)
            Text("Loading the categories…", fontSize = 13.sp, color = RegMuted, modifier = Modifier.padding(start = 10.dp))
        }
    }
    if (error != null && categories.isEmpty()) {
        Text(error, fontSize = 13.sp, color = RegError)
        RegSecondaryButton("Try again", onRetry)
    }

    if (categories.isNotEmpty()) {
        RegCard {
            RegCardHeading("Category", "You can add another later.")
            categories.forEach { category ->
                val selected = form.category?.code == category.code
                RegChoiceRow(
                    selected = selected,
                    title = category.name,
                    description = category.description,
                    icon = { RegCategoryGlyph(category.code, if (selected) RegBlue else RegBlueText) },
                    onClick = { onCategory(category) },
                )
            }
        }
    }

    val category = form.category
    val roles = category?.roles.orEmpty()
    if (category != null && roles.isNotEmpty()) {
        RegCard {
            RegCardHeading("Role", "Your role in the ${category.name.lowercase()} value chain.")
            roles.forEach { role ->
                RegChoiceRow(
                    selected = form.role?.code == role.code,
                    title = role.title,
                    description = role.description,
                    onClick = { onRole(role) },
                )
            }
        }
    }

    if (form.role != null) {
        RegCard {
            RegCardHeading("What you need")
            RegistrationValidation.whatYouNeed(category?.code).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("✓", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = RegBlue)
                    Text(line, fontSize = 13.sp, lineHeight = 18.sp, color = RegInk)
                }
            }
        }
    }

    if (queued.isNotEmpty()) OutboxCard(queued, busy, onSendNow)
}

/** The registrations kept on this phone, with their status, and Send now while some are waiting. */
@Composable
private fun OutboxCard(queued: List<QueuedRegistrationItem>, busy: Boolean, onSendNow: () -> Unit) {
    RegCard {
        RegCardHeading("Saved on this phone", "Registrations stay here until they reach the server.")
        queued.take(6).forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(item.displayName.ifBlank { "Registration" }, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = RegInk)
                    Text("${item.category} · ${item.role}", fontSize = 12.sp, color = RegMuted)
                    item.lastError?.takeIf { item.status != RegistrationQueueStatus.SENT }?.let {
                        Text(it, fontSize = 12.sp, lineHeight = 16.sp, color = RegMuted)
                    }
                }
                val (label, color) = when (item.status) {
                    RegistrationQueueStatus.SENT -> "Sent" to RegOkText
                    RegistrationQueueStatus.PENDING -> "Waiting" to Color(0xFFB45309)
                    RegistrationQueueStatus.SENDING -> "Sending" to RegBlueText
                    RegistrationQueueStatus.FAILED -> "Needs changes" to RegError
                    RegistrationQueueStatus.NEEDS_CHECK -> "Check portal" to RegError
                }
                Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = color)
            }
        }
        if (queued.any { it.status == RegistrationQueueStatus.PENDING }) {
            RegSecondaryButton(if (busy) "Sending…" else "Send now", onSendNow, Modifier.fillMaxWidth(), enabled = !busy)
        }
    }
}

// ---- Step 2: about you ----

@Composable
private fun AboutStep(form: RegistrationForm, educationOptions: List<OptionDto>, onMember: (Boolean) -> Unit) {
    // The order and wording of the web's About step and the design: membership, RDB, then the person.
    RegCard {
        RegCardHeading("Association member?", "Of an association.")
        RegYesNo("Are you a member of an association?", form.isMember, onMember)
        if (form.isMember == true) {
            var choosing by remember { mutableStateOf(false) }
            val chosen = when {
                form.associationNotListed -> "My association is not listed"
                else -> form.associations.firstOrNull { it.code == form.association }?.name.orEmpty()
            }
            RegSelectField(
                label = "Your association",
                value = chosen,
                placeholder = if (form.loadingAssociations && form.associations.isEmpty()) "Loading…" else "Choose",
                enabled = true,
                onClick = { choosing = true },
            )
            Text("It approves your registration.", fontSize = 12.sp, color = RegMuted)
            if (choosing) {
                RegChoiceDialog(
                    title = "Your association",
                    options = form.associations.map { it.code to it.name } + (NOT_LISTED to "My association is not listed"),
                    selected = if (form.associationNotListed) NOT_LISTED else form.association,
                    onPick = { code ->
                        form.associationNotListed = code == NOT_LISTED
                        form.association = if (code == NOT_LISTED) "" else code
                        if (code != NOT_LISTED) form.otherAssociation = ""
                        choosing = false
                    },
                    onDismiss = { choosing = false },
                )
            }
            if (form.associationNotListed) {
                RegField(
                    "Association name",
                    form.otherAssociation,
                    { form.otherAssociation = it },
                    placeholder = "e.g. Abahuzamugambi ba Gicumbi",
                )
            }
            RegField(
                "Member ID (optional)",
                form.memberId,
                { form.memberId = it },
                placeholder = "e.g. RPFA-0412",
                supporting = "On your membership card, if you have one.",
            )
        }
    }

    RegCard {
        RegCardHeading("Registered with RDB?", "Rwanda Development Board.")
        RegYesNo(
            if (form.isFarmer) "Is your farm registered with RDB?" else "Is your business registered with RDB?",
            form.rdbRegistered,
        ) { form.rdbRegistered = it }
        if (form.rdbRegistered == true) {
            RegField(
                "TIN",
                form.tin,
                { form.tin = it.filter { c -> c.isDigit() }.take(9) },
                keyboard = KeyboardType.Number,
                placeholder = "e.g. 102 345 671",
                supporting = "9 digits, from your RDB registration.",
            )
        }
    }

    RegCard {
        if (form.isFarmer) {
            RegField(
                "National ID",
                form.nationalId,
                { form.nationalId = it.filter { c -> c.isDigit() }.take(16) },
                keyboard = KeyboardType.Number,
                placeholder = "1 1990 8 0123456 0 12",
                supporting = "16 digits, as on your ID card.",
            )
        }
        RegCardHeading("Full name")
        RegField("Family name", form.lastName, { form.lastName = it }, placeholder = "e.g. Habimana")
        RegField("Given name(s)", form.firstName, { form.firstName = it }, placeholder = "e.g. Eric")
        if (form.isFarmer) {
            RegYesNoChoice("Gender", listOf("FEMALE" to "Female", "MALE" to "Male"), form.gender) { form.gender = it }
            RegDateOfBirth(form.dateOfBirth) { form.dateOfBirth = it }
            Text("As on your national ID. You must be at least 16 years old.", fontSize = 12.sp, color = RegMuted)
            RegistrationValidation.ageYears(form.dateOfBirth, currentTimestampMillis())?.let { age ->
                Text("Age: $age years", fontSize = 13.sp, color = RegMuted)
            }
            if (educationOptions.isEmpty()) {
                RegField("Highest level of education", form.educationLevel, { form.educationLevel = it })
            } else {
                Column {
                    RegLabel("Highest level of education")
                    educationOptions.forEach { option ->
                        RegRadioRow(form.educationLevel == option.value, option.label, option.hint) { form.educationLevel = option.value }
                    }
                }
            }
            RegCardHeading("Disability", "Used for inclusion statistics only.")
            RegYesNo("Do you live with a disability?", form.hasDisability) { form.hasDisability = it }
        }
        RegField(
            "Email",
            form.email,
            { form.email = it.trim() },
            keyboard = KeyboardType.Email,
            placeholder = "name@example.com",
            supporting = "You sign in with it. Your sign-in codes and approval come here.",
        )
        RegField(
            "Phone number",
            form.phone,
            { form.phone = it.filter { c -> c.isDigit() }.take(10) },
            keyboard = KeyboardType.Phone,
            placeholder = "07X XXX XXXX",
        )
    }
}

/** Two or more side-by-side choices, as the web's toggle buttons (Female / Male). */
@Composable
private fun RegYesNoChoice(label: String, options: List<Pair<String, String>>, value: String?, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        RegLabel(label)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (code, text) ->
                val on = value == code
                val shape = RoundedCornerShape(8.dp)
                Box(
                    Modifier
                        .weight(1f)
                        .background(if (on) RegBlue.copy(alpha = 0.08f) else Color.White, shape)
                        .border(if (on) 2.dp else 1.dp, if (on) RegBlue else RegLine, shape)
                        .toggleable(value = on, role = Role.RadioButton) { onChange(code) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(text, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (on) RegBlueText else RegInk) }
            }
        }
    }
}

// ---- Step 3: farms or sites ----

@Composable
private fun SitesStep(form: RegistrationForm, api: MworoziHttpApi, store: KeyValueStore, json: Json) {
    val scope = rememberCoroutineScope()
    var openSelect by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var mapSiteId by remember { mutableStateOf<String?>(null) }
    var mapOutline by remember { mutableStateOf<List<List<GeoCoordinate>>>(emptyList()) }
    var mapOutlineLoading by remember { mutableStateOf(false) }
    var mapOutlineMessage by remember { mutableStateOf<String?>(null) }
    var locationMessage by remember { mutableStateOf<String?>(null) }
    var options by remember { mutableStateOf<List<AdminAreaDto>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun updateSite(index: Int, change: (SiteDraft) -> SiteDraft) {
        form.sites = form.sites.mapIndexed { i, site -> if (i == index) change(site) else site }
    }

    // The provinces are loaded as soon as this step opens, so the first list opens at once.
    LaunchedEffect(Unit) {
        runCatching {
            cached(key = "reference.provinces", serializer = ListSerializer(AdminAreaDto.serializer()), store = store, json = json) { api.provinces() }
        }
    }

    fun open(siteIndex: Int, level: String) {
        val site = form.sites.getOrNull(siteIndex) ?: return
        val levelIndex = LEVELS.indexOf(level)
        val parent = LEVELS.getOrNull(levelIndex - 1)?.let { site.areas[it] }
        if (levelIndex > 0 && parent == null) return
        val request = siteIndex to level
        openSelect = request
        error = null
        // The copy on the phone opens at once; the server's answer replaces it when it comes.
        val key = if (parent == null) "reference.provinces" else "reference.children.${parent.id}"
        val saved = store.getString(key)?.let { runCatching { json.decodeFromString(ListSerializer(AdminAreaDto.serializer()), it) }.getOrNull() }
        options = saved.orEmpty()
        loading = saved == null
        scope.launch {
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
                if (openSelect == request) {
                    options = result.value
                    error = if (saved != null) null else result.warning
                }
            } catch (e: ResponseException) {
                if (openSelect == request && saved == null) error = "Could not load the areas. Try again."
            } catch (e: IOException) {
                if (openSelect == request && saved == null) error = "No connection. Connect once to load the areas for offline use."
            } finally {
                if (openSelect == request) loading = false
            }
        }
    }

    form.sites.forEachIndexed { index, site ->
        key(site.id) {
            SiteCard(
                form = form,
                index = index,
                site = site,
                onChange = { change -> updateSite(index, change) },
                onOpenSelect = { level -> open(index, level) },
                onRemove = {
                    form.sites = form.sites.filterIndexed { i, _ -> i != index }
                    if (mapSiteId == site.id) mapSiteId = null
                    // Data managers keep pointing at the same sites.
                    form.helpers = form.helpers.map { h ->
                        h.copy(sites = h.sites.filter { it != index }.map { if (it > index) it - 1 else it }.toSet())
                    }
                },
                onPin = {
                    locationMessage = null
                    mapOutline = emptyList()
                    mapOutlineMessage = null
                    mapOutlineLoading = site.village != null
                    mapSiteId = site.id
                    site.village?.let { village ->
                        scope.launch {
                            try {
                                mapOutline = geoJsonOutline(api.boundary(village.id))
                            } catch (e: ResponseException) {
                                mapOutline = emptyList()
                                mapOutlineMessage = "Village outline could not be loaded (HTTP ${e.response.status.value}). You can still pin the site."
                            } catch (e: IOException) {
                                mapOutline = emptyList()
                                mapOutlineMessage = "The village outline is unavailable offline. You can still pin the site."
                            } catch (e: SerializationException) {
                                mapOutline = emptyList()
                                mapOutlineMessage = "The server returned a village outline the app could not read."
                            } finally {
                                mapOutlineLoading = false
                            }
                        }
                    }
                },
            )
        }
    }
    locationMessage?.let { Text(it, fontSize = 12.sp, color = RegMuted) }
    RegSecondaryButton(
        "+ Add another ${siteUnit(form).one}",
        { form.sites = form.sites + SiteDraft(newIdentifier()) },
        Modifier.fillMaxWidth(),
    )

    openSelect?.let { (siteIndex, level) ->
        RegAreaDialog(
            title = LEVEL_NAMES.getValue(level),
            options = options,
            loading = loading,
            error = error,
            onPick = { area ->
                val levelIndex = LEVELS.indexOf(level)
                updateSite(siteIndex) { s ->
                    // Changing a level clears the levels below it.
                    s.copy(areas = s.areas.filterKeys { LEVELS.indexOf(it) < levelIndex } + (level to area))
                }
                openSelect = null
                // The next level's list is loaded now, so it opens at once.
                if (level != LEVELS.last()) {
                    scope.launch {
                        runCatching {
                            cached(
                                key = "reference.children.${area.id}",
                                serializer = ListSerializer(AdminAreaDto.serializer()),
                                store = store,
                                json = json,
                            ) { api.children(area.id) }
                        }
                    }
                }
            },
            onDismiss = { openSelect = null },
        )
    }

    val pinSite = mapSiteId?.let { id -> form.sites.firstOrNull { it.id == id } }
    pinSite?.let { site ->
        MapPinPickerDialog(
            startLatitude = site.latitude.toDoubleOrNull(),
            startLongitude = site.longitude.toDoubleOrNull(),
            outline = mapOutline,
            infoMessage = if (mapOutlineLoading) "Loading the village outline…" else mapOutlineMessage,
            onDismiss = { mapSiteId = null },
            onConfirm = { latitude, longitude ->
                val siteIndex = form.sites.indexOfFirst { it.id == site.id }
                if (siteIndex >= 0) {
                    updateSite(siteIndex) {
                        it.copy(latitude = latitude.toString(), longitude = longitude.toString())
                    }
                    mapSiteId = null
                    scope.launch {
                        try {
                            val match = api.locate(latitude, longitude)
                            val path = match.path.orEmpty()
                            val village = path.lastOrNull { it.level == "VILLAGE" }
                            val currentSiteIndex = form.sites.indexOfFirst { it.id == site.id }
                            val chosenVillage = form.sites.getOrNull(currentSiteIndex)?.village
                            if (currentSiteIndex >= 0) {
                                updateSite(currentSiteIndex) { current ->
                                    if (current.village != null || village == null) current
                                    else current.copy(
                                        areas = current.areas + path.mapNotNull { area ->
                                            area.level?.let { it to area }
                                        },
                                    )
                                }
                            }
                            val resultMessage = when {
                                village == null -> "No village was found for this pin. Choose the village manually."
                                chosenVillage != null && chosenVillage.id != village.id ->
                                    "This pin is in ${village.name}, but ${chosenVillage.name} is selected. Check the pin or village."
                                chosenVillage != null && match.exact -> "Pin is within ${chosenVillage.name}."
                                chosenVillage != null -> "The pin is near ${village.name}; ${chosenVillage.name} remains selected. Check the location."
                                match.exact -> "Village: ${village.name}"
                                else -> "Nearest village: ${village.name}. Check that it is right."
                            }
                            if (mapSiteId == null) locationMessage = resultMessage
                        } catch (e: ResponseException) {
                            if (mapSiteId == null) {
                                locationMessage = "The pin is saved, but the village could not be checked (HTTP ${e.response.status.value})."
                            }
                        } catch (e: IOException) {
                            if (mapSiteId == null) locationMessage = "The pin is saved. The village will be checked when the phone is online."
                        } catch (e: SerializationException) {
                            if (mapSiteId == null) locationMessage = "The pin is saved, but the server returned location data the app could not read."
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun SiteCard(
    form: RegistrationForm,
    index: Int,
    site: SiteDraft,
    onChange: ((SiteDraft) -> SiteDraft) -> Unit,
    onOpenSelect: (String) -> Unit,
    onRemove: () -> Unit,
    onPin: () -> Unit,
) {
    RegCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(22.dp).background(Color(0xFFF4F4F5), RoundedCornerShape(5.dp)).border(1.dp, RegLine, RoundedCornerShape(5.dp)),
                contentAlignment = Alignment.Center,
            ) { Text("${index + 1}", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color(0xFF3F3F46)) }
            Text(
                site.name.ifBlank { "${siteUnit(form).title} ${index + 1}" },
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = RegInk,
                modifier = Modifier.weight(1f).padding(start = 10.dp),
            )
            if (form.sites.size > 1) {
                TextButton(onClick = onRemove) { Text("Remove", fontSize = 13.sp, color = RegError) }
            }
        }
        RegField(
            placeNameLabel(form),
            site.name,
            { v -> onChange { it.copy(name = v) } },
            placeholder = when {
                form.role != null && !form.isFarmer -> null
                form.isApiary -> "e.g. Rwiri apiary"
                else -> "e.g. Byumba Broiler Farm"
            },
        )

        RegCardHeading("Location", "Down to the village, then pin it.")
        LEVELS.forEachIndexed { i, level ->
            val parent = LEVELS.getOrNull(i - 1)
            val enabled = parent == null || site.areas[parent] != null
            RegSelectField(
                label = LEVEL_NAMES.getValue(level),
                value = site.areas[level]?.name.orEmpty(),
                placeholder = if (enabled) "Choose" else "${LEVEL_NAMES.getValue(parent!!)} first",
                enabled = enabled,
                onClick = { onOpenSelect(level) },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // Plain keyboard: the decimal pad on iPhone has no minus sign, and latitudes in Rwanda are negative.
            RegField(
                "Latitude",
                site.latitude,
                { v -> onChange { it.copy(latitude = v.trim()) } },
                modifier = Modifier.weight(1f),
                placeholder = "-1.944000",
            )
            RegField(
                "Longitude",
                site.longitude,
                { v -> onChange { it.copy(longitude = v.trim()) } },
                modifier = Modifier.weight(1f),
                placeholder = "30.061900",
            )
        }
        RegSecondaryButton(
            "Pin on map",
            onPin,
            Modifier.fillMaxWidth(),
            enabled = site.village != null || site.latitude.toDoubleOrNull() != null,
        )
        Text("Pin the exact spot or enter coordinates from a GPS device, in decimal degrees.", fontSize = 12.sp, color = RegMuted)
        site.village?.centre?.let { centre ->
            RegSecondaryButton(
                "Use the centre of ${site.village?.name}",
                { onChange { it.copy(latitude = centre.lat.toString(), longitude = centre.lng.toString()) } },
                Modifier.fillMaxWidth(),
            )
        }

        val answers = answerElements(form.questions, site.answers)
        form.questions.filter { RegistrationValidation.isAsked(it, answers) }.forEach { question ->
            // Poultry: chicks are chicken types only; other poultry is turkeys and ducks (as the design).
            val allowed = POULTRY_PRODUCTIONS[site.answers["poultryType"]]
            val shown = if (question.key == "productions" && allowed != null) {
                question.copy(options = question.options.orEmpty().filter { it.value in allowed })
            } else {
                question
            }
            QuestionInput(shown, site.answers[question.key].orEmpty()) { value ->
                onChange { draft ->
                    var next = draft.answers + (question.key to value)
                    if (question.key == "poultryType") {
                        // Drop productions that no longer fit the new poultry type.
                        val fits = POULTRY_PRODUCTIONS[value]
                        val current = next["productions"].orEmpty().split(',').map(String::trim).filter(String::isNotEmpty)
                        if (fits != null && current.any { it !in fits }) {
                            next = next + ("productions" to current.filter { it in fits }.joinToString(","))
                        }
                    }
                    draft.copy(answers = next)
                }
            }
        }

        regPigOccupancy(answers)?.let { Text("Occupancy now: $it%", fontSize = 12.sp, color = RegMuted) }
        regFarmSummary(form.category?.code, answers)?.let {
            Text(it, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = RegBlueText)
        }

        val upiGood = upiOk(site.upi)
        RegField(
            "Land UPI (optional)",
            site.upi,
            { v -> onChange { it.copy(upi = v) } },
            placeholder = "e.g. 4/03/02/05/1187",
            supporting = if (upiGood) "From the land title, if registered." else "A UPI looks like 4/03/02/05/1187.",
            isError = !upiGood,
        )
    }
}

@Composable
private fun QuestionInput(question: QuestionDto, value: String, onValue: (String) -> Unit) {
    // A grouped question carries its group, as the design and the web show it ("Layers · Number of poultry houses").
    val base = rw.mworozi.mobile.domain.QuestionGroups.fullLabel(question)
    val label = if (question.required) base else "$base (optional)"
    val options = question.options.orEmpty()
    when {
        question.type == "choice" && options.isNotEmpty() -> Column {
            RegLabel(label)
            question.hint?.let { Text(it, fontSize = 12.sp, color = RegMuted) }
            options.forEach { option ->
                RegRadioRow(value == option.value, option.label, option.hint) { onValue(option.value) }
            }
        }
        question.type == "multi" && options.isNotEmpty() -> Column {
            RegLabel(label)
            question.hint?.let { Text(it, fontSize = 12.sp, color = RegMuted) }
            val chosen = value.split(',').map(String::trim).filter(String::isNotEmpty)
            options.forEach { option ->
                val on = option.value in chosen
                RegCheckRow(on, option.label) {
                    val next = if (on) chosen - option.value else chosen + option.value
                    onValue(next.joinToString(","))
                }
            }
        }
        question.type == "number" -> {
            val notWhole = value.isNotBlank() && value.replace(Regex("[\\s,]"), "").toLongOrNull() == null
            RegField(
                label,
                value,
                onValue,
                keyboard = KeyboardType.Number,
                placeholder = question.placeholder,
                supporting = if (notWhole) "Enter a whole number, for example 120." else question.hint,
                isError = notWhole,
            )
        }
        else -> RegField(
            label,
            value,
            onValue,
            placeholder = question.placeholder ?: if (question.type == "multi") "Separate answers with commas" else null,
            supporting = question.hint,
        )
    }
}

// ---- Step 4: review and submit ----

@Composable
private fun ReviewStep(form: RegistrationForm, educationOptions: List<OptionDto>, onGoTo: (RegistrationStep) -> Unit) {
    val yesNo: (Boolean?) -> String = { when (it) { true -> "Yes"; false -> "No"; null -> "—" } }
    val associationName = form.associations.firstOrNull { it.code == form.association }?.name
        ?: form.otherAssociation.trim().ifBlank { null }
    val approver = when (form.isMember) {
        true -> associationName ?: "your association"
        false -> "RAB"
        null -> "—"
    }
    ReviewSection(
        "Category and role",
        onEdit = { onGoTo(RegistrationStep.ROLE) },
        rows = listOf(
            "Category" to form.category?.name.orEmpty(),
            "Role" to form.role?.title.orEmpty(),
            "Approved by" to approver,
        ),
    )

    ReviewSection(
        "About you",
        onEdit = { onGoTo(RegistrationStep.ABOUT) },
        rows = buildList {
            add("Name" to listOf(form.lastName.trim(), form.firstName.trim()).filter { it.isNotEmpty() }.joinToString(" "))
            if (form.isFarmer) {
                add("National ID" to form.nationalId)
                add("Gender" to form.gender.orEmpty().lowercase().replaceFirstChar { it.uppercase() })
                add("Date of birth" to form.dateOfBirth)
                add("Education" to (educationOptions.firstOrNull { it.value == form.educationLevel }?.label ?: form.educationLevel))
                add("Disability" to yesNo(form.hasDisability))
            }
            add("Phone" to form.phone)
            add("Email" to form.email)
            add(
                "Association" to if (form.isMember == true) {
                    listOfNotNull(associationName, form.memberId.trim().ifBlank { null }?.let { "member $it" }).joinToString(" · ")
                } else {
                    yesNo(form.isMember)
                },
            )
            add("RDB registration" to if (form.rdbRegistered == true) "Yes · TIN ${form.tin}" else yesNo(form.rdbRegistered))
        },
    )

    val unit = siteUnit(form)
    form.sites.forEachIndexed { i, site ->
        val answers = answerElements(form.questions, site.answers)
        ReviewSection(
            site.name.ifBlank { "${unit.title} ${i + 1}" },
            onEdit = { onGoTo(RegistrationStep.SITES) },
            rows = buildList {
                val area = { level: String -> site.areas[level]?.name }
                add(
                    "Location" to listOfNotNull(area("VILLAGE"), area("CELL"), area("SECTOR"), area("DISTRICT")?.let { "$it District" })
                        .joinToString(", "),
                )
                add("GPS" to if (site.latitude.isNotBlank() && site.longitude.isNotBlank()) "${site.latitude}, ${site.longitude}" else "")
                form.questions.filter { RegistrationValidation.isAsked(it, answers) }.forEach { q ->
                    add(QuestionGroups.fullLabel(q) to QuestionGroups.answerText(q, answers[q.key]))
                }
                add("Land UPI" to site.upi.trim())
            },
        )
    }

    if (form.supportsDataManagers) DataManagers(form)

    // The password is chosen here, as on the web: with the email, it is how the person signs in.
    RegCard {
        RegCardHeading(
            "Choose a password",
            "Sign in with ${form.email.trim().ifBlank { "your email" }} and this password to follow your registration while it is reviewed, and to use mworozi once it is approved.",
        )
        RegField(
            "Password",
            form.password,
            { form.password = it },
            password = true,
            supporting = "At least 12 characters, with letters and a number. Does not contain your name.",
        )
        RegField("Type it again", form.passwordAgain, { form.passwordAgain = it }, password = true)
    }

    val declarationShape = RoundedCornerShape(10.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color.White, declarationShape)
            .border(1.dp, if (form.declaration) RegBlue.copy(alpha = 0.4f) else RegLine, declarationShape)
            .toggleable(value = form.declaration, role = Role.Checkbox) { form.declaration = it }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = form.declaration, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = RegBlue))
        Text(
            "I confirm this information is correct, and agree that it is processed under mworozi’s privacy notice to deliver services to me.",
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = Color(0xFF3F3F46),
            modifier = Modifier.padding(start = 10.dp),
        )
    }
    Text(
        "Saved on this phone first, and sent as soon as there is a connection.",
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = RegMuted,
    )
}

/** One block of the review: a title with Change, then each answer under its name. */
@Composable
private fun ReviewSection(title: String, onEdit: () -> Unit, rows: List<Pair<String, String>>) {
    RegCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = RegInk, modifier = Modifier.weight(1f))
            TextButton(onClick = onEdit) { Text("Change", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = RegBlue) }
        }
        rows.forEach { (name, value) ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name, fontSize = 12.sp, color = RegMuted)
                Text(value.ifBlank { "—" }, fontSize = 14.sp, lineHeight = 20.sp, color = RegInk)
            }
        }
    }
}

/** Data managers (poultry farmers and beekeepers): people who record for the farmer. */
@Composable
private fun DataManagers(form: RegistrationForm) {
    fun update(index: Int, change: (HelperDraft) -> HelperDraft) {
        form.helpers = form.helpers.mapIndexed { i, h -> if (i == index) change(h) else h }
    }
    RegCardHeading(
        "Data managers (optional)",
        "People who record for you, such as a family member or a hired helper. They get an email invitation to sign in.",
    )
    form.helpers.forEachIndexed { index, helper ->
        key(helper.id) {
            RegCard {
                Text("Data manager ${index + 1}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = RegInk)
                RegField("Name", helper.name, { v -> update(index) { it.copy(name = v) } })
                RegField(
                    "Phone (07…)",
                    helper.phone,
                    { v -> update(index) { it.copy(phone = v.filter { c -> c.isDigit() }.take(10)) } },
                    keyboard = KeyboardType.Phone,
                    supporting = "10 digits, e.g. 0787358142",
                )
                RegField("Email", helper.email, { v -> update(index) { it.copy(email = v.trim()) } }, keyboard = KeyboardType.Email)
                Column {
                    RegLabel("Relationship")
                    RELATIONSHIP_LABELS.forEach { (value, label) ->
                        RegRadioRow(helper.relationship == value, label) { update(index) { it.copy(relationship = value) } }
                    }
                }
                Column {
                    RegLabel("What they can record")
                    DATA_MANAGER_ACCESS[form.category?.code].orEmpty().forEach { (value, label) ->
                        RegRadioRow(helper.access == value, label) { update(index) { it.copy(access = value) } }
                    }
                }
                if (form.sites.size > 1) {
                    Column {
                        RegLabel("Sites they record for (none ticked: all of them)")
                        form.sites.forEachIndexed { siteIndex, site ->
                            RegCheckRow(siteIndex in helper.sites, site.name.ifBlank { "Site ${siteIndex + 1}" }) {
                                update(index) { h -> h.copy(sites = if (siteIndex in h.sites) h.sites - siteIndex else h.sites + siteIndex) }
                            }
                        }
                    }
                }
                TextButton(onClick = { form.helpers = form.helpers.filterIndexed { i, _ -> i != index } }) {
                    Text("Remove this data manager", fontSize = 13.sp, color = RegError)
                }
            }
        }
    }
    RegSecondaryButton("+ Add a data manager", { form.helpers = form.helpers + HelperDraft(newIdentifier()) }, Modifier.fillMaxWidth())
}

// ---- After submitting ----

/**
 * What the design shows after a registration is submitted: a confirmation, what was sent, what happens next, and the
 * two ways on. It is saved on the phone first, so it does not wait for the server.
 */
@Composable
private fun SubmittedPanel(summary: SubmittedSummary, modifier: Modifier, onSignIn: () -> Unit, onAnother: () -> Unit) {
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(40.dp).background(RegOkContainer, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Text("✓", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = RegOkText)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Registration submitted", fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, color = RegInk)
            Text(
                "Thank you, ${summary.name.ifBlank { "farmer" }}. " +
                    if (summary.sent) {
                        "Your registration has been sent to ${summary.approver} for approval. You can sign in once it is approved."
                    } else {
                        "Your registration will be sent to ${summary.approver} for approval. It is saved on this phone and sent as soon as there is a connection."
                    },
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = RegMuted,
            )
        }
        RegCard {
            summary.reference?.let {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Registration number", fontSize = 12.sp, color = RegMuted)
                    Text(it, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = RegInk)
                }
            }
            Text(
                listOf(
                    summary.name,
                    summary.category,
                    summary.role,
                    "${summary.sites} ${if (summary.sites == 1) summary.unitOne else summary.unitMany}",
                ).filter { it.isNotBlank() }.joinToString(" · "),
                fontSize = 13.sp,
                color = RegInk,
            )
            Text(
                if (summary.sent) "Awaiting approval · ${if (summary.isMember) "association" else "RAB"}" else "Waiting for a connection",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (summary.sent) RegBlueText else Color(0xFFB45309),
            )
        }
        RegCard {
            RegCardHeading("What happens next")
            listOf(
                "Registration submitted" to "Today.",
                if (summary.isMember) {
                    "${summary.approver} reviews and approves" to
                        "Your association checks your membership and your details. Usually within 3 working days."
                } else {
                    "RAB reviews and approves" to
                        "You are not linked to an association, so a RAB officer approves you. They may call you about what you registered."
                },
                "Use mworozi" to
                    "Sign in any time with ${summary.email.ifBlank { "your email" }} and the password you chose. Once approved, your details appear on your page.",
            ).forEachIndexed { index, (title, line) ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    RegTimelineDot(index + 1, done = index == 0)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = RegInk)
                        Text(line, fontSize = 12.sp, lineHeight = 16.sp, color = RegMuted)
                    }
                }
            }
        }
        RegPrimaryButton("Back to sign in", onSignIn, Modifier.fillMaxWidth())
        RegSecondaryButton("Register another category", onAnother, Modifier.fillMaxWidth())
    }
}

// ---- Checks ----

/** The checks for one step. All of them are applied again when the registration is saved. */
private fun validate(step: RegistrationStep, f: RegistrationForm): List<String> = when (step) {
    RegistrationStep.ROLE -> buildList {
        if (f.category == null) add("Choose a category.")
        if (f.role == null) add("Choose your role.")
    }

    RegistrationStep.ABOUT -> buildList {
        if (f.lastName.isBlank()) add("Enter your family name.")
        if (f.firstName.isBlank()) add("Enter your given name.")
        RegistrationValidation.emailProblem(f.email)?.let(::add)
        RegistrationValidation.phoneProblem(f.phone)?.let(::add)
        if (f.isFarmer) {
            RegistrationValidation.nationalIdProblem(f.nationalId)?.let(::add)
            if (f.gender == null) add("Choose your gender.")
            RegistrationValidation.dateOfBirthProblem(f.dateOfBirth, currentTimestampMillis())?.let(::add)
            if (f.educationLevel.isBlank()) add("Choose your highest level of education.")
            if (f.hasDisability == null) add("Say whether you live with a disability.")
        }
        if (f.isMember == null) add("Say whether you are a member of an association.")
        if (f.isMember == true && !f.associationNotListed && f.association.isBlank()) {
            add("Choose your association, or “My association is not listed”.")
        }
        if (f.isMember == true && f.associationNotListed && f.otherAssociation.isBlank()) {
            add("Enter the name of your association.")
        }
        if (f.rdbRegistered == null) add("Say whether you are registered with RDB.")
        if (f.rdbRegistered == true && f.tin.filter { it.isDigit() }.length != 9) add("A TIN has 9 digits.")
    }

    RegistrationStep.SITES -> buildList {
        if (f.sites.isEmpty()) add("Add at least one farm or site.")
        f.sites.forEachIndexed { index, site ->
            val label = if (f.sites.size > 1) "Site ${index + 1}: " else ""
            if (site.name.isBlank()) add("${label}Enter the name.")
            if (!upiOk(site.upi)) add("${label}A UPI looks like 4/03/02/05/1187.")
            LEVELS.firstOrNull { site.areas[it] == null }?.let { missing ->
                add("${label}Choose the ${LEVEL_NAMES.getValue(missing).lowercase()}.")
            }
            val lat = site.latitude.trim().toDoubleOrNull()
            val lng = site.longitude.trim().toDoubleOrNull()
            if (lat == null || lat !in -90.0..90.0 || lng == null || lng !in -180.0..180.0) {
                add("${label}Enter the GPS position (latitude and longitude).")
            }
            val answers = answerElements(f.questions, site.answers)
            addAll(RegistrationValidation.answerProblems(f.questions, answers).map { "$label$it" })
            // Pig farms: pigs now cannot be more than the maximum capacity (issue #79).
            if (f.category?.code == "piggery") RegistrationValidation.pigCapacityProblem(answers)?.let { add("$label$it") }
            // Apiaries: hives in use cannot be more than the modern hives on site.
            if (f.isApiary) {
                val onSite = site.answers["modernHives"]?.replace(Regex("[\\s,]"), "")?.toLongOrNull()
                val inUse = site.answers["now"]?.replace(Regex("[\\s,]"), "")?.toLongOrNull()
                if (onSite != null && inUse != null && inUse > onSite) {
                    add("${label}Cannot be more than the $onSite modern beehives.")
                }
            }
        }
    }

    RegistrationStep.REVIEW -> buildList {
        if (f.supportsDataManagers) {
            f.helpers.forEachIndexed { index, h ->
                val label = "Data manager ${index + 1}: "
                if (h.name.isBlank()) add("${label}Enter the name.")
                RegistrationValidation.phoneProblem(h.phone)?.let { add("$label$it") }
                RegistrationValidation.emailProblem(h.email)?.let { add("$label$it") }
                if (h.access.isBlank()) add("${label}Choose what they can record.")
                if (h.sites.any { it >= f.sites.size }) add("${label}Choose sites that exist.")
            }
        }
        // The password is chosen on the review, as on the web.
        RegistrationValidation.passwordProblem(f.password)?.let(::add)
        // The password may not contain the person's name (as the design's rule states).
        val names = listOf(f.firstName, f.lastName).map { it.trim().lowercase() }.filter { it.length >= 3 }
        if (f.password.isNotEmpty() && names.any { f.password.lowercase().contains(it) }) {
            add("Your password must not contain your name.")
        }
        if (f.password != f.passwordAgain) add("The passwords do not match.")
        if (!f.declaration) add("Confirm the declaration to submit.")
    }
}

/** The answers as the API takes them: whole numbers as numbers, several answers as a list. */
private fun answerElements(
    questions: List<QuestionDto>,
    answers: Map<String, String>,
): Map<String, JsonElement> = questions.mapNotNull { question ->
    val value = answers[question.key]?.trim().orEmpty()
    if (value.isEmpty()) return@mapNotNull null
    val answer = when (question.type) {
        "multi" -> JsonArray(value.split(',').map(String::trim).filter(String::isNotEmpty).map(::JsonPrimitive))
        "number" -> {
            // "1,500" and "1 500" are the same whole number.
            val digits = value.replace(Regex("[\\s,]"), "")
            digits.toLongOrNull()?.let(::JsonPrimitive) ?: digits.toDoubleOrNull()?.let(::JsonPrimitive) ?: JsonPrimitive(value)
        }
        else -> JsonPrimitive(value)
    }
    if (answer is JsonArray && answer.isEmpty()) null else question.key to answer
}.toMap()

/** Only the answers to questions that are asked are sent. */
private fun buildAnswers(questions: List<QuestionDto>, answers: Map<String, String>): JsonObject {
    val elements = answerElements(questions, answers)
    val asked = questions.filter { RegistrationValidation.isAsked(it, elements) }.map { it.key }.toSet()
    return JsonObject(elements.filterKeys { it in asked })
}

private fun sharedDraftData(form: RegistrationForm): JsonObject = buildJsonObject {
    put(
        "values",
        buildJsonObject {
            put("category", form.category?.code)
            put("actor", form.role?.code)
            put(
                "about",
                buildJsonObject {
                    put("member", form.isMember?.let { if (it) "Yes" else "No" })
                    put("association", if (form.associationNotListed) "" else form.association)
                    put("otherAssociation", if (form.associationNotListed) form.otherAssociation else "")
                    put("memberId", form.memberId)
                    put("rdb", form.rdbRegistered?.let { if (it) "Yes" else "No" })
                    put("tin", form.tin)
                    put("nationalId", form.nationalId)
                    put("lastName", form.lastName)
                    put("firstName", form.firstName)
                    put(
                        "gender",
                        when (form.gender) {
                            "FEMALE" -> "Female"
                            "MALE" -> "Male"
                            else -> null
                        },
                    )
                    put("dateOfBirth", form.dateOfBirth)
                    put("education", form.educationLevel)
                    put("disability", form.hasDisability?.let { if (it) "Yes" else "No" })
                    put("phone", form.phone)
                    put("email", form.email)
                },
            )
            put(
                "farms",
                buildJsonArray {
                    form.sites.forEach { site ->
                        add(
                            buildJsonObject {
                                put("name", site.name)
                                put("province", site.areas["PROVINCE"]?.name.orEmpty())
                                put("district", site.areas["DISTRICT"]?.name.orEmpty())
                                put("sector", site.areas["SECTOR"]?.name.orEmpty())
                                put("cell", site.areas["CELL"]?.name.orEmpty())
                                put("village", site.village?.name.orEmpty())
                                put(
                                    "areaIds",
                                    buildJsonObject {
                                        LEVELS.forEach { level ->
                                            val id = site.areas[level]?.id
                                            put(level.lowercase(), id?.let { JsonPrimitive(it) } ?: JsonNull)
                                        }
                                    },
                                )
                                put(
                                    "lat",
                                    site.latitude.toDoubleOrNull()?.let { JsonPrimitive(it) } ?: JsonNull,
                                )
                                put(
                                    "lng",
                                    site.longitude.toDoubleOrNull()?.let { JsonPrimitive(it) } ?: JsonNull,
                                )
                                put("upi", site.upi)
                                put("pinned", site.latitude.toDoubleOrNull() != null && site.longitude.toDoubleOrNull() != null)
                                put("answers", JsonObject(answerElements(form.questions, site.answers)))
                            },
                        )
                    }
                },
            )
            put(
                "helpers",
                buildJsonArray {
                    form.helpers.forEach { helper ->
                        add(
                            buildJsonObject {
                                put("name", helper.name)
                                put("phone", helper.phone)
                                put("email", helper.email)
                                put("relationship", helper.relationship)
                                put("access", helper.access)
                                put("sites", buildJsonArray { helper.sites.sorted().forEach { add(JsonPrimitive(it)) } })
                            },
                        )
                    }
                },
            )
            put("account", buildJsonObject { put("password", ""); put("confirm", "") })
            put("declaration", form.declaration)
        },
    )
    put(
        "flow",
        buildJsonObject {
            put(
                "step",
                when (form.step) {
                    RegistrationStep.ROLE -> "role"
                    RegistrationStep.ABOUT -> "about"
                    RegistrationStep.SITES -> "farms"
                    RegistrationStep.REVIEW -> "review"
                },
            )
            put("maxStepIndex", form.step.ordinal)
        },
    )
}

private fun restoreSharedDraft(data: JsonObject, categories: List<CategoryDto>): RegistrationForm {
    val values = data["values"] as? JsonObject ?: JsonObject(emptyMap())
    val about = values["about"] as? JsonObject ?: JsonObject(emptyMap())
    val categoryCode = values.draftText("category")
    val roleCode = values.draftText("actor")
    val category = categories.firstOrNull { it.code == categoryCode }
    val form = RegistrationForm()
    form.category = category
    form.role = category?.roles.orEmpty().firstOrNull { it.code == roleCode }
    form.step = when ((data["flow"] as? JsonObject)?.draftText("step")) {
        "about" -> RegistrationStep.ABOUT
        "farms" -> RegistrationStep.SITES
        "review" -> RegistrationStep.REVIEW
        else -> RegistrationStep.ROLE
    }
    form.isMember = about.draftText("member")?.let { it == "Yes" }
    form.association = about.draftText("association").orEmpty()
    form.otherAssociation = about.draftText("otherAssociation").orEmpty()
    form.associationNotListed = form.otherAssociation.isNotBlank()
    form.memberId = about.draftText("memberId").orEmpty()
    form.rdbRegistered = about.draftText("rdb")?.let { it == "Yes" }
    form.tin = about.draftText("tin").orEmpty()
    form.nationalId = about.draftText("nationalId").orEmpty()
    form.lastName = about.draftText("lastName").orEmpty()
    form.firstName = about.draftText("firstName").orEmpty()
    form.gender = when (about.draftText("gender")) {
        "Female" -> "FEMALE"
        "Male" -> "MALE"
        else -> null
    }
    form.dateOfBirth = about.draftText("dateOfBirth").orEmpty()
    form.educationLevel = about.draftText("education").orEmpty()
    form.hasDisability = about.draftText("disability")?.let { it == "Yes" }
    form.phone = about.draftText("phone").orEmpty()
    form.email = about.draftText("email").orEmpty()
    form.password = ""
    form.passwordAgain = ""

    val farms = values["farms"] as? JsonArray ?: JsonArray(emptyList())
    form.sites = farms.map { element ->
        val farm = element as? JsonObject ?: JsonObject(emptyMap())
        val areaIds = farm["areaIds"] as? JsonObject ?: JsonObject(emptyMap())
        val areas = LEVELS.mapNotNull { level ->
            val id = (areaIds[level.lowercase()] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            val name = farm.draftText(level.lowercase()).orEmpty()
            if (name.isBlank()) return@mapNotNull null
            level to AdminAreaDto(id = id, name = name, level = level)
        }.toMap()
        val answers = (farm["answers"] as? JsonObject).orEmpty().mapValues { (_, value) -> value.draftAnswerText() }
        SiteDraft(
            id = newIdentifier(),
            name = farm.draftText("name").orEmpty(),
            areas = areas,
            latitude = farm.draftText("lat").orEmpty(),
            longitude = farm.draftText("lng").orEmpty(),
            upi = farm.draftText("upi").orEmpty(),
            answers = answers,
        )
    }.ifEmpty { listOf(SiteDraft(newIdentifier())) }

    val helpers = values["helpers"] as? JsonArray ?: JsonArray(emptyList())
    form.helpers = helpers.map { element ->
        val helper = element as? JsonObject ?: JsonObject(emptyMap())
        HelperDraft(
            id = newIdentifier(),
            name = helper.draftText("name").orEmpty(),
            phone = helper.draftText("phone").orEmpty(),
            email = helper.draftText("email").orEmpty(),
            relationship = helper.draftText("relationship") ?: "HIRED_HELPER",
            access = helper.draftText("access").orEmpty(),
            sites = (helper["sites"] as? JsonArray).orEmpty().mapNotNull {
                (it as? JsonPrimitive)?.intOrNull
            }.toSet(),
        )
    }
    form.declaration = (values["declaration"] as? JsonPrimitive)?.booleanOrNull ?: false
    return form
}

private fun JsonObject.draftText(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull

private fun JsonElement.draftAnswerText(): String = when (this) {
    is JsonArray -> joinToString(",") { (it as? JsonPrimitive)?.contentOrNull.orEmpty() }
    is JsonPrimitive -> contentOrNull.orEmpty()
    else -> ""
}

@Composable
private fun ContinueDraftDialog(
    email: String,
    onEmail: (String) -> Unit,
    password: String,
    onPassword: (String) -> Unit,
    busy: Boolean,
    error: String?,
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Continue a saved registration") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Enter the email and password you used when you saved it.")
                OutlinedTextField(
                    value = email,
                    onValueChange = onEmail,
                    label = { Text("Email") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = onPassword,
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, color = Color(0xFFDC2626)) }
            }
        },
        confirmButton = {
            TextButton(onClick = onContinue, enabled = !busy) {
                Text(if (busy) "Opening…" else "Continue")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") }
        },
    )
}
