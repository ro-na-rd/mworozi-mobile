package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.net.AuthMeDto
import rw.mworozi.mobile.net.NationalAlertDto
import rw.mworozi.mobile.net.NationalApplicantDto
import rw.mworozi.mobile.net.NationalDashboardDto
import rw.mworozi.mobile.net.NationalKpiDto
import rw.mworozi.mobile.net.NationalPulseDto
import rw.mworozi.mobile.net.NationalPulseItemDto
import rw.mworozi.mobile.net.NationalSectorCardDto
import rw.mworozi.mobile.net.nationalDashboard
import rw.mworozi.mobile.net.nationalPulse

/**
 * The national dashboard (design D1): this week on the platform, each sector side by side (never added together),
 * alerts, registrations to approve, the busiest districts and the charts. Every tile and row opens its page.
 */
@Composable
internal fun NationalDashboardScreen(context: AdminContext, me: AuthMeDto, onOpenPage: (String) -> Unit) {
    var months by remember { mutableStateOf(6) }
    val dashboard = rememberAdminLoad(context, "national.dashboard.$months", NationalDashboardDto.serializer()) {
        context.api.nationalDashboard(months)
    }
    val pulse = rememberAdminLoad(context, "national.pulse", NationalPulseDto.serializer()) { context.api.nationalPulse() }
    val info = rememberNationalContext(context).state.value
    val state = dashboard.state
    val d = state.value
    val organisation = info?.organisation?.let { it.shortName ?: it.name } ?: me.organisation?.name
    val sectors = (info?.sectors?.map { it.name } ?: d?.sectors?.map { it.label }).orEmpty()

    AdminList {
        item {
            ScreenTitle(
                "National dashboard",
                listOfNotNull(
                    organisation?.let { "$it · national level" },
                    sectors.takeIf { it.isNotEmpty() }?.joinToString(", "),
                    if (nationalMayDecide(me)) null else "View only",
                ).joinToString(" · ").ifBlank { null },
            )
        }
        item { NationalPeriodChips(months) { months = it } }
        item { MutedText("Each sector is shown separately.") }

        val week = pulse.state.value?.thisWeek.orEmpty()
        if (week.isNotEmpty()) item { ThisWeek(week, onOpenPage) }

        nationalLoadState(state)
        if (d != null) {
            val pendingNational = d.sectors.sumOf { it.pendingNational }
            val unconfirmed = d.sectors.sumOf { it.healthReported - it.healthConfirmed }
            val tiles = d.sectors.map { s ->
                NationalKpiDto(
                    "${s.label} · registered actors",
                    nationalCount(s.actors),
                    "${nationalCount(s.members)} association members · ${nationalCount(s.independent)} independent farmers",
                )
            } + listOf(
                NationalKpiDto(
                    "Registrations to approve",
                    nationalCount(pendingNational),
                    "farmers not under an association · " + d.sectors.joinToString(" · ") { "${it.label.lowercase()} ${it.pendingNational}" },
                    if (pendingNational > 0) "amber" else null,
                ),
                NationalKpiDto(
                    "Health reports without confirmation",
                    nationalCount(unconfirmed),
                    d.sectors.joinToString(" · ") { "${it.label.lowercase()} ${it.healthReported - it.healthConfirmed}" } + " · ${d.period}",
                    if (unconfirmed > 0) "red" else null,
                ),
            )
            item {
                NationalTiles(tiles) { i ->
                    when {
                        i < d.sectors.size -> ({ onOpenPage("$NATIONAL_SECTOR:${d.sectors[i].category}") })
                        i == d.sectors.size -> ({ onOpenPage(NATIONAL_REGISTRATIONS) })
                        else -> ({ onOpenPage(NATIONAL_HEALTH) })
                    }
                }
            }

            item { SectionTitle("Sectors at a glance", "${d.period} · associations and independent farmers") }
            items(d.sectors) { s -> SectorCard(s) { onOpenPage("$NATIONAL_SECTOR:${s.category}") } }

            item { SectionTitle("Alerts", "Registrations, reporting and unconfirmed health reports") }
            if (d.alerts.isEmpty()) item { MutedText("No alerts.") }
            items(d.alerts) { a -> AlertRow(a, nationalPageForLink(a.link)?.let { page -> { onOpenPage(page) } }) }

            item { SectionTitle("Registrations to approve", "Farmers not under an association") }
            if (d.toApprove.isEmpty()) item { MutedText("Nothing waiting for the national level.") }
            items(d.toApprove) { a ->
                ToApproveRow(a) { onOpenPage("$NATIONAL_REGISTRATIONS:${a.reference}") }
            }
            item { NationalLink("All registrations") { onOpenPage(NATIONAL_REGISTRATIONS) } }
        }

        pulse.state.value?.let { p ->
            item { SectionTitle("Districts with the most farms and businesses") }
            if (p.districts.isEmpty()) item { MutedText("No farms registered yet.") }
            items(p.districts) { x ->
                AdminCard(onClick = { onOpenPage(mapPage(district = x.district)) }) {
                    NationalCardTitle(x.district)
                    x.province?.let { MutedText(it) }
                    NationalRow("Farms and businesses", nationalCount(x.farms))
                    NationalRow("Recording this month", nationalCount(x.recording))
                    NationalRow("Open health reports", nationalCount(x.openAlerts), if (x.openAlerts > 0) NationalRed else AdminInk)
                }
            }
            item { SecondaryButton("Open the national map") { onOpenPage(NATIONAL_MAP) } }
        }

        if (d != null) {
            item { SectionTitle("Charts", d.period) }
            items(d.charts) { NationalChartCard(it) }
            d.reporting?.let { chart -> item { NationalChartCard(chart) } }
        }

        item { SectionTitle("Pages") }
        items(nationalMorePages(me)) { link ->
            AdminCard(onClick = { onOpenPage(link.id) }) {
                Text(link.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                MutedText(link.description)
            }
        }
        item {
            RefreshButton(state.loading || pulse.state.loading) {
                dashboard.refresh()
                pulse.refresh()
            }
        }
    }
}

/** This week on the platform against the week before: one tile per activity, each opening its page. */
@Composable
private fun ThisWeek(items: List<NationalPulseItemDto>, onOpenPage: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("This week on the platform", "Last 7 days against the 7 days before")
        NationalTiles(
            items.map { i ->
                val diff = i.value - i.previous
                NationalKpiDto(
                    i.label,
                    nationalCount(i.value),
                    when {
                        diff == 0 -> "same as last week"
                        diff > 0 -> "↗ +${nationalCount(diff)} vs last week"
                        else -> "↘ ${nationalCount(diff)} vs last week"
                    },
                )
            },
        ) { index -> nationalPageForLink(items[index].link)?.let { page -> { onOpenPage(page) } } }
    }
}

@Composable
private fun SectorCard(s: NationalSectorCardDto, onClick: () -> Unit) {
    AdminCard(onClick = onClick) {
        NationalCardTitle(s.label)
        MutedText(s.associations.joinToString(", ").ifBlank { "No association yet" })
        NationalRow("Members", nationalCount(s.members))
        NationalRow("Independent farmers", nationalCount(s.independent))
        NationalRow("Pending · association", nationalCount(s.pendingAssociation))
        NationalRow("Pending · national", nationalCount(s.pendingNational), if (s.pendingNational > 0) NationalAmber else AdminInk)
        NationalRow("Reporting · this month", s.reporting?.let { nationalNumber(it) + "%" } ?: "No farmers")
        NationalRow("Health · reported · confirmed", "${s.healthReported} · ${s.healthConfirmed}")
        NationalRow("Main output", if (s.outputUnit.isNotBlank()) "${s.outputLabel}: ${nationalNumber(s.output)} ${s.outputUnit}" else s.outputLabel)
        Text("Open the sector", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AdminBlue)
    }
}

@Composable
private fun AlertRow(a: NationalAlertDto, onClick: (() -> Unit)?) {
    AdminCard(onClick = onClick) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Text(nationalDayMonth(a.on), fontSize = 12.sp, color = AdminMuted, modifier = Modifier.width(52.dp))
            Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(a.title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AdminInk)
                if (a.sub.isNotBlank()) MutedText(a.sub)
            }
            StatusChip(
                a.type,
                when (a.type) {
                    "Health" -> ChipKind.BAD
                    "Reporting" -> ChipKind.WAIT
                    else -> ChipKind.NEUTRAL
                },
            )
        }
    }
}

@Composable
private fun ToApproveRow(a: NationalApplicantDto, onReview: () -> Unit) {
    AdminCard(onClick = onReview) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(nationalDayMonth(a.submitted), fontSize = 12.sp, color = AdminMuted, modifier = Modifier.width(52.dp))
            Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("${a.name} · ${a.role}", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AdminInk)
                MutedText(
                    listOfNotNull(a.sector, a.province ?: "Location not given", a.declared?.let { "declares membership of $it" })
                        .joinToString(" · "),
                )
            }
            Box { SecondaryButton(if (a.declared != null) "Forward" else "Review", onClick = onReview) }
        }
    }
}
