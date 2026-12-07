package rw.mworozi.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.i18n.t
import rw.mworozi.mobile.net.AnchorFarmerDto
import rw.mworozi.mobile.net.AssociationFarmDto
import rw.mworozi.mobile.net.AssociationLocationDto
import rw.mworozi.mobile.net.AssociationOverviewDto
import rw.mworozi.mobile.net.ServiceIndicatorDto
import rw.mworozi.mobile.net.TrendPointDto

// The association portal's colours (design D3): navy brand, zinc greys.
internal val D3Navy = Color(0xFF004085)
internal val D3Ink = Color(0xFF09090B)
internal val D3Muted = Color(0xFF71717A)
internal val D3Line = Color(0xFFE4E4E7)
internal val D3Tile = Color(0xFFF4F4F5)
internal val D3Panel = RoundedCornerShape(12.dp)

/** What the screen shows: the overview (or null while it loads), whether it is the copy saved on the phone, a message. */
data class AssociationDashboardState(
    val data: AssociationOverviewDto? = null,
    val anchors: List<AnchorFarmerDto>? = null,
    val loading: Boolean = false,
    val fromCache: Boolean = false,
    val message: String? = null,
)

/**
 * An association's home, as the design's association dashboard (D3) and the web's: the association and its sector,
 * membership statistics, the sector's operations (each opens its list), GIS & mapping, anchor farmers, farm
 * performance, production trends and service delivery. Shared by Android and iOS; each loads the data and keeps the
 * copy on the phone, so it works offline.
 *
 * [onBack] is null on an association administrator's own dashboard (their home). [viewing] says a system
 * administrator is looking in, read-only.
 */
@Composable
fun AssociationDashboardScreen(
    state: AssociationDashboardState,
    months: Int,
    onMonths: (Int) -> Unit,
    onRefresh: () -> Unit,
    onOpenList: (kind: String, title: String) -> Unit,
    onBack: (() -> Unit)? = null,
    viewing: Boolean = false,
    /** Opens the registrations waiting for review (approve or reject); null when looking in read-only. */
    onReview: (() -> Unit)? = null,
    onManageAnchors: (() -> Unit)? = null,
    onOpenMap: (() -> Unit)? = null,
    quickActions: List<AdminPageLink> = emptyList(),
    onOpenPage: ((String) -> Unit)? = null,
) {
    val d = state.data
    var query by remember { mutableStateOf("") }
    var allFarms by remember { mutableStateOf(false) }
    var allPlaces by remember { mutableStateOf(false) }
    var selectedDistrict by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color(0xFFFAFAFA)),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        onBack?.let { back ->
            item {
                TextButton(onClick = back, contentPadding = PaddingValues(horizontal = 4.dp)) {
                    Text("← " + t("Back"), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Navy)
                }
            }
        }
        item { Heading(d, state) }
        if (viewing) {
            item {
                DashNote(t("You are viewing this association as a system administrator. Everything here is read-only."))
            }
        }
        if (d == null) {
            item {
                if (state.loading) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = D3Navy)
                    }
                } else {
                    DashNote(state.message ?: t("No connection, and nothing is saved on this phone yet. Connect once to load it."))
                }
            }
        } else {
            state.message?.let { item { DashNote(it) } }
            // The web's actions on the association's home: what waits for a decision.
            if (onReview != null && !viewing) {
                item {
                    val waiting = d.membership.applicants
                    DashButton(
                        if (waiting > 0) t("Review registrations") + " ($waiting)" else t("Review registrations"),
                        enabled = true,
                        onClick = onReview,
                    )
                }
            }
            // Every other screen, right here — not only under More (design D3's sidebar is always on screen; a
            // phone's bottom tabs are not, so the dashboard links to the same pages the More tab lists).
            if (onOpenPage != null && !viewing && quickActions.isNotEmpty()) {
                item { DashQuickActions(quickActions, onOpenPage) }
            }

            item { PeriodTabs(months, onMonths) }

            // Membership statistics
            item {
                val m = d.membership
                DashPanel(t("Membership statistics")) {
                    DashTiles(
                        listOf(
                            DashTile(t("Members"), dashCount(m.members), "▲ ${dashCount(m.newThisQuarter)} " + t("this quarter")),
                            DashTile(t("Active"), dashCount(m.active), "${m.activePct}% " + t("of members")),
                            DashTile(t("Applicants"), dashCount(m.applicants), t("waiting for approval")),
                            DashTile(t("Pending invitations"), dashCount(m.pendingActivation), t("not yet activated")),
                        ),
                    )
                }
            }

            // The sector's operations: each tile opens its list.
            val operations = d.operations.orEmpty()
            if (operations.isNotEmpty()) {
                item {
                    DashPanel("${t(sectorName(d.category))} " + t("operations")) {
                        DashTiles(
                            operations.map { op ->
                                // "review" is the registrations queue (the Review tab), not one of the lists.
                                val page = op.page?.takeIf { it.isNotBlank() && it != "review" }
                                DashTile(op.label, op.value, op.sub.orEmpty(), page?.let { { onOpenList(it, op.label) } })
                            },
                        )
                    }
                }
            }

            // GIS & mapping: the members' farms and businesses with a recorded location.
            val places = d.locations.orEmpty().filter { it.hasCoordinates() }
            val districtPlaces = places.filter { place ->
                selectedDistrict == null || gisDistrict(place) == selectedDistrict
            }
            item {
                DashPanel(t("GIS & mapping"), "${t(sectorName(d.category))} " + t("farms and businesses of members with a recorded location")) {
                    if (places.isEmpty()) {
                    DashMuted(t("No member site has valid map coordinates yet."))
                    } else {
                        DashMuted("${dashCount(districtPlaces.size)} " + t("records plotted"))
                        if (onOpenMap != null) {
                            DashButton(t("Open interactive map"), enabled = true, onClick = onOpenMap)
                        }
                        if (selectedDistrict != null) {
                            DashLink(t("All districts")) { selectedDistrict = null }
                        }
                        DistrictBars(places, selectedDistrict) { district ->
                            selectedDistrict = if (selectedDistrict == district) null else district
                            allPlaces = false
                        }
                        (if (allPlaces) districtPlaces else districtPlaces.take(5)).forEach { PlaceRow(it, d.category) }
                        if (districtPlaces.size > 5) {
                            DashLink(if (allPlaces) t("Show fewer") else "${t("All")} ${dashCount(districtPlaces.size)} " + t("locations")) {
                                allPlaces = !allPlaces
                            }
                        }
                    }
                }
            }

            // Anchor farmers
            item {
                DashPanel(t("Anchor farmers"), t("Experienced members chosen by the association to support other members in their area.")) {
                    val anchors = state.anchors
                    when {
                        anchors == null -> DashMuted(t("The anchor farmers could not be loaded. Tap Refresh to try again."))
                        anchors.isEmpty() -> DashMuted(t("No anchor farmers yet. Add one from your members."))
                        else -> anchors.forEach { AnchorRow(it) }
                    }
                    if (onManageAnchors != null && !viewing) {
                        DashButton(t("Manage anchor farmers"), enabled = true, onClick = onManageAnchors)
                    }
                }
            }

            // Farm performance: those needing support first, the first eight, then all.
            val needle = query.trim().lowercase()
            val order = mapOf("NEEDS_SUPPORT" to 0, "STABLE" to 1, "ON_TRACK" to 2, "NO_RECORDS" to 3)
            val farms = d.farms.orEmpty()
                .filter { f -> needle.isEmpty() || listOf(f.name, f.code, f.owner, f.farmerId).joinToString(" ").lowercase().contains(needle) }
                .sortedWith(compareBy<AssociationFarmDto> { order[it.status] ?: 4 }.thenBy { it.name })
            item {
                val shown = if (allFarms) farms else farms.take(8)
                DashPanel(t("Farm performance"), "${dashCount(shown.size)} " + t("of") + " ${dashCount(farms.size)} " + t("farms")) {
                    DashSearch(query, t("Search farm name or ID")) { query = it }
                    if (farms.isEmpty()) {
                        DashMuted(if (needle.isEmpty()) t("No member farms yet.") else t("No member farms match these filters."))
                    }
                    shown.forEach { FarmRow(it) }
                    if (farms.size > 8) {
                        DashLink(if (allFarms) t("Show fewer") else "${t("All")} ${dashCount(farms.size)} " + t("farms")) { allFarms = !allFarms }
                    }
                }
            }

            // Production trends
            val trend = d.trend.orEmpty()
            item {
                DashPanel(t("Production trends"), "${d.trendLabel?.let { t(it) } ?: t("Production")} " + t("per month") + " · " + t("last") + " $months " + t("months")) {
                    if (trend.isEmpty() || trend.all { it.value == 0.0 }) {
                        DashMuted(t("Nothing recorded by member farms in this period."))
                    } else {
                        TrendBars(trend, d.trendUnit.orEmpty())
                    }
                }
            }

            // Service delivery indicators
            val services = d.services.orEmpty()
            if (services.isNotEmpty()) {
                item {
                    DashPanel(t("Service delivery indicators")) {
                        services.forEach { ServiceRow(it) }
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DashButton(if (state.loading) t("Loading…") else t("Refresh"), enabled = !state.loading, onClick = onRefresh)
                if (state.fromCache) DashMuted(t("Saved on this phone. It updates when the phone is online."))
            }
        }
    }
}

@Composable
fun AssociationMapPage(data: AssociationOverviewDto, onBack: () -> Unit) {
    val places = data.locations.orEmpty().filter { it.hasCoordinates() }
    val districts = places.map(::gisDistrict).distinct().sorted()
    var district by remember { mutableStateOf<String?>(null) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var satellite by remember { mutableStateOf(false) }
    val visible = places.filter { district == null || gisDistrict(it) == district }
    val selected = visible.firstOrNull { it.siteId == selectedId }

    Column(Modifier.fillMaxSize().background(Color.White)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { Text("← " + t("Back"), color = D3Navy) }
            Text(t("GIS & mapping"), fontWeight = FontWeight.SemiBold, color = D3Ink)
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = district == null,
                onClick = { district = null; selectedId = null },
                label = { Text(t("All districts")) },
            )
            districts.forEach { name ->
                FilterChip(
                    selected = district == name,
                    onClick = { district = name; selectedId = null },
                    label = { Text(name) },
                )
            }
            FilterChip(
                selected = satellite,
                onClick = { satellite = !satellite },
                label = { Text(if (satellite) t("Map") else t("Satellite")) },
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            GeoMapView(
                modifier = Modifier.fillMaxSize(),
                center = selected?.let { GeoCoordinate(it.latitude, it.longitude) },
                satellite = satellite,
                markers = visible.map { location ->
                    GeoMapMarker(
                        id = location.siteId,
                        title = location.name,
                        latitude = location.latitude,
                        longitude = location.longitude,
                        subtitle = listOfNotNull(location.owner, gisDistrict(location)).joinToString(" · "),
                    )
                },
                outline = emptyList(),
                onCoordinateSelected = {},
                onMarkerSelected = { selectedId = it },
            )
            Text(
                if (satellite) "Imagery © Esri" else "Map data © OpenStreetMap contributors",
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                    .background(Color.White.copy(alpha = 0.88f), RoundedCornerShape(4.dp)).padding(4.dp),
                fontSize = 10.sp,
                color = D3Muted,
            )
            Text(
                "${dashCount(visible.size)} " + t("sites"),
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                    .background(Color.White.copy(alpha = 0.92f), RoundedCornerShape(8.dp)).padding(8.dp),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = D3Ink,
            )
        }
        selected?.let { location ->
            Column(
                Modifier.fillMaxWidth().background(Color(0xFFFAFAFA)).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(location.name, fontWeight = FontWeight.SemiBold, color = D3Ink)
                Text(
                    listOfNotNull(location.owner, location.roleTitle, location.production, gisDistrict(location), location.sector)
                        .joinToString(" · "),
                    color = D3Muted,
                    fontSize = 12.sp,
                )
                Text("${decimal4(location.latitude)}, ${decimal4(location.longitude)}", color = D3Muted, fontSize = 12.sp)
            }
        }
    }
}

// ---------- the parts ----------

@Composable
private fun Heading(d: AssociationOverviewDto?, state: AssociationDashboardState) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(t("Association dashboard"), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = D3Navy)
        Text(
            d?.association?.takeIf { it.isNotBlank() } ?: t("Association"),
            fontSize = 22.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.SemiBold,
            color = D3Ink,
        )
        if (d != null) {
            val farms = d.farms.orEmpty().size
            DashMuted(
                listOf(
                    "${dashCount(farms)} " + if (farms == 1) t("farm") else t("farms"),
                    "${dashCount(d.membership.members)} " + t("members"),
                    if (state.fromCache) t("saved on this phone") else t("up to date"),
                ).joinToString(" · "),
            )
            // The sector, locked: an association works in one value chain.
            Row(
                Modifier
                    .background(D3Navy.copy(alpha = 0.07f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("🔒 ", fontSize = 11.sp)
                Text("${t(sectorName(d.category))} " + t("sector"), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = D3Navy)
            }
        }
    }
}

@Composable
private fun PeriodTabs(months: Int, onMonths: (Int) -> Unit) {
    Row(
        Modifier.background(D3Tile, RoundedCornerShape(8.dp)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        listOf(3, 6, 12).forEach { m ->
            val on = m == months
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (on) Color.White else Color.Transparent)
                    .clickable { onMonths(m) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text("$m " + t("months"), fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = if (on) D3Ink else Color(0xFF52525B))
            }
        }
    }
}

@Composable
internal fun DashPanel(title: String, sub: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color.White, D3Panel)
            .border(BorderStroke(1.dp, D3Line), D3Panel)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = D3Ink)
            sub?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 12.sp, lineHeight = 16.sp, color = D3Muted) }
        }
        content()
    }
}

/**
 * Shortcuts to the role's other screens, shown near the top of its Dashboard tab. The prototype and the web keep
 * these in a sidebar that stays on screen beside the dashboard; a phone has no room for a sidebar, so the dashboard
 * links to them here instead (each still opens from the More tab, same as tapping it there).
 */
@Composable
internal fun DashQuickActions(actions: List<AdminPageLink>, onOpen: (String) -> Unit) {
    if (actions.isEmpty()) return
    DashPanel(t("Pages"), t("Everything else you can do, in one place.")) {
        actions.forEach { action ->
            Column(
                Modifier.fillMaxWidth().clickable { onOpen(action.id) },
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(t(action.title), fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = D3Navy)
                Text(t(action.description), fontSize = 11.5.sp, lineHeight = 15.sp, color = D3Muted, maxLines = 2)
            }
        }
    }
}

internal data class DashTile(val label: String, val value: String, val sub: String, val onClick: (() -> Unit)? = null)

/** Grey tiles two by two, as the design's statistics on a phone. */
@Composable
internal fun DashTiles(tiles: List<DashTile>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { tile ->
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(D3Tile)
                            .let { if (tile.onClick != null) it.clickable(onClick = tile.onClick) else it }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(tile.label, fontSize = 12.sp, lineHeight = 16.sp, color = D3Muted, maxLines = 2)
                        Text(tile.value, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold, color = D3Ink)
                        if (tile.sub.isNotBlank()) Text(tile.sub, fontSize = 11.5.sp, lineHeight = 15.sp, color = D3Muted, maxLines = 2)
                        if (tile.onClick != null) Text(t("See the list") + " ›", fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = D3Navy)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FarmRow(f: AssociationFarmDto) {
    Column(
        Modifier.fillMaxWidth().border(BorderStroke(1.dp, D3Line), RoundedCornerShape(8.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            f.code?.takeIf { it.isNotBlank() }?.let { DashIdTag(it); Spacer(Modifier.width(8.dp)) }
            Box(Modifier.weight(1f))
            DashBadge(farmStatus(f.status), farmTone(f.status))
        }
        Text(f.name.ifBlank { f.code.orEmpty() }, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Ink)
        DashMuted(listOfNotNull(f.owner, f.production?.let { t(productionName(it)) }).filter { it.isNotBlank() }.joinToString(" · "))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DashFigure(t("District"), f.district ?: "—", Modifier.weight(1f))
            DashFigure(t("Farm size"), f.size?.let { t(it) } ?: "—", Modifier.weight(1f))
            DashFigure(f.animalsUnit?.replaceFirstChar { it.uppercase() }?.let { t(it) } ?: t("Animals"), f.animals?.let(::dashCount) ?: "—", Modifier.weight(1f))
        }
        if (f.kpi != null) {
            DashMuted("${f.kpiUnit?.let { t(it) } ?: t("Key figure")}: ${dashDecimal(f.kpi)}")
        }
    }
}

@Composable
private fun PlaceRow(l: AssociationLocationDto, category: String?) {
    val uriHandler = LocalUriHandler.current
    val hasCoordinates = l.hasCoordinates()
    Row(
        Modifier.fillMaxWidth().border(BorderStroke(1.dp, D3Line), RoundedCornerShape(8.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val farm = l.role == null || l.role == "farmer"
        Box(
            Modifier.size(26.dp).background(if (farm) Color(0xFF068ECE) else Color(0xFF15803D), RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (farm) "F" else (l.roleTitle ?: l.role ?: "•").take(1).uppercase(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(l.name.ifBlank { l.code.orEmpty() }, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = D3Ink)
            DashMuted(
                listOfNotNull(
                    if (farm) t(farmLabel(category)) else l.roleTitle,
                    l.district,
                    if (hasCoordinates) "${decimal4(l.latitude)}, ${decimal4(l.longitude)}" else null,
                ).filter { it.isNotBlank() }.joinToString(" · "),
            )
            if (hasCoordinates) {
                DashLink(t("Open map")) {
                    uriHandler.openUri(
                        "https://www.openstreetmap.org/?mlat=${l.latitude}&mlon=${l.longitude}" +
                            "#map=16/${l.latitude}/${l.longitude}",
                    )
                }
            }
        }
        when (l.status) {
            "SUSPENDED" -> DashBadge(t("Suspended"), DashTone.WARN)
            "PENDING_ACTIVATION" -> DashBadge(t("Not yet activated"), DashTone.PLAIN)
            else -> DashBadge(t("Active"), DashTone.OK)
        }
    }
}

internal fun AssociationLocationDto.hasCoordinates(): Boolean =
    latitude in -90.0..90.0 &&
        longitude in -180.0..180.0 &&
        (latitude != 0.0 || longitude != 0.0)

/** How many member sites each district has, as bars: a phone-sized view of the map's spread. */
@Composable
private fun DistrictBars(
    places: List<AssociationLocationDto>,
    selectedDistrict: String?,
    onDistrictSelected: (String) -> Unit,
) {
    val byDistrict = places.groupBy(::gisDistrict).mapValues { it.value.size }.entries.sortedByDescending { it.value }.take(6)
    val max = byDistrict.maxOfOrNull { it.value }?.coerceAtLeast(1) ?: 1
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        byDistrict.forEach { (district, n) ->
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onDistrictSelected(district) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    district,
                    fontSize = 12.sp,
                    fontWeight = if (district == selectedDistrict) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (district == selectedDistrict) D3Navy else D3Ink,
                    modifier = Modifier.width(96.dp),
                    maxLines = 1,
                )
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(D3Tile)) {
                    Box(
                        Modifier.fillMaxWidth(n.toFloat() / max).fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (district == selectedDistrict) D3Navy else Color(0xFF068ECE)),
                    )
                }
                Text(dashCount(n), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = D3Ink)
            }
        }
    }
}

private fun gisDistrict(place: AssociationLocationDto): String =
    place.district?.takeIf(String::isNotBlank) ?: "—"

@Composable
private fun AnchorRow(a: AnchorFarmerDto) {
    Column(
        Modifier.fillMaxWidth().border(BorderStroke(1.dp, D3Line), RoundedCornerShape(8.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(a.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Ink, modifier = Modifier.weight(1f))
            if (a.status == "SUSPENDED") DashBadge(t("Suspended"), DashTone.WARN) else DashBadge(t("Active"), DashTone.OK)
        }
        a.farmerId?.takeIf { it.isNotBlank() }?.let { DashIdTag(it) }
        DashMuted(listOfNotNull(a.farm, a.size?.let { t(it) }, a.district, a.sector?.let { "$it " + t("sector") }).filter { it.isNotBlank() }.joinToString(" · "))
        a.phone?.takeIf { it.isNotBlank() }?.let { DashMuted(maskPhone(it)) }
    }
}

@Composable
private fun TrendBars(points: List<TrendPointDto>, unit: String) {
    val max = points.maxOf { it.value }.takeIf { it > 0 } ?: 1.0
    Row(
        Modifier.fillMaxWidth().height(150.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        points.forEach { p ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                if (p.value > 0) Text(dashShort(p.value), fontSize = 9.sp, color = D3Muted, maxLines = 1)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((105 * (p.value / max)).coerceAtLeast(2.0).dp)
                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                        .background(if (p.value > 0) D3Navy else D3Line),
                )
                Text(dashMonth(p.month), fontSize = 9.sp, color = D3Muted, maxLines = 1)
            }
        }
    }
    if (unit.isNotBlank()) DashMuted(t(unit))
}

@Composable
private fun ServiceRow(s: ServiceIndicatorDto) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(t(s.label), fontSize = 12.5.sp, color = D3Ink, modifier = Modifier.weight(1f))
            Text(s.pct?.let { "$it%" } ?: "—", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = D3Ink)
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(D3Tile)) {
            Box(Modifier.fillMaxWidth(((s.pct ?: 0).coerceIn(0, 100)) / 100f).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(D3Navy))
        }
        s.detail?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 11.sp, color = D3Muted) }
    }
}

@Composable
internal fun DashSearch(value: String, placeholder: String, onChange: (String) -> Unit) {
    Box(
        Modifier.fillMaxWidth().border(BorderStroke(1.dp, D3Line), RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        if (value.isEmpty()) Text("⌕  $placeholder", fontSize = 13.sp, color = Color(0xFFA1A1AA))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(fontSize = 13.sp, color = D3Ink),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

internal enum class DashTone { OK, WARN, PLAIN }

@Composable
internal fun DashBadge(text: String, tone: DashTone) {
    val (bg, fg) = when (tone) {
        DashTone.OK -> Color(0xFFDCFCE7) to Color(0xFF15803D)
        DashTone.WARN -> Color(0xFFFEF3C7) to Color(0xFFB45309)
        DashTone.PLAIN -> Color.White to Color(0xFF3F3F46)
    }
    Box(
        Modifier
            .background(bg, RoundedCornerShape(6.dp))
            .let { if (tone == DashTone.PLAIN) it.border(BorderStroke(1.dp, D3Line), RoundedCornerShape(6.dp)) else it }
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) { Text(text, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = fg, maxLines = 1) }
}

@Composable
internal fun DashIdTag(text: String) {
    Box(Modifier.background(D3Tile, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) {
        Text(text, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = Color(0xFF3F3F46))
    }
}

@Composable
internal fun DashFigure(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, fontSize = 11.sp, color = D3Muted, maxLines = 1)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = D3Ink, maxLines = 1)
    }
}

@Composable
internal fun DashMuted(text: String) {
    if (text.isNotBlank()) Text(text, fontSize = 12.sp, lineHeight = 16.sp, color = D3Muted)
}

@Composable
internal fun DashNote(text: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(D3Navy.copy(alpha = 0.05f), RoundedCornerShape(10.dp))
            .border(BorderStroke(1.dp, D3Navy.copy(alpha = 0.2f)), RoundedCornerShape(10.dp))
            .padding(12.dp),
    ) { Text(text, fontSize = 13.sp, lineHeight = 18.sp, color = D3Ink) }
}

@Composable
internal fun DashLink(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 4.dp)) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = D3Navy)
    }
}

@Composable
internal fun DashButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .border(BorderStroke(1.dp, D3Line), RoundedCornerShape(6.dp))
            .background(Color.White)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) { Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = D3Ink) }
}

// ---------- words and numbers ----------

private fun sectorName(category: String?): String = when (category) {
    "piggery" -> "Piggery"
    "poultry" -> "Poultry"
    "apiculture" -> "Beekeeping"
    else -> "Sector"
}

private fun farmLabel(category: String?): String = when (category) {
    "piggery" -> "Pig farm"
    "poultry" -> "Poultry farm"
    "apiculture" -> "Apiary"
    else -> "Farm"
}

private fun productionName(p: String): String = when (p) {
    "breeder" -> "Breeding"
    "breeder-ai" -> "Breeding & AI"
    "meat" -> "Fattening"
    "broiler" -> "Broilers"
    "layer" -> "Layers"
    else -> p
}

private fun farmStatus(status: String?): String = when (status) {
    "ON_TRACK" -> t("On track")
    "STABLE" -> t("Stable")
    "NEEDS_SUPPORT" -> t("Needs support")
    else -> t("No records yet")
}

private fun farmTone(status: String?): DashTone = when (status) {
    "ON_TRACK" -> DashTone.OK
    "NEEDS_SUPPORT" -> DashTone.WARN
    else -> DashTone.PLAIN
}

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** "2026-10" → "Oct". */
internal fun dashMonth(month: String): String =
    month.substringAfter('-').toIntOrNull()?.let { MONTHS.getOrNull(it - 1) } ?: month

/** 1234 → "1,234". */
internal fun dashCount(n: Int): String = n.toLong().toString().reversed().chunked(3).joinToString(",").reversed().removePrefix(",")

internal fun dashDecimal(v: Double): String {
    val tenths = kotlin.math.round(v * 10).toLong()
    return if (tenths % 10 == 0L) dashCount((tenths / 10).toInt()) else "${tenths / 10}.${kotlin.math.abs(tenths % 10)}"
}

private fun decimal4(v: Double): String {
    val scaled = kotlin.math.round(kotlin.math.abs(v) * 10000).toLong()
    val sign = if (v < 0) "-" else ""
    return "$sign${scaled / 10000}.${(scaled % 10000).toString().padStart(4, '0')}"
}

/** Short bar labels: 1200 → "1.2k". */
internal fun dashShort(v: Double): String = when {
    v >= 1_000_000 -> "${dashDecimal(v / 1_000_000)}M"
    v >= 1_000 -> "${dashDecimal(v / 1_000)}k"
    else -> dashDecimal(v)
}

/** "0781234567" → "078 ••• ••67", as the design shows contacts. */
private fun maskPhone(phone: String): String = if (phone.length >= 10) "${phone.take(3)} ••• ••${phone.takeLast(2)}" else phone
