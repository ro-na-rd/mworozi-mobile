package rw.mworozi.mobile.ui
import rw.mworozi.mobile.i18n.t
import rw.mworozi.mobile.i18n.tf
import rw.mworozi.mobile.data.distanceKm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import retrofit2.HttpException
import rw.mworozi.mobile.data.RestoredDraft
import rw.mworozi.mobile.data.SubmitResult
import rw.mworozi.mobile.di.AppContainer
import rw.mworozi.mobile.domain.RegistrationRules
import rw.mworozi.mobile.net.AdminAreaDto
import rw.mworozi.mobile.net.CategoryDto
import rw.mworozi.mobile.net.DataManagerDto
import rw.mworozi.mobile.net.MemberCheckConfirmDto
import rw.mworozi.mobile.net.MemberCheckDto
import rw.mworozi.mobile.net.MembershipDto
import rw.mworozi.mobile.net.PersonDto
import rw.mworozi.mobile.net.QuestionDto
import rw.mworozi.mobile.net.QueuedRegistration
import rw.mworozi.mobile.net.QueuedSite
import rw.mworozi.mobile.net.RoleDto

class RegistrationViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(RegistrationUiState())
    val state: StateFlow<RegistrationUiState> = _state.asStateFlow()

    init {
        _state.update { it.copy(signedIn = container.auth.isSignedIn) }
        loadCategories()
        loadEducationOptions()
    }

    private fun loadEducationOptions() {
        viewModelScope.launch {
            try {
                val list = container.reference.options("education-levels")
                _state.update { it.copy(educationOptions = list.options.orEmpty()) }
            } catch (e: Exception) {
                // Shown as an empty list; the form asks the person to connect and try again.
            }
        }
    }

    fun loadCategories() {
        viewModelScope.launch {
            _state.update { it.copy(loadingReference = true, referenceError = null) }
            try {
                val categories = container.reference.categories()
                _state.update { it.copy(categories = categories, loadingReference = false) }
            } catch (e: Exception) {
                // Usually no connection and nothing saved yet. The form can be retried once the phone is online.
                _state.update {
                    it.copy(
                        loadingReference = false,
                        referenceError = t("Could not load the categories. Connect to the internet once, then try again."),
                    )
                }
            }
        }
    }

    // ---- Step 1: category and role ----

    fun selectCategory(category: CategoryDto) {
        // The role is kept only when the new category has it too (issue #74); its questions are then reloaded.
        val kept = _state.value.role?.takeIf { r -> category.roles.orEmpty().any { it.code == r.code } }
            ?.let { r -> category.roles.orEmpty().first { it.code == r.code } }
        _state.update { it.copy(category = category, role = null, questions = emptyList(), problems = emptyList()) }
        if (kept != null) selectRole(kept)
    }

    fun selectRole(role: RoleDto) {
        val category = _state.value.category ?: return
        _state.update { it.copy(role = role, questions = emptyList(), problems = emptyList()) }
        viewModelScope.launch {
            try {
                val questions = container.reference.questions(category.code, role.code)
                _state.update { it.copy(questions = questions) }
            } catch (e: Exception) {
                _state.update {
                    it.copy(problems = listOf(t("Could not load the questions for this role. Connect to the internet once, then try again.")))
                }
            }
        }
    }

    // ---- Step 2: about you ----

    fun updatePerson(change: (PersonForm) -> PersonForm) {
        _state.update { it.copy(person = change(it.person)) }
    }

    fun updateMembership(change: (MembershipForm) -> MembershipForm) {
        _state.update { current ->
            val next = change(current.membership)
            // A changed number needs a new check: the old token is for the old number.
            val sameNumber = next.memberId.trim().uppercase() == current.memberCheck.number
            current.copy(membership = next, memberCheck = if (sameNumber) current.memberCheck else MemberCheckState())
        }
        if (_state.value.membership.isMember == true && _state.value.associations.isEmpty()) loadAssociations()
    }

    // ---- The member check on the About step: find the member, enter the code they were emailed, keep the token ----

    /** Finds the member by their membership number at the association, and emails them a code. */
    fun findMember() {
        val m = _state.value.membership
        val number = m.memberId.trim().uppercase()
        if (m.associationCode.isBlank() || number.isBlank()) {
            _state.update { it.copy(memberCheck = it.memberCheck.copy(message = t("Choose your association and enter your member number first."))) }
            return
        }
        _state.update { it.copy(memberCheck = MemberCheckState(number = number, busy = true)) }
        viewModelScope.launch {
            val message = try {
                val response = container.api.memberCheck(MemberCheckDto(m.associationCode.trim(), number))
                if (response.isSuccessful) {
                    val sent = response.body()
                    _state.update {
                        it.copy(
                            memberCheck = MemberCheckState(
                                number = number,
                                name = sent?.maskedName,
                                sentTo = sent?.maskedEmail,
                                message = t("A code was emailed to the member. Enter it below."),
                            ),
                        )
                    }
                    return@launch
                }
                val body = response.errorBody()?.string()
                // A server without the member check (the live one, until it is deployed) answers "Cannot POST …".
                if (response.code() == 404 && body.orEmpty().contains("Cannot POST")) {
                    t("Your association checks your member number after you register. You can continue.")
                } else {
                    serverMessage(body) ?: t("The member could not be checked. Try again.")
                }
            } catch (e: IOException) {
                t("No connection. Check the member number when the phone is online.")
            }
            _state.update { it.copy(memberCheck = MemberCheckState(number = number, message = message)) }
        }
    }

    fun onMemberCode(value: String) = _state.update { it.copy(memberCheck = it.memberCheck.copy(code = value.filter { c -> c.isDigit() }.take(6))) }

    /** Checks the code from the member's email. When it is right, the check keeps the token for the registration. */
    fun confirmMember() {
        val current = _state.value
        val mc = current.memberCheck
        if (mc.code.length != 6) {
            _state.update { it.copy(memberCheck = mc.copy(message = t("Enter the 6-digit code from the email."))) }
            return
        }
        _state.update { it.copy(memberCheck = mc.copy(busy = true, message = null)) }
        viewModelScope.launch {
            val message = try {
                val response = container.api.memberCheckConfirm(
                    MemberCheckConfirmDto(current.membership.associationCode.trim(), mc.number, mc.code),
                )
                val token = response.body()?.token
                if (response.isSuccessful && token != null) {
                    _state.update {
                        it.copy(memberCheck = it.memberCheck.copy(token = token, busy = false, code = "", message = t("Member verified.")))
                    }
                    return@launch
                }
                serverMessage(response.errorBody()?.string())
                    ?: t("That code is not correct, or it has expired. Ask for a new one.")
            } catch (e: IOException) {
                t("No connection. Verify the member when the phone is online.")
            }
            _state.update { it.copy(memberCheck = it.memberCheck.copy(busy = false, message = message)) }
        }
    }

    /** The member number is checked, and the token belongs to it. */
    private fun memberVerified(state: RegistrationUiState): Boolean =
        state.memberCheck.token != null && state.memberCheck.number == state.membership.memberId.trim().uppercase()

    /** The first message of an API error, without the field name: "memberId: No member…" becomes "No member…". */
    private fun serverMessage(body: String?): String? = try {
        val messages = Json.parseToJsonElement(body.orEmpty()).jsonObject["message"]
        val first = when (messages) {
            is JsonArray -> messages.firstOrNull()?.jsonPrimitive?.content
            is JsonPrimitive -> messages.content
            else -> null
        }
        first?.substringAfter(": ", first)?.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        null
    }

    private fun loadAssociations() {
        val category = _state.value.category ?: return
        viewModelScope.launch {
            try {
                val associations = container.reference.associations(category.code)
                _state.update { it.copy(associations = associations) }
            } catch (e: Exception) {
                _state.update { it.copy(problems = listOf(t("Could not load the associations. Connect to the internet and try again."))) }
            }
        }
    }

    // ---- Step 3: farms or sites ----

    fun addSite() {
        _state.update { it.copy(sites = it.sites + SiteForm()) }
    }

    fun removeSite(index: Int) {
        _state.update { state ->
            if (state.sites.size <= 1) state else state.copy(sites = state.sites.filterIndexed { i, _ -> i != index })
        }
    }

    fun updateSite(index: Int, change: (SiteForm) -> SiteForm) {
        _state.update { state ->
            state.copy(sites = state.sites.mapIndexed { i, site -> if (i == index) change(site) else site })
        }
    }

    fun setAnswer(index: Int, key: String, value: JsonElement?) {
        updateSite(index) { site ->
            val answers = site.answers.toMutableMap()
            if (value == null) answers.remove(key) else answers[key] = value
            site.copy(answers = answers)
        }
    }

    /** Records the GPS point of a site and, when online, finds its village. */
    fun setSiteLocation(index: Int, latitude: Double, longitude: Double) {
        updateSite(index) { it.copy(latitude = latitude, longitude = longitude) }
        viewModelScope.launch {
            try {
                val match = container.locations.villageAt(latitude, longitude)
                val site = _state.value.sites.getOrNull(index) ?: return@launch
                val chosen = site.areas["VILLAGE"]
                if (chosen == null) {
                    // No village chosen yet: the point's own levels fill the selects.
                    updateSite(index) {
                        if (match == null) {
                            it.copy(village = null, villageIsExact = false)
                        } else {
                            val areas = match.path.filter { it.level != null }.associateBy { it.level!! }
                            it.copy(village = match.village, villageIsExact = match.exact, areas = areas, district = areas["DISTRICT"])
                        }
                    }
                } else {
                    // A village was chosen: it stays, and the pin is checked against it.
                    updateSite(index) { it.copy(village = chosen, villageIsExact = match != null && match.exact && match.village.id == chosen.id) }
                }
                val outline = chosen?.let { container.locations.outline(it.id) }
                if (chosen != null) setOutline(index, outline)

                val centre = site.areas["DISTRICT"]?.centre
                val far = if (chosen != null && outline == null && centre != null) {
                    distanceKm(latitude, longitude, centre.lat, centre.lng)
                } else {
                    null
                }
                val districtName = site.areas["DISTRICT"]?.name.orEmpty()
                _state.update {
                    it.copy(
                        locateMessage = when {
                            match == null -> t("No village was found at this point. Move closer to the farm and try again.")
                            // Outlines are guidance only: the village the farmer chose is the one registered,
                            // even when the pin falls outside its drawn outline.
                            far != null && far > 22 -> tf("This point is about %1\$d km from the centre of %2\$s District. Check that the pin is on the farm.", far.toInt(), districtName)
                            chosen != null -> tf("Village: %1\$s", chosen.name)
                            !match.exact -> tf("The nearest village is %1\$s. Check that it is right.", match.village.name)
                            else -> tf("Village: %1\$s", match.village.name)
                        },
                    )
                }
            } catch (e: Exception) {
                // Offline: the point is saved and the village is looked up when the registration is sent.
                _state.update { it.copy(locateMessage = t("Location saved. The village will be found when the phone is online.")) }
            }
        }
    }

    private fun setOutline(index: Int, outline: List<List<Pair<Double, Double>>>?) {
        _state.update { state ->
            val next = state.outlines.toMutableMap()
            if (outline == null) next.remove(index) else next[index] = outline
            state.copy(outlines = next)
        }
    }

    fun openMap(site: Int) {
        _state.update { it.copy(mapSite = site) }
    }

    fun closeMap() {
        _state.update { it.copy(mapSite = null) }
    }

    fun reportLocationUnavailable() {
        _state.update {
            it.copy(locateMessage = t("Could not read the GPS position. Turn on location, go outside and try again."))
        }
    }

    // ---- Navigation between steps ----

    fun next() {
        val state = _state.value
        val problems = problemsFor(state.step, state)
        if (problems.isNotEmpty()) {
            _state.update { it.copy(problems = problems) }
            return
        }
        val nextStep = Step.entries.getOrNull(state.step.ordinal + 1) ?: return
        _state.update { it.copy(step = nextStep, problems = emptyList()) }
    }

    fun back() {
        val state = _state.value
        val previous = Step.entries.getOrNull(state.step.ordinal - 1) ?: return
        _state.update { it.copy(step = previous, problems = emptyList()) }
    }

    /** Jumps back to a step from the review page, so a detail can be changed. */
    fun goTo(step: Step) {
        _state.update { it.copy(step = step, problems = emptyList()) }
    }

    fun setDeclaration(accepted: Boolean) {
        _state.update { it.copy(declaration = accepted, problems = emptyList()) }
    }

    /** Saves the registration to the phone's outbox. The sync sends it, now or when the phone is online. */
    fun submit() {
        val state = _state.value
        val problems = problemsFor(Step.REVIEW, state) + problemsFor(Step.SITES, state) + problemsFor(Step.ABOUT, state)
        if (problems.isNotEmpty()) {
            _state.update { it.copy(problems = problems) }
            return
        }
        val category = state.category ?: return
        val role = state.role ?: return

        if (state.sending) return
        _state.update { it.copy(sending = true, problems = emptyList()) }
        viewModelScope.launch {
            val result = container.registrations.submit(
                queued = buildQueued(state, category, role),
                displayName = "${state.person.firstName.trim()} ${state.person.lastName.trim()}".trim()
                    .ifBlank { t("Another registration") },
            )
            _state.update {
                when (result) {
                    is SubmitResult.Sent -> it.copy(
                        sending = false, submitted = true, submittedSent = true, submittedReference = result.reference,
                    )
                    SubmitResult.Saved -> it.copy(sending = false, submitted = true, submittedSent = false, submittedReference = null)
                    // Not sent: the reasons are shown on the review page, to correct and submit again.
                    is SubmitResult.Refused -> it.copy(
                        sending = false,
                        problems = listOf(t("The registration was not accepted:")) + result.reasons.map { reason -> t(reason) },
                    )
                }
            }
        }
    }

    fun reset() {
        _state.value = RegistrationUiState(categories = _state.value.categories, signedIn = container.auth.isSignedIn)
    }

    // ---- Saving and resuming on the server (as the web does) ----

    /** Saves the form to finish later. A new person's save carries the email and password to come back with. */
    fun saveForLater() {
        val state = _state.value
        val credentials = if (state.signedIn) {
            null
        } else {
            val email = state.person.email.trim()
            val password = state.person.password
            if (email.isBlank() || password.isBlank()) {
                _state.update { it.copy(notice = t("To save for later, enter your email on About you and choose a password on the last step.")) }
                return
            }
            email to password
        }
        viewModelScope.launch {
            try {
                container.drafts.save(state, state.step, credentials)
                _state.update {
                    it.copy(
                        notice = t("Saved. Finish it later from this app or the web: ") +
                            if (credentials == null) "sign in and continue." else "use the same email and password.",
                    )
                }
            } catch (e: HttpException) {
                _state.update { it.copy(notice = "The server did not save it (error ${e.code()}). Try again.") }
            } catch (e: Exception) {
                _state.update { it.copy(notice = t("No connection. Save again when the phone is online.")) }
            }
        }
    }

    /** Opens a registration saved by a new person, with the email and password they chose. */
    fun openSaved(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            _state.update { it.copy(notice = t("Enter the email and password you saved with.")) }
            return
        }
        viewModelScope.launch {
            try {
                applyRestored(container.drafts.open(email, password))
            } catch (e: HttpException) {
                _state.update {
                    it.copy(notice = if (e.code() == 401 || e.code() == 404 || e.code() == 400) {
                        t("No saved registration matches this email and password.")
                    } else {
                        t("The server is not available. Try again later.")
                    })
                }
            } catch (e: Exception) {
                _state.update { it.copy(notice = t("No connection. Open the saved registration when the phone is online.")) }
            }
        }
    }

    /** Opens the registration the signed-in person saved. */
    fun openMine() {
        viewModelScope.launch {
            try {
                applyRestored(container.drafts.loadMine())
            } catch (e: Exception) {
                _state.update { it.copy(notice = t("No connection. Try again when the phone is online.")) }
            }
        }
    }

    /** Puts a saved registration into the wizard, at the step it was left on. */
    private suspend fun applyRestored(draft: RestoredDraft?) {
        if (draft == null) {
            _state.update { it.copy(notice = t("No saved registration was found.")) }
            return
        }
        var categories = _state.value.categories
        if (categories.isEmpty()) categories = container.reference.categories()
        val category = categories.firstOrNull { it.code == draft.category }
        val role = category?.roles.orEmpty().firstOrNull { it.code == draft.role }
        _state.update {
            it.copy(
                categories = categories,
                category = category,
                role = role,
                person = draft.person,
                membership = draft.membership,
                sites = draft.sites,
                helpers = draft.helpers,
                declaration = draft.declaration,
                step = draft.step,
                problems = emptyList(),
                notice = t("Opened your saved registration."),
            )
        }
        if (category != null && role != null) {
            val questions = container.reference.questions(category.code, role.code)
            _state.update { it.copy(questions = questions) }
        }
    }

    // ---- Data managers (review step, poultry farmers and beekeepers) ----

    fun addHelper() {
        _state.update { it.copy(helpers = it.helpers + HelperForm()) }
    }

    fun removeHelper(index: Int) {
        _state.update { it.copy(helpers = it.helpers.filterIndexed { i, _ -> i != index }) }
    }

    fun updateHelper(index: Int, change: (HelperForm) -> HelperForm) {
        _state.update { state -> state.copy(helpers = state.helpers.mapIndexed { i, h -> if (i == index) change(h) else h }) }
    }

    // ---- Village selects: province → district → sector → cell → village ----

    /** Opens the select for one level of a site. The list is the children of the level above. */
    fun openSelect(site: Int, level: String) {
        val index = LEVEL_ORDER.indexOf(level)
        val parent = LEVEL_ORDER.getOrNull(index - 1)
        val parentArea = parent?.let { _state.value.sites.getOrNull(site)?.areas?.get(it) }
        if (parent != null && parentArea == null) return
        val key = "$site/$level"
        _state.update { it.copy(openSelect = LevelSelect(site, level), loadingSelect = true) }
        viewModelScope.launch {
            try {
                val options = if (parentArea == null) container.locations.provinces() else container.locations.children(parentArea)
                _state.update { it.copy(levelOptions = it.levelOptions + (key to options), loadingSelect = false) }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        openSelect = null,
                        loadingSelect = false,
                        problems = listOf(t("Could not load the areas. Connect to the internet and try again.")),
                    )
                }
            }
        }
    }

    fun closeSelect() {
        _state.update { it.copy(openSelect = null) }
    }

    /**
     * Chooses an area for one level. Changing a level clears the levels below it: a new province or district also
     * clears the pin; a new sector, cell or village keeps it.
     */
    fun pickArea(site: Int, level: String, area: AdminAreaDto) {
        val current = _state.value.sites.getOrNull(site) ?: return
        val index = LEVEL_ORDER.indexOf(level)
        val changed = current.areas[level]?.id != area.id
        if (!changed) {
            closeSelect()
            return
        }
        val clearsPin = current.areas[level] != null && (level == "PROVINCE" || level == "DISTRICT")
        updateSite(site) { s ->
            val areas = s.areas.filterKeys { LEVEL_ORDER.indexOf(it) < index } + (level to area)
            s.copy(
                areas = areas,
                district = areas["DISTRICT"],
                village = areas["VILLAGE"],
                villageIsExact = false,
                latitude = if (clearsPin) null else s.latitude,
                longitude = if (clearsPin) null else s.longitude,
            )
        }
        _state.update {
            it.copy(
                openSelect = null,
                locateMessage = if (level == "VILLAGE") tf("Village: %1\$s", area.name) else it.locateMessage,
                problems = emptyList(),
            )
        }
        if (level == "VILLAGE") {
            val pinned = _state.value.sites.getOrNull(site)
            val lat = pinned?.latitude
            val lng = pinned?.longitude
            if (lat != null && lng != null) {
                setSiteLocation(site, lat, lng)
            } else {
                viewModelScope.launch {
                    setOutline(site, container.locations.outline(area.id))
                    openMap(site)
                }
            }
        }
    }

    private fun buildQueued(state: RegistrationUiState, category: CategoryDto, role: RoleDto): QueuedRegistration {
        val p = state.person
        val m = state.membership
        val farmer = state.isFarmer
        return QueuedRegistration(
            category = category.code,
            role = role.code,
            language = rw.mworozi.mobile.i18n.Strings.language,
            person = PersonDto(
                lastName = p.lastName.trim(),
                firstName = p.firstName.trim(),
                phone = RegistrationRules.normalizePhone(p.phone) ?: p.phone.trim(),
                email = p.email.trim(),
                nationalId = if (farmer) p.nationalId.filter { it.isDigit() } else null,
                gender = if (farmer) p.gender else null,
                dateOfBirth = if (farmer) p.dateOfBirth.trim() else null,
                educationLevel = if (farmer) p.educationLevel else null,
                hasDisability = if (farmer) p.hasDisability else null,
                password = p.password,
            ),
            membership = MembershipDto(
                isAssociationMember = m.isMember == true,
                association = if (m.isMember == true) m.associationCode.trim() else null,
                associationMemberId = m.memberId.trim().ifBlank { null },
                rdbRegistered = m.rdbRegistered == true,
                tin = if (m.rdbRegistered == true) m.tin.filter { it.isDigit() } else null,
                memberCheckToken = if (memberVerified(state)) state.memberCheck.token else null,
            ),
            sites = state.sites.map { site ->
                // Only the answers to questions that are asked are sent.
                val asked = site.answers.filterKeys { key ->
                    state.questions.firstOrNull { it.key == key }?.let { RegistrationRules.isAsked(it, site.answers) } ?: false
                }
                QueuedSite(
                    name = site.name.trim(),
                    // The same village the form checked (the level select, or the one the GPS point gave).
                    villageId = (site.areas["VILLAGE"] ?: site.village)?.id,
                    upi = site.upi.trim().ifBlank { null },
                    latitude = site.latitude ?: 0.0,
                    longitude = site.longitude ?: 0.0,
                    answers = JsonObject(asked),
                )
            },
            dataManagers = if (state.supportsDataManagers) state.helpers.map { h ->
                DataManagerDto(
                    name = h.name.trim(),
                    phone = RegistrationRules.normalizePhone(h.phone) ?: h.phone.trim(),
                    email = h.email.trim(),
                    relationship = h.relationship,
                    access = h.access,
                    sites = h.sites.sorted().ifEmpty { null },
                )
            }.ifEmpty { null } else null,
            declaration = state.declaration,
            addToAccount = state.signedIn,
        )
    }

    /** Checks for one step. The same rules are applied again when submitting. */
    private fun problemsFor(step: Step, state: RegistrationUiState): List<String> = when (step) {
        Step.ROLE -> buildList {
            if (state.category == null) add(t("Choose a category."))
            if (state.role == null) add(t("Choose your role."))
        }

        Step.ABOUT -> buildList {
            val p = state.person
            // A signed-in person's account details are already on the account.
            if (!state.signedIn) {
                if (p.lastName.isBlank()) add(t("Enter your family name."))
                if (p.firstName.isBlank()) add(t("Enter your given name."))
                RegistrationRules.emailProblem(p.email)?.let { add(it) }
                RegistrationRules.phoneProblem(p.phone)?.let { add(it) }
            }
            if (state.isFarmer) {
                RegistrationRules.nationalIdProblem(p.nationalId)?.let { add(it) }
                if (p.gender == null) add(t("Choose your gender."))
                rw.mworozi.mobile.domain.RegistrationValidation.dateOfBirthProblem(p.dateOfBirth, System.currentTimeMillis())
                    ?.let { add(t(it)) }
                if (p.educationLevel == null) add(t("Choose your highest level of education."))
                if (p.hasDisability == null) add(t("Say whether you live with a disability."))
            }
            val m = state.membership
            if (m.isMember == null) add(t("Say whether you are a member of an association."))
            if (m.isMember == true && m.associationCode.isBlank()) add(t("Choose your association."))
            if (m.isMember == true && m.memberId.isNotBlank() && !memberVerified(state)) {
                add(t("Check your member number: tap Find member, then enter the code from the email."))
            }
            if (m.rdbRegistered == null) add(t("Say whether you are registered with RDB."))
            if (m.rdbRegistered == true && m.tin.filter { it.isDigit() }.length != 9) add(t("A TIN has 9 digits."))
        }

        Step.SITES -> buildList {
            state.sites.forEachIndexed { i, site ->
                val label = if (state.sites.size > 1) tf("Site %1\$d: ", i + 1) else ""
                if (site.name.isBlank()) add("${label}${t("Enter the name.")}")
                if (!RegistrationRules.upiOk(site.upi)) add("${label}${t("A UPI looks like 4/03/02/05/1187.")}")
                // Each missing level has its own message, so the farmer sees what to choose next.
                val messages = mapOf(
                    "PROVINCE" to t("Choose the province."),
                    "DISTRICT" to t("Choose the district."),
                    "SECTOR" to t("Choose the sector."),
                    "CELL" to t("Choose the cell."),
                    "VILLAGE" to t("Choose the village."),
                )
                LEVEL_ORDER.forEach { level -> if (site.areas[level] == null) add("$label${messages.getValue(level)}") }
                if (site.latitude == null || site.longitude == null) {
                    add(
                        label + if (state.category?.code == "apiculture") t("Pin the apiary on the map.") else t("Pin the farm on the map."),
                    )
                }
                addAll(RegistrationRules.answerProblems(state.questions, site.answers).map { "$label$it" })
                // Pig farms: pigs now cannot be more than the maximum capacity (issue #79).
                if (state.category?.code == "piggery") {
                    rw.mworozi.mobile.domain.RegistrationValidation.pigCapacityProblem(site.answers)?.let { add("$label${t(it)}") }
                }
                // Apiaries: hives in use cannot be more than the modern hives on site.
                if (state.category?.code == "apiculture") {
                    val onSite = (site.answers["modernHives"] as? JsonPrimitive)?.content?.toIntOrNull()
                    val inUse = (site.answers["now"] as? JsonPrimitive)?.content?.toIntOrNull()
                    if (onSite != null && inUse != null && inUse > onSite) {
                        add("${label}${tf("Cannot be more than the %1\$d modern beehives.", onSite)}")
                    }
                }
            }
        }

        Step.REVIEW -> buildList {
            state.helpers.forEachIndexed { i, h ->
                val label = tf("Data manager %1\$d: ", i + 1)
                if (h.name.isBlank()) add("${label}${t("Enter the name.")}")
                RegistrationRules.phoneProblem(h.phone)?.let { add("$label$it") }
                RegistrationRules.emailProblem(h.email)?.let { add("$label$it") }
                if (h.email.isBlank()) add("${label}${t("Enter the email. The invitation to sign in is sent there.")}")
                if (h.access.isBlank()) add("${label}${t("Choose what they can record.")}")
                if (h.sites.any { it >= state.sites.size }) add("${label}${t("Choose sites that exist.")}")
            }
            // The password is chosen on the review, as on the web.
            if (!state.signedIn) {
                val p = state.person
                RegistrationRules.passwordProblem(p.password)?.let { add(it) }
                // The password may not contain the person's name (as the design's rule states).
                val name = listOf(p.firstName, p.lastName).map { it.trim().lowercase() }.filter { it.length >= 3 }
                if (p.password.isNotEmpty() && name.any { p.password.lowercase().contains(it) }) {
                    add(t("Your password must not contain your name."))
                }
                if (p.password != p.passwordAgain) add(t("The passwords do not match."))
            }
            if (!state.declaration) add(t("Confirm the declaration to submit."))
        }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { RegistrationViewModel(container) }
        }
    }
}
