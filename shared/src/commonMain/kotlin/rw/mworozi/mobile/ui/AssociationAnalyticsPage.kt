package rw.mworozi.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.net.AnalyticsChartDto
import rw.mworozi.mobile.net.AssociationAnalyticsDto
import rw.mworozi.mobile.net.AuthMeDto
import rw.mworozi.mobile.net.associationAnalytics

// The web's Analytics page for an association (analytics-page.tsx): figures and charts of membership, production and
// the key figure by month, and members by district and actor type, for 6 or 12 months, a district and an actor type.

private const val ALL = "__all"

/** A chart value as text: whole numbers without decimals, others to one decimal. */
internal fun chartNumber(value: Double): String {
    val rounded = kotlin.math.round(value * 10) / 10
    return if (rounded == kotlin.math.floor(rounded)) rounded.toLong().toString() else rounded.toString()
}

@Composable
internal fun AssociationAnalyticsPage(context: AdminContext, me: AuthMeDto, onBack: () -> Unit) {
    var months by remember { mutableStateOf(12) }
    var district by remember { mutableStateOf("") }
    var actor by remember { mutableStateOf("") }
    val load = rememberAdminLoad(
        context,
        "assoc.analytics.${me.activeRoleId ?: "own"}.$months.$district.$actor",
        AssociationAnalyticsDto.serializer(),
    ) { context.api.associationAnalytics(months, district, actor) }
    // The lists of districts and actor types, kept while a new answer loads.
    var known by remember { mutableStateOf<AssociationAnalyticsDto?>(null) }
    val s = load.state
    LaunchedEffect(s.value) { s.value?.let { known = it } }
    val data = s.value
    val lists = data ?: known
    AdminList {
        item { BackButton(onBack) }
        item { ScreenTitle("Analytics", "Trends for ${me.association?.name ?: "your association's"} members only.") }
        item { SectionTitle("Period") }
        item { AssocChoices(listOf("12" to "Last 12 months", "6" to "Last 6 months"), months.toString()) { months = it.toInt() } }
        lists?.districts?.takeIf { it.isNotEmpty() }?.let { districts ->
            item { SectionTitle("District") }
            item { AssocChoices(listOf(ALL to "All districts") + districts.map { it to it }, district.ifBlank { ALL }) { district = if (it == ALL) "" else it } }
        }
        lists?.actors?.takeIf { it.isNotEmpty() }?.let { actors ->
            item { SectionTitle("Actor type") }
            item {
                AssocChoices(listOf(ALL to "All actor types") + actors.map { it.role to it.title }, actor.ifBlank { ALL }) {
                    actor = if (it == ALL) "" else it
                }
            }
        }
        if (s.fromCache) item { SavedNote() }
        if (s.notAllowed) item { MutedText("Your role cannot see the analytics.") }
        if (data == null) {
            item { LoadingOrMessage(s) }
        } else {
            if (data.kpis.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        data.kpis.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                pair.forEach { k -> StatTile(label = k.label, value = k.value, sub = k.sub, modifier = Modifier.weight(1f)) }
                                if (pair.size == 1) Box(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            if (data.charts.isEmpty()) item { MutedText("Nothing to chart yet.") }
            items(data.charts, key = { it.key }) { chart -> ChartCard(chart) }
        }
        item { RefreshButton(s.loading) { load.refresh() } }
    }
}

/** A chart as horizontal bars, one per month, district or actor type, with its value. */
@Composable
private fun ChartCard(chart: AnalyticsChartDto) {
    AdminCard {
        Text(chart.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
        listOfNotNull(chart.meta, chart.unit?.takeIf { it.isNotBlank() }?.let { "in $it" })
            .filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }?.let { MutedText(it.joinToString(" · ")) }
        chart.note?.takeIf { it.isNotBlank() }?.let { MutedText(it) }
        val max = chart.bars.maxOfOrNull { it.value }?.takeIf { it > 0 } ?: 1.0
        if (chart.bars.isEmpty()) MutedText("Nothing recorded yet.")
        chart.bars.forEach { bar ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(bar.label, fontSize = 12.sp, color = AdminMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(92.dp))
                Box(Modifier.weight(1f).height(14.dp)) {
                    val fraction = (bar.value / max).toFloat().coerceIn(0f, 1f)
                    if (fraction > 0f) {
                        Box(Modifier.fillMaxWidth(fraction).height(14.dp).background(AdminBlue, RoundedCornerShape(3.dp)))
                    }
                }
                Text(chartNumber(bar.value), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = AdminInk, modifier = Modifier.width(56.dp))
            }
        }
    }
}
