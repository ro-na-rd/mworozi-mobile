package rw.mworozi.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ktor.client.plugins.ResponseException
import kotlinx.io.IOException
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import rw.mworozi.mobile.data.KeyValueStore
import rw.mworozi.mobile.data.cached
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.i18n.t
import rw.mworozi.mobile.net.BeeDashboardDto
import rw.mworozi.mobile.net.FarmDto
import rw.mworozi.mobile.net.HoneyBusinessDto
import rw.mworozi.mobile.net.HoneyTraceDto
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.PigFarmDto
import rw.mworozi.mobile.net.PoultryDashboardDto

/** Which dashboard a farm or business opens, as the web's farmer portal chooses its menu. */
enum class FarmerBoard { POULTRY, PIGGERY, BEEKEEPER, HONEY, HATCHERY, FEED, SLAUGHTER, PROVIDER, OTHER }

private data class TraceLookupState(
    val loading: Boolean = false,
    val value: HoneyTraceDto? = null,
    val message: String? = null,
)

fun farmerBoard(farm: FarmDto): FarmerBoard {
    val farmer = farm.role == null || farm.role == "farmer"
    return when {
        farmer && farm.category == "poultry" -> FarmerBoard.POULTRY
        farmer && farm.category == "piggery" -> FarmerBoard.PIGGERY
        farmer && farm.category == "apiculture" -> FarmerBoard.BEEKEEPER
        farm.role == "collector" || farm.role == "processor" -> FarmerBoard.HONEY
        farm.role == "hatchery" || (farm.role == "importer" && farm.category == "poultry") -> FarmerBoard.HATCHERY
        farm.role == "feed" -> FarmerBoard.FEED
        farm.role == "slaughter" -> FarmerBoard.SLAUGHTER
        farm.role == "vet" -> FarmerBoard.PROVIDER
        else -> FarmerBoard.OTHER
    }
}

/**
 * A farmer's or business's dashboard for one farm, as the designs' farmer portals (D5 broiler, D5d layer, D5l pig
 * breeding, fattening, D5c beekeeping, D5g/D5h honey, D5e hatchery, D5i feed mill, D5k slaughterhouse, D6 provider):
 * the figures at the top, what needs attention, and the main lists. Read from the server and kept on the phone, so
 * it opens offline with the last copy. Shared by Android and iOS.
 */
@Composable
fun FarmerDashboardScreen(
    api: MworoziHttpApi,
    store: KeyValueStore,
    json: Json,
    farm: FarmDto,
    firstName: String,
    onBack: (() -> Unit)?,
    onSessionEnded: () -> Unit = {},
) {
    val board = farmerBoard(farm)
    // Pig farmers get the prototype's Pig app (P1–P9): home, my pigs, record, reports, more.
    if (board == FarmerBoard.PIGGERY) {
        PigAppScreen(api, store, json, farm, firstName, onBack, onSessionEnded)
        return
    }
    // Broiler and layer farmers get the prototype's Broiler app (B1–B7) and Layer app (L1–L8).
    if (board == FarmerBoard.POULTRY) {
        PoultryAppScreen(api, store, json, farm, firstName, onBack, onSessionEnded)
        return
    }
    var refresh by remember { mutableStateOf(0) }
    var loading by remember(farm.id) { mutableStateOf(true) }
    var fromCache by remember(farm.id) { mutableStateOf(false) }
    var message by remember(farm.id) { mutableStateOf<String?>(null) }
    var poultry by remember(farm.id) { mutableStateOf<PoultryDashboardDto?>(null) }
    var pigs by remember(farm.id) { mutableStateOf<PigFarmDto?>(null) }
    var bees by remember(farm.id) { mutableStateOf<BeeDashboardDto?>(null) }
    var honey by remember(farm.id) { mutableStateOf<HoneyBusinessDto?>(null) }
    var page by remember(farm.id) { mutableStateOf<JsonObject?>(null) }
    var traceCode by remember(farm.id) { mutableStateOf("") }
    var traceState by remember(farm.id) { mutableStateOf(TraceLookupState()) }
    var traceRequestId by remember(farm.id) { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(farm.id, refresh) {
        loading = true
        message = null
        suspend fun <T> load(key: String, serializer: KSerializer<T>, fetch: suspend () -> T): T? = try {
            val r = cached("farmer.board.$key", serializer, store, json, fetch)
            fromCache = r.fromCache
            message = r.warning
            r.value
        } catch (e: ResponseException) {
            when (e.response.status.value) {
                401 -> onSessionEnded()
                403 -> message = t("This farm is waiting for approval. Its dashboard opens once it is approved.")
                404 -> message = t("This farm is not found. It may have been removed.")
                else -> message = t("The server is not available. Try again later.")
            }
            null
        } catch (e: IOException) {
            message = t("No connection, and nothing is saved on this phone yet. Connect once to load it.")
            null
        } catch (e: SerializationException) {
            message = t("The server sent an answer the app does not understand.")
            null
        }
        when (board) {
            FarmerBoard.POULTRY -> poultry = load("poultry.${farm.id}", PoultryDashboardDto.serializer()) { api.poultryDashboard(farm.id) }
            FarmerBoard.PIGGERY -> pigs = load("piggery.${farm.id}", PigFarmDto.serializer()) { api.piggery(farm.id) }
            FarmerBoard.BEEKEEPER -> bees = load("bees", BeeDashboardDto.serializer()) { api.beeDashboard() }
            FarmerBoard.HONEY -> honey = load("honey.${farm.id}", HoneyBusinessDto.serializer()) { api.honeyBusiness(farm.id) }
            FarmerBoard.HATCHERY, FarmerBoard.FEED, FarmerBoard.SLAUGHTER, FarmerBoard.PROVIDER -> {
                val kind = when (board) {
                    FarmerBoard.HATCHERY -> "hatchery"
                    FarmerBoard.FEED -> "feed-mill"
                    FarmerBoard.SLAUGHTER -> "slaughterhouse"
                    else -> "provider"
                }
                page = load("$kind.${farm.id}", JsonObject.serializer()) { api.businessPage(farm.id, kind) }
            }
            FarmerBoard.OTHER -> Unit
        }
        loading = false
    }

    fun lookupHoneyTrace() {
        val code = traceCode.trim()
        if (code.isBlank() || traceState.loading) return
        traceRequestId += 1
        val requestId = traceRequestId
        traceState = TraceLookupState(loading = true)
        scope.launch {
            fun updateIfCurrent(state: TraceLookupState) {
                if (traceRequestId == requestId) traceState = state
            }
            try {
                updateIfCurrent(TraceLookupState(value = api.honeyTrace(code)))
            } catch (e: ResponseException) {
                when (e.response.status.value) {
                    401 -> {
                        updateIfCurrent(TraceLookupState(message = t("Your session has ended. Sign in again.")))
                        onSessionEnded()
                    }
                    403 -> updateIfCurrent(TraceLookupState(message = t("Your account cannot view this trace.")))
                    404 -> updateIfCurrent(TraceLookupState(message = t("Trace not found.")))
                    else -> updateIfCurrent(TraceLookupState(message = t("Could not load trace. Try again later.")))
                }
            } catch (e: IOException) {
                updateIfCurrent(TraceLookupState(message = t("Connect to the internet to trace this batch.")))
            } catch (e: SerializationException) {
                updateIfCurrent(TraceLookupState(message = t("The server sent an answer the app does not understand.")))
            }
        }
    }

    // A beekeeper logging a harvest, or requesting a vet, takes over the screen, as Pig/Poultry's own screens do;
    // "Back" returns here.
    var openHarvests by remember(farm.id) { mutableStateOf(false) }
    if (openHarvests) {
        BeeHarvestPage(api = api, store = store, json = json, onSessionEnded = onSessionEnded, onBack = { openHarvests = false })
        return
    }
    var openVet by remember(farm.id) { mutableStateOf(false) }
    if (openVet) {
        VetRequestPage(api, store, json, farm, onSessionEnded) { openVet = false }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color(0xFFFAFAFA)),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        onBack?.let { back ->
            item {
                TextButton(onClick = back, contentPadding = PaddingValues(horizontal = 4.dp)) {
                    Text("← " + t("My farms"), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Navy)
                }
            }
        }
        item { FarmHeading(farm, firstName, board, fromCache) }
        message?.let { item { DashNote(it) } }
        val hasData = poultry != null || pigs != null || bees != null || honey != null || page != null
        if (loading && !hasData) {
            item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = D3Navy) } }
        }
        when (board) {
            FarmerBoard.POULTRY -> poultry?.let { poultryBoard(it) }
            FarmerBoard.PIGGERY -> pigs?.let { pigBoard(it, fattening = farm.production == "meat") }
            FarmerBoard.BEEKEEPER -> bees?.let {
                beeBoard(
                    data = it,
                    traceCode = traceCode,
                    traceState = traceState,
                    onTraceCodeChange = { code ->
                        traceCode = code
                        traceRequestId += 1
                        traceState = TraceLookupState()
                    },
                    onTrace = ::lookupHoneyTrace,
                    onOpenHarvests = { openHarvests = true },
                    onOpenVet = { openVet = true },
                )
            }
            FarmerBoard.HONEY -> honey?.let { honeyBoard(it) }
            FarmerBoard.HATCHERY, FarmerBoard.FEED, FarmerBoard.SLAUGHTER, FarmerBoard.PROVIDER -> page?.let { businessBoard(it) }
            FarmerBoard.OTHER -> item {
                DashNote(t("The dashboard for this kind of business is on the web for now. Your registration and farm details are below."))
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DashButton(if (loading) t("Loading…") else t("Refresh"), enabled = !loading) { refresh++ }
                if (fromCache) DashMuted(t("Saved on this phone. It updates when the phone is online."))
            }
        }
    }
}

@Composable
private fun FarmHeading(farm: FarmDto, firstName: String, board: FarmerBoard, fromCache: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(t(boardTitle(board, farm)), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = D3Navy)
        Text(
            if (firstName.isNotBlank()) "${t("Welcome")}, $firstName" else farm.name,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.SemiBold,
            color = D3Ink,
        )
        DashMuted(
            listOfNotNull(farm.name.takeIf { firstName.isNotBlank() }, farm.code, farm.association, if (fromCache) t("saved on this phone") else null)
                .filter { it.isNotBlank() }
                .joinToString(" · "),
        )
    }
}

private fun boardTitle(board: FarmerBoard, farm: FarmDto): String = when (board) {
    FarmerBoard.POULTRY -> if (farm.production == "layer") "Layer farmer dashboard" else "Broiler farmer dashboard"
    FarmerBoard.PIGGERY -> if (farm.production == "meat") "Pig fattening farmer dashboard" else "Pig breeding farmer dashboard"
    FarmerBoard.BEEKEEPER -> "Beekeeper dashboard"
    FarmerBoard.HONEY -> if (farm.role == "processor") "Honey processor dashboard" else "Honey collector dashboard"
    FarmerBoard.HATCHERY -> if (farm.role == "importer") "Importer dashboard" else "Hatchery dashboard"
    FarmerBoard.FEED -> "Feed miller dashboard"
    FarmerBoard.SLAUGHTER -> "Slaughterhouse dashboard"
    FarmerBoard.PROVIDER -> "Extension and veterinary provider dashboard"
    FarmerBoard.OTHER -> "Business dashboard"
}

// ---------- poultry (D5, D5d) ----------

private fun LazyListScope.poultryBoard(d: PoultryDashboardDto) {
    item {
        DashPanel(t("This farm")) {
            DashTiles(
                listOf(
                    DashTile(t("Chicks on farm"), dashCount(d.chicksOnFarm), t("in active batches")),
                    DashTile(t("Active batches"), dashCount(d.activeBatches), d.nextBatchCode?.let { t("next batch") + " $it" }.orEmpty()),
                    DashTile(t("Mortality"), "${dashDecimal(d.mortalityRate)}%", "${dashCount(d.dead)} " + t("of") + " ${dashCount(d.placed)} " + t("placed")),
                    DashTile(t("Chicks placed"), dashCount(d.placed), t("all batches")),
                ),
            )
        }
    }
    item {
        DashPanel(t("Batches"), t("Newest first")) {
            if (d.batches.isEmpty()) DashMuted(t("No batch yet. Register the first placement of chicks."))
            d.batches.sortedByDescending { it.placedOn }.take(8).forEach { b ->
                ListRow(
                    title = b.code,
                    lines = listOf(
                        listOfNotNull(b.houseName ?: "${t("House")} ${b.house}", "${t("Day")} ${b.ageDays}").joinToString(" · "),
                        "${dashCount(b.currentChicks)} " + t("birds now") + " · ${dashCount(b.mortality)} " + t("dead") + " · " + t("placed") + " ${b.placedOn}",
                    ),
                    badge = null,
                )
            }
        }
    }
}

// ---------- piggery (D5l breeding, fattening): the web's figures ----------

private const val CHECK_AFTER = 21L
private const val WEAN_AFTER = 28L

private fun LazyListScope.pigBoard(s: PigFarmDto, fattening: Boolean) {
    val today = s.today.ifBlank { "9999-12-31" }
    val monthStart = today.take(8) + "01"
    val inMonth = { d: String? -> d != null && d >= monthStart && d <= today }
    val litters = s.services.filter { inMonth(it.farrowed) }
    val alive = litters.sumOf { it.alive ?: 0 }
    val sold = s.moves.filter { it.type != "Bought in" && it.status == "Delivered" && inMonth(it.date) }.sumOf { it.pigs }
    val planned = s.moves.filter { it.status == "Planned" || it.status == "In transit" }.sumOf { it.pigs }
    val boughtIn = s.moves.filter { it.type == "Bought in" && inMonth(it.date) }.sumOf { it.pigs }
    val deaths = s.deaths.filter { inMonth(it.date) }
    val rate = if (s.herd.size + deaths.size > 0) deaths.size * 100.0 / (s.herd.size + deaths.size) else null
    val soon = addDays(today, 14)
    val categories = s.herd.groupBy { it.category }.mapValues { it.value.size }.entries.sortedByDescending { it.value }

    val alerts = buildList {
        s.alerts.filter { it.status != "Closed" }.forEach { add(Notice(it.date, "${it.type} · ${it.condition}", "${it.pigs} " + t("pigs affected") + " · ${it.deaths} " + t("deaths"), DashTone.WARN)) }
        s.concerns.filter { it.status != "Resolved" }.forEach { add(Notice(it.date, listOfNotNull(it.issue, it.tag).joinToString(" · "), it.vet?.let { v -> t("Vet") + ": $v" } ?: it.status, DashTone.WARN)) }
        s.deaths.filter { it.date >= addDays(today, -14) }.forEach { add(Notice(it.date, t("Death recorded") + " · ${it.category}", it.cause.orEmpty(), DashTone.WARN)) }
        s.vaccinations.filter { it.done == null && it.due < today }.forEach { add(Notice(it.due, t("Overdue") + " · ${it.name}", it.who.orEmpty(), DashTone.WARN)) }
        s.services.filter { it.status == "Served" && addDays(it.date, CHECK_AFTER) < today }
            .forEach { add(Notice(addDays(it.date, CHECK_AFTER), t("Overdue") + " · " + t("Pregnancy check") + " · ${it.sow}", t("Served") + " ${it.date}", DashTone.WARN)) }
    }.sortedByDescending { it.date }
    val tasks = buildList {
        s.services.filter { it.status == "Served" && addDays(it.date, CHECK_AFTER) in today..soon }
            .forEach { add(Notice(addDays(it.date, CHECK_AFTER), t("Pregnancy check") + " · ${it.sow}", t("Served") + " ${it.date}", DashTone.PLAIN, "Breeding")) }
        s.services.filter { it.farrowed == null && it.expected != null && it.expected in today..soon }
            .forEach { add(Notice(it.expected!!, t("Farrowing expected") + " · ${it.sow}", it.semen.orEmpty(), DashTone.PLAIN, "Breeding")) }
        s.services.filter { it.farrowed != null && addDays(it.farrowed, WEAN_AFTER) in today..soon }
            .forEach { add(Notice(addDays(it.farrowed!!, WEAN_AFTER), t("Weaning and weighing") + " · ${it.sow}", "${it.alive ?: 0} " + t("piglets born alive"), DashTone.PLAIN, "Breeding")) }
        s.vaccinations.filter { it.done == null && it.due in today..soon }
            .forEach { add(Notice(it.due, it.name, it.who.orEmpty(), DashTone.PLAIN, "Vaccination")) }
        s.moves.filter { (it.status == "Planned" || it.status == "In transit") && it.date <= soon }
            .forEach { add(Notice(it.date, "${it.type} · ${it.pigs} " + t("pigs") + (it.recipient?.let { r -> " → $r" } ?: ""), it.destination.orEmpty(), DashTone.PLAIN, "Sale")) }
    }.sortedBy { it.date }

    item {
        DashPanel(t("This month"), "$monthStart → $today") {
            DashTiles(
                listOf(
                    DashTile(
                        t("Total pigs"),
                        dashCount(s.herd.size),
                        categories.take(3).joinToString(" · ") { (c, n) -> "$n ${c.lowercase()}" },
                    ),
                    if (fattening) {
                        DashTile(t("Pigs bought in"), dashCount(boughtIn), t("received from breeding farms"))
                    } else {
                        DashTile(t("New births"), dashCount(alive), t("piglets born alive") + " · ${litters.size} " + t("litters"))
                    },
                    DashTile(t("Sold pigs"), dashCount(sold), t("delivered") + " · $planned " + t("more in planned sales")),
                    DashTile(t("Mortality rate"), rate?.let { "${dashDecimal(it)}%" } ?: t("Not calculated"), "${deaths.size} " + t("deaths")),
                    DashTile(
                        t("Upcoming events"),
                        dashCount(tasks.size),
                        t("next 14 days") + (if (fattening) "" else " · ${tasks.count { it.kind == "Breeding" }} " + t("breeding")) +
                            " · ${tasks.count { it.kind == "Vaccination" }} " + t("vaccination"),
                    ),
                ),
            )
        }
    }
    item { NoticePanel(t("Alerts"), t("Health alerts and overdue tasks"), alerts, t("No alerts. Health concerns, deaths and overdue tasks show here.")) }
    item { NoticePanel(t("Upcoming tasks"), t("Next 14 days"), tasks, t("Nothing due in the next 14 days.")) }
    item {
        DashPanel(t("Herd by category"), t("Pigs") + " · $today") {
            if (categories.isEmpty()) DashMuted(t("No pig is registered yet."))
            BarList(categories.map { (c, n) -> c to n }, max = categories.maxOfOrNull { it.value } ?: 1)
        }
    }
    item {
        DashPanel(t("Pigs per pig house"), t("Pigs and capacity")) {
            if (s.pens.isEmpty()) DashMuted(t("Start by adding your pig houses (pens) with how many pigs each holds."))
            s.pens.forEach { pen ->
                val now = s.herd.count { it.pen == pen.id }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(pen.name, fontSize = 12.sp, color = D3Ink, modifier = Modifier.width(110.dp), maxLines = 1)
                    Meter(now.toFloat() / (pen.capacity.takeIf { it > 0 } ?: 1), Modifier.weight(1f))
                    Text("$now / ${pen.capacity}", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = D3Ink)
                }
            }
        }
    }
    item {
        DashPanel(t("Pigs by ear tag"), "${dashCount(s.herd.size)} " + t("pigs")) {
            if (s.herd.isEmpty()) DashMuted(t("No pig is registered yet."))
            s.herd.take(10).forEach { p ->
                ListRow(
                    title = p.tag,
                    lines = listOf(
                        listOfNotNull(p.category, p.breed, p.sex).joinToString(" · "),
                        listOfNotNull(
                            s.pens.firstOrNull { it.id == p.pen }?.name,
                            p.weight?.let { "${dashDecimal(it)} kg" },
                            p.due?.let { t("due") + " $it" },
                        ).joinToString(" · "),
                    ),
                    badge = p.status,
                )
            }
            if (s.herd.size > 10) DashMuted(t("The full list is on the web dashboard."))
        }
    }
}

// ---------- beekeeper (D5c) ----------

private fun LazyListScope.beeBoard(
    data: BeeDashboardDto,
    traceCode: String,
    traceState: TraceLookupState,
    onTraceCodeChange: (String) -> Unit,
    onTrace: () -> Unit,
    onOpenHarvests: () -> Unit,
    onOpenVet: () -> Unit,
) {
    item {
        DashPanel(t("My apiaries")) {
            DashTiles(
                listOf(
                    DashTile(t("Apiaries"), dashCount(data.apiaries), t("registered")),
                    DashTile(t("Hives"), dashCount(data.hives), "${dashCount(data.occupiedHives)} " + t("occupied") + " · ${data.occupiedPct}%"),
                    DashTile(t("Honey this season"), "${dashDecimal(data.honeySeason?.honeyKg ?: 0.0)} kg", "${data.honeySeason?.harvests ?: 0} " + t("harvests")),
                    DashTile(t("Colony health alerts"), dashCount(data.colonyHealthAlerts), t("open")),
                ),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DashButton(t("Log a harvest"), enabled = true, onClick = onOpenHarvests)
                DashButton(t("Request a vet"), enabled = true, onClick = onOpenVet)
            }
        }
    }
    item {
        NoticePanel(
            t("Alerts"),
            t("Health alerts and reminders"),
            data.alerts.map { Notice(it.dueOn.orEmpty(), it.title, listOfNotNull(it.apiaryCode, it.hiveCode, it.detail).joinToString(" · "), DashTone.WARN) },
            t("No alerts."),
        )
    }
    item {
        DashPanel(t("Apiaries")) {
            if (data.apiaryList.isEmpty()) DashMuted(t("No apiary yet."))
            data.apiaryList.forEach { a ->
                ListRow(
                    title = a.name.ifBlank { a.code.orEmpty() },
                    lines = listOfNotNull(
                        listOfNotNull(a.code, a.location).joinToString(" · "),
                        "${a.hives} " + t("hives") + " · ${a.occupiedHives} " + t("occupied") +
                            (if (a.weakOrQueenless > 0) " · ${a.weakOrQueenless} " + t("weak or queenless") else ""),
                    ),
                    badge = a.status?.let { statusWord(it) },
                )
            }
        }
    }
    item {
        DashPanel(t("Trace honey"), t("Follow a batch from the hive through processing to sale.")) {
            DashSearch(traceCode, t("Enter a batch code"), onTraceCodeChange)
            DashButton(
                if (traceState.loading) t("Loading…") else t("Trace honey"),
                enabled = traceCode.isNotBlank() && !traceState.loading,
                onClick = onTrace,
            )
            traceState.message?.let { DashMuted(it) }
            traceState.value?.let { trace ->
                Text(trace.title.ifBlank { trace.code }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = D3Ink)
                if (trace.kind.isNotBlank()) DashMuted(t(trace.kind))
                if (trace.steps.isEmpty()) {
                    DashMuted(t("No trace steps yet."))
                } else {
                    trace.steps.forEach { step ->
                        ListRow(
                            title = step.stage.ifBlank { t("Unknown") },
                            lines = listOfNotNull(
                                step.date.takeIf { it.isNotBlank() },
                                step.detail.takeIf { it.isNotBlank() },
                                step.reference.takeIf { it.isNotBlank() },
                            ),
                            badge = null,
                        )
                    }
                }
            }
        }
    }
}

// ---------- honey collector (D5g) and processor (D5h) ----------

private fun LazyListScope.honeyBoard(h: HoneyBusinessDto) {
    val processor = h.role == "processor"
    val month = h.today.take(7)
    item {
        if (processor) {
            val received = h.intakes.filter { it.receivedOn?.startsWith(month) == true }.sumOf { it.kg }
            val processed = h.batches.filter { it.processedOn?.startsWith(month) == true }.sumOf { it.honeyKg }
            val sold = h.sales.filter { it.soldOn?.startsWith(month) == true }.sumOf { it.kg }
            DashPanel(t("This month")) {
                DashTiles(
                    listOf(
                        DashTile(t("Raw honey received"), "${dashDecimal(received)} kg", "${h.intakes.size} " + t("intakes in all")),
                        DashTile(t("Honey processed"), "${dashDecimal(processed)} kg", "${h.batches.size} " + t("batches in all")),
                        DashTile(t("Honey dispatched"), "${dashDecimal(sold)} kg", "${h.sales.size} " + t("sales in all")),
                        DashTile(t("Incoming deliveries"), dashCount(h.incoming.size), t("from collectors, not yet received")),
                    ),
                )
            }
        } else {
            val collected = h.collections.filter { it.collectedOn.startsWith(month) }.sumOf { it.kg }
            val accepted = h.collections.count { it.quality == "ACCEPTED" || it.quality == "HIGH_MOISTURE" }
            val delivered = h.deliveries.filter { it.dispatchedOn?.startsWith(month) == true }.sumOf { it.kg }
            DashPanel(t("This month")) {
                DashTiles(
                    listOf(
                        DashTile(t("Honey collected"), "${dashDecimal(collected)} kg", "${h.collections.size} " + t("collections in all")),
                        DashTile(t("Beekeepers supplying"), dashCount(h.suppliers.size), t("in your records")),
                        DashTile(t("Accepted at quality check"), dashCount(accepted), t("of") + " ${h.collections.size} " + t("collections")),
                        DashTile(t("Delivered to processors"), "${dashDecimal(delivered)} kg", "${h.lots.size} " + t("lots in all")),
                    ),
                )
            }
        }
    }
    item {
        NoticePanel(
            t("Alerts"),
            t("Colony and quality alerts"),
            h.alerts.filter { it.status != "CLOSED" && it.status != "Closed" }
                .map { Notice(it.noticedOn.orEmpty(), listOfNotNull(it.type, it.condition).joinToString(" · "), it.status.orEmpty(), DashTone.WARN) },
            t("No alerts."),
        )
    }
    if (processor) {
        item {
            DashPanel(t("Latest intakes")) {
                if (h.intakes.isEmpty()) DashMuted(t("No intake recorded yet."))
                h.intakes.sortedByDescending { it.receivedOn }.take(6).forEach { i ->
                    ListRow(
                        title = i.code ?: i.id,
                        lines = listOf(
                            listOfNotNull(i.supplier, i.receivedOn).joinToString(" · "),
                            "${dashDecimal(i.kg)} kg" + (i.moisture?.let { " · ${dashDecimal(it)}% " + t("moisture") } ?: "") + " · ${dashDecimal(i.left)} kg " + t("left"),
                        ),
                        badge = i.test?.let { statusWord(it) },
                    )
                }
            }
        }
        item {
            DashPanel(t("Batches")) {
                if (h.batches.isEmpty()) DashMuted(t("No batch processed yet."))
                h.batches.sortedByDescending { it.processedOn }.take(6).forEach { b ->
                    ListRow(
                        title = b.code ?: b.id,
                        lines = listOf("${dashDecimal(b.rawKg)} kg " + t("raw") + " → ${dashDecimal(b.honeyKg)} kg " + t("honey"), listOfNotNull(b.processedOn).joinToString()),
                        badge = null,
                    )
                }
            }
        }
    } else {
        item {
            DashPanel(t("Latest collections")) {
                if (h.collections.isEmpty()) DashMuted(t("No collection recorded yet."))
                h.collections.sortedByDescending { it.collectedOn }.take(6).forEach { c ->
                    ListRow(
                        title = c.code ?: c.beekeeper,
                        lines = listOf(
                            listOfNotNull(c.beekeeper, c.place, c.collectedOn).joinToString(" · "),
                            listOfNotNull(c.product, "${dashDecimal(c.kg)} kg", c.moisture?.let { "${dashDecimal(it)}% " + t("moisture") }).joinToString(" · "),
                        ),
                        badge = c.quality?.let { statusWord(it) },
                    )
                }
            }
        }
        item {
            DashPanel(t("Deliveries to processors")) {
                if (h.deliveries.isEmpty()) DashMuted(t("No delivery yet."))
                h.deliveries.sortedByDescending { it.dispatchedOn }.take(6).forEach { d ->
                    ListRow(
                        title = d.code ?: d.id,
                        lines = listOf(listOfNotNull(d.buyer, d.dispatchedOn).joinToString(" · "), "${dashDecimal(d.kg)} kg"),
                        badge = d.status?.let { statusWord(it) },
                    )
                }
            }
        }
    }
}

// ---------- hatchery, feed mill, slaughterhouse, provider: their records, read as they come ----------

private fun LazyListScope.businessBoard(page: JsonObject) {
    val lists = page.entries.filter { (_, v) -> v is JsonArray }.map { (k, v) -> k to (v as JsonArray) }
        .filter { (k, _) -> k !in setOf("lists", "history", "options", "indicators") }
    val figures = page.entries.filter { (_, v) -> v is JsonPrimitive && !(v as JsonPrimitive).isString }
    item {
        DashPanel(t("Records")) {
            DashTiles(
                (lists.map { (k, v) -> DashTile(t(words(k)), dashCount(v.size), t("recorded")) } +
                    figures.map { (k, v) -> DashTile(t(words(k)), (v as JsonPrimitive).content, "") }).take(8),
            )
        }
    }
    lists.filter { it.second.isNotEmpty() }.take(3).forEach { (key, rows) ->
        item {
            DashPanel(t(words(key)), "${rows.size} " + t("recorded")) {
                rows.take(5).forEach { row ->
                    val o = row as? JsonObject
                    if (o == null) {
                        DashMuted(row.toString())
                    } else {
                        val title = listOf("code", "name", "id").firstNotNullOfOrNull { (o[it] as? JsonPrimitive)?.content?.takeIf { s -> s.isNotBlank() } } ?: ""
                        val details = o.entries.filter { (k, v) -> k !in setOf("id", "code", "name", "history") && v is JsonPrimitive && v.content.isNotBlank() && v.content != "null" }
                            .take(4).joinToString(" · ") { (k, v) -> "${t(words(k))}: ${(v as JsonPrimitive).content}" }
                        ListRow(title = title, lines = listOf(details), badge = (o["status"] as? JsonPrimitive)?.content?.let { statusWord(it) })
                    }
                }
            }
        }
    }
}

// ---------- parts ----------

private data class Notice(val date: String, val title: String, val detail: String, val tone: DashTone, val kind: String = "")

@Composable
private fun NoticePanel(title: String, sub: String, items: List<Notice>, empty: String) {
    DashPanel(title, sub) {
        if (items.isEmpty()) DashMuted(empty)
        items.take(6).forEach { n ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .border(BorderStroke(1.dp, D3Line), RoundedCornerShape(8.dp))
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .width(4.dp)
                        .height(36.dp)
                        .background(if (n.tone == DashTone.WARN) Color(0xFFF59E0B) else D3Navy, RoundedCornerShape(2.dp)),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(n.title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = D3Ink)
                    DashMuted(listOf(n.date, n.detail).filter { it.isNotBlank() }.joinToString(" · "))
                }
            }
        }
        if (items.size > 6) DashMuted("+${items.size - 6} " + t("more"))
    }
}

@Composable
private fun ListRow(title: String, lines: List<String>, badge: String?) {
    Column(
        Modifier.fillMaxWidth().border(BorderStroke(1.dp, D3Line), RoundedCornerShape(8.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Ink, modifier = Modifier.weight(1f))
            badge?.takeIf { it.isNotBlank() }?.let { DashBadge(it, DashTone.PLAIN) }
        }
        lines.filter { it.isNotBlank() }.forEach { DashMuted(it) }
    }
}

@Composable
private fun BarList(rows: List<Pair<String, Int>>, max: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { (label, n) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(label, fontSize = 12.sp, color = D3Ink, modifier = Modifier.width(110.dp), maxLines = 1)
                Meter(n.toFloat() / max.coerceAtLeast(1), Modifier.weight(1f))
                Text(dashCount(n), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = D3Ink)
            }
        }
    }
}

@Composable
private fun Meter(fraction: Float, modifier: Modifier) {
    Box(modifier.height(8.dp).clip(RoundedCornerShape(4.dp)).background(D3Tile)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(Color(0xFF068ECE)))
    }
}

/** "chicksPlaced" → "Chicks placed", "feed_orders" → "Feed orders". */
private fun words(key: String): String =
    key.replace('_', ' ').replace(Regex("([a-z])([A-Z])"), "$1 $2").lowercase().replaceFirstChar { it.uppercase() }

/** "HIGH_MOISTURE" → "High moisture". */
private fun statusWord(status: String): String = status.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }

/** A date (YYYY-MM-DD) plus some days, without a date library: enough for the dashboard's 14-day windows. */
private fun addDays(date: String, days: Long): String {
    val parts = date.split('-').mapNotNull { it.toIntOrNull() }
    if (parts.size != 3) return date
    var (y, m, d) = parts
    var left = days
    fun monthLength(year: Int, month: Int) = when (month) {
        2 -> if ((year % 4 == 0 && year % 100 != 0) || year % 400 == 0) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }
    while (left > 0) {
        d++
        if (d > monthLength(y, m)) { d = 1; m++; if (m > 12) { m = 1; y++ } }
        left--
    }
    while (left < 0) {
        d--
        if (d < 1) { m--; if (m < 1) { m = 12; y-- }; d = monthLength(y, m) }
        left++
    }
    return "${y.toString().padStart(4, '0')}-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
}
