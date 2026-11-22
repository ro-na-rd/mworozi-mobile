package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import rw.mworozi.mobile.i18n.t
import rw.mworozi.mobile.net.BatchScheduleDto
import rw.mworozi.mobile.net.HealthConcernDto
import rw.mworozi.mobile.net.QuarterlyDto
import rw.mworozi.mobile.net.SaleDto
import rw.mworozi.mobile.net.ScheduledDoseDto
import rw.mworozi.mobile.net.VetRequestDto

private val Page = PaddingValues(horizontal = 16.dp, vertical = 8.dp)

/** Sales and dispatches: the totals on top, then each sale as a card with the buyer's initial. */
@Composable
fun SalesTab(state: FarmUiState) {
    val sales = state.sales
    LazyColumn(contentPadding = Page, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (sales == null) {
            item { EmptyState(t("No sales yet"), t("Sales and transfers you record appear here.")) }
            return@LazyColumn
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                sales.eggsInStock?.let { StatTile(t("eggs in stock"), "$it", Modifier.weight(1f)) }
                StatTile(t("trays sold"), "${"%.1f".format(sales.traysSold)}", Modifier.weight(1f))
                StatTile(t("sales"), "${sales.sales.size}", Modifier.weight(1f))
            }
        }
        item { SectionHeader(t("Sales and transfers")) }
        if (sales.sales.isEmpty()) item { EmptyState(t("No sales yet"), t("Sales and transfers you record appear here.")) }
        itemsIndexed(sales.sales, key = { _, s -> s.id }) { index, sale -> Appear(index) { SaleCard(sale) } }
    }
}

@Composable
private fun SaleCard(sale: SaleDto) {
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(sale.customer.ifBlank { sale.code })
            Column(Modifier.weight(1f)) {
                Text(sale.customer.ifBlank { sale.code }, style = MaterialTheme.typography.titleSmall)
                Text(listOfNotNull(sale.soldOn, sale.batchCode, sale.place).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${"%.0f".format(sale.kg)} kg", style = MaterialTheme.typography.titleSmall)
                if (sale.status == "DELIVERED") StatusChip(t("Delivered"), ChipTone.OK) else StatusChip(t("On the way"), ChipTone.WAIT)
            }
        }
    }
}

/** Health: the vaccination timeline per batch, then the health concerns the farmer reported. */
@Composable
fun HealthTab(state: FarmUiState) {
    LazyColumn(contentPadding = Page, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { SectionHeader(t("Vaccinations"), t("Given doses are ticked. Overdue ones need attention first.")) }
        if (state.vaccinations.isEmpty()) item { EmptyState(t("No vaccination schedule yet"), t("It appears once a batch is registered.")) }
        itemsIndexed(state.vaccinations, key = { _, b -> b.batchId }) { index, batch ->
            Appear(index) { VaccinationCard(batch) }
        }
        item { SectionHeader(t("Health concerns")) }
        if (state.concerns.isEmpty()) item { EmptyState(t("No health concerns reported")) }
        itemsIndexed(state.concerns, key = { _, c -> c.id }) { index, concern ->
            Appear(index) { ConcernCard(concern) }
        }
    }
}

@Composable
private fun VaccinationCard(batch: BatchScheduleDto) {
    SectionCard {
        Text("${batch.batchCode} · ${t("house")} ${batch.house ?: "–"}", style = MaterialTheme.typography.titleSmall)
        batch.doses.forEach { dose -> DoseRow(dose) }
    }
}

@Composable
private fun DoseRow(dose: ScheduledDoseDto) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(dose.name, style = MaterialTheme.typography.bodyMedium)
            Text("${dose.whenText} · ${dose.due}", style = MaterialTheme.typography.bodySmall)
        }
        when (dose.status) {
            "GIVEN" -> StatusChip("✓ ${t("Given")}", ChipTone.OK)
            "OVERDUE" -> StatusChip(t("Overdue"), ChipTone.BAD)
            "DUE" -> StatusChip(t("Due soon"), ChipTone.WAIT)
            else -> StatusChip(t("Upcoming"), ChipTone.NEUTRAL)
        }
    }
}

@Composable
private fun ConcernCard(concern: HealthConcernDto) {
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(concern.concern, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            StatusChip(concernStatus(concern.status), if (concern.status == "CONFIRMED") ChipTone.BAD else ChipTone.WAIT)
        }
        Text(
            listOfNotNull(concern.noticedOn, concern.batchCode, "${concern.birdsAffected} ${t("birds")}").joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
        )
        concern.details?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

private fun concernStatus(status: String): String = when (status) {
    "NOT_CONFIRMED" -> t("Not confirmed")
    "VET_REVIEW" -> t("With the vet")
    "MANAGED" -> t("Managed")
    "CONFIRMED" -> t("Confirmed")
    else -> status
}

/** Vet requests: each one with its urgency, and a step line showing how far it has got. */
@Composable
fun VetsTab(state: FarmUiState) {
    LazyColumn(contentPadding = Page, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { SectionHeader(t("Vet requests"), t("Ask a vet to come to the farm.")) }
        if (state.vetRequests.isEmpty()) item { EmptyState(t("No vet requests yet"), t("Requests you send appear here.")) }
        itemsIndexed(state.vetRequests, key = { _, r -> r.id }) { index, request ->
            Appear(index) { VetRequestCard(request) }
        }
    }
}

private val vetSteps = listOf("NEW", "ASSIGNED", "IN_PROGRESS", "COMPLETED")

@Composable
private fun VetRequestCard(request: VetRequestDto) {
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(request.code, style = MaterialTheme.typography.titleSmall)
            StatusChip(vetStatus(request.status), vetTone(request.status))
        }
        Text(listOfNotNull(request.reason, request.batchCode, request.preferredOn).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
        // The steps the request goes through: done steps are filled.
        val reached = vetSteps.indexOf(request.status).coerceAtLeast(if (request.status == "CANCELLED") -1 else 0)
        SegmentedBar(vetSteps.mapIndexed { i, _ -> 1f to if (i <= reached) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant })
        (request.vetName ?: request.chosenVetName)?.let { Text("${t("Vet")}: $it", style = MaterialTheme.typography.bodySmall) }
        if (request.waitingForChosen) {
            Text(t("Waiting for the vet you chose. It goes to other vets if they do not answer in time."), style = MaterialTheme.typography.bodySmall)
        }
        request.outcome?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

private fun vetStatus(status: String): String = when (status) {
    "NEW" -> t("New")
    "ASSIGNED" -> t("Assigned")
    "IN_PROGRESS" -> t("In progress")
    "COMPLETED" -> t("Completed")
    "CANCELLED" -> t("Cancelled")
    else -> status
}

private fun vetTone(status: String): ChipTone = when (status) {
    "COMPLETED" -> ChipTone.OK
    "CANCELLED" -> ChipTone.NEUTRAL
    else -> ChipTone.WAIT
}

/** The quarterly report: each figure reported, next to the one counted from the records. */
@Composable
fun ReportsTab(state: FarmUiState) {
    val report: QuarterlyDto? = state.quarterly
    LazyColumn(contentPadding = Page, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (report == null) {
            item { EmptyState(t("No quarterly report yet")) }
            return@LazyColumn
        }
        item {
            SectionCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(report.label.ifBlank { "Q${report.quarter} ${report.year}" }, style = MaterialTheme.typography.titleSmall)
                    if (report.status == "SUBMITTED") StatusChip(t("Submitted"), ChipTone.OK) else StatusChip(t("Draft"), ChipTone.WAIT)
                }
                Text(t("Figures counted from your daily records are shown next to what you reported."), style = MaterialTheme.typography.bodySmall)
            }
        }
        item { SectionHeader(t("Indicators")) }
        itemsIndexed(report.indicators, key = { _, i -> i.key }) { index, indicator ->
            Appear(index) {
                SectionCard {
                    Text(t(indicator.label), style = MaterialTheme.typography.bodyMedium)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(t("reported"), indicator.value?.let { "%.0f".format(it) } ?: "–", Modifier.weight(1f))
                        StatTile(t("counted"), indicator.counted?.let { "%.0f".format(it) } ?: "–", Modifier.weight(1f))
                    }
                }
            }
        }
        if (report.batches.isNotEmpty()) {
            item { SectionHeader(t("Batches placed in this quarter")) }
            itemsIndexed(report.batches, key = { _, b -> b.code }) { index, batch ->
                Appear(index) {
                    SectionCard {
                        Text("${batch.code} · ${batch.placedOn}", style = MaterialTheme.typography.bodyMedium)
                        Text("${batch.chicks} ${t("birds")}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
