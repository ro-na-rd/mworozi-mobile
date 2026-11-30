package rw.mworozi.mobile.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import rw.mworozi.mobile.data.AuthRepository.RoleRefresh
import rw.mworozi.mobile.db.DecisionAction
import rw.mworozi.mobile.db.PendingDecision
import rw.mworozi.mobile.db.SyncStatus
import rw.mworozi.mobile.di.AppContainer
import rw.mworozi.mobile.domain.DecisionRules
import rw.mworozi.mobile.i18n.t
import rw.mworozi.mobile.net.MemberDetailDto
import rw.mworozi.mobile.net.MemberDto
import java.io.IOException

/** The statuses of a decision that is not finished yet. */
val OpenDecisionStatuses = setOf(SyncStatus.PENDING, SyncStatus.SENDING, SyncStatus.NEEDS_CHECK)

/** Decisions the app could not finish: refused by the server, or unclear after a stop. The person must look at them. */
val RefusedDecisionStatuses = setOf(SyncStatus.FAILED, SyncStatus.NEEDS_CHECK)

/** What the review list shows. [filter] is a registration status, or ALL. */
data class AdminListState(
    val loading: Boolean = true,
    val filter: String = FILTER_TO_REVIEW,
    val query: String = "",
    val members: List<MemberDto> = emptyList(),
    val fromCache: Boolean = false,
    val decisions: List<PendingDecision> = emptyList(),
    val message: String? = null,
    val needsSignIn: Boolean = false,
    /** False for a farmer's account, or when the role is not known yet and the phone is offline. */
    val isAdmin: Boolean = true,
    /** SYSTEM_ADMIN, NATIONAL_ADMIN or ASSOCIATION_ADMIN: only an association adds members by hand. */
    val adminRole: String? = null,
    val adminName: String? = null,
    val scope: String? = null,
) {
    companion object {
        const val FILTER_TO_REVIEW = "SUBMITTED"
        const val FILTER_ALL = "ALL"
    }
}

class AdminListViewModel(private val container: AppContainer, initialFilter: String = AdminListState.FILTER_TO_REVIEW) : ViewModel() {

    private val _state = MutableStateFlow(AdminListState(filter = initialFilter))
    val state: StateFlow<AdminListState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            container.admin.observeDecisions().collect { list -> _state.update { it.copy(decisions = list) } }
        }
        refresh()
    }

    /**
     * Adds one member by hand. [onResult] gets the message to show: the activation link when the member was added,
     * or the reasons the server gave.
     */
    fun addMember(form: rw.mworozi.mobile.net.AddMemberDto, consent: Boolean, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val outcome: Pair<String, Boolean> = try {
                val response = container.admin.addMember(form, consent)
                val result = response.body()
                if (response.isSuccessful && result != null && result.added > 0) {
                    val link = result.activations.firstOrNull()?.link.orEmpty()
                    (t("Member added.") + if (link.isNotBlank()) " ${t("Activation link")}: $link" else "") to true
                } else {
                    (memberProblems(response.errorBody()?.string()) ?: t("The member was not added. Check the fields and try again.")) to false
                }
            } catch (e: java.io.IOException) {
                t("No connection. Add the member when the phone is online.") to false
            }
            onResult(outcome.first)
            if (outcome.second) refresh()
        }
    }

    /** All the messages of an API error, one per line, without the field names. */
    private fun memberProblems(body: String?): String? = try {
        val messages = kotlinx.serialization.json.Json.parseToJsonElement(body.orEmpty()).let { root ->
            (root as? kotlinx.serialization.json.JsonObject)?.get("message")
        }
        val lines = when (messages) {
            is kotlinx.serialization.json.JsonArray -> messages.map { it.toString().trim('"').substringAfter(": ", it.toString().trim('"')) }
            is kotlinx.serialization.json.JsonPrimitive -> listOf(messages.content.substringAfter(": ", messages.content))
            else -> emptyList()
        }
        lines.filter { it.isNotBlank() }.joinToString("\n").ifBlank { null }
    } catch (e: Exception) {
        null
    }

    /** Checks the role (when online), then loads the list: from the server, or from the copy saved on this phone. */
    fun refresh() {
        viewModelScope.launch {
            if (!container.auth.isSignedIn) {
                _state.update { it.copy(loading = false, needsSignIn = true) }
                return@launch
            }
            _state.update { it.copy(loading = true, message = null) }
            if (container.auth.refreshRole() == RoleRefresh.SIGNED_OUT) {
                _state.update { it.copy(loading = false, needsSignIn = true) }
                return@launch
            }
            _state.update {
                it.copy(
                    isAdmin = container.auth.isAdmin,
                    adminRole = container.auth.adminRole,
                    adminName = container.auth.adminName,
                    scope = container.auth.adminScope,
                )
            }
            if (!container.auth.isAdmin) {
                _state.update { it.copy(loading = false) }
                return@launch
            }
            loadList()
            // Decisions made offline are sent now, if there is a connection.
            container.admin.requestSync()
        }
    }

    fun setFilter(filter: String) {
        _state.update { it.copy(filter = filter) }
        viewModelScope.launch { loadList() }
    }

    fun setQuery(query: String) = _state.update { it.copy(query = query) }

    fun signOut() = container.signOutAndForget()

    private suspend fun loadList() {
        val filter = _state.value.filter
        try {
            val loaded = container.admin.loadMembers(filter.takeIf { it != AdminListState.FILTER_ALL })
            _state.update { it.copy(loading = false, members = loaded.value, fromCache = loaded.fromCache) }
        } catch (e: IOException) {
            _state.update {
                it.copy(
                    loading = false,
                    message = t("No connection, and no list is saved on this phone yet. Connect once to load the registrations."),
                )
            }
        } catch (e: HttpException) {
            when (e.code()) {
                401 -> _state.update { it.copy(loading = false, needsSignIn = true) }
                403 -> _state.update { it.copy(loading = false, isAdmin = false) }
                else -> _state.update { it.copy(loading = false, message = t("The server is not available. Try again later.")) }
            }
        } catch (e: SerializationException) {
            _state.update { it.copy(loading = false, message = t("The server sent an answer the app does not understand.")) }
        }
    }

    companion object {
        fun factory(container: AppContainer, filter: String = AdminListState.FILTER_TO_REVIEW) = viewModelFactory {
            initializer { AdminListViewModel(container, filter) }
        }
    }
}

/** One registration in full, with the decisions waiting for it. */
data class AdminMemberState(
    val loading: Boolean = true,
    val detail: MemberDetailDto? = null,
    val fromCache: Boolean = false,
    /** Decisions on this registration (and its farms), newest first. */
    val decisions: List<PendingDecision> = emptyList(),
    val message: String? = null,
    val needsSignIn: Boolean = false,
)

class AdminMemberViewModel(private val container: AppContainer, private val reference: String) : ViewModel() {

    private val _state = MutableStateFlow(AdminMemberState())
    val state: StateFlow<AdminMemberState> = _state.asStateFlow()

    /**
     * Shows the full national ID after the administrator's own password. [onResult] gets the ID, or the message
     * to show when it was not shown.
     */
    fun revealNationalId(password: String, onResult: (nationalId: String?, problem: String?) -> Unit) {
        viewModelScope.launch {
            val outcome: Pair<String?, String?> = try {
                val response = container.admin.revealNationalId(reference, password)
                val id = response.body()?.nationalId
                if (response.isSuccessful && !id.isNullOrBlank()) {
                    id to null
                } else if (response.code() == 400) {
                    null to t("That password is not correct.")
                } else {
                    null to t("The national ID could not be shown. Try again.")
                }
            } catch (e: java.io.IOException) {
                null to t("No connection. Show the national ID when the phone is online.")
            }
            onResult(outcome.first, outcome.second)
        }
    }

    init {
        viewModelScope.launch {
            var sentBefore: Set<String>? = null
            container.admin.observeDecisions().collect { list ->
                val mine = list.filter { d -> d.reference == reference }
                _state.update { it.copy(decisions = mine) }
                // A decision just reached the server: the registration is reloaded, so the page shows it approved
                // (or rejected) instead of "To review" with the buttons again.
                val sent = mine.filter { it.status == SyncStatus.SENT }.map { it.id }.toSet()
                val newlySent = sentBefore?.let { sent - it }.orEmpty()
                sentBefore = sent
                if (newlySent.isNotEmpty()) {
                    _state.update { it.copy(message = null) }
                    load()
                }
            }
        }
        load()
    }

    fun load() {
        viewModelScope.launch {
            if (!container.auth.isSignedIn) {
                _state.update { it.copy(loading = false, needsSignIn = true) }
                return@launch
            }
            _state.update { it.copy(loading = true, message = null) }
            try {
                val loaded = container.admin.loadMember(reference)
                _state.update { it.copy(loading = false, detail = loaded.value, fromCache = loaded.fromCache) }
            } catch (e: IOException) {
                _state.update {
                    it.copy(
                        loading = false,
                        message = if (it.detail == null) t("No connection, and this registration is not saved on this phone.") else null,
                    )
                }
            } catch (e: HttpException) {
                when (e.code()) {
                    401 -> _state.update { it.copy(loading = false, needsSignIn = true) }
                    404 -> _state.update { it.copy(loading = false, message = t("This registration is not in your area, or no longer exists.")) }
                    else -> _state.update { it.copy(loading = false, message = t("The server is not available. Try again later.")) }
                }
            } catch (e: SerializationException) {
                _state.update { it.copy(loading = false, message = t("The server sent an answer the app does not understand.")) }
            }
        }
    }

    /** Approves the registration. Saved on this phone at once; sent when there is a connection. */
    fun approve() {
        val name = nameOf()
        decide(null, DecisionAction.APPROVE, null, "${t("Approve")} · $name")
    }

    /** Rejects the registration, with the reason the farmer reads. The note is checked first. */
    fun reject(note: String) {
        if (DecisionRules.noteProblem(note) != null) {
            _state.update { it.copy(message = DecisionRules.noteProblem(note)) }
            return
        }
        decide(null, DecisionAction.REJECT, note, "${t("Reject")} · ${nameOf()}")
    }

    /** Approves a farm added after the registration was approved. */
    fun approveSite(siteId: String, siteName: String) {
        decide(siteId, DecisionAction.APPROVE, null, "${t("Approve")} · $siteName")
    }

    fun rejectSite(siteId: String, siteName: String, note: String) {
        if (DecisionRules.noteProblem(note) != null) {
            _state.update { it.copy(message = DecisionRules.noteProblem(note)) }
            return
        }
        decide(siteId, DecisionAction.REJECT, note, "${t("Reject")} · $siteName")
    }

    fun dismiss(id: String) {
        viewModelScope.launch { container.admin.dismiss(id) }
    }

    private fun decide(siteId: String?, action: String, note: String?, label: String) {
        viewModelScope.launch {
            val queued = container.admin.decide(reference, siteId, action, note, label)
            _state.update {
                it.copy(
                    message = if (queued) {
                        t("Saved on this phone. It is sent now, or as soon as the phone is online.")
                    } else {
                        t("A decision on this is already waiting to be sent.")
                    },
                )
            }
            if (queued) container.admin.requestSync()
        }
    }

    private fun nameOf(): String = _state.value.detail?.let { "${it.firstName} ${it.lastName}".trim() } ?: reference

    companion object {
        fun factory(container: AppContainer, reference: String) = viewModelFactory {
            initializer { AdminMemberViewModel(container, reference) }
        }
    }
}
