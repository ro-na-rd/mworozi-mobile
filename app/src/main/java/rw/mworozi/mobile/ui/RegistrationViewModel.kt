package rw.mworozi.mobile.ui
import rw.mworozi.mobile.i18n.t

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import retrofit2.HttpException
import rw.mworozi.mobile.data.RestoredDraft
import rw.mworozi.mobile.di.AppContainer
import rw.mworozi.mobile.domain.RegistrationRules
import rw.mworozi.mobile.net.AdminAreaDto
import rw.mworozi.mobile.net.CategoryDto
import rw.mworozi.mobile.net.DataManagerDto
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
        _state.update { it.copy(category = category, role = null, questions = emptyList(), problems = emptyList()) }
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
        _state.update { it.copy(membership = change(it.membership)) }
        if (_state.value.membership.isMember == true && _state.value.associations.isEmpty()) loadAssociations()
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
        updateSite(index) { it.copy(latitude = latitude, longitude = longitude, village = null, villageIsExact = false) }
        viewModelScope.launch {
            try {
                val match = container.locations.villageAt(latitude, longitude)
                updateSite(index) { it.copy(village = match?.village, villageIsExact = match?.exact ?: false) }
                _state.update {
                    it.copy(
                        locateMessage = when {
                            match == null -> t("No village was found at this point. Move closer to the farm and try again.")
                            !match.exact -> "The nearest village is ${match.village.name}. Check that it is right."
                            else -> "Village: ${match.village.name}"
                        },
                    )
                }
            } catch (e: Exception) {
                // Offline: the point is saved and the village is looked up when the registration is sent.
                _state.update { it.copy(locateMessage = t("Location saved. The village will be found when the phone is online.")) }
            }
        }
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

        viewModelScope.launch {
            container.registrations.enqueue(
                queued = buildQueued(state, category, role),
                displayName = "${state.person.firstName.trim()} ${state.person.lastName.trim()}".trim()
                    .ifBlank { t("Another registration") },
            )
            _state.update { it.copy(submitted = true, problems = emptyList()) }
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
                _state.update { it.copy(notice = t("To save for later, enter your email and password on the About step.")) }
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

    // ---- Village browser (alternative to the GPS point) ----

    /** Opens the browser for a site, starting with the provinces. */
    fun openVillageBrowser(site: Int) {
        _state.update { it.copy(browser = VillageBrowser(site = site, loading = true)) }
        viewModelScope.launch {
            try {
                val provinces = container.locations.provinces()
                _state.update { it.copy(browser = VillageBrowser(site = site, options = provinces)) }
            } catch (e: Exception) {
                _state.update { it.copy(browser = null, problems = listOf(t("Could not load the areas. Connect to the internet and try again."))) }
            }
        }
    }

    fun closeVillageBrowser() {
        _state.update { it.copy(browser = null) }
    }

    /** Going back one level in the browser. */
    fun browserBack() {
        val browser = _state.value.browser ?: return
        if (browser.path.isEmpty()) return closeVillageBrowser()
        val parentPath = browser.path.dropLast(1)
        openChild(browser.site, parentPath)
    }

    /** Picks an area. Districts, sectors and cells open their children; a village is set on the site. */
    fun chooseArea(area: AdminAreaDto) {
        val browser = _state.value.browser ?: return
        if (area.level == "VILLAGE") {
            updateSite(browser.site) { it.copy(village = area, villageIsExact = false) }
            _state.update {
                it.copy(browser = null, locateMessage = "Village: ${area.name}", problems = emptyList())
            }
            return
        }
        openChild(browser.site, browser.path + area)
    }

    private fun openChild(site: Int, path: List<AdminAreaDto>) {
        val parent = path.lastOrNull()
        _state.update { it.copy(browser = VillageBrowser(site = site, path = path, loading = true)) }
        viewModelScope.launch {
            try {
                val options = if (parent == null) container.locations.provinces() else container.locations.children(parent)
                _state.update { it.copy(browser = VillageBrowser(site = site, path = path, options = options)) }
            } catch (e: Exception) {
                _state.update { it.copy(browser = null, problems = listOf(t("Could not load the areas. Connect to the internet and try again."))) }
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
            ),
            sites = state.sites.map { site ->
                // Only the answers to questions that are asked are sent.
                val asked = site.answers.filterKeys { key ->
                    state.questions.firstOrNull { it.key == key }?.let { RegistrationRules.isAsked(it, site.answers) } ?: false
                }
                QueuedSite(
                    name = site.name.trim(),
                    villageId = site.village?.id,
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
            if (state.role == null) add(t("Choose a role."))
        }

        Step.ABOUT -> buildList {
            val p = state.person
            // A signed-in person's account details are already on the account.
            if (!state.signedIn) {
                if (p.firstName.isBlank()) add(t("Enter the first name."))
                if (p.lastName.isBlank()) add(t("Enter the last name."))
                RegistrationRules.phoneProblem(p.phone)?.let { add(it) }
                RegistrationRules.emailProblem(p.email)?.let { add(it) }
                RegistrationRules.passwordProblem(p.password)?.let { add(it) }
            }
            if (state.isFarmer) {
                RegistrationRules.nationalIdProblem(p.nationalId)?.let { add(it) }
                if (p.gender == null) add(t("Choose the gender."))
                RegistrationRules.dateProblem(p.dateOfBirth)?.let { add(it) }
                if (p.educationLevel == null) add(t("Choose the education level."))
                if (p.hasDisability == null) add(t("Answer the disability question."))
            }
            val m = state.membership
            if (m.isMember == null) add(t("Say whether you are a member of an association."))
            if (m.isMember == true && m.associationCode.isBlank()) add(t("Choose your association."))
            if (m.rdbRegistered == null) add(t("Say whether you are registered with RDB."))
            if (m.rdbRegistered == true && m.tin.filter { it.isDigit() }.length != 9) add(t("A TIN has 9 digits."))
        }

        Step.SITES -> buildList {
            state.sites.forEachIndexed { i, site ->
                val label = if (state.sites.size > 1) "Site ${i + 1}: " else ""
                if (site.name.isBlank()) add("${label}enter the name.")
                if (site.latitude == null || site.longitude == null) add("${label}record its location with GPS.")
                addAll(RegistrationRules.answerProblems(state.questions, site.answers).map { "$label$it" })
            }
        }

        Step.REVIEW -> buildList {
            state.helpers.forEachIndexed { i, h ->
                val label = "Data manager ${i + 1}: "
                if (h.name.isBlank()) add("${label}enter the name.")
                RegistrationRules.phoneProblem(h.phone)?.let { add("$label$it") }
                RegistrationRules.emailProblem(h.email)?.let { add("$label$it") }
                if (h.email.isBlank()) add("${label}enter the email. The invitation to sign in is sent there.")
                if (h.access.isBlank()) add("${label}choose what they can record.")
                if (h.sites.any { it >= state.sites.size }) add("${label}choose sites that exist.")
            }
            if (!state.declaration) add(t("Confirm that the information is correct to send the registration."))
        }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { RegistrationViewModel(container) }
        }
    }
}
