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
import retrofit2.HttpException
import rw.mworozi.mobile.db.PendingBatch
import rw.mworozi.mobile.db.PendingRecord
import rw.mworozi.mobile.db.SyncStatus
import rw.mworozi.mobile.di.AppContainer
import rw.mworozi.mobile.domain.EGG_RECORDS_FROM_DAY
import rw.mworozi.mobile.domain.MORTALITY_CAUSES
import rw.mworozi.mobile.domain.RecordKind
import rw.mworozi.mobile.domain.RecordRules
import rw.mworozi.mobile.domain.TIMES_OF_DAY
import rw.mworozi.mobile.domain.keepsFlocks
import rw.mworozi.mobile.domain.suggestedFeed
import rw.mworozi.mobile.net.BatchDto
import rw.mworozi.mobile.net.OptionDto
import rw.mworozi.mobile.net.BatchScheduleDto
import rw.mworozi.mobile.net.HealthConcernDto
import rw.mworozi.mobile.net.QuarterlyDto
import rw.mworozi.mobile.net.SalesDto
import rw.mworozi.mobile.net.VetRequestDto
import rw.mworozi.mobile.net.EggProductionDto
import rw.mworozi.mobile.net.FeedInventoryDto
import rw.mworozi.mobile.net.FarmDto
import rw.mworozi.mobile.net.FarmRecordDto
import rw.mworozi.mobile.net.PoultryDashboardDto
import java.io.IOException
import java.time.LocalDate

/** The "New batch" form: the same fields the web asks for. */
data class BatchForm(
    val house: String = "1",
    val breed: String = "",
    val chickSource: String = "HATCHERY",
    val hatchery: String = "",
    val sourceRef: String = "",
    val chicks: String = "",
    val deadOnArrival: String = "",
    val placedOn: String = LocalDate.now().toString(),
    /** Layer flocks: when the chicks hatched. */
    val hatchedOn: String = "",
    val problems: List<String> = emptyList(),
)

/** The sections of a farm's page. */
enum class FarmTab { OVERVIEW, RECORDS, EGGS, FEED, SALES, HEALTH, VETS, REPORTS }

data class FarmsUiState(
    val loading: Boolean = true,
    val farms: List<FarmDto> = emptyList(),
    /** True when the list is what was saved last time, because the phone is offline. */
    val fromCache: Boolean = false,
    val message: String? = null,
    /** The session is gone: the screen should send the person to sign in. */
    val needsSignIn: Boolean = false,
)

class FarmsViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(FarmsUiState())
    val state: StateFlow<FarmsUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        _state.update { it.copy(loading = true, message = null) }
        viewModelScope.launch {
            try {
                val loaded = container.farms.loadFarms()
                _state.update {
                    it.copy(
                        loading = false,
                        farms = loaded.value,
                        fromCache = loaded.fromCache,
                        message = if (loaded.fromCache) t("Offline: showing the farms saved on this phone.") else null,
                    )
                }
            } catch (e: HttpException) {
                if (e.code() == 401) {
                    container.auth.signOut()
                    _state.update { it.copy(loading = false, needsSignIn = true) }
                } else {
                    _state.update { it.copy(loading = false, message = t("The server is not available. Try again later.")) }
                }
            } catch (e: IOException) {
                _state.update { it.copy(loading = false, message = t("No connection, and no farms saved on this phone yet.")) }
            }
        }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { FarmsViewModel(container) }
        }
    }
}

data class FarmUiState(
    val loading: Boolean = true,
    val farm: FarmDto? = null,
    /** The batches and totals (poultry farms). Null until loaded, or when the farm is not a poultry farm. */
    val dashboard: PoultryDashboardDto? = null,
    val feed: FeedInventoryDto? = null,
    val eggs: EggProductionDto? = null,
    val sales: SalesDto? = null,
    val vaccinations: List<BatchScheduleDto> = emptyList(),
    val concerns: List<HealthConcernDto> = emptyList(),
    val vetRequests: List<VetRequestDto> = emptyList(),
    val quarterly: QuarterlyDto? = null,
    val tab: FarmTab = FarmTab.OVERVIEW,
    val pendingBatches: List<PendingBatch> = emptyList(),
    val breedOptions: List<OptionDto> = emptyList(),
    val batchForm: BatchForm? = null,
    /** Records the server already has for this farm. */
    val records: List<FarmRecordDto> = emptyList(),
    val recordsFromCache: Boolean = false,
    /** Records entered on this phone that are not yet sent (sent ones appear in the server list). */
    val pending: List<PendingRecord> = emptyList(),
    val kind: RecordKind? = null,
    /** The batch chosen for the record. Null: none chosen yet. */
    val batchId: String? = null,
    val recordedOn: String = LocalDate.now().toString(),
    val quantity: String = "",
    val note: String = "",
    /** Extra fields of the chosen kind, by name: cause, feedType, chicksWeighed, broken, rejected, timeOfDay, humidity. */
    val details: Map<String, String> = emptyMap(),
    val problems: List<String> = emptyList(),
    val message: String? = null,
    val needsSignIn: Boolean = false,
) {
    val layer: Boolean get() = keepsFlocks(farm?.production)

    /** Batches still on the farm (not closed). */
    val activeBatches: List<BatchDto> get() = dashboard?.batches.orEmpty().filter { it.closedOn == null }

    /** The record kinds this farm keeps: eggs and temperature only on flock farms. */
    val kinds: List<RecordKind> get() = RecordKind.entries.filter { !it.layersOnly || layer }

    /** The batches the chosen kind can be recorded on. Eggs only come from flocks old enough to lay. */
    val eligibleBatches: List<BatchDto>
        get() = if (kind == RecordKind.EGGS) activeBatches.filter { it.ageDays >= EGG_RECORDS_FROM_DAY } else activeBatches
}

class FarmViewModel(private val container: AppContainer, private val farmId: String) : ViewModel() {

    private val _state = MutableStateFlow(FarmUiState())
    val state: StateFlow<FarmUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            container.farms.observePending(farmId).collect { items ->
                _state.update { it.copy(pending = items.filter { item -> item.status != SyncStatus.SENT }) }
            }
        }
        viewModelScope.launch {
            container.farms.observePendingBatches(farmId).collect { items ->
                _state.update { it.copy(pendingBatches = items.filter { item -> item.status != SyncStatus.SENT }) }
            }
        }
        load()
    }

    fun load() {
        _state.update { it.copy(loading = true) }
        viewModelScope.launch {
            try {
                val dashboard = container.farms.loadPoultry(farmId)
                // Breeds come from the bundled lists, so this works offline too.
                val breeds = runCatching {
                    container.reference.options("poultry-breeds-${dashboard.value.farm.production ?: "broiler"}").options.orEmpty()
                }.getOrDefault(emptyList())
                val records = container.farms.loadRecords(farmId)
                // Feed and eggs are optional: a farm without them still shows its batches and records.
                val feed = runCatching { container.farms.loadFeed(farmId) }.getOrNull()
                val eggs = runCatching { container.farms.loadEggs(farmId) }.getOrNull()
                val sales = runCatching { container.farms.loadSales(farmId) }.getOrNull()
                val vaccinations = runCatching { container.farms.loadVaccinations(farmId) }.getOrNull()
                val concerns = runCatching { container.farms.loadConcerns(farmId) }.getOrNull()
                val vets = runCatching { container.farms.loadVetRequests(farmId) }.getOrNull()
                val quarterly = runCatching { container.farms.loadQuarterly(farmId) }.getOrNull()
                _state.update {
                    it.copy(
                        loading = false,
                        farm = dashboard.value.farm,
                        dashboard = dashboard.value,
                        breedOptions = breeds,
                        records = records.value,
                        feed = feed?.value,
                        eggs = eggs?.value,
                        sales = sales?.value,
                        vaccinations = vaccinations?.value.orEmpty(),
                        concerns = concerns?.value.orEmpty(),
                        vetRequests = vets?.value.orEmpty(),
                        quarterly = quarterly?.value,
                        recordsFromCache = records.fromCache || dashboard.fromCache,
                        message = if (records.fromCache || dashboard.fromCache) t("Offline: showing what was saved on this phone.") else null,
                    )
                }
            } catch (e: HttpException) {
                when (e.code()) {
                    401 -> {
                        container.auth.signOut()
                        _state.update { it.copy(loading = false, needsSignIn = true) }
                    }
                    400, 404, 409, 422 -> _state.update {
                        it.copy(loading = false, message = t("This farm is not a poultry farm, so the phone app cannot show its batches yet."))
                    }
                    else -> _state.update { it.copy(loading = false, message = t("The server is not available. Try again later.")) }
                }
            } catch (e: IOException) {
                _state.update { it.copy(loading = false, message = t("No connection, and no records saved on this phone yet.")) }
            }
        }
    }

    fun onKind(kind: RecordKind) = _state.update { s ->
        s.copy(kind = kind, problems = emptyList(), details = defaultDetails(kind, s, batchId = s.batchId), batchId = null)
    }

    fun onBatch(batchId: String) = _state.update { s ->
        s.copy(batchId = batchId, problems = emptyList(), details = defaultDetails(s.kind, s, batchId = batchId))
    }

    fun selectTab(tab: FarmTab) = _state.update { it.copy(tab = tab) }

    // ---- New batch (poultry farms) ----

    fun openBatchForm() = _state.update { it.copy(batchForm = BatchForm()) }

    fun closeBatchForm() = _state.update { it.copy(batchForm = null) }

    fun retryBatch(id: String) {
        viewModelScope.launch { container.farms.requeueBatch(id) }
    }

    fun onBatchField(name: String, value: String) = _state.update { s ->
        val form = s.batchForm ?: return@update s
        val updated = when (name) {
            "house" -> form.copy(house = value)
            "breed" -> form.copy(breed = value)
            "chickSource" -> form.copy(chickSource = value)
            "hatchery" -> form.copy(hatchery = value)
            "sourceRef" -> form.copy(sourceRef = value)
            "chicks" -> form.copy(chicks = value)
            "deadOnArrival" -> form.copy(deadOnArrival = value)
            "placedOn" -> form.copy(placedOn = value)
            "hatchedOn" -> form.copy(hatchedOn = value)
            else -> form
        }
        s.copy(batchForm = updated.copy(problems = emptyList()))
    }

    fun saveBatch() {
        val state = _state.value
        val farm = state.farm ?: return
        val form = state.batchForm ?: return
        val problems = mutableListOf<String>()
        val house = form.house.trim().toIntOrNull()
        if (house == null || house < 1) problems += "Enter the house number (1 or more)."
        val chicks = form.chicks.trim().toIntOrNull()
        if (chicks == null || chicks < 1) problems += "Enter how many chicks were placed (1 or more)."
        val dead = form.deadOnArrival.trim().ifEmpty { "0" }.toIntOrNull()
        if (dead == null || dead < 0 || (chicks != null && dead > chicks)) problems += "Dead on arrival must be a number, not more than the chicks placed."
        val placed = runCatching { LocalDate.parse(form.placedOn.trim()) }.getOrNull()
        if (placed == null) problems += "Enter the placement date as YYYY-MM-DD."
        else if (placed.isAfter(LocalDate.now())) problems += "The placement date cannot be in the future."
        // The server needs the hatchery or supplier for every batch.
        if (form.hatchery.isBlank()) problems += "Enter the hatchery or supplier the chicks came from."
        // Layer flocks also need the hatch date.
        val hatched = form.hatchedOn.trim().takeIf { it.isNotEmpty() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (state.layer && hatched == null) problems += "Enter the date the chicks hatched (YYYY-MM-DD)."
        if (problems.isNotEmpty() || house == null || chicks == null || dead == null) {
            _state.update { it.copy(batchForm = form.copy(problems = problems)) }
            return
        }
        val body = rw.mworozi.mobile.net.NewBatchDto(
            house = house,
            breed = form.breed.ifBlank { null },
            chickSource = form.chickSource,
            hatchery = form.hatchery.trim(),
            sourceRef = form.sourceRef.trim().ifBlank { null },
            chicksPlaced = chicks,
            deadOnArrival = dead.takeIf { it > 0 },
            placedOn = placed.toString(),
            hatchedOn = hatched?.toString(),
        )
        viewModelScope.launch {
            container.farms.enqueueBatch(farm, body, "House $house · $chicks chicks")
            _state.update { it.copy(batchForm = null, message = "Batch saved on this phone. It is sent when there is a connection.") }
        }
    }

    fun onDate(value: String) = _state.update { it.copy(recordedOn = value, problems = emptyList()) }
    fun onQuantity(value: String) = _state.update { it.copy(quantity = value, problems = emptyList()) }
    fun onNote(value: String) = _state.update { it.copy(note = value, problems = emptyList()) }
    fun onDetail(key: String, value: String) = _state.update { it.copy(details = it.details + (key to value), problems = emptyList()) }

    /** Starting values for the extra fields of a kind (as the web does), e.g. the usual feed for the batch's age. */
    private fun defaultDetails(kind: RecordKind?, s: FarmUiState, batchId: String?): Map<String, String> {
        val batch = s.activeBatches.firstOrNull { it.id == batchId } ?: s.activeBatches.singleOrNull()
        return when (kind) {
            RecordKind.MORTALITY -> mapOf("cause" to MORTALITY_CAUSES.first())
            RecordKind.FEED -> mapOf("feedType" to suggestedFeed(s.layer, batch?.ageDays))
            RecordKind.TEMPERATURE -> mapOf("timeOfDay" to TIMES_OF_DAY.first())
            else -> emptyMap()
        }
    }

    fun save() {
        val current = _state.value
        val farm = current.farm
        if (farm == null) {
            _state.update { it.copy(message = t("The farm is not loaded yet. Connect once and try again.")) }
            return
        }
        if (!farm.approved) {
            _state.update { it.copy(message = t("This farm is not approved yet, so it cannot keep records.")) }
            return
        }

        val problems = RecordRules.problems(current.kind, current.recordedOn, current.quantity, current.note, current.details).toMutableList()
        val kind = current.kind
        val eligible = current.eligibleBatches
        val batchId = current.batchId ?: eligible.singleOrNull()?.id
        if (kind != null) {
            if (eligible.isEmpty()) {
                problems += if (kind == RecordKind.EGGS) t("No flock is old enough to lay yet.") else t("There is no active batch to record this on.")
            } else if (batchId == null) {
                problems += t("Choose the batch.")
            }
        }
        if (problems.isNotEmpty() || kind == null) {
            _state.update { it.copy(problems = problems) }
            return
        }

        val quantity = current.quantity.trim().replace(",", "").toDouble()
        val details = RecordRules.detailsJson(kind, current.details)
        viewModelScope.launch {
            container.farms.enqueueRecord(farm, kind, batchId, current.recordedOn, quantity, current.note, details)
            _state.update {
                it.copy(
                    quantity = "",
                    note = "",
                    problems = emptyList(),
                    message = t("Saved on this phone. It is sent as soon as there is a connection."),
                )
            }
        }
    }

    companion object {
        fun factory(container: AppContainer, farmId: String) = viewModelFactory {
            initializer { FarmViewModel(container, farmId) }
        }
    }
}
