package rw.mworozi.mobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import rw.mworozi.mobile.db.PendingRecord
import rw.mworozi.mobile.db.SyncStatus
import rw.mworozi.mobile.domain.MORTALITY_CAUSES
import rw.mworozi.mobile.domain.RecordKind
import rw.mworozi.mobile.domain.TIMES_OF_DAY
import rw.mworozi.mobile.i18n.t
import rw.mworozi.mobile.net.BatchDto
import rw.mworozi.mobile.net.EggDayDto
import rw.mworozi.mobile.net.FarmDto
import rw.mworozi.mobile.net.FarmRecordDto
import rw.mworozi.mobile.net.FeedStockDto
import rw.mworozi.mobile.net.FeedTransactionDto
import rw.mworozi.mobile.ui.theme.Success
import rw.mworozi.mobile.ui.theme.Warning

private val Page = PaddingValues(horizontal = 16.dp, vertical = 8.dp)

@Composable
fun FarmsScreen(
    viewModel: FarmsViewModel,
    onOpenFarm: (String) -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionHeader(t("My farms"), t("Tap a farm to see its batches and enter records."))
                state.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    OutlinedButton(onClick = viewModel::refresh, enabled = !state.loading) { Text(t("Refresh")) }
                    TextButton(onClick = onSignOut) { Text(t("Sign out")) }
                    TextButton(onClick = onBack) { Text(t("Home")) }
                }
            }
            if (state.loading) {
                item { CircularProgressIndicator(modifier = Modifier.padding(8.dp)) }
            }
            if (!state.loading && state.farms.isEmpty() && state.message == null) {
                item { EmptyState(t("No farms yet"), t("Your farms appear here once your registration is approved.")) }
            }
            itemsIndexed(state.farms, key = { _, farm -> farm.id }) { index, farm ->
                Appear(index) { FarmCard(farm, onClick = { onOpenFarm(farm.id) }) }
            }
        }
    }
}

@Composable
private fun FarmCard(farm: FarmDto, onClick: () -> Unit) {
    SectionCard(modifier = Modifier.clickable(onClick = onClick)) {
        HeroBanner(image = categoryImage(farm.category), title = farm.name.ifBlank { t("Farm") }, height = 120.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(farm.code.orEmpty(), style = MaterialTheme.typography.bodySmall)
            if (farm.approved) {
                StatusChip(t("Approved"), ChipTone.OK)
            } else {
                StatusChip(approvalLabel(farm.status), if (farm.status == "REJECTED") ChipTone.BAD else ChipTone.WAIT)
            }
        }
    }
}

private fun approvalLabel(status: String?): String = when (status) {
    "REJECTED" -> t("Not approved")
    else -> t("Waiting for approval")
}

/** The farm's page: a header, scrollable section tabs, and the chosen section. */
@Composable
fun FarmScreen(viewModel: FarmViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onBack) { Text(t("Back")) }
                }
                Text(state.farm?.name ?: t("Farm"), style = MaterialTheme.typography.headlineSmall)
                state.farm?.let { farm ->
                    Text(listOfNotNull(farm.category, farm.code).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                }
                state.message?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FarmTab.entries.forEach { tab ->
                    FilterChip(
                        selected = state.tab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        label = { Text(tabLabel(tab)) },
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            if (state.loading) CircularProgressIndicator(modifier = Modifier.padding(16.dp))

            when (state.tab) {
                FarmTab.OVERVIEW -> OverviewTab(state, viewModel)
                FarmTab.RECORDS -> RecordsTab(state, viewModel)
                FarmTab.EGGS -> EggsTab(state)
                FarmTab.FEED -> FeedTab(state)
                FarmTab.SALES -> SalesTab(state)
                FarmTab.HEALTH -> HealthTab(state)
                FarmTab.VETS -> VetsTab(state)
                FarmTab.REPORTS -> ReportsTab(state)
            }
        }
    }
}

private fun tabLabel(tab: FarmTab): String = when (tab) {
    FarmTab.OVERVIEW -> t("Overview")
    FarmTab.RECORDS -> t("Records")
    FarmTab.EGGS -> t("Eggs")
    FarmTab.FEED -> t("Feed")
    FarmTab.SALES -> t("Sales")
    FarmTab.HEALTH -> t("Health")
    FarmTab.VETS -> t("Vets")
    FarmTab.REPORTS -> t("Reports")
}

@Composable
private fun OverviewTab(state: FarmUiState, viewModel: FarmViewModel) {
    LazyColumn(contentPadding = Page, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.farm?.approved == true && state.dashboard != null) {
            item { QuickRecordGrid(state, viewModel) }
            item { BatchPanel(state, viewModel) }
        }
        if (state.farm?.approved == false) {
            item {
                SectionCard {
                    Text(
                        t("This farm is not approved yet, so records cannot be entered. The association or RAB reviews it first."),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        state.dashboard?.let { dashboard ->
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile(t("chicks on farm"), "${dashboard.chicksOnFarm}", Modifier.weight(1f))
                    StatTile(t("active batches"), "${state.activeBatches.size}", Modifier.weight(1f))
                    StatTile(t("mortality"), "${"%.1f".format(dashboard.mortalityRate)}%", Modifier.weight(1f))
                }
            }
            item { SectionHeader(t("Batches on the farm")) }
            if (state.activeBatches.isEmpty()) {
                item { EmptyState(t("No active batches yet"), t("Register a batch above when the chicks arrive.")) }
            }
            itemsIndexed(state.activeBatches, key = { _, b -> b.id }) { index, batch ->
                Appear(index) { BatchCard(batch, layer = state.layer) }
            }
        }
    }
}

@Composable
private fun BatchCard(batch: BatchDto, layer: Boolean) {
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(batch.code, style = MaterialTheme.typography.titleSmall)
                Text("${t("House")} ${batch.house}${batch.houseName?.let { " · $it" } ?: ""} · ${batch.ageDays} ${t("days old")}", style = MaterialTheme.typography.bodySmall)
            }
            if (batch.watch) StatusChip(t("Watch"), ChipTone.BAD) else StatusChip("${batch.currentChicks}", ChipTone.NEUTRAL)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(t("birds now"), "${batch.currentChicks}", Modifier.weight(1f))
            StatTile(t("mortality"), "${"%.1f".format(batch.mortalityRate)}%", Modifier.weight(1f))
            StatTile(if (layer) t("eggs") else t("feed kg"), if (layer) "${batch.eggs}" else "${"%.0f".format(batch.feedKg)}", Modifier.weight(1f))
        }
        ShareBar(fraction = (batch.mortalityRate / 5.0).toFloat(), color = if (batch.watch) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        Text(t("Mortality bar: the full bar is 5%, the level at which the farm is flagged."), style = MaterialTheme.typography.bodySmall)
    }
}

/** Records: the form to enter today's record, what is still on the phone, and the records the server has. */
@Composable
private fun RecordsTab(state: FarmUiState, viewModel: FarmViewModel) {
    LazyColumn(contentPadding = Page, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.farm?.approved == true && state.kinds.isNotEmpty()) {
            item { RecordForm(state, viewModel) }
        }
        if (state.pending.isNotEmpty()) {
            item { SectionHeader(t("Waiting on this phone"), t("Sent when there is a connection.")) }
            items(state.pending, key = { it.id }) { item -> PendingRow(item) }
        }
        item { SectionHeader(t("Records on the server")) }
        if (state.records.isEmpty() && !state.loading) {
            item { EmptyState(t("No records yet"), t("Records you enter appear here, newest first.")) }
        }
        itemsIndexed(state.records, key = { _, r -> r.id }) { index, record ->
            Appear(index) { ServerRecordRow(record) }
        }
    }
}

@Composable
private fun RecordForm(state: FarmUiState, viewModel: FarmViewModel) {
    SectionCard {
        SectionHeader(t("Record today"), t("Pick what happened, then the batch and the amount."))

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            state.kinds.forEach { kind ->
                FilterChip(
                    selected = state.kind == kind,
                    onClick = { viewModel.onKind(kind) },
                    label = { Text(t(kind.label)) },
                )
            }
        }

        val kind = state.kind
        if (kind != null) {
            val batches = state.eligibleBatches
            when {
                batches.isEmpty() -> Text(
                    if (kind == RecordKind.EGGS) t("No flock is old enough to lay yet.") else t("There is no active batch to record this on."),
                    style = MaterialTheme.typography.bodySmall,
                )
                batches.size == 1 -> Text("${t("Batch")}: ${batches.first().code}", style = MaterialTheme.typography.bodyMedium)
                else -> {
                    Text(t("Batch"), style = MaterialTheme.typography.labelLarge)
                    batches.forEach { batch ->
                        ChoiceRow("${batch.code} · ${t("House")} ${batch.house}", selected = state.batchId == batch.id, onClick = { viewModel.onBatch(batch.id) })
                    }
                }
            }

            DetailFields(kind, state, viewModel)

            OutlinedTextField(
                value = state.recordedOn,
                onValueChange = viewModel::onDate,
                label = { Text(t("Date (YYYY-MM-DD)")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.quantity,
                onValueChange = viewModel::onQuantity,
                label = { Text(t(kind.quantityLabel)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.note,
                onValueChange = viewModel::onNote,
                label = { Text(t("Note (optional)")) },
                modifier = Modifier.fillMaxWidth(),
            )

            state.problems.forEach { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            Button(onClick = viewModel::save, modifier = Modifier.fillMaxWidth()) {
                Text(t("Save record"))
            }
        }
    }
}

/** The extra fields of a kind, as the web asks them. */
@Composable
private fun DetailFields(kind: RecordKind, state: FarmUiState, viewModel: FarmViewModel) {
    when (kind) {
        RecordKind.MORTALITY -> {
            Text(t("Cause"), style = MaterialTheme.typography.labelLarge)
            // The cause is sent to the server as the English text, so only the label is translated.
            MORTALITY_CAUSES.forEach { cause ->
                ChoiceRow(t(cause), selected = state.details["cause"] == cause, onClick = { viewModel.onDetail("cause", cause) })
            }
        }
        RecordKind.FEED -> OutlinedTextField(
            value = state.details["feedType"].orEmpty(),
            onValueChange = { viewModel.onDetail("feedType", it) },
            label = { Text(t("Feed type")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        RecordKind.WEIGHT -> OutlinedTextField(
            value = state.details["chicksWeighed"].orEmpty(),
            onValueChange = { viewModel.onDetail("chicksWeighed", it) },
            label = { Text(t("Chicks weighed")) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        RecordKind.EGGS -> {
            OutlinedTextField(
                value = state.details["broken"].orEmpty(),
                onValueChange = { viewModel.onDetail("broken", it) },
                label = { Text(t("Broken eggs (optional)")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.details["rejected"].orEmpty(),
                onValueChange = { viewModel.onDetail("rejected", it) },
                label = { Text(t("Rejected eggs (optional)")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        RecordKind.TEMPERATURE -> {
            Text(t("Time of day"), style = MaterialTheme.typography.labelLarge)
            TIMES_OF_DAY.forEach { time ->
                ChoiceRow(t(time), selected = state.details["timeOfDay"] == time, onClick = { viewModel.onDetail("timeOfDay", time) })
            }
            OutlinedTextField(
                value = state.details["humidity"].orEmpty(),
                onValueChange = { viewModel.onDetail("humidity", it) },
                label = { Text(t("Humidity % (optional)")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        RecordKind.WATER -> Unit
    }
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun PendingRow(item: PendingRecord) {
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(item.summary, style = MaterialTheme.typography.titleSmall)
            StatusChip(pendingLabel(item.status), pendingTone(item.status))
        }
        Text(item.recordedOn, style = MaterialTheme.typography.bodySmall)
        item.lastError?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

private fun pendingLabel(status: String): String = when (status) {
    SyncStatus.PENDING -> t("Waiting")
    SyncStatus.SENDING -> t("Sending…")
    SyncStatus.FAILED -> t("Not sent")
    SyncStatus.NEEDS_CHECK -> t("Check first")
    else -> status
}

private fun pendingTone(status: String): ChipTone = when (status) {
    SyncStatus.FAILED, SyncStatus.NEEDS_CHECK -> ChipTone.BAD
    else -> ChipTone.WAIT
}

@Composable
private fun ServerRecordRow(record: FarmRecordDto) {
    val kind = RecordKind.fromCode(record.type)
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TypeBadge(kind?.let { t(it.label) } ?: record.type, recordColor(record.type))
            Text(record.recordedOn, style = MaterialTheme.typography.bodySmall)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(record.batchCode ?: "", style = MaterialTheme.typography.bodySmall)
            record.quantity?.let { Text("${"%.0f".format(it)} ${t(kind?.quantityLabel ?: "")}", style = MaterialTheme.typography.titleSmall) }
        }
        record.note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

/** Eggs: the stock now, then each day as a bar of saleable, broken and rejected eggs. */
@Composable
private fun EggsTab(state: FarmUiState) {
    val eggs = state.eggs
    LazyColumn(contentPadding = Page, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (eggs == null) {
            item { EmptyState(t("No egg records yet"), t("Egg records appear for laying flocks.")) }
            return@LazyColumn
        }
        item {
            SectionCard {
                Text(t("Eggs in stock"), style = MaterialTheme.typography.bodySmall)
                Text("${eggs.stock}", style = MaterialTheme.typography.headlineMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile(t("collected"), "${eggs.days.sumOf { it.collected }}", Modifier.weight(1f))
                    StatTile(t("sold"), "${eggs.days.sumOf { it.sold }}", Modifier.weight(1f))
                    StatTile(t("losses"), "${eggs.days.sumOf { it.losses }}", Modifier.weight(1f))
                }
            }
        }
        item { SectionHeader(t("Day by day"), t("Green is saleable, amber broken, red rejected.")) }
        itemsIndexed(eggs.days.sortedByDescending { it.date }, key = { _, d -> d.date }) { index, day ->
            Appear(index) { EggDayCard(day) }
        }
    }
}

@Composable
private fun EggDayCard(day: EggDayDto) {
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(day.date, style = MaterialTheme.typography.titleSmall)
            if (day.missing) StatusChip(t("Missing"), ChipTone.BAD) else Text("${day.collected} ${t("collected")}", style = MaterialTheme.typography.labelLarge)
        }
        SegmentedBar(
            listOf(
                day.saleable.toFloat() to Success,
                day.broken.toFloat() to Warning,
                day.rejected.toFloat() to MaterialTheme.colorScheme.error,
            ),
        )
        Text(
            "${t("saleable")} ${day.saleable} · ${t("broken")} ${day.broken} · ${t("rejected")} ${day.rejected}",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** Feed: the stock per feed type, how many days it lasts, then the recent deliveries and uses. */
@Composable
private fun FeedTab(state: FarmUiState) {
    val feed = state.feed
    LazyColumn(contentPadding = Page, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (feed == null) {
            item { EmptyState(t("No feed records yet"), t("Deliveries and daily feed use appear here.")) }
            return@LazyColumn
        }
        item { SectionHeader(t("Feed in stock")) }
        itemsIndexed(feed.stocks, key = { _, s -> s.feedType }) { index, stock ->
            Appear(index) { FeedStockCard(stock) }
        }
        item { SectionHeader(t("Recent movements")) }
        itemsIndexed(feed.transactions.take(50), key = { _, tx -> tx.id }) { index, tx ->
            Appear(index) { FeedTransactionRow(tx) }
        }
    }
}

@Composable
private fun FeedStockCard(stock: FeedStockDto) {
    val days = stock.daysLeft
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stock.feedType, style = MaterialTheme.typography.titleSmall)
            if (stock.low) StatusChip(t("Low"), ChipTone.BAD) else StatusChip(t("Enough"), ChipTone.OK)
        }
        Text("${"%.0f".format(stock.stockKg)} kg · ${"%.1f".format(stock.dailyUseKg)} ${t("kg a day")}", style = MaterialTheme.typography.bodyMedium)
        // Days left: a bar that is full at 30 days or more.
        ShareBar(fraction = (days ?: 0) / 30f, color = if (stock.low) MaterialTheme.colorScheme.error else Success)
        Text(days?.let { "$it ${t("days left")}" } ?: t("Not in use"), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun FeedTransactionRow(tx: FeedTransactionDto) {
    val delivery = tx.type == "DELIVERY"
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(tx.feedType, style = MaterialTheme.typography.bodyMedium)
                Text("${tx.date}${tx.party?.let { " · $it" } ?: ""}", style = MaterialTheme.typography.bodySmall)
            }
            TypeBadge(
                (if (delivery) "+" else "−") + "${"%.0f".format(kotlin.math.abs(tx.quantityKg))} kg",
                if (delivery) Success else MaterialTheme.colorScheme.primary,
            )
        }
    }
}
