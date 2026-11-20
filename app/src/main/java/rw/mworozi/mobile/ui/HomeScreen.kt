package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import rw.mworozi.mobile.db.PendingRegistration
import rw.mworozi.mobile.db.SyncStatus

@Composable
fun HomeScreen(items: List<PendingRegistration>, onNewRegistration: () -> Unit) {
    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewRegistration,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("New registration") },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("Registrations", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Saved on this phone until they are sent. They go through as soon as there is a connection.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                )
            }
            if (items.isEmpty()) {
                item { Text("No registrations yet.") }
            }
            items(items, key = { it.id }) { item -> OutboxCard(item) }
        }
    }
}

@Composable
private fun OutboxCard(item: PendingRegistration) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(item.displayName, style = MaterialTheme.typography.titleMedium)
            Text("${item.category} · ${item.role}", style = MaterialTheme.typography.bodySmall)
            Text(statusLabel(item.status, item.reference), style = MaterialTheme.typography.bodyMedium)
            item.lastError?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

private fun statusLabel(status: String, reference: String?): String = when (status) {
    SyncStatus.PENDING -> "Waiting to be sent"
    SyncStatus.SENDING -> "Sending…"
    SyncStatus.SENT -> "Sent${reference?.let { " · reference $it" } ?: ""}"
    SyncStatus.FAILED -> "Not sent: fix the details in the portal or ask for help"
    SyncStatus.NEEDS_CHECK -> "Check the portal before anything else is sent"
    else -> status
}
