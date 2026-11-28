package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import rw.mworozi.mobile.db.PendingBatch
import rw.mworozi.mobile.db.SyncStatus
import rw.mworozi.mobile.i18n.t

/** Batches waiting on this phone, and the form to register a new one (the web's "New batch"). */
@Composable
fun BatchPanel(state: FarmUiState, viewModel: FarmViewModel) {
    val form = state.batchForm
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(t("Batches"), style = MaterialTheme.typography.titleMedium)
            if (form == null) {
                OutlinedButton(onClick = viewModel::openBatchForm) { Text(t("New batch")) }
            }
        }
        if (form != null) {
            BatchFormFields(form, state, viewModel)
        }
        if (state.pendingBatches.isNotEmpty()) {
            Text(t("Waiting on this phone"), style = MaterialTheme.typography.labelLarge)
            state.pendingBatches.forEach { PendingBatchRow(it, viewModel::retryBatch) }
        }
    }
}

@Composable
private fun BatchFormFields(form: BatchForm, state: FarmUiState, viewModel: FarmViewModel) {
    Text(t("Register a new batch"), style = MaterialTheme.typography.titleSmall)
    OutlinedTextField(
        value = form.house,
        onValueChange = { viewModel.onBatchField("house", it) },
        label = { Text(t("House number")) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
    Text(t("Breed"), style = MaterialTheme.typography.labelLarge)
    state.breedOptions.forEach { option ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectable(selected = form.breed == option.value, role = Role.RadioButton) { viewModel.onBatchField("breed", option.value) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = form.breed == option.value, onClick = null)
            Text(option.label, modifier = Modifier.padding(start = 8.dp))
        }
    }
    Text(t("Where the chicks came from"), style = MaterialTheme.typography.labelLarge)
    listOf("HATCHERY" to t("Hatchery"), "IMPORT" to t("Imported"), "OTHER" to t("Other")).forEach { (value, label) ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectable(selected = form.chickSource == value, role = Role.RadioButton) { viewModel.onBatchField("chickSource", value) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = form.chickSource == value, onClick = null)
            Text(label, modifier = Modifier.padding(start = 8.dp))
        }
    }
    OutlinedTextField(
        value = form.hatchery,
        onValueChange = { viewModel.onBatchField("hatchery", it) },
        label = { Text(t("Hatchery or supplier (required)")) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    if (state.layer) {
        OutlinedTextField(
            value = form.hatchedOn,
            onValueChange = { viewModel.onBatchField("hatchedOn", it) },
            label = { Text(t("Hatched on (YYYY-MM-DD)")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    OutlinedTextField(
        value = form.chicks,
        onValueChange = { viewModel.onBatchField("chicks", it) },
        label = { Text(t("Chicks placed")) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = form.deadOnArrival,
        onValueChange = { viewModel.onBatchField("deadOnArrival", it) },
        label = { Text(t("Dead on arrival (optional)")) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = form.placedOn,
        onValueChange = { viewModel.onBatchField("placedOn", it) },
        label = { Text(t("Placed on (YYYY-MM-DD)")) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    form.problems.forEach { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = viewModel::saveBatch) { Text(t("Save batch")) }
        TextButton(onClick = viewModel::closeBatchForm) { Text(t("Cancel")) }
    }
}

@Composable
private fun PendingBatchRow(item: PendingBatch, onRetry: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("${item.label} · ${batchStatus(item.status)}", style = MaterialTheme.typography.bodyMedium)
        item.lastError?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        if (item.status == SyncStatus.FAILED || item.status == SyncStatus.NEEDS_CHECK) {
            OutlinedButton(onClick = { onRetry(item.id) }) { Text(t("Try again")) }
        }
    }
}

private fun batchStatus(status: String): String = when (status) {
    SyncStatus.PENDING -> t("Waiting to be sent")
    SyncStatus.SENDING -> t("Sending…")
    SyncStatus.FAILED -> t("Not sent")
    SyncStatus.NEEDS_CHECK -> t("Check before sending again")
    else -> status
}
