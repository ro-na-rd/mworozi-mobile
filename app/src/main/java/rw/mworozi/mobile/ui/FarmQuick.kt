package rw.mworozi.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import rw.mworozi.mobile.domain.RecordKind
import rw.mworozi.mobile.i18n.t

/**
 * "Record today": one tile per record the farm keeps, as on the web's farm page. Tapping a tile opens the
 * Records section with that record already chosen.
 */
@Composable
fun QuickRecordGrid(state: FarmUiState, viewModel: FarmViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(t("Record today"), style = MaterialTheme.typography.titleMedium)
        state.kinds.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { kind ->
                    QuickTile(kind, Modifier.weight(1f)) {
                        viewModel.onKind(kind)
                        viewModel.selectTab(FarmTab.RECORDS)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun QuickTile(kind: RecordKind, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onClick)
            .padding(12.dp)
            .height(78.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(t(kind.label), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text(t(kind.quantityLabel), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}
