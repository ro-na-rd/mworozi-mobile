package rw.mworozi.mobile.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import rw.mworozi.mobile.ui.theme.Brand
import rw.mworozi.mobile.ui.theme.Warning
import rw.mworozi.mobile.ui.theme.Success
import rw.mworozi.mobile.ui.theme.Muted

/** A heading for a group of cards, with an optional line under it. */
@Composable
fun SectionHeader(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

/** A round badge with one letter, for a customer or a person. */
@Composable
fun Avatar(text: String, color: Color = Brand) {
    Box(
        modifier = Modifier.size(40.dp).clip(CircleShape).background(color.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text.trim().firstOrNull()?.uppercase() ?: "?",
            style = MaterialTheme.typography.titleSmall,
            color = color,
        )
    }
}

/** A thin bar showing a share of a total, e.g. what share of a batch has died. */
@Composable
fun ShareBar(fraction: Float, color: Color = Brand, modifier: Modifier = Modifier) {
    val value by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(500), label = "share")
    LinearProgressIndicator(
        progress = { value },
        modifier = modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
        color = color,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
    )
}

/** A bar split into coloured parts, e.g. saleable, broken and rejected eggs of one day. */
@Composable
fun SegmentedBar(parts: List<Pair<Float, Color>>, modifier: Modifier = Modifier) {
    val total = parts.sumOf { it.first.toDouble() }.toFloat().takeIf { it > 0f } ?: return
    Row(modifier = modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50))) {
        parts.filter { it.first > 0f }.forEach { (value, color) ->
            Box(Modifier.weight(value / total).fillMaxWidth().height(8.dp).background(color))
        }
    }
}

/** A message for a list with nothing in it yet. */
@Composable
fun EmptyState(title: String, body: String? = null) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        body?.let { Text(it, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, color = Muted) }
    }
}

/** A coloured pill for a record type, as the web colours its record tags. */
@Composable
fun TypeBadge(label: String, color: Color) {
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

/** The colours the web uses for record types: deaths red, weights and vaccines blue, sales and eggs green. */
fun recordColor(type: String): Color = when (type) {
    "MORTALITY" -> androidx.compose.ui.graphics.Color(0xFFDC2626)
    "WEIGHT", "VACCINATION", "TREATMENT", "TEMPERATURE" -> Brand
    "FEED_DELIVERY", "EGGS", "EGG_SALE" -> Success
    "EGG_LOSS" -> Warning
    else -> Muted
}
