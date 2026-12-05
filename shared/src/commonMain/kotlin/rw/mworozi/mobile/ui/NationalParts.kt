package rw.mworozi.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ktor.client.plugins.ResponseException
import io.ktor.client.statement.bodyAsText
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.net.AuthMeDto
import rw.mworozi.mobile.net.NationalChartDto
import rw.mworozi.mobile.net.NationalHistoryDto
import rw.mworozi.mobile.net.NationalKpiDto
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

// Pieces every national page shares: number tiles, the period, filters, charts drawn as bars, the dialogs for a
// decision, and how a write is sent and its problem shown.

internal val NationalRed = Color(0xFFB91C1C)
internal val NationalAmber = Color(0xFFB45309)
internal val NationalGreen = Color(0xFF15803D)
private val SeriesColours = listOf(AdminBlue, Color(0xFF16A34A), Color(0xFFD97706), Color(0xFF7C3AED), Color(0xFFDB2777))

/** National viewers follow everything and decide nothing; the server checks the same. */
internal fun nationalMayDecide(me: AuthMeDto): Boolean = me.access != "VIEWER"

// ---------- numbers and dates ----------

/** 12345 → "12,345". */
internal fun nationalCount(value: Int): String = grouped(value.toLong())

/** 12345.0 → "12,345"; 12.34 → "12.3". */
internal fun nationalNumber(value: Double): String {
    if (value.isNaN() || value.isInfinite()) return "—"
    val tenths = (value * 10).roundToLong()
    val negative = tenths < 0
    val whole = abs(tenths) / 10
    val decimal = abs(tenths) % 10
    return (if (negative) "-" else "") + grouped(whole) + if (decimal == 0L) "" else ".$decimal"
}

private fun grouped(value: Long): String {
    val digits = abs(value).toString()
    val out = StringBuilder()
    digits.forEachIndexed { i, c ->
        if (i > 0 && (digits.length - i) % 3 == 0) out.append(',')
        out.append(c)
    }
    return (if (value < 0) "-" else "") + out
}

/** A share in whole percent: "45%", or "—" without a whole. */
internal fun nationalPercent(part: Int, whole: Int): String =
    if (whole == 0) "—" else "${floor(part * 100.0 / whole + 0.5).toLong()}%"

private val NationalMonthNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** "2026-10-21" → "21 Oct 2026"; anything else as it is. */
internal fun nationalDate(iso: String?): String {
    if (iso.isNullOrBlank()) return ""
    val parts = iso.take(10).split('-')
    val month = parts.getOrNull(1)?.toIntOrNull()
    val day = parts.getOrNull(2)?.toIntOrNull()
    if (parts.size != 3 || month == null || day == null || month !in 1..12) return iso
    return "$day ${NationalMonthNames[month - 1]} ${parts[0]}"
}

/** "2026-10-21" → "21 Oct". */
internal fun nationalDayMonth(iso: String?): String = nationalDate(iso).substringBeforeLast(' ')

/** The web's status words as chip colours. */
internal fun nationalStatusKind(status: String): ChipKind {
    val s = status.lowercase()
    return when {
        s in setOf("approved", "active", "available", "closed", "completed", "released", "delivered", "received", "yes", "passed") -> ChipKind.OK
        s in setOf("rejected", "suspended", "confirmed", "cancelled", "missing", "no", "not released", "discrepancy", "delayed", "turned off", "away") ||
            s.startsWith("failed") -> ChipKind.BAD
        s in setOf("pending review", "more information requested", "busy", "reported", "vet notified", "under investigation", "new", "assigned",
            "in progress", "pending activation", "planned", "in transit", "dispatched") || s.startsWith("awaiting") || s.startsWith("partial") -> ChipKind.WAIT
        else -> ChipKind.NEUTRAL
    }
}

private fun toneColour(tone: String?): Color = when (tone) {
    "blue" -> AdminBlue
    "red" -> NationalRed
    "amber" -> NationalAmber
    "green" -> NationalGreen
    else -> AdminInk
}

// ---------- the pages' frame ----------

/** The top of a page opened from the dashboard or More: Back, the title and a line under it. */
internal fun androidx.compose.foundation.lazy.LazyListScope.nationalHeader(title: String, subtitle: String?, onBack: (() -> Unit)?) {
    onBack?.let { back -> item { BackButton(back) } }
    item { ScreenTitle(title, subtitle) }
}

/** What a page shows around its figures while they load: the saved-copy note, not allowed, loading or the problem. */
internal fun <T> androidx.compose.foundation.lazy.LazyListScope.nationalLoadState(state: LoadState<T>) {
    if (state.fromCache) item { SavedNote() }
    if (state.notAllowed) item { MutedText("Your role cannot see this page.") }
    val message = state.message
    if (state.value == null) item { LoadingOrMessage(state) }
    else if (message != null) item { MutedText(message) }
}

// ---------- tiles ----------

/** A number tile coloured by its tone; with [onClick] it opens the page behind it. */
@Composable
internal fun NationalTile(kpi: NationalKpiDto, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Column(
        modifier
            .background(AdminTileBackground, AdminCardShape)
            .border(BorderStroke(1.dp, AdminLine), AdminCardShape)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(kpi.label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = AdminMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(kpi.value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = toneColour(kpi.tone))
        if (kpi.sub.isNotBlank()) Text(kpi.sub, fontSize = 12.sp, color = AdminMuted)
        if (onClick != null) Text("Open", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AdminBlue)
    }
}

/** Tiles two to a row; [onClick] says which tile opens what (null: none). */
@Composable
internal fun NationalTiles(kpis: List<NationalKpiDto>, onClick: ((Int) -> (() -> Unit)?)? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        kpis.withIndex().chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (i, kpi) -> NationalTile(kpi, Modifier.weight(1f), onClick?.invoke(i)) }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

// ---------- choices ----------

internal val NationalPeriods = listOf(1 to "This month", 3 to "Last 3 months", 6 to "Last 6 months", 12 to "Last 12 months")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> NationalChips(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { (value, label) ->
            FilterChip(
                selected = value == selected,
                onClick = { onSelect(value) },
                label = { Text(label, fontSize = 13.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = AdminBlue.copy(alpha = 0.10f),
                    selectedLabelColor = AdminBlue,
                    labelColor = AdminInk,
                ),
            )
        }
    }
}

/** Chips on one line that scrolls sideways, for long lists such as districts. */
@Composable
internal fun <T> NationalScrollChips(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(
                selected = value == selected,
                onClick = { onSelect(value) },
                label = { Text(label, fontSize = 13.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = AdminBlue.copy(alpha = 0.10f),
                    selectedLabelColor = AdminBlue,
                    labelColor = AdminInk,
                ),
            )
        }
    }
}

@Composable
internal fun NationalPeriodChips(months: Int, onChange: (Int) -> Unit) {
    NationalChips(NationalPeriods, months, onChange)
}

/** "All" first, then each distinct value of a list, for a filter. */
internal fun nationalFilterOptions(values: List<String>, all: String = "All"): List<Pair<String?, String>> =
    listOf<Pair<String?, String>>(null to all) + values.filter { it.isNotBlank() }.distinct().sorted().map { it to it }

@Composable
internal fun NationalSearch(value: String, placeholder: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text(placeholder, fontSize = 14.sp, color = AdminMuted) },
        label = { Text("Search", fontSize = 13.sp) },
    )
}

/** True when every word of [query] is in one of [fields]. */
internal fun nationalMatches(query: String, vararg fields: String?): Boolean {
    val needle = query.trim().lowercase()
    if (needle.isEmpty()) return true
    val hay = fields.filterNotNull().joinToString(" ").lowercase()
    return needle.split(' ').filter { it.isNotBlank() }.all { it in hay }
}

// ---------- lists inside cards ----------

/** A label on the left and a value on the right. */
@Composable
internal fun NationalRow(label: String, value: String, valueColour: Color = AdminInk) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(label, fontSize = 13.sp, color = AdminMuted, modifier = Modifier.weight(1f).padding(end = 8.dp))
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = valueColour)
    }
}

/** A card's title with a status chip on the right. */
@Composable
internal fun NationalCardTitle(title: String, status: String? = null, kind: ChipKind? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = AdminInk,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        if (!status.isNullOrBlank()) StatusChip(status, kind ?: nationalStatusKind(status))
    }
}

/** A link-like action inside a card. */
@Composable
internal fun NationalLink(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 2.dp)) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AdminBlue)
    }
}

/** Several links in a card, wrapping onto a second line when they do not fit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NationalLinks(vararg links: Pair<String, () -> Unit>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        links.forEach { (text, onClick) -> NationalLink(text, onClick) }
    }
}

/** A coloured note across the page: a warning or what was just done. */
@Composable
internal fun NationalBanner(text: String, kind: ChipKind) {
    val (background, foreground) = when (kind) {
        ChipKind.OK -> Color(0xFFDCF5E6) to NationalGreen
        ChipKind.WAIT -> Color(0xFFFDF0DC) to NationalAmber
        ChipKind.BAD -> Color(0xFFFDE7E7) to NationalRed
        ChipKind.NEUTRAL -> AdminBlue.copy(alpha = 0.08f) to AdminInk
    }
    Text(
        text,
        fontSize = 14.sp,
        color = foreground,
        modifier = Modifier.fillMaxWidth().background(background, RoundedCornerShape(10.dp)).padding(12.dp),
    )
}

/** What happened to a registration or a farmer, newest last as the server sends it. */
@Composable
internal fun NationalHistory(history: List<NationalHistoryDto>) {
    AdminCard {
        Text("History", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
        if (history.isEmpty()) MutedText("Nothing recorded yet.")
        history.forEach { h ->
            Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(h.event, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AdminInk)
                MutedText(listOf(nationalDate(h.on).ifBlank { h.on }, h.by).filter { it.isNotBlank() }.joinToString(" · "))
                if (h.detail.isNotBlank()) Text(h.detail, fontSize = 13.sp, color = AdminInk)
            }
        }
    }
}

// ---------- charts ----------

private fun chartValue(value: Double?, unit: String): String = when {
    value == null -> "Not reported"
    unit == "%" -> nationalNumber(value) + "%"
    unit.isBlank() -> nationalNumber(value)
    else -> nationalNumber(value) + " " + unit
}

/** A chart as horizontal bars: one group per label, one bar per series, scaled to the largest value. */
@Composable
internal fun NationalChartCard(chart: NationalChartDto) {
    AdminCard {
        Text(chart.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
        if (chart.meta.isNotBlank()) MutedText(chart.meta)
        val max = chart.series.flatMap { it.values }.filterNotNull().maxOfOrNull { abs(it) } ?: 0.0
        if (chart.labels.isEmpty() || chart.series.isEmpty()) {
            MutedText("Nothing reported in the period.")
        } else {
            if (chart.series.size > 1) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    chart.series.forEachIndexed { i, s ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(10.dp).height(10.dp).background(SeriesColours[i % SeriesColours.size], RoundedCornerShape(2.dp)))
                            Text(" " + s.name, fontSize = 12.sp, color = AdminMuted)
                        }
                    }
                }
            }
            chart.labels.forEachIndexed { i, label ->
                Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = AdminInk)
                    chart.series.forEachIndexed { j, s ->
                        val value = s.values.getOrNull(i)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).height(10.dp).background(AdminTileBackground, RoundedCornerShape(3.dp))) {
                                val fraction = if (value == null || max <= 0.0) 0f else (abs(value) / max).toFloat().coerceIn(0.02f, 1f)
                                if (fraction > 0f) {
                                    Box(
                                        Modifier.fillMaxWidth(fraction).height(10.dp)
                                            .background(SeriesColours[j % SeriesColours.size], RoundedCornerShape(3.dp)),
                                    )
                                }
                            }
                            Text(
                                chartValue(value, chart.unit),
                                fontSize = 12.sp,
                                color = if (value == null) AdminMuted else AdminInk,
                                modifier = Modifier.padding(start = 8.dp).width(96.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        chart.note?.takeIf { it.isNotBlank() }?.let { MutedText(it) }
    }
}

// ---------- writes ----------

/** The server's reason, as the web shows it ("message": "…" or ["…"]), else [fallback]. */
internal suspend fun nationalReason(e: ResponseException, fallback: String): String =
    runCatching { e.response.bodyAsText() }.getOrNull()
        ?.let { Regex("\"message\"\\s*:\\s*\\[?\"([^\"]+)\"").find(it)?.groupValues?.get(1) }
        ?: fallback

/** One decision or change sent to the server: busy while it runs, then what was done or what went wrong. */
internal class NationalWrite(private val context: AdminContext, private val scope: CoroutineScope) {
    var busy by mutableStateOf(false)
        private set
    /** What was just done, shown on the page. */
    var done by mutableStateOf<String?>(null)
    /** Why the last write did not work, shown in its dialog. */
    var error by mutableStateOf<String?>(null)

    fun run(doneText: String, onSuccess: () -> Unit, call: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        done = null
        scope.launch {
            try {
                try {
                    call()
                } catch (e: SerializationException) {
                    // The server said yes; only its answer could not be read. The page reloads anyway.
                } catch (e: ContentConvertException) {
                    // The same, as Ktor reports it.
                }
                done = "✓ $doneText"
                onSuccess()
            } catch (e: ResponseException) {
                val status = e.response.status.value
                if (status == 401) context.onSessionEnded()
                error = when (status) {
                    401 -> null
                    403 -> "Your access does not allow this."
                    409 -> nationalReason(e, "Someone has already changed this. Refresh and look again.")
                    in 400..499 -> nationalReason(e, "That did not work. Check what you entered.")
                    else -> "The server is not available. Try again later."
                }
            } catch (e: IOException) {
                error = "No connection. Connect to the internet to do this."
            } finally {
                busy = false
            }
        }
    }

    fun clear() {
        error = null
    }
}

@Composable
internal fun rememberNationalWrite(context: AdminContext): NationalWrite {
    val scope = rememberCoroutineScope()
    return remember(context) { NationalWrite(context, scope) }
}

/**
 * A decision with a text: a note (optional), a reason or a message ([required]). [destructive] colours the button
 * red. [extra] shows above the text field (the association to forward to).
 */
@Composable
internal fun NationalTextDialog(
    title: String,
    intro: String,
    label: String,
    required: Boolean,
    confirm: String,
    write: NationalWrite,
    destructive: Boolean = false,
    hint: String? = null,
    confirmEnabled: Boolean = true,
    extra: (@Composable ColumnScope.() -> Unit)? = null,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember(title) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!write.busy) onDismiss() },
        title = { Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(intro, fontSize = 14.sp, color = AdminInk)
                extra?.invoke(this)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(1000) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(label) },
                    enabled = !write.busy,
                    minLines = 3,
                )
                hint?.let { Text(it, fontSize = 12.sp, color = AdminMuted) }
                write.error?.let { Text(it, fontSize = 13.sp, color = NationalRed) }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text.trim()) },
                enabled = !write.busy && confirmEnabled && (!required || text.isNotBlank()),
                colors = if (destructive) ButtonDefaults.buttonColors(containerColor = NationalRed) else ButtonDefaults.buttonColors(containerColor = AdminBlue),
            ) { Text(if (write.busy) "Saving…" else confirm) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !write.busy) { Text("Cancel", color = AdminInk) }
        },
    )
}

// ---------- pages opened by id ----------

/** A query such as "category=poultry&district=Gicumbi" as a map. */
internal fun nationalParams(query: String): Map<String, String> =
    query.split('&').mapNotNull { part ->
        val key = part.substringBefore('=', "")
        if (key.isBlank()) null else key to percentDecoded(part.substringAfter('=', ""))
    }.toMap()

private fun percentDecoded(value: String): String {
    if ('%' !in value && '+' !in value) return value
    val bytes = ArrayList<Byte>()
    var i = 0
    while (i < value.length) {
        val c = value[i]
        if (c == '%' && i + 2 < value.length) {
            val hex = value.substring(i + 1, i + 3).toIntOrNull(16)
            if (hex != null) {
                bytes.add(hex.toByte())
                i += 3
                continue
            }
        }
        if (c == '+') bytes.add(' '.code.toByte()) else c.toString().encodeToByteArray().forEach { bytes.add(it) }
        i++
    }
    return bytes.toByteArray().decodeToString()
}

/**
 * The page a web link from the server opens in the app ("/dashboard/movements?category=poultry" →
 * "national-movements:poultry"), or null when the app has no such page.
 */
internal fun nationalPageForLink(link: String): String? {
    val path = link.substringBefore('?').trimEnd('/')
    val params = nationalParams(link.substringAfter('?', ""))
    return when {
        path == "/dashboard/registrations" -> params["review"]?.let { "$NATIONAL_REGISTRATIONS:$it" } ?: NATIONAL_REGISTRATIONS
        path == "/dashboard/farmers" -> NATIONAL_FARMERS
        path.startsWith("/dashboard/sectors/") -> "$NATIONAL_SECTOR:${path.removePrefix("/dashboard/sectors/")}"
        path == "/dashboard/movements" -> params["category"]?.let { "$NATIONAL_MOVEMENTS:$it" } ?: NATIONAL_MOVEMENTS
        path == "/dashboard/map" -> mapPage(params["category"], params["district"])
        path == "/dashboard/health" -> params["district"]?.let { "$NATIONAL_HEALTH:district=$it" } ?: NATIONAL_HEALTH
        path == "/dashboard/services" -> NATIONAL_SERVICES
        path == "/dashboard/activity" -> NATIONAL_ACTIVITY
        path == "/dashboard/associations" -> NATIONAL_ASSOCIATIONS
        path == "/dashboard/actors" -> NATIONAL_BUSINESSES
        path == "/dashboard/analytics" -> NATIONAL_ANALYTICS
        path.startsWith("/dashboard/members/") -> "$NATIONAL_MEMBER:${path.removePrefix("/dashboard/members/")}"
        else -> null
    }
}

/** The national map, filtered to a sector and/or a district. */
internal fun mapPage(category: String? = null, district: String? = null): String {
    val query = listOfNotNull(category?.takeIf { it.isNotBlank() }?.let { "category=$it" }, district?.takeIf { it.isNotBlank() }?.let { "district=$it" })
    return if (query.isEmpty()) NATIONAL_MAP else "$NATIONAL_MAP:" + query.joinToString("&")
}

// ---------- the district outlines ----------

/** A GeoJSON geometry with each ring cut down to at most [max] points, so the copy saved on the phone stays small. */
internal fun simplifiedGeometry(geometry: JsonElement?, max: Int = 160): JsonElement? {
    val obj = geometry as? JsonObject ?: return geometry
    val coordinates = obj["coordinates"] ?: return geometry
    return JsonObject(obj + ("coordinates" to simplifiedCoordinates(coordinates, max)))
}

private fun simplifiedCoordinates(element: JsonElement, max: Int): JsonElement {
    val array = element as? JsonArray ?: return element
    val first = array.firstOrNull() as? JsonArray
    // A ring: a list of [longitude, latitude] points.
    if (first != null && first.firstOrNull() is JsonPrimitive) {
        if (array.size <= max) return array
        val step = (array.size + max - 1) / max
        val kept = array.filterIndexed { i, _ -> i % step == 0 }.toMutableList()
        if (kept.last() != array.last()) kept.add(array.last())
        return JsonArray(kept)
    }
    return JsonArray(array.map { simplifiedCoordinates(it, max) })
}
