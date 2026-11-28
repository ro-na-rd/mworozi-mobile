package rw.mworozi.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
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
private val D3Navy = Color(0xFF004085)
private val D3Ink = Color(0xFF09090B)
private val D3Muted = Color(0xFF71717A)
private val D3Line = Color(0xFFE4E4E7)
private val D3Tile = Color(0xFFF4F4F5)
private val D3Panel = RoundedCornerShape(12.dp)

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
) {
    val d = state.data
    var query by remember { mutableStateOf("") }
    var allFarms by remember { mutableStateOf(false) }
    var allPlaces by remember { mutableStateOf(false) }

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
                Note(t("You are viewing this association as a system administrator. Everything here is read-only."))
            }
        }
        if (d == null) {
            item {
                if (state.loading) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = D3Navy)
                    }
                } else {
                    Note(state.message ?: t("No connection, and nothing is saved on this phone yet. Connect once to load it."))
                }
            }
        } else {
            state.message?.let { item { Note(it) } }
            item { PeriodTabs(months, onMonths) }

            // Membership statistics
            item {
                val m = d.membership
                Panel(t("Membership statistics")) {
                    TilePairs(
                        listOf(
                            Tile(t("Members"), count(m.members), "▲ ${count(m.newThisQuarter)} " + t("this quarter")),
                            Tile(t("Active"), count(m.active), "${m.activePct}% " + t("of members")),
                            Tile(t("Applicants"), count(m.applicants), t("waiting for approval")),
                            Tile(t("Pending invitations"), count(m.pendingActivation), t("not yet activated")),
                        ),
                    )
                }
            }

            // The sector's operations: each tile opens its list.
            val operations = d.operations.orEmpty()
            if (operations.isNotEmpty()) {
                item {
                    Panel("${t(sectorName(d.category))} " + t("operations")) {
                        TilePairs(
                            operations.map { op ->
                                // "review" is the registrations queue (the Review tab), not one of the lists.
                                val page = op.page?.takeIf { it.isNotBlank() && it != "review" }
                                Tile(op.label, op.value, op.sub.orEmpty(), page?.let { { onOpenList(it, op.label) } })
                            },
                        )
                    }
                }
            }

            // GIS & mapping: the members' farms and businesses with a recorded location.
            val places = d.locations.orEmpty()
            item {
                Panel(t("GIS & mapping"), "${t(sectorName(d.category))} " + t("farms and businesses of members with a recorded location")) {
                    if (places.isEmpty()) {
                        Muted(t("No member site has a recorded location yet."))
                    } else {
                        Muted("${count(places.size)} " + t("records plotted"))
                        DistrictBars(places)
                        (if (allPlaces) places else places.take(5)).forEach { PlaceRow(it, d.category) }
                        if (places.size > 5) {
                            LinkButton(if (allPlaces) t("Show fewer") else "${t("All")} ${count(places.size)} " + t("locations")) {
                                allPlaces = !allPlaces
                            }
                        }
                    }
                }
            }

            // Anchor farmers
            item {
                Panel(t("Anchor farmers"), t("Experienced members chosen by the association to support other members in their area.")) {
                    val anchors = state.anchors
                    when {
                        anchors == null -> Muted(t("The anchor farmers could not be loaded. Tap Refresh to try again."))
                        anchors.isEmpty() -> Muted(t("No anchor farmers yet. Add one from your members."))
                        else -> anchors.forEach { AnchorRow(it) }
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
                Panel(t("Farm performance"), "${count(shown.size)} " + t("of") + " ${count(farms.size)} " + t("farms")) {
                    SearchBox(query, t("Search farm name or ID")) { query = it }
                    if (farms.isEmpty()) {
                        Muted(if (needle.isEmpty()) t("No member farms yet.") else t("No member farms match these filters."))
                    }
                    shown.forEach { FarmRow(it) }
                    if (farms.size > 8) {
                        LinkButton(if (allFarms) t("Show fewer") else "${t("All")} ${count(farms.size)} " + t("farms")) { allFarms = !allFarms }
                    }
                }
            }

            // Production trends
            val trend = d.trend.orEmpty()
            item {
                Panel(t("Production trends"), "${d.trendLabel?.let { t(it) } ?: t("Production")} " + t("per month") + " · " + t("last") + " $months " + t("months")) {
                    if (trend.isEmpty() || trend.all { it.value == 0.0 }) {
                        Muted(t("Nothing recorded by member farms in this period."))
                    } else {
                        TrendBars(trend, d.trendUnit.orEmpty())
                    }
                }
            }

            // Service delivery indicators
            val services = d.services.orEmpty()
            if (services.isNotEmpty()) {
                item {
                    Panel(t("Service delivery indicators")) {
                        services.forEach { ServiceRow(it) }
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlineButton(if (state.loading) t("Loading…") else t("Refresh"), enabled = !state.loading, onClick = onRefresh)
                if (state.fromCache) Muted(t("Saved on this phone. It updates when the phone is online."))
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
            Muted(
                listOf(
                    "${count(farms)} " + if (farms == 1) t("farm") else t("farms"),
                    "${count(d.membership.members)} " + t("members"),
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
private fun Panel(title: String, sub: String? = null, content: @Composable ColumnScope.() -> Unit) {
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

private data class Tile(val label: String, val value: String, val sub: String, val onClick: (() -> Unit)? = null)

/** Grey tiles two by two, as the design's statistics on a phone. */
@Composable
private fun TilePairs(tiles: List<Tile>) {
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
            f.code?.takeIf { it.isNotBlank() }?.let { IdTag(it); Spacer(Modifier.width(8.dp)) }
            Box(Modifier.weight(1f))
            StatusBadge(farmStatus(f.status), farmTone(f.status))
        }
        Text(f.name.ifBlank { f.code.orEmpty() }, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Ink)
        Muted(listOfNotNull(f.owner, f.production?.let { t(productionName(it)) }).filter { it.isNotBlank() }.joinToString(" · "))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Figure(t("District"), f.district ?: "—", Modifier.weight(1f))
            Figure(t("Farm size"), f.size?.let { t(it) } ?: "—", Modifier.weight(1f))
            Figure(f.animalsUnit?.replaceFirstChar { it.uppercase() }?.let { t(it) } ?: t("Animals"), f.animals?.let(::count) ?: "—", Modifier.weight(1f))
        }
        if (f.kpi != null) {
            Muted("${f.kpiUnit?.let { t(it) } ?: t("Key figure")}: ${decimal(f.kpi)}")
        }
    }
}

@Composable
private fun PlaceRow(l: AssociationLocationDto, category: String?) {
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
            Muted(
                listOfNotNull(
                    if (farm) t(farmLabel(category)) else l.roleTitle,
                    l.district,
                    "${decimal4(l.latitude)}, ${decimal4(l.longitude)}",
                ).filter { it.isNotBlank() }.joinToString(" · "),
            )
        }
        when (l.status) {
            "SUSPENDED" -> StatusBadge(t("Suspended"), Tone.WARN)
            "PENDING_ACTIVATION" -> StatusBadge(t("Not yet activated"), Tone.PLAIN)
            else -> StatusBadge(t("Active"), Tone.OK)
        }
    }
}

/** How many member sites each district has, as bars: a phone-sized view of the map's spread. */
@Composable
private fun DistrictBars(places: List<AssociationLocationDto>) {
    val byDistrict = places.groupBy { it.district ?: "—" }.mapValues { it.value.size }.entries.sortedByDescending { it.value }.take(6)
    val max = byDistrict.maxOfOrNull { it.value }?.coerceAtLeast(1) ?: 1
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        byDistrict.forEach { (district, n) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(district, fontSize = 12.sp, color = D3Ink, modifier = Modifier.width(96.dp), maxLines = 1)
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(D3Tile)) {
                    Box(Modifier.fillMaxWidth(n.toFloat() / max).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(Color(0xFF068ECE)))
                }
                Text(count(n), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = D3Ink)
            }
        }
    }
}

@Composable
private fun AnchorRow(a: AnchorFarmerDto) {
    Column(
        Modifier.fillMaxWidth().border(BorderStroke(1.dp, D3Line), RoundedCornerShape(8.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(a.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Ink, modifier = Modifier.weight(1f))
            if (a.status == "SUSPENDED") StatusBadge(t("Suspended"), Tone.WARN) else StatusBadge(t("Active"), Tone.OK)
        }
        a.farmerId?.takeIf { it.isNotBlank() }?.let { IdTag(it) }
        Muted(listOfNotNull(a.farm, a.size?.let { t(it) }, a.district, a.sector?.let { "$it " + t("sector") }).filter { it.isNotBlank() }.joinToString(" · "))
        a.phone?.takeIf { it.isNotBlank() }?.let { Muted(maskPhone(it)) }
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
                if (p.value > 0) Text(short(p.value), fontSize = 9.sp, color = D3Muted, maxLines = 1)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((105 * (p.value / max)).coerceAtLeast(2.0).dp)
                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                        .background(if (p.value > 0) D3Navy else D3Line),
                )
                Text(monthShort(p.month), fontSize = 9.sp, color = D3Muted, maxLines = 1)
            }
        }
    }
    if (unit.isNotBlank()) Muted(t(unit))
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
private fun SearchBox(value: String, placeholder: String, onChange: (String) -> Unit) {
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

private enum class Tone { OK, WARN, PLAIN }

@Composable
private fun StatusBadge(text: String, tone: Tone) {
    val (bg, fg) = when (tone) {
        Tone.OK -> Color(0xFFDCFCE7) to Color(0xFF15803D)
        Tone.WARN -> Color(0xFFFEF3C7) to Color(0xFFB45309)
        Tone.PLAIN -> Color.White to Color(0xFF3F3F46)
    }
    Box(
        Modifier
            .background(bg, RoundedCornerShape(6.dp))
            .let { if (tone == Tone.PLAIN) it.border(BorderStroke(1.dp, D3Line), RoundedCornerShape(6.dp)) else it }
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) { Text(text, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = fg, maxLines = 1) }
}

@Composable
private fun IdTag(text: String) {
    Box(Modifier.background(D3Tile, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) {
        Text(text, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = Color(0xFF3F3F46))
    }
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, fontSize = 11.sp, color = D3Muted, maxLines = 1)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = D3Ink, maxLines = 1)
    }
}

@Composable
private fun Muted(text: String) {
    if (text.isNotBlank()) Text(text, fontSize = 12.sp, lineHeight = 16.sp, color = D3Muted)
}

@Composable
private fun Note(text: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(D3Navy.copy(alpha = 0.05f), RoundedCornerShape(10.dp))
            .border(BorderStroke(1.dp, D3Navy.copy(alpha = 0.2f)), RoundedCornerShape(10.dp))
            .padding(12.dp),
    ) { Text(text, fontSize = 13.sp, lineHeight = 18.sp, color = D3Ink) }
}

@Composable
private fun LinkButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 4.dp)) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = D3Navy)
    }
}

@Composable
private fun OutlineButton(text: String, enabled: Boolean, onClick: () -> Unit) {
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

private fun farmTone(status: String?): Tone = when (status) {
    "ON_TRACK" -> Tone.OK
    "NEEDS_SUPPORT" -> Tone.WARN
    else -> Tone.PLAIN
}

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** "2026-10" → "Oct". */
private fun monthShort(month: String): String =
    month.substringAfter('-').toIntOrNull()?.let { MONTHS.getOrNull(it - 1) } ?: month

/** 1234 → "1,234". */
private fun count(n: Int): String = n.toLong().toString().reversed().chunked(3).joinToString(",").reversed().removePrefix(",")

private fun decimal(v: Double): String {
    val tenths = kotlin.math.round(v * 10).toLong()
    return if (tenths % 10 == 0L) count((tenths / 10).toInt()) else "${tenths / 10}.${kotlin.math.abs(tenths % 10)}"
}

private fun decimal4(v: Double): String {
    val scaled = kotlin.math.round(kotlin.math.abs(v) * 10000).toLong()
    val sign = if (v < 0) "-" else ""
    return "$sign${scaled / 10000}.${(scaled % 10000).toString().padStart(4, '0')}"
}

/** Short bar labels: 1200 → "1.2k". */
private fun short(v: Double): String = when {
    v >= 1_000_000 -> "${decimal(v / 1_000_000)}M"
    v >= 1_000 -> "${decimal(v / 1_000)}k"
    else -> decimal(v)
}

/** "0781234567" → "078 ••• ••67", as the design shows contacts. */
private fun maskPhone(phone: String): String = if (phone.length >= 10) "${phone.take(3)} ••• ••${phone.takeLast(2)}" else phone
