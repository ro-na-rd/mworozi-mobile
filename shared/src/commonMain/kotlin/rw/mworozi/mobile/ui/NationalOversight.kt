package rw.mworozi.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.net.NationalActivityDto
import rw.mworozi.mobile.net.NationalBusinessesDto
import rw.mworozi.mobile.net.NationalHealthDto
import rw.mworozi.mobile.net.NationalHealthEventDto
import rw.mworozi.mobile.net.NationalMapDto
import rw.mworozi.mobile.net.NationalMapPointDto
import rw.mworozi.mobile.net.NationalMovementsDto
import rw.mworozi.mobile.net.NationalServicesDto
import rw.mworozi.mobile.net.NationalTableDto
import rw.mworozi.mobile.net.nationalActivity
import rw.mworozi.mobile.net.nationalBusinesses
import rw.mworozi.mobile.net.nationalHealth
import rw.mworozi.mobile.net.nationalMap
import rw.mworozi.mobile.net.nationalMovements
import rw.mworozi.mobile.net.nationalServices

// The national level's oversight pages: the map, animal health, services and extension, movements and traceability,
// the regulated businesses and platform activity. Each read is saved on the phone for offline use.

/** More rows than this in one list are cut, with a note, to keep a phone screen quick. */
private const val LIST_LIMIT = 200

/** The rows a list shows, and the note when some are cut. */
private fun <T> limited(rows: List<T>): Pair<List<T>, String?> =
    if (rows.size <= LIST_LIMIT) rows to null else rows.take(LIST_LIMIT) to "First $LIST_LIMIT of ${nationalCount(rows.size)}. Search or filter to find others."

// ---------- the national map ----------

private enum class NationalMapTab(val label: String) { MAP("Map"), DISTRICTS("Districts"), LIST("Farms and businesses") }

/** Most pins drawn at once on the phone's map. */
private const val MAX_PINS = 1500

@Composable
internal fun NationalMapPage(context: AdminContext, params: Map<String, String>, onOpenPage: (String) -> Unit, onBack: () -> Unit) {
    val load = rememberAdminLoad(context, "national.map", NationalMapDto.serializer()) {
        val map = context.api.nationalMap()
        // The outlines are cut down so the copy saved on the phone stays small.
        map.copy(districts = map.districts.map { it.copy(geometry = simplifiedGeometry(it.geometry)) })
    }
    val names = rememberNationalContext(context).state.value
    val state = load.state
    val d = state.value
    var category by remember { mutableStateOf(params["category"]) }
    var role by remember { mutableStateOf<String?>(null) }
    var district by remember { mutableStateOf(params["district"]) }
    var view by remember { mutableStateOf(NationalMapTab.MAP) }
    var satellite by remember { mutableStateOf(false) }
    var pickedId by remember { mutableStateOf<String?>(null) }
    var search by remember { mutableStateOf("") }

    val points = d?.points.orEmpty().filter {
        (category == null || it.category == category) && (role == null || it.role == role) && (district == null || it.district == district)
    }
    val picked = points.firstOrNull { it.siteId == pickedId }
    val sectors = names?.sectors?.map { it.category to it.name }
        ?: d?.points.orEmpty().map { it.category to it.sector }.distinct()
    val roles = d?.roles.orEmpty().filter { category == null || it.category == category }.distinctBy { it.role }

    Column(Modifier.fillMaxSize().background(Color.White)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BackButton(onBack)
            Text("National map", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = AdminInk)
            MutedText("Every approved farm and business with its location.")
            if (state.fromCache) SavedNote()
            NationalScrollChips(listOf<Pair<String?, String>>(null to "All sectors") + sectors, category) { category = it; role = null; pickedId = null }
            if (roles.size > 1) {
                NationalScrollChips(listOf<Pair<String?, String>>(null to "All actors") + roles.map { it.role to it.title }, role) { role = it; pickedId = null }
            }
            NationalScrollChips(
                listOf<Pair<String?, String>>(null to "All districts") + d?.districts.orEmpty().map { it.district to it.district },
                district,
            ) { district = it; pickedId = null }
            NationalScrollChips(NationalMapTab.entries.map { it to it.label }, view) { view = it }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (d == null) {
                Column(Modifier.padding(16.dp)) {
                    if (state.notAllowed) MutedText("Your role cannot see this page.") else LoadingOrMessage(state)
                }
            } else when (view) {
                NationalMapTab.MAP -> {
                    val outline = d.districts.firstOrNull { it.district == district }?.geometry
                        ?.let { geoJsonOutline(JsonObject(mapOf("geometry" to it))) }
                        .orEmpty()
                    val pins = points.filter { it.latitude != 0.0 || it.longitude != 0.0 }
                    GeoMapView(
                        modifier = Modifier.fillMaxSize(),
                        center = picked?.let { GeoCoordinate(it.latitude, it.longitude) },
                        satellite = satellite,
                        markers = pins.take(MAX_PINS).map { p ->
                            GeoMapMarker(
                                id = p.siteId,
                                title = p.name,
                                latitude = p.latitude,
                                longitude = p.longitude,
                                subtitle = listOfNotNull(p.roleTitle, p.owner, p.district).filter { it.isNotBlank() }.joinToString(" · "),
                            )
                        },
                        outline = outline,
                        onCoordinateSelected = {},
                        onMarkerSelected = { pickedId = it },
                    )
                    Text(
                        "${nationalCount(points.size)} on the map" + if (pins.size > MAX_PINS) " · first ${nationalCount(MAX_PINS)} drawn" else "",
                        modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                            .background(Color.White.copy(alpha = 0.92f), RoundedCornerShape(8.dp)).padding(8.dp),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = AdminInk,
                    )
                    Row(
                        Modifier.align(Alignment.BottomStart).padding(8.dp)
                            .background(Color.White.copy(alpha = 0.92f), RoundedCornerShape(6.dp)).padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (satellite) "Imagery © Esri" else "Map data © OpenStreetMap contributors", fontSize = 10.sp, color = AdminMuted)
                        NationalLink(if (satellite) " Map" else " Satellite") { satellite = !satellite }
                    }
                }
                NationalMapTab.DISTRICTS -> AdminList {
                    val shown = if (district != null) d.districts.filter { it.district == district } else d.districts
                    item { MutedText("What is registered in each district") }
                    items(shown) { x ->
                        AdminCard {
                            NationalCardTitle(x.district)
                            x.province?.let { MutedText(it) }
                            NationalRow("Farms", nationalCount(x.farms))
                            NationalRow("Independent", nationalCount(x.independent))
                            NationalRow("Businesses", nationalCount(x.businesses))
                            NationalRow("Vets", nationalCount(x.vets))
                            NationalRow("Farms recording", "${nationalPercent(x.recording, x.farms)} · ${x.recording} of ${x.farms}")
                            NationalRow("Open health reports", nationalCount(x.openAlerts), if (x.openAlerts > 0) NationalRed else AdminInk)
                            NationalLinks(
                                "Show only this district" to { district = x.district; view = NationalMapTab.MAP },
                                "Animal health" to { onOpenPage("$NATIONAL_HEALTH:district=${x.district}") },
                            )
                        }
                    }
                }
                NationalMapTab.LIST -> AdminList {
                    item { NationalSearch(search, "Code, name, owner or place") { search = it } }
                    val matching = points.filter { nationalMatches(search, it.code, it.name, it.owner, it.district, it.area) }
                    val (shown, note) = limited(matching)
                    item { MutedText("${nationalCount(matching.size)} shown") }
                    items(shown) { p ->
                        PointCard(p) { pickedId = p.siteId; view = NationalMapTab.MAP }
                    }
                    note?.let { item { MutedText(it) } }
                }
            }
        }
        picked?.takeIf { view == NationalMapTab.MAP }?.let { p ->
            Column(
                Modifier.fillMaxWidth().background(AdminTileBackground).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                NationalCardTitle("${p.code} · ${p.name}", p.status)
                MutedText("${p.roleTitle} · ${p.sector} · ${p.owner}")
                MutedText(listOfNotNull(p.area, p.district, p.province).filter { it.isNotBlank() }.joinToString(", "))
                MutedText("${nationalNumber5(p.latitude)}, ${nationalNumber5(p.longitude)}" + (p.production?.let { " · $it" } ?: ""))
                MutedText("Last record: " + (p.lastRecord?.let { nationalDate(it) } ?: "None yet"))
            }
        }
    }
}

private fun nationalNumber5(value: Double): String {
    val scaled = kotlin.math.round(value * 100000).toLong()
    val negative = scaled < 0
    val a = kotlin.math.abs(scaled)
    return (if (negative) "-" else "") + "${a / 100000}." + (a % 100000).toString().padStart(5, '0')
}

@Composable
private fun PointCard(p: NationalMapPointDto, onClick: () -> Unit) {
    AdminCard(onClick = onClick) {
        NationalCardTitle(p.name, p.status)
        MutedText("${p.code} · ${p.roleTitle} · ${p.sector}")
        MutedText(p.owner)
        MutedText(listOfNotNull(p.area, p.district, p.province).filter { it.isNotBlank() }.joinToString(", ").ifBlank { "—" })
        MutedText("Last record: " + (p.lastRecord?.let { nationalDate(it) } ?: "None yet"))
    }
}

// ---------- animal health ----------

private enum class NationalHealthTab(val label: String) { OPEN("Open reports"), CHARTS("Charts"), DISTRICTS("By district"), ALL("All reports") }

@Composable
internal fun NationalHealthPage(context: AdminContext, district: String?, onOpenPage: (String) -> Unit, onBack: () -> Unit) {
    var months by remember { mutableStateOf(6) }
    var view by remember { mutableStateOf(NationalHealthTab.OPEN) }
    var search by remember { mutableStateOf("") }
    var sector by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    val load = rememberAdminLoad(context, "national.health.$months", NationalHealthDto.serializer()) { context.api.nationalHealth(months) }
    val state = load.state
    AdminList {
        nationalHeader(
            "Animal health",
            "Every health report farmers and businesses made, across the sectors, with where each one stands.",
            onBack,
        )
        item { NationalPeriodChips(months) { months = it } }
        if (district != null) {
            item { MutedText("Showing $district district") }
            item { SecondaryButton("All districts") { onOpenPage(NATIONAL_HEALTH) } }
        }
        nationalLoadState(state)
        state.value?.let { h ->
            fun inDistrict(rows: List<NationalHealthEventDto>) = if (district == null) rows else rows.filter { it.district == district }
            item { NationalTiles(h.kpis) }
            if (h.open.isNotEmpty()) {
                val late = h.open.count { it.daysOpen > 7 }
                item {
                    NationalBanner(
                        (if (h.open.size == 1) "1 health report is open" else "${h.open.size} health reports are open") +
                            (if (late > 0) ", $late for more than 7 days." else ".") +
                            " Open reports that nobody follows up are where outbreaks start.",
                        if (late > 0) ChipKind.BAD else ChipKind.WAIT,
                    )
                }
            }
            item { NationalChips(NationalHealthTab.entries.map { it to it.label }, view) { view = it } }
            when (view) {
                NationalHealthTab.OPEN, NationalHealthTab.ALL -> {
                    val rows = inDistrict(if (view == NationalHealthTab.OPEN) h.open else h.recent)
                    item { MutedText(if (view == NationalHealthTab.OPEN) "Reported, vet notified or under investigation" else h.period) }
                    item { NationalSearch(search, "Reference, farm, owner or kind") { search = it } }
                    item { NationalChips(nationalFilterOptions(rows.map { it.sector }, "All sectors"), sector) { sector = it } }
                    item { NationalChips(nationalFilterOptions(rows.map { it.status }, "All statuses"), status) { status = it } }
                    val matching = rows.filter {
                        (sector == null || it.sector == sector) && (status == null || it.status == status) &&
                            nationalMatches(search, it.reference, it.farm, it.owner, it.kind, it.detail, it.district)
                    }
                    val (shown, note) = limited(matching)
                    if (shown.isEmpty()) item { MutedText("No health reports match.") }
                    items(shown) { e -> HealthEventCard(e) }
                    note?.let { item { MutedText(it) } }
                }
                NationalHealthTab.CHARTS -> {
                    if (h.charts.isEmpty()) item { MutedText("No charts in the period.") }
                    items(h.charts) { NationalChartCard(it) }
                }
                NationalHealthTab.DISTRICTS -> {
                    item { MutedText("Reports of the period, what is still open, and farms with a vaccination recorded · ${h.period}") }
                    val rows = h.districts.filter { it.reports + it.open + it.farms > 0 && (district == null || it.district == district) }
                    if (rows.isEmpty()) item { MutedText("No district has a report in the period.") }
                    items(rows) { x ->
                        AdminCard {
                            NationalCardTitle(x.district)
                            x.province?.let { MutedText(it) }
                            NationalRow("Reports", nationalCount(x.reports))
                            NationalRow("Open", nationalCount(x.open), if (x.open > 0) NationalAmber else AdminInk)
                            NationalRow("Confirmed", nationalCount(x.confirmed), if (x.confirmed > 0) NationalRed else AdminInk)
                            NationalRow("Animals affected", nationalCount(x.affected) + if (x.deaths > 0) " · ${x.deaths} deaths" else "")
                            NationalRow("Farms vaccinating", "${nationalPercent(x.vaccinated, x.farms)} · ${x.vaccinated} of ${x.farms} farms")
                        }
                    }
                }
            }
        }
        item { RefreshButton(state.loading) { load.refresh() } }
    }
}

@Composable
private fun HealthEventCard(e: NationalHealthEventDto) {
    AdminCard {
        NationalCardTitle(e.kind, e.status)
        if (e.detail.isNotBlank()) Text(e.detail, fontSize = 14.sp, color = AdminInk)
        MutedText("${e.reference} · ${nationalDate(e.on)} · ${e.sector}")
        MutedText(listOfNotNull(e.farm, e.owner, e.district).filter { it.isNotBlank() }.joinToString(" · "))
        NationalRow("Affected", (e.affected?.let { nationalCount(it) } ?: "—") + (e.deaths?.takeIf { it > 0 }?.let { " · $it deaths" } ?: ""))
        NationalRow("Vet informed", if (e.vetInformed) "Yes" else "No", if (e.vetInformed) AdminInk else NationalAmber)
        if (e.open && e.daysOpen > 0) NationalRow("Open for", "${e.daysOpen} days", if (e.daysOpen > 7) NationalRed else AdminInk)
    }
}

// ---------- services and extension ----------

private enum class NationalServicesTab(val label: String) { REQUESTS("Vet requests"), GAPS("Sectors without a vet"), VETS("Vets"), TRAININGS("Trainings"), CHARTS("Charts") }

@Composable
internal fun NationalServicesPage(context: AdminContext, onBack: () -> Unit) {
    var months by remember { mutableStateOf(6) }
    var view by remember { mutableStateOf(NationalServicesTab.REQUESTS) }
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf<String?>(null) }
    val load = rememberAdminLoad(context, "national.services.$months", NationalServicesDto.serializer()) { context.api.nationalServices(months) }
    val state = load.state
    AdminList {
        nationalHeader(
            "Services and extension",
            "How veterinary and extension services reach farmers: requests and how long they wait, the sectors no vet serves, the vets, visits and trainings.",
            onBack,
        )
        item { NationalPeriodChips(months) { months = it } }
        nationalLoadState(state)
        state.value?.let { s ->
            item { NationalTiles(s.kpis) }
            if (s.gaps.isNotEmpty()) {
                item {
                    NationalBanner(
                        (if (s.gaps.size == 1) "1 sector has farms but no vet serving them" else "${s.gaps.size} sectors have farms but no vet serving them") +
                            " (${nationalCount(s.gaps.sumOf { it.farms })} farms). Requests from these farms wait until an association sends them to a vet.",
                        ChipKind.WAIT,
                    )
                }
            }
            item { NationalChips(NationalServicesTab.entries.map { it to it.label }, view) { view = it; filter = null; search = "" } }
            when (view) {
                NationalServicesTab.REQUESTS -> {
                    item { MutedText("Open requests and those of the period · ${s.period}") }
                    item { NationalSearch(search, "Request, farm, owner or vet") { search = it } }
                    item { NationalChips(nationalFilterOptions(s.requests.map { it.status }, "All statuses"), filter) { filter = it } }
                    val matching = s.requests.filter {
                        (filter == null || it.status == filter) && nationalMatches(search, it.code, it.farm, it.owner, it.district, it.provider)
                    }
                    val (shown, note) = limited(matching)
                    if (shown.isEmpty()) item { MutedText("No vet requests match.") }
                    items(shown) { r ->
                        AdminCard {
                            NationalCardTitle("${r.code} · ${r.service}", r.status)
                            if (r.reason.isNotBlank()) Text(r.reason, fontSize = 14.sp, color = AdminInk)
                            MutedText("${nationalDate(r.on)} · ${r.farm} · ${r.owner} · ${r.sector}")
                            MutedText(listOfNotNull(r.area, r.district).filter { it.isNotBlank() }.joinToString(", ").ifBlank { "—" })
                            NationalRow(
                                "Vet",
                                r.provider ?: if (r.uncovered) "No vet serves this sector" else "Not yet taken",
                                if (r.provider == null && r.uncovered) NationalRed else AdminInk,
                            )
                            NationalRow(
                                "Accepted after",
                                r.hoursToAccept?.let { if (it < 48) "$it h" else "${(it + 12) / 24} days" } ?: "—",
                            )
                            if (r.daysOpen > 0) NationalRow("Open for", "${r.daysOpen} days")
                        }
                    }
                    note?.let { item { MutedText(it) } }
                }
                NationalServicesTab.GAPS -> {
                    item { MutedText("Administrative sectors with farms of a value chain and no vet of that value chain serving them") }
                    item { NationalChips(nationalFilterOptions(s.gaps.map { it.sector }, "All value chains"), filter) { filter = it } }
                    val rows = s.gaps.filter { filter == null || it.sector == filter }.sortedByDescending { it.farms }
                    if (rows.isEmpty()) item { MutedText("Every sector with farms has a vet.") }
                    items(rows) { g ->
                        AdminCard {
                            NationalCardTitle(g.area)
                            MutedText("${g.sector} · ${g.district ?: "—"}")
                            NationalRow("Farms affected", nationalCount(g.farms), NationalAmber)
                        }
                    }
                }
                NationalServicesTab.VETS -> {
                    item { MutedText("Every approved vet, the sectors they serve, their availability now and their open visits") }
                    item { NationalSearch(search, "Code, clinic, owner or district") { search = it } }
                    item { NationalChips(nationalFilterOptions(s.vets.map { it.availability }, "Any availability"), filter) { filter = it } }
                    val rows = s.vets.filter { (filter == null || it.availability == filter) && nationalMatches(search, it.code, it.name, it.owner, it.district) }
                    if (rows.isEmpty()) item { MutedText("No vets match.") }
                    items(rows) { v ->
                        AdminCard {
                            NationalCardTitle(v.name, v.availability)
                            MutedText("${v.code} · ${v.owner} · ${v.phone}")
                            MutedText("${v.sector} · ${v.district ?: "—"}")
                            listOfNotNull(v.until?.let { "until ${nationalDate(it)}" }, v.note).filter { it.isNotBlank() }
                                .takeIf { it.isNotEmpty() }?.let { MutedText(it.joinToString(" · ")) }
                            NationalRow("Sectors served", nationalCount(v.areas))
                            NationalRow("Open visits", nationalCount(v.openVisits))
                            NationalRow("Completed", nationalCount(v.completed))
                        }
                    }
                }
                NationalServicesTab.TRAININGS -> {
                    item { MutedText("By associations and providers · ${s.period}") }
                    item { NationalSearch(search, "Code, title, organiser or district") { search = it } }
                    val rows = s.trainings.filter { nationalMatches(search, it.code, it.title, it.organiser, it.district) }
                    if (rows.isEmpty()) item { MutedText("No trainings in the period.") }
                    items(rows) { t ->
                        AdminCard {
                            NationalCardTitle(t.title, t.status)
                            MutedText("${t.code} · ${nationalDate(t.on)} · ${t.kind} · ${t.sector}")
                            MutedText("${t.organiser} · ${t.district ?: "—"}")
                            NationalRow("Registered", nationalCount(t.registered))
                            NationalRow("Attended", t.attended?.let { nationalCount(it) } ?: "—")
                        }
                    }
                }
                NationalServicesTab.CHARTS -> {
                    if (s.charts.isEmpty()) item { MutedText("No charts in the period.") }
                    items(s.charts) { NationalChartCard(it) }
                }
            }
        }
        item { RefreshButton(state.loading) { load.refresh() } }
    }
}

// ---------- movements and traceability ----------

@Composable
internal fun NationalMovementsPage(context: AdminContext, initialCategory: String?, onBack: () -> Unit) {
    val names = rememberNationalContext(context).state.value
    val sectors = names?.sectors?.map { it.category to it.name }?.takeIf { it.isNotEmpty() }
        ?: listOf("piggery" to "Piggery", "poultry" to "Poultry", "apiculture" to "Beekeeping")
    var chosen by remember { mutableStateOf(initialCategory) }
    val category = chosen ?: sectors.first().first
    var months by remember { mutableStateOf(6) }
    val load = rememberAdminLoad(context, "national.movements.$category.$months", NationalMovementsDto.serializer()) {
        context.api.nationalMovements(category, months)
    }
    val state = load.state
    AdminList {
        nationalHeader(
            "Movements and traceability",
            "How produce and animals move between the actors of a sector, and whether the documents that should travel with them do.",
            onBack,
        )
        item { NationalChips(sectors, category) { chosen = it } }
        item { NationalPeriodChips(months) { months = it } }
        item { MutedText("One sector at a time") }
        nationalLoadState(state)
        state.value?.let { m ->
            if (m.kpis.isEmpty()) {
                item { NationalBanner("${m.sector.ifBlank { nationalSectorName(category, names) }} has no movement records of its own yet.", ChipKind.NEUTRAL) }
            } else {
                item { NationalTiles(m.kpis) }
                items(m.charts) { NationalChartCard(it) }
                items(m.tables) { t -> MovementTable(t) }
            }
        }
        item { RefreshButton(state.loading) { load.refresh() } }
    }
}

private fun cellText(value: JsonElement?): String = when (value) {
    null, JsonNull -> "—"
    is JsonPrimitive -> when {
        value.isString && Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(value.content) -> nationalDate(value.content)
        value.isString -> value.content
        value.longOrNull != null -> nationalNumber(value.longOrNull!!.toDouble())
        value.doubleOrNull != null -> nationalNumber(value.doubleOrNull!!)
        else -> value.content
    }
    else -> value.toString()
}

/** A table of movements as cards: the first cell as the title, the others as label and value. First 50 rows. */
@Composable
private fun MovementTable(table: NationalTableDto) {
    var search by remember(table.key) { mutableStateOf("") }
    val rows = table.rows.filter { row -> nationalMatches(search, *row.map { cellText(it) }.toTypedArray()) }
    AdminCard {
        Text(table.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
        if (table.sub.isNotBlank()) MutedText(table.sub)
        if (table.rows.size > 5) NationalSearch(search, "Search") { search = it }
        if (rows.isEmpty()) MutedText("No records in the period.")
        rows.take(50).forEach { row ->
            Column(
                Modifier.fillMaxWidth().padding(top = 6.dp).background(AdminTileBackground, RoundedCornerShape(8.dp)).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(cellText(row.firstOrNull()), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AdminInk)
                row.drop(1).forEachIndexed { i, cell ->
                    val text = cellText(cell)
                    val label = table.head.getOrNull(i + 1).orEmpty()
                    val kind = nationalStatusKind(text)
                    NationalRow(
                        label,
                        text,
                        when (kind) {
                            ChipKind.OK -> NationalGreen
                            ChipKind.BAD -> NationalRed
                            ChipKind.WAIT -> NationalAmber
                            ChipKind.NEUTRAL -> AdminInk
                        },
                    )
                }
            }
        }
        if (rows.size > 50) MutedText("First 50 of ${rows.size}.")
    }
}

// ---------- regulated businesses ----------

@Composable
internal fun NationalBusinessesPage(context: AdminContext, onOpenPage: (String) -> Unit, onBack: () -> Unit) {
    var months by remember { mutableStateOf(6) }
    var search by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf<String?>(null) }
    var sector by remember { mutableStateOf<String?>(null) }
    val load = rememberAdminLoad(context, "national.actors.$months", NationalBusinessesDto.serializer()) { context.api.nationalBusinesses(months) }
    val state = load.state
    AdminList {
        nationalHeader(
            "Regulated businesses",
            "Hatcheries, importers, feed mills, veterinaries, breeding services, slaughterhouses, collectors and processors: where they are, what they did in the period, and what is open.",
            onBack,
        )
        item { NationalPeriodChips(months) { months = it } }
        nationalLoadState(state)
        state.value?.let { a ->
            item { NationalTiles(a.kpis) }
            item { NationalSearch(search, "Code, name, owner or district") { search = it } }
            item { NationalChips(nationalFilterOptions(a.rows.map { it.sector }, "All sectors"), sector) { sector = it; kind = null } }
            item {
                NationalChips(
                    nationalFilterOptions(a.rows.filter { sector == null || it.sector == sector }.map { it.roleTitle }, "All kinds"),
                    kind,
                ) { kind = it }
            }
            val matching = a.rows.filter {
                (sector == null || it.sector == sector) && (kind == null || it.roleTitle == kind) &&
                    nationalMatches(search, it.code, it.name, it.owner, it.phone, it.district, it.association)
            }
            val (shown, note) = limited(matching)
            item { MutedText("${nationalCount(matching.size)} of ${nationalCount(a.rows.size)} approved · volume and issues for ${a.period}") }
            items(shown) { x ->
                AdminCard {
                    NationalCardTitle(x.name, x.status)
                    MutedText("${x.code} · ${x.roleTitle} · ${x.sector}")
                    MutedText("${x.owner} · ${x.phone}")
                    MutedText(listOfNotNull(x.district, x.province).filter { it.isNotBlank() }.joinToString(", ").ifBlank { "—" } + " · ${x.association}")
                    NationalRow("Approved", x.approved?.let { nationalDate(it) } ?: "—")
                    NationalRow("Last activity", x.lastActivity?.let { nationalDate(it) } ?: "None yet")
                    NationalRow("In the period", x.volume.ifBlank { "—" })
                    NationalRow("Open issues", nationalCount(x.issues), if (x.issues > 0) NationalAmber else AdminInk)
                    NationalLinks(
                        "Show on the map" to { onOpenPage(mapPage(category = x.category, district = x.district)) },
                        "${x.sector} movements" to { onOpenPage("$NATIONAL_MOVEMENTS:${x.category}") },
                    )
                }
            }
            note?.let { item { MutedText(it) } }
        }
        item { RefreshButton(state.loading) { load.refresh() } }
    }
}

// ---------- platform activity ----------

private enum class NationalActivityTab(val label: String) { QUALITY("Data quality"), CHARTS("Charts"), DISTRICTS("Silent by district"), FARMS("Silent farms") }

@Composable
internal fun NationalActivityPage(context: AdminContext, onOpenPage: (String) -> Unit, onBack: () -> Unit) {
    var months by remember { mutableStateOf(6) }
    var view by remember { mutableStateOf(NationalActivityTab.QUALITY) }
    var search by remember { mutableStateOf("") }
    var sector by remember { mutableStateOf<String?>(null) }
    val load = rememberAdminLoad(context, "national.activity.$months", NationalActivityDto.serializer()) { context.api.nationalActivity(months) }
    val state = load.state
    AdminList {
        nationalHeader(
            "Platform activity",
            "Whether the platform is being used: who registers, who signs in, how many records come in each week, which farms have gone quiet, and where the data has gaps.",
            onBack,
        )
        item { NationalPeriodChips(months) { months = it } }
        nationalLoadState(state)
        state.value?.let { a ->
            item { NationalTiles(a.kpis) }
            item { NationalChips(NationalActivityTab.entries.map { it to it.label }, view) { view = it } }
            when (view) {
                NationalActivityTab.QUALITY -> items(a.gaps) { g ->
                    val page = nationalPageForLink(g.link)
                    AdminCard(onClick = page?.let { p -> { onOpenPage(p) } }) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(g.kind, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk, modifier = Modifier.weight(1f).padding(end = 8.dp))
                            StatusChip(nationalCount(g.count), if (g.count > 0) ChipKind.WAIT else ChipKind.NEUTRAL)
                        }
                        if (g.detail.isNotBlank()) MutedText(g.detail)
                        if (page != null) Text("Open", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AdminBlue)
                    }
                }
                NationalActivityTab.CHARTS -> {
                    if (a.charts.isEmpty()) item { MutedText("No charts in the period.") }
                    items(a.charts) { NationalChartCard(it) }
                }
                NationalActivityTab.DISTRICTS -> {
                    item { MutedText("Approved farms with no record of any kind for 30, 60 and 90 days") }
                    items(a.silent.sortedByDescending { it.days30 }) { x ->
                        AdminCard {
                            NationalCardTitle(x.district)
                            x.province?.let { MutedText(it) }
                            NationalRow("Farms", nationalCount(x.farms))
                            NationalRow("Silent 30 days", "${nationalCount(x.days30)} · ${nationalPercent(x.days30, x.farms)}", if (x.days30 > 0) NationalAmber else AdminInk)
                            NationalRow("Silent 60 days", nationalCount(x.days60))
                            NationalRow("Silent 90 days", nationalCount(x.days90))
                        }
                    }
                }
                NationalActivityTab.FARMS -> {
                    item { MutedText("No record for 30 days or more") }
                    item { NationalSearch(search, "Code, farm, owner, district or association") { search = it } }
                    item { NationalChips(nationalFilterOptions(a.silentFarms.map { it.sector }, "All sectors"), sector) { sector = it } }
                    val matching = a.silentFarms.filter {
                        (sector == null || it.sector == sector) && nationalMatches(search, it.code, it.farm, it.owner, it.district, it.association)
                    }
                    val (shown, note) = limited(matching)
                    if (shown.isEmpty()) item { MutedText("No silent farms match.") }
                    items(shown) { f ->
                        AdminCard {
                            NationalCardTitle(f.farm)
                            MutedText("${f.code} · ${f.owner}")
                            MutedText("${f.sector} · ${f.association} · ${f.district ?: "—"}")
                            NationalRow("Last record", f.lastRecord?.let { nationalDate(it) } ?: "Never")
                            NationalRow("Days silent", f.days?.let { nationalCount(it) } ?: "Since approval", NationalAmber)
                        }
                    }
                    note?.let { item { MutedText(it) } }
                }
            }
        }
        item { RefreshButton(state.loading) { load.refresh() } }
    }
}
