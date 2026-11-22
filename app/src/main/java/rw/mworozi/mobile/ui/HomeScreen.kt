package rw.mworozi.mobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import rw.mworozi.mobile.R
import rw.mworozi.mobile.db.PendingRegistration
import rw.mworozi.mobile.db.SyncStatus
import rw.mworozi.mobile.i18n.Strings
import rw.mworozi.mobile.i18n.t

@Composable
fun HomeScreen(
    items: List<PendingRegistration>,
    onNewRegistration: () -> Unit,
    onMyFarms: () -> Unit,
    onSharedApp: () -> Unit,
    onRetry: (String) -> Unit = {},
    onReview: () -> Unit = {},
    signIn: (@Composable () -> Unit)? = null,
) {
    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewRegistration,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(t("New registration")) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Signed out: the sign-in comes first, so it is the first thing on the phone's screen.
            signIn?.let { form ->
                item { Appear(0) { form() } }
            }
            item {
                Appear(0) {
                    HeroSlideshow()
                }
            }
            item {
                Appear(1) { LanguageChooser() }
            }
            item {
                Appear(2) {
                    SectionCard(modifier = Modifier.clickable(onClick = onMyFarms)) {
                        Text(t("My farms"), style = MaterialTheme.typography.titleMedium)
                        Text(
                            t("Your approved farms, their batches, and daily records."),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text("${t("Open")} →", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            item {
                Appear(3) {
                    SectionCard(modifier = Modifier.clickable(onClick = onReview)) {
                        Text(t("Review registrations"), style = MaterialTheme.typography.titleMedium)
                        Text(
                            t("For administrators and associations: approve or reject registrations, also offline."),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text("${t("Open")} →", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            item {
                Appear(3) {
                    SectionCard(modifier = Modifier.clickable(onClick = onSharedApp)) {
                        Text("Shared registration and management", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Open the Kotlin Multiplatform screens used by Android and iPhone.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text("${t("Open")} →", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            item {
                Appear(4) {
                    Column {
                        Text(t("Saved on this phone"), style = MaterialTheme.typography.titleMedium)
                        Text(t("Sent as soon as there is a connection."), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (items.isEmpty()) {
                item {
                    Appear(5) { Text(t("No registrations yet. Start with New registration.")) }
                }
            }
            itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                Appear(index + 5) { OutboxCard(item, onRetry) }
            }
        }
    }
}

/** English or Kinyarwanda. The choice is kept and applies to every screen at once. */
@Composable
private fun LanguageChooser() {
    val context = LocalContext.current
    val selected = Strings.language
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = selected == "en",
            onClick = { Strings.select(context, "en") },
            label = { Text("English") },
        )
        FilterChip(
            selected = selected == "rw",
            onClick = { Strings.select(context, "rw") },
            label = { Text("Kinyarwanda") },
        )
    }
}

@Composable
private fun OutboxCard(item: PendingRegistration, onRetry: (String) -> Unit) {
    val (label, tone) = statusLabel(item.status, item.reference)
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(item.displayName, style = MaterialTheme.typography.titleSmall)
            StatusChip(label, tone)
        }
        Text("${item.category} · ${item.role}", style = MaterialTheme.typography.bodySmall)
        item.lastError?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        if (item.status == SyncStatus.FAILED) {
            OutlinedButton(onClick = { onRetry(item.id) }) { Text(t("Try again")) }
        }
    }
}

private fun statusLabel(status: String, reference: String?): Pair<String, ChipTone> = when (status) {
    SyncStatus.PENDING -> t("Waiting") to ChipTone.WAIT
    SyncStatus.SENDING -> t("Sending…") to ChipTone.WAIT
    SyncStatus.SENT -> (t("Sent") + (reference?.let { " · $it" } ?: "")) to ChipTone.OK
    SyncStatus.FAILED -> t("Not sent") to ChipTone.BAD
    SyncStatus.NEEDS_CHECK -> t("Check the portal") to ChipTone.BAD
    else -> status to ChipTone.NEUTRAL
}
